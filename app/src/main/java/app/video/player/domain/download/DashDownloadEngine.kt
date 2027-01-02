/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.util.Log
import android.util.Xml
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
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure-Kotlin built-in MPEG-DASH (`.mpd`) downloader using `XmlPullParser`, `OkHttp`,
 * and [SimpleMkvMuxer].
 *
 * Supports:
 * - `<SegmentTemplate>` with `<SegmentTimeline>` (`t`, `d`, `r`, including `r="-1"`) or fixed `duration`/`timescale`
 * - `<SegmentList>` with `<Initialization>` and `<SegmentURL>` (including byte ranges)
 * - Single-file `<BaseURL>` representations (with or without `<SegmentBase>`)
 * - Early rejection of DRM-protected `<ContentProtection>` streams
 * - 1–8 parallel segment downloads with per-segment retries and atomic `.segpart` -> `.bin` resume
 * - Native `.mp4`/`.webm` muxing with lossless `.mkv` fallback via [SimpleMkvMuxer] when video and audio are separate tracks
 */
internal object DashDownloadEngine {
  private const val TAG = "DashDownloadEngine"
  private const val MAX_DASH_WORKERS = 8
  private const val MAX_SEGMENT_ATTEMPTS = 3
  private const val MAX_TEMPLATE_SEGMENTS = 20_000
  private const val IO_BUFFER_BYTES = 128 * 1024
  private const val MANIFEST_KEY_FILE = "manifest_key.txt"
  private const val BYTES_PER_SEC_WINDOW_MS = 500L

  private val ISO_DURATION_RE =
    Regex("""^P(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:([\d.]+)S)?)?$""", RegexOption.IGNORE_CASE)
  private val NUMBER_FMT_RE = Regex("""[$]Number(?:%0?(\d+)d)?[$]""")
  private val TIME_FMT_RE = Regex("""[$]Time(?:%0?(\d+)d)?[$]""")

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
    val start: Long,
    val end: Long,
  )

  private data class DashSegment(
    val index: Int,
    val url: String,
    val byteRange: ByteRange? = null,
  )

  private data class SegmentTimelineEntry(
    val t: Long?,
    val d: Long,
    val r: Long,
  )

  private data class SegmentTemplateSpec(
    val timescale: Long = 1L,
    val duration: Long = 0L,
    val startNumber: Long = 1L,
    val initialization: String? = null,
    val media: String? = null,
    val timeline: List<SegmentTimelineEntry> = emptyList(),
  )

  private data class SegmentListSpec(
    val initUrl: String? = null,
    val initRange: ByteRange? = null,
    val segments: List<Pair<String, ByteRange?>> = emptyList(),
  )

  private data class Representation(
    val id: String,
    val contentType: String,
    val mimeType: String,
    val lang: String,
    val bandwidth: Long,
    val width: Int,
    val height: Int,
    val baseUrl: String,
    val template: SegmentTemplateSpec?,
    val segmentList: SegmentListSpec?,
    val hasDrm: Boolean,
  )

  private data class ResolvedTrack(
    val label: String,
    val prefix: String,
    val isAudio: Boolean,
    val mimeType: String,
    val initSegment: DashSegment?,
    val segments: List<DashSegment>,
  )

  fun dashWorkDir(partFile: File): File = File(partFile.parentFile, "${partFile.name}.dash_work")

  fun savedWorkBytes(partFile: File): Long {
    val dir = dashWorkDir(partFile)
    if (!dir.isDirectory) return 0L
    return dir.listFiles()
      ?.filter { it.isFile && (it.name.endsWith(".bin") || it.name.endsWith(".segpart")) }
      ?.sumOf { it.length() }
      ?: 0L
  }

  fun cleanupWorkDir(partFile: File) {
    runCatching {
      val dir = dashWorkDir(partFile)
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
    val workDir = dashWorkDir(partFile)
    if (!workDir.exists() && !workDir.mkdirs()) {
      throw IOException("Could not create DASH temp folder")
    }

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
        statusText = "Parsing MPD manifest…",
        etaText = "Connecting",
      ),
    )

    val xml = fetchText(httpClient, manifestUrl, cleanHeaders, onCallRegistered, onCallFinished)
    val tracks = resolveTracks(manifestUrl, xml, preferredHeight, isAudioOnly)
    if (tracks.isEmpty()) {
      throw IOException("No downloadable video or audio streams found in DASH manifest")
    }

    val totalSegments = tracks.sumOf { it.segments.size + if (it.initSegment != null) 1 else 0 }
    if (totalSegments <= 0) {
      throw IOException("DASH manifest contains no media segments")
    }

    val completedCount = AtomicInteger(0)
    val totalDownloadedBytes = AtomicLong(0L)
    val windowBytes = AtomicLong(0L)
    val windowStartMs = AtomicLong(System.currentTimeMillis())
    val lastReportMs = AtomicLong(0L)
    val currentSpeedBps = AtomicLong(0L)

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

    val workers = concurrency.coerceIn(1, MAX_DASH_WORKERS)
    val semaphore = Semaphore(workers)
    val trackFiles = mutableListOf<Pair<ResolvedTrack, File>>()

    for (track in tracks) {
      if (shouldStop()) throw CancellationException("Stopped")

      val initFile = track.initSegment?.let { File(workDir, "${track.prefix}_init.bin") }
      if (initFile != null && initFile.isFile && initFile.length() > 0L) {
        completedCount.incrementAndGet()
        totalDownloadedBytes.addAndGet(initFile.length())
      }
      track.segments.forEach { seg ->
        val segFile = File(workDir, segmentFileName(track.prefix, seg.index))
        if (segFile.isFile && segFile.length() > 0L) {
          completedCount.incrementAndGet()
          totalDownloadedBytes.addAndGet(segFile.length())
        }
      }
      emitProgress(force = true)

      coroutineScope {
        val jobs = buildList {
          val initSeg = track.initSegment
          if (initSeg != null && initFile != null && (!initFile.isFile || initFile.length() == 0L)) {
            add(
              async {
                semaphore.withPermit {
                  currentCoroutineContext().ensureActive()
                  if (shouldStop()) throw CancellationException("Stopped")
                  downloadOneSegment(
                    httpClient = httpClient,
                    segment = initSeg,
                    headers = cleanHeaders,
                    targetFile = initFile,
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
                }
              },
            )
          }
          track.segments.forEach { seg ->
            val segFile = File(workDir, segmentFileName(track.prefix, seg.index))
            if (segFile.isFile && segFile.length() > 0L) return@forEach
            add(
              async {
                semaphore.withPermit {
                  currentCoroutineContext().ensureActive()
                  if (shouldStop()) throw CancellationException("Stopped")
                  downloadOneSegment(
                    httpClient = httpClient,
                    segment = seg,
                    headers = cleanHeaders,
                    targetFile = segFile,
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
                }
              },
            )
          }
        }
        jobs.awaitAll()
      }

      if (shouldStop()) throw CancellationException("Stopped")

      val ext = detectTrackExtension(track)
      val assembled = File(workDir, "${track.prefix}_joined.$ext")
      emitProgress(force = true, overrideStatus = "Assembling ${track.label}…")
      assembleTrack(workDir, track, initFile, assembled)
      trackFiles.add(track to assembled)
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
          ResultFile(File(parentDir, "$baseName.$muxExt"), partFile.length())
        } else {
          Log.w(TAG, "Muxing failed on DASH tracks; keeping video track: ${muxed.exceptionOrNull()?.message}")
          val ext = videoTrack.extension.ifBlank { "mp4" }
          if (partFile.exists()) partFile.delete()
          if (!videoTrack.renameTo(partFile)) {
            videoTrack.copyTo(partFile, overwrite = true)
          }
          ResultFile(File(parentDir, "$baseName.$ext"), partFile.length())
        }
      } else {
        val single = trackFiles.first().second
        val ext = single.extension.ifBlank { "mp4" }
        if (partFile.exists()) partFile.delete()
        if (!single.renameTo(partFile)) {
          single.copyTo(partFile, overwrite = true)
        }
        ResultFile(File(parentDir, "$baseName.$ext"), partFile.length())
      }
    } else {
      val single = trackFiles.first().second
      val ext = single.extension.ifBlank { "mp4" }
      if (partFile.exists()) partFile.delete()
      if (!single.renameTo(partFile)) {
        single.copyTo(partFile, overwrite = true)
      }
      ResultFile(File(parentDir, "$baseName.$ext"), partFile.length())
    }
  }

  private fun resolveTracks(
    manifestUrl: String,
    xmlText: String,
    preferredHeight: Int,
    isAudioOnly: Boolean,
  ): List<ResolvedTrack> {
    val parsed = parseMpd(manifestUrl, xmlText)
    val durationMs = parsed.first
    val reps = parsed.second
    if (reps.isEmpty()) throw IOException("No representations found in DASH manifest")

    val videoReps = reps.filter { !isAudioRep(it) }
    val audioReps = reps.filter { isAudioRep(it) }

    if (isAudioOnly) {
      val audio = chooseAudioRep(audioReps) ?: throw IOException("No audio track found in DASH manifest")
      if (audio.hasDrm) throw IOException("Encrypted DRM DASH stream cannot be downloaded")
      return listOf(buildTrack(audio, prefix = "a", label = "audio", isAudio = true, durationMs = durationMs))
    }

    val chosenVideo = chooseVideoRep(videoReps, preferredHeight)
    val chosenAudio = chooseAudioRep(audioReps)

    if (chosenVideo == null && chosenAudio != null) {
      if (chosenAudio.hasDrm) throw IOException("Encrypted DRM DASH stream cannot be downloaded")
      return listOf(buildTrack(chosenAudio, prefix = "a", label = "audio", isAudio = true, durationMs = durationMs))
    }
    if (chosenVideo == null) throw IOException("No video track found in DASH manifest")
    if (chosenVideo.hasDrm || chosenAudio?.hasDrm == true) {
      throw IOException("Encrypted DRM DASH stream cannot be downloaded")
    }

    return buildList {
      add(buildTrack(chosenVideo, prefix = "v", label = "video", isAudio = false, durationMs = durationMs))
      if (chosenAudio != null) {
        add(buildTrack(chosenAudio, prefix = "a", label = "audio", isAudio = true, durationMs = durationMs))
      }
    }
  }

  private fun isAudioRep(rep: Representation): Boolean {
    val ct = rep.contentType.lowercase(Locale.ROOT)
    val mt = rep.mimeType.lowercase(Locale.ROOT)
    return ct == "audio" || mt.startsWith("audio/")
  }

  private fun chooseVideoRep(reps: List<Representation>, preferredHeight: Int): Representation? {
    if (reps.isEmpty()) return null
    val usable = reps.filterNot { it.hasDrm }.ifEmpty { reps }
    if (preferredHeight > 0) {
      val withinCap = usable.filter { it.height in 1..preferredHeight }
      if (withinCap.isNotEmpty()) {
        return withinCap.maxWith(compareBy<Representation> { it.height }.thenBy { it.bandwidth })
      }
    }
    return usable.maxWith(compareBy<Representation> { it.height }.thenBy { it.bandwidth })
  }

  private fun chooseAudioRep(reps: List<Representation>): Representation? {
    if (reps.isEmpty()) return null
    val usable = reps.filterNot { it.hasDrm }.ifEmpty { reps }
    return usable.maxWith(
      compareBy<Representation> { it.lang.equals("en", ignoreCase = true) || it.lang.startsWith("en-", true) }
        .thenBy { it.bandwidth },
    )
  }

  private fun buildTrack(
    rep: Representation,
    prefix: String,
    label: String,
    isAudio: Boolean,
    durationMs: Long,
  ): ResolvedTrack {
    val tmpl = rep.template
    val segList = rep.segmentList
    return when {
      tmpl != null && !tmpl.media.isNullOrBlank() -> {
        val initSeg =
          tmpl.initialization?.takeIf(String::isNotBlank)?.let { rawInit ->
            DashSegment(
              index = -1,
              url = resolveUrl(rep.baseUrl, expandTemplate(rawInit, rep.id, rep.bandwidth, tmpl.startNumber, 0L)),
            )
          }
        val segments = buildTemplateSegments(rep, tmpl, durationMs)
        ResolvedTrack(label, prefix, isAudio, rep.mimeType, initSeg, segments)
      }
      segList != null && segList.segments.isNotEmpty() -> {
        val initSeg =
          segList.initUrl?.takeIf(String::isNotBlank)?.let { raw ->
            DashSegment(index = -1, url = resolveUrl(rep.baseUrl, raw), byteRange = segList.initRange)
          }
        val segments =
          segList.segments.mapIndexed { idx, (rawUrl, range) ->
            DashSegment(index = idx, url = resolveUrl(rep.baseUrl, rawUrl), byteRange = range)
          }
        ResolvedTrack(label, prefix, isAudio, rep.mimeType, initSeg, segments)
      }
      else -> {
        ResolvedTrack(
          label = label,
          prefix = prefix,
          isAudio = isAudio,
          mimeType = rep.mimeType,
          initSegment = null,
          segments = listOf(DashSegment(index = 0, url = rep.baseUrl)),
        )
      }
    }
  }

  private fun buildTemplateSegments(
    rep: Representation,
    tmpl: SegmentTemplateSpec,
    durationMs: Long,
  ): List<DashSegment> {
    val mediaTmpl = tmpl.media ?: return emptyList()
    val timescale = tmpl.timescale.coerceAtLeast(1L)
    val segments = mutableListOf<DashSegment>()
    if (tmpl.timeline.isNotEmpty()) {
      var currentTime = 0L
      var number = tmpl.startNumber
      var idx = 0
      val totalUnits = if (durationMs > 0L) (durationMs * timescale) / 1000L else 0L
      for (entry in tmpl.timeline) {
        if (entry.t != null) currentTime = entry.t
        val repeats =
          if (entry.r >= 0L) {
            entry.r + 1L
          } else if (totalUnits > currentTime && entry.d > 0L) {
            ((totalUnits - currentTime) + entry.d - 1L) / entry.d
          } else {
            1L
          }
        for (k in 0L until repeats) {
          if (idx >= MAX_TEMPLATE_SEGMENTS) return segments
          segments.add(
            DashSegment(
              index = idx,
              url = resolveUrl(rep.baseUrl, expandTemplate(mediaTmpl, rep.id, rep.bandwidth, number, currentTime)),
            ),
          )
          currentTime += entry.d
          number++
          idx++
        }
      }
      return segments
    }

    if (tmpl.duration > 0L && durationMs > 0L) {
      val totalUnits = (durationMs * timescale) / 1000L
      val count = (((totalUnits + tmpl.duration - 1L) / tmpl.duration).toInt()).coerceIn(1, MAX_TEMPLATE_SEGMENTS)
      for (idx in 0 until count) {
        val number = tmpl.startNumber + idx.toLong()
        val time = idx.toLong() * tmpl.duration
        segments.add(
          DashSegment(
            index = idx,
            url = resolveUrl(rep.baseUrl, expandTemplate(mediaTmpl, rep.id, rep.bandwidth, number, time)),
          ),
        )
      }
      return segments
    }

    throw IOException("Unsupported DASH SegmentTemplate (missing SegmentTimeline and duration)")
  }

  private fun expandTemplate(
    template: String,
    repId: String,
    bandwidth: Long,
    number: Long,
    time: Long,
  ): String {
    val token = "\u0000PCT\u0000"
    var s = template.replace("$$", token)
    s = s.replace("\$RepresentationID\$", repId)
    s = s.replace("\$Bandwidth\$", bandwidth.toString())
    s = NUMBER_FMT_RE.replace(s) { m ->
      val width = m.groupValues.getOrNull(1)?.toIntOrNull()
      if (width != null && width > 0) number.toString().padStart(width, '0') else number.toString()
    }
    s = TIME_FMT_RE.replace(s) { m ->
      val width = m.groupValues.getOrNull(1)?.toIntOrNull()
      if (width != null && width > 0) time.toString().padStart(width, '0') else time.toString()
    }
    return s.replace(token, "$")
  }

  private fun parseMpd(manifestUrl: String, xmlText: String): Pair<Long, List<Representation>> {
    val parser = Xml.newPullParser()
    parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
    parser.setInput(StringReader(xmlText.removePrefix("\uFEFF")))

    var durationMs = 0L
    val representations = mutableListOf<Representation>()

    var mpdBaseUrl = manifestUrl
    var periodBaseUrl = manifestUrl
    var adaptBaseUrl = manifestUrl
    var repBaseUrl = manifestUrl

    var adaptContentType = ""
    var adaptMimeType = ""
    var adaptLang = ""
    var adaptHasDrm = false
    var adaptTemplate: SegmentTemplateSpec? = null
    var adaptSegList: SegmentListSpec? = null

    var periodTemplate: SegmentTemplateSpec? = null

    var inPeriod = false
    var inAdaptation = false
    var inRepresentation = false
    var inTemplate = false
    var inSegmentList = false
    var activeTimeline = mutableListOf<SegmentTimelineEntry>()
    var pendingTemplate: SegmentTemplateSpec? = null
    var pendingListInitUrl: String? = null
    var pendingListInitRange: ByteRange? = null
    var pendingListSegments = mutableListOf<Pair<String, ByteRange?>>()

    var repId = ""
    var repMimeType = ""
    var repBandwidth = 0L
    var repWidth = 0
    var repHeight = 0
    var repHasDrm = false
    var repTemplate: SegmentTemplateSpec? = null
    var repSegList: SegmentListSpec? = null

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "MPD" -> {
              durationMs = parseIsoDurationMs(parser.getAttributeValue(null, "mediaPresentationDuration"))
            }
            "Period" -> {
              inPeriod = true
              periodBaseUrl = mpdBaseUrl
              periodTemplate = null
            }
            "AdaptationSet" -> {
              inAdaptation = true
              adaptBaseUrl = periodBaseUrl
              adaptContentType = parser.getAttributeValue(null, "contentType").orEmpty()
              adaptMimeType = parser.getAttributeValue(null, "mimeType").orEmpty()
              adaptLang = parser.getAttributeValue(null, "lang").orEmpty()
              adaptHasDrm = false
              adaptTemplate = periodTemplate
              adaptSegList = null
            }
            "Representation" -> {
              inRepresentation = true
              repBaseUrl = adaptBaseUrl
              repId = parser.getAttributeValue(null, "id").orEmpty()
              repMimeType = parser.getAttributeValue(null, "mimeType").orEmpty().ifBlank { adaptMimeType }
              repBandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L
              repWidth = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
              repHeight = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0
              repHasDrm = adaptHasDrm
              repTemplate = adaptTemplate
              repSegList = adaptSegList
            }
            "BaseURL" -> {
              val raw = runCatching { parser.nextText().trim() }.getOrDefault("")
              if (raw.isNotEmpty()) {
                when {
                  inRepresentation -> repBaseUrl = resolveUrl(repBaseUrl, raw)
                  inAdaptation -> adaptBaseUrl = resolveUrl(adaptBaseUrl, raw)
                  inPeriod -> periodBaseUrl = resolveUrl(periodBaseUrl, raw)
                  else -> mpdBaseUrl = resolveUrl(mpdBaseUrl, raw)
                }
              }
            }
            "ContentProtection" -> {
              val scheme = parser.getAttributeValue(null, "schemeIdUri").orEmpty().lowercase(Locale.ROOT)
              val isDrm =
                scheme.contains("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed") || // Widevine
                  scheme.contains("9a04f079-9840-4286-ab92-e65be0885f95") || // PlayReady
                  scheme.contains("e2719d58-a985-b3c9-781a-b030af78d30e") || // ClearKey
                  scheme.contains("mp4protection")
              if (isDrm) {
                if (inRepresentation) repHasDrm = true else if (inAdaptation) adaptHasDrm = true
              }
            }
            "SegmentTemplate" -> {
              inTemplate = true
              activeTimeline = mutableListOf()
              val parent = if (inRepresentation) repTemplate else if (inAdaptation) adaptTemplate else periodTemplate
              pendingTemplate =
                SegmentTemplateSpec(
                  timescale = parser.getAttributeValue(null, "timescale")?.toLongOrNull() ?: parent?.timescale ?: 1L,
                  duration = parser.getAttributeValue(null, "duration")?.toLongOrNull() ?: parent?.duration ?: 0L,
                  startNumber = parser.getAttributeValue(null, "startNumber")?.toLongOrNull() ?: parent?.startNumber ?: 1L,
                  initialization = parser.getAttributeValue(null, "initialization") ?: parent?.initialization,
                  media = parser.getAttributeValue(null, "media") ?: parent?.media,
                  timeline = parent?.timeline.orEmpty(),
                )
            }
            "S" -> {
              if (inTemplate) {
                val t = parser.getAttributeValue(null, "t")?.toLongOrNull()
                val d = parser.getAttributeValue(null, "d")?.toLongOrNull() ?: 0L
                val r = parser.getAttributeValue(null, "r")?.toLongOrNull() ?: 0L
                if (d > 0L) activeTimeline.add(SegmentTimelineEntry(t = t, d = d, r = r))
              }
            }
            "SegmentList" -> {
              inSegmentList = true
              pendingListInitUrl = null
              pendingListInitRange = null
              pendingListSegments = mutableListOf()
            }
            "Initialization" -> {
              if (inSegmentList) {
                pendingListInitUrl = parser.getAttributeValue(null, "sourceURL")
                pendingListInitRange = parseByteRange(parser.getAttributeValue(null, "range"))
              }
            }
            "SegmentURL" -> {
              if (inSegmentList) {
                val media = parser.getAttributeValue(null, "media")
                if (!media.isNullOrBlank()) {
                  pendingListSegments.add(media to parseByteRange(parser.getAttributeValue(null, "mediaRange")))
                }
              }
            }
          }
        }
        XmlPullParser.END_TAG -> {
          val tag = localName(parser.name)
          when (tag) {
            "SegmentTemplate" -> {
              inTemplate = false
              val finished =
                pendingTemplate?.let { spec ->
                  if (activeTimeline.isNotEmpty()) spec.copy(timeline = activeTimeline.toList()) else spec
                }
              pendingTemplate = null
              activeTimeline = mutableListOf()
              when {
                inRepresentation -> repTemplate = finished
                inAdaptation -> adaptTemplate = finished
                inPeriod -> periodTemplate = finished
              }
            }
            "SegmentList" -> {
              inSegmentList = false
              val finished =
                SegmentListSpec(
                  initUrl = pendingListInitUrl,
                  initRange = pendingListInitRange,
                  segments = pendingListSegments.toList(),
                )
              when {
                inRepresentation -> repSegList = finished
                inAdaptation -> adaptSegList = finished
              }
            }
            "Representation" -> {
              representations.add(
                Representation(
                  id = repId,
                  contentType = adaptContentType,
                  mimeType = repMimeType,
                  lang = adaptLang,
                  bandwidth = repBandwidth,
                  width = repWidth,
                  height = repHeight,
                  baseUrl = repBaseUrl,
                  template = repTemplate,
                  segmentList = repSegList,
                  hasDrm = repHasDrm,
                ),
              )
              inRepresentation = false
            }
            "AdaptationSet" -> {
              inAdaptation = false
            }
            "Period" -> {
              inPeriod = false
            }
          }
        }
      }
      event = parser.next()
    }
    return durationMs to representations
  }

  private fun localName(raw: String?): String = raw.orEmpty().substringAfter(':')

  private fun parseByteRange(raw: String?): ByteRange? {
    if (raw.isNullOrBlank()) return null
    val parts = raw.trim().split('-', limit = 2)
    val start = parts.getOrNull(0)?.toLongOrNull() ?: return null
    val end = parts.getOrNull(1)?.toLongOrNull()?.takeIf { it >= start } ?: return null
    return ByteRange(start, end)
  }

  private fun parseIsoDurationMs(raw: String?): Long {
    if (raw.isNullOrBlank()) return 0L
    val match = ISO_DURATION_RE.matchEntire(raw.trim()) ?: return 0L
    val days = match.groupValues[1].toLongOrNull() ?: 0L
    val hours = match.groupValues[2].toLongOrNull() ?: 0L
    val minutes = match.groupValues[3].toLongOrNull() ?: 0L
    val seconds = match.groupValues[4].toDoubleOrNull() ?: 0.0
    val totalSec = days * 86_400.0 + hours * 3_600.0 + minutes * 60.0 + seconds
    return (totalSec * 1000.0).toLong().coerceAtLeast(0L)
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
      track.segments.forEach { seg ->
        val segFile = File(workDir, segmentFileName(track.prefix, seg.index))
        if (!segFile.isFile || segFile.length() == 0L) {
          throw IOException("Missing DASH segment #${seg.index}")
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

  private fun detectTrackExtension(track: ResolvedTrack): String {
    val mime = track.mimeType.lowercase(Locale.ROOT)
    return when {
      mime.contains("webm") -> "webm"
      track.isAudio -> "m4a"
      else -> "mp4"
    }
  }

  private fun resolveUrl(baseUrl: String, ref: String): String {
    val trimmed = ref.trim()
    if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return trimmed
    return baseUrl.toHttpUrlOrNull()?.resolve(trimmed)?.toString() ?: trimmed
  }

  private suspend fun downloadOneSegment(
    httpClient: OkHttpClient,
    segment: DashSegment,
    headers: Map<String, String>,
    targetFile: File,
    shouldStop: () -> Boolean,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
    onChunkRead: suspend (Int) -> Unit,
  ): Long {
    var lastError: Throwable? = null
    for (attempt in 1..MAX_SEGMENT_ATTEMPTS) {
      if (shouldStop()) throw CancellationException("Stopped")
      val tmpFile = File(targetFile.parentFile, "${targetFile.name}.segpart")
      try {
        val reqBuilder = Request.Builder().url(segment.url)
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        segment.byteRange?.let { r ->
          reqBuilder.header("Range", "bytes=${r.start}-${r.end}")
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
            BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { out ->
              val buf = ByteArray(32 * 1024)
              response.body.byteStream().use { ins ->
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
    throw lastError ?: IOException("Failed to download DASH segment")
  }

  private fun fetchText(
    httpClient: OkHttpClient,
    url: String,
    headers: Map<String, String>,
    onCallRegistered: (Call) -> Unit,
    onCallFinished: (Call) -> Unit,
  ): String {
    val reqBuilder = Request.Builder().url(url)
    headers.forEach { (k, v) -> reqBuilder.header(k, v) }
    val call = httpClient.newCall(reqBuilder.build())
    onCallRegistered(call)
    return try {
      call.execute().use { response ->
        if (response.code == 401 || response.code == 403) {
          throw IOException("Manifest link expired (HTTP ${response.code}) — tap Refresh or Page")
        }
        if (!response.isSuccessful) {
          throw IOException("Failed to fetch DASH manifest (HTTP ${response.code})")
        }
        response.body.string()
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
