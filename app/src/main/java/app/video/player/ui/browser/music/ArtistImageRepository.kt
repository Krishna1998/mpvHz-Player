/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.LruCache
import app.video.player.network.awaitResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object ArtistImageRepository {
  private const val PREFS_NAME = "artist_image_url_cache"
  private const val PREF_KEY_VERSION = "__cache_version__"
  private const val CACHE_VERSION = 2
  private const val DEEZER_EMPTY_HASH = "d41d8cd98f00b204e9800998ecf8427e"
  private const val FAILURE_RETRY_MS = 60_000L
  private const val MAX_DISK_ENTRIES = 600
  private const val WIKIPEDIA_USER_AGENT = "HorizonPlayer/1.0 (Android; Music Library)"

  private val cache = LruCache<String, String>(400)
  private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()
  private val failedAt = ConcurrentHashMap<String, Long>()

  @Volatile private var prefs: SharedPreferences? = null
  @Volatile private var diskLoaded = false

  fun init(context: Context) {
    if (diskLoaded) return
    synchronized(this) {
      if (diskLoaded) return
      val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs = sp
      // Clear stale v1 entries that may have stored Deezer's blank placeholder redirect URL
      if (sp.getInt(PREF_KEY_VERSION, 1) < CACHE_VERSION) {
        sp.edit().clear().putInt(PREF_KEY_VERSION, CACHE_VERSION).apply()
      }
      synchronized(cache) {
        sp.all.forEach { (k, v) ->
          if (k != PREF_KEY_VERSION && v is String && v.isNotBlank() && !v.contains(DEEZER_EMPTY_HASH)) {
            cache.put(k, v)
          }
        }
      }
      diskLoaded = true
    }
  }

  fun getCachedUrl(artistName: String): String? {
    if (artistName.isBlank() || artistName.equals("Unknown Artist", ignoreCase = true)) return null
    val key = artistName.trim().lowercase()
    return synchronized(cache) { cache.get(key) }
  }

  suspend fun getArtistImageUrl(client: OkHttpClient, artistName: String): String? {
    if (artistName.isBlank() || artistName.equals("Unknown Artist", ignoreCase = true)) return null
    val key = artistName.trim().lowercase()

    synchronized(cache) { cache.get(key) }?.let { return it }
    val failedAtMs = failedAt[key]
    if (failedAtMs != null) {
      if (SystemClock.elapsedRealtime() - failedAtMs < FAILURE_RETRY_MS) return null
      failedAt.remove(key, failedAtMs)
    }

    val candidate =
      loaderScope.async(start = CoroutineStart.LAZY) {
        fetchArtistImageUrl(client, artistName, key)
      }
    val operation =
      inFlight.putIfAbsent(key, candidate)?.also {
        candidate.cancel()
      } ?: candidate.also { owned ->
        owned.invokeOnCompletion { inFlight.remove(key, owned) }
        owned.start()
      }
    return operation.await()
  }

  private fun saveToCache(key: String, imageUrl: String) {
    synchronized(cache) { cache.put(key, imageUrl) }
    failedAt.remove(key)
    val sp = prefs ?: return
    if (sp.all.size < MAX_DISK_ENTRIES) {
      sp.edit().putString(key, imageUrl).apply()
    }
  }

  private suspend fun fetchArtistImageUrl(
    client: OkHttpClient,
    artistName: String,
    key: String,
  ): String? =
    try {
      val trimmed = artistName.trim()
      val primaryArtist = trimmed
        .split(Regex("""\s*(?:,|&|/|\bfeat\.?\b|\bft\.?\b|\bx\b)\s*""", RegexOption.IGNORE_CASE), limit = 2)
        .firstOrNull()
        ?.trim()
        .orEmpty()
      val candidates = buildList {
        add(trimmed)
        if (primaryArtist.isNotBlank() && !primaryArtist.equals(trimmed, ignoreCase = true)) {
          add(primaryArtist)
        }
      }

      var resolvedUrl: String? = null
      for (query in candidates) {
        // Prefer JioSaavn first (real portraits for regional/Indian artists),
        // then Deezer (skipping its blank empty-MD5 placeholder redirects), then Wikipedia.
        resolvedUrl =
          fetchFromJioSaavn(client, query)
            ?: fetchFromDeezer(client, query)
            ?: fetchFromWikipedia(client, query)
        if (!resolvedUrl.isNullOrBlank()) break
      }

      if (resolvedUrl.isNullOrBlank()) {
        failedAt[key] = SystemClock.elapsedRealtime()
        null
      } else {
        saveToCache(key, resolvedUrl)
        resolvedUrl
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      failedAt[key] = SystemClock.elapsedRealtime()
      null
    }

  private suspend fun fetchFromDeezer(client: OkHttpClient, query: String): String? =
    runCatching {
      val encoded = URLEncoder.encode(query, "UTF-8")
      val url = "https://api.deezer.com/search/artist?q=$encoded&limit=1"
      val request = Request.Builder().url(url).build()

      val candidateUrl = client.newCall(request).awaitResponse().use { response ->
        if (!response.isSuccessful) return@use null
        val data = JSONObject(response.body.string()).optJSONArray("data")
        data
          ?.takeIf { it.length() > 0 }
          ?.getJSONObject(0)
          ?.let { item ->
            item
              .optString("picture_medium", "")
              .ifBlank { item.optString("picture_big", "") }
              .ifBlank { item.optString("picture_xl", "") }
          }
          ?.takeIf { it.isNotBlank() && !it.contains(DEEZER_EMPTY_HASH) }
      } ?: return@runCatching null

      // Deezer serves blank grey silhouette avatars via 302 redirect to MD5("") hash.
      // Verify the image URL does not redirect to that empty placeholder before accepting it.
      val headClient = client.newBuilder().followRedirects(false).followSslRedirects(false).build()
      val isRealPhoto = runCatching {
        headClient.newCall(Request.Builder().url(candidateUrl).head().build()).awaitResponse().use { head ->
          val location = head.header("Location").orEmpty()
          if (head.code in 300..399 && location.contains(DEEZER_EMPTY_HASH)) {
            false
          } else {
            head.isSuccessful || head.code in 300..399
          }
        }
      }.getOrDefault(true)

      if (isRealPhoto) candidateUrl else null
    }.getOrNull()

  private suspend fun fetchFromJioSaavn(client: OkHttpClient, query: String): String? =
    runCatching {
      val encoded = URLEncoder.encode(query, "UTF-8")
      val url = "https://www.jiosaavn.com/api.php?__call=search.getArtistResults&q=$encoded&n=3&_format=json&_marker=0&api_version=4"
      val request = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        .build()

      client.newCall(request).awaitResponse().use { response ->
        if (!response.isSuccessful) return@use null
        val root = JSONObject(response.body.string())
        val results = root.optJSONArray("results") ?: return@use null
        for (i in 0 until results.length()) {
          val obj = results.optJSONObject(i) ?: continue
          val rawImg = obj.optString("image", "").trim()
          if (rawImg.isBlank() || rawImg.contains("artist-default", ignoreCase = true) || rawImg.contains("default-", ignoreCase = true)) {
            continue
          }
          return@use rawImg
            .replace("50x50", "500x500")
            .replace("150x150", "500x500")
            .replace("http://", "https://")
        }
        null
      }
    }.getOrNull()

  private suspend fun fetchFromWikipedia(client: OkHttpClient, query: String): String? =
    runCatching {
      val slug = URLEncoder.encode(query.trim().replace(' ', '_'), "UTF-8")
      val url = "https://en.wikipedia.org/api/rest_v1/page/summary/$slug"
      val request = Request.Builder()
        .url(url)
        .header("User-Agent", WIKIPEDIA_USER_AGENT)
        .build()

      client.newCall(request).awaitResponse().use { response ->
        if (!response.isSuccessful) return@use null
        val root = JSONObject(response.body.string())
        val description = root.optString("description", "").lowercase()
        val extract = root.optString("extract", "").lowercase()
        // Only accept entries that look like musicians/singers/bands/composers
        val isMusicEntity =
          description.contains("singer") || description.contains("musician") ||
            description.contains("rapper") || description.contains("composer") ||
            description.contains("band") || description.contains("artist") ||
            description.contains("producer") || description.contains("dj") ||
            extract.contains("singer") || extract.contains("musician") ||
            extract.contains("rapper") || extract.contains("composer")
        if (!isMusicEntity) return@use null
        root.optJSONObject("thumbnail")
          ?.optString("source", "")
          ?.takeIf { it.isNotBlank() }
      }
    }.getOrNull()
}
