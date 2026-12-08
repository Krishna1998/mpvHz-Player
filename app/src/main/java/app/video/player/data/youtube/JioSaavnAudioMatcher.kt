/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.data.youtube

import android.text.Html
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.CookieJar
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

data class JioSaavnMatchedStream(
  val title: String,
  val artist: String,
  val durationSeconds: Int,
  val streamUrl: String,
  val bitrateBps: Int,
)

/**
 * Matches YouTube Music track metadata against JioSaavn's catalog and decrypts
 * the 320 kbps AAC (`.mp4`) stream URL when an accurate match is found.
 */
class JioSaavnAudioMatcher(
  okHttpClient: OkHttpClient,
) {
  companion object {
    private const val TAG = "JioSaavnAudioMatcher"
    private const val DES_KEY = "38346591"
    private val DES_KEY_SPEC = SecretKeySpec(DES_KEY.toByteArray(Charsets.UTF_8), "DES")
    private const val CACHE_TTL_MS = 30L * 60L * 1000L
    private const val MAX_CACHE_ENTRIES = 128
    private const val USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"

    private val BRACKET_NOISE_REGEX =
      Regex(
        """[\(\[\{][^\)\]\}]*(official|video|audio|lyric|lyrics|visualizer|hd|4k|remaster|remastered|full\s*song|full\s*video|music\s*video|mv|explicit|clean)[^\)\]\}]*[\)\]\}]""",
        RegexOption.IGNORE_CASE,
      )
    private val FEAT_REGEX = Regex("""\b(feat\.?|ft\.?|featuring)\b.*$""", RegexOption.IGNORE_CASE)
    private val PIPE_SUFFIX_REGEX = Regex("""\s*\|\s*.*$""")
    private val NON_ALNUM_REGEX = Regex("""[^\p{L}\p{N}\s]+""")
    private val MULTISPACE_REGEX = Regex("""\s+""")
    private val QUALITY_SUFFIX_REGEX = Regex("""_(\d+)\.mp4(\?.*)?$""", RegexOption.IGNORE_CASE)

    private val QUALIFIER_TOKENS =
      listOf(
        "remix",
        "lofi",
        "lo-fi",
        "slowed",
        "reverb",
        "mashup",
        "instrumental",
        "karaoke",
        "8d",
        "ringtone",
        "sped up",
        "unplugged",
        "acoustic",
        "live",
      )
  }

  private data class CachedEntry(
    val match: JioSaavnMatchedStream?,
    val timestampMs: Long,
  )

  private data class Candidate(
    val title: String,
    val artist: String,
    val durationSeconds: Int,
    val encryptedUrl: String,
    val has320kbps: Boolean,
    val score: Double,
  )

  private val client =
    okHttpClient
      .newBuilder()
      .cookieJar(CookieJar.NO_COOKIES)
      .connectTimeout(7, TimeUnit.SECONDS)
      .readTimeout(9, TimeUnit.SECONDS)
      .callTimeout(10, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

  private val json = Json { ignoreUnknownKeys = true }
  private val cache = ConcurrentHashMap<String, CachedEntry>()

  suspend fun findBestMatch(
    videoId: String?,
    title: String,
    artist: String,
    durationSeconds: Int,
  ): JioSaavnMatchedStream? =
    withContext(Dispatchers.IO) {
      val cleanTitle = cleanTitle(title)
      if (cleanTitle.length < 2) return@withContext null
      val cleanArtist = cleanArtist(artist)
      val cacheKey =
        videoId?.takeIf { it.isNotBlank() }
          ?: "${cleanTitle.lowercase(Locale.US)}|${cleanArtist.lowercase(Locale.US)}|$durationSeconds"

      val now = System.currentTimeMillis()
      cache[cacheKey]?.let { cached ->
        if (now - cached.timestampMs <= CACHE_TTL_MS) {
          return@withContext cached.match
        }
      }

      val match =
        runCatching {
          resolveMatchInternal(cleanTitle, cleanArtist, durationSeconds)
        }.onFailure { err ->
          Log.w(TAG, "JioSaavn lookup failed for '$cleanTitle': ${err.message}")
        }.getOrNull()

      if (cache.size >= MAX_CACHE_ENTRIES) {
        cache.entries.removeIf { now - it.value.timestampMs > CACHE_TTL_MS }
        if (cache.size >= MAX_CACHE_ENTRIES) {
          val oldestKey = cache.entries.minByOrNull { it.value.timestampMs }?.key
          if (oldestKey != null) cache.remove(oldestKey)
        }
      }
      cache[cacheKey] = CachedEntry(match = match, timestampMs = now)
      match
    }

  private fun resolveMatchInternal(
    cleanTitle: String,
    cleanArtist: String,
    durationSeconds: Int,
  ): JioSaavnMatchedStream? {
    val primaryQuery =
      if (cleanArtist.isNotBlank() && !cleanTitle.contains(cleanArtist, ignoreCase = true)) {
        "$cleanTitle $cleanArtist"
      } else {
        cleanTitle
      }
    var candidates = fetchCandidates(primaryQuery, cleanTitle, cleanArtist, durationSeconds)
    if (candidates.isEmpty() && cleanArtist.isNotBlank()) {
      candidates = fetchCandidates(cleanTitle, cleanTitle, cleanArtist, durationSeconds)
    }
    if (candidates.isEmpty()) return null

    for (candidate in candidates.take(3)) {
      val decrypted = decryptMediaUrl(candidate.encryptedUrl) ?: continue
      val resolved = resolveReachableStreamUrl(decrypted, candidate.has320kbps) ?: continue
      Log.d(
        TAG,
        "Matched '$cleanTitle' -> '${candidate.title}' (${candidate.artist}, ${resolved.second / 1000} kbps, score=${"%.2f".format(Locale.US, candidate.score)})",
      )
      return JioSaavnMatchedStream(
        title = candidate.title,
        artist = candidate.artist,
        durationSeconds = candidate.durationSeconds,
        streamUrl = resolved.first,
        bitrateBps = resolved.second,
      )
    }
    return null
  }

  private fun fetchCandidates(
    query: String,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Int,
  ): List<Candidate> {
    val url =
      "https://www.jiosaavn.com/api.php"
        .toHttpUrl()
        .newBuilder()
        .addQueryParameter("__call", "search.getResults")
        .addQueryParameter("_format", "json")
        .addQueryParameter("_marker", "0")
        .addQueryParameter("api_version", "4")
        .addQueryParameter("ctx", "web6dot0")
        .addQueryParameter("n", "8")
        .addQueryParameter("p", "1")
        .addQueryParameter("q", query)
        .build()

    val request =
      Request
        .Builder()
        .url(url)
        .header("User-Agent", USER_AGENT)
        .header("Accept", "application/json, text/plain, */*")
        .header("Referer", "https://www.jiosaavn.com/")
        .build()

    val body =
      client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) return emptyList()
        response.body.string()
      }
    if (body.isBlank()) return emptyList()

    val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
    val results = root["results"]?.jsonArray ?: return emptyList()
    return results.mapNotNull { element ->
      val obj = element as? JsonObject ?: return@mapNotNull null
      scoreCandidate(obj, targetTitle, targetArtist, targetDurationSec)
    }.sortedByDescending { it.score }
  }

  private fun scoreCandidate(
    obj: JsonObject,
    targetTitle: String,
    targetArtist: String,
    targetDurationSec: Int,
  ): Candidate? {
    val moreInfo = obj["more_info"] as? JsonObject
    val rawTitle =
      decodeHtml(
        obj["title"]?.jsonPrimitive?.contentOrNull
          ?: obj["song"]?.jsonPrimitive?.contentOrNull
          ?: "",
      )
    val encryptedUrl =
      moreInfo?.get("encrypted_media_url")?.jsonPrimitive?.contentOrNull
        ?: obj["encrypted_media_url"]?.jsonPrimitive?.contentOrNull
        ?: ""
    if (rawTitle.isBlank() || encryptedUrl.isBlank()) return null

    val candidateDuration =
      moreInfo?.get("duration")?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        ?: moreInfo?.get("duration")?.jsonPrimitive?.intOrNull
        ?: obj["duration"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
        ?: obj["duration"]?.jsonPrimitive?.intOrNull
        ?: 0

    if (targetDurationSec > 0 && candidateDuration > 0 && abs(targetDurationSec - candidateDuration) > 15) {
      return null
    }

    val targetNorm = normalizeForCompare(targetTitle)
    val candNorm = normalizeForCompare(cleanTitle(rawTitle))
    if (targetNorm.isBlank() || candNorm.isBlank()) return null

    // Reject remix/lofi/live/instrumental mismatches unless requested in the YouTube title
    val lowerTargetRaw = targetTitle.lowercase(Locale.US)
    val lowerCandRaw = rawTitle.lowercase(Locale.US)
    for (qualifier in QUALIFIER_TOKENS) {
      val candHas = lowerCandRaw.contains(qualifier)
      val targetHas = lowerTargetRaw.contains(qualifier)
      if (candHas && !targetHas) {
        return null
      }
    }

    val titleScore = tokenSimilarity(targetNorm, candNorm)
    if (titleScore < 0.55) return null

    val artistText = extractArtistText(obj, moreInfo)
    val artistNorm = normalizeForCompare(artistText)
    val targetArtistNorm = normalizeForCompare(targetArtist)
    val artistScore =
      if (targetArtistNorm.isNotBlank() && artistNorm.isNotBlank()) {
        val targetTokens = targetArtistNorm.split(' ').filter { it.length >= 2 }.toSet()
        val artistTokens = artistNorm.split(' ').filter { it.length >= 2 }.toSet()
        val overlap = targetTokens.intersect(artistTokens).size
        when {
          artistNorm.contains(targetArtistNorm) || targetArtistNorm.contains(artistNorm) -> 1.0
          targetTokens.isNotEmpty() && overlap > 0 -> overlap.toDouble() / targetTokens.size.toDouble()
          else -> 0.0
        }
      } else {
        0.5
      }

    // Require either strong title match + duration match, or some artist overlap when artist is known
    if (targetArtistNorm.isNotBlank() && artistScore == 0.0 && titleScore < 0.88) {
      return null
    }

    val durationBonus =
      if (targetDurationSec > 0 && candidateDuration > 0) {
        val diff = abs(targetDurationSec - candidateDuration)
        when {
          diff <= 2 -> 0.25
          diff <= 5 -> 0.15
          diff <= 10 -> 0.05
          else -> -0.10
        }
      } else {
        0.0
      }

    val has320 =
      moreInfo?.get("320kbps")?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true) == true ||
        moreInfo?.get("320kbps")?.jsonPrimitive?.booleanOrNull == true ||
        obj["320kbps"]?.jsonPrimitive?.contentOrNull?.equals("true", ignoreCase = true) == true ||
        obj["320kbps"]?.jsonPrimitive?.booleanOrNull == true

    val totalScore = (titleScore * 0.65) + (artistScore * 0.35) + durationBonus + if (has320) 0.1 else 0.0
    if (totalScore < 0.62) return null

    return Candidate(
      title = rawTitle,
      artist = artistText.ifBlank { targetArtist },
      durationSeconds = candidateDuration,
      encryptedUrl = encryptedUrl,
      has320kbps = has320,
      score = totalScore,
    )
  }

  private fun extractArtistText(
    obj: JsonObject,
    moreInfo: JsonObject?,
  ): String {
    val artistMap = moreInfo?.get("artistMap") as? JsonObject
    val primaryArtists = artistMap?.get("primary_artists") as? JsonArray
    val mappedNames =
      primaryArtists
        ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
        ?.map(::decodeHtml)
        ?.filter { it.isNotBlank() }
        .orEmpty()
    if (mappedNames.isNotEmpty()) {
      return mappedNames.joinToString(", ")
    }
    val rawPrimary =
      obj["primary_artists"]?.jsonPrimitive?.contentOrNull
        ?: moreInfo?.get("music")?.jsonPrimitive?.contentOrNull
        ?: obj["subtitle"]?.jsonPrimitive?.contentOrNull
        ?: ""
    return decodeHtml(rawPrimary)
  }

  private fun decryptMediaUrl(encryptedBase64: String): String? =
    runCatching {
      val cipher = Cipher.getInstance("DES/ECB/PKCS5Padding")
      cipher.init(Cipher.DECRYPT_MODE, DES_KEY_SPEC)
      val decoded = Base64.decode(encryptedBase64.trim(), Base64.DEFAULT)
      val plain = String(cipher.doFinal(decoded), Charsets.UTF_8).trim()
      when {
        plain.startsWith("http://") -> "https://" + plain.removePrefix("http://")
        plain.startsWith("https://") -> plain
        else -> null
      }
    }.getOrNull()

  private fun resolveReachableStreamUrl(
    decryptedUrl: String,
    has320kbps: Boolean,
  ): Pair<String, Int>? {
    val candidates = buildList {
      if (has320kbps || QUALITY_SUFFIX_REGEX.containsMatchIn(decryptedUrl)) {
        val url320 = QUALITY_SUFFIX_REGEX.replace(decryptedUrl, "_320.mp4$2")
        add(url320 to 320_000)
      }
      val url160 = QUALITY_SUFFIX_REGEX.replace(decryptedUrl, "_160.mp4$2")
      if (url160 != decryptedUrl) {
        add(url160 to 160_000)
      }
      add(decryptedUrl to 96_000)
    }.distinctBy { it.first }

    for ((candidateUrl, bitrate) in candidates) {
      if (probeStreamUrl(candidateUrl)) {
        return candidateUrl to bitrate
      }
    }
    return null
  }

  private fun probeStreamUrl(url: String): Boolean =
    runCatching {
      val request =
        Request
          .Builder()
          .url(url)
          .header("User-Agent", USER_AGENT)
          .header("Range", "bytes=0-1023")
          .build()
      client.newCall(request).execute().use { response ->
        response.code == 200 || response.code == 206
      }
    }.getOrDefault(false)

  private fun cleanTitle(raw: String): String {
    var s = decodeHtml(raw).trim()
    s = PIPE_SUFFIX_REGEX.replace(s, "")
    s = BRACKET_NOISE_REGEX.replace(s, "")
    s = FEAT_REGEX.replace(s, "")
    return MULTISPACE_REGEX.replace(s, " ").trim(' ', '-', '–', '—')
  }

  private fun cleanArtist(raw: String): String {
    val decoded = decodeHtml(raw).trim()
    if (decoded.equals("YouTube", ignoreCase = true) ||
      decoded.equals("Various Artists", ignoreCase = true)
    ) {
      return ""
    }
    return decoded
      .replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "")
      .replace(Regex("""\bVEVO\b""", RegexOption.IGNORE_CASE), "")
      .replace(Regex("""\bOfficial\b""", RegexOption.IGNORE_CASE), "")
      .trim()
  }

  private fun normalizeForCompare(input: String): String {
    val stripped = NON_ALNUM_REGEX.replace(input.lowercase(Locale.US), " ")
    return MULTISPACE_REGEX.replace(stripped, " ").trim()
  }

  private fun tokenSimilarity(
    a: String,
    b: String,
  ): Double {
    if (a == b) return 1.0
    if (a.contains(b) || b.contains(a)) return 0.92
    val tokensA = a.split(' ').filter { it.isNotBlank() }.toSet()
    val tokensB = b.split(' ').filter { it.isNotBlank() }.toSet()
    if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
    val intersection = tokensA.intersect(tokensB).size.toDouble()
    val union = tokensA.union(tokensB).size.toDouble()
    return intersection / union
  }

  private fun decodeHtml(text: String): String =
    if (text.contains('&')) {
      Html.fromHtml(text, Html.FROM_HTML_MODE_LEGACY).toString()
    } else {
      text
    }
}
