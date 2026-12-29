/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.net.Uri
import android.util.LruCache
import app.video.player.domain.download.MediaUrlClassifier
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Lightweight, bounded media probe + HLS master playlist parser + smart Video+Audio pairing
 * shared by the built-in browser sniffer.
 *
 * - Runs HEAD (fallback Range: bytes=0-0) probes off the main thread (max 3 concurrent, 3.5s timeout).
 * - Rejects non-media MIME responses (HTML/JSON/image/CSS/JS) and tiny preview/ad chunks
 *   (< 100 KB video, < 10 KB audio).
 * - Expands HLS `.m3u8` master playlists into labeled V+A quality variants (1080p/720p/480p/360p).
 * - Pairs split Video-only + Audio-only tracks (Reddit/Instagram/Facebook/Vimeo) and hides
 *   unpaired Video-only chunks so users only see complete Video+Audio or Audio-only streams.
 */
internal object SmartMediaSniffer {
  private const val MIN_VIDEO_BYTES = 100L * 1024L // 100 KB

  /**
   * Canonical page key used to detect real page navigations (including SPA history.pushState
   * route changes on Reddit/X/Instagram) while ignoring in-page `#fragment` jumps.
   */
  fun pageNavigationKey(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) return ""
    val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return trimmed.substringBefore('#')
    val scheme = uri.scheme.orEmpty().lowercase()
    val host = uri.host.orEmpty().lowercase()
    if (host.isBlank()) return ""
    val path = uri.path.orEmpty().trimEnd('/')
    val query = uri.encodedQuery.orEmpty()
    return if (query.isNotEmpty()) "$scheme://$host$path?$query" else "$scheme://$host$path"
  }
  private const val MIN_AUDIO_BYTES = 10L * 1024L // 10 KB
  private const val MAX_PLAYLIST_BYTES = 128 * 1024
  private const val PROBE_TIMEOUT_MS = 3_500L

  private val probeSemaphore = Semaphore(3)
  private val probeCache = LruCache<String, ProbeResult>(300)

  data class HlsVariant(
    val url: String,
    val masterUrl: String,
    val audioUrl: String?,
    val hasAudio: Boolean,
    val height: Int,
    val bandwidth: Long,
    val codecs: String,
    val label: String,
  )

  data class ProbeResult(
    val isValid: Boolean,
    val contentType: String = "",
    val contentLength: Long = -1L,
    val hlsVariants: List<HlsVariant> = emptyList(),
    val resolvedMasterUrl: String? = null,
    val rejectReason: String? = null,
  )

  data class RawCandidate(
    val url: String,
    val pageUrl: String,
    val titleHint: String,
    val headers: Map<String, String>,
    val kind: SniffedTrackKind,
    val assetId: String?,
    val groupKey: String?,
    val isH264: Boolean,
    val qualityScore: Int,
    val isManifest: Boolean,
    val probe: ProbeResult? = null,
    val addedOrder: Long = System.nanoTime(),
  )

  fun formatBytes(bytes: Long): String =
    when {
      bytes <= 0L -> ""
      bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1_073_741_824.0)
      bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
      bytes >= 1_024L -> "${bytes / 1_024L} KB"
      else -> "$bytes B"
    }

  private fun isAllowedMediaMime(mime: String, url: String): Boolean {
    val m = mime.lowercase().substringBefore(';').trim()
    if (MediaUrlClassifier.matchesCustomMime(m, url)) return true
    if (m.isBlank()) return true // Unknown header; keep relying on URL classification.
    if (m.startsWith("video/") || m.startsWith("audio/")) return true
    if (m.contains("mpegurl") || m.contains("dash+xml") || m.contains("mp2t")) return true
    if (m == "application/octet-stream" || m == "binary/octet-stream") {
      val path = runCatching { Uri.parse(url).path?.lowercase().orEmpty() }.getOrDefault("")
      return path.endsWith(".mp4") || path.endsWith(".mkv") || path.endsWith(".webm") ||
        path.endsWith(".m4v") || path.endsWith(".m4a") || path.endsWith(".mp3") ||
        path.endsWith(".m3u8") || path.endsWith(".mpd")
    }
    // Reject text/html, application/json, image/*, text/javascript, text/css, etc.
    return false
  }

  private fun buildProbeClient(base: OkHttpClient): OkHttpClient =
    base.newBuilder()
      .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
      .callTimeout(PROBE_TIMEOUT_MS + 1_000L, TimeUnit.MILLISECONDS)
      .followRedirects(true)
      .build()

  suspend fun probe(
    url: String,
    headers: Map<String, String>,
    isManifest: Boolean,
    isAudio: Boolean,
    baseClient: OkHttpClient,
  ): ProbeResult = withContext(Dispatchers.IO) {
    probeCache.get(url)?.let { return@withContext it }

    // Skip active HEAD probes on YouTube/googlevideo chunk URLs (session-bound & already handled
    // by the built-in YouTube Engine card).
    val lower = url.lowercase()
    if (lower.contains("googlevideo.com") || lower.contains("videoplayback")) {
      val res = ProbeResult(isValid = !MediaUrlClassifier.isTinyJunkMediaUrl(url))
      probeCache.put(url, res)
      return@withContext res
    }

    probeSemaphore.withPermit {
      probeCache.get(url)?.let { return@withPermit it }
      val client = buildProbeClient(baseClient)
      val result =
        if (isManifest && lower.contains(".m3u8")) {
          val hls = probeHlsPlaylist(url, headers, client)
          // If this is a Reddit video-only sub-playlist (e.g. HLS_1080.m3u8), discover its
          // sibling HLSPlaylist.m3u8 master manifest so audio track pairing stays intact.
          if (hls.hlsVariants.isEmpty() && lower.contains("v.redd.it/") && !lower.contains("hlsplaylist.m3u8")) {
            val masterCandidate = url.substringBefore('?').substringBeforeLast('/') + "/HLSPlaylist.m3u8"
            val masterProbe = probeHlsPlaylist(masterCandidate, headers, client)
            if (masterProbe.isValid && masterProbe.hlsVariants.isNotEmpty()) {
              masterProbe.copy(resolvedMasterUrl = masterCandidate)
            } else {
              hls
            }
          } else {
            hls
          }
        } else {
          val bin = probeBinaryMedia(url, headers, isManifest, isAudio, client)
          if (bin.isValid && !isAudio && lower.contains("v.redd.it/") && lower.contains("dash_")) {
            val masterCandidate = url.substringBefore('?').substringBeforeLast('/') + "/HLSPlaylist.m3u8"
            val masterProbe = probeHlsPlaylist(masterCandidate, headers, client)
            if (masterProbe.isValid && masterProbe.hlsVariants.isNotEmpty()) {
              bin.copy(hlsVariants = masterProbe.hlsVariants, resolvedMasterUrl = masterCandidate)
            } else {
              bin
            }
          } else {
            bin
          }
        }
      probeCache.put(url, result)
      result
    }
  }

  private fun Request.Builder.applyHeaders(headers: Map<String, String>): Request.Builder {
    headers.forEach { (k, v) ->
      if (k.isNotBlank() && v.isNotBlank()) header(k, v)
    }
    return this
  }

  private fun probeBinaryMedia(
    url: String,
    headers: Map<String, String>,
    isManifest: Boolean,
    isAudio: Boolean,
    client: OkHttpClient,
  ): ProbeResult {
    // 1. Try lightweight HEAD first.
    val headResult =
      runCatching {
        val req = Request.Builder().url(url).head().applyHeaders(headers).build()
        client.newCall(req).execute().use { resp ->
          if (resp.code == 405 || resp.code == 403 || resp.code == 400) return@use null
          if (!resp.isSuccessful) {
            return@use ProbeResult(isValid = false, rejectReason = "HTTP ${resp.code}")
          }
          val mime = resp.header("Content-Type").orEmpty()
          val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
          evaluateMediaHeaders(url, mime, len, isManifest, isAudio)
        }
      }.getOrNull()
    if (headResult != null) return headResult

    // 2. Fallback to Range: bytes=0-0 GET for CDNs that reject HEAD.
    return runCatching {
      val req =
        Request.Builder()
          .url(url)
          .get()
          .applyHeaders(headers)
          .header("Range", "bytes=0-0")
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful && resp.code != 206) {
          return@use ProbeResult(isValid = false, rejectReason = "HTTP ${resp.code}")
        }
        val mime = resp.header("Content-Type").orEmpty()
        val contentRange = resp.header("Content-Range").orEmpty()
        val totalFromRange = contentRange.substringAfter('/', "").trim().toLongOrNull()
        val len = totalFromRange ?: (resp.header("Content-Length")?.toLongOrNull() ?: -1L)
        evaluateMediaHeaders(url, mime, len, isManifest, isAudio)
      }
    }.getOrDefault(ProbeResult(isValid = true))
  }

  private fun evaluateMediaHeaders(
    url: String,
    mime: String,
    contentLength: Long,
    isManifest: Boolean,
    isAudio: Boolean,
  ): ProbeResult {
    if (!isAllowedMediaMime(mime, url)) {
      return ProbeResult(
        isValid = false,
        contentType = mime,
        contentLength = contentLength,
        rejectReason = "Non-media MIME: $mime",
      )
    }
    if (!isManifest && contentLength > 0L) {
      val minBytes = if (isAudio) MIN_AUDIO_BYTES else MIN_VIDEO_BYTES
      if (contentLength < minBytes) {
        return ProbeResult(
          isValid = false,
          contentType = mime,
          contentLength = contentLength,
          rejectReason = "Too small: $contentLength bytes",
        )
      }
    }
    return ProbeResult(
      isValid = true,
      contentType = mime,
      contentLength = contentLength,
    )
  }

  private fun probeHlsPlaylist(
    url: String,
    headers: Map<String, String>,
    client: OkHttpClient,
  ): ProbeResult =
    runCatching {
      val req =
        Request.Builder()
          .url(url)
          .get()
          .applyHeaders(headers)
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          return@use ProbeResult(isValid = false, rejectReason = "HTTP ${resp.code}")
        }
        val mime = resp.header("Content-Type").orEmpty()
        val bodyBytes = resp.body.source().let { src ->
          src.request(MAX_PLAYLIST_BYTES.toLong())
          src.buffer.readByteArray(minOf(src.buffer.size, MAX_PLAYLIST_BYTES.toLong()))
        }
        val text = String(bodyBytes, Charsets.UTF_8)
        if (!text.contains("#EXTM3U", ignoreCase = true)) {
          return@use evaluateMediaHeaders(url, mime, bodyBytes.size.toLong(), isManifest = false, isAudio = false)
        }
        val variants = parseHlsMasterVariants(url, text)
        ProbeResult(
          isValid = true,
          contentType = mime,
          hlsVariants = variants,
        )
      }
    }.getOrDefault(ProbeResult(isValid = true))

  private fun resolveHlsUri(baseUrl: String, raw: String): String {
    val baseUri = runCatching { Uri.parse(baseUrl) }.getOrNull() ?: return raw
    return when {
      raw.startsWith("http://", true) || raw.startsWith("https://", true) -> raw
      raw.startsWith("//") -> "${baseUri.scheme ?: "https"}:$raw"
      raw.startsWith("/") -> "${baseUri.scheme ?: "https"}://${baseUri.authority}$raw"
      else -> {
        val parent = baseUrl.substringBefore('?').substringBeforeLast('/')
        "$parent/$raw"
      }
    }
  }

  private fun parseHlsMasterVariants(baseUrl: String, m3u8Text: String): List<HlsVariant> {
    if (!m3u8Text.contains("#EXT-X-STREAM-INF", ignoreCase = true)) return emptyList()
    val lines = m3u8Text.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    val resRegex = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
    val bwRegex = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
    val codecRegex = Regex("""CODECS="([^"]+)"""", RegexOption.IGNORE_CASE)
    val audioGroupAttrRegex = Regex("""AUDIO="([^"]+)"""", RegexOption.IGNORE_CASE)
    val groupIdAttrRegex = Regex("""GROUP-ID="([^"]+)"""", RegexOption.IGNORE_CASE)
    val uriAttrRegex = Regex("""URI="([^"]+)"""", RegexOption.IGNORE_CASE)

    // 1. Parse #EXT-X-MEDIA:TYPE=AUDIO entries so video-only variants carry their real audio URI.
    val audioByGroup = LinkedHashMap<String, String>()
    var defaultAudioUrl: String? = null
    for (line in lines) {
      if (line.startsWith("#EXT-X-MEDIA:", ignoreCase = true) && line.contains("TYPE=AUDIO", ignoreCase = true)) {
        val uriRaw = uriAttrRegex.find(line)?.groupValues?.getOrNull(1) ?: continue
        val resolvedAudio = resolveHlsUri(baseUrl, uriRaw)
        val groupId = groupIdAttrRegex.find(line)?.groupValues?.getOrNull(1)
        if (!groupId.isNullOrBlank() && groupId !in audioByGroup) {
          audioByGroup[groupId] = resolvedAudio
        }
        if (defaultAudioUrl == null || line.contains("DEFAULT=YES", ignoreCase = true)) {
          defaultAudioUrl = resolvedAudio
        }
      }
    }

    // 2. Parse #EXT-X-STREAM-INF video variants and link each one to its audio track + master URL.
    val audioCodecRegex = Regex("""(?:mp4a|opus|vorbis|ac-3|ec-3|flac|mp3)""", RegexOption.IGNORE_CASE)
    val out = ArrayList<HlsVariant>()
    var i = 0
    while (i < lines.size) {
      val line = lines[i]
      if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
        val nextUrl = lines.subList(i + 1, lines.size).firstOrNull { !it.startsWith('#') }
        if (nextUrl != null) {
          val resolved = resolveHlsUri(baseUrl, nextUrl)
          val height = resRegex.find(line)?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
          val bw = bwRegex.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
          val codecs = codecRegex.find(line)?.groupValues?.getOrNull(1).orEmpty()
          val audioGroup = audioGroupAttrRegex.find(line)?.groupValues?.getOrNull(1)
          val pairedAudio =
            audioGroup?.let { audioByGroup[it] } ?: defaultAudioUrl
          val hasAudio = pairedAudio != null || audioCodecRegex.containsMatchIn(codecs)
          val resText = if (height > 0) "${height}p" else if (bw > 0L) "${bw / 1_000L} kbps" else "Auto"
          val codecShort =
            when {
              codecs.contains("av01", true) -> "AV1"
              codecs.contains("vp0?9".toRegex(RegexOption.IGNORE_CASE)) -> "VP9"
              codecs.contains("hvc1", true) || codecs.contains("hev1", true) -> "HEVC"
              codecs.contains("avc1", true) -> "AVC"
              else -> ""
            }
          val tag = if (hasAudio) "HLS (V+A)" else "HLS (Video-only)"
          val label =
            listOfNotNull(
              tag,
              resText,
              codecShort.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
          out.add(
            HlsVariant(
              url = resolved,
              masterUrl = baseUrl,
              audioUrl = pairedAudio,
              hasAudio = hasAudio,
              height = height,
              bandwidth = bw,
              codecs = codecs,
              label = label,
            ),
          )
        }
      }
      i++
    }
    return out
      .sortedWith(compareByDescending<HlsVariant> { it.hasAudio }.thenByDescending { it.height }.thenByDescending { it.bandwidth })
      .distinctBy { if (it.height > 0) "h:${it.height}" else "u:${it.url}" }
  }

  /**
   * Produces a clean, deduplicated, user-friendly list containing ONLY complete Video+Audio
   * streams (progressive, HLS/DASH manifests, expanded HLS variants, or paired Video+Audio)
   * and Audio-only streams. Unpaired Video-only and probe-rejected items are strictly dropped.
   */
  fun buildCleanSniffedList(rawItems: List<RawCandidate>): List<SniffedMediaUrl> {
    val valid =
      rawItems.filter { item ->
        !MediaUrlClassifier.isTinyJunkMediaUrl(item.url) && (item.probe?.isValid != false)
      }
    val audioItems = valid.filter { it.kind == SniffedTrackKind.AUDIO_ONLY }
    val videoOnlyItems = valid.filter { it.kind == SniffedTrackKind.VIDEO_ONLY }
    val progressiveItems = valid.filter { it.kind == SniffedTrackKind.PROGRESSIVE }

    val multiVideoHosts =
      setOf("v.redd.it", "cdninstagram.com", "fbcdn.net", "twimg.com", "tiktokcdn", "vimeocdn")

    fun findBestAudio(video: RawCandidate): RawCandidate? {
      if (!video.assetId.isNullOrBlank()) {
        audioItems.lastOrNull { it.assetId == video.assetId }?.let { return it }
      }
      if (!video.groupKey.isNullOrBlank()) {
        audioItems.lastOrNull { it.groupKey == video.groupKey }?.let { return it }
      }
      val videoHost = runCatching { Uri.parse(video.url).host?.lowercase() }.getOrNull().orEmpty()
      val isMultiVideoFeedCdn = multiVideoHosts.any { videoHost.contains(it) }
      // On multi-video CDNs (Reddit/Instagram/X/Vimeo/TikTok) multiple posts share the exact same
      // feed pageUrl and CDN host — NEVER cross-pair video A with video B's audio track!
      if (isMultiVideoFeedCdn) return null
      audioItems.lastOrNull { it.pageUrl.isNotBlank() && it.pageUrl == video.pageUrl }?.let { return it }
      if (videoHost.isNotBlank()) {
        audioItems.lastOrNull { runCatching { Uri.parse(it.url).host?.lowercase() }.getOrNull() == videoHost }?.let {
          return it
        }
      }
      return null
    }

    // Collect variant URLs already expanded from master playlists so standalone sub-playlist
    // requests never show up as duplicate or silent Video-only entries.
    val ownedVariantUrls = HashSet<String>()
    valid.forEach { item ->
      item.probe?.hlsVariants?.forEach { v ->
        ownedVariantUrls.add(MediaUrlClassifier.streamDedupeKey(v.url))
      }
    }

    val playable = ArrayList<SniffedMediaUrl>()

    // 1. Progressive MP4/WEBM/MKV + DASH/HLS manifests (with HLS master variant expansion)
    progressiveItems.forEach { item ->
      val variants = item.probe?.hlsVariants.orEmpty()
      if (variants.isNotEmpty()) {
        variants.filter { it.hasAudio }.forEach { v ->
          playable +=
            SniffedMediaUrl(
              url = v.url,
              label = v.label,
              pageUrl = item.pageUrl,
              headers = item.headers,
              kind = SniffedTrackKind.PROGRESSIVE,
              pairedAudioUrl = v.audioUrl,
              assetId = item.assetId,
              isH264 = v.codecs.contains("avc1", true),
              qualityScore = v.height,
              downloadTitle = item.titleHint.ifBlank { "video" },
              isManifest = true,
              masterUrl = v.masterUrl,
            )
        }
      } else if (MediaUrlClassifier.streamDedupeKey(item.url) !in ownedVariantUrls) {
        val baseLabel = buildSniffedLabel(item.url, item.titleHint)
        val sizeText = item.probe?.contentLength?.let(::formatBytes).orEmpty()
        val labelWithSize =
          if (sizeText.isNotBlank() && !baseLabel.contains(sizeText)) "$baseLabel · $sizeText" else baseLabel
        val displayLabel =
          if (item.isManifest && !labelWithSize.contains("(V+A)")) {
            labelWithSize.replaceFirst("HLS", "HLS (V+A)").replaceFirst("DASH", "DASH (V+A)")
          } else {
            labelWithSize
          }
        playable +=
          SniffedMediaUrl(
            url = item.url,
            label = displayLabel,
            pageUrl = item.pageUrl,
            headers = item.headers,
            kind = SniffedTrackKind.PROGRESSIVE,
            assetId = item.assetId,
            isH264 = item.isH264,
            qualityScore = item.qualityScore,
            downloadTitle = item.titleHint.ifBlank { "video" },
            isManifest = item.isManifest,
            masterUrl = if (item.isManifest) (item.probe?.resolvedMasterUrl ?: item.url) else null,
          )
      }
    }

    // 2. Video-only streams (either promoted via discovered sibling master playlist, OR paired
    //    with a strictly matching Audio stream from the same video ID / groupKey).
    videoOnlyItems.forEach { video ->
      val variants = video.probe?.hlsVariants.orEmpty()
      if (variants.isNotEmpty()) {
        variants.filter { it.hasAudio }.forEach { v ->
          playable +=
            SniffedMediaUrl(
              url = v.url,
              label = v.label,
              pageUrl = video.pageUrl,
              headers = video.headers,
              kind = SniffedTrackKind.PROGRESSIVE,
              pairedAudioUrl = v.audioUrl,
              assetId = video.assetId,
              isH264 = v.codecs.contains("avc1", true),
              qualityScore = v.height,
              downloadTitle = video.titleHint.ifBlank { "video" },
              isManifest = true,
              masterUrl = v.masterUrl,
            )
        }
        return@forEach
      }
      if (MediaUrlClassifier.streamDedupeKey(video.url) in ownedVariantUrls) return@forEach
      val audio = findBestAudio(video) ?: return@forEach
      val isBothManifest = video.isManifest || audio.isManifest
      val resText = if (video.qualityScore > 0) "${video.qualityScore}p" else ""
      val totalBytes =
        (video.probe?.contentLength?.takeIf { it > 0L } ?: 0L) +
          (audio.probe?.contentLength?.takeIf { it > 0L } ?: 0L)
      val sizeText = formatBytes(totalBytes)
      val prefix = if (isBothManifest) "HLS (V+A)" else "MP4 (V+A)"
      val label =
        listOfNotNull(
          prefix,
          resText.takeIf { it.isNotBlank() },
          if (video.isH264) "AVC" else null,
          sizeText.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
      val masterCandidate = video.probe?.resolvedMasterUrl
      playable +=
        SniffedMediaUrl(
          url = video.url,
          label = label,
          pageUrl = video.pageUrl,
          headers = video.headers,
          kind = if (isBothManifest) SniffedTrackKind.PROGRESSIVE else SniffedTrackKind.VIDEO_ONLY,
          pairedAudioUrl = audio.url,
          assetId = video.assetId,
          isH264 = video.isH264,
          qualityScore = video.qualityScore,
          downloadTitle = video.titleHint.ifBlank { "video" },
          isManifest = isBothManifest,
          masterUrl = masterCandidate,
        )
    }

    // Sort playable V+A: highest quality first, direct MP4 over manifest, H.264 preferred.
    val sortedPlayable =
      playable
        .sortedWith(
          compareByDescending<SniffedMediaUrl> { it.qualityScore }
            .thenBy { it.isManifest }
            .thenByDescending { it.isH264 },
        )
        .distinctBy { it.masterUrl?.let { m -> "m:${MediaUrlClassifier.streamDedupeKey(m)}:${it.qualityScore}" } ?: MediaUrlClassifier.streamDedupeKey(it.url) }
        .distinctBy { MediaUrlClassifier.streamDedupeKey(it.url) }

    // 3. Audio-only streams
    val sortedAudio =
      audioItems
        .sortedByDescending { it.probe?.contentLength ?: 0L }
        .distinctBy { MediaUrlClassifier.streamDedupeKey(it.url) }
        .map { item ->
          val baseLabel = buildSniffedLabel(item.url, item.titleHint)
          val sizeText = item.probe?.contentLength?.let(::formatBytes).orEmpty()
          val label =
            if (sizeText.isNotBlank() && !baseLabel.contains(sizeText)) "$baseLabel · $sizeText" else baseLabel
          SniffedMediaUrl(
            url = item.url,
            label = label,
            pageUrl = item.pageUrl,
            headers = item.headers,
            kind = SniffedTrackKind.AUDIO_ONLY,
            assetId = item.assetId,
            isH264 = false,
            qualityScore = 0,
            downloadTitle = item.titleHint.ifBlank { "audio" },
            isManifest = item.isManifest,
          )
        }

    return (sortedPlayable + sortedAudio)
      .distinctBy { MediaUrlClassifier.streamDedupeKey(it.url) }
      .take(40)
  }
}
