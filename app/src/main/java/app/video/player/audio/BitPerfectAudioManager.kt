package app.video.player.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.os.Build
import com.decent.usbaudio.UsbAudioDevice
import com.decent.usbaudio.UsbAudioStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
    val targetBits = when (encoding) {
      InternalDirectStream.ENC_I24,
      InternalDirectStream.ENC_I32,
      InternalDirectStream.ENC_FLOAT -> 24
      else -> 16
    }
    val (altSetting, wireBits) = usbAudio.findAltSetting(targetBits, sampleRateHz, channelCount)
    val selectedAlt = if (altSetting > 0) altSetting else info.bestAltSetting
    val selectedWireBits = if (altSetting > 0) wireBits else info.bestBitDepth

    val stream = UsbAudioStream(
      fd = info.fd,
      interfaceId = info.interfaceId,
      endpointOut = info.endpointOutAddress,
      endpointFeedback = info.endpointFeedbackAddress,
      sampleRate = sampleRateHz,
      channelCount = channelCount,
      bitDepth = selectedWireBits,
      maxPacketSize = info.maxPacketSize,
      dataInterval = info.dataInterval,
      feedbackPacketSize = info.feedbackPacketSize,
      feedbackInterval = info.feedbackInterval,
      continuousFeedback = UsbAudioDevice.needsContinuousFeedback(usbDev.vendorId, usbDev.productId),
    )

    if (!stream.setAltSetting(selectedAlt) || !stream.setSampleRate(sampleRateHz, info.clockSourceId) || !stream.start()) {
      stream.release { usbAudio.closeDevice() }
      return false
    }

    activeUsbDevice = usbAudio
    activeUsbStream = stream
    usbInputEncoding = encoding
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
        val floats = FloatArray(floatCount)
        buffer.order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(floats)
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
      if (usbScratchBytes.size < remaining) {
        usbScratchBytes = ByteArray(remaining)
      }
      buffer.get(usbScratchBytes, 0, remaining)
      val payload = if (remaining == usbScratchBytes.size) usbScratchBytes else usbScratchBytes.copyOf(remaining)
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
    activeUsbStream?.stop()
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
    activeUsbStream?.let { usbStream ->
      val dev = activeUsbDevice
      runCatching { usbStream.release { dev?.closeDevice() } }
    }
    activeUsbStream = null
    activeUsbDevice = null

    activeDirectTrack?.release()
    activeDirectTrack = null

    activeStream?.close()
    activeStream = null
  }
}
