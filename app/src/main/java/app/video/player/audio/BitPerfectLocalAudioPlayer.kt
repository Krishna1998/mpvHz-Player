package app.video.player.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Decodes local lossless audio files (FLAC, WAV, ALAC, etc.) via [MediaExtractor] +
 * [MediaCodec] and streams raw PCM directly to [BitPerfectAudioManager] without
 * Android AudioFlinger resampling.
 */
class BitPerfectLocalAudioPlayer(
  context: Context? = null,
  private val bitPerfectManager: BitPerfectAudioManager = BitPerfectAudioManager(context),
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var playbackJob: Job? = null
  private val isPaused = AtomicBoolean(false)

  fun play(
    filePath: String,
    onError: (Throwable) -> Unit = {},
    onCompleted: () -> Unit = {},
  ) {
    stop()
    isPaused.set(false)
    playbackJob = scope.launch {
      var extractor: MediaExtractor? = null
      var codec: MediaCodec? = null
      try {
        extractor = MediaExtractor().apply { setDataSource(filePath) }
        val audioTrackIndex = (0 until extractor.trackCount).firstOrNull { index ->
          extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("No audio track found in $filePath")

        extractor.selectTrack(audioTrackIndex)
        val format = extractor.getTrackFormat(audioTrackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Missing MIME type")
        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var directEncoding = resolveDirectEncoding(format)

        codec = MediaCodec.createDecoderByType(mime).apply {
          configure(format, null, null, 0)
          start()
        }

        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var streamOpened = false
        var reusableDirectBuf: ByteBuffer? = null

        fun ensureDirectStreamOpen(targetFormat: MediaFormat) {
          val newRate = targetFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
          val newChannels = targetFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
          val newEncoding = resolveDirectEncoding(targetFormat)
          if (!streamOpened || newRate != sampleRate || newChannels != channelCount || newEncoding != directEncoding) {
            sampleRate = newRate
            channelCount = newChannels
            directEncoding = newEncoding
            if (!bitPerfectManager.open(sampleRate, channelCount, directEncoding)) {
              error("Failed to open bit-perfect direct stream ($sampleRate Hz, $channelCount ch)")
            }
            streamOpened = true
          }
        }

        while (isActive && !outputDone) {
          if (isPaused.get()) {
            Thread.sleep(20)
            continue
          }

          if (!inputDone) {
            val inputIndex = codec.dequeueInputBuffer(10_000)
            if (inputIndex >= 0) {
              val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
              val sampleSize = extractor.readSampleData(inputBuffer, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                extractor.advance()
              }
            }
          }

          val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)
          if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            ensureDirectStreamOpen(codec.outputFormat)
          } else if (outputIndex >= 0) {
            if (!streamOpened) {
              ensureDirectStreamOpen(runCatching { codec.outputFormat }.getOrDefault(format))
            }
            val outputBuffer = codec.getOutputBuffer(outputIndex)
            if (outputBuffer != null && bufferInfo.size > 0) {
              val existing = reusableDirectBuf
              val directBuf =
                if (existing != null && existing.capacity() >= bufferInfo.size) {
                  existing.clear()
                  existing
                } else {
                  ByteBuffer.allocateDirect(bufferInfo.size).also { reusableDirectBuf = it }
                }
              outputBuffer.position(bufferInfo.offset)
              outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
              directBuf.put(outputBuffer)
              directBuf.flip()
              while (directBuf.hasRemaining() && isActive) {
                if (isPaused.get()) {
                  Thread.sleep(20)
                  continue
                }
                if (!bitPerfectManager.isStreamAlive()) {
                  error("Bit-perfect direct stream disconnected")
                }
                val written = bitPerfectManager.write(directBuf, directEncoding, channelCount)
                if (written <= 0) Thread.sleep(2)
              }
            }
            codec.releaseOutputBuffer(outputIndex, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
        }

        if (outputDone) {
          // Wait for the native lock-free ring buffer to finish draining before closing the stream.
          val drainDeadlineMs = System.currentTimeMillis() + 1_500L
          while (
            isActive &&
            bitPerfectManager.isStreamAlive() &&
            bitPerfectManager.bufferedFrames() > 0L &&
            System.currentTimeMillis() < drainDeadlineMs
          ) {
            Thread.sleep(10)
          }
          onCompleted()
        }
      } catch (t: Throwable) {
        onError(t)
      } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        bitPerfectManager.close()
      }
    }
  }

  fun pause() {
    isPaused.set(true)
    bitPerfectManager.pause()
  }

  fun resume() {
    isPaused.set(false)
    bitPerfectManager.resume()
  }

  fun stop() {
    playbackJob?.cancel()
    playbackJob = null
    bitPerfectManager.close()
  }

  private fun resolveDirectEncoding(format: MediaFormat): Int {
    val pcmEncoding =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
        format.containsKey(MediaFormat.KEY_PCM_ENCODING)
      ) {
        format.getInteger(MediaFormat.KEY_PCM_ENCODING)
      } else {
        AudioFormat.ENCODING_PCM_16BIT
      }
    return when (pcmEncoding) {
      AudioFormat.ENCODING_PCM_FLOAT -> InternalDirectStream.ENC_FLOAT
      AudioFormat.ENCODING_PCM_32BIT -> InternalDirectStream.ENC_I32
      AudioFormat.ENCODING_PCM_24BIT_PACKED -> InternalDirectStream.ENC_I24
      else -> InternalDirectStream.ENC_I16
    }
  }
}
