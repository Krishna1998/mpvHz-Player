/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.data.youtube

import android.content.Context
import android.net.Uri
import android.util.Log
import app.video.player.ui.player.PlaybackItem
import app.video.player.ui.player.PlaybackQueueReducer
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.player.YouTubePlaybackResolveResult
import app.video.player.ui.player.YouTubePlaybackResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.core.context.GlobalContext
import java.io.File
import java.io.FileOutputStream

object CommuteQueueCache {
  private const val TAG = "CommuteQueueCache"
  private const val CACHE_DIR_NAME = "commute_queue_cache"
  private const val MAX_CACHE_BYTES = 400L * 1024L * 1024L

  private fun cacheDir(context: Context): File =
    File(context.cacheDir, CACHE_DIR_NAME).apply {
      if (!exists()) mkdirs()
    }

  fun findCachedAudioFile(
    context: Context,
    videoId: String?,
  ): File? {
    if (videoId.isNullOrBlank()) return null
    val dir = File(context.cacheDir, CACHE_DIR_NAME)
    if (!dir.exists() || !dir.isDirectory) return null
    val prefix = "${videoId}."
    return dir.listFiles()?.firstOrNull { file ->
      file.isFile &&
        file.name.startsWith(prefix) &&
        !file.name.endsWith(".part") &&
        file.length() > 0L
    }
  }

  private fun extensionFor(item: PlaybackItem): String {
    val mime = item.mimeType?.lowercase().orEmpty()
    return when {
      "opus" in mime || "webm" in mime -> "opus"
      "mp4" in mime || "m4a" in mime || "aac" in mime -> "m4a"
      "mpeg" in mime || "mp3" in mime -> "mp3"
      else -> "m4a"
    }
  }

  private fun trimCacheIfNeeded(dir: File) {
    val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") }.orEmpty()
    var total = files.sumOf { it.length() }
    if (total <= MAX_CACHE_BYTES) return
    val sortedOldest = files.sortedBy { it.lastModified() }
    for (file in sortedOldest) {
      if (total <= MAX_CACHE_BYTES) break
      val len = file.length()
      if (file.delete()) {
        total -= len
      }
    }
  }

  suspend fun preloadUpcomingQueue(
    context: Context,
    maxTracks: Int = 10,
    onStatus: (String) -> Unit = {},
  ): Int =
    withContext(Dispatchers.IO) {
      val queueState = PlaybackSession.queue.value
      if (queueState.items.isEmpty()) {
        onStatus("Queue is empty")
        return@withContext 0
      }

      val candidates = mutableListOf<Pair<String, PlaybackItem>>()
      val seenIds = mutableSetOf<String>()
      var cursor = queueState
      // Include current item if it is a YouTube item, then up to maxTracks upcoming items.
      queueState.currentItem?.let { current ->
        val vid = YouTubePlaybackResolver.extractVideoId(current)
        if (!vid.isNullOrBlank() && seenIds.add(vid)) {
          candidates += vid to current
        }
      }
      repeat(maxTracks) {
        cursor = PlaybackQueueReducer.next(cursor) ?: return@repeat
        val item = cursor.currentItem ?: return@repeat
        val vid = YouTubePlaybackResolver.extractVideoId(item)
        if (!vid.isNullOrBlank() && seenIds.add(vid)) {
          candidates += vid to item
        }
      }

      if (candidates.isEmpty()) {
        onStatus("No YouTube tracks in queue")
        return@withContext 0
      }

      val okHttp = runCatching { GlobalContext.get().get<OkHttpClient>() }.getOrElse { OkHttpClient() }
      val dir = cacheDir(context)
      var readyCount = 0
      val total = candidates.size

      candidates.forEachIndexed { index, (videoId, item) ->
        onStatus("Caching ${index + 1}/$total...")
        val existing = findCachedAudioFile(context, videoId)
        if (existing != null) {
          readyCount++
          return@forEachIndexed
        }

        val audioSeed = item.copy(preferAudioMode = true)
        val resolvedResult =
          runCatching {
            YouTubePlaybackResolver.resolveQueueItemIfNeeded(context, audioSeed)
          }.getOrNull()

        val resolvedItem = (resolvedResult as? YouTubePlaybackResolveResult.Resolved)?.item ?: return@forEachIndexed
        val streamUri = resolvedItem.playableUri
        if (streamUri.startsWith("file://") || streamUri.startsWith("/")) {
          readyCount++
          return@forEachIndexed
        }
        if (!streamUri.startsWith("http://") && !streamUri.startsWith("https://")) {
          return@forEachIndexed
        }

        val ext = extensionFor(resolvedItem)
        val targetFile = File(dir, "$videoId.$ext")
        val partFile = File(dir, "$videoId.$ext.part")

        val downloaded =
          runCatching {
            val reqBuilder = Request.Builder().url(streamUri).get()
            resolvedItem.headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            okHttp.newCall(reqBuilder.build()).execute().use { resp ->
              if (!resp.isSuccessful) {
                Log.w(TAG, "Cache download failed HTTP ${resp.code} for $videoId")
                return@use false
              }
              resp.body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                  input.copyTo(output, 64 * 1024)
                }
              }
              if (partFile.length() > 0L) {
                if (targetFile.exists()) targetFile.delete()
                partFile.renameTo(targetFile)
              } else {
                partFile.delete()
                false
              }
            }
          }.getOrDefault(false)

        if (downloaded) {
          readyCount++
        } else {
          runCatching { partFile.delete() }
        }
      }

      trimCacheIfNeeded(dir)
      onStatus("Cached $readyCount/$total tracks for offline")
      readyCount
    }
}
