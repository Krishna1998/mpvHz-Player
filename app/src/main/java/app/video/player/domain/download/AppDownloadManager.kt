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
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.video.player.preferences.DownloadPreferences
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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
      connectTimeout(30, TimeUnit.SECONDS)
      readTimeout(60, TimeUnit.SECONDS)
    }

  private val cancelledIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val pausedIds: MutableSet<Long> = Collections.synchronizedSet(mutableSetOf<Long>())
  private val _nonResumableIds = MutableStateFlow<Set<Long>>(emptySet())
  val nonResumableIds: StateFlow<Set<Long>> = _nonResumableIds.asStateFlow()

  fun isNonResumable(id: Long): Boolean = id in _nonResumableIds.value

  private class PausedDownloadException : Exception("Download paused")

  private val _activeSnapshot = MutableStateFlow<ActiveSnapshot?>(null)

  /** Snapshot of the currently transferring item (speed for the Downloads screen). */
  val activeSnapshot: StateFlow<ActiveSnapshot?> = _activeSnapshot.asStateFlow()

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

  /** Runs queued rows sequentially until the queue drains. Called from the service. */
  suspend fun drainQueue(onUpdate: (ActiveSnapshot) -> Unit) {
    try {
      while (true) {
        currentCoroutineContext().ensureActive()
        val next =
          dao.getAll()
            .filter { it.status == AppDownloadStatus.QUEUED.name }
            .minByOrNull { it.timeQueued } ?: break
        runDownload(next, onUpdate)
      }
    } finally {
      _activeSnapshot.value = null
    }
  }

  fun queuedCount(): Int = downloads.value.count { it.status == AppDownloadStatus.QUEUED }

  /** Cancels whatever transfer the service is currently running. */
  fun cancelActive() {
    _activeSnapshot.value?.let { cancel(it.id) }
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
          val probe = probeRangeSupport(entity.url, headers)
          if (probe != null) {
            if (probe.first) {
              _nonResumableIds.value = _nonResumableIds.value - id
            } else {
              _nonResumableIds.value = _nonResumableIds.value + id
            }
          }
          if (configuredParts > 1 && probe != null && probe.first && probe.second >= MIN_MULTIPART_BYTES) {
            val totalBytes = probe.second
            val effectiveParts =
              configuredParts
                .coerceAtMost((totalBytes / MIN_PART_SLICE_BYTES).toInt().coerceAtLeast(1))
                .coerceIn(1, MAX_PARTS)
            if (effectiveParts > 1) {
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
        val requestBuilder = Request.Builder().url(entity.url).get()
        headers.forEach { (key, value) -> requestBuilder.header(key, value) }
        if (resumeFrom > 0) requestBuilder.header("Range", "bytes=$resumeFrom-")

        httpClient.newCall(requestBuilder.build()).awaitResponse().use { response ->
          if (resumeFrom > 0 && response.code != 206) {
            // Server ignored the range; mark non-resumable and restart cleanly.
            _nonResumableIds.value = _nonResumableIds.value + id
            partFile.delete()
            resumeFrom = 0
          }
          check(response.isSuccessful) { "HTTP ${response.code}" }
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
                  _activeSnapshot.value = snapshot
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
          DownloadOutputReservations.publish(partFile, finalFile)
          totalBytes.takeIf { it > 0 } ?: finalFile.length()
        }
      }

    result
      .onSuccess { total ->
        dao.findById(id)?.let {
          dao.update(
            it.copy(
              status = AppDownloadStatus.SUCCESS.name,
              progress = 100,
              totalBytes = total,
              failureReason = null,
              stagingPath = null,
            ),
          )
        }
        notifyCompletedMedia(context, finalFile)
      }.onFailure { error ->
        if (error is CancellationException) throw error
        when {
          error is CancelledDownloadException || id in cancelledIds -> {
            runCatching { partFile.delete() }
            runCatching { File(partFile.parentFile, partFile.name + PARTS_META_SUFFIX).delete() }
            _nonResumableIds.value = _nonResumableIds.value - id
            dao.findById(id)?.let { dao.update(it.copy(status = AppDownloadStatus.CANCELLED.name)) }
          }
          error is PausedDownloadException || id in pausedIds -> {
            val partsMetaFile = File(partFile.parentFile, partFile.name + PARTS_META_SUFFIX)
            val savedBytes =
              readPartsMeta(partsMetaFile, entity.url)?.second?.sumOf { it.written }
                ?: if (partFile.isFile) partFile.length() else 0L
            dao.findById(id)?.let { cur ->
              val pct =
                if (cur.totalBytes > 0L) ((savedBytes * 100L) / cur.totalBytes).toInt().coerceIn(0, 99) else cur.progress
              dao.update(cur.copy(status = AppDownloadStatus.PAUSED.name, progress = pct, failureReason = null))
            }
          }
          else -> {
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
      val mergedHeaders = decodeHeaders(entity.stagingPath) + newHeaders
      dao.update(
        entity.copy(
          url = cleanUrl,
          stagingPath = encodeHeaders(mergedHeaders),
          status = AppDownloadStatus.QUEUED.name,
          failureReason = null,
        ),
      )
      DirectDownloadService.start(context)
    }
  }

  private class DownloadSegment(
    val start: Long,
    val end: Long,
    @Volatile var written: Long = 0L,
  ) {
    val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
    val fraction: Float get() = if (length > 0L) (written.toFloat() / length.toFloat()).coerceIn(0f, 1f) else 0f
  }

  private fun probeRangeSupport(
    url: String,
    headers: Map<String, String>,
  ): Pair<Boolean, Long>? =
    runCatching {
      val req =
        Request.Builder()
          .url(url)
          .head()
          .apply { headers.forEach { (k, v) -> header(k, v) } }
          .build()
      httpClient.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val acceptRanges = resp.header("Accept-Ranges").orEmpty().lowercase()
        val length = resp.header("Content-Length")?.toLongOrNull() ?: resp.body.contentLength()
        (acceptRanges.contains("bytes") && length > 0L) to length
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
  ): Long {
    val totalDownloaded = AtomicLong(segments.sumOf { it.written })
    val windowBytes = AtomicLong(0L)
    val windowStart = AtomicLong(System.currentTimeMillis())
    val lastDbWrite = AtomicLong(0L)
    val metaWriteLock = Any()
    val failedRange = AtomicBoolean(false)

    dao.findById(id)?.let { dao.update(it.copy(totalBytes = totalBytes)) }

    try {
      coroutineScope {
        val jobs =
          segments.map { segment ->
            async(Dispatchers.IO) {
              if (segment.written >= segment.length) return@async
              val rangeStart = segment.start + segment.written
              val rangeEnd = segment.end
              val req =
                Request.Builder()
                  .url(entity.url)
                  .get()
                  .header("Range", "bytes=$rangeStart-$rangeEnd")
                  .apply { headers.forEach { (k, v) -> header(k, v) } }
                  .build()
              httpClient.newCall(req).awaitResponse().use { response ->
                if (response.code != 206) {
                  failedRange.set(true)
                  throw IllegalStateException("Range HTTP ${response.code}")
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
                      remaining -= read
                      val curTotal = totalDownloaded.addAndGet(read.toLong())
                      windowBytes.addAndGet(read.toLong())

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
                        _activeSnapshot.value = snapshot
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
            }
          }
        jobs.awaitAll()
      }
    } catch (e: Throwable) {
      synchronized(metaWriteLock) {
        if (id !in cancelledIds) writePartsMeta(partsMetaFile, entity.url, totalBytes, segments)
      }
      if (failedRange.get()) {
        _nonResumableIds.value = _nonResumableIds.value + id
        runCatching { partsMetaFile.delete() }
        runCatching { partFile.delete() }
      }
      throw e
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
    DownloadOutputReservations.publish(partFile, finalFile)
    return totalBytes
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

  fun cancel(id: Long) {
    pausedIds.remove(id)
    cancelledIds.add(id)
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      // The worker handles rows it is streaming; queued/paused rows are finalized here.
      if (entity.status == AppDownloadStatus.QUEUED.name || entity.status == AppDownloadStatus.PAUSED.name) {
        runCatching { partialFile(entity).delete() }
        dao.update(entity.copy(status = AppDownloadStatus.CANCELLED.name))
      }
    }
  }

  fun pause(id: Long) {
    pausedIds.add(id)
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      if (entity.status == AppDownloadStatus.QUEUED.name) {
        dao.update(entity.copy(status = AppDownloadStatus.PAUSED.name))
      }
    }
  }

  fun resume(id: Long) {
    pausedIds.remove(id)
    retry(id)
  }

  fun retry(id: Long) {
    pausedIds.remove(id)
    cancelledIds.remove(id)
    scope.launch {
      val entity = dao.findById(id) ?: return@launch
      dao.update(
        entity.copy(
          status = AppDownloadStatus.QUEUED.name,
          failureReason = null,
        ),
      )
      DirectDownloadService.start(context)
    }
  }

  /** Removes the registry entry; optionally deletes the file and its subtitle sidecars. */
  fun remove(
    download: AppDownload,
    deleteFile: Boolean,
  ) {
    scope.launch {
      val entity = download.entity
      if (download.isActive) cancelledIds.add(entity.id)
      dao.delete(entity.id)
      runCatching { partialFile(entity).delete() }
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
    private const val PROGRESS_INTERVAL_MS = 750L
    private const val DB_WRITE_INTERVAL_MS = 1_500L

    val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub", "sup", "idx", "txt")

    fun subtitleExtension(url: String): String {
      val path = url.substringBefore('?').substringBefore('#')
      val ext = path.substringAfterLast('.', "").lowercase()
      return if (ext in SUBTITLE_EXTENSIONS) ext else "srt"
    }

    /** Headers are stored one per line as `name: value` in the registry row. */
    fun encodeHeaders(headers: Map<String, String>): String? =
      headers.takeIf { it.isNotEmpty() }?.entries?.joinToString("\n") { "${it.key}: ${it.value}" }

    fun decodeHeaders(encoded: String?): Map<String, String> =
      encoded
        ?.lineSequence()
        ?.mapNotNull { line ->
          val separator = line.indexOf(": ")
          if (separator <= 0) null else line.substring(0, separator) to line.substring(separator + 2)
        }?.toMap()
        .orEmpty()
  }
}
