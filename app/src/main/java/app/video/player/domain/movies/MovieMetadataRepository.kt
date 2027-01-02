/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.domain.movies

import android.content.Context
import android.util.Log
import app.video.player.domain.media.model.Video
import app.video.player.repository.wyzie.WyzieMediaMatcher
import app.video.player.repository.wyzie.WyzieSearchRepository
import app.video.player.repository.wyzie.WyzieTmdbResult
import app.video.player.utils.media.MediaInfoParser
import app.video.player.utils.storage.VideoScanUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class MovieMetadata(
  val title: String,
  val originalTitle: String? = null,
  val releaseYear: String? = null,
  val durationFormatted: String = "",
  val resolution: String = "",
  val synopsis: String? = null,
  val posterUrl: String? = null,
  val backdropUrl: String? = null,
  val voteAverage: Double? = null,
  val imdbRating: Double? = null,
  val imdbRatingFetched: Boolean = false,
  val creditsFetched: Boolean = false,
  val genres: List<String> = emptyList(),
  val directors: List<String> = emptyList(),
  val cast: List<String> = emptyList(),
  val tmdbId: Int? = null,
  val sourcePath: String? = null,
  val isMovieOverride: Boolean? = null,
  val mediaType: String? = null,
  val imdbId: String? = null,
  val originalLanguage: String? = null,
  val originCountry: List<String> = emptyList(),
  val episodeTitles: Map<String, String> = emptyMap(),
  val episodeStills: Map<String, String> = emptyMap(),
  val episodeOverviews: Map<String, String> = emptyMap(),
  val isManuallyMatched: Boolean = false,
)

class MovieMetadataRepository(
  private val context: Context,
  private val wyzieSearchRepository: WyzieSearchRepository,
  private val json: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
  },
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val fetchSemaphore = Semaphore(6)
  private val lastAutoRefreshAttemptMs = ConcurrentHashMap<String, Long>()

  suspend fun prefetchMetadata(videos: List<Video>) = withContext(Dispatchers.IO) {
    coroutineScope {
      videos.map { video ->
        async {
          fetchSemaphore.withPermit {
            runCatching { getOrFetchMetadata(video) }
          }
        }
      }.awaitAll()
    }
  }

  /**
   * Refreshes metadata in parallel for Movies tab entries so posters and ratings populate fast.
   * When [forceAll] is false (tab entry), refreshes missing entries, missing posters/backdrops,
   * series upgrades, and un-fetched IMDb ratings with a short per-path cooldown.
   */
  suspend fun prefetchAndRefreshMissing(
    videos: List<Video>,
    forceAll: Boolean = false,
  ) = withContext(Dispatchers.IO) {
    if (videos.isEmpty()) return@withContext
    val now = System.currentTimeMillis()
    val targets = videos.mapNotNull { video ->
      val pathKey = video.path.ifBlank { video.uri.toString() }
      val existing = getCachedMetadata(video)
      val missingArtwork = existing?.posterUrl.isNullOrBlank() && existing?.backdropUrl.isNullOrBlank()
      val missingRating = existing != null &&
        !existing.imdbRatingFetched &&
        existing.imdbRating == null &&
        (existing.tmdbId != null || !existing.imdbId.isNullOrBlank())
      val needsFetch = forceAll || existing == null || missingArtwork || missingRating
      if (!needsFetch) return@mapNotNull null
      if (!forceAll) {
        val lastAttempt = lastAutoRefreshAttemptMs[pathKey] ?: 0L
        if (now - lastAttempt < 15_000L) return@mapNotNull null
        lastAutoRefreshAttemptMs[pathKey] = now
      } else {
        lastAutoRefreshAttemptMs[pathKey] = now
      }
      val shouldForce = forceAll || (existing != null && missingArtwork)
      video to shouldForce
    }
    if (targets.isEmpty()) return@withContext
    coroutineScope {
      targets.map { (video, shouldForce) ->
        async {
          fetchSemaphore.withPermit {
            runCatching { getOrFetchMetadata(video, forceRefresh = shouldForce) }
          }
        }
      }.awaitAll()
    }
  }

  private val cacheDir = File(context.filesDir, "movie_metadata").apply { mkdirs() }
  private val memoryCache = ConcurrentHashMap<String, MovieMetadata>()
  private val _metadataRevision = MutableStateFlow(0)
  val metadataRevision: StateFlow<Int> = _metadataRevision.asStateFlow()

  init {
    scope.launch {
      preloadCachedMetadata()
    }
  }

  private fun preloadCachedMetadata() {
    val files = cacheDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return
    var loadedAny = false
    for (file in files) {
      runCatching {
        val meta = json.decodeFromString<MovieMetadata>(file.readText())
        val key = meta.sourcePath
        if (!key.isNullOrBlank()) {
          memoryCache.putIfAbsent(key, meta)
          loadedAny = true
        }
      }
    }
    if (loadedAny) {
      _metadataRevision.update { it + 1 }
    }
  }

  companion object {
    private const val TAG = "MovieMetadataRepo"

    fun sha256(input: String): String =
      MessageDigest.getInstance("SHA-256")
        .digest(input.toByteArray())
        .joinToString("") { "%02x".format(it) }

    fun episodeKey(season: Int, episode: Int): String =
      "S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
  }

  private fun cacheFileForPath(path: String): File =
    File(cacheDir, "m_${sha256(path)}.json")

  /** Fast main-thread-safe lookup without disk I/O. */
  fun getMemoryCachedMetadata(video: Video): MovieMetadata? {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    return memoryCache[pathKey]
  }

  fun getCachedMetadata(video: Video): MovieMetadata? {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    memoryCache[pathKey]?.let { return it }

    val file = cacheFileForPath(pathKey)
    if (file.isFile && file.length() > 0) {
      runCatching {
        val meta = json.decodeFromString<MovieMetadata>(file.readText())
        val enriched = if (meta.sourcePath.isNullOrBlank()) meta.copy(sourcePath = pathKey) else meta
        memoryCache[pathKey] = enriched
        return enriched
      }
    }
    return null
  }

  suspend fun getOrFetchMetadata(
    video: Video,
    forceRefresh: Boolean = false,
    seasonsToEnrich: List<Int> = emptyList(),
  ): MovieMetadata =
    withContext(Dispatchers.IO) {
      val pathKey = video.path.ifBlank { video.uri.toString() }
      val existing = getCachedMetadata(video)
      // Respect explicit Fix Match locks: never overwrite the user's chosen TMDB/Cinemeta entry
      // during auto-refresh or pull-to-refresh. Only enrich episodes, IMDb rating & credits for it.
      if (existing != null && existing.isManuallyMatched && existing.tmdbId != null) {
        var locked = existing
        var changed = false
        if (locked.mediaType.equals("tv", ignoreCase = true) && seasonsToEnrich.isNotEmpty()) {
          val updatedEps = fetchEpisodeDetailsInto(locked, seasonsToEnrich.distinct())
          if (updatedEps != locked) {
            locked = updatedEps
            changed = true
          }
        }
        if (forceRefresh || (!locked.imdbRatingFetched && locked.imdbRating == null) || !locked.creditsFetched) {
          val refreshed = enrichImdbRating(locked, forceRefresh = forceRefresh)
          if (refreshed != locked) {
            locked = refreshed
            changed = true
          }
        }
        if (changed) {
          persistMetadata(pathKey, locked)
        }
        return@withContext locked
      }
      val parsed = MediaInfoParser.parse(video.displayName.ifBlank { video.title })
      val seriesInfo = MovieClassifier.extractSeriesEpisodeInfo(video)
      val isSeries = seriesInfo != null || parsed.type == "tv" || parsed.season != null || parsed.episode != null

      // If cached entry was matched as movie (or unknown pre-migration) for a series episode, re-resolve as "tv"
      val needsSeriesUpgrade = isSeries && existing != null &&
        existing.mediaType != "tv"

      if (!forceRefresh && existing != null && !needsSeriesUpgrade) {
        var updated = existing
        var changed = false
        if (isSeries) {
          val targetSeasons = (seasonsToEnrich + listOfNotNull(seriesInfo?.season ?: parsed.season)).distinct()
          val hasMissingEpisodeData = targetSeasons.any { s ->
            updated.episodeTitles.keys.none { it.startsWith("S${s.toString().padStart(2, '0')}E") } &&
              updated.episodeOverviews.keys.none { it.startsWith("S${s.toString().padStart(2, '0')}E") }
          }
          if (hasMissingEpisodeData && updated.tmdbId != null) {
            updated = fetchEpisodeDetailsInto(updated, targetSeasons)
            changed = true
          }
        }
        val needsCredits = !updated.creditsFetched &&
          updated.genres.isEmpty() && updated.directors.isEmpty() && updated.cast.isEmpty()
        val canBackfillImdb = ((!updated.imdbRatingFetched && updated.imdbRating == null) || needsCredits) &&
          (updated.tmdbId != null || !updated.imdbId.isNullOrBlank())
        if (canBackfillImdb) {
          val withRating = enrichImdbRating(updated, forceRefresh = false)
          if (withRating != updated) {
            updated = withRating
            changed = true
          }
        }
        if (changed) {
          persistMetadata(pathKey, updated)
        }
        return@withContext updated
      }

      val cleanTitle = parsed.title.trim().ifBlank {
        MediaInfoParser.parse(video.title).title.trim().ifBlank {
          val name = video.displayName.substringBeforeLast('.')
          if (name.isNotBlank()) name else video.title
        }
      }
      val year = parsed.year
      val resolution = if (video.height > 0) {
        when {
          video.height >= 2160 || video.width >= 3840 -> "4K"
          video.height >= 1080 || video.width >= 1920 -> "1080p"
          video.height >= 720 || video.width >= 1280 -> "720p"
          else -> "${video.height}p"
        }
      } else {
        val match = Regex("(?i)\\b(2160p|4k|1080p|720p|480p|360p)\\b").find(video.displayName)
        match?.value?.uppercase() ?: "1080p"
      }

      val durationFormatted = video.durationFormatted.ifBlank {
        if (video.duration > 0) {
          VideoScanUtils.formatDuration(video.duration)
        } else ""
      }

      var movieMeta = MovieMetadata(
        title = cleanTitle,
        releaseYear = year,
        durationFormatted = durationFormatted,
        resolution = resolution,
        sourcePath = pathKey,
        isMovieOverride = existing?.isMovieOverride,
        mediaType = if (isSeries) "tv" else "movie",
      )

      try {
        val expectedType = if (isSeries) "tv" else "movie"
        val languageHints = WyzieMediaMatcher.detectLanguageHints(
          video.displayName,
          video.title,
          video.bucketDisplayName,
          video.path,
        )
        val matchResult = wyzieSearchRepository.findBestMediaMatch(
          query = cleanTitle,
          year = year,
          expectedMediaType = expectedType,
          languageHints = languageHints,
          durationMinutes = (video.duration / 60_000L).toInt().takeIf { it > 0 },
        )
        val tmdb = matchResult.getOrNull()
        if (tmdb != null) {
          val posterUrl = formatImageUrl(tmdb.poster, isBackdrop = false)
          val backdropUrl = formatImageUrl(tmdb.backdrop, isBackdrop = true)
          movieMeta = movieMeta.copy(
            title = tmdb.title.takeIf { it.isNotBlank() } ?: cleanTitle,
            originalTitle = tmdb.originalTitle,
            releaseYear = tmdb.releaseYear ?: year,
            synopsis = tmdb.overview?.takeIf { it.isNotBlank() },
            posterUrl = posterUrl,
            backdropUrl = backdropUrl,
            voteAverage = tmdb.voteAverage?.toDouble(),
            imdbRating = tmdb.imdbRating,
            imdbRatingFetched = tmdb.imdbRating != null,
            tmdbId = tmdb.id,
            mediaType = tmdb.mediaType,
            imdbId = tmdb.imdbId,
            originalLanguage = tmdb.originalLanguage,
            originCountry = tmdb.originCountry,
          )
        }
      } catch (e: Exception) {
        Log.w(TAG, "Failed to fetch online movie metadata for $cleanTitle: ${e.message}")
      }

      if (isSeries && movieMeta.tmdbId != null) {
        val targetSeasons = (seasonsToEnrich + listOfNotNull(seriesInfo?.season ?: parsed.season)).distinct()
        movieMeta = fetchEpisodeDetailsInto(movieMeta, targetSeasons)
      }

      if ((movieMeta.imdbRating == null || !movieMeta.creditsFetched) &&
        (movieMeta.tmdbId != null || !movieMeta.imdbId.isNullOrBlank())
      ) {
        movieMeta = enrichImdbRating(movieMeta, forceRefresh = forceRefresh)
      }

      persistMetadata(pathKey, movieMeta)
      movieMeta
    }

  private suspend fun enrichImdbRating(
    base: MovieMetadata,
    forceRefresh: Boolean,
  ): MovieMetadata {
    val lookup = wyzieSearchRepository.fetchImdbRating(
      imdbId = base.imdbId,
      mediaType = base.mediaType,
      title = base.title,
      year = base.releaseYear,
      forceRefresh = forceRefresh,
    )
    if (!lookup.resolved && lookup.rating == null && lookup.genres.isEmpty() && lookup.directors.isEmpty() && lookup.cast.isEmpty()) {
      return base
    }
    return base.copy(
      imdbId = lookup.imdbId ?: base.imdbId,
      imdbRating = lookup.rating ?: base.imdbRating,
      imdbRatingFetched = lookup.resolved || lookup.rating != null,
      creditsFetched = lookup.resolved || lookup.genres.isNotEmpty() || lookup.directors.isNotEmpty() || lookup.cast.isNotEmpty(),
      genres = if (lookup.genres.isNotEmpty()) lookup.genres else base.genres,
      directors = if (lookup.directors.isNotEmpty()) lookup.directors else base.directors,
      cast = if (lookup.cast.isNotEmpty()) lookup.cast else base.cast,
    )
  }

  suspend fun enrichSeriesEpisodes(
    video: Video,
    metadata: MovieMetadata,
    seasons: List<Int>,
    forceRefresh: Boolean = false,
  ): MovieMetadata = withContext(Dispatchers.IO) {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    val missingSeasons = if (forceRefresh) {
      seasons.distinct()
    } else {
      seasons.distinct().filter { s ->
        val prefix = "S${s.toString().padStart(2, '0')}E"
        metadata.episodeTitles.keys.none { it.startsWith(prefix) } &&
          metadata.episodeOverviews.keys.none { it.startsWith(prefix) }
      }
    }
    if (missingSeasons.isEmpty() || metadata.tmdbId == null) {
      return@withContext metadata
    }
    val enriched = fetchEpisodeDetailsInto(metadata, missingSeasons)
    persistMetadata(pathKey, enriched)
    enriched
  }

  private suspend fun fetchEpisodeDetailsInto(
    base: MovieMetadata,
    seasons: List<Int>,
  ): MovieMetadata {
    val tmdbId = base.tmdbId ?: return base
    val epTitles = base.episodeTitles.toMutableMap()
    val epStills = base.episodeStills.toMutableMap()
    val epOverviews = base.episodeOverviews.toMutableMap()

    val seasonResults = coroutineScope {
      seasons.distinct().map { seasonNum ->
        async {
          seasonNum to runCatching {
            wyzieSearchRepository.getSeasonEpisodes(
              id = tmdbId,
              season = seasonNum,
              imdbId = base.imdbId,
              seriesTitle = base.title,
              seriesYear = base.releaseYear,
            ).getOrNull().orEmpty()
          }.getOrDefault(emptyList())
        }
      }.awaitAll()
    }

    for ((seasonNum, episodes) in seasonResults) {
      for (ep in episodes) {
        val key = episodeKey(seasonNum, ep.episode_number)
        ep.name?.takeIf { it.isNotBlank() }?.let { epTitles[key] = it }
        ep.still_path?.takeIf { it.isNotBlank() }?.let { path ->
          formatStillUrl(path)?.let { epStills[key] = it }
        }
        ep.overview?.takeIf { it.isNotBlank() }?.let { epOverviews[key] = it }
      }
    }

    return base.copy(
      episodeTitles = epTitles,
      episodeStills = epStills,
      episodeOverviews = epOverviews,
    )
  }

  private fun persistMetadata(pathKey: String, meta: MovieMetadata) {
    memoryCache[pathKey] = meta
    runCatching {
      cacheFileForPath(pathKey).writeText(json.encodeToString(meta))
    }
    _metadataRevision.update { it + 1 }
  }

  suspend fun applyTmdbMatch(
    video: Video,
    base: MovieMetadata?,
    tmdb: WyzieTmdbResult,
    seasonsToEnrich: List<Int> = emptyList(),
  ): MovieMetadata = withContext(Dispatchers.IO) {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    val sameEntry = base != null && base.tmdbId == tmdb.id && base.mediaType == tmdb.mediaType
    val durationFormatted = base?.durationFormatted?.takeIf { it.isNotBlank() }
      ?: video.durationFormatted.ifBlank {
        if (video.duration > 0) VideoScanUtils.formatDuration(video.duration) else ""
      }
    val resolution = base?.resolution?.takeIf { it.isNotBlank() } ?: if (video.height > 0) {
      when {
        video.height >= 2160 || video.width >= 3840 -> "4K"
        video.height >= 1080 || video.width >= 1920 -> "1080p"
        video.height >= 720 || video.width >= 1280 -> "720p"
        else -> "${video.height}p"
      }
    } else ""
    var updated = MovieMetadata(
      title = tmdb.title.takeIf { it.isNotBlank() } ?: base?.title ?: video.displayName,
      originalTitle = tmdb.originalTitle,
      releaseYear = tmdb.releaseYear ?: base?.releaseYear,
      durationFormatted = durationFormatted,
      resolution = resolution,
      synopsis = tmdb.overview?.takeIf { it.isNotBlank() },
      posterUrl = formatImageUrl(tmdb.poster, isBackdrop = false),
      backdropUrl = formatImageUrl(tmdb.backdrop, isBackdrop = true),
      voteAverage = tmdb.voteAverage?.toDouble(),
      imdbRating = tmdb.imdbRating,
      imdbRatingFetched = tmdb.imdbRating != null,
      tmdbId = tmdb.id,
      sourcePath = pathKey,
      isMovieOverride = base?.isMovieOverride,
      mediaType = tmdb.mediaType,
      imdbId = tmdb.imdbId,
      originalLanguage = tmdb.originalLanguage,
      originCountry = tmdb.originCountry,
      episodeTitles = if (sameEntry) base.episodeTitles else emptyMap(),
      episodeStills = if (sameEntry) base.episodeStills else emptyMap(),
      episodeOverviews = if (sameEntry) base.episodeOverviews else emptyMap(),
      isManuallyMatched = true,
    )
    if (tmdb.mediaType.equals("tv", ignoreCase = true) && seasonsToEnrich.isNotEmpty()) {
      updated = fetchEpisodeDetailsInto(updated, seasonsToEnrich.distinct())
    }
    if (updated.imdbRating == null || !updated.creditsFetched) {
      updated = enrichImdbRating(updated, forceRefresh = true)
    }
    persistMetadata(pathKey, updated)
    updated
  }

  suspend fun resetManualMatch(
    video: Video,
    seasonsToEnrich: List<Int> = emptyList(),
  ): MovieMetadata = withContext(Dispatchers.IO) {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    val existing = getCachedMetadata(video)
    if (existing != null && existing.isManuallyMatched) {
      persistMetadata(pathKey, existing.copy(isManuallyMatched = false))
    }
    getOrFetchMetadata(video = video, forceRefresh = true, seasonsToEnrich = seasonsToEnrich)
  }

  suspend fun saveCustomMetadata(video: Video, updated: MovieMetadata) = withContext(Dispatchers.IO) {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    val enriched = if (updated.sourcePath.isNullOrBlank()) updated.copy(sourcePath = pathKey) else updated
    persistMetadata(pathKey, enriched)
  }

  suspend fun setMovieOverride(video: Video, isMovie: Boolean) = withContext(Dispatchers.IO) {
    val pathKey = video.path.ifBlank { video.uri.toString() }
    val base = getCachedMetadata(video) ?: MovieMetadata(
      title = MediaInfoParser.parse(video.displayName.ifBlank { video.title }).title.ifBlank {
        video.displayName.substringBeforeLast('.').ifBlank { video.title }
      },
      durationFormatted = video.durationFormatted,
      sourcePath = pathKey,
    )
    val updated = base.copy(sourcePath = pathKey, isMovieOverride = isMovie)
    persistMetadata(pathKey, updated)
  }

  private fun formatImageUrl(path: String?, isBackdrop: Boolean): String? {
    if (path.isNullOrBlank()) return null
    val trimmed = path.trim()
    return when {
      trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
      trimmed.startsWith("/") -> {
        val size = if (isBackdrop) "w1280" else "w780"
        "https://image.tmdb.org/t/p/$size$trimmed"
      }
      else -> {
        val size = if (isBackdrop) "w1280" else "w780"
        "https://image.tmdb.org/t/p/$size/$trimmed"
      }
    }
  }

  private fun formatStillUrl(path: String?): String? {
    if (path.isNullOrBlank()) return null
    val trimmed = path.trim()
    return when {
      trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
      trimmed.startsWith("/") -> "https://image.tmdb.org/t/p/w500$trimmed"
      else -> "https://image.tmdb.org/t/p/w500/$trimmed"
    }
  }
}
