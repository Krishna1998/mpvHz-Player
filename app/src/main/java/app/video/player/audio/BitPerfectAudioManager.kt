package app.video.player.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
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
  private var usbInputEncoding: Int = InternalDirectStream.ENC_I16
  private var usbScratchBytes: ByteArray = ByteArray(0)
  private var usbFloatScratch: FloatArray = FloatArray(0)

  @Volatile
  var isUsingUserspaceUsb: Boolean = false
    private set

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
    close()

    if (tryOpenUserspaceUsb(sampleRateHz, channelCount, encoding)) {
      return true
    }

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
    val usbDev = usbAudio.findUsbAudioDevice() ?: return false
    if (!usbAudio.hasPermission(usbDev)) return false

    val info = usbAudio.openDevice(usbDev) ?: return false
    fun failAndClose(): Boolean {
      runCatching { usbAudio.closeDevice() }
      return false
    }

    // Query supported hardware rates first so dual-crystal UAC2 DACs populate clockSourceRateMap
    // before we issue SET_CUR.
    val supportedRates = runCatching { usbAudio.querySupportedSampleRates() }.getOrDefault(emptyList())
    if (supportedRates.isNotEmpty() && sampleRateHz !in supportedRates) {
      Log.w(TAG, "USB DAC does not support ${sampleRateHz}Hz (supported=$supportedRates); falling back")
      return failAndClose()
    }

    val targetBits = when (encoding) {
      InternalDirectStream.ENC_I24,
      InternalDirectStream.ENC_I32,
      InternalDirectStream.ENC_FLOAT -> 24
      else -> 16
    }
    val (altSetting, wireBits) = usbAudio.findAltSetting(targetBits, sampleRateHz, channelCount)
    val selectedAlt = if (altSetting > 0) altSetting else info.bestAltSetting
    val selectedWireBits = if (altSetting > 0) wireBits else info.bestBitDepth
    // Use endpoint descriptors for the SELECTED alt setting (not bestAltSetting) so packet size,
    // bInterval, and feedback endpoint always match 16-bit non-FLAC and 24/32-bit FLAC tracks.
    val ep = usbAudio.getEndpointsForAlt(selectedAlt)

    // UAC2 spec: set sample rate while on zero-bandwidth alt=0 and let the PLL settle.
    runCatching { usbAudio.setAltSetting(0) }
    var rateSetOk = runCatching { usbAudio.setSampleRate(sampleRateHz) }.getOrDefault(false)
    if (rateSetOk) {
      runCatching { Thread.sleep(20L) }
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
      return false
    }

    val altOk = runCatching { usbAudio.setAltSetting(selectedAlt) }.getOrDefault(false) ||
      stream.setAltSetting(selectedAlt)
    if (!altOk) {
      val closed = AtomicBoolean(false)
      stream.release { if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() } }
      if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() }
      return false
    }

    // Some UAC1 DACs only accept endpoint SET_CUR after the streaming alt setting is active.
    if (!rateSetOk) {
      rateSetOk = runCatching { usbAudio.setSampleRate(sampleRateHz) }.getOrDefault(false)
      if (!rateSetOk) {
        Log.w(TAG, "USB DAC SET_CUR failed for ${sampleRateHz}Hz (DAC may auto-detect)")
      } else {
        runCatching { Thread.sleep(20L) }
      }
    }

    if (!stream.setSampleRate(sampleRateHz, info.clockSourceId) || !stream.start()) {
      val closed = AtomicBoolean(false)
      stream.release { if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() } }
      if (closed.compareAndSet(false, true)) runCatching { usbAudio.closeDevice() }
      return false
    }

    Log.i(
      TAG,
      "Userspace USB DAC active: ${usbDev.productName} ${sampleRateHz}Hz ${selectedWireBits}bit " +
        "alt=$selectedAlt epOut=0x${(ep?.endpointOut ?: info.endpointOutAddress).toString(16)} " +
        "maxPkt=${ep?.maxPacketSize ?: info.maxPacketSize} rateSetOk=$rateSetOk",
    )
    activeUsbDevice = usbAudio
    activeUsbStream = stream
    usbInputEncoding = encoding
    isUsingUserspaceUsb = true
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
      if (inputEncoding == InternalDirectStream.ENC_FLOAT) {
        val floatCount = remaining / 4
        if (floatCount <= 0) return 0
        val floats = if (usbFloatScratch.size == floatCount) usbFloatScratch else FloatArray(floatCount).also { usbFloatScratch = it }
        buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
        buffer.position(buffer.position() + floatCount * 4)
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

  fun pause() {
    // Drain URBs so urbsInFlight returns to 0 and subsequent resume()/start() succeeds.
    activeUsbStream?.drain()
    activeDirectTrack?.pause()
    activeStream?.pause()
  }

  fun resume() {
    activeUsbStream?.start()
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

  fun close() {
    isUsingUserspaceUsb = false
    activeUsbStream?.let { usbStream ->
      val dev = activeUsbDevice
      val closed = AtomicBoolean(false)
      runCatching {
        usbStream.release {
          if (closed.compareAndSet(false, true)) runCatching { dev?.closeDevice() }
        }
      }
      if (closed.compareAndSet(false, true)) runCatching { dev?.closeDevice() }
    }
    activeUsbStream = null
    activeUsbDevice = null

    activeDirectTrack?.release()
    activeDirectTrack = null

    activeStream?.close()
    activeStream = null
  }

  private companion object {
    const val TAG = "BitPerfectAudioManager"
    const val USB_BUFFER_MS = 120
  }
}
