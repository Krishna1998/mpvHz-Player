/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import androidx.compose.runtime.Immutable

@Immutable
enum class SmartPlaylistKind(
  val title: String,
  val subtitle: String,
) {
  MOST_PLAYED("Most Played", "Your top tracks by play count"),
  RECENTLY_ADDED("Recently Added", "Newest tracks in your library"),
  NEVER_PLAYED("Never Played", "Tracks waiting to be discovered"),
  LOSSLESS("Lossless & Hi-Res", "FLAC, ALAC, WAV, DSD & lossless audio"),
}

private val LOSSLESS_EXTENSIONS = setOf("flac", "wav", "aiff", "aif", "dsf", "dff", "ape", "wv", "alac")

fun isLosslessAudioPath(pathOrUri: String?, mimeType: String? = null): Boolean {
  val normalizedMime = mimeType?.lowercase().orEmpty()
  if (
    normalizedMime.contains("flac") ||
      normalizedMime.contains("alac") ||
      normalizedMime.contains("wav") ||
      normalizedMime.contains("aiff") ||
      normalizedMime.contains("dsd") ||
      normalizedMime.contains("ape")
  ) {
    return true
  }
  val ext = pathOrUri?.substringBefore('?')?.substringAfterLast('.', "")?.lowercase().orEmpty()
  return ext in LOSSLESS_EXTENSIONS
}

fun isLosslessSong(song: MusicSong): Boolean = isLosslessAudioPath(song.path, song.mimeType)

fun resolveSmartPlaylistSongs(
  kind: SmartPlaylistKind,
  allSongs: List<MusicSong>,
  playStats: Map<String, SongPlayStat>,
): List<MusicSong> =
  when (kind) {
    SmartPlaylistKind.MOST_PLAYED ->
      allSongs
        .mapNotNull { song ->
          val stat = playStats[song.path]
          if (stat != null && stat.playCount > 0) song to stat else null
        }
        .sortedWith(
          compareByDescending<Pair<MusicSong, SongPlayStat>> { it.second.playCount }
            .thenByDescending { it.second.lastPlayedTimestamp },
        )
        .take(100)
        .map { it.first }

    SmartPlaylistKind.RECENTLY_ADDED ->
      allSongs.sortedByDescending { it.dateAdded }.take(100)

    SmartPlaylistKind.NEVER_PLAYED ->
      allSongs.filter { song -> (playStats[song.path]?.playCount ?: 0) == 0 }

    SmartPlaylistKind.LOSSLESS ->
      allSongs.filter(::isLosslessSong)
  }
