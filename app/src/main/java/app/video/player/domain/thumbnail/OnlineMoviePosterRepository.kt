/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.domain.thumbnail

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.util.LruCache
import app.video.player.domain.media.model.Video
import app.video.player.domain.movies.MovieClassifier
import app.video.player.network.awaitResponse
import app.video.player.preferences.BrowserPreferences
import app.video.player.utils.media.MediaInfoParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "OnlinePosterRepo"
private const val TMDB_SEARCH_URL = "https://sub.wyzie.io/api/tmdb/search"
private const val TVMAZE_SEARCH_URL = "https://api.tvmaze.com/singlesearch/shows"
private const val OMDB_SEARCH_URL = "https://www.omdbapi.com/"
private const val POSTER_FETCH_TIMEOUT_MS = 6000L
private const val NEGATIVE_CACHE_TTL_MS = 15 * 60 * 1000L // 15 mins

@Serializable
private data class TmdbSearchResultItem(
  val id: Int? = null,
  val mediaType: String? = null,
  val title: String? = null,
  val originalTitle: String? = null,
  val releaseYear: String? = null,
  val poster: String? = null,
  val backdrop: String? = null,
  val voteAverage: Double? = null,
  val popularity: Double? = null,
  val originalLanguage: String? = null,
  val originCountry: List<String> = emptyList(),
)

@Serializable
private data class TmdbSearchResponse(
  val results: List<TmdbSearchResultItem> = emptyList(),
)

@Serializable
private data class TvMazeImage(
  val medium: String? = null,
  val original: String? = null,
)

@Serializable
private data class TvMazeShow(
  val id: Int? = null,
  val name: String? = null,
  val image: TvMazeImage? = null,
)

@Serializable
private data class OmdbMovieResponse(
  val Title: String? = null,
  val Year: String? = null,
  val Poster: String? = null,
  val Response: String? = null,
)

class OnlineMoviePosterRepository(
  private val context: Context,
  private val client: OkHttpClient,
  private val json: Json,
  private val browserPreferences: BrowserPreferences,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val posterDir = File(context.filesDir, "online_posters").apply { mkdirs() }
  private val memoryCache = app.video.player.utils.memory.BitmapMemoryCache<String>(
    heapDivisor = if (app.video.player.utils.device.DevicePerformance.isLowEnd) 32 else 16,
    maxSizeMiB = if (app.video.player.utils.device.DevicePerformance.isLowEnd) 12 else 24,
  )
  private val negativeCache = LruCache<String, Long>(500)
  private val ongoingFetches = ConcurrentHashMap<String, Job>()
  private val renamedPathAliases = ConcurrentHashMap<String, String>()
  private val fetchSemaphore = Semaphore(3) // at most 3 concurrent downloads

  companion object {
    fun sha256(input: String): String =
      MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray())
        .joinToString("") { "%02x".format(it) }
  }

  fun posterFileForPath(path: String): File =
    File(posterDir, "p_${sha256(path)}.jpg")

  fun posterFileForTitleYear(title: String, year: String?): File =
    File(posterDir, "t_${sha256(title.lowercase().trim() + "_" + (year ?: "").trim())}.jpg")

  fun hasCachedPoster(video: Video): Boolean {
    if (!MovieClassifier.shouldFetchOnlinePoster(video)) return false
    val path = video.path.ifBlank { video.uri.toString() }
    val fileByPath = posterFileForPath(path)
    if (fileByPath.isFile && fileByPath.length() > 500) return true
    val oldPath = renamedPathAliases[path]
    if (oldPath != null) {
      val oldFile = posterFileForPath(oldPath)
      if (oldFile.isFile && oldFile.length() > 500) return true
    }
    return false
  }

  fun getCachedPosterFile(video: Video): File? {
    val path = video.path.ifBlank { video.uri.toString() }
    val fileByPath = posterFileForPath(path)
    if (fileByPath.isFile && fileByPath.length() > 500) return fileByPath
    val oldPath = renamedPathAliases[path]
    if (oldPath != null) {
      val oldFile = posterFileForPath(oldPath)
      if (oldFile.isFile && oldFile.length() > 500) {
        if (!fileByPath.exists()) {
          runCatching { oldFile.copyTo(fileByPath, overwrite = false) }
        }
        return if (fileByPath.isFile && fileByPath.length() > 500) fileByPath else oldFile
      }
    }
    return null
  }

  /** Memory-only lookup safe for Compose main-thread composition (never touches disk). */
  fun peekMemoryPosterBitmap(video: Video): Bitmap? {
    if (video.isAudio || !MovieClassifier.shouldFetchOnlinePoster(video)) return null
    val pathKey = video.path.ifBlank { video.uri.toString() }
    memoryCache.get(pathKey)?.let {
      if (!it.isRecycled) return it
      memoryCache.remove(pathKey)
    }
    val oldPath = renamedPathAliases[pathKey]
    if (oldPath != null) {
      memoryCache.get(oldPath)?.let {
        if (!it.isRecycled) {
          memoryCache.put(pathKey, it)
          return it
        }
      }
    }
    return null
  }

  fun getCachedPosterBitmap(
    video: Video,
    widthPx: Int = 0,
    heightPx: Int = 0,
  ): Bitmap? {
    if (video.isAudio || !MovieClassifier.shouldFetchOnlinePoster(video)) return null
    peekMemoryPosterBitmap(video)?.let { return it }

    val pathKey = video.path.ifBlank { video.uri.toString() }
    val fileToRead = getCachedPosterFile(video) ?: return null

    val bitmap = decodeBitmapFromFile(fileToRead, widthPx, heightPx) ?: return null
    if (!bitmap.isRecycled) {
      memoryCache.put(pathKey, bitmap)
      return bitmap
    }
    return null
  }

  suspend fun getOrFetchPoster(
    video: Video,
    widthPx: Int = 0,
    heightPx: Int = 0,
    timeoutMs: Long = POSTER_FETCH_TIMEOUT_MS,
  ): Bitmap? = withContext(Dispatchers.IO) {
    if (video.isAudio || !browserPreferences.autoFetchOnlinePosters.get() || !MovieClassifier.shouldFetchOnlinePoster(video)) {
      return@withContext null
    }
    getCachedPosterBitmap(video, widthPx, heightPx)?.let { return@withContext it }

    val parsed = MediaInfoParser.parse(video.displayName.ifBlank { video.title })
    val cleanTitle = parsed.title.trim().ifBlank {
      MediaInfoParser.parse(video.title).title.trim()
    }
    if (cleanTitle.isBlank()) return@withContext null

    val pathKey = video.path.ifBlank { video.uri.toString() }
    val lastFailed = negativeCache.get(pathKey)
    if (lastFailed != null && System.currentTimeMillis() - lastFailed < NEGATIVE_CACHE_TTL_MS) {
      return@withContext null
    }

    val fetchedBitmap = withTimeoutOrNull(timeoutMs) {
      fetchSemaphore.acquire()
      try {
        downloadPosterForMedia(cleanTitle, parsed.year, parsed.type, video, widthPx, heightPx)
      } finally {
        fetchSemaphore.release()
      }
    }

    if (fetchedBitmap != null && !fetchedBitmap.isRecycled) {
      memoryCache.put(pathKey, fetchedBitmap)
      return@withContext fetchedBitmap
    } else {
      negativeCache.put(pathKey, System.currentTimeMillis())
      return@withContext null
    }
  }

  fun fetchPosterAsync(
    video: Video,
    onCompleted: (Bitmap) -> Unit = {},
  ) {
    if (video.isAudio || !browserPreferences.autoFetchOnlinePosters.get() || !MovieClassifier.shouldFetchOnlinePoster(video)) return
    if (hasCachedPoster(video)) return
    val parsed = MediaInfoParser.parse(video.displayName.ifBlank { video.title })
    val cleanTitle = parsed.title.trim().ifBlank {
      MediaInfoParser.parse(video.title).title.trim()
    }
    if (cleanTitle.isBlank()) return

    val pathKey = video.path.ifBlank { video.uri.toString() }
    val lastFailed = negativeCache.get(pathKey)
    if (lastFailed != null && System.currentTimeMillis() - lastFailed < NEGATIVE_CACHE_TTL_MS) return

    if (ongoingFetches.containsKey(pathKey)) return

    val job = scope.launch {
      try {
        val bitmap = getOrFetchPoster(video)
        if (bitmap != null) {
          onCompleted(bitmap)
        }
      } catch (_: Exception) {
      } finally {
        ongoingFetches.remove(pathKey)
      }
    }
    ongoingFetches[pathKey] = job
  }

  private suspend fun downloadPosterForMedia(
    title: String,
    year: String?,
    type: String,
    video: Video,
    widthPx: Int = 0,
    heightPx: Int = 0,
  ): Bitmap? {
    val posterUrl = resolvePosterUrl(title, year, type) ?: return null
    return downloadAndSavePoster(posterUrl, video, title, year, widthPx, heightPx)
  }

  private suspend fun resolvePosterUrl(
    title: String,
    year: String?,
    type: String,
  ): String? {
    // 1. Try TMDB via free proxy
    resolveFromTmdb(title, year, type)?.let { return it }

    // 2. If TV show, try TVMaze
    if (type.equals("tv", ignoreCase = true)) {
      resolveFromTvMaze(title)?.let { return it }
    }

    // 3. Fallback to OMDb
    resolveFromOmdb(title, year)?.let { return it }

    // 4. TVMaze general fallback
    resolveFromTvMaze(title)?.let { return it }

    return null
  }

  private suspend fun resolveFromTmdb(
    title: String,
    year: String?,
    type: String,
  ): String? = runCatching {
    suspend fun queryTmdb(q: String): List<TmdbSearchResultItem> = runCatching {
      val encoded = URLEncoder.encode(q, "UTF-8")
      val url = "$TMDB_SEARCH_URL?q=$encoded"
      val req = Request.Builder()
        .url(url)
        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
        .build()
      client.newCall(req).awaitResponse().use { response ->
        if (!response.isSuccessful) return@use emptyList()
        val body = response.body.string()
        json.decodeFromString<TmdbSearchResponse>(body).results
      }
    }.getOrDefault(emptyList())

    val cleanYear = year?.trim()?.takeIf { it.isNotBlank() }
    val results = coroutineScope {
      val plain = async { queryTmdb(title) }
      val withYear = if (cleanYear != null && !title.contains(cleanYear)) {
        async { queryTmdb("$title $cleanYear") }
      } else null
      buildList {
        if (withYear != null) addAll(withYear.await())
        addAll(plain.await())
      }.distinctBy { it.id to it.mediaType }
    }
    if (results.isEmpty()) return@runCatching null

    // Pick best match without blindly falling back to wrong-year titles
    val queryYearInt = cleanYear?.take(4)?.toIntOrNull()
    val match = when {
      queryYearInt != null -> {
        val compatible = results.filter { item ->
          val rYear = item.releaseYear?.take(4)?.toIntOrNull()
          rYear == null || kotlin.math.abs(queryYearInt - rYear) <= 1
        }
        compatible.firstOrNull { it.releaseYear == cleanYear && it.mediaType.equals(type, ignoreCase = true) }
          ?: compatible.firstOrNull { it.releaseYear == cleanYear }
          ?: compatible.firstOrNull { it.mediaType.equals(type, ignoreCase = true) }
          ?: compatible.firstOrNull()
          ?: return@runCatching null
      }
      else -> results.firstOrNull { it.mediaType.equals(type, ignoreCase = true) } ?: results[0]
    }

    // Prefer cinematic 16:9 landscape backdrop over vertical portrait poster
    val backdrop = match.backdrop?.trim()?.takeIf { it.isNotBlank() }
    if (backdrop != null) {
      return@runCatching formatTmdbBackdropUrl(backdrop)
    }

    val poster = match.poster?.trim()?.takeIf { it.isNotBlank() } ?: return@runCatching null
    formatTmdbPosterUrl(poster)
  }.getOrNull()

  private fun formatTmdbBackdropUrl(backdrop: String): String = when {
    backdrop.startsWith("https://image.tmdb.org/t/p/w500/") ->
      backdrop.replace("/w500/", "/w780/")
    backdrop.startsWith("https://image.tmdb.org/t/p/w300/") ->
      backdrop.replace("/w300/", "/w780/")
    backdrop.startsWith("https://image.tmdb.org/t/p/w185/") ->
      backdrop.replace("/w185/", "/w780/")
    backdrop.startsWith("http://", ignoreCase = true) || backdrop.startsWith("https://", ignoreCase = true) ->
      backdrop
    backdrop.startsWith("/") ->
      "https://image.tmdb.org/t/p/w780$backdrop"
    else ->
      "https://image.tmdb.org/t/p/w780/$backdrop"
  }

  private fun formatTmdbPosterUrl(poster: String): String = when {
    poster.startsWith("https://image.tmdb.org/t/p/w185/") ->
      poster.replace("/w185/", "/w780/")
    poster.startsWith("https://image.tmdb.org/t/p/w500/") ->
      poster.replace("/w500/", "/w780/")
    poster.startsWith("http://", ignoreCase = true) || poster.startsWith("https://", ignoreCase = true) ->
      poster
    poster.startsWith("/") ->
      "https://image.tmdb.org/t/p/w780$poster"
    else ->
      "https://image.tmdb.org/t/p/w780/$poster"
  }

  private suspend fun resolveFromTvMaze(title: String): String? = runCatching {
    val encoded = URLEncoder.encode(title, "UTF-8")
    val url = "$TVMAZE_SEARCH_URL?q=$encoded"
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
      .build()

    client.newCall(req).awaitResponse().use { response ->
      if (!response.isSuccessful) return@use null
      val body = response.body.string()
      val show = json.decodeFromString<TvMazeShow>(body)
      show.image?.original ?: show.image?.medium
    }
  }.getOrNull()

  private suspend fun resolveFromOmdb(title: String, year: String?): String? = runCatching {
    val encoded = URLEncoder.encode(title, "UTF-8")
    val yearParam = if (!year.isNullOrBlank()) "&y=${URLEncoder.encode(year, "UTF-8")}" else ""
    val url = "$OMDB_SEARCH_URL?t=$encoded$yearParam&apikey=trilogy"
    val req = Request.Builder()
      .url(url)
      .header("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
      .build()

    client.newCall(req).awaitResponse().use { response ->
      if (!response.isSuccessful) return@use null
      val body = response.body.string()
      val omdb = json.decodeFromString<OmdbMovieResponse>(body)
      if (omdb.Response.equals("True", ignoreCase = true) && !omdb.Poster.isNullOrBlank() && omdb.Poster != "N/A") {
        omdb.Poster
      } else null
    }
  }.getOrNull()

  private suspend fun downloadAndSavePoster(
    posterUrl: String,
    video: Video,
    title: String,
    year: String?,
    widthPx: Int = 0,
    heightPx: Int = 0,
  ): Bitmap? = runCatching {
    val req = Request.Builder()
      .url(posterUrl)
      .header("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
      .build()

    client.newCall(req).awaitResponse().use { response ->
      if (!response.isSuccessful) return@use null
      val bytes = response.body.bytes()
      if (bytes.size < 500) return@use null

      // Save strictly by file path so same-title / year-less movies never collide
      val pathFile = posterFileForPath(video.path.ifBlank { video.uri.toString() })
      FileOutputStream(pathFile).use { it.write(bytes) }

      decodeBitmapFromBytes(bytes, widthPx, heightPx)
    }
  }.getOrNull()

  private fun decodeBitmapFromBytes(
    bytes: ByteArray,
    widthPx: Int,
    heightPx: Int,
  ): Bitmap? {
    val targetW = maxOf(widthPx, 512)
    val targetH = maxOf(heightPx, 512)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val sampleSize = calculateThumbnailSampleSize(bounds.outWidth, bounds.outHeight, 1080, targetW, targetH)
    return BitmapFactory.decodeByteArray(
      bytes,
      0,
      bytes.size,
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      },
    )
  }

  private fun decodeBitmapFromFile(
    file: File,
    widthPx: Int = 0,
    heightPx: Int = 0,
  ): Bitmap? = runCatching {
    if (!file.canRead() || file.length() < 500) return null
    val targetW = maxOf(widthPx, 512)
    val targetH = maxOf(heightPx, 512)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    val sampleSize = calculateThumbnailSampleSize(bounds.outWidth, bounds.outHeight, 1080, targetW, targetH)
    BitmapFactory.decodeFile(
      file.absolutePath,
      BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
      },
    )
  }.getOrNull()

  /**
   * When a video / movie file is renamed, migrate its path-based cached poster
   * from the old path hash to the new path hash so the thumbnail doesn't vanish.
   */
  fun onMediaRenamed(oldPath: String, newPath: String) {
    if (oldPath.isBlank() || newPath.isBlank() || oldPath == newPath) return
    renamedPathAliases[newPath] = oldPath
    synchronized(memoryCache) {
      val existing = memoryCache.get(oldPath)
      if (existing != null && !existing.isRecycled) {
        memoryCache.put(newPath, existing)
      }
    }
    scope.launch(Dispatchers.IO) {
      runCatching {
        val oldFile = posterFileForPath(oldPath)
        val newFile = posterFileForPath(newPath)
        if (oldFile.isFile && oldFile.length() > 500 && !newFile.exists()) {
          oldFile.copyTo(newFile, overwrite = false)
        }
      }
    }
  }

  fun evictPosterForVideo(video: Video) {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    ongoingFetches.remove(pathKey)?.cancel()
    negativeCache.remove(pathKey)
    memoryCache.remove(pathKey)
    runCatching {
      val file = posterFileForPath(pathKey)
      if (file.exists()) file.delete()
    }
  }

  fun clearOnlinePosterCache() {
    posterDir.listFiles()?.forEach { it.delete() }
    memoryCache.evictAll()
    negativeCache.evictAll()
  }
}

