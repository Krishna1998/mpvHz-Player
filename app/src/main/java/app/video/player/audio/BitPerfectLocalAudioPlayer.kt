package app.video.player.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Process
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Decodes local audio files (FLAC, WAV, ALAC, MP3, AAC, Opus, etc.) via [MediaExtractor] +
 * [MediaCodec] and streams raw PCM directly to [BitPerfectAudioManager] without
 * Android AudioFlinger resampling.
 *
 * All [bitPerfectManager] lifecycle calls (open, write, pause/drain, resume, flush, close)
 * run exclusively on the single decoder thread to prevent native USB URB races and
 * use-after-free crashes.
 */
class BitPerfectLocalAudioPlayer(
  private val context: Context? = null,
  private val bitPerfectManager: BitPerfectAudioManager = BitPerfectAudioManager(context),
) {
  data class PreparedInfo(
    val sampleRateHz: Int,
    val channelCount: Int,
    val encoding: Int,
    val durationMs: Long,
    val codecName: String,
    val formatLabel: String,
    val isUsingUserspaceUsb: Boolean,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  @Volatile private var playbackJob: Job? = null
  @Volatile private var lastStoppedJob: Job? = null
  private val isPaused = AtomicBoolean(false)
  private val pendingSeekUs = AtomicLong(-1L)

  val isUsingUserspaceUsb: Boolean
    get() = bitPerfectManager.isUsingUserspaceUsb

  fun play(
    filePath: String,
    startPaused: Boolean = false,
    startPositionMs: Long = 0L,
    onPrepared: (PreparedInfo) -> Unit = {},
    onProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onError: (Throwable) -> Unit = {},
    onCompleted: () -> Unit = {},
  ) {
    val previousJob = playbackJob ?: lastStoppedJob
    playbackJob?.cancel()
    isPaused.set(startPaused)
    pendingSeekUs.set(if (startPositionMs > 0L) startPositionMs * 1000L else -1L)
    playbackJob = scope.launch {
      // Wait for the previous stream to fully drain & close its USB handle before opening the new one.
      previousJob?.join()
      if (!isActive) return@launch
      runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

      var extractor: MediaExtractor? = null
      var codec: MediaCodec? = null
      try {
        extractor = MediaExtractor().apply {
          if (filePath.startsWith("content://", ignoreCase = true)) {
            val ctx = context ?: error("Context required for content:// URI playback")
            setDataSource(ctx, Uri.parse(filePath), null)
          } else {
            val cleanPath = if (filePath.startsWith("file://", ignoreCase = true)) {
              Uri.parse(filePath).path ?: filePath.removePrefix("file://")
            } else {
              filePath
            }
            setDataSource(cleanPath)
          }
        }
        val audioTrackIndex = (0 until extractor.trackCount).firstOrNull { index ->
          extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: error("No audio track found in $filePath")

        extractor.selectTrack(audioTrackIndex)
        val format = extractor.getTrackFormat(audioTrackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME) ?: error("Missing MIME type")
        val durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
          (format.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
        } else {
          0L
        }
        val codecName = mimeToCodecName(mime)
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
        var streamPaused = false
        var preparedNotified = false
        var reusableDirectBuf: ByteBuffer? = null
        var lastProgressEmitMs = 0L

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
            if (isPaused.get()) {
              bitPerfectManager.pause()
              streamPaused = true
            } else {
              streamPaused = false
            }
            streamOpened = true
          }
          if (!preparedNotified) {
            preparedNotified = true
            onPrepared(
              PreparedInfo(
                sampleRateHz = sampleRate,
                channelCount = channelCount,
                encoding = directEncoding,
                durationMs = durationMs,
                codecName = codecName,
                formatLabel = encodingToFormatLabel(directEncoding),
                isUsingUserspaceUsb = bitPerfectManager.isUsingUserspaceUsb,
              ),
            )
          }
        }

        fun syncPauseState() {
          if (!streamOpened) return
          val wantPaused = isPaused.get()
          if (wantPaused && !streamPaused) {
            bitPerfectManager.pause()
            streamPaused = true
          } else if (!wantPaused && streamPaused) {
            bitPerfectManager.resume()
            streamPaused = false
          }
        }

        while (isActive && !outputDone) {
          val seekUs = pendingSeekUs.getAndSet(-1L)
          if (seekUs >= 0L) {
            extractor.seekTo(seekUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            codec.flush()
            if (streamOpened) {
              bitPerfectManager.flush()
            }
            inputDone = false
            outputDone = false
            onProgress(seekUs / 1000L, durationMs)
          }

          if (isPaused.get()) {
            syncPauseState()
            Thread.sleep(20)
            continue
          }
          syncPauseState()

          if (!inputDone) {
            val inputIndex = codec.dequeueInputBuffer(10_000)
            if (inputIndex >= 0) {
              val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
              val sampleSize = extractor.readSampleData(inputBuffer, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                val sampleTime = extractor.sampleTime.coerceAtLeast(0L)
                codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTime, 0)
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
                if (pendingSeekUs.get() >= 0L) break
                if (isPaused.get()) {
                  syncPauseState()
                  Thread.sleep(20)
                  continue
                }
                syncPauseState()
                if (!bitPerfectManager.isStreamAlive()) {
                  error("Bit-perfect direct stream disconnected")
                }
                val written = bitPerfectManager.write(directBuf, directEncoding, channelCount)
                if (written <= 0) Thread.sleep(2)
              }
              val now = System.currentTimeMillis()
              if (now - lastProgressEmitMs >= 200L) {
                lastProgressEmitMs = now
                onProgress((bufferInfo.presentationTimeUs / 1000L).coerceAtLeast(0L), durationMs)
              }
            }
            codec.releaseOutputBuffer(outputIndex, false)
            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
              outputDone = true
            }
          }
        }

        if (outputDone && isActive) {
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
          onProgress(durationMs, durationMs)
          onCompleted()
        }
      } catch (t: Throwable) {
        if (t !is CancellationException) {
          onError(t)
        }
      } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        bitPerfectManager.close()
      }
    }
  }

  fun seekTo(positionMs: Long) {
    pendingSeekUs.set(positionMs.coerceAtLeast(0L) * 1000L)
  }

  fun pause() {
    isPaused.set(true)
  }

  fun resume() {
    isPaused.set(false)
  }

  fun stop() {
    isPaused.set(true)
    val job = playbackJob
    playbackJob = null
    if (job != null) {
      lastStoppedJob = job
      job.cancel()
    }
  }

  private fun mimeToCodecName(mime: String): String =
    when (mime.lowercase()) {
      "audio/flac" -> "flac"
      "audio/alac" -> "alac"
      "audio/raw" -> "pcm"
      "audio/mp4a-latm" -> "aac"
      "audio/mpeg" -> "mp3"
      "audio/opus" -> "opus"
      "audio/vorbis" -> "vorbis"
      else -> mime.substringAfter('/')
    }

  private fun encodingToFormatLabel(encoding: Int): String =
    when (encoding) {
      InternalDirectStream.ENC_FLOAT -> "float"
      InternalDirectStream.ENC_I32 -> "s32"
      InternalDirectStream.ENC_I24 -> "s24"
      else -> "s16"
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
