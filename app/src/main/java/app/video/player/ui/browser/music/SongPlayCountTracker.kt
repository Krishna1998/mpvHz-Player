/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import android.content.Context
import androidx.compose.runtime.Immutable
import app.video.player.database.dao.RecentlyPlayedDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.java.KoinJavaComponent.inject

@Immutable
data class SongPlayStat(
  val playCount: Int = 0,
  val lastPlayedTimestamp: Long = 0L,
  val lastEarlySkipTimestamp: Long = 0L,
)

/**
 * Tracks listening statistics (play count, last played timestamp, and early skip timestamp)
 * for songs. Powers the Smart Hybrid 12-spine Now Deck and smart playlists purely on-device.
 */
object SongPlayCountTracker {
  private const val PREFS_NAME = "audio_song_play_counts"
  private const val KEY_PREFIX_COUNT = "count_"
  private const val KEY_PREFIX_TIME = "time_"
  private const val KEY_PREFIX_SKIP = "skip_"
  private const val EARLY_SKIP_COOLDOWN_MS = 24L * 60L * 60L * 1000L

  private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  @Volatile private var isInitialized = false

  private val _stats = MutableStateFlow<Map<String, SongPlayStat>>(emptyMap())
  val stats: StateFlow<Map<String, SongPlayStat>> = _stats.asStateFlow()

  private var lastRecordedPath: String? = null
  private var lastRecordedTimeMs: Long = 0L

  fun init(context: Context) {
    if (isInitialized) return
    isInitialized = true
    scope.launch {
      loadStats(context.applicationContext)
    }
  }

  private suspend fun loadStats(context: Context) {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val map = mutableMapOf<String, SongPlayStat>()

    prefs.all.forEach { (key, value) ->
      when {
        key.startsWith(KEY_PREFIX_COUNT) && value is Int -> {
          val path = key.removePrefix(KEY_PREFIX_COUNT)
          val time = prefs.getLong(KEY_PREFIX_TIME + path, 0L)
          val skip = prefs.getLong(KEY_PREFIX_SKIP + path, 0L)
          map[path] = SongPlayStat(playCount = value, lastPlayedTimestamp = time, lastEarlySkipTimestamp = skip)
        }
        key.startsWith(KEY_PREFIX_SKIP) && value is Long -> {
          val path = key.removePrefix(KEY_PREFIX_SKIP)
          if (path !in map) {
            map[path] = SongPlayStat(lastEarlySkipTimestamp = value)
          }
        }
      }
    }

    // Seed from RecentlyPlayedDao history for existing user listens
    runCatching {
      val recentlyPlayedDao: RecentlyPlayedDao by inject(RecentlyPlayedDao::class.java)
      val recentList = recentlyPlayedDao.getRecentlyPlayed(limit = 200)
      for (entity in recentList) {
        val existing = map[entity.filePath]
        if (existing == null) {
          map[entity.filePath] = SongPlayStat(playCount = 1, lastPlayedTimestamp = entity.timestamp)
        } else if (existing.lastPlayedTimestamp < entity.timestamp) {
          map[entity.filePath] = existing.copy(lastPlayedTimestamp = entity.timestamp)
        }
      }
    }

    _stats.value = map
  }

  fun recordPlay(context: Context, filePath: String?) {
    if (filePath.isNullOrBlank()) return
    val now = System.currentTimeMillis()
    if (filePath == lastRecordedPath && now - lastRecordedTimeMs < 3000L) {
      return
    }
    lastRecordedPath = filePath
    lastRecordedTimeMs = now

    val appContext = context.applicationContext
    scope.launch {
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val currentCount = prefs.getInt(KEY_PREFIX_COUNT + filePath, 0)
      val newCount = currentCount + 1

      prefs.edit()
        .putInt(KEY_PREFIX_COUNT + filePath, newCount)
        .putLong(KEY_PREFIX_TIME + filePath, now)
        .remove(KEY_PREFIX_SKIP + filePath)
        .apply()

      val currentMap = _stats.value.toMutableMap()
      currentMap[filePath] = SongPlayStat(playCount = newCount, lastPlayedTimestamp = now, lastEarlySkipTimestamp = 0L)
      _stats.value = currentMap
    }
  }

  /**
   * Marks a song as early-skipped (e.g. skipped within 15s) so the Smart Hybrid Deck
   * temporarily rotates it out for 24 hours.
   */
  fun recordEarlySkip(context: Context, filePath: String?) {
    if (filePath.isNullOrBlank()) return
    val now = System.currentTimeMillis()
    val appContext = context.applicationContext
    scope.launch {
      val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit().putLong(KEY_PREFIX_SKIP + filePath, now).apply()

      val currentMap = _stats.value.toMutableMap()
      val existing = currentMap[filePath] ?: SongPlayStat()
      currentMap[filePath] = existing.copy(lastEarlySkipTimestamp = now)
      _stats.value = currentMap
    }
  }

  /**
   * Builds the Smart Hybrid 12-Spine Now Deck (purely on-device, deterministic daily rotation):
   * - 1 Currently Playing track (if active and present in library)
   * - 4 Most Played / Most Completed (excluding early-skipped tracks from the last 24h)
   * - 3 Newly Added tracks
   * - 2 Favorites tracks
   * - 2 Forgotten Gems (unplayed or oldest listened tracks)
   * Automatically deduplicates and backfills remaining slots up to [limit].
   */
  fun getSmartDeckSongs(
    allSongs: List<MusicSong>,
    favoritePaths: Set<String>,
    currentPlayingUriOrPath: String?,
    limit: Int = 12,
    statsSnapshot: Map<String, SongPlayStat> = _stats.value,
    nowMs: Long = System.currentTimeMillis(),
  ): List<MusicSong> {
    if (allSongs.isEmpty() || limit <= 0) return emptyList()

    val result = ArrayList<MusicSong>(limit.coerceAtMost(allSongs.size))
    val usedPaths = HashSet<String>(limit * 2)

    fun isRecentlySkipped(song: MusicSong): Boolean {
      val skipAt = statsSnapshot[song.path]?.lastEarlySkipTimestamp ?: 0L
      return skipAt > 0L && (nowMs - skipAt) < EARLY_SKIP_COOLDOWN_MS
    }

    fun tryAdd(song: MusicSong): Boolean {
      if (result.size >= limit) return false
      if (!usedPaths.add(song.path)) return false
      result.add(song)
      return true
    }

    // 1. Currently playing track always takes the front slot
    if (!currentPlayingUriOrPath.isNullOrBlank()) {
      allSongs.firstOrNull {
        it.path == currentPlayingUriOrPath || it.uri.toString() == currentPlayingUriOrPath
      }?.let { tryAdd(it) }
    }

    val eligible = allSongs.filterNot(::isRecentlySkipped).ifEmpty { allSongs }

    // 2. Top 4 Most Played / Recently Completed
    eligible
      .filter { (statsSnapshot[it.path]?.playCount ?: 0) > 0 }
      .sortedWith(
        compareByDescending<MusicSong> { statsSnapshot[it.path]?.playCount ?: 0 }
          .thenByDescending { statsSnapshot[it.path]?.lastPlayedTimestamp ?: 0L }
      )
      .let { list ->
        var added = 0
        for (song in list) {
          if (added >= 4 || result.size >= limit) break
          if (tryAdd(song)) added++
        }
      }

    // 3. Top 3 Newly Added
    eligible
      .sortedByDescending { it.dateAdded }
      .let { list ->
        var added = 0
        for (song in list) {
          if (added >= 3 || result.size >= limit) break
          if (tryAdd(song)) added++
        }
      }

    // 4. Up to 2 Favorites
    if (favoritePaths.isNotEmpty()) {
      eligible
        .filter { it.path in favoritePaths }
        .sortedByDescending { it.dateAdded }
        .let { list ->
          var added = 0
          for (song in list) {
            if (added >= 2 || result.size >= limit) break
            if (tryAdd(song)) added++
          }
        }
    }

    // 5. Up to 2 Forgotten Gems (unplayed or oldest played, stable daily rotation)
    val daySeed = nowMs / (24L * 60L * 60L * 1000L)
    eligible
      .filter { it.path !in usedPaths }
      .sortedBy { statsSnapshot[it.path]?.lastPlayedTimestamp ?: 0L }
      .let { candidates ->
        val pool = candidates.take(24).shuffled(java.util.Random(daySeed))
        var added = 0
        for (song in pool) {
          if (added >= 2 || result.size >= limit) break
          if (tryAdd(song)) added++
        }
      }

    // 6. Backfill remaining slots cleanly
    for (song in eligible) {
      if (result.size >= limit) break
      tryAdd(song)
    }
    for (song in allSongs) {
      if (result.size >= limit) break
      tryAdd(song)
    }

    return result
  }

  /**
   * Returns songs for the "Jump Back In" hero carousel:
   * - When user has listened to songs: displays most listened songs (highest play count, then latest timestamp).
   *   If fewer than [limit] have been listened to, backfills remaining slots with unplayed library songs.
   * - If the user has NOT listened to any songs yet: preserves the exact default library order (`allSongs.take(limit)`).
   */
  fun getHeroSongs(allSongs: List<MusicSong>, limit: Int = 8): List<MusicSong> {
    if (allSongs.isEmpty()) return emptyList()

    val currentStats = _stats.value
    val listenedSongs = allSongs.filter { song ->
      val stat = currentStats[song.path]
      stat != null && stat.playCount > 0
    }.sortedWith(
      compareByDescending<MusicSong> { currentStats[it.path]?.playCount ?: 0 }
        .thenByDescending { currentStats[it.path]?.lastPlayedTimestamp ?: 0L }
    )

    return if (listenedSongs.isNotEmpty()) {
      if (listenedSongs.size >= limit) {
        listenedSongs.take(limit)
      } else {
        val listenedPaths = listenedSongs.mapTo(HashSet()) { it.path }
        val remaining = allSongs.filter { it.path !in listenedPaths }
        listenedSongs + remaining.take(limit - listenedSongs.size)
      }
    } else {
      allSongs.take(limit)
    }
  }

  fun hasListenedSongs(allSongs: List<MusicSong>): Boolean {
    val currentStats = _stats.value
    return allSongs.any { song ->
      val stat = currentStats[song.path]
      stat != null && stat.playCount > 0
    }
  }

  fun getPlayCount(filePath: String): Int {
    return _stats.value[filePath]?.playCount ?: 0
  }
}

