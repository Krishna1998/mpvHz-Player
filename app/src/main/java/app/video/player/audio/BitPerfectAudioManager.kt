package app.video.player.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.decent.usbaudio.UsbAudioDevice
import com.decent.usbaudio.UsbAudioStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages exclusive bit-perfect direct audio output across three backends:
 *  1. Userspace USB Audio Class driver ([UsbAudioDevice] / [UsbAudioStream]) when a USB DAC
 *     is connected with USB host permission granted (bypasses AudioFlinger completely).
 *  2. [DirectTrackStream] + [UsbBitPerfectOutput] (Android 14+ `MIXER_BEHAVIOR_BIT_PERFECT` for
 *     USB DACs, or Qualcomm/vendor 24-bit `direct_pcm_out` verified via `probeDirect()`).
 *  3. [InternalDirectStream] (native AAudio EXCLUSIVE / MMAP stream).
 */
class BitPerfectAudioManager(
  private val context: Context? = null,
) {
  private var activeUsbDevice: UsbAudioDevice? = null
  private var activeUsbStream: UsbAudioStream? = null
  private var keepAliveTrack: AudioTrack? = null
  private var usbDeviceId: Int = -1
  private var usbSampleRate: Int = -1
  private var usbChannelCount: Int = -1
  private var usbSelectedAlt: Int = -1
  private var usbWireBits: Int = -1
  private var usbInputEncoding: Int = InternalDirectStream.ENC_I16
  private var usbScratchBytes: ByteArray = ByteArray(0)
  private var usbFloatScratch: FloatArray = FloatArray(0)

  @Volatile
  var isUsingUserspaceUsb: Boolean = false
    private set

  // Normalized volume in 0f..1f (1f = exact bit-perfect passthrough with zero DSP).
  @Volatile
  private var targetVolume: Float = 1f
  private var lastAppliedGain: Float = 1f

  fun setVolume(volume: Float) {
    targetVolume = volume.coerceIn(0f, 1f)
  }

  private var activeDirectTrack: DirectTrackStream? = null
  private var usbBitPerfectOutput: UsbBitPerfectOutput? = null

  private var activeStream: InternalDirectStream? = null

  /**
   * Probes the current audio route for exclusive (MMAP/AAudio) bit-perfect support.
   */
  fun probe(channelCount: Int = 2): InternalDirectStream.Probe? =
    InternalDirectStream.probe(channelCount)

  /**
   * Opens a direct exclusive stream for the given PCM parameters.
   * Returns `true` if any bit-perfect backend opened and started successfully.
   */
  fun open(
    sampleRateHz: Int,
    channelCount: Int,
    encoding: Int,
  ): Boolean {
    if (tryOpenUserspaceUsb(sampleRateHz, channelCount, encoding)) {
      return true
    }

    close()

    if (tryOpenDirectTrack(sampleRateHz, channelCount, encoding)) {
      return true
    }

    val stream = InternalDirectStream()
    if (!stream.isAvailable) {
      stream.close()
      return false
    }
    if (stream.open(sampleRateHz, channelCount, encoding) != InternalDirectStream.OPEN_OK) {
      stream.close()
      return false
    }
    if (!stream.start()) {
      stream.close()
      return false
    }
    activeStream = stream
    return true
  }

  private fun tryOpenUserspaceUsb(
    sampleRateHz: Int,
    channelCount: Int,
    encoding: Int,
  ): Boolean {
    val ctx = context ?: return false
    val usbAudio = UsbAudioDevice.getInstance(ctx)
    val usbDev = usbAudio.findUsbAudioDevice() ?: run {
      closeUsbOnly()
      return false
    }
    if (!usbAudio.hasPermission(usbDev)) {
      closeUsbOnly()
      return false
    }

    val targetBits = when (encoding) {
      InternalDirectStream.ENC_I24,
      InternalDirectStream.ENC_I32,
      InternalDirectStream.ENC_FLOAT -> 24
      else -> 16
    }

    // Fast path: reuse the active USB stream immediately when device, rate, channels, and bit depth match.
    val existingStream = activeUsbStream
    val sameDevice = activeUsbDevice === usbAudio && usbDeviceId == usbDev.deviceId
    if (existingStream != null && existingStream.isReady && sameDevice &&
      usbSampleRate == sampleRateHz && usbChannelCount == channelCount
    ) {
      val (altCheck, bitsCheck) = usbAudio.findAltSetting(targetBits, sampleRateHz, channelCount)
      if (altCheck == usbSelectedAlt && bitsCheck == usbWireBits) {
        if (!existingStream.isAlive) {
          existingStream.flush()
          if (existingStream.start()) {
            usbInputEncoding = encoding
            isUsingUserspaceUsb = true
            val v = targetVolume
            lastAppliedGain = v * v
            ensureKeepAlivePlaying()
            Log.i(TAG, "Reused warm USB DAC stream: ${sampleRateHz}Hz ${usbWireBits}bit alt=$usbSelectedAlt")
            return true
          }
        } else {
          existingStream.flush()
          usbInputEncoding = encoding
          isUsingUserspaceUsb = true
          val v = targetVolume
          lastAppliedGain = v * v
          ensureKeepAlivePlaying()
          return true
        }
      }
    }

    // Release the previous stream (and any non-USB backends), but keep the USB fd warm if it is
    // the same device so format switches skip openDevice/claimInterface/sleep(100)/GET_RANGE.
    releaseNonUsbBackends()
    if (sameDevice) {
      activeUsbStream?.let { s ->
        val closed = AtomicBoolean(false)
        runCatching { s.release { if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() } } }
        if (closed.get()) {
          activeUsbDevice = null
          usbDeviceId = -1
        }
      }
      activeUsbStream = null
      isUsingUserspaceUsb = false
    } else {
      closeUsbOnly()
    }

    suppressDacEventsUntilMs = SystemClock.elapsedRealtime() + 2_000L
    val info = usbAudio.openDevice(usbDev) ?: return false
    fun failAndClose(): Boolean {
      closeUsbOnly()
      return false
    }

    // Query supported hardware rates once (cached per device in UsbAudioDevice).
    val supportedRates = runCatching { usbAudio.querySupportedSampleRates() }.getOrDefault(emptyList())
    if (supportedRates.isNotEmpty() && sampleRateHz !in supportedRates) {
      Log.w(TAG, "USB DAC does not support ${sampleRateHz}Hz (supported=$supportedRates); falling back")
      return failAndClose()
    }

    val (altSetting, wireBits) = usbAudio.findAltSetting(targetBits, sampleRateHz, channelCount)
    val selectedAlt = if (altSetting > 0) altSetting else info.bestAltSetting
    val selectedWireBits = if (altSetting > 0) wireBits else info.bestBitDepth
    val ep = usbAudio.getEndpointsForAlt(selectedAlt)

    // UAC2 spec: set sample rate while on zero-bandwidth alt=0 and let the PLL settle.
    val rateChanged = !(sameDevice && usbSampleRate == sampleRateHz)
    var rateSetOk = !rateChanged
    if (rateChanged) {
      runCatching { usbAudio.setAltSetting(0) }
      rateSetOk = runCatching { usbAudio.setSampleRate(sampleRateHz) }.getOrDefault(false)
      if (rateSetOk) {
        runCatching { Thread.sleep(PLL_SETTLE_MS) }
      }
    }

    val stream = UsbAudioStream(
      fd = info.fd,
      interfaceId = info.interfaceId,
      endpointOut = ep?.endpointOut ?: info.endpointOutAddress,
      endpointFeedback = ep?.endpointFeedback ?: info.endpointFeedbackAddress,
      sampleRate = sampleRateHz,
      channelCount = channelCount,
      bitDepth = selectedWireBits,
      maxPacketSize = ep?.maxPacketSize ?: info.maxPacketSize,
      dataInterval = ep?.dataInterval ?: info.dataInterval,
      feedbackPacketSize = ep?.feedbackPacketSize ?: info.feedbackPacketSize,
      feedbackInterval = ep?.feedbackInterval ?: info.feedbackInterval,
      continuousFeedback = UsbAudioDevice.needsContinuousFeedback(usbDev.vendorId, usbDev.productId),
      bufferMs = USB_BUFFER_MS,
    )

    if (!stream.isReady) {
      val closed = AtomicBoolean(false)
      stream.release { if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() } }
      if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() }
      resetUsbCache()
      return false
    }

    val altOk = runCatching { usbAudio.setAltSetting(selectedAlt) }.getOrDefault(false) ||
      stream.setAltSetting(selectedAlt)
    if (!altOk) {
      val closed = AtomicBoolean(false)
      stream.release { if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() } }
      if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() }
      resetUsbCache()
      return false
    }

    // Some UAC1 DACs only accept endpoint SET_CUR after the streaming alt setting is active.
    if (!rateSetOk) {
      rateSetOk = runCatching { usbAudio.setSampleRate(sampleRateHz) }.getOrDefault(false)
      if (!rateSetOk) {
        Log.w(TAG, "USB DAC SET_CUR failed for ${sampleRateHz}Hz (DAC may auto-detect)")
      } else {
        runCatching { Thread.sleep(PLL_SETTLE_MS) }
      }
    }

    if (!stream.setSampleRate(sampleRateHz, info.clockSourceId) || !stream.start()) {
      val closed = AtomicBoolean(false)
      stream.release { if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() } }
      if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() }
      resetUsbCache()
      return false
    }

    Log.i(
      TAG,
      "Userspace USB DAC active: ${usbDev.productName} ${sampleRateHz}Hz ${selectedWireBits}bit " +
        "alt=$selectedAlt epOut=0x${(ep?.endpointOut ?: info.endpointOutAddress).toString(16)} " +
        "maxPkt=${ep?.maxPacketSize ?: info.maxPacketSize} rateSetOk=$rateSetOk reusedFd=$sameDevice",
    )
    activeUsbDevice = usbAudio
    activeUsbStream = stream
    usbDeviceId = usbDev.deviceId
    usbSampleRate = sampleRateHz
    usbChannelCount = channelCount
    usbSelectedAlt = selectedAlt
    usbWireBits = selectedWireBits
    usbInputEncoding = encoding
    isUsingUserspaceUsb = true
    val v = targetVolume
    lastAppliedGain = v * v
    ensureKeepAlivePlaying()
    return true
  }

  private fun tryOpenDirectTrack(
    sampleRateHz: Int,
    channelCount: Int,
    encoding: Int,
  ): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    val ctx = context ?: return false
    val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    val usbSink = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
      it.isSink && (it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET)
    }

    val usbBitPerfect = usbBitPerfectOutput ?: UsbBitPerfectOutput(audioManager).also { usbBitPerfectOutput = it }
    val attrs = AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_MEDIA)
      .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
      .build()
    val trackStream = DirectTrackStream(attrs, usbBitPerfect)
    val wireEncoding = when (encoding) {
      InternalDirectStream.ENC_I16 -> InternalDirectStream.ENC_I16
      InternalDirectStream.ENC_I32 -> InternalDirectStream.ENC_I32
      else -> InternalDirectStream.ENC_I24
    }

    if (!trackStream.open(
        rateHz = sampleRateHz,
        channels = channelCount,
        wireEncoding = wireEncoding,
        preferredUsbDevice = usbSink,
        requestBitPerfectMixer = usbSink != null,
      )
    ) {
      trackStream.release()
      return false
    }

    if (trackStream.probeDirect() != true) {
      trackStream.release()
      return false
    }

    trackStream.play()
    activeDirectTrack = trackStream
    return true
  }

  /**
   * Writes raw PCM frames from [buffer] into the active direct stream.
   */
  fun write(buffer: ByteBuffer, inputEncoding: Int, inputChannels: Int): Int {
    activeUsbStream?.let { usbStream ->
      val remaining = buffer.remaining()
      if (remaining <= 0) return 0
      val targetLinear = targetVolume
      val targetGain = targetLinear * targetLinear
      val startGain = lastAppliedGain
      lastAppliedGain = targetGain
      if (inputEncoding == InternalDirectStream.ENC_FLOAT) {
        val floatCount = remaining / 4
        if (floatCount <= 0) return 0
        val floats = if (usbFloatScratch.size == floatCount) usbFloatScratch else FloatArray(floatCount).also { usbFloatScratch = it }
        buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
        buffer.position(buffer.position() + floatCount * 4)
        if (targetGain <= 0.0001f && startGain <= 0.0001f) {
          floats.fill(0f)
        } else if (targetGain < 0.9999f || startGain < 0.9999f) {
          val frames = (floatCount / inputChannels.coerceAtLeast(1)).coerceAtLeast(1)
          val step = (targetGain - startGain) / frames
          var f = 0
          var idx = 0
          while (idx < floatCount) {
            val g = startGain + step * f
            for (c in 0 until inputChannels.coerceAtLeast(1)) {
              if (idx < floatCount) {
                floats[idx] *= g
                idx++
              }
            }
            f++
          }
        }
        usbStream.write(floats)
        return floatCount * 4
      }
      val androidEncoding = when (inputEncoding) {
        InternalDirectStream.ENC_I16 -> AudioFormat.ENCODING_PCM_16BIT
        InternalDirectStream.ENC_I24 -> AudioFormat.ENCODING_PCM_24BIT_PACKED
        InternalDirectStream.ENC_I32 -> AudioFormat.ENCODING_PCM_32BIT
        else -> AudioFormat.ENCODING_PCM_16BIT
      }
      val payload = if (usbScratchBytes.size == remaining) usbScratchBytes else ByteArray(remaining).also { usbScratchBytes = it }
      buffer.get(payload, 0, remaining)
      applyUsbPcmVolume(payload, remaining, inputEncoding, inputChannels, startGain, targetGain)
      usbStream.writeRaw(payload, androidEncoding)
      return remaining
    }

    activeDirectTrack?.let { trackStream ->
      val before = buffer.position()
      return if (trackStream.write(buffer, inputEncoding, inputChannels)) {
        buffer.position() - before
      } else {
        0
      }
    }

    val stream = activeStream ?: return 0
    return stream.write(buffer, inputEncoding, inputChannels)
  }

  fun flush() {
    activeUsbStream?.flush()
    activeDirectTrack?.flush()
    activeStream?.flush()
  }

  /**
   * Releases the userspace USB DAC interfaces back to the Linux kernel driver (`snd-usb-audio`)
   * when paused so browsers, YouTube, Telegram, and phone calls immediately get audio output
   * through the DAC. Suppresses transient [UsbDacMonitor] unplug/replug callbacks.
   */
  fun releaseUsbForPause() {
    suppressDacEventsUntilMs = SystemClock.elapsedRealtime() + 2_500L
    closeUsbOnly(immediate = true)
    activeDirectTrack?.pause()
    activeStream?.pause()
  }

  fun pause() {
    // Drain URBs so urbsInFlight returns to 0 and subsequent resume()/start() succeeds.
    activeUsbStream?.drain()
    pauseKeepAlive()
    activeDirectTrack?.pause()
    activeStream?.pause()
  }

  fun resume() {
    activeUsbStream?.let { usbStream ->
      if (usbStream.start()) {
        ensureKeepAlivePlaying()
      }
    }
    activeDirectTrack?.play()
    activeStream?.start()
  }

  fun isActive(): Boolean = activeUsbStream != null || activeDirectTrack != null || activeStream != null

  /** Returns true while the active direct output stream is open and not disconnected. */
  fun isStreamAlive(): Boolean {
    activeUsbStream?.let { return it.isAlive }
    activeDirectTrack?.let { return it.isAlive() }
    val stream = activeStream ?: return false
    val counters = stream.counters()
    return counters.size >= 4 && counters[3] == 1L
  }

  /** Returns the number of frames currently buffered in the active direct output. */
  fun bufferedFrames(): Long {
    if (activeUsbStream != null) return 0L
    activeDirectTrack?.let { return if (it.hasPendingData()) 1L else 0L }
    val stream = activeStream ?: return 0L
    val counters = stream.counters()
    return if (counters.size >= 2) counters[1].coerceAtLeast(0L) else 0L
  }

  /**
   * Drains in-flight URBs while keeping the USB device and stream open so the next track can
   * start almost instantly without re-opening `usbdevfs`.
   */
  fun prepareForReuse() {
    activeUsbStream?.drain()
    releaseNonUsbBackends()
  }

  private fun resetUsbCache() {
    activeUsbStream = null
    activeUsbDevice = null
    usbDeviceId = -1
    usbSampleRate = -1
    usbChannelCount = -1
    usbSelectedAlt = -1
    usbWireBits = -1
    isUsingUserspaceUsb = false
  }

  private fun ensureKeepAlivePlaying() {
    runCatching {
      val existing = keepAliveTrack
      if (existing != null && existing.state == AudioTrack.STATE_INITIALIZED) {
        if (existing.playState != AudioTrack.PLAYSTATE_PLAYING) {
          existing.play()
        }
        return
      }
      releaseKeepAlive()
      val byteCount = KEEP_ALIVE_FRAMES * 2
      val track = AudioTrack.Builder()
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build(),
        )
        .setAudioFormat(
          AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(KEEP_ALIVE_SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build(),
        )
        .setBufferSizeInBytes(byteCount)
        .setTransferMode(AudioTrack.MODE_STATIC)
        .build()
      if (track.state == AudioTrack.STATE_UNINITIALIZED) {
        Log.w(TAG, "Keep-alive AudioTrack failed to initialize (STATE_UNINITIALIZED)")
        track.release()
        return
      }
      val keepAlivePcm = ByteArray(byteCount)
      var frame = 0
      while (frame < KEEP_ALIVE_FRAMES) {
        // Alternating ±1 LSB (~-90 dBFS, scaled by 0.01f => ~-130 dBFS, completely inaudible)
        // so HyperOS/MIUI/ColorOS mute & silence detectors keep treating this app as active audio.
        val sample = if ((frame and 1) == 0) 1 else -1
        keepAlivePcm[frame * 2] = (sample and 0xFF).toByte()
        keepAlivePcm[frame * 2 + 1] = ((sample shr 8) and 0xFF).toByte()
        frame++
      }
      // For MODE_STATIC, state starts as STATE_NO_STATIC_DATA (2) until write() populates data.
      val written = track.write(keepAlivePcm, 0, byteCount)
      if (written <= 0 || track.state != AudioTrack.STATE_INITIALIZED) {
        Log.w(TAG, "Keep-alive AudioTrack write failed: written=$written state=${track.state}")
        track.release()
        return
      }
      val loopRes = track.setLoopPoints(0, KEEP_ALIVE_FRAMES, -1)
      track.setVolume(0.01f)
      track.play()
      keepAliveTrack = track
      Log.i(
        TAG,
        "Keep-alive AudioTrack STARTED: session=${track.audioSessionId} " +
          "state=${track.state} playState=${track.playState} loopRes=$loopRes",
      )
    }.onFailure {
      Log.w(TAG, "Failed to start silent keep-alive AudioTrack", it)
    }
  }

  private fun pauseKeepAlive() {
    runCatching {
      val track = keepAliveTrack ?: return
      if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
        track.pause()
      }
    }
  }

  private fun releaseKeepAlive() {
    runCatching {
      val track = keepAliveTrack ?: return
      keepAliveTrack = null
      if (track.state == AudioTrack.STATE_INITIALIZED && track.playState == AudioTrack.PLAYSTATE_PLAYING) {
        track.stop()
      }
      track.release()
    }
  }

  private fun closeUsbOnly(immediate: Boolean = false) {
    isUsingUserspaceUsb = false
    releaseKeepAlive()
    val dev = activeUsbDevice
    activeUsbStream?.let { usbStream ->
      val closed = AtomicBoolean(false)
      val onClosed = {
        if (closed.compareAndSet(false, true)) runCatching { dev?.closeDevice() }
      }
      runCatching {
        if (immediate) {
          usbStream.releaseNow(onClosed)
        } else {
          usbStream.release(onClosed)
        }
      }
      if (closed.compareAndSet(false, true)) runCatching { dev?.closeDevice() }
    } ?: run {
      runCatching { dev?.closeDevice() }
    }
    resetUsbCache()
  }

  private fun releaseNonUsbBackends() {
    activeDirectTrack?.release()
    activeDirectTrack = null

    activeStream?.close()
    activeStream = null
  }

  fun close() {
    closeUsbOnly()
    releaseNonUsbBackends()
  }

  private fun applyUsbPcmVolume(
    payload: ByteArray,
    length: Int,
    encoding: Int,
    channels: Int,
    startGain: Float,
    targetGain: Float,
  ) {
    // At 100% volume keep exact original PCM bytes untouched (true bit-perfect passthrough).
    if (startGain >= 0.9999f && targetGain >= 0.9999f) return
    if (startGain <= 0.0001f && targetGain <= 0.0001f) {
      payload.fill(0, 0, length)
      return
    }
    val ch = channels.coerceAtLeast(1)
    when (encoding) {
      InternalDirectStream.ENC_I16 -> {
        val totalSamples = length / 2
        val frames = (totalSamples / ch).coerceAtLeast(1)
        val step = (targetGain - startGain) / frames
        var sampleIdx = 0
        var frameIdx = 0
        while (sampleIdx < totalSamples) {
          val g = startGain + step * frameIdx
          for (c in 0 until ch) {
            if (sampleIdx >= totalSamples) break
            val off = sampleIdx * 2
            val s = (payload[off + 1].toInt() shl 8) or (payload[off].toInt() and 0xFF)
            val scaled = (s * g).toInt().coerceIn(-32768, 32767)
            payload[off] = (scaled and 0xFF).toByte()
            payload[off + 1] = ((scaled shr 8) and 0xFF).toByte()
            sampleIdx++
          }
          frameIdx++
        }
      }
      InternalDirectStream.ENC_I24 -> {
        val totalSamples = length / 3
        val frames = (totalSamples / ch).coerceAtLeast(1)
        val step = (targetGain - startGain) / frames
        var sampleIdx = 0
        var frameIdx = 0
        while (sampleIdx < totalSamples) {
          val g = startGain + step * frameIdx
          for (c in 0 until ch) {
            if (sampleIdx >= totalSamples) break
            val off = sampleIdx * 3
            val s =
              (payload[off + 2].toInt() shl 16) or
                ((payload[off + 1].toInt() and 0xFF) shl 8) or
                (payload[off].toInt() and 0xFF)
            val scaled = (s * g).toInt().coerceIn(-8388608, 8388607)
            payload[off] = (scaled and 0xFF).toByte()
            payload[off + 1] = ((scaled shr 8) and 0xFF).toByte()
            payload[off + 2] = ((scaled shr 16) and 0xFF).toByte()
            sampleIdx++
          }
          frameIdx++
        }
      }
      InternalDirectStream.ENC_I32 -> {
        val totalSamples = length / 4
        val frames = (totalSamples / ch).coerceAtLeast(1)
        val startD = startGain.toDouble()
        val stepD = (targetGain.toDouble() - startD) / frames
        var sampleIdx = 0
        var frameIdx = 0
        while (sampleIdx < totalSamples) {
          val g = startD + stepD * frameIdx
          for (c in 0 until ch) {
            if (sampleIdx >= totalSamples) break
            val off = sampleIdx * 4
            val s =
              (payload[off].toInt() and 0xFF) or
                ((payload[off + 1].toInt() and 0xFF) shl 8) or
                ((payload[off + 2].toInt() and 0xFF) shl 16) or
                (payload[off + 3].toInt() shl 24)
            val scaled = (s.toDouble() * g).toLong()
              .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
            payload[off] = (scaled and 0xFF).toByte()
            payload[off + 1] = ((scaled shr 8) and 0xFF).toByte()
            payload[off + 2] = ((scaled shr 16) and 0xFF).toByte()
            payload[off + 3] = ((scaled shr 24) and 0xFF).toByte()
            sampleIdx++
          }
          frameIdx++
        }
      }
    }
  }

  companion object {
    private const val TAG = "BitPerfectAudioManager"
    private const val USB_BUFFER_MS = 72
    private const val PLL_SETTLE_MS = 10L
    private const val KEEP_ALIVE_SAMPLE_RATE = 48_000
    private const val KEEP_ALIVE_FRAMES = 4_800

    /**
     * Suppresses transient USB device remove/add callbacks triggered by releasing/re-claiming
     * interfaces on pause/resume so [UsbDacMonitor] does not falsely treat it as an unplug.
     */
    @Volatile
    var suppressDacEventsUntilMs: Long = 0L
  }
}
