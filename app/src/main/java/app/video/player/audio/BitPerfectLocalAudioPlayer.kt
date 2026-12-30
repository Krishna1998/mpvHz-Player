package app.video.player.audio

import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    val bitDepth: Int? = null,
    val isUsingUserspaceUsb: Boolean,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val audioManager = context?.applicationContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val powerManager = context?.applicationContext?.getSystemService(Context.POWER_SERVICE) as? PowerManager
  private var wakeLock: PowerManager.WakeLock? = null
  @Volatile private var playbackJob: Job? = null
  @Volatile private var lastStoppedJob: Job? = null
  @Volatile private var activeJobKeepWarm: AtomicBoolean? = null
  private val isPaused = AtomicBoolean(false)
  private val pendingSeekUs = AtomicLong(-1L)

  val isUsingUserspaceUsb: Boolean
    get() = bitPerfectManager.isUsingUserspaceUsb

  val volumeModeLabel: String
    get() = bitPerfectManager.volumeModeLabel

  fun setVolume(volume: Float) {
    bitPerfectManager.setVolume(volume)
  }

  private fun updateWakeLock(hold: Boolean) {
    runCatching {
      if (hold) {
        val lock = wakeLock ?: powerManager
          ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HorizonPlayer:BitPerfectUsb")
          ?.apply { setReferenceCounted(false) }
          ?.also { wakeLock = it }
        if (lock != null && !lock.isHeld) {
          lock.acquire(WAKE_LOCK_TIMEOUT_MS)
        }
      } else {
        wakeLock?.let { if (it.isHeld) it.release() }
      }
    }
  }

  private fun syncSystemVolume() {
    val manager = audioManager ?: return
    val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    if (max <= 0) return
    val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
    bitPerfectManager.setVolume(current.toFloat() / max.toFloat())
  }

  fun play(
    filePath: String,
    startPaused: Boolean = false,
    startPositionMs: Long = 0L,
    onMetadata: (PreparedInfo) -> Unit = {},
    onPrepared: (PreparedInfo) -> Unit = {},
    onProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onError: (Throwable) -> Unit = {},
    onCompleted: () -> Unit = {},
  ) {
    BitPerfectFlightRecorder.init(context)
    val scheme =
      when {
        filePath.startsWith("content://", ignoreCase = true) -> "content"
        filePath.startsWith("fd://", ignoreCase = true) -> "fd"
        filePath.startsWith("file://", ignoreCase = true) -> "file"
        else -> "path"
      }
    BitPerfectFlightRecorder.record(
      "player:play scheme=$scheme path=${filePath.substringAfterLast('/').take(40)} paused=$startPaused posMs=$startPositionMs",
    )
    val previousJob = playbackJob ?: lastStoppedJob
    val previousKeepWarm = activeJobKeepWarm
    previousKeepWarm?.set(true)
    val jobKeepWarm = AtomicBoolean(false)
    activeJobKeepWarm = jobKeepWarm
    playbackJob?.cancel()
    isPaused.set(startPaused)
    pendingSeekUs.set(if (startPositionMs > 0L) startPositionMs * 1000L else -1L)
    playbackJob = scope.launch {
      // Wait for the previous stream to drain its URBs before starting the next track.
      previousJob?.join()
      if (!isActive) return@launch
      runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) }

      var extractor: MediaExtractor? = null
      var pfd: android.os.ParcelFileDescriptor? = null
      var codec: MediaCodec? = null
      var pendingError: Throwable? = null
      try {
        extractor = MediaExtractor().apply {
          if (filePath.startsWith("content://", ignoreCase = true)) {
            val ctx = context ?: error("Context required for content:// URI playback")
            val uri = Uri.parse(filePath)
            val openedFd =
              runCatching { ctx.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
            if (openedFd != null) {
              pfd = openedFd
              val fdOk =
                runCatching {
                  setDataSource(openedFd.fileDescriptor)
                  true
                }.getOrDefault(false)
              if (!fdOk) {
                runCatching { openedFd.close() }
                pfd = null
                val realPath =
                  runCatching {
                    ctx.contentResolver
                      .query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)
                      ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
                      }
                  }.getOrNull()
                if (realPath != null && java.io.File(realPath).isFile) {
                  setDataSource(realPath)
                } else {
                  setDataSource(ctx, uri, null)
                }
              }
            } else {
              val realPath =
                runCatching {
                  ctx.contentResolver
                    .query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DATA), null, null, null)
                    ?.use { cursor ->
                      if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
                    }
                }.getOrNull()
              if (realPath != null && java.io.File(realPath).isFile) {
                setDataSource(realPath)
              } else {
                setDataSource(ctx, uri, null)
              }
            }
          } else if (filePath.startsWith("fd://", ignoreCase = true)) {
            val rawFd = filePath.removePrefix("fd://").trim().toIntOrNull()
              ?: error("Invalid fd:// URI: $filePath")
            // Duplicate the descriptor so closing pfd in finally never closes the caller's fd
            // (libmpv fallback may still need to consume the original fd:// handle).
            val dupPfd = android.os.ParcelFileDescriptor.fromFd(rawFd)
            pfd = dupPfd
            setDataSource(dupPfd.fileDescriptor)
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
        val extractorDurationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
          (format.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
        } else {
          0L
        }
        // Fragmented AAC/M4A files (e.g. cached YouTube audio) often report only 0-1s in
        // MediaExtractor's track header; fall back to MediaMetadataRetriever for the real length.
        val durationMs =
          if (extractorDurationMs > 1_500L) {
            extractorDurationMs
          } else {
            val mmrDurationMs =
              runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                  if (filePath.startsWith("content://", ignoreCase = true)) {
                    mmr.setDataSource(context, Uri.parse(filePath))
                  } else {
                    val cleanPath = if (filePath.startsWith("file://", ignoreCase = true)) {
                      Uri.parse(filePath).path ?: filePath.removePrefix("file://")
                    } else {
                      filePath
                    }
                    mmr.setDataSource(cleanPath)
                  }
                  mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                } finally {
                  runCatching { mmr.release() }
                }
              }.getOrDefault(0L)
            maxOf(extractorDurationMs, mmrDurationMs)
          }
        var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var directEncoding = resolveDirectEncoding(format)
        val sourceBitDepth = resolveSourceBitDepth(format, directEncoding, mime)
        val codecName = mimeToCodecName(mime, sourceBitDepth)

        // Emit codec, sample rate, channels, bit depth, and duration immediately so the player UI
        // shows them without waiting for MediaCodec startup or USB device open.
        onMetadata(
          PreparedInfo(
            sampleRateHz = sampleRate,
            channelCount = channelCount,
            encoding = directEncoding,
            durationMs = durationMs,
            codecName = codecName,
            formatLabel = encodingToFormatLabel(directEncoding),
            bitDepth = sourceBitDepth,
            isUsingUserspaceUsb = bitPerfectManager.isUsingUserspaceUsb,
          ),
        )

        val initialSeekUs = pendingSeekUs.getAndSet(-1L)
        var dropOutputBeforeUs = -1L
        var droppedLeadInCount = 0
        if (initialSeekUs > 0L) {
          seekExtractorAccurately(extractor, initialSeekUs, mime)
          dropOutputBeforeUs = (initialSeekUs - 50_000L).coerceAtLeast(0L)
          onProgress(initialSeekUs / 1000L, durationMs)
        }

        codec = MediaCodec.createDecoderByType(mime).apply {
          configure(format, null, null, 0)
          start()
        }

        val bufferInfo = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        var hasQueuedInput = false
        var streamOpened = false
        var streamPaused = false
        var streamReleasedForPause = false
        var preparedNotified = false
        var reusableDirectBuf: ByteBuffer? = null
        var lastProgressEmitMs = 0L
        var lastVolumeSyncMs = 0L
        syncSystemVolume()

        fun ensureDirectStreamOpen(targetFormat: MediaFormat) {
          val newRate = targetFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
          val newChannels = targetFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
          val newEncoding = resolveDirectEncoding(targetFormat)
          if (isPaused.get() && !streamOpened) {
            sampleRate = newRate
            channelCount = newChannels
            directEncoding = newEncoding
            streamPaused = true
            streamReleasedForPause = true
          } else if (!streamOpened || streamReleasedForPause || newRate != sampleRate || newChannels != channelCount || newEncoding != directEncoding) {
            sampleRate = newRate
            channelCount = newChannels
            directEncoding = newEncoding
            syncSystemVolume()
            var opened = bitPerfectManager.open(sampleRate, channelCount, directEncoding)
            val retryDelaysMs = longArrayOf(300L, 500L)
            for ((idx, delayMs) in retryDelaysMs.withIndex()) {
              if (opened || !isActive) break
              // USB DAC re-enumeration / kernel interface handoff after disconnect or rapid resume
              // can lag up to ~800ms; retry cleanly without delaying the happy path.
              BitPerfectFlightRecorder.record("open:retry attempt=${idx + 1} delayMs=$delayMs rate=$sampleRate ch=$channelCount")
              try { Thread.sleep(delayMs) } catch (_: InterruptedException) { break }
              if (isActive) {
                opened = bitPerfectManager.open(sampleRate, channelCount, directEncoding)
              }
            }
            if (!opened) {
              error("Failed to open bit-perfect direct stream ($sampleRate Hz, $channelCount ch)")
            }
            if (isPaused.get()) {
              if (bitPerfectManager.isUsingUserspaceUsb) {
                bitPerfectManager.releaseUsbForPause()
                streamReleasedForPause = true
              } else {
                bitPerfectManager.pause()
                streamReleasedForPause = false
              }
              updateWakeLock(false)
              streamPaused = true
            } else {
              updateWakeLock(true)
              streamPaused = false
              streamReleasedForPause = false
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
                bitDepth = sourceBitDepth,
                isUsingUserspaceUsb = bitPerfectManager.isUsingUserspaceUsb,
              ),
            )
          }
        }

        fun syncPauseState() {
          if (jobKeepWarm.get()) return
          val wantPaused = isPaused.get()
          if (!streamOpened && !streamReleasedForPause) return
          if (wantPaused && !streamPaused) {
            if (bitPerfectManager.isUsingUserspaceUsb) {
              // Release the USB DAC back to snd-usb-audio so other apps (YouTube/browser/calls)
              // immediately get sound through the DAC while paused.
              bitPerfectManager.releaseUsbForPause()
              streamReleasedForPause = true
            } else {
              bitPerfectManager.pause()
            }
            updateWakeLock(false)
            streamPaused = true
          } else if (!wantPaused && streamPaused) {
            syncSystemVolume()
            if (streamReleasedForPause) {
              if (!bitPerfectManager.open(sampleRate, channelCount, directEncoding)) {
                error("Failed to reopen bit-perfect direct stream ($sampleRate Hz, $channelCount ch)")
              }
              streamReleasedForPause = false
              streamOpened = true
            } else {
              bitPerfectManager.resume()
            }
            updateWakeLock(true)
            streamPaused = false
          }
        }

        while (isActive && !outputDone) {
          val seekUs = pendingSeekUs.getAndSet(-1L)
          if (seekUs >= 0L) {
            seekExtractorAccurately(extractor, seekUs, mime)
            dropOutputBeforeUs = if (seekUs > 0L) (seekUs - 50_000L).coerceAtLeast(0L) else -1L
            droppedLeadInCount = 0
            if (hasQueuedInput) {
              codec.flush()
              hasQueuedInput = false
            }
            if (streamOpened && !streamReleasedForPause) {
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
            val inputIndex = codec.dequeueInputBuffer(2_000)
            if (inputIndex >= 0) {
              val inputBuffer = codec.getInputBuffer(inputIndex) ?: continue
              val sampleSize = extractor.readSampleData(inputBuffer, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
              } else {
                val sampleTime = extractor.sampleTime.coerceAtLeast(0L)
                codec.queueInputBuffer(inputIndex, 0, sampleSize, sampleTime, 0)
                hasQueuedInput = true
                extractor.advance()
              }
            }
          }

          if (isPaused.get()) {
            syncPauseState()
            continue
          }

          val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 2_000)
          if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
            ensureDirectStreamOpen(codec.outputFormat)
          } else if (outputIndex >= 0) {
            if (!streamOpened) {
              ensureDirectStreamOpen(runCatching { codec.outputFormat }.getOrDefault(format))
            }
            val outputBuffer = codec.getOutputBuffer(outputIndex)
            val isEos = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
            val shouldDropLeadIn =
              dropOutputBeforeUs >= 0L &&
                !isEos &&
                droppedLeadInCount < MAX_LEAD_IN_DROPS &&
                bufferInfo.presentationTimeUs in 0L until dropOutputBeforeUs
            if (shouldDropLeadIn) {
              // Discard decoded pre-seek lead-in frames silently so resume/toggle never jumps back
              // to 0:00 or plays earlier audio after a coarse/fallback seek.
              droppedLeadInCount++
              codec.releaseOutputBuffer(outputIndex, false)
              continue
            } else if (dropOutputBeforeUs >= 0L) {
              dropOutputBeforeUs = -1L
              droppedLeadInCount = 0
            }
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
                  val wasUsb = bitPerfectManager.isUsingUserspaceUsb
                  val stateDesc = bitPerfectManager.describeStreamState()
                  BitPerfectFlightRecorder.record("player:stream_dead usb=$wasUsb state=$stateDesc")
                  if (wasUsb) {
                    error("USB DAC direct stream disconnected ($stateDesc)")
                  } else {
                    error("Direct audio stream interrupted ($stateDesc)")
                  }
                }
                val volNow = System.currentTimeMillis()
                if (volNow - lastVolumeSyncMs >= 30L) {
                  lastVolumeSyncMs = volNow
                  syncSystemVolume()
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
            if (isEos) {
              outputDone = true
            }
          }
        }

        if (outputDone && isActive) {
          // Wait for queued audio (including in-flight USB ISO URBs and direct track buffers)
          // to finish draining before signaling EOF or closing the stream.
          bitPerfectManager.drainPendingAudio(
            isCancelled = { !isActive || pendingSeekUs.get() >= 0L },
          )
          if (isActive && pendingSeekUs.get() < 0L) {
            BitPerfectFlightRecorder.record("player:eof durMs=$durationMs usb=${bitPerfectManager.isUsingUserspaceUsb}", syncToDisk = false)
            onProgress(durationMs, durationMs)
            onCompleted()
          }
        }
      } catch (t: Throwable) {
        if (t !is CancellationException) {
          BitPerfectFlightRecorder.record("player:error ${t.javaClass.simpleName}: ${t.message}")
          Log.w(TAG, "BitPerfectLocalAudioPlayer error: ${t.message}", t)
          pendingError = t
        }
      } finally {
        updateWakeLock(false)
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        runCatching { pfd?.close() }
        if (jobKeepWarm.get()) {
          BitPerfectFlightRecorder.record("player:finally_reuse")
          bitPerfectManager.prepareForReuse()
        } else {
          BitPerfectFlightRecorder.record("player:finally_close")
          bitPerfectManager.close()
        }
      }
      // Invoke onError strictly AFTER the USB DAC has been fully released back to snd-usb-audio
      // so libmpv fallback never races closeDevice() or outputs into a still-claimed/unsettled DAC.
      pendingError?.let { err ->
        onError(err)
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

  fun prepareForNextTrack() {
    BitPerfectFlightRecorder.record("player:prepare_for_next")
    activeJobKeepWarm?.set(true)
    val job = playbackJob
    playbackJob = null
    if (job != null) {
      lastStoppedJob = job
      job.cancel()
    }
  }

  fun stop() {
    BitPerfectFlightRecorder.record("player:stop")
    activeJobKeepWarm?.set(false)
    isPaused.set(true)
    val job = playbackJob
    playbackJob = null
    if (job != null) {
      lastStoppedJob = job
      job.cancel()
    }
  }

  /**
   * Stops playback, releases the USB DAC back to the kernel driver (`snd-usb-audio`), and waits
   * for teardown to complete so a fallback engine (libmpv) can immediately output to the DAC.
   */
  suspend fun stopAndAwait(timeoutMs: Long = 800L) {
    stop()
    val pending = lastStoppedJob ?: return
    withTimeoutOrNull(timeoutMs) { pending.join() }
  }

  /**
   * Seeks [extractor] reliably even on FLAC / high-res files lacking a SEEKTABLE (where Android's
   * `MediaExtractor.seekTo` silently stays at 0). Falls back to fast raw packet advancing for
   * frame-independent audio formats so Bit-Perfect resume/toggle always lands on the right second.
   */
  private fun seekExtractorAccurately(
    extractor: MediaExtractor,
    targetUs: Long,
    mime: String,
  ) {
    extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
    if (targetUs <= 500_000L) return
    var sampleUs = extractor.sampleTime
    if (sampleUs < 0L || sampleUs < targetUs - 1_500_000L) {
      extractor.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
      sampleUs = extractor.sampleTime
    }
    if (sampleUs in 0L until (targetUs - 1_500_000L) && mime.lowercase() in SELF_SYNC_AUDIO_MIMES) {
      var skipped = 0
      var lastTime = sampleUs
      var stagnantCount = 0
      while (skipped < MAX_SEEK_ADVANCE_FRAMES) {
        val t = extractor.sampleTime
        if (t < 0L || t >= targetUs - 100_000L) break
        if (!extractor.advance()) break
        skipped++
        if (t == lastTime) {
          stagnantCount++
          if (stagnantCount > 1_000) break
        } else {
          lastTime = t
          stagnantCount = 0
        }
      }
    }
  }

  private fun resolveSourceBitDepth(format: MediaFormat, encoding: Int, mime: String): Int? {
    val isLossless = mime.lowercase() in setOf("audio/flac", "audio/alac", "audio/raw", "audio/x-wav", "audio/wav")
    if (!isLossless) return null
    if (format.containsKey("bits-per-sample")) {
      runCatching { format.getInteger("bits-per-sample") }.getOrNull()?.takeIf { it in 1..64 }?.let { return it }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
      return when (format.getInteger(MediaFormat.KEY_PCM_ENCODING)) {
        AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 32
        AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
        AudioFormat.ENCODING_PCM_16BIT -> 16
        else -> null
      }
    }
    return when (encoding) {
      InternalDirectStream.ENC_FLOAT, InternalDirectStream.ENC_I32 -> 32
      InternalDirectStream.ENC_I24 -> 24
      InternalDirectStream.ENC_I16 -> 16
      else -> null
    }
  }

  private fun mimeToCodecName(mime: String, bitDepth: Int? = null): String =
    when (mime.lowercase()) {
      "audio/flac" -> "flac"
      "audio/alac" -> "alac"
      "audio/raw", "audio/x-wav", "audio/wav" -> "pcm_s${bitDepth ?: 16}le"
      "audio/mp4a-latm" -> "aac"
      "audio/mpeg" -> "mp3"
      "audio/opus" -> "opus"
      "audio/vorbis" -> "vorbis"
      "audio/ac3" -> "ac3"
      "audio/eac3" -> "eac3"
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

  private companion object {
    const val TAG = "BitPerfectLocalPlayer"
    const val WAKE_LOCK_TIMEOUT_MS = 4L * 60L * 60L * 1000L
    const val MAX_SEEK_ADVANCE_FRAMES = 100_000
    const val MAX_LEAD_IN_DROPS = 250
    val SELF_SYNC_AUDIO_MIMES = setOf(
      "audio/flac",
      "audio/mpeg",
      "audio/mp4a-latm",
      "audio/alac",
      "audio/opus",
      "audio/vorbis",
      "audio/raw",
      "audio/x-wav",
      "audio/wav",
      "audio/ac3",
      "audio/eac3",
    )
  }
}
