/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.data.youtube

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.core.app.NotificationCompat
import app.video.player.database.dao.DownloadItemDao
import app.video.player.database.entities.DownloadItemEntity
import app.video.player.domain.download.AppDownloadManager
import app.video.player.domain.download.AppDownloadStatus
import app.video.player.domain.download.DownloadLocations
import app.video.player.domain.download.DownloadSources
import app.video.player.domain.download.SimpleMkvMuxer
import app.video.player.network.awaitResponse
import app.video.player.ui.components.AppToast as Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads YouTube streams directly into public shared device storage (`Download/HorizonPlayer/YouTube`
 * or the user's configured custom Downloads location), using bounded 2 MiB CDN range chunks for every
 * format so YouTube's googlevideo CDN never rejects requests with HTTP 403.
 */
class YouTubeDownloadHelper(
  private val context: Context,
  @Suppress("UNUSED_PARAMETER") private val appDownloadManager: AppDownloadManager,
  private val downloadLocations: DownloadLocations,
  private val downloadDao: DownloadItemDao,
  okHttpClient: OkHttpClient,
) {
  companion object {
    private const val TAG = "YouTubeDownloadHelper"
    private const val CHUNK_BYTES = 2L * 1024L * 1024L
    private const val PUBLIC_SUBDIR = "HorizonPlayer/YouTube"
    private const val CHANNEL_ID = "direct_downloads"
  }

  data class LiveProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val progress: Int,
    val speedBytesPerSec: Long,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val httpClient = okHttpClient.newBuilder().build()
  private val activeJobs = ConcurrentHashMap<Long, Job>()
  private val activeCalls = ConcurrentHashMap<Long, MutableSet<Call>>()
  private val pausedIds = MutableStateFlow<Set<Long>>(emptySet())
  private val cancelledIds = ConcurrentHashMap.newKeySet<Long>()
  private val _liveProgress = MutableStateFlow<Map<Long, LiveProgress>>(emptyMap())
  val liveProgress: StateFlow<Map<Long, LiveProgress>> = _liveProgress.asStateFlow()

  fun handlesDownload(rowId: Long): Boolean = activeJobs.containsKey(rowId)

  fun isPaused(rowId: Long): Boolean = rowId in pausedIds.value

  private fun abortInFlightCalls(rowId: Long) {
    activeCalls[rowId]?.let { calls ->
      calls.toList().forEach { call ->
        runCatching { call.cancel() }
      }
      calls.clear()
    }
  }

  fun pause(rowId: Long) {
    pausedIds.update { it + rowId }
    abortInFlightCalls(rowId)
    _liveProgress.update { map ->
      val cur = map[rowId] ?: return@update map
      map + (rowId to cur.copy(speedBytesPerSec = 0L))
    }
    scope.launch {
      downloadDao.findById(rowId)?.let { cur ->
        if (cur.status == AppDownloadStatus.RUNNING.name || cur.status == AppDownloadStatus.QUEUED.name) {
          val live = _liveProgress.value[rowId]
          val pct = live?.progress ?: cur.progress
          val total = live?.totalBytes?.takeIf { it > 0L } ?: cur.totalBytes
          downloadDao.update(cur.copy(status = AppDownloadStatus.PAUSED.name, progress = pct, totalBytes = total))
          val notifId = 0x6200 + (rowId and 0x0FFF).toInt()
          updateProgressNotification(notifId, cur.title, pct, ongoing = false, summary = "Paused ($pct%)")
        }
      }
    }
  }

  fun resume(rowId: Long) {
    if (rowId in cancelledIds) return
    pausedIds.update { it - rowId }
    scope.launch {
      downloadDao.findById(rowId)?.let { cur ->
        if (cur.status == AppDownloadStatus.PAUSED.name) {
          downloadDao.update(cur.copy(status = AppDownloadStatus.RUNNING.name))
          val notifId = 0x6200 + (rowId and 0x0FFF).toInt()
          updateProgressNotification(notifId, cur.title, cur.progress, ongoing = true)
        }
      }
    }
  }

  fun cancel(rowId: Long) {
    cancelledIds.add(rowId)
    pausedIds.update { it - rowId }
    abortInFlightCalls(rowId)
    activeCalls.remove(rowId)
    activeJobs.remove(rowId)?.cancel()
    _liveProgress.update { it - rowId }
    scope.launch {
      downloadDao.findById(rowId)?.let { cur ->
        if (cur.status != AppDownloadStatus.SUCCESS.name) {
          downloadDao.update(cur.copy(status = AppDownloadStatus.CANCELLED.name))
        }
      }
      val notifId = 0x6200 + (rowId and 0x0FFF).toInt()
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      manager?.cancel(notifId)
    }
  }

  fun enqueueDownload(
    video: YouTubeVideoItem,
    quality: YouTubeQualityOption,
    captions: List<YouTubeCaptionTrack>,
  ) {
    val publicDir = resolvePublicOutputDir()
    // Truncate title FIRST so the quality label (e.g. 720p, 1080p60, Audio) is never chopped off.
    val safeTitle = sanitizeFileName(video.title).take(58).trimEnd('_', ' ').ifBlank { "youtube_${video.videoId}" }
    val safeQuality = sanitizeFileName(quality.label).take(20).ifBlank { if (quality.isAudioOnly) "Audio" else "Video" }
    val safeBaseName = "${safeTitle}_$safeQuality"
    val isSingleStream = quality.audioUrl.isNullOrBlank()
    if (!quality.isAudioOnly && !quality.isHls && isSingleStream && !isLikelyProgressiveMuxed(quality.videoUrl)) {
      showToast("Selected video has no audio track — try Retry or another quality")
      return
    }
    val isWebmPair =
      !quality.isHls &&
        !isSingleStream &&
        quality.mimeType?.contains("webm", ignoreCase = true) == true &&
        quality.audioMimeType?.contains("webm", ignoreCase = true) == true
    val ext =
      when {
        quality.isHls -> "ts"
        quality.isAudioOnly && quality.mimeType?.contains("webm", ignoreCase = true) == true -> "webm"
        quality.isAudioOnly -> "m4a"
        !isSingleStream -> if (isWebmPair) "webm" else "mp4"
        quality.mimeType?.contains("webm", ignoreCase = true) == true -> "webm"
        else -> "mp4"
      }
    val targetFile = uniqueTargetFile(publicDir, safeBaseName, ext)
    val canonicalUrl = "https://www.youtube.com/watch?v=${video.videoId}"

    scope.launch {
      val dbMutex = Mutex()
      val rowId =
        downloadDao.insert(
          DownloadItemEntity(
            url = canonicalUrl,
            dirPath = publicDir.absolutePath,
            fileName = targetFile.name,
            status = AppDownloadStatus.RUNNING.name,
            source = DownloadSources.LINK,
            title = video.title,
            posterUrl = video.thumbnailUrl,
            sourceUrl = canonicalUrl,
            isAudio = quality.isAudioOnly,
            timeQueued = System.currentTimeMillis(),
          ),
        )
      activeJobs[rowId] = coroutineContext[Job] ?: return@launch
      showToast("Downloading ${quality.label} to Download/$PUBLIC_SUBDIR...")

      val stamp = System.nanoTime()
      val tmpVideo = File(context.cacheDir, "yt_dl_v_${video.videoId}_$stamp.part")
      val tmpAudio = File(context.cacheDir, "yt_dl_a_${video.videoId}_$stamp.part")
      val tmpMuxed = File(context.cacheDir, "yt_dl_m_${video.videoId}_$stamp.$ext")
      try {
        val videoLen = AtomicLong(quality.videoContentLength.coerceAtLeast(0L))
        val audioLen = AtomicLong(if (isSingleStream) 0L else quality.audioContentLength.coerceAtLeast(0L))
        val downloadedBytes = AtomicLong(0L)
        val speedWindowStartMs = AtomicLong(android.os.SystemClock.elapsedRealtime())
        val speedWindowStartBytes = AtomicLong(0L)
        val lastSpeedBps = AtomicLong(0L)
        var lastReportedPct = -1
        var lastReportAtMs = 0L

        suspend fun updateRow(transform: (DownloadItemEntity) -> DownloadItemEntity) {
          dbMutex.withLock {
            downloadDao.findById(rowId)?.let { cur ->
              downloadDao.update(transform(cur))
            }
          }
        }

        val notifId = 0x6200 + (rowId and 0x0FFF).toInt()
        updateProgressNotification(notifId, video.title, 0, ongoing = true)
        _liveProgress.update {
          it + (rowId to LiveProgress(0L, videoLen.get() + audioLen.get(), 0, 0L))
        }

        fun reportProgress() {
          if (rowId in pausedIds.value || rowId in cancelledIds) return
          val total = videoLen.get() + audioLen.get()
          val done = downloadedBytes.get()
          val cap = if (isSingleStream) 99 else 95
          val pct = if (total > 0L) ((done * cap.toLong()) / total).toInt().coerceIn(0, cap) else 0
          val now = android.os.SystemClock.elapsedRealtime()
          val elapsedMs = now - speedWindowStartMs.get()
          if (elapsedMs >= 450L) {
            val deltaBytes = (done - speedWindowStartBytes.get()).coerceAtLeast(0L)
            val bps = (deltaBytes * 1000L) / elapsedMs.coerceAtLeast(1L)
            lastSpeedBps.set(bps)
            speedWindowStartMs.set(now)
            speedWindowStartBytes.set(done)
          }
          val significantChange = pct >= lastReportedPct + 5 || (pct == cap && pct != lastReportedPct)
          if (now - lastReportAtMs >= 300L || pct != lastReportedPct) {
            _liveProgress.update {
              if (rowId in pausedIds.value || rowId in cancelledIds) it
              else it + (rowId to LiveProgress(done, total, pct, lastSpeedBps.get()))
            }
          }
          if (pct != lastReportedPct && (significantChange || now - lastReportAtMs >= 500L)) {
            lastReportedPct = pct
            lastReportAtMs = now
            updateProgressNotification(notifId, video.title, pct, ongoing = true)
            scope.launch {
              if (rowId in pausedIds.value || rowId in cancelledIds) return@launch
              updateRow { cur ->
                if (rowId in pausedIds.value || rowId in cancelledIds ||
                  cur.status == AppDownloadStatus.SUCCESS.name ||
                  cur.status == AppDownloadStatus.FAILED.name ||
                  cur.status == AppDownloadStatus.PAUSED.name ||
                  cur.status == AppDownloadStatus.CANCELLED.name
                ) {
                  cur
                } else {
                  cur.copy(totalBytes = total, progress = pct)
                }
              }
            }
          }
        }

        var hlsSavedExt = ext
        if (quality.isHls) {
          val hlsCap = 95
          hlsSavedExt = downloadHlsToFile(
            downloadId = rowId,
            playlistUrl = quality.videoUrl,
            inlineManifest = quality.inlineHlsManifest,
            fallbackAudioPlaylistUrl = quality.audioUrl,
            targetHeight = quality.height,
            videoTmp = tmpVideo,
            audioTmp = tmpAudio,
            dest = tmpMuxed,
            userAgent = quality.userAgent,
            onProgress = { doneBytes, segDone, segTotal ->
              if (rowId in pausedIds.value || rowId in cancelledIds) return@downloadHlsToFile
              downloadedBytes.set(doneBytes)
              val pct = if (segTotal > 0) ((segDone * hlsCap) / segTotal).coerceIn(0, hlsCap) else 0
              val now = android.os.SystemClock.elapsedRealtime()
              val elapsedMs = now - speedWindowStartMs.get()
              if (elapsedMs >= 450L) {
                val deltaBytes = (doneBytes - speedWindowStartBytes.get()).coerceAtLeast(0L)
                lastSpeedBps.set((deltaBytes * 1000L) / elapsedMs.coerceAtLeast(1L))
                speedWindowStartMs.set(now)
                speedWindowStartBytes.set(doneBytes)
              }
              val estTotal = if (segDone > 0 && segTotal > 0) (doneBytes * segTotal) / segDone else doneBytes
              _liveProgress.update {
                if (rowId in pausedIds.value || rowId in cancelledIds) it
                else it + (rowId to LiveProgress(doneBytes, estTotal, pct, lastSpeedBps.get()))
              }
              if (pct != lastReportedPct && (pct >= lastReportedPct + 5 || now - lastReportAtMs >= 500L)) {
                lastReportedPct = pct
                lastReportAtMs = now
                updateProgressNotification(notifId, video.title, pct, ongoing = true)
                scope.launch {
                  if (rowId in pausedIds.value || rowId in cancelledIds) return@launch
                  updateRow { cur ->
                    if (rowId in pausedIds.value || rowId in cancelledIds ||
                      cur.status == AppDownloadStatus.SUCCESS.name ||
                      cur.status == AppDownloadStatus.FAILED.name ||
                      cur.status == AppDownloadStatus.PAUSED.name ||
                      cur.status == AppDownloadStatus.CANCELLED.name
                    ) {
                      cur
                    } else {
                      cur.copy(totalBytes = estTotal, progress = pct)
                    }
                  }
                }
              }
            },
          )
        } else if (isSingleStream) {
          downloadChunkedToFile(
            downloadId = rowId,
            url = quality.videoUrl,
            dest = tmpMuxed,
            userAgent = quality.userAgent,
            knownLength = quality.videoContentLength,
            onTotalResolved = { videoLen.set(it) },
            onBytesWritten = { delta ->
              downloadedBytes.addAndGet(delta)
              reportProgress()
            },
          )
        } else {
          coroutineScope {
            val vJob =
              async {
                downloadChunkedToFile(
                  downloadId = rowId,
                  url = quality.videoUrl,
                  dest = tmpVideo,
                  userAgent = quality.userAgent,
                  knownLength = quality.videoContentLength,
                  onTotalResolved = { videoLen.set(it) },
                  onBytesWritten = { delta ->
                    downloadedBytes.addAndGet(delta)
                    reportProgress()
                  },
                )
              }
            val aJob =
              async {
                downloadChunkedToFile(
                  downloadId = rowId,
                  url = quality.audioUrl,
                  dest = tmpAudio,
                  userAgent = quality.userAgent,
                  knownLength = quality.audioContentLength,
                  onTotalResolved = { audioLen.set(it) },
                  onBytesWritten = { delta ->
                    downloadedBytes.addAndGet(delta)
                    reportProgress()
                  },
                )
              }
            vJob.await()
            aJob.await()
          }

          val outputFormat =
            if (isWebmPair) MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
          val muxRes = runCatching { muxVideoAndAudio(tmpVideo, tmpAudio, tmpMuxed, outputFormat) }
          if (muxRes.isFailure) {
            Log.w(TAG, "MediaMuxer failed (${muxRes.exceptionOrNull()?.message}); falling back to SimpleMkvMuxer")
            tmpMuxed.delete()
            val mkvTmp = File(context.cacheDir, "yt_dl_m_${video.videoId}_$stamp.mkv")
            try {
              SimpleMkvMuxer.mux(tmpVideo, tmpAudio, mkvTmp)
              mkvTmp.copyTo(tmpMuxed, overwrite = true)
              hlsSavedExt = "mkv"
            } finally {
              runCatching { mkvTmp.delete() }
            }
          }
        }

        if (!quality.isAudioOnly && !hasAudioTrack(tmpMuxed)) {
          throw IOException("Downloaded video has no audio track — please retry or choose another quality")
        }

        val finalTargetFile =
          if (hlsSavedExt != ext) uniqueTargetFile(publicDir, safeBaseName, hlsSavedExt) else targetFile
        val mimeType =
          when (hlsSavedExt) {
            "webm" -> if (quality.isAudioOnly) "audio/webm" else "video/webm"
            "mkv" -> "video/x-matroska"
            "m4a" -> "audio/mp4"
            "ts" -> "video/mp2t"
            else -> "video/mp4"
          }
        val finalSize = tmpMuxed.length()
        val savedLocation = publishToPublicStorage(tmpMuxed, finalTargetFile, mimeType)

        if (!quality.isAudioOnly) {
          captions.firstOrNull()?.let { firstSub ->
            if (savedLocation.startsWith("/")) {
              writeSidecarSubtitle(firstSub, File(savedLocation), quality.userAgent)
            }
          }
        }

        updateRow { cur ->
          cur.copy(
            status = AppDownloadStatus.SUCCESS.name,
            progress = 100,
            totalBytes = finalSize,
            dirPath = if (savedLocation.startsWith("/")) File(savedLocation).parent ?: publicDir.absolutePath else publicDir.absolutePath,
            fileName = finalTargetFile.name,
            stagingPath = savedLocation.takeIf { it.startsWith("content://") },
            failureReason = null,
          )
        }
        updateProgressNotification(notifId, video.title, 100, ongoing = false, summary = "Saved to Download/$PUBLIC_SUBDIR")
        showToast("Saved ${finalTargetFile.name} to Download/$PUBLIC_SUBDIR")
      } catch (cancel: CancellationException) {
        withContext(NonCancellable) {
          runCatching { targetFile.delete() }
          dbMutex.withLock {
            downloadDao.findById(rowId)?.let { cur ->
              if (cur.status != AppDownloadStatus.SUCCESS.name) {
                downloadDao.update(cur.copy(status = AppDownloadStatus.CANCELLED.name))
              }
            }
          }
        }
        throw cancel
      } catch (e: Exception) {
        Log.e(TAG, "YouTube download failed", e)
        runCatching { targetFile.delete() }
        dbMutex.withLock {
          downloadDao.findById(rowId)?.let { cur ->
            downloadDao.update(
              cur.copy(
                status = AppDownloadStatus.FAILED.name,
                failureReason = e.message ?: "Download failed",
              ),
            )
          }
        }
        val notifId = 0x6200 + (rowId and 0x0FFF).toInt()
        updateProgressNotification(notifId, video.title, 0, ongoing = false, summary = e.message ?: "Download failed")
        showToast("Download failed: ${e.message ?: "Error"}")
      } finally {
        activeJobs.remove(rowId)
        activeCalls.remove(rowId)
        pausedIds.update { it - rowId }
        cancelledIds.remove(rowId)
        _liveProgress.update { it - rowId }
        runCatching { tmpVideo.delete() }
        runCatching { tmpAudio.delete() }
        runCatching { tmpMuxed.delete() }
      }
    }
  }

  private fun resolvePublicOutputDir(): File {
    val configured =
      if (downloadLocations.isUsingCustomLocation()) {
        File(downloadLocations.root(), "YouTube")
      } else {
        null
      }
    val publicDownloads =
      File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        PUBLIC_SUBDIR,
      )
    val dir = configured ?: publicDownloads
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  private fun publishToPublicStorage(
    stagedFile: File,
    targetFile: File,
    mimeType: String,
  ): String {
    val parent = targetFile.parentFile
    if (parent != null && (parent.exists() || parent.mkdirs()) && parent.canWrite()) {
      FileInputStream(stagedFile).use { input ->
        FileOutputStream(targetFile).use { out ->
          input.copyTo(out)
        }
      }
      MediaScannerConnection.scanFile(context, arrayOf(targetFile.absolutePath), arrayOf(mimeType), null)
      return targetFile.absolutePath
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values =
        ContentValues().apply {
          put(MediaStore.Downloads.DISPLAY_NAME, targetFile.name)
          put(MediaStore.Downloads.MIME_TYPE, mimeType)
          put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$PUBLIC_SUBDIR")
          put(MediaStore.Downloads.IS_PENDING, 1)
        }
      val resolver = context.contentResolver
      val uri =
        resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
          ?: error("Could not create file in Download/$PUBLIC_SUBDIR")
      try {
        resolver.openOutputStream(uri)?.use { out ->
          FileInputStream(stagedFile).use { input ->
            input.copyTo(out)
          }
        } ?: error("Failed to open MediaStore output stream")
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri.toString()
      } catch (e: Exception) {
        runCatching { resolver.delete(uri, null, null) }
        throw e
      }
    }

    error("Storage permission needed to save to Download/$PUBLIC_SUBDIR")
  }

  private suspend fun downloadChunkedToFile(
    downloadId: Long,
    url: String,
    dest: File,
    userAgent: String?,
    knownLength: Long,
    onTotalResolved: (Long) -> Unit,
    onBytesWritten: (Long) -> Unit,
  ) {
    var totalLen = knownLength
    val buf = ByteArray(16 * 1024)
    FileOutputStream(dest).use { out ->
      var offset = 0L
      while (true) {
        currentCoroutineContext().ensureActive()
        if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
        if (downloadId in pausedIds.value) {
          pausedIds.first { downloadId !in it || downloadId in cancelledIds }
          currentCoroutineContext().ensureActive()
          if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
        }
        val reqBuilder = Request.Builder().url(url).get()
        if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
        val end = if (totalLen > 0L) minOf(offset + CHUNK_BYTES - 1L, totalLen - 1L) else offset + CHUNK_BYTES - 1L
        reqBuilder.header("Range", "bytes=$offset-$end")
        var receivedThisChunk = 0L
        var pausedMidChunk = false
        val call = httpClient.newCall(reqBuilder.build())
        val callSet = activeCalls.computeIfAbsent(downloadId) { ConcurrentHashMap.newKeySet() }
        callSet.add(call)
        try {
          if (downloadId in cancelledIds) {
            call.cancel()
            throw CancellationException("Download cancelled")
          }
          if (downloadId in pausedIds.value) {
            call.cancel()
            pausedMidChunk = true
          } else {
            call.awaitResponse().use { resp ->
              if (!resp.isSuccessful) {
                error("HTTP ${resp.code} while downloading stream")
              }
              if (totalLen <= 0L) {
                val crTotal =
                  (resp.header("Content-Range")
                    ?.substringAfterLast('/', "")
                    ?.trim()
                    ?.toLongOrNull()
                    ?: if (resp.code == 200) resp.header("Content-Length")?.toLongOrNull() else null)
                    ?: -1L
                if (crTotal > 0L) {
                  totalLen = crTotal
                  onTotalResolved(crTotal)
                }
              }
              val input = resp.body.byteStream()
              while (true) {
                currentCoroutineContext().ensureActive()
                if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
                if (downloadId in pausedIds.value) {
                  pausedMidChunk = true
                  break
                }
                val n = input.read(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
                receivedThisChunk += n
                onBytesWritten(n.toLong())
              }
            }
          }
        } catch (io: IOException) {
          if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
          if (downloadId in pausedIds.value) {
            pausedMidChunk = true
          } else {
            throw io
          }
        } finally {
          callSet.remove(call)
        }
        offset += receivedThisChunk
        if (pausedMidChunk) {
          continue
        }
        if (receivedThisChunk == 0L || (totalLen > 0L && offset >= totalLen) || receivedThisChunk < CHUNK_BYTES) {
          break
        }
      }
    }
  }

  /**
   * Pure-Kotlin HLS (`.m3u8`) downloader fallback for YouTube videos where only HLS streams
   * are returned. Handles adaptive master manifests (`inlineHlsManifest` / `#EXT-X-MEDIA:TYPE=AUDIO`),
   * downloads BOTH video and audio playlists when separated, and muxes them into a single MP4 via
   * [muxVideoAndAudio] so downloaded videos always include audio.
   */
  private suspend fun downloadHlsToFile(
    downloadId: Long,
    playlistUrl: String,
    inlineManifest: String?,
    fallbackAudioPlaylistUrl: String?,
    targetHeight: Int,
    videoTmp: File,
    audioTmp: File,
    dest: File,
    userAgent: String?,
    onProgress: (downloadedBytes: Long, segmentsDone: Int, segmentsTotal: Int) -> Unit,
  ): String {
    suspend fun fetchText(url: String): String {
      val req = Request.Builder().url(url).get().apply {
        if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
      }.build()
      val call = httpClient.newCall(req)
      val callSet = activeCalls.computeIfAbsent(downloadId) { ConcurrentHashMap.newKeySet() }
      callSet.add(call)
      try {
        call.awaitResponse().use { resp ->
          if (!resp.isSuccessful) error("HTTP ${resp.code} while loading HLS playlist")
          return resp.body.string()
        }
      } finally {
        callSet.remove(call)
      }
    }

    suspend fun parseMediaPlaylist(url: String): Pair<Boolean, List<String>> {
      val text = fetchText(url)
      if (text.contains("#EXT-X-KEY") &&
        !Regex("""#EXT-X-KEY:[^\n]*METHOD=NONE""").containsMatchIn(text)
      ) {
        error("Protected/DRM HLS stream cannot be downloaded directly")
      }
      var initSegmentUrl: String? = null
      val segmentUrls = mutableListOf<String>()
      text.lineSequence().map { it.trim() }.forEach { line ->
        when {
          line.startsWith("#EXT-X-MAP:") -> {
            Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.let {
              initSegmentUrl = resolveRelativeUri(url, it)
            }
          }
          line.isNotBlank() && !line.startsWith("#") -> {
            segmentUrls += resolveRelativeUri(url, line)
          }
        }
      }
      if (segmentUrls.isEmpty()) error("HLS playlist contains no downloadable segments")
      val allUrls = buildList {
        initSegmentUrl?.let(::add)
        addAll(segmentUrls)
      }
      val isFmp4 =
        initSegmentUrl != null ||
          segmentUrls.first().contains(".m4s", ignoreCase = true) ||
          segmentUrls.first().contains(".mp4", ignoreCase = true)
      return isFmp4 to allUrls
    }

    suspend fun downloadSegments(
      urls: List<String>,
      target: File,
      onDelta: (bytesAdded: Long, segCompleted: Boolean) -> Unit,
    ) {
      val buf = ByteArray(16 * 1024)
      FileOutputStream(target).use { out ->
        var segIdx = 0
        while (segIdx < urls.size) {
          currentCoroutineContext().ensureActive()
          if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
          if (downloadId in pausedIds.value) {
            pausedIds.first { downloadId !in it || downloadId in cancelledIds }
            currentCoroutineContext().ensureActive()
            if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
          }
          val segUrl = urls[segIdx]
          val req = Request.Builder().url(segUrl).get().apply {
            if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
          }.build()
          val call = httpClient.newCall(req)
          val callSet = activeCalls.computeIfAbsent(downloadId) { ConcurrentHashMap.newKeySet() }
          callSet.add(call)
          var pausedThisSeg = false
          try {
            val segBytes = java.io.ByteArrayOutputStream()
            call.awaitResponse().use { resp ->
              if (!resp.isSuccessful) error("HTTP ${resp.code} on HLS segment ${segIdx + 1}/${urls.size}")
              val input = resp.body.byteStream()
              while (true) {
                currentCoroutineContext().ensureActive()
                if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
                if (downloadId in pausedIds.value) {
                  pausedThisSeg = true
                  break
                }
                val n = input.read(buf)
                if (n <= 0) break
                segBytes.write(buf, 0, n)
              }
            }
            if (!pausedThisSeg) {
              val data = segBytes.toByteArray()
              out.write(data)
              segIdx++
              onDelta(data.size.toLong(), true)
            }
          } catch (io: IOException) {
            if (downloadId in cancelledIds) throw CancellationException("Download cancelled")
            if (downloadId in pausedIds.value) {
              pausedThisSeg = true
            } else {
              throw io
            }
          } finally {
            callSet.remove(call)
          }
        }
      }
    }

    val masterText =
      if (!inlineManifest.isNullOrBlank()) inlineManifest
      else fetchText(playlistUrl)

    var videoMediaUrl = playlistUrl
    var audioMediaUrl: String? = fallbackAudioPlaylistUrl?.takeIf { it.isNotBlank() }

    if (masterText.contains("#EXT-X-STREAM-INF")) {
      val lines = masterText.lineSequence().map { it.trim() }.toList()
      data class HlsAudioTrack(val groupId: String, val uri: String, val isDefault: Boolean, val isAuto: Boolean, val isOriginal: Boolean)
      val audioTracks = mutableListOf<HlsAudioTrack>()
      for (line in lines) {
        if (!line.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) continue
        if (!line.contains("TYPE=AUDIO", ignoreCase = true)) continue
        val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: continue
        val groupId = Regex("""GROUP-ID="([^"]+)"""").find(line)?.groupValues?.getOrNull(1).orEmpty()
        val isDefault = Regex("""DEFAULT=YES""", RegexOption.IGNORE_CASE).containsMatchIn(line)
        val isAuto = Regex("""AUTOSELECT=YES""", RegexOption.IGNORE_CASE).containsMatchIn(line)
        val isOriginal = Regex("""NAME="[^"]*original[^"]*"""", RegexOption.IGNORE_CASE).containsMatchIn(line)
        audioTracks += HlsAudioTrack(groupId, resolveRelativeUri(playlistUrl, uri), isDefault, isAuto, isOriginal)
      }

      data class HlsVariantPick(val height: Int, val url: String, val audioGroup: String?)
      val variants = mutableListOf<HlsVariantPick>()
      var i = 0
      while (i < lines.size) {
        val line = lines[i]
        if (line.startsWith("#EXT-X-STREAM-INF")) {
          val h = Regex("""RESOLUTION=\d+x(\d+)""").find(line)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
          val audioGroup = Regex("""AUDIO="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
          val nextUri = lines.drop(i + 1).firstOrNull { it.isNotBlank() && !it.startsWith("#") }
          if (!nextUri.isNullOrBlank()) {
            variants += HlsVariantPick(h, resolveRelativeUri(playlistUrl, nextUri), audioGroup)
          }
        }
        i++
      }
      val picked =
        if (targetHeight > 0) {
          variants.firstOrNull { it.height == targetHeight }
            ?: variants.filter { it.height in 1..targetHeight }.maxByOrNull { it.height }
            ?: variants.maxByOrNull { it.height }
        } else {
          variants.maxByOrNull { it.height }
        }
      if (picked != null) {
        videoMediaUrl = picked.url
        if (audioMediaUrl == null && audioTracks.isNotEmpty()) {
          val matchingGroup = picked.audioGroup?.let { gid -> audioTracks.filter { it.groupId == gid } }.orEmpty()
          val pool = matchingGroup.ifEmpty { audioTracks }
          audioMediaUrl =
            pool.firstOrNull { it.isOriginal }?.uri
              ?: pool.firstOrNull { it.isDefault }?.uri
              ?: pool.firstOrNull { it.isAuto }?.uri
              ?: pool.first().uri
        }
      }
    }

    val (videoIsFmp4, videoSegments) = parseMediaPlaylist(videoMediaUrl)
    val resolvedAudioUrl = audioMediaUrl?.takeIf { it != videoMediaUrl }
    if (resolvedAudioUrl == null) {
      val doneBytes = AtomicLong(0L)
      var segDone = 0
      downloadSegments(videoSegments, dest) { bytesAdded, _ ->
        val total = doneBytes.addAndGet(bytesAdded)
        segDone++
        onProgress(total, segDone, videoSegments.size)
      }
      if (!hasAudioTrack(dest)) {
        runCatching { dest.delete() }
        throw IOException("HLS stream is video-only (no audio track) — try Retry or another quality")
      }
      return if (videoIsFmp4) "mp4" else "ts"
    }

    val (_, audioSegments) = parseMediaPlaylist(resolvedAudioUrl)
    val combinedTotal = videoSegments.size + audioSegments.size
    val doneBytes = AtomicLong(0L)
    val doneSegs = java.util.concurrent.atomic.AtomicInteger(0)

    coroutineScope {
      val vTask = async {
        downloadSegments(videoSegments, videoTmp) { bytesAdded, _ ->
          onProgress(doneBytes.addAndGet(bytesAdded), doneSegs.incrementAndGet(), combinedTotal)
        }
      }
      val aTask = async {
        downloadSegments(audioSegments, audioTmp) { bytesAdded, _ ->
          onProgress(doneBytes.addAndGet(bytesAdded), doneSegs.incrementAndGet(), combinedTotal)
        }
      }
      vTask.await()
      aTask.await()
    }

    muxVideoAndAudio(videoTmp, audioTmp, dest, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    return "mp4"
  }

  private fun isLikelyProgressiveMuxed(url: String): Boolean {
    val itag = Regex("""[?&]itag=(\d+)""").find(url)?.groupValues?.getOrNull(1) ?: return false
    return itag in setOf("18", "22", "37", "38", "43", "44", "45", "46")
  }

  private fun hasAudioTrack(file: File): Boolean {
    if (!file.isFile || file.length() <= 0L) return false
    val extractor = MediaExtractor()
    return try {
      extractor.setDataSource(file.absolutePath)
      selectTrackByPrefix(extractor, "audio/") != null
    } catch (_: Exception) {
      false
    } finally {
      runCatching { extractor.release() }
    }
  }

  private fun resolveRelativeUri(baseUrl: String, ref: String): String =
    runCatching { java.net.URI(baseUrl).resolve(ref).toString() }.getOrDefault(ref)

  private fun muxVideoAndAudio(
    videoFile: File,
    audioFile: File,
    outFile: File,
    outputFormat: Int,
  ) {
    val vExtractor = MediaExtractor()
    val aExtractor = MediaExtractor()
    val muxer = MediaMuxer(outFile.absolutePath, outputFormat)
    try {
      vExtractor.setDataSource(videoFile.absolutePath)
      aExtractor.setDataSource(audioFile.absolutePath)

      val vTrackSrc = selectTrackByPrefix(vExtractor, "video/") ?: error("No video track in download")
      val aTrackSrc = selectTrackByPrefix(aExtractor, "audio/") ?: error("No audio track in download")
      vExtractor.selectTrack(vTrackSrc)
      aExtractor.selectTrack(aTrackSrc)

      val vFormat = vExtractor.getTrackFormat(vTrackSrc)
      val aFormat = aExtractor.getTrackFormat(aTrackSrc)
      val vTrackOut = muxer.addTrack(vFormat)
      val aTrackOut = muxer.addTrack(aFormat)

      muxer.start()
      copyExtractorTrack(vExtractor, muxer, vTrackOut, vFormat)
      copyExtractorTrack(aExtractor, muxer, aTrackOut, aFormat)
      muxer.stop()
    } finally {
      runCatching { muxer.release() }
      runCatching { vExtractor.release() }
      runCatching { aExtractor.release() }
    }
  }

  private fun selectTrackByPrefix(
    extractor: MediaExtractor,
    mimePrefix: String,
  ): Int? {
    for (i in 0 until extractor.trackCount) {
      val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
      if (mime.startsWith(mimePrefix, ignoreCase = true)) return i
    }
    return null
  }

  private fun copyExtractorTrack(
    extractor: MediaExtractor,
    muxer: MediaMuxer,
    muxerTrackIndex: Int,
    format: MediaFormat,
  ) {
    val maxInput =
      if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
        format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
      } else {
        1024 * 1024
      }
    val buffer = ByteBuffer.allocateDirect(maxInput)
    val bufferInfo = MediaCodec.BufferInfo()
    while (true) {
      buffer.clear()
      val sampleSize = extractor.readSampleData(buffer, 0)
      if (sampleSize < 0) break
      bufferInfo.offset = 0
      bufferInfo.size = sampleSize
      bufferInfo.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
      bufferInfo.flags = extractor.sampleFlags
      muxer.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
      extractor.advance()
    }
  }

  private suspend fun writeSidecarSubtitle(
    track: YouTubeCaptionTrack,
    videoFile: File,
    userAgent: String?,
  ) {
    runCatching {
      val reqBuilder = Request.Builder().url(track.url).get()
      if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
      httpClient.newCall(reqBuilder.build()).awaitResponse().use { resp ->
        if (!resp.isSuccessful) return@use
        val vttText = resp.body.string()
        if (vttText.isBlank()) return@use
        val base = videoFile.nameWithoutExtension
        val lang = track.languageCode.ifBlank { "en" }
        File(videoFile.parentFile, "$base.$lang.vtt").writeText(vttText)
      }
    }
  }

  private fun uniqueTargetFile(
    dir: File,
    baseName: String,
    ext: String,
  ): File {
    var candidate = File(dir, "$baseName.$ext")
    var idx = 1
    while (candidate.exists()) {
      candidate = File(dir, "${baseName}_$idx.$ext")
      idx++
    }
    return candidate
  }

  private fun sanitizeFileName(raw: String): String =
    raw
      .replace(Regex("""[\\/:*?"<>|\r\n]"""), "_")
      .trim()
      .take(80)

  private fun showToast(message: String) {
    mainHandler.post {
      Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }
  }

  private fun updateProgressNotification(
    notifId: Int,
    title: String,
    progress: Int,
    ongoing: Boolean,
    summary: String? = null,
  ) {
    runCatching {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.getNotificationChannel(CHANNEL_ID) == null) {
        manager.createNotificationChannel(
          NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW),
        )
      }
      val builder =
        NotificationCompat
          .Builder(context, CHANNEL_ID)
          .setSmallIcon(if (ongoing) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_download_done)
          .setContentTitle(title)
          .setContentText(summary ?: if (progress > 0) "Downloading $progress%" else "Preparing download...")
          .setOnlyAlertOnce(true)
          .setOngoing(ongoing)
          .setAutoCancel(!ongoing)
      if (ongoing) {
        builder.setProgress(100, progress, progress <= 0)
      }
      manager.notify(notifId, builder.build())
    }
  }
}
