/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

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
  private const val FAILURE_RETRY_MS = 60_000L
  private val cache = LruCache<String, String>(300)
  private val loaderScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()
  private val failedAt = ConcurrentHashMap<String, Long>()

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
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.deezer.com/search/artist?q=$encoded&limit=1"
        val request = Request.Builder().url(url).build()

        val found = client.newCall(request).awaitResponse().use { response ->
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
            ?.takeIf { it.isNotBlank() }
        }
        if (!found.isNullOrBlank()) {
          resolvedUrl = found
          break
        }
      }

      if (resolvedUrl.isNullOrBlank()) {
        failedAt[key] = SystemClock.elapsedRealtime()
        null
      } else {
        synchronized(cache) { cache.put(key, resolvedUrl) }
        failedAt.remove(key)
        resolvedUrl
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      failedAt[key] = SystemClock.elapsedRealtime()
      null
    }
}
