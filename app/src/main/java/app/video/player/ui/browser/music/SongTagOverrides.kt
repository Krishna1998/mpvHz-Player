/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import android.content.Context

data class SongTagOverride(
  val title: String,
  val artist: String,
  val album: String,
)

object SongTagOverrides {
  private const val PREFS_NAME = "audio_song_tag_overrides"
  private const val SEP = "\u0001"

  fun set(
    context: Context,
    path: String,
    title: String,
    artist: String,
    album: String,
  ) {
    if (path.isBlank()) return
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val encoded =
      listOf(title.trim(), artist.trim(), album.trim()).joinToString(SEP) {
        it.replace(SEP, " ")
      }
    prefs.edit().putString(path, encoded).apply()
  }

  fun get(context: Context, path: String): SongTagOverride? {
    if (path.isBlank()) return null
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(path, null) ?: return null
    val parts = raw.split(SEP)
    if (parts.size < 3) return null
    return SongTagOverride(
      title = parts[0],
      artist = parts[1],
      album = parts[2],
    )
  }

  fun applyTo(context: Context, songs: List<MusicSong>): List<MusicSong> {
    if (songs.isEmpty()) return songs
    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val all = prefs.all
    if (all.isEmpty()) return songs
    return songs.map { song ->
      val raw = all[song.path] as? String ?: return@map song
      val parts = raw.split(SEP)
      if (parts.size < 3) return@map song
      val newTitle = parts[0].ifBlank { song.title }
      val newArtist = parts[1].ifBlank { song.artist }
      val newAlbum = parts[2].ifBlank { song.album }
      song.copy(
        title = newTitle,
        artist = newArtist,
        album = newAlbum,
        hasAlbumTag = newAlbum.isNotBlank() && newAlbum != "Unknown Album",
      )
    }
  }
}
