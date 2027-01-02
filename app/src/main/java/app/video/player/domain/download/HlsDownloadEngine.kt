/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.math.BigInteger
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure-Kotlin built-in HLS (`.m3u8`) downloader using OkHttp + [SimpleMkvMuxer].
 *
 * Supports:
 * - Master playlists with height selection (`#EXT-X-STREAM-INF`) and paired audio tracks (`#EXT-X-MEDIA:TYPE=AUDIO`)
 * - AES-128-CBC encrypted segments (`#EXT-X-KEY:METHOD=AES-128`) with explicit or sequence IVs
 * - fMP4 init maps (`#EXT-X-MAP`) and `#EXT-X-BYTERANGE` segments
 * - Parallel segment downloading with per-segment retries and atomic `.part` -> `.bin` resume checkpoints
 * - Accurate container detection (`.ts`, `.mp4`, `.m4a`, `.aac`, `.mkv`) with zero plugin or `ffmpeg` dependency
 */
internal object HlsDownloadEngine {
  private const val TAG = "HlsDownloadEngine"
  private const val MAX_MASTER_DEPTH = 4
  private const val MAX_HLS_WORKERS = 8
  private const val MAX_SEGMENT_ATTEMPTS = 3
  private const val IO_BUFFER_BYTES = 128 * 1024
  private const val MANIFEST_KEY_FILE = "manifest_key.txt"
  private const val BYTES_PER_SEC_WINDOW_MS = 500L

  data class Progress(
    val downloadedBytes: Long,
    val estimatedTotalBytes: Long,
    val completedSegments: Int,
    val totalSegments: Int,
    val speedBytesPerSec: Long,
    val statusText: String,
    val etaText: String?,
  )

  data class ResultFile(
    val file: File,
    val totalBytes: Long,
  )

  private data class ByteRange(
    val length: Long,
    val offset: Long,
  )

  private data class HlsKey(
    val method: String,
    val uri: String?,
    val ivHex: String?,
  )

  private data class HlsSegment(
    val index: Int,
    val sequence: Long,
    val uri: String,
    val byteRange: ByteRange?,
    val key: HlsKey?,
  )

  private data class HlsInitMap(
    val uri: String,
    val byteRange: ByteRange?,
    val key: HlsKey?,
  )

  private data class HlsMediaPlaylist(
    val segments: List<HlsSegment>,
    val initMap: HlsInitMap?,
    val isEndList: Boolean,
  )

  private data class VariantInfo(
    val uri: String,
    val bandwidth: Long,
    val width: Int,
    val height: Int,
    val audioGroupId: String?,
  )

  private data class AudioRendition(
    val groupId: String,
    val uri: String,
    val language: String,
    val isDefault: Boolean,
  )

  private data class ResolvedTrack(
    val label: String,
    val prefix: String,
    val playlistUrl: String,
    val isAudio: Boolean,
    val playlist: HlsMediaPlaylist,
  )

  fun hlsWorkDir(partFile: File): File = File(partFile.parentFile, "${partFile.name}.hls_work")

  fun savedWorkBytes(partFile: File): Long {
    val dir = hlsWorkDir(partFile)
    if (!dir.isDirectory) return 0L
    return dir.listFiles()
      ?.filter { it.isFile && (it.name.endsWith(".bin") || it.name.endsWith(".segpart")) }
      ?.sumOf { it.length() }
      ?: 0L
  }

  fun cleanupWorkDir(partFile: File) {
    runCatching {
      val dir = hlsWorkDir(partFile)
      if (dir.exists()) dir.deleteRecursively()
    }
  }

  suspend fun download(
    httpClient: OkHttpClient,
    manifestUrl: String,
    headers: Map<String, String>,
    preferredHeight: Int,
    isAudioOnly: Boolean,
    partFile: File,
    requestedFinalFile: File,
    concurrency: Int,
    shouldStop: () -> Boolean,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
    onBytesRead: suspend (Int) -> Unit,
    onProgress: (Progress) -> Unit,
  ): ResultFile {
    val cleanHeaders = sanitizeHeaders(headers)
    val workDir = hlsWorkDir(partFile)
    if (!workDir.exists() && !workDir.mkdirs()) {
      throw IOException("Could not create HLS temp folder")
    }

    // Preserve completed segments across pause/resume or signed-token refreshes of the same asset.
    val keyFile = File(workDir, MANIFEST_KEY_FILE)
    val manifestKey = stableAssetKey(manifestUrl, preferredHeight, isAudioOnly)
    val previousKey = runCatching { keyFile.takeIf(File::isFile)?.readText()?.trim() }.getOrNull()
    if (previousKey != null && previousKey != manifestKey) {
      workDir.listFiles()?.forEach { child ->
        if (child.name != MANIFEST_KEY_FILE) child.deleteRecursively()
      }
    }
    runCatching { keyFile.writeText(manifestKey) }

    onProgress(
      Progress(
        downloadedBytes = savedWorkBytes(partFile),
        estimatedTotalBytes = 0L,
        completedSegments = 0,
        totalSegments = 0,
        speedBytesPerSec = 0L,
        statusText = "Parsing playlist…",
        etaText = "Connecting",
      ),
    )

    val tracks = resolveTracks(
      httpClient = httpClient,
      url = manifestUrl,
      headers = cleanHeaders,
      preferredHeight = preferredHeight,
      isAudioOnly = isAudioOnly,
      depth = 0,
      onCallRegistered = onCallRegistered,
      onCallFinished = onCallFinished,
    )
    if (tracks.isEmpty()) {
      throw IOException("No downloadable video or audio segments found in HLS playlist")
    }

    val totalSegments = tracks.sumOf { it.playlist.segments.size + if (it.playlist.initMap != null) 1 else 0 }
    if (totalSegments <= 0) {
      throw IOException("HLS playlist contains no media segments")
    }

    val completedCount = AtomicInteger(0)
    val totalDownloadedBytes = AtomicLong(0L)
    val windowBytes = AtomicLong(0L)
    val windowStartMs = AtomicLong(System.currentTimeMillis())
    val lastReportMs = AtomicLong(0L)
    val currentSpeedBps = AtomicLong(0L)
    val keyCache = ConcurrentHashMap<String, ByteArray>()

    fun emitProgress(force: Boolean = false, overrideStatus: String? = null) {
      val now = System.currentTimeMillis()
      val prev = lastReportMs.get()
      if (!force && now - prev < 350L) return
      if (!force && !lastReportMs.compareAndSet(prev, now)) return
      if (force) lastReportMs.set(now)

      val winStart = windowStartMs.get()
      val elapsed = now - winStart
      if (elapsed >= BYTES_PER_SEC_WINDOW_MS) {
        val bytes = windowBytes.getAndSet(0L)
        windowStartMs.set(now)
        val measured = (bytes * 1000L) / elapsed.coerceAtLeast(1L)
        val oldSpeed = currentSpeedBps.get()
        currentSpeedBps.set(if (oldSpeed <= 0L) measured else ((oldSpeed * 3L) + measured) / 4L)
      }

      val done = completedCount.get()
      val dl = totalDownloadedBytes.get()
      val estTotal =
        if (done > 0 && totalSegments > 0) {
          ((dl.toDouble() / done.toDouble()) * totalSegments.toDouble()).toLong().coerceAtLeast(dl)
        } else {
          0L
        }
      val speed = currentSpeedBps.get()
      val etaText =
        if (speed > 0L && estTotal > dl) {
          formatEta((estTotal - dl) / speed)
        } else if (done <= 0) {
          "Starting"
        } else {
          null
        }
      onProgress(
        Progress(
          downloadedBytes = dl,
          estimatedTotalBytes = estTotal,
          completedSegments = done,
          totalSegments = totalSegments,
          speedBytesPerSec = speed,
          statusText = overrideStatus ?: "Segment $done/$totalSegments",
          etaText = etaText,
        ),
      )
    }

    val workers = concurrency.coerceIn(1, MAX_HLS_WORKERS)
    val semaphore = Semaphore(workers)

    val trackFiles = mutableListOf<Pair<ResolvedTrack, File>>()
    for (track in tracks) {
      if (shouldStop()) throw CancellationException("Stopped")

      // Count already-saved segments so resume reports accurate progress immediately.
      val initFile = track.playlist.initMap?.let { File(workDir, "${track.prefix}_init.bin") }
      if (initFile != null && initFile.isFile && initFile.length() > 0L) {
        completedCount.incrementAndGet()
        totalDownloadedBytes.addAndGet(initFile.length())
      }
      track.playlist.segments.forEach { seg ->
        val segFile = File(workDir, segmentFileName(track.prefix, seg.index))
        if (segFile.isFile && segFile.length() > 0L) {
          completedCount.incrementAndGet()
          totalDownloadedBytes.addAndGet(segFile.length())
        }
      }
      emitProgress(force = true)

      coroutineScope {
        val jobs = buildList {
          val initMap = track.playlist.initMap
          if (initMap != null && initFile != null && (!initFile.isFile || initFile.length() == 0L)) {
            add(
              async {
                semaphore.withPermit {
                  currentCoroutineContext().ensureActive()
                  if (shouldStop()) throw CancellationException("Stopped")
                  val savedLen = downloadOneSegment(
                    httpClient = httpClient,
                    uri = initMap.uri,
                    byteRange = initMap.byteRange,
                    key = initMap.key,
                    sequence = 0L,
                    headers = cleanHeaders,
                    targetFile = initFile,
                    keyCache = keyCache,
                    shouldStop = shouldStop,
                    onCallRegistered = onCallRegistered,
                    onCallFinished = onCallFinished,
                    onChunkRead = { read ->
                      totalDownloadedBytes.addAndGet(read.toLong())
                      windowBytes.addAndGet(read.toLong())
                      onBytesRead(read)
                      emitProgress()
                    },
                  )
                  completedCount.incrementAndGet()
                  emitProgress()
                  savedLen
                }
              },
            )
          }

          track.playlist.segments.forEach { seg ->
            val segFile = File(workDir, segmentFileName(track.prefix, seg.index))
            if (segFile.isFile && segFile.length() > 0L) return@forEach
            add(
              async {
                semaphore.withPermit {
                  currentCoroutineContext().ensureActive()
                  if (shouldStop()) throw CancellationException("Stopped")
                  val savedLen = downloadOneSegment(
                    httpClient = httpClient,
                    uri = seg.uri,
                    byteRange = seg.byteRange,
                    key = seg.key,
                    sequence = seg.sequence,
                    headers = cleanHeaders,
                    targetFile = segFile,
                    keyCache = keyCache,
                    shouldStop = shouldStop,
                    onCallRegistered = onCallRegistered,
                    onCallFinished = onCallFinished,
                    onChunkRead = { read ->
                      totalDownloadedBytes.addAndGet(read.toLong())
                      windowBytes.addAndGet(read.toLong())
                      onBytesRead(read)
                      emitProgress()
                    },
                  )
                  completedCount.incrementAndGet()
                  emitProgress()
                  savedLen
                }
              },
            )
          }
        }
        jobs.awaitAll()
      }

      if (shouldStop()) throw CancellationException("Stopped")

      val ext = detectTrackExtension(workDir, track, initFile)
      val assembledTrack = File(workDir, "${track.prefix}_joined.$ext")
      emitProgress(force = true, overrideStatus = "Assembling ${track.label}…")
      assembleTrack(workDir, track, initFile, assembledTrack)
      trackFiles.add(track to assembledTrack)
    }

    val baseName = requestedFinalFile.nameWithoutExtension.ifBlank { "download" }
    val parentDir = requestedFinalFile.parentFile ?: partFile.parentFile

    return if (trackFiles.size >= 2) {
      val videoTrack = trackFiles.firstOrNull { !it.first.isAudio }?.second
      val audioTrack = trackFiles.firstOrNull { it.first.isAudio }?.second
      if (videoTrack != null && audioTrack != null) {
        emitProgress(force = true, overrideStatus = "Merging video + audio…")
        val muxed = runCatching {
          SimpleMkvMuxer.muxPreferred(videoTrack, audioTrack, workDir, "muxed_output")
        }
        val muxPair = muxed.getOrNull()
        if (muxPair != null && muxPair.first.isFile && muxPair.first.length() > 0L) {
          val (muxOut, muxExt) = muxPair
          if (partFile.exists()) partFile.delete()
          if (!muxOut.renameTo(partFile)) {
            muxOut.copyTo(partFile, overwrite = true)
            muxOut.delete()
          }
          val finalTarget = File(parentDir, "$baseName.$muxExt")
          ResultFile(finalTarget, partFile.length())
        } else {
          Log.w(TAG, "Muxing failed on split HLS tracks; keeping video track: ${muxed.exceptionOrNull()?.message}")
          val fallbackExt = videoTrack.extension.ifBlank { "ts" }
          if (partFile.exists()) partFile.delete()
          if (!videoTrack.renameTo(partFile)) {
            videoTrack.copyTo(partFile, overwrite = true)
          }
          val finalTarget = File(parentDir, "$baseName.$fallbackExt")
          ResultFile(finalTarget, partFile.length())
        }
      } else {
        val single = trackFiles.first().second
        val ext = single.extension.ifBlank { "ts" }
        if (partFile.exists()) partFile.delete()
        if (!single.renameTo(partFile)) {
          single.copyTo(partFile, overwrite = true)
        }
        ResultFile(File(parentDir, "$baseName.$ext"), partFile.length())
      }
    } else {
      val single = trackFiles.first().second
      val ext = single.extension.ifBlank { "ts" }
      if (partFile.exists()) partFile.delete()
      if (!single.renameTo(partFile)) {
        single.copyTo(partFile, overwrite = true)
      }
      ResultFile(File(parentDir, "$baseName.$ext"), partFile.length())
    }
  }

  private fun segmentFileName(prefix: String, index: Int): String =
    "${prefix}_seg_${index.toString().padStart(6, '0')}.bin"

  private fun assembleTrack(
    workDir: File,
    track: ResolvedTrack,
    initFile: File?,
    outFile: File,
  ) {
    val buffer = ByteArray(IO_BUFFER_BYTES)
    BufferedOutputStream(FileOutputStream(outFile), IO_BUFFER_BYTES).use { out ->
      if (initFile != null && initFile.isFile) {
        BufferedInputStream(FileInputStream(initFile), IO_BUFFER_BYTES).use { input ->
          copyLoop(input, out, buffer)
        }
      }
      track.playlist.segments.forEach { seg ->
        val segFile = File(workDir, segmentFileName(track.prefix, seg.index))
        if (!segFile.isFile || segFile.length() == 0L) {
          throw IOException("Missing HLS segment #${seg.index}")
        }
        BufferedInputStream(FileInputStream(segFile), IO_BUFFER_BYTES).use { input ->
          copyLoop(input, out, buffer)
        }
      }
      out.flush()
    }
  }

  private fun copyLoop(input: BufferedInputStream, out: BufferedOutputStream, buffer: ByteArray) {
    while (true) {
      val read = input.read(buffer)
      if (read < 0) break
      out.write(buffer, 0, read)
    }
  }

  private fun detectTrackExtension(
    workDir: File,
    track: ResolvedTrack,
    initFile: File?,
  ): String {
    if (initFile != null && initFile.isFile && initFile.length() > 8L) {
      return if (track.isAudio) "m4a" else "mp4"
    }
    val firstSeg = track.playlist.segments.firstOrNull()?.let { File(workDir, segmentFileName(track.prefix, it.index)) }
    val head = ByteArray(12)
    val n = firstSeg?.takeIf(File::isFile)?.inputStream()?.use { it.read(head) } ?: 0
    if (n >= 8 && String(head, 4, 4, Charsets.US_ASCII) == "ftyp") {
      return if (track.isAudio) "m4a" else "mp4"
    }
    if (track.isAudio && n >= 2 && (head[0].toInt() and 0xFF) == 0xFF && ((head[1].toInt() and 0xF0) == 0xF0)) {
      return "aac"
    }
    if (n >= 1 && head[0] == 0x47.toByte()) {
      return "ts"
    }
    return if (track.isAudio) "m4a" else "ts"
  }

  private suspend fun resolveTracks(
    httpClient: OkHttpClient,
    url: String,
    headers: Map<String, String>,
    preferredHeight: Int,
    isAudioOnly: Boolean,
    depth: Int,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
  ): List<ResolvedTrack> {
    if (depth > MAX_MASTER_DEPTH) {
      throw IOException("HLS playlist redirected too many times")
    }
    val body = fetchText(httpClient, url, headers, onCallRegistered, onCallFinished)
    val cleaned = body.removePrefix("\uFEFF")
    if (!cleaned.trimStart().startsWith("#EXTM3U", ignoreCase = true)) {
      throw IOException("Response is not a valid HLS (.m3u8) playlist")
    }

    val isMaster = cleaned.lineSequence().any { it.trimStart().startsWith("#EXT-X-STREAM-INF:") }
    if (!isMaster) {
      val media = parseMediaPlaylist(url, cleaned)
      return listOf(
        ResolvedTrack(
          label = if (isAudioOnly) "audio" else "video",
          prefix = if (isAudioOnly) "a" else "v",
          playlistUrl = url,
          isAudio = isAudioOnly,
          playlist = media,
        ),
      )
    }

    val (variants, audioRenditions) = parseMasterPlaylist(url, cleaned)
    if (isAudioOnly) {
      val pickedAudio =
        audioRenditions.firstOrNull { it.isDefault }
          ?: audioRenditions.firstOrNull()
          ?: throw IOException("No audio track found in HLS master playlist")
      return resolveTracks(
        httpClient = httpClient,
        url = pickedAudio.uri,
        headers = headers,
        preferredHeight = 0,
        isAudioOnly = true,
        depth = depth + 1,
        onCallRegistered = onCallRegistered,
        onCallFinished = onCallFinished,
      )
    }

    if (variants.isEmpty()) {
      throw IOException("HLS master playlist has no playable video variants")
    }
    val chosen = chooseVariant(variants, preferredHeight)
    val videoTracks = resolveTracks(
      httpClient = httpClient,
      url = chosen.uri,
      headers = headers,
      preferredHeight = preferredHeight,
      isAudioOnly = false,
      depth = depth + 1,
      onCallRegistered = onCallRegistered,
      onCallFinished = onCallFinished,
    )

    val audioGroup = chosen.audioGroupId?.takeIf(String::isNotBlank)
    val matchedAudio =
      if (audioGroup != null) {
        val groupItems = audioRenditions.filter { it.groupId == audioGroup }
        groupItems.firstOrNull { it.isDefault } ?: groupItems.firstOrNull()
      } else {
        null
      }

    if (matchedAudio == null || matchedAudio.uri.equals(chosen.uri, ignoreCase = true)) {
      return videoTracks
    }

    val audioTracks =
      runCatching {
        resolveTracks(
          httpClient = httpClient,
          url = matchedAudio.uri,
          headers = headers,
          preferredHeight = 0,
          isAudioOnly = true,
          depth = depth + 1,
          onCallRegistered = onCallRegistered,
          onCallFinished = onCallFinished,
        )
      }.getOrElse { err ->
        Log.w(TAG, "Failed to resolve paired HLS audio track, continuing with video: ${err.message}")
        emptyList()
      }
    return videoTracks + audioTracks
  }

  private fun chooseVariant(variants: List<VariantInfo>, preferredHeight: Int): VariantInfo {
    if (preferredHeight > 0) {
      val withinCap = variants.filter { it.height in 1..preferredHeight }
      if (withinCap.isNotEmpty()) {
        return withinCap.maxWith(compareBy<VariantInfo> { it.height }.thenBy { it.bandwidth })
      }
    }
    return variants.maxWith(compareBy<VariantInfo> { it.height }.thenBy { it.bandwidth })
  }

  private fun parseMasterPlaylist(baseUrl: String, text: String): Pair<List<VariantInfo>, List<AudioRendition>> {
    val variants = mutableListOf<VariantInfo>()
    val audios = mutableListOf<AudioRendition>()
    val lines = text.lines()
    var i = 0
    while (i < lines.size) {
      val line = lines[i].trim()
      when {
        line.startsWith("#EXT-X-MEDIA:") -> {
          val attrs = parseAttributes(line.removePrefix("#EXT-X-MEDIA:"))
          val type = attrs["TYPE"].orEmpty().uppercase(Locale.ROOT)
          val uri = attrs["URI"]?.takeIf(String::isNotBlank)?.let { resolveUrl(baseUrl, it) }
          if (type == "AUDIO" && uri != null) {
            audios.add(
              AudioRendition(
                groupId = attrs["GROUP-ID"].orEmpty(),
                uri = uri,
                language = attrs["LANGUAGE"].orEmpty(),
                isDefault = attrs["DEFAULT"].equals("YES", ignoreCase = true),
              ),
            )
          }
        }
        line.startsWith("#EXT-X-STREAM-INF:") -> {
          val attrs = parseAttributes(line.removePrefix("#EXT-X-STREAM-INF:"))
          var nextIdx = i + 1
          while (nextIdx < lines.size && (lines[nextIdx].isBlank() || lines[nextIdx].trim().startsWith("#"))) {
            nextIdx++
          }
          if (nextIdx < lines.size) {
            val res = attrs["RESOLUTION"].orEmpty()
            val w = res.substringBefore('x', "").toIntOrNull() ?: 0
            val h = res.substringAfter('x', "").toIntOrNull() ?: 0
            val bw = attrs["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L
            variants.add(
              VariantInfo(
                uri = resolveUrl(baseUrl, lines[nextIdx].trim()),
                bandwidth = bw,
                width = w,
                height = h,
                audioGroupId = attrs["AUDIO"]?.takeIf(String::isNotBlank),
              ),
            )
          }
          i = nextIdx
        }
      }
      i++
    }
    return variants to audios
  }

  private fun parseMediaPlaylist(baseUrl: String, text: String): HlsMediaPlaylist {
    val segments = mutableListOf<HlsSegment>()
    var mediaSequence = 0L
    var currentKey: HlsKey? = null
    var initMap: HlsInitMap? = null
    var pendingByteRange: ByteRange? = null
    var lastRangeEnd = 0L
    var isEndList = false
    var expectSegmentUri = false

    text.lineSequence().forEach { raw ->
      val line = raw.trim()
      if (line.isEmpty()) return@forEach
      when {
        line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
          mediaSequence = line.removePrefix("#EXT-X-MEDIA-SEQUENCE:").trim().toLongOrNull() ?: 0L
        }
        line.startsWith("#EXT-X-KEY:") -> {
          val attrs = parseAttributes(line.removePrefix("#EXT-X-KEY:"))
          val method = attrs["METHOD"].orEmpty().uppercase(Locale.ROOT)
          when (method) {
            "NONE", "" -> currentKey = null
            "AES-128" -> {
              val keyUri = attrs["URI"]?.takeIf(String::isNotBlank)?.let { resolveUrl(baseUrl, it) }
                ?: throw IOException("HLS AES-128 key URI missing")
              currentKey = HlsKey(method = method, uri = keyUri, ivHex = attrs["IV"])
            }
            else -> throw IOException("Encrypted DRM HLS stream ($method) cannot be downloaded")
          }
        }
        line.startsWith("#EXT-X-MAP:") -> {
          val attrs = parseAttributes(line.removePrefix("#EXT-X-MAP:"))
          val mapUri = attrs["URI"]?.takeIf(String::isNotBlank)?.let { resolveUrl(baseUrl, it) }
          if (mapUri != null) {
            val mapRange = attrs["BYTERANGE"]?.let { parseByteRange(it, 0L)?.first }
            initMap = HlsInitMap(uri = mapUri, byteRange = mapRange, key = currentKey)
          }
        }
        line.startsWith("#EXT-X-BYTERANGE:") -> {
          val parsed = parseByteRange(line.removePrefix("#EXT-X-BYTERANGE:").trim(), lastRangeEnd)
          if (parsed != null) {
            pendingByteRange = parsed.first
            lastRangeEnd = parsed.second
          }
        }
        line.startsWith("#EXTINF:") -> {
          expectSegmentUri = true
        }
        line == "#EXT-X-ENDLIST" -> {
          isEndList = true
        }
        !line.startsWith("#") && expectSegmentUri -> {
          val segIdx = segments.size
          segments.add(
            HlsSegment(
              index = segIdx,
              sequence = mediaSequence + segIdx.toLong(),
              uri = resolveUrl(baseUrl, line),
              byteRange = pendingByteRange,
              key = currentKey,
            ),
          )
          pendingByteRange = null
          expectSegmentUri = false
        }
      }
    }
    return HlsMediaPlaylist(segments = segments, initMap = initMap, isEndList = isEndList)
  }

  private fun parseByteRange(raw: String, fallbackOffset: Long): Pair<ByteRange, Long>? {
    val parts = raw.trim().split('@', limit = 2)
    val len = parts.getOrNull(0)?.toLongOrNull()?.takeIf { it > 0L } ?: return null
    val offset = parts.getOrNull(1)?.toLongOrNull() ?: fallbackOffset
    return ByteRange(length = len, offset = offset) to (offset + len)
  }

  private fun parseAttributes(raw: String): Map<String, String> {
    val result = LinkedHashMap<String, String>()
    var i = 0
    val n = raw.length
    while (i < n) {
      while (i < n && (raw[i] == ',' || raw[i].isWhitespace())) i++
      val eq = raw.indexOf('=', i)
      if (eq < 0) break
      val key = raw.substring(i, eq).trim().uppercase(Locale.ROOT)
      i = eq + 1
      if (i >= n) break
      val value =
        if (raw[i] == '"') {
          i++
          val sb = StringBuilder()
          while (i < n && raw[i] != '"') {
            if (raw[i] == '\\' && i + 1 < n) i++
            sb.append(raw[i])
            i++
          }
          if (i < n && raw[i] == '"') i++
          sb.toString()
        } else {
          val comma = raw.indexOf(',', i)
          val end = if (comma < 0) n else comma
          raw.substring(i, end).trim().also { i = end }
        }
      if (key.isNotEmpty()) result[key] = value
    }
    return result
  }

  private fun resolveUrl(baseUrl: String, ref: String): String {
    val trimmed = ref.trim()
    if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
    return baseUrl.toHttpUrlOrNull()?.resolve(trimmed)?.toString() ?: trimmed
  }

  private suspend fun downloadOneSegment(
    httpClient: OkHttpClient,
    uri: String,
    byteRange: ByteRange?,
    key: HlsKey?,
    sequence: Long,
    headers: Map<String, String>,
    targetFile: File,
    keyCache: ConcurrentHashMap<String, ByteArray>,
    shouldStop: () -> Boolean,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
    onChunkRead: suspend (Int) -> Unit,
  ): Long {
    var lastError: Throwable? = null
    val keyBytes =
      if (key?.method == "AES-128" && !key.uri.isNullOrBlank()) {
        keyCache[key.uri] ?: fetchBytes(httpClient, key.uri, headers, onCallRegistered, onCallFinished).also { fetched ->
          if (fetched.size != 16) throw IOException("Invalid AES-128 key size (${fetched.size} bytes)")
          keyCache[key.uri] = fetched
        }
      } else {
        null
      }

    for (attempt in 1..MAX_SEGMENT_ATTEMPTS) {
      if (shouldStop()) throw CancellationException("Stopped")
      val tmpFile = File(targetFile.parentFile, "${targetFile.name}.segpart")
      try {
        val reqBuilder = Request.Builder().url(uri)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        if (byteRange != null) {
          reqBuilder.header("Range", "bytes=${byteRange.offset}-${byteRange.offset + byteRange.length - 1L}")
        }
        val call = httpClient.newCall(reqBuilder.build())
        onCallRegistered(call)
        try {
          call.execute().use { response ->
            if (response.code == 401 || response.code == 403) {
              throw IOException("Link expired (HTTP ${response.code}) — tap Refresh or Page")
            }
            if (response.code == 404) {
              throw IOException("Segment not found (HTTP 404)")
            }
            if (!response.isSuccessful) {
              throw IOException("HTTP ${response.code}")
            }
            val body = response.body
            if (keyBytes != null) {
              val encrypted = body.byteStream().use { ins ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                  if (shouldStop()) throw CancellationException("Stopped")
                  val r = ins.read(buf)
                  if (r < 0) break
                  out.write(buf, 0, r)
                  onChunkRead(r)
                }
                out.toByteArray()
              }
              val decrypted = decryptAes128(encrypted, keyBytes, key?.ivHex, sequence)
              FileOutputStream(tmpFile).use { fos ->
                fos.write(decrypted)
                fos.flush()
              }
            } else {
              BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { out ->
                val buf = ByteArray(32 * 1024)
                body.byteStream().use { ins ->
                  while (true) {
                    if (shouldStop()) throw CancellationException("Stopped")
                    val r = ins.read(buf)
                    if (r < 0) break
                    out.write(buf, 0, r)
                    onChunkRead(r)
                  }
                }
                out.flush()
              }
            }
          }
        } finally {
          onCallFinished(call)
        }
        if (targetFile.exists()) targetFile.delete()
        if (!tmpFile.renameTo(targetFile)) {
          tmpFile.copyTo(targetFile, overwrite = true)
          tmpFile.delete()
        }
        return targetFile.length()
      } catch (e: CancellationException) {
        tmpFile.delete()
        throw e
      } catch (e: Throwable) {
        tmpFile.delete()
        lastError = e
        val msg = e.message.orEmpty()
        if (msg.contains("HTTP 401") || msg.contains("HTTP 403") || msg.contains("HTTP 404") || shouldStop()) {
          throw e
        }
        if (attempt < MAX_SEGMENT_ATTEMPTS) {
          delay(attempt * 600L)
        }
      }
    }
    throw lastError ?: IOException("Failed to download HLS segment")
  }

  private fun decryptAes128(
    encrypted: ByteArray,
    keyBytes: ByteArray,
    ivHex: String?,
    sequence: Long,
  ): ByteArray {
    val iv = parseIv(ivHex, sequence)
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
    return cipher.doFinal(encrypted)
  }

  private fun parseIv(ivHex: String?, sequence: Long): ByteArray {
    val out = ByteArray(16)
    if (!ivHex.isNullOrBlank()) {
      val clean = ivHex.trim().removePrefix("0x").removePrefix("0X")
      val raw = runCatching { BigInteger(clean, 16).toByteArray() }.getOrNull()
      if (raw != null) {
        val copyLen = minOf(raw.size, 16)
        val srcStart = (raw.size - copyLen).coerceAtLeast(0)
        val dstStart = 16 - copyLen
        System.arraycopy(raw, srcStart, out, dstStart, copyLen)
        return out
      }
    }
    var seq = sequence
    for (idx in 15 downTo 8) {
      out[idx] = (seq and 0xFFL).toByte()
      seq = seq ushr 8
    }
    return out
  }

  private fun fetchText(
    httpClient: OkHttpClient,
    url: String,
    headers: Map<String, String>,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
  ): String {
    val bytes = fetchBytes(httpClient, url, headers, onCallRegistered, onCallFinished)
    return String(bytes, Charsets.UTF_8)
  }

  private fun fetchBytes(
    httpClient: OkHttpClient,
    url: String,
    headers: Map<String, String>,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
  ): ByteArray {
    val reqBuilder = Request.Builder().url(url)
    headers.forEach { (k, v) -> reqBuilder.header(k, v) }
    val call = httpClient.newCall(reqBuilder.build())
    onCallRegistered(call)
    return try {
      call.execute().use { response ->
        if (response.code == 401 || response.code == 403) {
          throw IOException("Playlist link expired (HTTP ${response.code}) — tap Refresh or Page")
        }
        if (!response.isSuccessful) {
          throw IOException("Failed to fetch HLS resource (HTTP ${response.code})")
        }
        response.body.bytes()
      }
    } finally {
      onCallFinished(call)
    }
  }

  private fun sanitizeHeaders(headers: Map<String, String>): Map<String, String> =
    headers.filterKeys { k ->
      !k.equals(AppDownloadManager.HEADER_HLS_HEIGHT, ignoreCase = true) &&
        !k.equals("Range", ignoreCase = true)
    }

  private fun stableAssetKey(url: String, preferredHeight: Int, isAudioOnly: Boolean): String {
    val noQuery = url.substringBefore('?').substringBefore('#')
    return "$noQuery|h=$preferredHeight|a=$isAudioOnly"
  }

  private fun formatEta(seconds: Long): String =
    when {
      seconds >= 3600L -> "${seconds / 3600L}h ${(seconds % 3600L) / 60L}m left"
      seconds >= 60L -> "${seconds / 60L}m ${seconds % 60L}s left"
      seconds > 0L -> "${seconds}s left"
      else -> "Almost done"
    }
}
