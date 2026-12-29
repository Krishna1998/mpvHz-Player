/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.net.Uri
import android.util.Base64
import java.net.URI
import org.json.JSONObject

enum class MediaTrackKind {
  PROGRESSIVE,
  VIDEO_ONLY,
  AUDIO_ONLY,
}

data class ClassifiedMediaUrl(
  val kind: MediaTrackKind,
  val assetId: String?,
  val vencodeTag: String?,
  val isH264: Boolean,
  val qualityScore: Int,
  val resolutionLabel: String?,
  val isManifest: Boolean,
  val groupKey: String?,
)

data class HlsVariant(
  val url: String,
  val width: Int,
  val height: Int,
  val bandwidth: Long,
) {
  val resolutionLabel: String?
    get() = height.takeIf { it in 144..4320 }?.let { "${it}p" }
}

/**
 * Site-agnostic media URL classifier, MPEG-DASH manifest parser, and HLS master playlist parser
 * shared by the built-in WebView sniffer and the link resolver so split audio/video streams and
 * exact video resolutions (1080p/720p/480p/360p/240p) are detected universally across websites.
 */
object MediaUrlClassifier {
  private val SKIPPED_EXTENSIONS =
    setOf(
      ".jpg", ".jpeg", ".png", ".webp", ".gif", ".bmp", ".ico", ".svg",
      ".css", ".js", ".mjs", ".map", ".json", ".woff", ".woff2", ".ttf", ".otf",
      ".vtt", ".srt", ".ass", ".ssa", ".txt", ".html", ".htm", ".php",
      ".ts", ".m4s", ".cmfv", ".cmfa", ".fmp4",
    )

  private val DIRECT_VIDEO_EXTENSIONS =
    setOf(".mp4", ".m4v", ".mkv", ".webm", ".mov")

  private val DIRECT_AUDIO_EXTENSIONS =
    setOf(".m4a", ".aac", ".opus", ".weba", ".mp3", ".ogg")

  private val customExtensionsRef = java.util.concurrent.atomic.AtomicReference<Set<String>>(emptySet())
  private val customMimeTypesRef = java.util.concurrent.atomic.AtomicReference<Set<String>>(emptySet())

  fun updateCustomTypes(extensionsRaw: String, mimeTypesRaw: String) {
    val exts =
      extensionsRaw
        .split(',', ';', ' ', '\n')
        .map { it.trim().lowercase().removePrefix(".") }
        .filter { it.isNotBlank() && it.length <= 12 }
        .map { ".$it" }
        .toSet()
    val mimes =
      mimeTypesRaw
        .split(',', ';', '\n')
        .map { it.trim().lowercase().substringBefore(';') }
        .filter { it.isNotBlank() && it.contains('/') }
        .toSet()
    customExtensionsRef.set(exts)
    customMimeTypesRef.set(mimes)
  }

  fun matchesCustomMime(mime: String, url: String): Boolean {
    val cleanMime = mime.lowercase().substringBefore(';').trim()
    val mimes = customMimeTypesRef.get()
    if (cleanMime.isNotBlank() && mimes.any { cleanMime == it || (it.endsWith("/*") && cleanMime.startsWith(it.dropLast(1))) }) {
      return true
    }
    val exts = customExtensionsRef.get()
    if (exts.isNotEmpty()) {
      val path = runCatching { Uri.parse(url).path?.lowercase().orEmpty() }.getOrDefault("")
      if (exts.any { path.endsWith(it) }) return true
    }
    return false
  }

  private val MANIFEST_EXTENSIONS =
    setOf(".m3u8", ".mpd")

  private val VIDEO_ONLY_ITAGS =
    setOf(
      "133", "134", "135", "136", "137", "160", "242", "243", "244", "247", "248",
      "271", "278", "298", "299", "302", "303", "308", "313", "394", "395", "396",
      "397", "398", "399", "400", "401",
    )

  private val AUDIO_ONLY_ITAGS =
    setOf("139", "140", "141", "249", "250", "251")

  private val VIDEO_CODEC_HINT_REGEX =
    Regex("""(?:avc\d|vp0?9|vp8|av01|hvc\d|hev\d|h\.?264|h\.?265)""", RegexOption.IGNORE_CASE)

  private val AUDIO_CODEC_HINT_REGEX =
    Regex("""(?:mp4a|heaac|aac|opus|vorbis|flac|mp3)""", RegexOption.IGNORE_CASE)

  private val RESOLUTION_REGEX =
    Regex("""(?:^|[_\-./=])(\d{3,4})p(?=$|[_\-./&?k])""", RegexOption.IGNORE_CASE)

  private val DIMENSIONS_RESOLUTION_REGEX =
    Regex("""(?:^|[_\-./=])(\d{3,4})x(\d{3,4})(?=$|[_\-./&?])""", RegexOption.IGNORE_CASE)

  private val PARAM_RESOLUTION_REGEX =
    Regex("""(?:quality|res|resolution|height|q)=(\d{3,4})(?:&|$)""", RegexOption.IGNORE_CASE)

  private val BARE_RESOLUTION_REGEX =
    Regex("""(?:^|[_\-/])(2160|1440|1080|720|540|480|360|240)(?:[_\-./]|$)""")

  private val DASH_RESOLUTION_REGEX =
    Regex("""dash[_\-](2160|1440|1080|720|540|480|360|240|144)(?:\D|$)""", RegexOption.IGNORE_CASE)

  private val DOT_RESOLUTION_REGEX =
    Regex("""\.(2160|1440|1080|720|540|480|360|240)\.""")

  private val ADAPTATION_SET_REGEX =
    Regex("""<AdaptationSet\b([^>]*)>([\s\S]*?)</AdaptationSet>""", RegexOption.IGNORE_CASE)

  private val BASE_URL_REGEX =
    Regex("""<BaseURL[^>]*>\s*([^<\s]+)\s*</BaseURL>""", RegexOption.IGNORE_CASE)

  private val REPRESENTATION_ATTR_REGEX =
    Regex("""mimeType=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

  fun isManifestUrl(rawUrl: String): Boolean {
    val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull()
    val pathLower = parsed?.path?.lowercase() ?: rawUrl.substringBefore('?').lowercase()
    if (MANIFEST_EXTENSIONS.any { pathLower.endsWith(it) }) return true
    val decodedQuery = safeDecode(parsed?.encodedQuery.orEmpty()).lowercase()
    return decodedQuery.contains("mime=application/x-mpegurl") ||
      decodedQuery.contains("mime=application/vnd.apple.mpegurl") ||
      decodedQuery.contains("mime=application/dash+xml") ||
      pathLower.endsWith("/master.m3u8") ||
      pathLower.endsWith("/playlist.m3u8") ||
      pathLower.endsWith("/manifest.mpd")
  }

  fun isMediaAssetUrl(rawUrl: String): Boolean {
    val trimmed = rawUrl.trim()
    val lower = trimmed.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    val parsed = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return false
    val pathLower = parsed.path?.lowercase().orEmpty()
    if (SKIPPED_EXTENSIONS.any { pathLower.endsWith(it) }) return false
    if (MANIFEST_EXTENSIONS.any { pathLower.endsWith(it) }) return true
    if (DIRECT_VIDEO_EXTENSIONS.any { pathLower.endsWith(it) }) return true
    if (DIRECT_AUDIO_EXTENSIONS.any { pathLower.endsWith(it) }) return true
    if (customExtensionsRef.get().any { pathLower.endsWith(it) }) return true

    val decodedQuery = safeDecode(parsed.encodedQuery.orEmpty()).lowercase()
    val hostLower = parsed.host?.lowercase().orEmpty()
    if (decodedQuery.contains("mime=video") ||
      decodedQuery.contains("mime=audio") ||
      decodedQuery.contains("mime_type=video") ||
      decodedQuery.contains("mime_type=audio") ||
      decodedQuery.contains("mime=application/x-mpegurl") ||
      decodedQuery.contains("mime=application/dash+xml") ||
      pathLower.contains("videoplayback")
    ) {
      return true
    }
    if (pathLower.contains("/hls/") || pathLower.contains("/dash/")) {
      return pathLower.contains(".mp4") || pathLower.contains(".webm") ||
        pathLower.contains(".m3u8") || pathLower.contains(".mpd") ||
        pathLower.contains("dash_")
    }
    return (hostLower.contains("v.redd.it") && (pathLower.contains("dash_") || pathLower.contains("hls"))) ||
      (hostLower.contains("pinimg.com") && pathLower.contains("/videos/")) ||
      ((hostLower.contains("cdninstagram.com") || hostLower.contains("fbcdn.net") ||
        hostLower.contains("twimg.com") || hostLower.contains("tiktokcdn") ||
        hostLower.contains("vimeocdn")) && (pathLower.contains(".mp4") || pathLower.contains(".m4a")))
  }

  fun stripByteRangeParams(rawUrl: String): String {
    if (!rawUrl.contains("bytestart=", ignoreCase = true) &&
      !rawUrl.contains("byteend=", ignoreCase = true) &&
      !rawUrl.contains("range=", ignoreCase = true)
    ) {
      return rawUrl
    }
    return runCatching {
      val uri = Uri.parse(rawUrl)
      val builder = uri.buildUpon().clearQuery()
      for (key in uri.queryParameterNames) {
        val k = key.lowercase()
        if (k == "bytestart" || k == "byteend" || k == "range") continue
        for (value in uri.getQueryParameters(key)) {
          builder.appendQueryParameter(key, value)
        }
      }
      builder.build().toString()
    }.getOrDefault(rawUrl)
  }

  private val TINY_CHUNK_PATH_REGEX =
    Regex("""(?:^|[/_\-.])(?:init|blank|empty|spacer|pixel|dummy|stub|preroll|vast|vmap|storyboard|sprite|poster|thumb)(?:[/_\-.]|$)""", RegexOption.IGNORE_CASE)

  private val SEGMENT_CHUNK_PATH_REGEX =
    Regex("""(?:^|[/_\-.])(?:seg|segment|chunk|frag|fragment)[-_]?\d+(?:\.(?:mp4|m4s|ts|aac|webm))?(?:$|\?)""", RegexOption.IGNORE_CASE)

  /**
   * Filters out tiny placeholder/init MP4 segments (1-2 KB), ad/preview/storyboard clips,
   * and raw HLS/DASH media chunks that are not meaningful standalone downloads or streams.
   */
  fun isTinyJunkMediaUrl(rawUrl: String): Boolean {
    val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
    val pathLower = parsed.path?.lowercase().orEmpty()
    if (pathLower.endsWith(".m4s") || pathLower.endsWith(".ts")) return true
    if (!isManifestUrl(rawUrl) &&
      (TINY_CHUNK_PATH_REGEX.containsMatchIn(pathLower) || SEGMENT_CHUNK_PATH_REGEX.containsMatchIn(pathLower))
    ) {
      return true
    }
    val clen = parsed.getQueryParameter("clen")?.toLongOrNull()
    if (clen != null && clen > 0L) {
      val minBytes = if (isAudioOnlyUrl(rawUrl)) 10_240L else 102_400L
      if (clen < minBytes) return true
    }
    return false
  }

  private val VOLATILE_STREAM_PARAMS =
    setOf("bytestart", "byteend", "range", "rn", "rbuf", "alr", "ump", "sabr", "cver", "rqh", "txp")

  /**
   * Produces a stable deduplication key so repeated YouTube/DASH chunk requests (which only vary
   * by `range`, `rn`, `rbuf`, etc.) collapse into a single entry per actual stream/itag.
   */
  fun streamDedupeKey(rawUrl: String): String {
    val cleaned = stripByteRangeParams(rawUrl)
    return runCatching {
      val uri = Uri.parse(cleaned)
      val host = uri.host?.lowercase().orEmpty()
      val path = uri.path.orEmpty()
      val isVideoPlayback = path.contains("videoplayback", ignoreCase = true) || host.contains("googlevideo.com")
      if (!isVideoPlayback) return cleaned
      val builder = uri.buildUpon().clearQuery()
      val sortedKeys = uri.queryParameterNames.sorted()
      for (key in sortedKeys) {
        if (key.lowercase() in VOLATILE_STREAM_PARAMS) continue
        for (value in uri.getQueryParameters(key)) {
          builder.appendQueryParameter(key, value)
        }
      }
      builder.build().toString()
    }.getOrDefault(cleaned)
  }

  private val ITAG_LABELS: Map<String, String> =
    mapOf(
      "18" to "360p MP4 (V+A)",
      "22" to "720p MP4 (V+A)",
      "37" to "1080p MP4 (V+A)",
      "160" to "144p AVC · Video-only",
      "133" to "240p AVC · Video-only",
      "134" to "360p AVC · Video-only",
      "135" to "480p AVC · Video-only",
      "136" to "720p AVC · Video-only",
      "137" to "1080p AVC · Video-only",
      "298" to "720p60 AVC · Video-only",
      "299" to "1080p60 AVC · Video-only",
      "278" to "144p VP9 · Video-only",
      "242" to "240p VP9 · Video-only",
      "243" to "360p VP9 · Video-only",
      "244" to "480p VP9 · Video-only",
      "247" to "720p VP9 · Video-only",
      "248" to "1080p VP9 · Video-only",
      "302" to "720p60 VP9 · Video-only",
      "303" to "1080p60 VP9 · Video-only",
      "271" to "1440p VP9 · Video-only",
      "308" to "1440p60 VP9 · Video-only",
      "313" to "2160p VP9 · Video-only",
      "315" to "2160p60 VP9 · Video-only",
      "394" to "144p AV1 · Video-only",
      "395" to "240p AV1 · Video-only",
      "396" to "360p AV1 · Video-only",
      "397" to "480p AV1 · Video-only",
      "398" to "720p AV1 · Video-only",
      "399" to "1080p AV1 · Video-only",
      "400" to "1440p AV1 · Video-only",
      "401" to "2160p AV1 · Video-only",
      "139" to "Audio · AAC 48k",
      "140" to "Audio · AAC 128k",
      "141" to "Audio · AAC 256k",
      "249" to "Audio · Opus 50k",
      "250" to "Audio · Opus 70k",
      "251" to "Audio · Opus 160k",
    )

  /**
   * Builds a human-readable quality/codec/size descriptor for a sniffed media URL when query
   * params (`itag`, `mime`, `clen`) or resolution hints are available.
   */
  fun describeStream(rawUrl: String): String? {
    val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
    val itag = parsed.getQueryParameter("itag")
    val clenBytes = parsed.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }
    val sizeText =
      clenBytes?.let { bytes ->
        when {
          bytes >= 1_073_741_824L -> "%.2f GB".format(bytes / 1_073_741_824.0)
          bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
          bytes >= 1_024L -> "${bytes / 1_024L} KB"
          else -> "$bytes B"
        }
      }
    val itagDesc = itag?.let { ITAG_LABELS[it] }
    if (itagDesc != null) {
      return if (sizeText != null) "$itagDesc · $sizeText" else itagDesc
    }
    val meta = classify(rawUrl)
    val parts = mutableListOf<String>()
    val mime = safeDecode(parsed.getQueryParameter("mime").orEmpty()).lowercase()
    when {
      meta.kind == MediaTrackKind.AUDIO_ONLY -> parts.add("Audio")
      rawUrl.contains(".m3u8", true) -> parts.add("HLS")
      rawUrl.contains(".mpd", true) -> parts.add("DASH")
      mime.contains("webm") || rawUrl.contains(".webm", true) -> parts.add("WEBM")
      rawUrl.contains(".mkv", true) -> parts.add("MKV")
      else -> parts.add("MP4")
    }
    if (meta.qualityScore > 0 && meta.kind != MediaTrackKind.AUDIO_ONLY) {
      parts.add("${meta.qualityScore}p")
    }
    if (meta.kind == MediaTrackKind.VIDEO_ONLY) {
      parts.add("Video-only")
    }
    if (sizeText != null) parts.add(sizeText)
    return if (parts.size > 1 || itag != null) {
      if (itag != null && parts.none { it.contains("p") || it.contains("Audio") }) {
        parts.add("itag $itag")
      }
      parts.joinToString(" · ")
    } else {
      null
    }
  }

  fun decodeEfgJson(rawUrl: String): String {
    return runCatching {
      val efg = Uri.parse(rawUrl).getQueryParameter("efg") ?: return ""
      val padded =
        when (efg.length % 4) {
          2 -> "$efg=="
          3 -> "$efg="
          else -> efg
        }
      val bytes =
        runCatching { Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP) }
          .getOrElse { Base64.decode(padded, Base64.DEFAULT) }
      String(bytes, Charsets.UTF_8)
    }.getOrDefault("")
  }

  fun mediaGroupKey(rawUrl: String): String? {
    return runCatching {
      val uri = Uri.parse(rawUrl)
      val scheme = uri.scheme?.lowercase() ?: return null
      val host = uri.host?.lowercase() ?: return null
      val path = uri.path.orEmpty()
      val dir = path.substringBeforeLast('/', "")
      if (dir.isBlank() || dir == "/") return "$scheme://$host/"
      "$scheme://$host$dir/"
    }.getOrNull()
  }

  fun isAudioOnlyUrl(rawUrl: String): Boolean = classify(rawUrl).kind == MediaTrackKind.AUDIO_ONLY

  fun isVideoOnlyUrl(rawUrl: String): Boolean = classify(rawUrl).kind == MediaTrackKind.VIDEO_ONLY

  fun classify(rawUrl: String): ClassifiedMediaUrl {
    val parsed = runCatching { Uri.parse(rawUrl) }.getOrNull()
    val hostLower = parsed?.host?.lowercase().orEmpty()
    val pathLower = parsed?.path?.lowercase().orEmpty()
    val decodedQuery = safeDecode(parsed?.encodedQuery.orEmpty()).lowercase()
    val pathAndQuery = "$pathLower?$decodedQuery"
    val itag = parsed?.getQueryParameter("itag")
    val isManifest = isManifestUrl(rawUrl)

    var vencodeTag: String? = null
    var assetId: String? = null
    val efgRaw = decodeEfgJson(rawUrl)
    val efgLower = efgRaw.lowercase()
    if (efgRaw.isNotBlank()) {
      runCatching {
        val json = JSONObject(efgRaw)
        vencodeTag = json.optString("vencode_tag").takeIf { it.isNotBlank() }
        assetId = json.opt("xpv_asset_id")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
      }
    }
    val tagLower = vencodeTag?.lowercase().orEmpty()
    val hasVideoCodecHint = VIDEO_CODEC_HINT_REGEX.containsMatchIn(decodedQuery) || VIDEO_CODEC_HINT_REGEX.containsMatchIn(tagLower)
    val hasAudioCodecHint = AUDIO_CODEC_HINT_REGEX.containsMatchIn(decodedQuery) || AUDIO_CODEC_HINT_REGEX.containsMatchIn(tagLower)

    val isHlsAudioPlaylist =
      isManifest &&
        (pathLower.contains("hls_audio") ||
          pathLower.contains("dash_audio") ||
          pathLower.contains("_audio.") ||
          pathLower.contains("-audio.") ||
          pathLower.contains("/audio/"))

    val isHlsVideoVariantPlaylist =
      isManifest &&
        !isHlsAudioPlaylist &&
        Regex("""/hls_\d{3,4}(?:_[a-z0-9]+)?\.m3u8$""", RegexOption.IGNORE_CASE).containsMatchIn(pathLower)

    val isAudio =
      isHlsAudioPlaylist ||
        (!isManifest &&
          (
            DIRECT_AUDIO_EXTENSIONS.any { pathLower.endsWith(it) } ||
              itag in AUDIO_ONLY_ITAGS ||
              decodedQuery.contains("mime=audio") ||
              decodedQuery.contains("mime_type=audio") ||
              decodedQuery.contains("type=audio") ||
              pathAndQuery.contains("audio_only") ||
              pathAndQuery.contains("audioonly") ||
              pathAndQuery.contains("only_audio") ||
              pathAndQuery.contains("dash_audio") ||
              pathAndQuery.contains("dash_ln_heaac") ||
              pathAndQuery.contains("dash_heaac") ||
              pathLower.contains("/audio/") ||
              pathLower.contains("_audio.") ||
              pathLower.contains("-audio.") ||
              pathLower.contains(".audio.") ||
              pathLower.contains("heaac") ||
              (decodedQuery.contains("codecs=") && hasAudioCodecHint && !hasVideoCodecHint) ||
              efgLower.contains("heaac") ||
              efgLower.contains("_audio") ||
              efgLower.contains("\"audio") ||
              efgLower.contains("dash_ln_heaac") ||
              efgLower.contains("xpv_asset_type\":\"audio")
          ))

    val isMetaDashCdn = hostLower.contains("cdninstagram.com") || hostLower.contains("fbcdn.net")
    val isVideoOnly =
      isHlsVideoVariantPlaylist ||
        (!isManifest &&
          !isAudio &&
          (
            itag in VIDEO_ONLY_ITAGS ||
              decodedQuery.contains("bytestart=") ||
              decodedQuery.contains("byteend=") ||
              pathAndQuery.contains("video_only") ||
              pathAndQuery.contains("videoonly") ||
              (DASH_RESOLUTION_REGEX.containsMatchIn(pathLower) && !pathLower.contains("progressive")) ||
              (efgLower.contains("dash_") && !efgLower.contains("progressive")) ||
              (decodedQuery.contains("mime=video") && !hasAudioCodecHint && (pathLower.contains("videoplayback") || decodedQuery.contains("codecs="))) ||
              (isMetaDashCdn && tagLower.isNotBlank() && !tagLower.contains("progressive")) ||
              (isMetaDashCdn && tagLower.isBlank() && pathLower.contains("dash"))
          ))

    val kind =
      when {
        isAudio -> MediaTrackKind.AUDIO_ONLY
        isVideoOnly -> MediaTrackKind.VIDEO_ONLY
        isManifest -> MediaTrackKind.PROGRESSIVE
        else -> MediaTrackKind.PROGRESSIVE
      }

    val codecText = "$tagLower $pathLower $decodedQuery"
    val isH264 =
      tagLower.contains("h264") ||
        tagLower.contains("avc") ||
        tagLower.contains("baseline") ||
        tagLower.contains("main") ||
        tagLower.contains("high") ||
        tagLower.contains("progressive") ||
        (!codecText.contains("vp9") && !codecText.contains("vp09") && !codecText.contains("av1") && !codecText.contains("av01") && !codecText.contains("vp8"))

    val dimensionHeight =
      DIMENSIONS_RESOLUTION_REGEX.find(pathAndQuery)?.let { m ->
        val w = m.groupValues[1].toIntOrNull() ?: 0
        val h = m.groupValues[2].toIntOrNull() ?: 0
        minOf(w, h).takeIf { it in 144..2160 }
      }
    val qualityScore =
      RESOLUTION_REGEX.find(pathAndQuery)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 144..4320 }
        ?: PARAM_RESOLUTION_REGEX.find(decodedQuery)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 144..4320 }
        ?: DASH_RESOLUTION_REGEX.find(pathLower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: DOT_RESOLUTION_REGEX.find(pathLower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: BARE_RESOLUTION_REGEX.find(pathLower)?.groupValues?.getOrNull(1)?.toIntOrNull()
        ?: dimensionHeight
        ?: RESOLUTION_REGEX.find(tagLower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 144..4320 }
        ?: when {
          pathAndQuery.contains("2160") || pathLower.contains("_4k") || tagLower.contains("4k") || tagLower.contains("uhd") -> 2160
          pathAndQuery.contains("1440") || pathLower.contains("_2k") || tagLower.contains("2k") -> 1440
          tagLower.contains("fhd") || pathLower.contains("_fhd") -> 1080
          tagLower.contains("hd") || pathLower.contains("_hd.") -> 720
          tagLower.contains("sd") || pathLower.contains("_sd.") -> 480
          else -> 0
        }

    return ClassifiedMediaUrl(
      kind = kind,
      assetId = assetId,
      vencodeTag = vencodeTag,
      isH264 = isH264,
      qualityScore = qualityScore,
      resolutionLabel = if (qualityScore > 0) "${qualityScore}p" else null,
      isManifest = isManifest,
      groupKey = mediaGroupKey(rawUrl),
    )
  }

  /**
   * Parses W3C MPEG-DASH XML (either standalone `.mpd` or embedded inside HTML) into
   * `(videoUrls, audioUrls)`, resolving relative `<BaseURL>` entries against [manifestUrl].
   */
  fun parseDashManifestTracks(
    xml: String,
    manifestUrl: String? = null,
  ): Pair<List<String>, List<String>> {
    val videos = ArrayList<String>()
    val audios = ArrayList<String>()
    val seen = HashSet<String>()

    fun record(rawBase: String, forceAudio: Boolean?, forceVideo: Boolean?) {
      val unescaped =
        rawBase.trim()
          .replace("\\/", "/")
          .replace("\\u0026", "&")
          .replace("&amp;", "&")
      val resolved = resolveUrl(unescaped, manifestUrl) ?: return
      if (!resolved.startsWith("http://", ignoreCase = true) && !resolved.startsWith("https://", ignoreCase = true)) return
      val clean = stripByteRangeParams(resolved)
      if (!seen.add(clean)) return
      when {
        forceAudio == true -> audios += clean
        forceVideo == true -> videos += clean
        isAudioOnlyUrl(clean) -> audios += clean
        else -> videos += clean
      }
    }

    var matchedAdaptationSet = false
    ADAPTATION_SET_REGEX.findAll(xml).forEach { match ->
      matchedAdaptationSet = true
      val attrs = match.groupValues[1].lowercase()
      val body = match.groupValues[2]
      val bodyMime = REPRESENTATION_ATTR_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
      val isAudioSet =
        attrs.contains("contenttype=\"audio\"") ||
          attrs.contains("contenttype='audio'") ||
          attrs.contains("mimetype=\"audio/") ||
          attrs.contains("mimetype='audio/") ||
          bodyMime.startsWith("audio/") ||
          body.contains("<AudioChannelConfiguration", ignoreCase = true)
      val isVideoSet =
        !isAudioSet &&
          (
            attrs.contains("contenttype=\"video\"") ||
              attrs.contains("contenttype='video'") ||
              attrs.contains("mimetype=\"video/") ||
              attrs.contains("mimetype='video/") ||
              bodyMime.startsWith("video/")
          )
      BASE_URL_REGEX.findAll(body).forEach { baseMatch ->
        record(
          rawBase = baseMatch.groupValues[1],
          forceAudio = if (isAudioSet) true else null,
          forceVideo = if (isVideoSet) true else null,
        )
      }
    }

    if (!matchedAdaptationSet || (videos.isEmpty() && audios.isEmpty())) {
      BASE_URL_REGEX.findAll(xml).forEach { baseMatch ->
        record(rawBase = baseMatch.groupValues[1], forceAudio = null, forceVideo = null)
      }
    }

    return videos.distinct() to audios.distinct()
  }

  /**
   * Parses an HLS master playlist (`.m3u8`) into real quality variants (`1080p`, `720p`, `480p`,
   * `360p`, `240p`) by reading `#EXT-X-STREAM-INF` `RESOLUTION` and `BANDWIDTH` tags and resolving
   * relative variant URLs against [masterUrl].
   */
  fun parseHlsMasterVariants(
    m3u8Text: String,
    masterUrl: String,
  ): List<HlsVariant> {
    if (!m3u8Text.contains("#EXT-X-STREAM-INF", ignoreCase = true)) return emptyList()
    val resAttrRe = Regex("""RESOLUTION=(\d+)x(\d+)""", RegexOption.IGNORE_CASE)
    val bwAttrRe = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
    val raw = ArrayList<HlsVariant>()
    val lines = m3u8Text.lineSequence().map { it.trim() }.toList()
    var i = 0
    while (i < lines.size) {
      val line = lines[i]
      if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
        val resMatch = resAttrRe.find(line)
        val w = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val h = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
        val resolvedHeight =
          when {
            w > 0 && h > 0 -> minOf(w, h)
            h > 0 -> h
            else -> 0
          }
        val bw = bwAttrRe.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
        var nextIdx = i + 1
        while (nextIdx < lines.size && (lines[nextIdx].isEmpty() || lines[nextIdx].startsWith("#"))) {
          nextIdx++
        }
        if (nextIdx < lines.size) {
          val resolvedUrl = resolveUrl(lines[nextIdx], masterUrl)
          if (!resolvedUrl.isNullOrBlank() &&
            (resolvedUrl.startsWith("http://", true) || resolvedUrl.startsWith("https://", true))
          ) {
            raw += HlsVariant(url = resolvedUrl, width = w, height = resolvedHeight, bandwidth = bw)
          }
        }
        i = nextIdx
      }
      i++
    }
    return raw
      .sortedWith(compareByDescending<HlsVariant> { it.height }.thenByDescending { it.bandwidth })
      .distinctBy { if (it.height > 0) "h:${it.height}" else "u:${it.url}" }
  }

  private fun resolveUrl(raw: String, baseUrl: String?): String? {
    if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
      return raw
    }
    if (baseUrl.isNullOrBlank()) return null
    return runCatching { URI(baseUrl).resolve(raw).toString() }.getOrNull()
  }

  private fun safeDecode(raw: String): String =
    if (raw.isEmpty() || !raw.contains('%')) raw else runCatching { Uri.decode(raw) }.getOrDefault(raw)
}
