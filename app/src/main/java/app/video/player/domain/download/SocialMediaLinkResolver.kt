/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.net.Uri
import android.util.Log
import app.video.player.preferences.DownloadPreferences
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class ResolvedStreamQuality(
  val label: String,
  val streamUrl: String,
  val audioUrl: String? = null,
  val height: Int = 0,
  val ext: String = "mp4",
  val isAudioOnly: Boolean = false,
)

data class ResolvedSocialMedia(
  val streamUrl: String,
  val title: String,
  val platform: String,
  val headers: Map<String, String> = emptyMap(),
  val suggestedFileName: String,
  val viaApi: Boolean = false,
  val audioUrl: String? = null,
  val alternateVideoUrls: List<String> = emptyList(),
  val qualities: List<ResolvedStreamQuality> = emptyList(),
)

/**
 * Resolves public video links from Pinterest, Instagram, Facebook, TikTok, X/Twitter, Reddit,
 * and generic OpenGraph pages into direct playable/downloadable media URLs.
 *
 * Resolution order:
 * 1. Optional user-configured Cobalt-compatible extractor API ([DownloadPreferences.socialExtractorApiUrl]).
 * 2. Built-in lightweight pure-Kotlin public page metadata/JSON extractor (zero extra APK bloat).
 *
 * Does not bypass login gates, private posts, or anti-bot challenges.
 */
class SocialMediaLinkResolver(
  okHttpClient: OkHttpClient,
  private val downloadPreferences: DownloadPreferences,
  private val pluginClient: app.video.player.domain.plugin.MediaExtractorPluginClient? = null,
) {
  private val client =
    okHttpClient.newBuilder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(20, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

  private val json = Json { ignoreUnknownKeys = true; isLenient = true }

  fun detectPlatform(url: String): String? {
    val host = runCatching { Uri.parse(url).host?.lowercase().orEmpty() }.getOrDefault("")
    return when {
      host.contains("pinterest.") || host == "pin.it" || host.endsWith(".pin.it") -> "Pinterest"
      host.contains("instagram.") || host == "instagr.am" -> "Instagram"
      host.contains("facebook.") || host == "fb.watch" || host == "fb.com" || host.endsWith(".fb.com") -> "Facebook"
      host.contains("tiktok.") -> "TikTok"
      host == "x.com" || host.endsWith(".x.com") || host.contains("twitter.") -> "X"
      host.contains("reddit.") || host == "v.redd.it" -> "Reddit"
      host.contains("threads.net") || host.contains("threads.com") -> "Threads"
      host.contains("vimeo.") -> "Vimeo"
      host.contains("dailymotion.") || host == "dai.ly" -> "Dailymotion"
      host.contains("linkedin.") -> "LinkedIn"
      host == "bsky.app" || host.endsWith(".bsky.app") -> "Bluesky"
      host.contains("twitch.tv") -> "Twitch"
      else -> null
    }
  }

  fun isSocialLink(url: String): Boolean = detectPlatform(url) != null

  suspend fun resolve(rawUrl: String): Result<ResolvedSocialMedia> =
    withContext(Dispatchers.IO) {
      val trimmed = rawUrl.trim()
      if (trimmed.isBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Empty URL"))
      }
      val platform = detectPlatform(trimmed) ?: "Web"

      // 1. Try optional Cobalt-compatible API first when configured by the user.
      val apiBase = downloadPreferences.socialExtractorApiUrl.get().trim().trimEnd('/')
      if (apiBase.startsWith("http://", ignoreCase = true) || apiBase.startsWith("https://", ignoreCase = true)) {
        val apiResult = resolveViaCobaltApi(apiBase, trimmed, platform)
        if (apiResult.isSuccess) {
          return@withContext apiResult
        }
        Log.w(TAG, "Cobalt API fallback to plugin/built-in resolver: ${apiResult.exceptionOrNull()?.message}")
      }

      // 2. Try optional companion Media Extractor Plugin APK (yt-dlp + FFmpeg, signature-verified).
      if (pluginClient != null &&
        downloadPreferences.mediaExtractorPluginEnabled.get() &&
        pluginClient.status.value !is app.video.player.domain.plugin.PluginStatus.Unresponsive &&
        pluginClient.findInstalledPackage() != null
      ) {
        val pluginResult = pluginClient.resolve(trimmed)
        if (pluginResult.isSuccess) {
          val media = pluginResult.getOrThrow()
          val extHint = media.ext.trim().lowercase().removePrefix(".")
          val fileNameSource =
            if (extHint.isNotBlank() && extHint != "m3u8" && extHint != "mpd") {
              "file.$extHint"
            } else {
              media.streamUrl
            }
          return@withContext Result.success(
            ResolvedSocialMedia(
              streamUrl = media.streamUrl,
              title = media.title,
              platform = platform,
              headers = media.headers,
              suggestedFileName = buildSafeFileName(media.title, fileNameSource),
              viaApi = true,
              audioUrl = media.audioUrl,
              qualities =
                media.qualities.map { q ->
                  ResolvedStreamQuality(
                    label = q.label,
                    streamUrl = q.streamUrl,
                    audioUrl = q.audioUrl,
                    height = q.height,
                    ext = q.ext,
                    isAudioOnly = q.isAudioOnly,
                  )
                },
            ),
          )
        }
        Log.w(TAG, "Plugin fallback to built-in resolver: ${pluginResult.exceptionOrNull()?.message}")
      }

      // 3. Lightweight pure-Kotlin public page extractor.
      val builtIn =
        runCatching {
          when (platform) {
            "Pinterest" -> resolvePinterest(trimmed)
            "Instagram" -> resolveInstagram(trimmed)
            "Facebook" -> resolveFacebook(trimmed)
            "X" -> resolveX(trimmed)
            else -> resolveGenericOpenGraph(trimmed, platform)
          }
        }.getOrElse { err ->
          Log.w(TAG, "Built-in $platform resolve failed: ${err.message}")
          null
        }

      if (builtIn != null) {
        return@withContext Result.success(builtIn)
      }

      val hint =
        if (apiBase.isBlank()) {
          "Could not extract a public $platform video. It may be private/login-protected — try the in-app Browser icon or add a Cobalt API URL in Settings → Advanced."
        } else {
          "Could not extract a public $platform video from this link or your configured API."
        }
      Result.failure(IOException(hint))
    }

  private fun resolveViaCobaltApi(
    apiBase: String,
    targetUrl: String,
    platform: String,
  ): Result<ResolvedSocialMedia> =
    runCatching {
      val payload =
        buildJsonObject {
          put("url", targetUrl)
          put("videoQuality", "720")
        }.toString()
      val request =
        Request.Builder()
          .url(apiBase)
          .header("Accept", "application/json")
          .header("Content-Type", "application/json")
          .header("User-Agent", DESKTOP_USER_AGENT)
          .post(payload.toRequestBody(JSON_MEDIA_TYPE))
          .build()
      client.newCall(request).execute().use { response ->
        val body = response.body.string()
        if (!response.isSuccessful || body.isBlank()) {
          throw IOException("API HTTP ${response.code}")
        }
        val root = json.parseToJsonElement(body).jsonObject
        val status = root["status"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
        val mediaUrl =
          when (status) {
            "tunnel", "redirect", "stream" -> root["url"]?.jsonPrimitive?.contentOrNull
            "picker" -> {
              val items = root["picker"]?.jsonArray.orEmpty()
              val videoItem =
                items.firstOrNull {
                  val t = (it as? JsonObject)?.get("type")?.jsonPrimitive?.contentOrNull
                  t == "video"
                } ?: items.firstOrNull()
              (videoItem as? JsonObject)?.get("url")?.jsonPrimitive?.contentOrNull
            }
            "error" -> {
              val code =
                (root["error"] as? JsonObject)?.get("code")?.jsonPrimitive?.contentOrNull
                  ?: root["text"]?.jsonPrimitive?.contentOrNull
                  ?: "API error"
              throw IOException(code)
            }
            else -> root["url"]?.jsonPrimitive?.contentOrNull
          }
        if (mediaUrl.isNullOrBlank() || !mediaUrl.startsWith("http", ignoreCase = true)) {
          throw IOException("No playable URL returned")
        }
        val apiFileName = root["filename"]?.jsonPrimitive?.contentOrNull
        val cleanTitle =
          apiFileName
            ?.substringBeforeLast('.')
            ?.replace('_', ' ')
            ?.takeIf { it.isNotBlank() }
            ?: "$platform video"
        ResolvedSocialMedia(
          streamUrl = mediaUrl,
          title = cleanTitle,
          platform = platform,
          headers = mapOf("User-Agent" to DESKTOP_USER_AGENT),
          suggestedFileName = buildSafeFileName(apiFileName ?: cleanTitle, mediaUrl),
          viaApi = true,
        )
      }
    }

  private fun resolvePinterest(url: String): ResolvedSocialMedia? {
    val (finalUrl, html) = fetchHtml(url, DESKTOP_USER_AGENT) ?: return null
    val rawCandidates = ArrayList<String>()
    PINTEREST_V720_REGEX.findAll(html).forEach { rawCandidates.add(unescapeUrl(it.groupValues[1])) }
    PINTEREST_MP4_REGEX.findAll(html).forEach { rawCandidates.add(unescapeUrl(it.groupValues[0])) }
    extractJsonLdVideoUrl(html)?.let { rawCandidates.add(it) }
    extractMetaContent(html, "og:video:secure_url")?.let { rawCandidates.add(it) }
    extractMetaContent(html, "og:video")?.let { rawCandidates.add(it) }

    val picked = pickBestVideoUrl(rawCandidates) ?: return null
    val title = extractTitle(html, "Pinterest video")
    return ResolvedSocialMedia(
      streamUrl = picked,
      title = title,
      platform = "Pinterest",
      headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Referer" to finalUrl),
      suggestedFileName = buildSafeFileName(title, picked),
    )
  }

  private fun resolveInstagram(url: String): ResolvedSocialMedia? {
    val normalized = url.substringBefore('?').trimEnd('/')
    val embedUrl =
      if (normalized.contains("/reel/") || normalized.contains("/p/") || normalized.contains("/tv/")) {
        "$normalized/embed/captioned/"
      } else {
        null
      }
    if (embedUrl != null) {
      fetchHtml(embedUrl, DESKTOP_USER_AGENT)?.let { (_, html) ->
        extractInstagramFromHtml(html)?.let { return it }
      }
      fetchHtml(embedUrl, MOBILE_USER_AGENT)?.let { (_, html) ->
        extractInstagramFromHtml(html)?.let { return it }
      }
    }
    fetchHtml(url, MOBILE_USER_AGENT)?.let { (_, html) ->
      extractInstagramFromHtml(html)?.let { return it }
    }
    return null
  }

  private fun resolveX(url: String): ResolvedSocialMedia? {
    val tweetId = TWEET_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
    if (!tweetId.isNullOrBlank()) {
      resolveXViaSyndication(tweetId)?.let { return it }
      resolveXViaJsonBridge("https://api.vxtwitter.com/Twitter/status/$tweetId")?.let { return it }
      resolveXViaJsonBridge("https://api.fxtwitter.com/status/$tweetId")?.let { return it }
    }
    return resolveGenericOpenGraph(url, "X")
  }

  private fun resolveXViaSyndication(tweetId: String): ResolvedSocialMedia? =
    runCatching {
      val req =
        Request.Builder()
          .url("https://cdn.syndication.twimg.com/tweet-result?id=$tweetId&lang=en&token=a")
          .header("User-Agent", DESKTOP_USER_AGENT)
          .header("Accept", "application/json")
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val body = resp.body.string()
        if (body.isBlank()) return@use null
        val root = json.parseToJsonElement(body).jsonObject
        val text = root["text"]?.jsonPrimitive?.contentOrNull?.replace(Regex("""https?://\S+"""), "")?.trim()
        val variants = mutableListOf<Pair<Long, String>>()
        root["mediaDetails"]?.jsonArray?.forEach { elem ->
          val mediaObj = elem.jsonObject
          mediaObj["video_info"]?.jsonObject?.get("variants")?.jsonArray?.forEach { v ->
            val vo = v.jsonObject
            val ct = vo["content_type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val vUrl = vo["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val bitrate = vo["bitrate"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            if (ct.contains("mp4", ignoreCase = true) && vUrl.startsWith("http", ignoreCase = true)) {
              variants += bitrate to vUrl
            }
          }
        }
        root["video"]?.jsonObject?.get("variants")?.jsonArray?.forEach { v ->
          val vo = v.jsonObject
          val type = vo["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
          val src = vo["src"]?.jsonPrimitive?.contentOrNull ?: vo["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
          if (type.contains("mp4", ignoreCase = true) && src.startsWith("http", ignoreCase = true)) {
            variants += 0L to src
          }
        }
        val bestUrl = variants.maxByOrNull { it.first }?.second ?: return@use null
        val title = text?.take(72)?.ifBlank { null } ?: "X video $tweetId"
        ResolvedSocialMedia(
          streamUrl = bestUrl,
          title = title,
          platform = "X",
          headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Referer" to "https://x.com/"),
          suggestedFileName = buildSafeFileName(title, bestUrl),
        )
      }
    }.getOrNull()

  private fun resolveXViaJsonBridge(endpoint: String): ResolvedSocialMedia? =
    runCatching {
      val req =
        Request.Builder()
          .url(endpoint)
          .header("User-Agent", DESKTOP_USER_AGENT)
          .header("Accept", "application/json")
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val body = resp.body.string()
        if (body.isBlank()) return@use null
        val root = json.parseToJsonElement(body).jsonObject
        val candidates = mutableListOf<String>()
        root["media_extended"]?.jsonArray?.forEach { elem ->
          val obj = elem.jsonObject
          val type = obj["type"]?.jsonPrimitive?.contentOrNull?.lowercase().orEmpty()
          val url = obj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
          if ((type == "video" || type == "gif") && url.startsWith("http", ignoreCase = true)) {
            candidates += url
          }
        }
        root["tweet"]?.jsonObject?.get("media")?.jsonObject?.get("videos")?.jsonArray?.forEach { elem ->
          elem.jsonObject["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http", true) }?.let {
            candidates += it
          }
        }
        val bestUrl = pickBestVideoUrl(candidates) ?: return@use null
        val rawTitle =
          root["text"]?.jsonPrimitive?.contentOrNull
            ?: root["tweet"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
            ?: "X video"
        val title = rawTitle.replace(Regex("""https?://\S+"""), "").trim().take(72).ifBlank { "X video" }
        ResolvedSocialMedia(
          streamUrl = bestUrl,
          title = title,
          platform = "X",
          headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Referer" to "https://x.com/"),
          suggestedFileName = buildSafeFileName(title, bestUrl),
        )
      }
    }.getOrNull()

  private fun extractInstagramFromHtml(html: String): ResolvedSocialMedia? {
    val candidates = ArrayList<String>()
    INSTAGRAM_VIDEO_URL_REGEX.findAll(html).forEach { candidates.add(unescapeUrl(it.groupValues[1])) }
    INSTAGRAM_VIDEO_VERSION_URL_REGEX.findAll(html).forEach { candidates.add(unescapeUrl(it.groupValues[1])) }
    extractMetaContent(html, "og:video:secure_url")?.let { candidates.add(it) }
    extractMetaContent(html, "og:video")?.let { candidates.add(it) }
    extractJsonLdVideoUrl(html)?.let { candidates.add(it) }

    val (dashVideos, dashAudios) = extractDashTracks(html)
    val allVideoCandidates = candidates + dashVideos
    val progressive = pickProgressiveVideoUrl(allVideoCandidates)
    val title = extractTitle(html, "Instagram video")
    val headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Referer" to "https://www.instagram.com/")

    if (progressive != null) {
      return ResolvedSocialMedia(
        streamUrl = progressive,
        title = title,
        platform = "Instagram",
        headers = headers,
        suggestedFileName = buildSafeFileName(title, progressive),
      )
    }

    // Separate DASH video + audio tracks: return both so Stream (`audio-add`) and Download (mux) have sound!
    val validVideos = filterValidVideoUrls(allVideoCandidates)
    val fetchedDash =
      if (dashAudios.isEmpty()) {
        tryFetchDashManifestTracks(allVideoCandidates, headers)
      } else {
        null
      }
    val combinedVideos = (validVideos + fetchedDash?.first.orEmpty()).distinct()
    val validAudio =
      dashAudios.firstOrNull { isAudioOnlyUrl(it) }
        ?: fetchedDash?.second?.firstOrNull()
        ?: candidates.firstOrNull { isAudioOnlyUrl(it) }
    val primaryVideo = combinedVideos.firstOrNull { !MediaUrlClassifier.isManifestUrl(it) } ?: combinedVideos.firstOrNull() ?: return null
    return ResolvedSocialMedia(
      streamUrl = primaryVideo,
      title = title,
      platform = "Instagram",
      headers = headers,
      suggestedFileName = buildSafeFileName(title, primaryVideo),
      audioUrl = validAudio?.let(::stripByteRange),
      alternateVideoUrls = combinedVideos.drop(1).take(4),
    )
  }

  private fun resolveFacebook(url: String): ResolvedSocialMedia? {
    val (finalUrl, html) = fetchHtml(url, DESKTOP_USER_AGENT) ?: return null
    val candidates = ArrayList<String>()
    FACEBOOK_FIELD_REGEX.findAll(html).forEach { candidates.add(unescapeUrl(it.groupValues[1])) }
    extractMetaContent(html, "og:video:secure_url")?.let { candidates.add(it) }
    extractMetaContent(html, "og:video")?.let { candidates.add(it) }
    extractJsonLdVideoUrl(html)?.let { candidates.add(it) }

    val (dashVideos, dashAudios) = extractDashTracks(html, finalUrl)
    val allVideoCandidates = candidates + dashVideos
    val title = extractTitle(html, "Facebook video")
    val headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Referer" to finalUrl)
    val progressive = pickProgressiveVideoUrl(allVideoCandidates)
    if (progressive != null) {
      return ResolvedSocialMedia(
        streamUrl = progressive,
        title = title,
        platform = "Facebook",
        headers = headers,
        suggestedFileName = buildSafeFileName(title, progressive),
      )
    }
    val validVideos = filterValidVideoUrls(allVideoCandidates)
    val fetchedDash =
      if (dashAudios.isEmpty()) {
        tryFetchDashManifestTracks(allVideoCandidates, headers)
      } else {
        null
      }
    val combinedVideos = (validVideos + fetchedDash?.first.orEmpty()).distinct()
    val validAudio = dashAudios.firstOrNull() ?: fetchedDash?.second?.firstOrNull()
    val primaryVideo = combinedVideos.firstOrNull { !MediaUrlClassifier.isManifestUrl(it) } ?: combinedVideos.firstOrNull() ?: return null
    return ResolvedSocialMedia(
      streamUrl = primaryVideo,
      title = title,
      platform = "Facebook",
      headers = headers,
      suggestedFileName = buildSafeFileName(title, primaryVideo),
      audioUrl = validAudio?.let(::stripByteRange),
      alternateVideoUrls = combinedVideos.drop(1).take(4),
    )
  }

  private fun resolveGenericOpenGraph(url: String, platform: String): ResolvedSocialMedia? {
    val (finalUrl, html) = fetchHtml(url, DESKTOP_USER_AGENT) ?: return null
    val candidates = ArrayList<String>()
    val audioCandidates = ArrayList<String>()
    extractMetaContent(html, "og:video:secure_url")?.let { candidates.add(it) }
    extractMetaContent(html, "og:video")?.let { candidates.add(it) }
    extractMetaContent(html, "twitter:player:stream")?.let { candidates.add(it) }
    extractJsonLdVideoUrl(html)?.let { candidates.add(it) }
    GENERIC_MEDIA_FIELD_REGEX.findAll(html).forEach { match ->
      val field = match.groupValues[1].lowercase()
      val found = unescapeUrl(match.groupValues[2])
      if (field == "audio_url") audioCandidates += found else candidates += found
    }
    GENERIC_MP4_TAG_REGEX.findAll(html).forEach { candidates.add(unescapeUrl(it.groupValues[1])) }

    val (dashVideos, dashAudios) = extractDashTracks(html, finalUrl)
    val allVideoCandidates = (candidates + dashVideos).distinct()
    val allAudioCandidates = (audioCandidates + dashAudios).distinct()
    val title = extractTitle(html, "$platform video")
    val headers = mapOf("User-Agent" to DESKTOP_USER_AGENT, "Referer" to finalUrl)

    val progressive = pickProgressiveVideoUrl(allVideoCandidates)
    if (progressive != null && !MediaUrlClassifier.isManifestUrl(progressive)) {
      return ResolvedSocialMedia(
        streamUrl = progressive,
        title = title,
        platform = platform,
        headers = headers,
        suggestedFileName = buildSafeFileName(title, progressive),
      )
    }

    val validVideos = filterValidVideoUrls(allVideoCandidates)
    val fetchedDash =
      if (allAudioCandidates.isEmpty()) {
        tryFetchDashManifestTracks(allVideoCandidates, headers)
      } else {
        null
      }
    val combinedVideos = (validVideos + fetchedDash?.first.orEmpty()).distinct()
    val bestAudio =
      allAudioCandidates.firstOrNull { isAudioOnlyUrl(it) }
        ?: fetchedDash?.second?.firstOrNull()
        ?: allVideoCandidates.firstOrNull { isAudioOnlyUrl(it) }

    val picked =
      combinedVideos.firstOrNull { !MediaUrlClassifier.isManifestUrl(it) && it.contains(".mp4", ignoreCase = true) }
        ?: combinedVideos.firstOrNull { !MediaUrlClassifier.isManifestUrl(it) }
        ?: progressive
        ?: pickBestVideoUrl(combinedVideos)
        ?: return null

    val isPaired = bestAudio != null && !MediaUrlClassifier.isManifestUrl(picked)
    return ResolvedSocialMedia(
      streamUrl = picked,
      title = title,
      platform = platform,
      headers = headers,
      suggestedFileName = buildSafeFileName(title, picked),
      audioUrl = if (isPaired) stripByteRange(bestAudio) else null,
      alternateVideoUrls = combinedVideos.filter { it != picked && !MediaUrlClassifier.isManifestUrl(it) }.take(4),
    )
  }

  private fun tryFetchDashManifestTracks(
    candidates: List<String>,
    headers: Map<String, String>,
  ): Pair<List<String>, List<String>>? {
    val mpdUrl =
      candidates.firstOrNull {
        it.startsWith("http", ignoreCase = true) && it.contains(".mpd", ignoreCase = true)
      } ?: return null
    return runCatching {
      val reqBuilder = Request.Builder().url(mpdUrl)
      headers.forEach { (k, v) -> reqBuilder.header(k, v) }
      client.newCall(reqBuilder.build()).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        val contentLength = resp.body.contentLength()
        if (contentLength > 262_144L) return@use null
        val xml = resp.body.string().take(262_144)
        if (!xml.contains("<BaseURL", ignoreCase = true)) return@use null
        val parsed = MediaUrlClassifier.parseDashManifestTracks(xml, resp.request.url.toString())
        if (parsed.first.isEmpty() && parsed.second.isEmpty()) null else parsed
      }
    }.getOrNull()
  }

  private fun fetchHtml(url: String, userAgent: String): Pair<String, String>? {
    val request =
      Request.Builder()
        .url(url)
        .header("User-Agent", userAgent)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        .header("Accept-Language", "en-US,en;q=0.9")
        .build()
    return runCatching {
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return@use null
        val contentType = response.header("Content-Type").orEmpty().lowercase()
        if (contentType.startsWith("video/") || contentType.contains("mpegurl")) {
          val directUrl = response.request.url.toString()
          return@use directUrl to """<meta property="og:video" content="$directUrl">"""
        }
        val body = response.body.string()
        if (body.isBlank()) null else response.request.url.toString() to body
      }
    }.getOrNull()
  }

  private fun decodeEfgJson(rawUrl: String): String =
    MediaUrlClassifier.decodeEfgJson(rawUrl).lowercase()

  private fun isAudioOnlyUrl(rawUrl: String): Boolean =
    MediaUrlClassifier.isAudioOnlyUrl(rawUrl)

  private fun isDashVideoOnlyUrl(rawUrl: String): Boolean =
    MediaUrlClassifier.isVideoOnlyUrl(rawUrl)

  private fun extractDashTracks(
    html: String,
    baseUrl: String? = null,
  ): Pair<List<String>, List<String>> =
    MediaUrlClassifier.parseDashManifestTracks(html, baseUrl)

  private fun filterValidVideoUrls(candidates: List<String>): List<String> =
    candidates
      .map { stripByteRange(it.trim()) }
      .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
      .filterNot { it.endsWith(".jpg", true) || it.endsWith(".jpeg", true) || it.endsWith(".png", true) || it.endsWith(".webp", true) }
      .filterNot { isAudioOnlyUrl(it) }
      .distinct()

  private fun pickProgressiveVideoUrl(candidates: List<String>): String? {
    val valid = filterValidVideoUrls(candidates)
    return valid.firstOrNull { decodeEfgJson(it).contains("progressive") }
      ?: valid.firstOrNull { it.contains(".mp4", ignoreCase = true) && !isDashVideoOnlyUrl(it) }
  }

  private fun pickBestVideoUrl(candidates: List<String>): String? {
    val valid = filterValidVideoUrls(candidates)
    // Prefer progressive combined (video+audio) MP4 URLs over DASH video-only streams.
    return pickProgressiveVideoUrl(valid)
      ?: valid.firstOrNull { it.contains(".mp4", ignoreCase = true) }
      ?: valid.firstOrNull { !it.contains("embed", ignoreCase = true) && !it.endsWith(".html", true) }
  }

  private fun stripByteRange(rawUrl: String): String =
    MediaUrlClassifier.stripByteRangeParams(rawUrl)

  private fun extractJsonLdVideoUrl(html: String): String? =
    JSON_LD_CONTENT_URL_REGEX.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeUrl)

  private fun extractMetaContent(html: String, property: String): String? {
    val regex =
      Regex(
        """<meta[^>]+(?:property|name)=["']${Regex.escape(property)}["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE,
      )
    regex.find(html)?.groupValues?.getOrNull(1)?.let { return unescapeUrl(it) }
    val reversed =
      Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${Regex.escape(property)}["']""",
        RegexOption.IGNORE_CASE,
      )
    return reversed.find(html)?.groupValues?.getOrNull(1)?.let(::unescapeUrl)
  }

  private fun extractTitle(html: String, fallback: String): String {
    val raw =
      extractMetaContent(html, "og:title")
        ?: TITLE_TAG_REGEX.find(html)?.groupValues?.getOrNull(1)
        ?: fallback
    return unescapeHtml(raw)
      .replace(Regex("""\s+"""), " ")
      .trim()
      .take(96)
      .ifBlank { fallback }
  }

  private fun unescapeUrl(raw: String): String =
    unescapeHtml(
      raw
        .replace("\\/", "/")
        .replace("\\u0026", "&")
        .replace("\\u0025", "%")
        .replace("\\u003d", "=")
        .replace("\\u003D", "=")
        .replace("\\u003f", "?")
        .replace("\\u003F", "?"),
    )

  private fun unescapeHtml(raw: String): String =
    raw
      .replace("&amp;", "&")
      .replace("&quot;", "\"")
      .replace("&#39;", "'")
      .replace("&#x27;", "'")
      .replace("&lt;", "<")
      .replace("&gt;", ">")

  companion object {
    private const val TAG = "SocialMediaLinkResolver"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private const val DESKTOP_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
    private const val MOBILE_USER_AGENT =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val PINTEREST_V720_REGEX =
      Regex(""""V_(?:EXP7|720P|1080P|HD)"\s*:\s*\{[^}]*"url"\s*:\s*"(https?:[^"]+?\.mp4[^"]*)"""", RegexOption.IGNORE_CASE)
    private val PINTEREST_MP4_REGEX =
      Regex("""https?:(?:\\/|/)+v1\.pinimg\.com(?:\\/|/)+videos(?:\\/|/)+[^"'\s<>]+\.mp4""", RegexOption.IGNORE_CASE)
    private val INSTAGRAM_VIDEO_URL_REGEX =
      Regex(""""video_url"\s*:\s*"(https?:[^"]+)"""", RegexOption.IGNORE_CASE)
    private val INSTAGRAM_VIDEO_VERSION_URL_REGEX =
      Regex(""""video_versions"\s*:\s*\[[^\]]*?"url"\s*:\s*"(https?:[^"]+)"""", RegexOption.IGNORE_CASE)
    private val FACEBOOK_FIELD_REGEX =
      Regex(
        """"(?:browser_native_hd_url|playable_url_quality_hd|hd_src_no_ratelimit|hd_src|browser_native_sd_url|playable_url|sd_src_no_ratelimit|sd_src)"\s*:\s*"(https?:[^"]+)"""",
        RegexOption.IGNORE_CASE,
      )
    private val GENERIC_MEDIA_FIELD_REGEX =
      Regex(
        """"(fallback_url|hls_url|dash_url|manifest_url|audio_url|video_url|playable_url_quality_hd|playable_url|hd_src_no_ratelimit|hd_src|sd_src_no_ratelimit|sd_src)"\s*:\s*"(https?:[^"]+)"""",
        RegexOption.IGNORE_CASE,
      )
    private val JSON_LD_CONTENT_URL_REGEX =
      Regex(""""contentUrl"\s*:\s*"(https?:[^"]+?(?:\.mp4|\.m3u8|\.mpd)[^"]*)"""", RegexOption.IGNORE_CASE)
    private val GENERIC_MP4_TAG_REGEX =
      Regex("""<(?:video|source)[^>]+src=["'](https?://[^"']+?(?:\.mp4|\.m3u8|\.mpd)[^"']*)["']""", RegexOption.IGNORE_CASE)
    private val TITLE_TAG_REGEX = Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
    private val TWEET_ID_REGEX = Regex("""/status/(\d+)""")

    fun buildSafeFileName(title: String, url: String): String {
      val ext =
        when {
          url.contains(".webm", ignoreCase = true) -> "webm"
          url.contains(".mkv", ignoreCase = true) -> "mkv"
          url.contains(".m4a", ignoreCase = true) -> "m4a"
          url.contains(".mp3", ignoreCase = true) -> "mp3"
          else -> "mp4"
        }
      val base = DownloadLocations.sanitizeName(title.substringBeforeLast('.')).take(72).ifBlank { "video" }
      return if (base.endsWith(".$ext", ignoreCase = true)) base else "$base.$ext"
    }
  }
}
