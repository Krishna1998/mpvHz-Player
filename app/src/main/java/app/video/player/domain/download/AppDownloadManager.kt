/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.domain.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.nio.ByteBuffer
import app.video.player.ui.components.AppToast as Toast
import app.video.player.R
import app.video.player.database.dao.DownloadItemDao
import app.video.player.database.entities.DownloadItemEntity
import app.video.player.network.SharedHttpClient
import app.video.player.network.awaitResponse
import app.video.player.utils.storage.FileTypeUtils
import app.video.player.utils.media.PlaybackSubtitleTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.video.player.preferences.DownloadPreferences
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.util.Collections
import java.util.concurrent.TimeUnit

/**
 * In-app direct-file download engine: streams with OkHttp straight into the selected
 * download folder (an ID-owned partial file, published without replacement), resumes interrupted
 * transfers with Range requests, and reports live progress/speed. Runs inside
 * [DirectDownloadService] so transfers survive backgrounding, with the same
 * notification treatment as the yt-dlp engine.
 *
 * Subtitle sidecars are fetched eagerly and non-fatally next to the video with the same
 * basename, so the player's sibling-subtitle autoload picks them up for local playback.
 */
class AppDownloadManager(
  private val context: Context,
  private val dao: DownloadItemDao,
  val locations: DownloadLocations,
  private val outputReservations: DownloadOutputReservations,
  private val downloadPreferences: DownloadPreferences,
) {
  /** Live notification/UI info for the transfer currently on the wire. */
  data class ActiveSnapshot(
    val id: Long,
    val title: String,
    val progress: Int,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val resumable: Boolean = true,
    val partsCount: Int = 1,
    val segmentProgress: List<Float> = emptyList(),
    val statusText: String? = null,
    val etaText: String? = null,
  )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mainHandler = Handler(Looper.getMainLooper())
  private val sidecarOwnership by lazy {
    context.getSharedPreferences("download_sidecar_ownership", Context.MODE_PRIVATE)
  }

  private val httpClient =
    SharedHttpClient.derive {
      // Raise OkHttp's default maxRequestsPerHost (5) so 1DM-style 8–32 part downloads run truly in parallel.
      dispatcher(
        Dispatcher().apply {
          maxRequests = 64
          maxRequestsPerHost = 32
        },
      )
      connectTimeout(25, TimeUnit.SECONDS)
      readTimeout(35, TimeUnit.SECONDS)
      writeTimeout(30, TimeUnit.SECONDS)
      pingInterval(15, TimeUnit.SECONDS)
      retryOnConnectionFailure(true)
    }

  private val cancelledIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val pausedIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val activeJobs = ConcurrentHashMap<Long, Job>()
  private val activeCalls = ConcurrentHashMap<Long, okhttp3.Call>()
  private val activeMultiCalls = ConcurrentHashMap<Long, MutableSet<okhttp3.Call>>()
  private val partConcurrencyOverrides = ConcurrentHashMap<Long, Int>()
  private val queueWorkerJobs = ConcurrentHashMap<Long, Job>()
  private val inFlightIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val externalActiveCount = AtomicInteger(0)
  private val externalManagedIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val pendingMuxRegistrations = AtomicInteger(0)
  private val runningSlotIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val _queueSlotVersion = MutableStateFlow(0L)
  val queueSlotVersion: StateFlow<Long> = _queueSlotVersion.asStateFlow()
  private val retryAttempts = ConcurrentHashMap<Long, Int>()
  private val queueSignal = Channel<Unit>(Channel.CONFLATED)
  private val throttleLock = Any()
  private var throttleWindowStartMs = 0L
  private var throttleWindowBytes = 0L
  @Volatile private var lastPluginClient: app.video.player.domain.plugin.MediaExtractorPluginClient? = null
  private val lazyFallbackPluginClient by lazy { app.video.player.domain.plugin.MediaExtractorPluginClient(context) }
  private val _nonResumableIds = MutableStateFlow<Set<Long>>(emptySet())
  val nonResumableIds: StateFlow<Set<Long>> = _nonResumableIds.asStateFlow()

  fun isNonResumable(id: Long): Boolean = id in _nonResumableIds.value

  private class PausedDownloadException : Exception("Download paused")

  private val _activeSnapshots = MutableStateFlow<Map<Long, ActiveSnapshot>>(emptyMap())

  /** Live snapshots for all simultaneously active downloads (IDM/1DM-style). */
  val activeSnapshots: StateFlow<Map<Long, ActiveSnapshot>> = _activeSnapshots.asStateFlow()

  private val _activeSnapshot = MutableStateFlow<ActiveSnapshot?>(null)

  /** Snapshot of the most recently updated transferring item (backwards compatibility). */
  val activeSnapshot: StateFlow<ActiveSnapshot?> = _activeSnapshot.asStateFlow()

  private val snapshotLock = Any()

  private fun publishSnapshot(snapshot: ActiveSnapshot) {
    synchronized(snapshotLock) {
      val next = _activeSnapshots.value.toMutableMap()
      next[snapshot.id] = snapshot
      _activeSnapshots.value = next
      _activeSnapshot.value = snapshot
    }
  }

  private fun clearSnapshot(id: Long) {
    synchronized(snapshotLock) {
      val next = _activeSnapshots.value.toMutableMap()
      next.remove(id)
      _activeSnapshots.value = next
      _activeSnapshot.value = next.values.firstOrNull()
    }
  }

  /** Wakes the concurrent queue dispatcher immediately (e.g. when a task is added or limit increases). */
  fun notifyQueueChanged() {
    _queueSlotVersion.value = _queueSlotVersion.value + 1L
    queueSignal.trySend(Unit)
  }

  /** True while at least one plugin (`yt-dlp`) or muxed DASH download is actively running/waiting. */
  fun hasExternalActiveDownloads(): Boolean = externalActiveCount.get() > 0

  /**
   * Acquires a shared concurrency slot respecting [DownloadPreferences.maxConcurrentDownloads]
   * across HTTP, `yt-dlp` plugin, and muxed DASH downloads.
   */
  private suspend fun acquireDownloadSlot(id: Long) {
    while (true) {
      currentCoroutineContext().ensureActive()
      val maxConcurrent = downloadPreferences.maxConcurrentDownloads.get().coerceIn(1, MAX_CONCURRENT_DOWNLOADS)
      val acquired =
        synchronized(runningSlotIds) {
          if (id in runningSlotIds || runningSlotIds.size < maxConcurrent) {
            runningSlotIds.add(id)
            true
          } else {
            false
          }
        }
      if (acquired) {
        _queueSlotVersion.value = _queueSlotVersion.value + 1L
        return
      }
      val seen = _queueSlotVersion.value
      _queueSlotVersion.first { it != seen }
    }
  }

  private fun releaseDownloadSlot(id: Long) {
    runningSlotIds.remove(id)
    notifyQueueChanged()
  }

  /** Returns true when the active network has Wi-Fi transport (or unmetered fallback). */
  fun isWifiConnected(): Boolean =
    runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return@runCatching true
      val active = cm.activeNetwork ?: return@runCatching false
      val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
      caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(true)

  /** Shared IDM-style bandwidth limiter across all active direct downloads (0 = unlimited). */
  private suspend fun applySpeedLimit(bytesRead: Int) {
    val limitKbps = downloadPreferences.downloadSpeedLimitKbps.get()
    if (limitKbps <= 0 || bytesRead <= 0) return
    val maxBytesPerSec = limitKbps * 1024L
    val sleepMs =
      synchronized(throttleLock) {
        val now = System.currentTimeMillis()
        if (now - throttleWindowStartMs >= 1_000L) {
          throttleWindowStartMs = now
          throttleWindowBytes = 0L
        }
        throttleWindowBytes += bytesRead.toLong()
        val expectedMs = (throttleWindowBytes * 1_000L) / maxBytesPerSec
        val elapsedMs = now - throttleWindowStartMs
        (expectedMs - elapsedMs).coerceIn(0L, 1_000L)
      }
    if (sleepMs > 0L) delay(sleepMs)
  }

  private fun isTransientNetworkError(error: Throwable): Boolean {
    if (error is java.nio.file.FileAlreadyExistsException) return false
    val msg = error.message.orEmpty()
    if (msg.contains("No space", true) || msg.contains("ENOSPC", true)) return false
    if (error is java.net.SocketTimeoutException ||
      error is java.net.ConnectException ||
      error is java.net.UnknownHostException ||
      error is javax.net.ssl.SSLException ||
      error is IOException
    ) {
      return true
    }
    return Regex("""\bHTTP\s+(429|500|502|503|504)\b""").containsMatchIn(msg)
  }

  /** All registry rows, newest first. */
  val downloads: StateFlow<List<AppDownload>> =
    dao
      .observeAll()
      .map { entities -> entities.map(::AppDownload) }
      .stateIn(scope, SharingStarted.Eagerly, emptyList())

  init {
    // Rows left QUEUED/RUNNING by a killed process resume from their .part files.
    scope.launch {
      val unfinished =
        dao.getAll().filter {
          AppDownloadStatus.from(it.status).let { s -> s == AppDownloadStatus.QUEUED || s == AppDownloadStatus.RUNNING }
        }
      if (unfinished.isNotEmpty()) {
        unfinished.forEach { dao.update(it.copy(status = AppDownloadStatus.QUEUED.name)) }
        DirectDownloadService.start(context)
        notifyQueueChanged()
      }
    }
  }

  fun enqueueVideo(
    url: String,
    directory: File,
    fileName: String,
    meta: DownloadMetadata,
    headers: Map<String, String> = emptyMap(),
    subtitles: List<PlaybackSubtitleTrack> = emptyList(),
  ) {
    scope.launch {
      runCatching {
        val reservation = outputReservations.reserve(directory, fileName)
        try {
          val queuedAt = System.currentTimeMillis()
          val id = dao.insert(
            DownloadItemEntity(
              url = url,
              dirPath = directory.absolutePath,
              fileName = reservation.fileName,
              // Auth headers ride along for the worker, encoded as simple lines.
              stagingPath = encodeHeaders(headers),
              status = AppDownloadStatus.QUEUED.name,
              source = meta.source,
              title = meta.title,
              posterUrl = meta.posterUrl,
              sourceUrl = meta.sourceUrl,
              jellyfinServerId = meta.jellyfinServerId,
              jellyfinItemId = meta.jellyfinItemId,
              jellyfinSeriesName = meta.jellyfinSeriesName,
              seasonNumber = meta.seasonNumber,
              episodeNumber = meta.episodeNumber,
              isAudio = meta.isAudio,
              timeQueued = queuedAt,
            ),
          )
          enqueueSubtitleSidecars(directory, reservation.fileName, subtitles, id, queuedAt)
        } finally {
          withContext(NonCancellable) { outputReservations.release(reservation) }
        }
        DirectDownloadService.start(context)
        notifyQueueChanged()
      }.onFailure { error ->
        if (error is CancellationException) throw error
        Log.e(TAG, "Failed to enqueue download for $url", error)
        mainHandler.post {
          Toast
            .makeText(
              context,
              context.getString(R.string.downloads_failed) + ": " + (error.message ?: error.javaClass.simpleName),
              Toast.LENGTH_LONG,
            ).show()
        }
      }
    }
  }

  /**
   * Downloads a separate DASH video-only URL and audio-only URL in parallel (e.g. from Instagram
   * or Facebook WebView sniffing), muxes them into a single playable file with Android's
   * [MediaMuxer], and saves it to [directory]. If the primary video codec cannot be muxed with
   * the audio codec (e.g. VP9 + AAC), automatically tries [alternateVideoUrls] (preferring H.264).
   */
  fun enqueueMuxedVideoAndAudio(
    videoUrl: String,
    audioUrl: String,
    directory: File,
    fileName: String,
    meta: DownloadMetadata,
    headers: Map<String, String> = emptyMap(),
    alternateVideoUrls: List<String> = emptyList(),
  ) {
    scope.launch {
      var rowId = 0L
      val tempDir = File(context.cacheDir, "mux_tmp").apply { mkdirs() }
      val ts = System.currentTimeMillis()
      val tmpAudio = File(tempDir, "audio_$ts.part")
      var tmpVideo = File(tempDir, "video_$ts.part")
      var tmpMuxed = File(tempDir, "muxed_$ts.out")
      var finalReserved: DownloadOutputReservations.Reservation? = null

      suspend fun updateRow(transform: (DownloadItemEntity) -> DownloadItemEntity) {
        if (rowId <= 0L) return
        runCatching {
          dao.findById(rowId)?.let { cur -> dao.update(transform(cur)) }
        }
      }

      suspend fun isCancelled(): Boolean =
        rowId > 0L && dao.findById(rowId)?.status == AppDownloadStatus.CANCELLED.name

      suspend fun downloadToTemp(
        url: String,
        target: File,
        onBytes: (readDelta: Long, contentLength: Long) -> Unit,
      ) {
        val reqBuilder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        val call = httpClient.newCall(reqBuilder.build())
        if (rowId > 0L) activeCalls[rowId] = call
        try {
          call.awaitResponse().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val body = resp.body
            val contentLen = body.contentLength().coerceAtLeast(0L)
            target.parentFile?.mkdirs()
            body.byteStream().use { input ->
              FileOutputStream(target).use { output ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                  currentCoroutineContext().ensureActive()
                  if (rowId in pausedIds) throw PausedDownloadException()
                  if (isCancelled()) throw CancellationException("Cancelled by user")
                  val n = input.read(buf)
                  if (n < 0) break
                  output.write(buf, 0, n)
                  onBytes(n.toLong(), contentLen)
                }
              }
            }
          }
        } finally {
          if (rowId > 0L) activeCalls.remove(rowId, call)
        }
      }

      var muxCountedExternal = false
      var muxSlotHeld = false
      try {
        val reservation = outputReservations.reserve(directory, fileName)
        finalReserved = reservation
        pendingMuxRegistrations.incrementAndGet()
        rowId =
          try {
            dao.insert(
              DownloadItemEntity(
                url = videoUrl,
                dirPath = directory.absolutePath,
                fileName = reservation.fileName,
                stagingPath = encodeHeaders(headers),
                status = AppDownloadStatus.QUEUED.name,
                source = meta.source,
                title = meta.title,
                posterUrl = meta.posterUrl,
                sourceUrl = meta.sourceUrl,
                isAudio = false,
                timeQueued = ts,
              ),
            ).also { externalManagedIds.add(it) }
          } finally {
            pendingMuxRegistrations.decrementAndGet()
            notifyQueueChanged()
          }
        coroutineContextJob()?.let { activeJobs[rowId] = it }
        _nonResumableIds.value = _nonResumableIds.value + rowId
        externalActiveCount.incrementAndGet()
        muxCountedExternal = true
        DirectDownloadService.start(context)
        notifyQueueChanged()
        acquireDownloadSlot(rowId)
        muxSlotHeld = true
        updateRow { it.copy(status = AppDownloadStatus.RUNNING.name, failureReason = null) }

        val videoBytes = AtomicLong(0L)
        val audioBytes = AtomicLong(0L)
        val videoTotal = AtomicLong(0L)
        val audioTotal = AtomicLong(0L)
        val lastUiMs = AtomicLong(0L)
        val lastDbMs = AtomicLong(0L)
        val startMs = System.currentTimeMillis()

        fun emitProgress(force: Boolean = false) {
          val now = System.currentTimeMillis()
          if (!force && now - lastUiMs.get() < 350L) return
          lastUiMs.set(now)
          val done = videoBytes.get() + audioBytes.get()
          val total = (videoTotal.get() + audioTotal.get()).coerceAtLeast(done)
          val pct = if (total > 0L) ((done * 95L) / total).toInt().coerceIn(0, 95) else 0
          val elapsedSec = ((now - startMs).coerceAtLeast(250L)) / 1000.0
          val speed = (done / elapsedSec).toLong()
          publishSnapshot(
            ActiveSnapshot(
              id = rowId,
              title = meta.title,
              progress = pct,
              downloadedBytes = done,
              totalBytes = total,
              speedBytesPerSec = speed,
              resumable = false,
              partsCount = 2,
            ),
          )
          if (force || now - lastDbMs.get() >= DB_WRITE_INTERVAL_MS) {
            lastDbMs.set(now)
            scope.launch {
              updateRow { it.copy(totalBytes = total, progress = pct) }
            }
          }
        }

        // Download primary video + audio in parallel.
        coroutineScope {
          val vJob =
            async {
              downloadToTemp(videoUrl, tmpVideo) { delta, len ->
                videoBytes.addAndGet(delta)
                if (len > 0L) videoTotal.set(len)
                emitProgress()
              }
            }
          val aJob =
            async {
              downloadToTemp(audioUrl, tmpAudio) { delta, len ->
                audioBytes.addAndGet(delta)
                if (len > 0L) audioTotal.set(len)
                emitProgress()
              }
            }
          awaitAll(vJob, aJob)
        }
        emitProgress(force = true)

        // Probe codecs and try native MediaMuxer first (MP4 for H.264/HEVC+AAC, WebM for VP8/VP9+Opus).
        // When Instagram/Facebook only offer VP9/AV1 + AAC (rejected by Android's MPEG4Writer),
        // fall back cleanly to our zero-loss pure-Kotlin SimpleMkvMuxer (.mkv) without discarding
        // the already-downloaded highest-resolution video.
        val aMime = probeFirstTrackMime(tmpAudio, "audio/") ?: error("No audio track in captured stream")
        val videoCandidates =
          listOf(videoUrl) +
            alternateVideoUrls
              .filter { it != videoUrl }
              .distinct()
        var muxedExt: String? = null
        var lastMuxError: Throwable? = null
        val bestVideoFile = tmpVideo

        for ((idx, candidateVideoUrl) in videoCandidates.withIndex()) {
          currentCoroutineContext().ensureActive()
          if (isCancelled()) throw CancellationException("Cancelled by user")
          val currentVideoFile =
            if (idx == 0) {
              tmpVideo
            } else {
              // Only spend bandwidth downloading an alternate when its efg/url suggests H.264/HEVC.
              if (isLikelyNonMp4CodecUrl(candidateVideoUrl)) continue
              File(tempDir, "video_${ts}_$idx.part").also { altFile ->
                downloadToTemp(candidateVideoUrl, altFile) { delta, len ->
                  videoBytes.addAndGet(delta)
                  if (len > 0L) videoTotal.set(len)
                  emitProgress()
                }
              }
            }
          val vMime = probeFirstTrackMime(currentVideoFile, "video/")
          if (vMime == null) {
            if (currentVideoFile != bestVideoFile) runCatching { currentVideoFile.delete() }
            lastMuxError = IOException("No video track in captured stream")
            continue
          }
          val isMp4Pair = isMp4CompatibleVideo(vMime) && aMime.contains("mp4a", ignoreCase = true)
          val isWebmPair = isWebmCompatibleVideo(vMime) && (aMime.contains("opus", true) || aMime.contains("vorbis", true))

          if (isMp4Pair || isWebmPair) {
            val outputFormat =
              if (isWebmPair) MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
            val ext = if (isWebmPair) "webm" else "mp4"
            tmpMuxed.delete()
            tmpMuxed = File(tempDir, "muxed_${ts}_$idx.$ext")
            val muxResult =
              runCatching {
                muxMediaPair(currentVideoFile, tmpAudio, tmpMuxed, outputFormat)
              }
            if (muxResult.isSuccess && tmpMuxed.isFile && tmpMuxed.length() > 0L) {
              if (currentVideoFile != tmpVideo) runCatching { currentVideoFile.delete() }
              muxedExt = ext
              break
            } else {
              lastMuxError = muxResult.exceptionOrNull()
              Log.w(TAG, "MediaMuxer failed for $vMime + $aMime: ${lastMuxError?.message}")
            }
          } else {
            Log.i(TAG, "MediaMuxer doesn't pair $vMime + $aMime; will try H.264 alternate or MKV mux")
          }
          if (currentVideoFile != bestVideoFile) runCatching { currentVideoFile.delete() }
        }

        // Lossless Matroska (.mkv) fallback for VP9 + AAC / AV1 + AAC (keeps full resolution & audio!).
        if (muxedExt == null) {
          val vMime = probeFirstTrackMime(bestVideoFile, "video/").orEmpty()
          Log.i(TAG, "Falling back to SimpleMkvMuxer for $vMime + $aMime")
          tmpMuxed.delete()
          tmpMuxed = File(tempDir, "muxed_${ts}.mkv")
          val mkvResult =
            runCatching {
              SimpleMkvMuxer.mux(bestVideoFile, tmpAudio, tmpMuxed)
            }
          if (mkvResult.isSuccess && tmpMuxed.isFile && tmpMuxed.length() > 0L) {
            muxedExt = "mkv"
          } else {
            lastMuxError = mkvResult.exceptionOrNull() ?: lastMuxError
            Log.e(TAG, "SimpleMkvMuxer failed for $vMime + $aMime: ${lastMuxError?.message}")
          }
        }

        if (muxedExt == null) {
          throw lastMuxError ?: IOException("Could not combine video and audio tracks")
        }

        val targetBase = reservation.fileName.substringBeforeLast('.')
        val targetName = "$targetBase.$muxedExt"
        if (!directory.exists()) directory.mkdirs()
        var outFile = File(directory, targetName)
        if (outFile.exists()) {
          var counter = 1
          while (outFile.exists()) {
            outFile = File(directory, "$targetBase ($counter).$muxedExt")
            counter++
          }
        }

        tmpMuxed.copyTo(outFile, overwrite = false)
        val finalSize = outFile.length()
        updateRow {
          it.copy(
            fileName = outFile.name,
            status = AppDownloadStatus.SUCCESS.name,
            progress = 100,
            totalBytes = finalSize,
            failureReason = null,
          )
        }
        notifyCompletedMedia(context, outFile)
        mainHandler.post {
          Toast.makeText(context, "Saved ${outFile.name} (Video + Audio)", Toast.LENGTH_SHORT).show()
        }
      } catch (e: PausedDownloadException) {
        withContext(NonCancellable) {
          updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
        }
      } catch (e: CancellationException) {
        withContext(NonCancellable) {
          if (rowId in pausedIds) {
            updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          } else {
            updateRow { it.copy(status = AppDownloadStatus.CANCELLED.name) }
          }
        }
      } catch (e: Exception) {
        if (rowId in pausedIds) {
          withContext(NonCancellable) {
            updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          }
        } else {
          Log.e(TAG, "Muxed download failed for $videoUrl", e)
          val msg = e.message ?: "Could not combine video and audio"
          updateRow { it.copy(status = AppDownloadStatus.FAILED.name, failureReason = msg) }
          mainHandler.post {
            Toast.makeText(context, "Download failed: $msg", Toast.LENGTH_LONG).show()
          }
        }
      } finally {
        if (rowId > 0L) {
          externalManagedIds.remove(rowId)
          activeJobs.remove(rowId)
          activeCalls.remove(rowId)
          clearSnapshot(rowId)
          if (muxSlotHeld) releaseDownloadSlot(rowId)
        }
        if (muxCountedExternal) {
          externalActiveCount.decrementAndGet()
          notifyQueueChanged()
        }
        finalReserved?.let { res ->
          withContext(NonCancellable) { outputReservations.release(res) }
        }
        runCatching { tmpVideo.delete() }
        runCatching { tmpAudio.delete() }
        runCatching { tmpMuxed.delete() }
      }
    }
  }

  private fun probeFirstTrackMime(
    file: File,
    mimePrefix: String,
  ): String? {
    val extractor = MediaExtractor()
    return try {
      extractor.setDataSource(file.absolutePath)
      (0 until extractor.trackCount)
        .map { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty() }
        .firstOrNull { it.startsWith(mimePrefix, ignoreCase = true) }
    } catch (_: Exception) {
      null
    } finally {
      runCatching { extractor.release() }
    }
  }

  private fun isLikelyNonMp4CodecUrl(rawUrl: String): Boolean {
    val lower = rawUrl.lowercase()
    if (lower.contains("vp9") || lower.contains("vp8") || lower.contains("av1") || lower.contains("av01")) {
      return true
    }
    return runCatching {
      val efg = android.net.Uri.parse(rawUrl).getQueryParameter("efg") ?: return false
      val padded =
        when (efg.length % 4) {
          2 -> "$efg=="
          3 -> "$efg="
          else -> efg
        }
      val bytes =
        runCatching { android.util.Base64.decode(padded, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP) }
          .getOrElse { android.util.Base64.decode(padded, android.util.Base64.DEFAULT) }
      val decoded = String(bytes, Charsets.UTF_8).lowercase()
      decoded.contains("vp9") || decoded.contains("vp8") || decoded.contains("av1") || decoded.contains("av01")
    }.getOrDefault(false)
  }

  private fun isMp4CompatibleVideo(mime: String): Boolean {
    val lower = mime.lowercase()
    return lower.contains("avc") ||
      lower.contains("hevc") ||
      lower.contains("mp4v") ||
      lower.contains("av01") ||
      lower.contains("3gpp")
  }

  private fun isWebmCompatibleVideo(mime: String): Boolean {
    val lower = mime.lowercase()
    return lower.contains("vp8") || lower.contains("vp9")
  }

  private fun muxMediaPair(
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

      val vTrackSrc =
        (0 until vExtractor.trackCount).firstOrNull {
          vExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/", true)
        } ?: error("No video track found")
      val aTrackSrc =
        (0 until aExtractor.trackCount).firstOrNull {
          aExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/", true)
        } ?: error("No audio track found")

      vExtractor.selectTrack(vTrackSrc)
      aExtractor.selectTrack(aTrackSrc)

      val vFormat = vExtractor.getTrackFormat(vTrackSrc)
      val aFormat = aExtractor.getTrackFormat(aTrackSrc)
      val vTrackOut = muxer.addTrack(vFormat)
      val aTrackOut = muxer.addTrack(aFormat)

      muxer.start()
      copyMediaTrack(vExtractor, muxer, vTrackOut, vFormat)
      copyMediaTrack(aExtractor, muxer, aTrackOut, aFormat)
      muxer.stop()
    } finally {
      runCatching { muxer.release() }
      runCatching { vExtractor.release() }
      runCatching { aExtractor.release() }
    }
  }

  private fun copyMediaTrack(
    extractor: MediaExtractor,
    muxer: MediaMuxer,
    trackIndex: Int,
    format: MediaFormat,
  ) {
    val maxInput =
      if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
        format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(256 * 1024)
      } else {
        1024 * 1024
      }
    val buffer = ByteBuffer.allocateDirect(maxInput)
    val info = MediaCodec.BufferInfo()
    while (true) {
      buffer.clear()
      val size = extractor.readSampleData(buffer, 0)
      if (size < 0) break
      info.offset = 0
      info.size = size
      info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
      info.flags = extractor.sampleFlags
      muxer.writeSampleData(trackIndex, buffer, info)
      extractor.advance()
    }
  }

  /**
   * Runs a download through the optional companion Media Extractor Plugin APK (yt-dlp + FFmpeg)
   * so the transfer appears in the Downloads list with live progress and merges into a universal
   * `.mp4`. If the plugin fails, invokes [onFallback] on the main thread so callers can seamlessly
   * fall back to the built-in resolver / WebView sniffer.
   */
  fun enqueuePluginDownload(
    url: String,
    directory: File,
    title: String,
    pluginClient: app.video.player.domain.plugin.MediaExtractorPluginClient,
    sourceUrl: String = url,
    formatSelector: String? = null,
    headers: Map<String, String> = emptyMap(),
    existingRowId: Long = 0L,
    keepRowOnFailure: Boolean = false,
    onFallback: (String) -> Unit = {},
  ) {
    lastPluginClient = pluginClient
    scope.launch {
      var rowId = existingRowId
      val ts = System.currentTimeMillis()
      val cleanTitle = title.ifBlank { "Video" }
      val placeholderName = DownloadLocations.sanitizeName(cleanTitle).take(64).ifBlank { "video" } + ".mp4"
      val marker = "$PLUGIN_MARKER_PREFIX${formatSelector?.takeIf { it.isNotBlank() && !it.equals("best", true) } ?: "bv*+ba/b"}"

      suspend fun updateRow(transform: (DownloadItemEntity) -> DownloadItemEntity) {
        if (rowId <= 0L) return
        runCatching {
          dao.findById(rowId)?.let { cur -> dao.update(transform(cur)) }
        }
      }

      val configuredFragments = downloadPreferences.downloadPartsCount.get().coerceIn(1, 16)
      val configuredSpeedLimitKbps = downloadPreferences.downloadSpeedLimitKbps.get().coerceAtLeast(0)
      var countedExternal = false
      var slotHeld = false
      try {
        if (!directory.exists()) directory.mkdirs()
        if (rowId <= 0L) {
          rowId =
            dao.insert(
              DownloadItemEntity(
                url = url,
                dirPath = directory.absolutePath,
                fileName = placeholderName,
                stagingPath = marker,
                status = AppDownloadStatus.QUEUED.name,
                source = DownloadSources.LINK,
                title = cleanTitle,
                sourceUrl = sourceUrl,
                isAudio = false,
                timeQueued = ts,
              ),
            )
        } else {
          pausedIds.remove(rowId)
          cancelledIds.remove(rowId)
          updateRow {
            it.copy(
              stagingPath = marker,
              status = AppDownloadStatus.QUEUED.name,
              progress = 0,
              failureReason = null,
            )
          }
        }
        coroutineContextJob()?.let { activeJobs[rowId] = it }
        _nonResumableIds.value = _nonResumableIds.value + rowId
        externalActiveCount.incrementAndGet()
        countedExternal = true
        DirectDownloadService.start(context)
        notifyQueueChanged()

        if (downloadPreferences.downloadWifiOnly.get() && !isWifiConnected()) {
          updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = "Waiting for Wi-Fi") }
          mainHandler.post {
            Toast.makeText(context, "Wi-Fi only mode is ON — connect to Wi-Fi to start download", Toast.LENGTH_SHORT).show()
          }
          return@launch
        }

        publishSnapshot(
          ActiveSnapshot(
            id = rowId,
            title = cleanTitle,
            progress = 0,
            downloadedBytes = 0L,
            totalBytes = 0L,
            speedBytesPerSec = 0L,
            resumable = false,
            partsCount = configuredFragments,
            statusText = "Queued…",
            etaText = "Waiting",
          ),
        )
        acquireDownloadSlot(rowId)
        slotHeld = true
        if (rowId in pausedIds) {
          updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          return@launch
        }
        if (rowId in cancelledIds) {
          updateRow { it.copy(status = AppDownloadStatus.CANCELLED.name) }
          return@launch
        }
        updateRow { it.copy(status = AppDownloadStatus.RUNNING.name, failureReason = null) }
        publishSnapshot(
          ActiveSnapshot(
            id = rowId,
            title = cleanTitle,
            progress = 0,
            downloadedBytes = 0L,
            totalBytes = 0L,
            speedBytesPerSec = 0L,
            resumable = false,
            partsCount = configuredFragments,
            statusText = "Connecting…",
            etaText = "Starting",
          ),
        )
        val lastDbMs = AtomicLong(0L)
        val refererHeader =
          headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
            ?: sourceUrl.takeIf { it.startsWith("http", ignoreCase = true) }
        val userAgentHeader =
          headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
        val result =
          pluginClient.download(
            url = url,
            outputDir = directory,
            fileName = placeholderName,
            formatSelector = formatSelector?.takeIf { !it.equals("best", ignoreCase = true) } ?: "bv*+ba/b",
            referer = refererHeader,
            userAgent = userAgentHeader,
            concurrentFragments = configuredFragments,
            rateLimitKbps = configuredSpeedLimitKbps,
            onProgress = { pct, statusLine ->
              if (rowId in pausedIds || rowId in cancelledIds) return@download
              val clampedPct = pct.coerceIn(0, 99)
              val parsed = parseYtdlpProgressLine(statusLine, clampedPct)
              publishSnapshot(
                ActiveSnapshot(
                  id = rowId,
                  title = cleanTitle,
                  progress = clampedPct,
                  downloadedBytes = parsed.downloadedBytes,
                  totalBytes = parsed.totalBytes,
                  speedBytesPerSec = parsed.speedBytesPerSec,
                  resumable = false,
                  partsCount = configuredFragments,
                  statusText = parsed.statusText,
                  etaText = parsed.etaText,
                ),
              )
              val now = System.currentTimeMillis()
              if (now - lastDbMs.get() >= DB_WRITE_INTERVAL_MS) {
                lastDbMs.set(now)
                scope.launch {
                  updateRow { cur ->
                    cur.copy(
                      progress = clampedPct,
                      totalBytes = if (parsed.totalBytes > 0L) parsed.totalBytes else cur.totalBytes,
                    )
                  }
                }
              }
            },
          )
        if (rowId in pausedIds) {
          updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          return@launch
        }
        if (rowId in cancelledIds) {
          updateRow { it.copy(status = AppDownloadStatus.CANCELLED.name) }
          return@launch
        }
        result.onSuccess { outFile ->
          val finalSize = outFile.length()
          updateRow {
            it.copy(
              fileName = outFile.name,
              title = outFile.nameWithoutExtension.ifBlank { cleanTitle },
              status = AppDownloadStatus.SUCCESS.name,
              progress = 100,
              totalBytes = finalSize,
              failureReason = null,
            )
          }
          notifyCompletedMedia(context, outFile)
          mainHandler.post {
            Toast.makeText(context, "Saved ${outFile.name} (Plugin MP4)", Toast.LENGTH_SHORT).show()
          }
        }.onFailure { err ->
          if (rowId in pausedIds) {
            updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          } else if (rowId in cancelledIds) {
            updateRow { it.copy(status = AppDownloadStatus.CANCELLED.name) }
          } else {
            val msg = err.message ?: "Plugin download failed"
            Log.w(TAG, "Plugin download failed for $url: $msg")
            if (keepRowOnFailure) {
              updateRow { it.copy(status = AppDownloadStatus.FAILED.name, failureReason = msg) }
            } else {
              runCatching { dao.delete(rowId) }
            }
            mainHandler.post { onFallback(msg) }
          }
        }
      } catch (e: CancellationException) {
        withContext(NonCancellable) {
          if (rowId in pausedIds) {
            updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          } else {
            updateRow { it.copy(status = AppDownloadStatus.CANCELLED.name) }
          }
        }
      } catch (e: Exception) {
        if (rowId in pausedIds) {
          withContext(NonCancellable) {
            updateRow { it.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null) }
          }
        } else {
          val msg = e.message ?: "Plugin download error"
          Log.e(TAG, "Plugin download crashed for $url", e)
          if (keepRowOnFailure) {
            updateRow { it.copy(status = AppDownloadStatus.FAILED.name, failureReason = msg) }
          } else {
            runCatching { dao.delete(rowId) }
          }
          mainHandler.post { onFallback(msg) }
        }
      } finally {
        if (rowId > 0L) {
          activeJobs.remove(rowId)
          clearSnapshot(rowId)
          if (slotHeld) releaseDownloadSlot(rowId)
        }
        if (countedExternal) {
          externalActiveCount.decrementAndGet()
          notifyQueueChanged()
        }
      }
    }
  }

  /**
   * Runs up to [DownloadPreferences.maxConcurrentDownloads] queued transfers simultaneously
   * (IDM/1DM-style). As soon as one task finishes, paused, or fails, the next queued item starts
   * automatically. Called from [DirectDownloadService].
   */
  suspend fun drainQueue(onUpdate: (ActiveSnapshot) -> Unit) = coroutineScope {
    try {
      while (true) {
        currentCoroutineContext().ensureActive()
        val maxConcurrent = downloadPreferences.maxConcurrentDownloads.get().coerceIn(1, MAX_CONCURRENT_DOWNLOADS)
        val wifiOnlyBlocked = downloadPreferences.downloadWifiOnly.get() && !isWifiConnected()
        val allRows = dao.getAll()
        val pending =
          if (wifiOnlyBlocked || pendingMuxRegistrations.get() > 0) {
            emptyList()
          } else {
            allRows
              .filter {
                it.status == AppDownloadStatus.QUEUED.name &&
                  !isPluginEntity(it) &&
                  it.id !in inFlightIds &&
                  it.id !in externalManagedIds
              }
              .sortedBy { it.timeQueued }
          }

        for (candidate in pending) {
          val usedSlots = synchronized(runningSlotIds) { runningSlotIds.size }
          if (queueWorkerJobs.size >= maxConcurrent || usedSlots >= maxConcurrent) break
          if (!inFlightIds.add(candidate.id)) continue
          synchronized(runningSlotIds) { runningSlotIds.add(candidate.id) }
          val job =
            launch {
              try {
                runDownload(candidate, onUpdate)
              } finally {
                queueWorkerJobs.remove(candidate.id)
                activeJobs.remove(candidate.id)
                inFlightIds.remove(candidate.id)
                clearSnapshot(candidate.id)
                releaseDownloadSlot(candidate.id)
              }
            }
          queueWorkerJobs[candidate.id] = job
          activeJobs[candidate.id] = job
        }

        if (queueWorkerJobs.isEmpty()) {
          if (wifiOnlyBlocked) {
            // Keep service alive lightly? Better: pause cleanly and let user resume on Wi-Fi or toggle off.
            break
          }
          // Double-check DB before exiting so a task enqueued milliseconds ago isn't missed.
          val hasMore =
            dao.getAll().any {
              it.status == AppDownloadStatus.QUEUED.name &&
                !isPluginEntity(it) &&
                it.id !in inFlightIds &&
                it.id !in externalManagedIds
            }
          if (!hasMore) break
          val usedSlots = synchronized(runningSlotIds) { runningSlotIds.size }
          if (usedSlots >= maxConcurrent || pendingMuxRegistrations.get() > 0) {
            // All slots are held by external (plugin / muxed) downloads; wait instead of spinning.
            queueSignal.receive()
          }
          continue
        }
        queueSignal.receive()
      }
    } finally {
      queueWorkerJobs.values.toList().forEach { it.cancel() }
      queueWorkerJobs.clear()
      inFlightIds.clear()
    }
  }

  fun queuedCount(): Int = downloads.value.count { it.status == AppDownloadStatus.QUEUED }

  /** Cancels all active transfers (used by notification Cancel action). */
  fun cancelActive() {
    val ids = (_activeSnapshots.value.keys + queueWorkerJobs.keys + activeJobs.keys).distinct()
    ids.forEach { cancel(it) }
  }

  private suspend fun runDownload(
    entity: DownloadItemEntity,
    onUpdate: (ActiveSnapshot) -> Unit,
  ) {
    val id = entity.id
    cancelledIds.remove(id)
    pausedIds.remove(id)
    dao.update(entity.copy(status = AppDownloadStatus.RUNNING.name))

    val directory = File(entity.dirPath)
    val finalFile = File(directory, entity.fileName)
    val partFile = partialFile(entity)

    val result =
      runCatching {
        if (!directory.exists()) directory.mkdirs()
        val legacyPart = File(directory, entity.fileName + PART_SUFFIX)
        if (!partFile.exists() && legacyPart.isFile) {
          val owners = dao.getAll().count {
            File(it.dirPath).canonicalPath == directory.canonicalPath && it.fileName.equals(entity.fileName, ignoreCase = true)
          }
          if (owners == 1 && !finalFile.exists()) {
            java.nio.file.Files.move(legacyPart.toPath(), partFile.toPath())
          } else {
            Log.w(TAG, "Leaving ambiguous legacy partial download untouched for item $id")
          }
        }
        val headers = decodeHeaders(entity.stagingPath)
        val partsMetaFile = File(partFile.parentFile, partFile.name + PARTS_META_SUFFIX)
        val configuredParts = downloadPreferences.downloadPartsCount.get().coerceIn(1, MAX_PARTS)

        // 0. Built-in pure-Kotlin HLS (.m3u8) / DASH (.mpd) engines — no yt-dlp or plugin required.
        if (isHlsUrl(entity.url)) {
          _nonResumableIds.value = _nonResumableIds.value - id
          return@runCatching runHlsDownload(
            id = id,
            entity = entity,
            headers = headers,
            partFile = partFile,
            finalFile = finalFile,
            configuredParts = partConcurrencyOverrides[id] ?: configuredParts,
            onUpdate = onUpdate,
          )
        }
        if (isDashUrl(entity.url)) {
          _nonResumableIds.value = _nonResumableIds.value - id
          return@runCatching runDashDownload(
            id = id,
            entity = entity,
            headers = headers,
            partFile = partFile,
            finalFile = finalFile,
            configuredParts = partConcurrencyOverrides[id] ?: configuredParts,
            onUpdate = onUpdate,
          )
        }

        // 1. Resume existing multi-part download if its sidecar metadata is present.
        val existingPartsState = readPartsMeta(partsMetaFile, entity.url)
        if (existingPartsState != null && partFile.isFile) {
          _nonResumableIds.value = _nonResumableIds.value - id
          return@runCatching runMultiPartDownload(
            id = id,
            entity = entity,
            headers = headers,
            partFile = partFile,
            finalFile = finalFile,
            partsMetaFile = partsMetaFile,
            totalBytes = existingPartsState.first,
            segments = existingPartsState.second,
            onUpdate = onUpdate,
          )
        }

        // 2. Fresh transfer with >1 configured part: probe HEAD for Range support.
        var resumeFrom = if (partFile.isFile && !partsMetaFile.exists()) partFile.length() else 0L
        if (resumeFrom == 0L) {
          val connectingSnap =
            ActiveSnapshot(
              id = id,
              title = entity.title.ifBlank { entity.fileName },
              progress = entity.progress,
              downloadedBytes = 0L,
              totalBytes = entity.totalBytes,
              speedBytesPerSec = 0L,
              resumable = true,
              partsCount = 1,
              statusText = "Connecting…",
              etaText = "Connecting",
            )
          publishSnapshot(connectingSnap)
          onUpdate(connectingSnap)
          val probe = probeRangeSupport(id, entity.url, headers)
          if (id in cancelledIds) throw CancelledDownloadException()
          if (id in pausedIds) throw PausedDownloadException()
          if (probe != null) {
            if (probe.first) {
              _nonResumableIds.value = _nonResumableIds.value - id
            } else {
              _nonResumableIds.value = _nonResumableIds.value + id
            }
          }
          if (configuredParts > 1 && probe != null && probe.first && probe.second >= MIN_MULTIPART_BYTES) {
            val totalBytes = probe.second
            val freeSpace = runCatching { directory.usableSpace }.getOrDefault(Long.MAX_VALUE)
            if (freeSpace in 1L until totalBytes) {
              throw IOException("Not enough storage space (need ${formatBytes(totalBytes)}, free ${formatBytes(freeSpace)})")
            }
            val effectiveParts =
              configuredParts
                .coerceAtMost((totalBytes / MIN_PART_SLICE_BYTES).toInt().coerceAtLeast(1))
                .coerceIn(1, MAX_PARTS)
            if (effectiveParts > 1) {
              val preparingSnap =
                ActiveSnapshot(
                  id = id,
                  title = entity.title.ifBlank { entity.fileName },
                  progress = 0,
                  downloadedBytes = 0L,
                  totalBytes = totalBytes,
                  speedBytesPerSec = 0L,
                  resumable = true,
                  partsCount = effectiveParts,
                  statusText = "Preparing file…",
                  etaText = "Starting",
                )
              publishSnapshot(preparingSnap)
              onUpdate(preparingSnap)
              val segments = buildSegments(totalBytes, effectiveParts)
              RandomAccessFile(partFile, "rw").use { it.setLength(totalBytes) }
              writePartsMeta(partsMetaFile, entity.url, totalBytes, segments)
              return@runCatching runMultiPartDownload(
                id = id,
                entity = entity,
                headers = headers,
                partFile = partFile,
                finalFile = finalFile,
                partsMetaFile = partsMetaFile,
                totalBytes = totalBytes,
                segments = segments,
                onUpdate = onUpdate,
              )
            }
          }
        }

        // 3. Fallback single-stream download (small files or servers without Range support).
        // Retry once cleanly from byte 0 if a server rejects a stale Range offset with HTTP 416.
        var publishedFile: File = finalFile
        var totalFromStream = 0L
        var retriedWithoutRange = false
        while (true) {
          val requestBuilder =
            Request.Builder()
              .url(entity.url)
              .get()
              .header("Accept-Encoding", "identity")
          headers.forEach { (key, value) -> requestBuilder.header(key, value) }
          if (resumeFrom > 0) requestBuilder.header("Range", "bytes=$resumeFrom-")

          val call = httpClient.newCall(requestBuilder.build())
          activeCalls[id] = call
          var shouldRetryFresh = false
          try {
            call.awaitResponse().use { response ->
              if (resumeFrom > 0 && response.code == 416 && !retriedWithoutRange) {
                Log.w(TAG, "HTTP 416 for item $id; clearing stale partial file and restarting cleanly")
                _nonResumableIds.value = _nonResumableIds.value + id
                partFile.delete()
                resumeFrom = 0L
                retriedWithoutRange = true
                shouldRetryFresh = true
                return@use
              }
              if (resumeFrom > 0 && response.code != 206) {
                // Server ignored the range; mark non-resumable and restart cleanly.
                _nonResumableIds.value = _nonResumableIds.value + id
                partFile.delete()
                resumeFrom = 0
              }
              if (response.code == 403) {
                throw IllegalStateException("Link expired (HTTP 403) — tap Page to re-grab or use Media Plugin")
              }
              check(response.isSuccessful) { "HTTP ${response.code}" }
              val respContentType = response.header("Content-Type").orEmpty().lowercase()
              val extLower = entity.fileName.substringAfterLast('.', "").lowercase()
              val expectsMedia = extLower in setOf("mp4", "m4v", "mkv", "webm", "avi", "mov", "ts", "m4a", "mp3", "aac", "opus", "flac", "wav")
              if (expectsMedia &&
                (respContentType.contains("mpegurl") || respContentType.contains("dash+xml") || respContentType.contains("text/html"))
              ) {
                partFile.delete()
                throw IllegalStateException("Server returned a playlist/webpage ($respContentType) instead of video — try Refresh or Media Plugin")
              }
              if (resumeFrom == 0L && response.header("Accept-Ranges")?.lowercase()?.contains("bytes") == false) {
                _nonResumableIds.value = _nonResumableIds.value + id
              }
              if (resumeFrom > 0) {
                val rangeStart = response.header("Content-Range")
                  ?.substringAfter("bytes ", "")?.substringBefore('-')?.toLongOrNull()
                check(rangeStart == resumeFrom) { "Server returned an incorrect download resume range" }
              }
              val body = response.body
              val totalBytes =
                body.contentLength().takeIf { it > 0 }?.plus(resumeFrom) ?: 0L

              var downloaded = resumeFrom
              var windowBytes = 0L
              var windowStart = System.currentTimeMillis()
              var lastDbWrite = 0L

              body.byteStream().use { input ->
                FileOutputStream(partFile, resumeFrom > 0).use { output ->
                  val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                  while (true) {
                    currentCoroutineContext().ensureActive()
                    if (id in cancelledIds) throw CancelledDownloadException()
                    if (id in pausedIds) throw PausedDownloadException()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    windowBytes += read
                    applySpeedLimit(read)

                    val now = System.currentTimeMillis()
                    if (now - windowStart >= PROGRESS_INTERVAL_MS) {
                      val speed = windowBytes * 1000 / (now - windowStart).coerceAtLeast(1)
                      windowBytes = 0
                      windowStart = now
                      val progress =
                        if (totalBytes > 0) ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100) else 0
                      val snapshot =
                        ActiveSnapshot(
                          id = id,
                          title = entity.title.ifBlank { entity.fileName },
                          progress = progress,
                          downloadedBytes = downloaded,
                          totalBytes = totalBytes,
                          speedBytesPerSec = speed,
                          resumable = id !in _nonResumableIds.value,
                          partsCount = 1,
                          segmentProgress = listOf(progress / 100f),
                        )
                      publishSnapshot(snapshot)
                      onUpdate(snapshot)
                      if (now - lastDbWrite >= DB_WRITE_INTERVAL_MS) {
                        lastDbWrite = now
                        dao.findById(id)?.let {
                          dao.update(it.copy(progress = progress, totalBytes = totalBytes))
                        }
                      }
                    }
                  }
                }
              }

              if (id in pausedIds) throw PausedDownloadException()
              if (id in cancelledIds || dao.findById(id) == null) throw CancelledDownloadException()
              if (expectsMedia && partFile.isFile && partFile.length() in 1L..65_536L) {
                val head =
                  runCatching {
                    partFile.inputStream().use { ins ->
                      val buf = ByteArray(256)
                      val n = ins.read(buf)
                      if (n > 0) String(buf, 0, n, Charsets.UTF_8).trimStart().lowercase() else ""
                    }
                  }.getOrDefault("")
                if (head.startsWith("#extm3u") || head.startsWith("<!doctype html") || head.startsWith("<html") || head.startsWith("<?xml")) {
                  partFile.delete()
                  throw IllegalStateException("Downloaded file was a playlist/webpage instead of video — try Refresh or Media Plugin")
                }
              }
              publishedFile = DownloadOutputReservations.publish(partFile, finalFile)
              totalFromStream = totalBytes.takeIf { it > 0 } ?: publishedFile.length()
            }
          } finally {
            activeCalls.remove(id, call)
          }
          if (!shouldRetryFresh) break
        }
        publishedFile to totalFromStream
      }

    result
      .onSuccess { (savedFile, total) ->
        dao.findById(id)?.let {
          dao.update(
            it.copy(
              fileName = savedFile.name,
              status = AppDownloadStatus.SUCCESS.name,
              progress = 100,
              totalBytes = total,
              failureReason = null,
              stagingPath = null,
            ),
          )
        }
        retryAttempts.remove(id)
        partConcurrencyOverrides.remove(id)
        notifyCompletedMedia(context, savedFile)
      }.onFailure { error ->
        if (error is CancellationException) throw error
        when {
          error is CancelledDownloadException || id in cancelledIds -> {
            retryAttempts.remove(id)
            partConcurrencyOverrides.remove(id)
            runCatching { partFile.delete() }
            runCatching { File(partFile.parentFile, partialFile(entity).name + PARTS_META_SUFFIX).delete() }
            HlsDownloadEngine.cleanupWorkDir(partFile)
            DashDownloadEngine.cleanupWorkDir(partFile)
            _nonResumableIds.value = _nonResumableIds.value - id
            dao.findById(id)?.let { dao.update(it.copy(status = AppDownloadStatus.CANCELLED.name)) }
          }
          error is PausedDownloadException || id in pausedIds -> {
            val partsMetaFile = File(partFile.parentFile, partFile.name + PARTS_META_SUFFIX)
            val savedBytes =
              when {
                isHlsUrl(entity.url) -> HlsDownloadEngine.savedWorkBytes(partFile)
                isDashUrl(entity.url) -> DashDownloadEngine.savedWorkBytes(partFile)
                else ->
                  readPartsMeta(partsMetaFile, entity.url)?.second?.sumOf { it.written }
                    ?: if (partFile.isFile) partFile.length() else 0L
              }
            dao.findById(id)?.let { cur ->
              val pct =
                if (cur.totalBytes > 0L) ((savedBytes * 100L) / cur.totalBytes).toInt().coerceIn(0, 99) else cur.progress
              dao.update(cur.copy(status = AppDownloadStatus.PAUSED.name, progress = pct, failureReason = null))
            }
          }
          downloadPreferences.downloadAutoRetry.get() &&
            isTransientNetworkError(error) &&
            (retryAttempts[id] ?: 0) < MAX_AUTO_RETRIES -> {
            val attempt = (retryAttempts[id] ?: 0) + 1
            retryAttempts[id] = attempt
            // Adaptively step down parallel connections when servers/5G drop concurrent streams.
            val nextConcurrency = when (attempt) {
              1 -> 4
              2 -> 2
              else -> 1
            }
            partConcurrencyOverrides[id] = nextConcurrency
            val backoffMs = when (attempt) {
              1 -> 2_000L
              2 -> 5_000L
              else -> 10_000L
            }
            val partsMetaFile = File(partFile.parentFile, partFile.name + PARTS_META_SUFFIX)
            val savedBytes =
              when {
                isHlsUrl(entity.url) -> HlsDownloadEngine.savedWorkBytes(partFile)
                isDashUrl(entity.url) -> DashDownloadEngine.savedWorkBytes(partFile)
                else ->
                  readPartsMeta(partsMetaFile, entity.url)?.second?.sumOf { it.written }
                    ?: if (partFile.isFile && !partsMetaFile.exists()) partFile.length() else 0L
              }
            val curEntity = dao.findById(id) ?: entity
            val pct =
              if (curEntity.totalBytes > 0L) ((savedBytes * 100L) / curEntity.totalBytes).toInt().coerceIn(0, 99)
              else curEntity.progress
            Log.w(TAG, "Transient download error for item $id (retry $attempt/$MAX_AUTO_RETRIES, workers=$nextConcurrency in ${backoffMs}ms): ${error.message}")
            publishSnapshot(
              ActiveSnapshot(
                id = id,
                title = curEntity.title.ifBlank { curEntity.fileName },
                progress = pct,
                downloadedBytes = savedBytes,
                totalBytes = curEntity.totalBytes,
                speedBytesPerSec = 0L,
                resumable = id !in _nonResumableIds.value,
                partsCount = nextConcurrency,
                statusText = "Network drop — retrying ($attempt/$MAX_AUTO_RETRIES)...",
                etaText = "Retrying",
              ),
            )
            delay(backoffMs)
            if (id !in pausedIds && id !in cancelledIds) {
              dao.findById(id)?.let { cur ->
                dao.update(cur.copy(status = AppDownloadStatus.QUEUED.name, progress = pct, failureReason = null))
              }
              notifyQueueChanged()
            }
          }
          else -> {
            retryAttempts.remove(id)
            partConcurrencyOverrides.remove(id)
            Log.e(TAG, "Download failed for ${entity.url}", error)
            // Keep the .part file so retry resumes from where it stopped.
            dao.findById(id)?.let {
              dao.update(
                it.copy(
                  status = AppDownloadStatus.FAILED.name,
                  failureReason = error.message ?: error.javaClass.simpleName,
                ),
              )
            }
          }
        }
      }
    cancelledIds.remove(id)
    pausedIds.remove(id)
  }

  /**
   * Updates an expired/failed download with a fresh direct URL (keeping any partial `.part` /
   * `.parts` progress intact) and re-queues it immediately.
   */
  fun replaceUrlAndResume(
    id: Long,
    newUrl: String,
    newHeaders: Map<String, String> = emptyMap(),
    newSourceUrl: String? = null,
  ) {
    val cleanUrl = newUrl.trim()
    if (cleanUrl.isBlank()) return
    pausedIds.remove(id)
    cancelledIds.remove(id)
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      val partFile = partialFile(entity)
      val partsMetaFile = File(partFile.parentFile, partFile.name + PARTS_META_SUFFIX)
      // Rewrite line 0 of existing `.parts` metadata so resume continues from saved segment offsets.
      val existing = readPartsMeta(partsMetaFile, entity.url)
      if (existing != null) {
        writePartsMeta(partsMetaFile, cleanUrl, existing.first, existing.second)
      }
      if (!isManifestUrl(cleanUrl) && isPluginEntity(entity) && !isLikelyDirectMediaUrl(cleanUrl)) {
        val upgradedSourceUrl =
          newSourceUrl
            ?.trim()
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: (entity.sourceUrl ?: cleanUrl)
        val sourceIsRealPage =
          upgradedSourceUrl.startsWith("http", ignoreCase = true) && !isManifestUrl(upgradedSourceUrl)
        val targetPluginUrl = if (sourceIsRealPage) upgradedSourceUrl else cleanUrl
        val client = lastPluginClient ?: lazyFallbackPluginClient
        val fmt = pluginFormatSelector(entity)?.takeIf { !it.equals("best", true) } ?: "bv*+ba/b"
        dao.update(
          entity.copy(
            url = targetPluginUrl,
            sourceUrl = upgradedSourceUrl,
            stagingPath = "$PLUGIN_MARKER_PREFIX$fmt",
            failureReason = null,
          ),
        )
        enqueuePluginDownload(
          url = targetPluginUrl,
          directory = File(entity.dirPath),
          title = entity.title.ifBlank { entity.fileName.substringBeforeLast('.') },
          pluginClient = client,
          sourceUrl = upgradedSourceUrl,
          formatSelector = fmt,
          headers = newHeaders,
          existingRowId = entity.id,
          keepRowOnFailure = true,
          onFallback = { reason ->
            Toast.makeText(context, "Download failed: $reason", Toast.LENGTH_LONG).show()
          },
        )
        return@launch
      }
      val mergedHeaders = decodeHeaders(entity.stagingPath) + newHeaders
      val upgradedSourceUrl =
        newSourceUrl
          ?.trim()
          ?.takeIf { it.startsWith("http", ignoreCase = true) }
          ?: entity.sourceUrl
      dao.update(
        entity.copy(
          url = cleanUrl,
          sourceUrl = upgradedSourceUrl,
          stagingPath = encodeHeaders(mergedHeaders),
          status = AppDownloadStatus.QUEUED.name,
          failureReason = null,
        ),
      )
      DirectDownloadService.start(context)
      notifyQueueChanged()
    }
  }

  private suspend fun runHlsDownload(
    id: Long,
    entity: DownloadItemEntity,
    headers: Map<String, String>,
    partFile: File,
    finalFile: File,
    configuredParts: Int,
    onUpdate: (ActiveSnapshot) -> Unit,
  ): Pair<File, Long> {
    val preferredHeight =
      headers.entries
        .firstOrNull { it.key.equals(HEADER_HLS_HEIGHT, ignoreCase = true) }
        ?.value
        ?.toIntOrNull()
        ?: 0
    val callBucket = activeMultiCalls.computeIfAbsent(id) { Collections.synchronizedSet(mutableSetOf()) }
    val lastDbWrite = AtomicLong(0L)
    val effectiveWorkers = configuredParts.coerceIn(1, 8)
    val resultFile =
      try {
        HlsDownloadEngine.download(
          httpClient = httpClient,
          manifestUrl = entity.url,
          headers = headers,
          preferredHeight = preferredHeight,
          isAudioOnly = entity.isAudio,
          partFile = partFile,
          requestedFinalFile = finalFile,
          concurrency = effectiveWorkers,
          shouldStop = { id in pausedIds || id in cancelledIds },
          onCallRegistered = { call -> callBucket.add(call) },
          onCallFinished = { call -> callBucket.remove(call) },
          onBytesRead = { bytes -> applySpeedLimit(bytes) },
          onProgress = { p ->
            val pct =
              if (p.totalSegments > 0) {
                ((p.completedSegments * 100L) / p.totalSegments).toInt().coerceIn(0, 99)
              } else {
                0
              }
            val snap =
              ActiveSnapshot(
                id = id,
                title = entity.title.ifBlank { entity.fileName },
                progress = pct,
                downloadedBytes = p.downloadedBytes,
                totalBytes = p.estimatedTotalBytes,
                speedBytesPerSec = p.speedBytesPerSec,
                resumable = true,
                partsCount = effectiveWorkers,
                statusText = p.statusText,
                etaText = p.etaText,
              )
            publishSnapshot(snap)
            onUpdate(snap)
            val now = System.currentTimeMillis()
            val prev = lastDbWrite.get()
            if (now - prev >= DB_WRITE_INTERVAL_MS && lastDbWrite.compareAndSet(prev, now)) {
              scope.launch {
                dao.findById(id)?.let { cur ->
                  dao.update(cur.copy(progress = pct, totalBytes = p.estimatedTotalBytes))
                }
              }
            }
          },
        )
      } catch (e: CancellationException) {
        when {
          id in pausedIds -> throw PausedDownloadException()
          id in cancelledIds -> throw CancelledDownloadException()
          else -> throw e
        }
      } finally {
        activeMultiCalls.remove(id)
      }

    if (id in pausedIds) throw PausedDownloadException()
    if (id in cancelledIds || dao.findById(id) == null) throw CancelledDownloadException()

    val savedFile = DownloadOutputReservations.publish(partFile, resultFile.file)
    HlsDownloadEngine.cleanupWorkDir(partFile)
    return savedFile to (resultFile.totalBytes.takeIf { it > 0L } ?: savedFile.length())
  }

  private suspend fun runDashDownload(
    id: Long,
    entity: DownloadItemEntity,
    headers: Map<String, String>,
    partFile: File,
    finalFile: File,
    configuredParts: Int,
    onUpdate: (ActiveSnapshot) -> Unit,
  ): Pair<File, Long> {
    val preferredHeight =
      headers.entries
        .firstOrNull { it.key.equals(HEADER_HLS_HEIGHT, ignoreCase = true) }
        ?.value
        ?.toIntOrNull()
        ?: 0
    val callBucket = activeMultiCalls.computeIfAbsent(id) { Collections.synchronizedSet(mutableSetOf()) }
    val lastDbWrite = AtomicLong(0L)
    val effectiveWorkers = configuredParts.coerceIn(1, 8)
    val resultFile =
      try {
        DashDownloadEngine.download(
          httpClient = httpClient,
          manifestUrl = entity.url,
          headers = headers,
          preferredHeight = preferredHeight,
          isAudioOnly = entity.isAudio,
          partFile = partFile,
          requestedFinalFile = finalFile,
          concurrency = effectiveWorkers,
          shouldStop = { id in pausedIds || id in cancelledIds },
          onCallRegistered = { call -> callBucket.add(call) },
          onCallFinished = { call -> callBucket.remove(call) },
          onBytesRead = { bytes -> applySpeedLimit(bytes) },
          onProgress = { p ->
            val pct =
              if (p.totalSegments > 0) {
                ((p.completedSegments * 100L) / p.totalSegments).toInt().coerceIn(0, 99)
              } else {
                0
              }
            val snap =
              ActiveSnapshot(
                id = id,
                title = entity.title.ifBlank { entity.fileName },
                progress = pct,
                downloadedBytes = p.downloadedBytes,
                totalBytes = p.estimatedTotalBytes,
                speedBytesPerSec = p.speedBytesPerSec,
                resumable = true,
                partsCount = effectiveWorkers,
                statusText = p.statusText,
                etaText = p.etaText,
              )
            publishSnapshot(snap)
            onUpdate(snap)
            val now = System.currentTimeMillis()
            val prev = lastDbWrite.get()
            if (now - prev >= DB_WRITE_INTERVAL_MS && lastDbWrite.compareAndSet(prev, now)) {
              scope.launch {
                dao.findById(id)?.let { cur ->
                  dao.update(cur.copy(progress = pct, totalBytes = p.estimatedTotalBytes))
                }
              }
            }
          },
        )
      } catch (e: CancellationException) {
        when {
          id in pausedIds -> throw PausedDownloadException()
          id in cancelledIds -> throw CancelledDownloadException()
          else -> throw e
        }
      } finally {
        activeMultiCalls.remove(id)
      }

    if (id in pausedIds) throw PausedDownloadException()
    if (id in cancelledIds || dao.findById(id) == null) throw CancelledDownloadException()

    val savedFile = DownloadOutputReservations.publish(partFile, resultFile.file)
    DashDownloadEngine.cleanupWorkDir(partFile)
    return savedFile to (resultFile.totalBytes.takeIf { it > 0L } ?: savedFile.length())
  }

  private class DownloadSegment(
    val start: Long,
    val end: Long,
    @Volatile var written: Long = 0L,
  ) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
    val fraction: Float get() = if (length > 0L) (written.toFloat() / length.toFloat()).coerceIn(0f, 1f) else 0f
  }

  private suspend fun probeRangeSupport(
    id: Long,
    url: String,
    headers: Map<String, String>,
  ): Pair<Boolean, Long>? =
    runCatching {
      val req =
        Request.Builder()
          .url(url)
          .head()
          .header("Accept-Encoding", "identity")
          .apply { headers.forEach { (k, v) -> header(k, v) } }
          .build()
      val call = httpClient.newCall(req)
      activeCalls[id] = call
      try {
        call.awaitResponse().use { resp ->
          if (!resp.isSuccessful) return@use null
          val acceptRanges = resp.header("Accept-Ranges").orEmpty().lowercase()
          val length = resp.header("Content-Length")?.toLongOrNull() ?: resp.body.contentLength()
          (acceptRanges.contains("bytes") && length > 0L) to length
        }
      } finally {
        activeCalls.remove(id, call)
      }
    }.getOrNull()

  private fun buildSegments(totalBytes: Long, parts: Int): List<DownloadSegment> {
    val chunkSize = totalBytes / parts
    return List(parts) { index ->
      val start = index * chunkSize
      val end = if (index == parts - 1) totalBytes - 1L else (start + chunkSize - 1L)
      DownloadSegment(start = start, end = end, written = 0L)
    }
  }

  private fun writePartsMeta(
    metaFile: File,
    url: String,
    totalBytes: Long,
    segments: List<DownloadSegment>,
  ) {
    runCatching {
      val content = buildString {
        appendLine(url)
        appendLine(totalBytes)
        segments.forEach { appendLine("${it.start}:${it.end}:${it.written}") }
      }
      val tmp = File(metaFile.parentFile, metaFile.name + ".tmp")
      tmp.writeText(content)
      if (!tmp.renameTo(metaFile)) {
        metaFile.writeText(content)
        tmp.delete()
      }
    }
  }

  private fun readPartsMeta(
    metaFile: File,
    expectedUrl: String,
  ): Pair<Long, List<DownloadSegment>>? =
    runCatching {
      if (!metaFile.isFile) return@runCatching null
      val lines = metaFile.readLines()
      if (lines.size < 3 || lines[0] != expectedUrl) return@runCatching null
      val totalBytes = lines[1].toLongOrNull()?.takeIf { it > 0L } ?: return@runCatching null
      val segments =
        lines.drop(2).mapNotNull { line ->
          val cols = line.split(':')
          if (cols.size != 3) return@mapNotNull null
          val s = cols[0].toLongOrNull() ?: return@mapNotNull null
          val e = cols[1].toLongOrNull() ?: return@mapNotNull null
          val w = cols[2].toLongOrNull() ?: 0L
          if (s < 0L || e < s || e >= totalBytes) return@mapNotNull null
          DownloadSegment(s, e, w.coerceIn(0L, e - s + 1L))
        }
      if (segments.isEmpty()) null else totalBytes to segments
    }.getOrNull()

  private suspend fun runMultiPartDownload(
    id: Long,
    entity: DownloadItemEntity,
    headers: Map<String, String>,
    partFile: File,
    finalFile: File,
    partsMetaFile: File,
    totalBytes: Long,
    segments: List<DownloadSegment>,
    onUpdate: (ActiveSnapshot) -> Unit,
  ): Pair<File, Long> {
    val totalDownloaded = AtomicLong(segments.sumOf { it.written })
    val windowBytes = AtomicLong(0L)
    val windowStart = AtomicLong(System.currentTimeMillis())
    val lastDbWrite = AtomicLong(0L)
    val metaWriteLock = Any()
    val unsupportedRange = AtomicBoolean(false)
    val maxWorkers = (partConcurrencyOverrides[id] ?: segments.size).coerceIn(1, segments.size)
    val workerSemaphore = Semaphore(maxWorkers)
    val callSet = Collections.synchronizedSet(mutableSetOf<okhttp3.Call>())
    activeMultiCalls[id] = callSet

    dao.findById(id)?.let { dao.update(it.copy(totalBytes = totalBytes)) }

    try {
      coroutineScope {
        val jobs =
          segments.map { segment ->
            async(Dispatchers.IO) {
              if (segment.written >= segment.length) return@async
              workerSemaphore.withPermit {
                var segmentAttempts = 0
                while (segment.written < segment.length) {
                  currentCoroutineContext().ensureActive()
                  if (id in cancelledIds) throw CancelledDownloadException()
                  if (id in pausedIds) throw PausedDownloadException()
                  val rangeStart = segment.start + segment.written
                  val rangeEnd = segment.end
                  val req =
                    Request.Builder()
                      .url(entity.url)
                      .get()
                      .header("Accept-Encoding", "identity")
                      .header("Range", "bytes=$rangeStart-$rangeEnd")
                      .apply { headers.forEach { (k, v) -> header(k, v) } }
                      .build()
                  val call = httpClient.newCall(req)
                  callSet.add(call)
                  var bytesThisAttempt = 0L
                  try {
                    call.awaitResponse().use { response ->
                      val code = response.code
                      if (code == 200 || code == 416) {
                        unsupportedRange.set(true)
                        throw IllegalStateException("Range unsupported (HTTP $code)")
                      }
                      if (code != 206) {
                        // Transient server/proxy limit (e.g. 429, 500, 502, 503, 504): never wipe progress.
                        throw IOException("Range HTTP $code")
                      }
                      val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                      response.body.byteStream().use { input ->
                        RandomAccessFile(partFile, "rw").use { raf ->
                          raf.seek(rangeStart)
                          var remaining = rangeEnd - rangeStart + 1L
                          while (remaining > 0L) {
                            currentCoroutineContext().ensureActive()
                            if (id in cancelledIds) throw CancelledDownloadException()
                            if (id in pausedIds) throw PausedDownloadException()
                            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                            val read = input.read(buffer, 0, toRead)
                            if (read < 0) break
                            raf.write(buffer, 0, read)
                            segment.written += read
                            bytesThisAttempt += read
                            remaining -= read
                            val curTotal = totalDownloaded.addAndGet(read.toLong())
                            windowBytes.addAndGet(read.toLong())
                            applySpeedLimit(read)

                            val now = System.currentTimeMillis()
                            val startMs = windowStart.get()
                            if (now - startMs >= PROGRESS_INTERVAL_MS && windowStart.compareAndSet(startMs, now)) {
                              val bytesInWindow = windowBytes.getAndSet(0L)
                              val speed = bytesInWindow * 1000 / (now - startMs).coerceAtLeast(1L)
                              val progress = ((curTotal * 100L) / totalBytes).toInt().coerceIn(0, 100)
                              val snapshot =
                                ActiveSnapshot(
                                  id = id,
                                  title = entity.title.ifBlank { entity.fileName },
                                  progress = progress,
                                  downloadedBytes = curTotal,
                                  totalBytes = totalBytes,
                                  speedBytesPerSec = speed,
                                  resumable = true,
                                  partsCount = segments.size,
                                  segmentProgress = segments.map { it.fraction },
                                )
                              publishSnapshot(snapshot)
                              onUpdate(snapshot)
                              val prevDb = lastDbWrite.get()
                              if (now - prevDb >= DB_WRITE_INTERVAL_MS && lastDbWrite.compareAndSet(prevDb, now)) {
                                synchronized(metaWriteLock) {
                                  writePartsMeta(partsMetaFile, entity.url, totalBytes, segments)
                                }
                                dao.findById(id)?.let {
                                  dao.update(it.copy(progress = progress, totalBytes = totalBytes))
                                }
                              }
                            }
                          }
                        }
                      }
                    }
                    if (segment.written < segment.length) {
                      // Premature EOF from router/proxy timeout: resume only remaining bytes of this segment.
                      if (bytesThisAttempt > 0L) {
                        segmentAttempts = 0
                      } else {
                        segmentAttempts++
                        if (segmentAttempts > MAX_SEGMENT_RETRIES) {
                          throw IOException("Incomplete segment EOF (${segment.written}/${segment.length} bytes)")
                        }
                        delay(1_200L * segmentAttempts)
                      }
                    } else {
                      break
                    }
                  } catch (e: Throwable) {
                    if (e is CancellationException || e is CancelledDownloadException || e is PausedDownloadException ||
                      unsupportedRange.get() || id in cancelledIds || id in pausedIds ||
                      !isTransientNetworkError(e)
                    ) {
                      throw e
                    }
                    // Reset retry counter if this attempt actually streamed data before dropping.
                    if (bytesThisAttempt > 0L) {
                      segmentAttempts = 1
                    } else {
                      segmentAttempts++
                    }
                    if (segmentAttempts > MAX_SEGMENT_RETRIES) throw e
                    synchronized(metaWriteLock) {
                      writePartsMeta(partsMetaFile, entity.url, totalBytes, segments)
                    }
                    Log.w(TAG, "Segment drop for item $id (retry $segmentAttempts/$MAX_SEGMENT_RETRIES): ${e.message}")
                    delay(1_200L * segmentAttempts)
                  } finally {
                    callSet.remove(call)
                  }
                }
              }
            }
          }
        jobs.awaitAll()
      }
    } catch (e: Throwable) {
      synchronized(metaWriteLock) {
        if (id !in cancelledIds) writePartsMeta(partsMetaFile, entity.url, totalBytes, segments)
      }
      if (unsupportedRange.get()) {
        _nonResumableIds.value = _nonResumableIds.value + id
        runCatching { partsMetaFile.delete() }
        runCatching { partFile.delete() }
      }
      throw e
    } finally {
      activeMultiCalls.remove(id)?.forEach { call -> runCatching { call.cancel() } }
    }

    if (id in pausedIds) {
      synchronized(metaWriteLock) { writePartsMeta(partsMetaFile, entity.url, totalBytes, segments) }
      throw PausedDownloadException()
    }
    if (id in cancelledIds || dao.findById(id) == null) throw CancelledDownloadException()
    val finalWritten = segments.sumOf { it.written }
    check(finalWritten == totalBytes) { "Incomplete multi-part download ($finalWritten/$totalBytes bytes)" }
    runCatching { partsMetaFile.delete() }
    _nonResumableIds.value = _nonResumableIds.value - id
    val publishedFile = DownloadOutputReservations.publish(partFile, finalFile)
    return publishedFile to totalBytes
  }

  /**
   * Fetches external subtitle tracks as sidecar files named `<videoBaseName>.<label>.<ext>`.
   * Failures are logged and skipped: subtitles must never block a video download.
   */
  private fun enqueueSubtitleSidecars(
    directory: File,
    videoFileName: String,
    tracks: List<PlaybackSubtitleTrack>,
    downloadId: Long,
    queuedAt: Long,
  ) {
    if (tracks.isEmpty()) return
    val baseName = videoFileName.substringBeforeLast('.')
    scope.launch {
      tracks.forEachIndexed { index, track ->
        runCatching {
          val extension = subtitleExtension(track.url)
          val label =
            DownloadLocations
              .sanitizeName(track.languageCode ?: track.label.ifBlank { "sub${index + 1}" })
              .replace(' ', '_')
              .take(24)
          val target = File(directory, "$baseName.$label.$extension")
          if (target.isFile && target.length() > 0) return@forEachIndexed
          val request = Request.Builder().url(track.url).get().build()
          httpClient.newCall(request).awaitResponse().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = response.body.bytes()
            check(body.isNotEmpty()) { "Empty subtitle body" }
            if (dao.findById(downloadId) == null) return@forEachIndexed
            if (!directory.exists()) directory.mkdirs()
            Files.write(target.toPath(), body, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)
            val owner = "$downloadId:$queuedAt"
            synchronized(sidecarOwnership) {
              val names = sidecarOwnership.getStringSet(owner, emptySet()).orEmpty() + target.name
              check(sidecarOwnership.edit().putStringSet(owner, names).commit()) { "Could not record subtitle ownership" }
            }
            if (dao.findById(downloadId) == null) {
              if (!target.delete()) Log.w(TAG, "Could not remove subtitle from deleted download $downloadId")
              sidecarOwnership.edit().remove(owner).apply()
              return@forEachIndexed
            }
          }
          Log.d(TAG, "Saved subtitle sidecar: ${target.name}")
        }.onFailure { error ->
          if (error is CancellationException) throw error
          Log.w(TAG, "Subtitle sidecar failed for ${track.url}: ${error.message}")
        }
      }
    }
  }

  /** Sidecar subtitle files saved next to a completed download. */
  fun sidecarSubtitles(download: AppDownload): List<File> {
    val owned = ownedSidecars(download).filter(File::isFile)
    val baseName = download.entity.fileName.substringBeforeLast('.')
    val siblings = download.file.parentFile?.listFiles().orEmpty()
    val mediaFiles = siblings.filter {
      it.isFile && it.extension.lowercase() in (FileTypeUtils.VIDEO_EXTENSIONS + FileTypeUtils.AUDIO_EXTENSIONS)
    }
    if (mediaFiles.any { it.name != download.entity.fileName && it.nameWithoutExtension.equals(baseName, ignoreCase = true) }) {
      Log.w(TAG, "Subtitle ownership is ambiguous for download ${download.entity.id}")
      return owned
    }
    val longerBases = mediaFiles.map { it.nameWithoutExtension }.filter { it.startsWith("$baseName.", ignoreCase = true) }
    val inferred = siblings.filter { file ->
        file.isFile &&
          file.name != download.entity.fileName &&
          !file.name.endsWith(PART_SUFFIX) &&
          (file.nameWithoutExtension.equals(baseName, ignoreCase = true) || file.nameWithoutExtension.startsWith("$baseName.", ignoreCase = true)) &&
          longerBases.none { file.nameWithoutExtension.equals(it, ignoreCase = true) || file.nameWithoutExtension.startsWith("$it.", ignoreCase = true) } &&
          file.extension.lowercase() in SUBTITLE_EXTENSIONS
      }
    return (owned + inferred).distinctBy(File::getAbsolutePath)
  }

  private fun ownedSidecars(download: AppDownload): List<File> {
    val directory = download.file.parentFile ?: return emptyList()
    val owner = "${download.id}:${download.entity.timeQueued}"
    return sidecarOwnership.getStringSet(owner, emptySet()).orEmpty().mapNotNull { name ->
      if (File(name).name != name) {
        Log.w(TAG, "Ignoring invalid subtitle ownership record for download ${download.id}")
        null
      } else File(directory, name)
    }
  }

  private suspend fun coroutineContextJob(): Job? = currentCoroutineContext()[Job]

  fun cancel(id: Long) {
    pausedIds.remove(id)
    cancelledIds.add(id)
    partConcurrencyOverrides.remove(id)
    activeCalls.remove(id)?.let { call -> runCatching { call.cancel() } }
    activeMultiCalls.remove(id)?.forEach { call -> runCatching { call.cancel() } }
    activeJobs.remove(id)?.cancel()
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      if (entity.status != AppDownloadStatus.SUCCESS.name) {
        val part = partialFile(entity)
        runCatching { part.delete() }
        runCatching { File(part.parentFile, part.name + PARTS_META_SUFFIX).delete() }
        HlsDownloadEngine.cleanupWorkDir(part)
        DashDownloadEngine.cleanupWorkDir(part)
        dao.update(entity.copy(status = AppDownloadStatus.CANCELLED.name))
      }
    }
  }

  fun pause(id: Long) {
    pausedIds.add(id)
    activeCalls.remove(id)?.let { call -> runCatching { call.cancel() } }
    activeMultiCalls.remove(id)?.forEach { call -> runCatching { call.cancel() } }
    activeJobs.remove(id)?.cancel()
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      if (entity.status == AppDownloadStatus.QUEUED.name || entity.status == AppDownloadStatus.RUNNING.name) {
        dao.update(entity.copy(status = AppDownloadStatus.PAUSED.name, failureReason = null))
      }
    }
  }

  fun resume(id: Long) {
    pausedIds.remove(id)
    retry(id)
  }

  /** Pauses every active/queued download while keeping partial progress intact (IDM-style). */
  fun pauseAll() {
    val targets =
      downloads.value.filter {
        it.status == AppDownloadStatus.RUNNING || it.status == AppDownloadStatus.QUEUED
      }
    targets.forEach { pause(it.entity.id) }
  }

  /** Resumes every paused download (respecting the simultaneous downloads limit). */
  fun resumeAll() {
    val targets = downloads.value.filter { it.status == AppDownloadStatus.PAUSED }
    targets.forEach { resume(it.entity.id) }
  }

  fun retry(id: Long) {
    pausedIds.remove(id)
    cancelledIds.remove(id)
    retryAttempts.remove(id)
    partConcurrencyOverrides.remove(id)
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      if (isPluginEntity(entity)) {
        val client = lastPluginClient ?: lazyFallbackPluginClient
        val fmt = pluginFormatSelector(entity)?.takeIf { !it.equals("best", true) } ?: "bv*+ba/b"
        val realPage =
          entity.sourceUrl
            ?.takeIf { it.startsWith("http", ignoreCase = true) && !isManifestUrl(it) }
        enqueuePluginDownload(
          url = realPage ?: entity.url,
          directory = File(entity.dirPath),
          title = entity.title.ifBlank { entity.fileName.substringBeforeLast('.') },
          pluginClient = client,
          sourceUrl = realPage ?: entity.sourceUrl ?: entity.url,
          formatSelector = fmt,
          existingRowId = entity.id,
          keepRowOnFailure = true,
          onFallback = { reason ->
            Toast.makeText(context, "Retry failed: $reason", Toast.LENGTH_LONG).show()
          },
        )
        return@launch
      }
      if (id in _nonResumableIds.value) {
        val part = partialFile(entity)
        runCatching { part.delete() }
        runCatching { File(part.parentFile, part.name + PARTS_META_SUFFIX).delete() }
        HlsDownloadEngine.cleanupWorkDir(part)
        DashDownloadEngine.cleanupWorkDir(part)
      }
      dao.update(
        entity.copy(
          status = AppDownloadStatus.QUEUED.name,
          progress = if (id in _nonResumableIds.value) 0 else entity.progress,
          failureReason = null,
        ),
      )
      DirectDownloadService.start(context)
      notifyQueueChanged()
    }
  }

  /** Removes the registry entry; optionally deletes the file and its subtitle sidecars. */
  fun remove(
    download: AppDownload,
    deleteFile: Boolean,
  ) {
    val id = download.entity.id
    if (download.isActive) {
      cancelledIds.add(id)
      activeCalls.remove(id)?.let { call -> runCatching { call.cancel() } }
      activeMultiCalls.remove(id)?.forEach { call -> runCatching { call.cancel() } }
      activeJobs.remove(id)?.cancel()
    }
    partConcurrencyOverrides.remove(id)
    scope.launch {
      val entity = download.entity
      dao.delete(entity.id)
      val part = partialFile(entity)
      runCatching { part.delete() }
      runCatching { File(part.parentFile, part.name + PARTS_META_SUFFIX).delete() }
      HlsDownloadEngine.cleanupWorkDir(part)
      DashDownloadEngine.cleanupWorkDir(part)
      if (deleteFile) {
        ownedSidecars(download).forEach {
          runCatching {
            if (it.exists() && !it.delete()) Log.w(TAG, "Could not delete owned subtitle ${it.name}")
          }.onFailure { error -> Log.w(TAG, "Could not delete owned subtitle ${it.name}", error) }
        }
        runCatching { download.file.delete() }
      }
      sidecarOwnership.edit().remove("${download.id}:${entity.timeQueued}").apply()
    }
  }

  /**
   * Renames a completed download on disk (or via MediaStore when backed by a content URI) while
   * preserving its original file extension, and updates the database record and media library.
   */
  suspend fun rename(
    download: AppDownload,
    rawNewName: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    val entity = download.entity
    val cleanBase =
      rawNewName
        .trim()
        .replace(Regex("""[\\/:*?"<>|]+"""), "_")
        .trim('.', ' ')
    if (cleanBase.isBlank()) {
      return@withContext Result.failure(IllegalArgumentException("Name cannot be empty"))
    }
    val oldExt = entity.fileName.substringAfterLast('.', "").takeIf { it.isNotBlank() && entity.fileName.contains('.') }
    val newFileName = if (oldExt != null && !cleanBase.endsWith(".$oldExt", ignoreCase = true)) {
      "$cleanBase.$oldExt"
    } else {
      cleanBase
    }
    val displayTitle = if (oldExt != null && cleanBase.endsWith(".$oldExt", ignoreCase = true)) {
      cleanBase.dropLast(oldExt.length + 1)
    } else {
      cleanBase
    }
    val oldFile = download.file
    val contentUri = entity.stagingPath?.takeIf { it.startsWith("content://") }?.let(android.net.Uri::parse)

    // Guard against renaming a file that is currently active in PlaybackSession so position
    // tracking and MediaStore links cannot break mid-playback.
    val activeItem = app.video.player.ui.player.PlaybackSession.state.value.currentItem
    if (activeItem != null) {
      val activeOrig = activeItem.originalUri
      val activePlayable = activeItem.playableUri
      val isPlayingThisFile =
        (oldFile.isFile && (activeOrig == oldFile.absolutePath || activeOrig == oldFile.toURI().toString() || activePlayable == oldFile.absolutePath)) ||
          (contentUri != null && (activeOrig == contentUri.toString() || activePlayable == contentUri.toString()))
      if (isPlayingThisFile) {
        return@withContext Result.failure(IllegalStateException("Stop or switch playback before renaming this file"))
      }
    }

    if (oldFile.isFile) {
      val targetFile = File(oldFile.parentFile ?: File(entity.dirPath), newFileName)
      if (targetFile.absolutePath.equals(oldFile.absolutePath, ignoreCase = false)) {
        dao.update(entity.copy(title = displayTitle))
        return@withContext Result.success(newFileName)
      }
      if (targetFile.exists() && !targetFile.absolutePath.equals(oldFile.absolutePath, ignoreCase = true)) {
        return@withContext Result.failure(IllegalStateException("A file named \"$newFileName\" already exists"))
      }
      val renamed = runCatching { oldFile.renameTo(targetFile) }.getOrDefault(false)
      if (!renamed) {
        return@withContext Result.failure(IOException("Could not rename file"))
      }
      dao.update(entity.copy(title = displayTitle, fileName = newFileName))
      notifyCompletedMedia(context, oldFile)
      notifyCompletedMedia(context, targetFile)
      Result.success(newFileName)
    } else if (contentUri != null) {
      val values = android.content.ContentValues().apply {
        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, newFileName)
      }
      val updated = runCatching { context.contentResolver.update(contentUri, values, null, null) }.getOrDefault(0)
      if (updated <= 0) {
        return@withContext Result.failure(IOException("Could not rename media entry"))
      }
      dao.update(entity.copy(title = displayTitle, fileName = newFileName))
      app.video.player.repository.MediaFileRepository.clearCache()
      app.video.player.utils.media.MediaLibraryEvents.notifyChanged()
      Result.success(newFileName)
    } else {
      Result.failure(IOException("Downloaded file not found"))
    }
  }

  private fun partialFile(entity: DownloadItemEntity): File =
    File(entity.dirPath, ".horizonplayer-download-${entity.id}-${entity.timeQueued}$PART_SUFFIX")

  /** Completed, still-on-disk download for a Jellyfin item, if any. */
  fun playableForJellyfinItem(itemId: String): AppDownload? =
    downloads.value.firstOrNull { it.entity.jellyfinItemId == itemId && it.isPlayable }

  /** Any live or completed entry for a Jellyfin item, used to avoid duplicates. */
  fun entryForJellyfinItem(itemId: String): AppDownload? =
    downloads.value.firstOrNull {
      it.entity.jellyfinItemId == itemId && (it.isActive || it.isPlayable)
    }

  private class CancelledDownloadException : IOException("Cancelled")

  companion object {
    private const val TAG = "AppDownloadManager"
    private const val MAX_PARTS = 32
    private const val MIN_MULTIPART_BYTES = 1L * 1024L * 1024L
    private const val MIN_PART_SLICE_BYTES = 256L * 1024L
    private const val PARTS_META_SUFFIX = ".parts"

    internal fun notifyCompletedMedia(context: Context, file: File) {
      fun notifyLibraryChanged() {
        app.video.player.repository.MediaFileRepository.clearCache()
        app.video.player.utils.media.MediaLibraryEvents.notifyChanged()
      }

      runCatching {
        android.media.MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null) { _, _ ->
          notifyLibraryChanged()
        }
      }.onFailure { error ->
        Log.w(TAG, "Could not index downloaded media", error)
        notifyLibraryChanged()
      }
    }
    private const val PART_SUFFIX = ".part"
    private const val PLUGIN_MARKER_PREFIX = "__horizon_plugin__|"
    private const val PROGRESS_INTERVAL_MS = 750L
    private const val DB_WRITE_INTERVAL_MS = 1_500L
    private const val MAX_AUTO_RETRIES = 3
    private const val MAX_SEGMENT_RETRIES = 4
    const val MAX_CONCURRENT_DOWNLOADS = 5

    fun isPluginDownload(entity: DownloadItemEntity): Boolean = isPluginEntity(entity)

    private fun isPluginEntity(entity: DownloadItemEntity): Boolean =
      entity.stagingPath?.startsWith(PLUGIN_MARKER_PREFIX) == true

    fun isLikelyDirectMediaUrl(rawUrl: String): Boolean {
      val clean = rawUrl.substringBefore('?').substringBefore('#').lowercase()
      val ext = clean.substringAfterLast('.', "")
      return ext in setOf(
        "mp4", "m4v", "mkv", "webm", "avi", "mov", "ts",
        "m4a", "mp3", "aac", "opus", "flac", "wav", "ogg",
      )
    }

    private fun pluginFormatSelector(entity: DownloadItemEntity): String? =
      entity.stagingPath
        ?.takeIf { it.startsWith(PLUGIN_MARKER_PREFIX) }
        ?.removePrefix(PLUGIN_MARKER_PREFIX)
        ?.takeIf { it.isNotBlank() }

    internal const val HEADER_HLS_HEIGHT = "X-Horizon-Hls-Height"

    fun isHlsUrl(rawUrl: String): Boolean {
      val clean = rawUrl.substringBefore('?').substringBefore('#').lowercase()
      return clean.endsWith(".m3u8")
    }

    fun isDashUrl(rawUrl: String): Boolean {
      val clean = rawUrl.substringBefore('?').substringBefore('#').lowercase()
      return clean.endsWith(".mpd")
    }

    private fun isManifestUrl(rawUrl: String): Boolean = isHlsUrl(rawUrl) || isDashUrl(rawUrl)

    private data class ParsedYtdlpProgress(
      val downloadedBytes: Long = 0L,
      val totalBytes: Long = 0L,
      val speedBytesPerSec: Long = 0L,
      val statusText: String? = null,
      val etaText: String? = null,
    )

    private val YTDLP_SIZE_RE =
      Regex("""\bof\s+~?\s*([\d.]+)\s*(Ki?B|Mi?B|Gi?B|B)\b""", RegexOption.IGNORE_CASE)
    private val YTDLP_SPEED_RE =
      Regex("""\bat\s+~?\s*([\d.]+)\s*(Ki?B|Mi?B|Gi?B|B)/s\b""", RegexOption.IGNORE_CASE)
    private val YTDLP_ETA_RE =
      Regex("""\bETA\s+([\d:]+)\b""", RegexOption.IGNORE_CASE)

    private fun parseUnitBytes(value: Double, unit: String): Long =
      when (unit.lowercase()) {
        "gib", "gb" -> (value * 1024.0 * 1024.0 * 1024.0).toLong()
        "mib", "mb" -> (value * 1024.0 * 1024.0).toLong()
        "kib", "kb" -> (value * 1024.0).toLong()
        else -> value.toLong()
      }

    private fun formatEtaCompact(raw: String): String {
      val parts = raw.split(':').mapNotNull { it.toLongOrNull() }
      val totalSec =
        when (parts.size) {
          3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
          2 -> parts[0] * 60L + parts[1]
          1 -> parts[0]
          else -> return ""
        }
      return when {
        totalSec >= 3600L -> "${totalSec / 3600L}h ${(totalSec % 3600L) / 60L}m left"
        totalSec >= 60L -> "${totalSec / 60L}m ${totalSec % 60L}s left"
        totalSec > 0L -> "${totalSec}s left"
        else -> "Almost done"
      }
    }

    private fun parseYtdlpProgressLine(rawLine: String, pct: Int): ParsedYtdlpProgress {
      val line = rawLine.trim()
      val lower = line.lowercase()
      return when {
        lower.startsWith("[merger]") || lower.startsWith("[ffmpeg]") || lower.startsWith("[fixup") ->
          ParsedYtdlpProgress(statusText = "Merging video + audio…", etaText = "Finalizing")
        lower.startsWith("[extractaudio]") ->
          ParsedYtdlpProgress(statusText = "Extracting audio…", etaText = "Finalizing")
        lower.startsWith("[download]") -> {
          val totalBytes =
            YTDLP_SIZE_RE.find(line)?.let { m ->
              val v = m.groupValues[1].toDoubleOrNull() ?: 0.0
              parseUnitBytes(v, m.groupValues[2])
            } ?: 0L
          val speedBytes =
            YTDLP_SPEED_RE.find(line)?.let { m ->
              val v = m.groupValues[1].toDoubleOrNull() ?: 0.0
              parseUnitBytes(v, m.groupValues[2])
            } ?: 0L
          val downloadedBytes = if (totalBytes > 0L) (totalBytes * pct) / 100L else 0L
          val etaText =
            YTDLP_ETA_RE.find(line)?.groupValues?.getOrNull(1)?.let(::formatEtaCompact)
              ?.takeIf { it.isNotBlank() }
              ?: if (speedBytes > 0L && totalBytes > downloadedBytes) {
                val sec = (totalBytes - downloadedBytes) / speedBytes
                if (sec >= 60L) "${sec / 60L}m ${sec % 60L}s left" else "${sec}s left"
              } else if (pct <= 0) "Starting" else ""
          ParsedYtdlpProgress(
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedBytesPerSec = speedBytes,
            statusText = if (totalBytes == 0L && speedBytes == 0L) "Connecting…" else null,
            etaText = etaText.takeIf { it.isNotBlank() },
          )
        }
        line.isBlank() || lower.startsWith("[generic]") || lower.startsWith("[info]") ->
          ParsedYtdlpProgress(statusText = "Connecting…", etaText = "Starting")
        else -> {
          val cleaned = line.replace(Regex("""^\[[^\]]+]\s*"""), "").replace(Regex("""\s+"""), " ").trim()
          ParsedYtdlpProgress(
            statusText = cleaned.takeIf { it.isNotBlank() }?.take(48) ?: "Connecting…",
            etaText = if (pct >= 98) "Finalizing" else if (pct <= 0) "Starting" else null,
          )
        }
      }
    }

    val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub", "sup", "idx", "txt")

    fun subtitleExtension(url: String): String {
      val path = url.substringBefore('?').substringBefore('#')
      val ext = path.substringAfterLast('.', "").lowercase()
      return if (ext in SUBTITLE_EXTENSIONS) ext else "srt"
    }

    /** Headers are stored one per line as `name: value` in the registry row. */
    fun encodeHeaders(headers: Map<String, String>): String? =
      headers.takeIf { it.isNotEmpty() }?.entries?.joinToString("\n") { "${it.key}: ${it.value}" }

    fun decodeHeaders(encoded: String?): Map<String, String> {
      if (encoded.isNullOrBlank() || encoded.startsWith(PLUGIN_MARKER_PREFIX)) return emptyMap()
      return encoded
        .lineSequence()
        .mapNotNull { line ->
          val separator = line.indexOf(": ")
          if (separator <= 0) null else line.substring(0, separator) to line.substring(separator + 2)
        }.toMap()
    }
  }
}
