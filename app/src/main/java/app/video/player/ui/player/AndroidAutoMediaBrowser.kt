/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import android.text.format.DateUtils
import android.util.Log
import androidx.media.MediaBrowserServiceCompat
import app.video.player.data.youtube.YouTubeTabStore
import app.video.player.database.dao.AudiobookDao
import app.video.player.database.repository.PlaylistRepository
import app.video.player.domain.media.model.Video
import app.video.player.ui.browser.music.MusicLibraryScanner
import app.video.player.ui.browser.music.MusicSong
import app.video.player.utils.media.MediaUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.io.File

@Suppress("DEPRECATION")
internal class AndroidAutoMediaBrowser(
  private val context: Context,
  private val scope: CoroutineScope,
) : KoinComponent {
  companion object {
    private const val TAG = "AndroidAutoBrowser"
    const val ROOT_ID = "root_id"
    private const val NODE_MUSIC = "auto_music"
    private const val NODE_PLAYLISTS = "auto_playlists"
    private const val NODE_AUDIOBOOKS = "auto_audiobooks"
    private const val NODE_YOUTUBE_SAVED = "auto_yt_saved"
    private const val PREFIX_PLAYLIST = "auto_playlist:"
    private const val PREFIX_SONG = "auto_song:"
    private const val PREFIX_PLAYLIST_ITEM = "auto_pl_item:"
    private const val PREFIX_AUDIOBOOK = "auto_audiobook:"
    private const val PREFIX_YT = "auto_yt:"
  }

  private val playlistRepository: PlaylistRepository by inject()
  private val audiobookDao: AudiobookDao by inject()
  private val youTubeTabStore: YouTubeTabStore by inject()

  @Volatile
  private var cachedSongs: List<MusicSong> = emptyList()

  fun loadChildren(
    parentId: String,
    result: MediaBrowserServiceCompat.Result<MutableList<MediaBrowserCompat.MediaItem>>,
  ) {
    result.detach()
    scope.launch(Dispatchers.IO) {
      val items = runCatching {
        when {
          parentId == ROOT_ID -> buildRootItems()
          parentId == NODE_MUSIC -> buildMusicItems()
          parentId == NODE_PLAYLISTS -> buildPlaylistFolders()
          parentId.startsWith(PREFIX_PLAYLIST) -> {
            val playlistId = parentId.removePrefix(PREFIX_PLAYLIST).toIntOrNull()
            if (playlistId != null) buildPlaylistItems(playlistId) else mutableListOf()
          }
          parentId == NODE_AUDIOBOOKS -> buildAudiobookItems()
          parentId == NODE_YOUTUBE_SAVED -> buildYouTubeSavedItems()
          else -> mutableListOf()
        }
      }.getOrElse { error ->
        Log.e(TAG, "Failed to load Android Auto children for $parentId", error)
        mutableListOf()
      }
      result.sendResult(items)
    }
  }

  fun playFromMediaId(mediaId: String) {
    scope.launch(Dispatchers.IO) {
      runCatching {
        when {
          mediaId.startsWith(PREFIX_SONG) -> {
            val id = mediaId.removePrefix(PREFIX_SONG).toLongOrNull() ?: return@runCatching
            val songs = cachedSongs.ifEmpty { MusicLibraryScanner.scanSongs(context).also { cachedSongs = it } }
            val index = songs.indexOfFirst { it.id == id }.coerceAtLeast(0)
            if (songs.isNotEmpty()) {
              MediaUtils.playFiles(songs.map { it.toVideo() }, context, startIndex = index, launchSource = "android_auto")
            }
          }
          mediaId.startsWith(PREFIX_PLAYLIST_ITEM) -> {
            val parts = mediaId.removePrefix(PREFIX_PLAYLIST_ITEM).split(":", limit = 2)
            val playlistId = parts.getOrNull(0)?.toIntOrNull() ?: return@runCatching
            val index = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val items = playlistRepository.getPlaylistItems(playlistId)
            val videos = items.map { item ->
              val file = File(item.filePath)
              Video(
                id = item.id.toLong(),
                title = item.fileName,
                displayName = item.fileName,
                path = item.filePath,
                uri = Uri.fromFile(file),
                duration = 0L,
                durationFormatted = "",
                size = 0L,
                sizeFormatted = "",
                dateModified = 0L,
                dateAdded = 0L,
                mimeType = "audio/*",
                bucketId = "",
                bucketDisplayName = "",
                width = 0,
                height = 0,
                fps = 0f,
                resolution = "",
                isAudio = true,
              )
            }
            if (videos.isNotEmpty()) {
              MediaUtils.playFiles(videos, context, startIndex = index.coerceIn(videos.indices), launchSource = "android_auto")
            }
          }
          mediaId.startsWith(PREFIX_AUDIOBOOK) -> {
            val bookId = mediaId.removePrefix(PREFIX_AUDIOBOOK).toLongOrNull() ?: return@runCatching
            val book = audiobookDao.getBook(bookId) ?: return@runCatching
            val firstTrack = book.orderedTracks.firstOrNull() ?: return@runCatching
            val intent = Intent(context, PlayerActivity::class.java).apply {
              action = Intent.ACTION_VIEW
              data = Uri.parse(firstTrack.uri)
              putExtra(AudiobookPlayback.EXTRA_BOOK_ID, bookId)
              putExtra(AudiobookPlayback.EXTRA_TRACK_ID, firstTrack.id)
              putExtra("launch_source", "android_auto")
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
          }
          mediaId.startsWith(PREFIX_YT) -> {
            val videoId = mediaId.removePrefix(PREFIX_YT)
            val ytUrl = "https://www.youtube.com/watch?v=$videoId"
            val intent = Intent(context, PlayerActivity::class.java).apply {
              action = Intent.ACTION_VIEW
              data = Uri.parse(ytUrl)
              putExtra("audio_only", true)
              putExtra("launch_source", "android_auto")
              addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
          }
        }
      }.onFailure { error ->
        Log.e(TAG, "Failed to play mediaId=$mediaId", error)
      }
    }
  }

  fun playFromSearch(query: String?) {
    scope.launch(Dispatchers.IO) {
      val trimmed = query?.trim().orEmpty()
      val songs = cachedSongs.ifEmpty { MusicLibraryScanner.scanSongs(context).also { cachedSongs = it } }
      if (songs.isEmpty()) return@launch
      val matchIndex = if (trimmed.isBlank()) {
        0
      } else {
        songs.indexOfFirst {
          it.title.contains(trimmed, ignoreCase = true) ||
            it.artist.contains(trimmed, ignoreCase = true) ||
            it.album.contains(trimmed, ignoreCase = true)
        }.takeIf { it >= 0 } ?: 0
      }
      MediaUtils.playFiles(songs.map { it.toVideo() }, context, startIndex = matchIndex, launchSource = "android_auto")
    }
  }

  private fun buildRootItems(): MutableList<MediaBrowserCompat.MediaItem> =
    mutableListOf(
      browsableItem(NODE_MUSIC, "All Music", "Local songs"),
      browsableItem(NODE_PLAYLISTS, "Playlists", "Your audio playlists"),
      browsableItem(NODE_AUDIOBOOKS, "Audiobooks", "Local audiobooks"),
      browsableItem(NODE_YOUTUBE_SAVED, "YouTube Saved", "Saved YouTube & Music"),
    )

  private suspend fun buildMusicItems(): MutableList<MediaBrowserCompat.MediaItem> {
    val songs = MusicLibraryScanner.scanSongs(context).also { cachedSongs = it }
    return songs.take(250).map { song ->
      val desc = MediaDescriptionCompat.Builder()
        .setMediaId("$PREFIX_SONG${song.id}")
        .setTitle(song.title)
        .setSubtitle(song.artist.ifBlank { song.album })
        .setIconUri(song.albumArtUri)
        .build()
      MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }.toMutableList()
  }

  private suspend fun buildPlaylistFolders(): MutableList<MediaBrowserCompat.MediaItem> {
    val playlists = playlistRepository.observeAllPlaylists(isAudio = true).first()
    return playlists.map { playlist ->
      browsableItem("$PREFIX_PLAYLIST${playlist.id}", playlist.name, "Playlist")
    }.toMutableList()
  }

  private suspend fun buildPlaylistItems(playlistId: Int): MutableList<MediaBrowserCompat.MediaItem> {
    val items = playlistRepository.getPlaylistItems(playlistId)
    return items.mapIndexed { index, item ->
      val desc = MediaDescriptionCompat.Builder()
        .setMediaId("$PREFIX_PLAYLIST_ITEM$playlistId:$index")
        .setTitle(item.fileName)
        .build()
      MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }.toMutableList()
  }

  private suspend fun buildAudiobookItems(): MutableList<MediaBrowserCompat.MediaItem> {
    val books = audiobookDao.observeLibrary().first()
    return books.map { bookWithTracks ->
      val book = bookWithTracks.book
      val desc = MediaDescriptionCompat.Builder()
        .setMediaId("$PREFIX_AUDIOBOOK${book.id}")
        .setTitle(book.title)
        .setSubtitle(book.author.ifBlank { "Audiobook" })
        .build()
      MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }.toMutableList()
  }

  private fun buildYouTubeSavedItems(): MutableList<MediaBrowserCompat.MediaItem> {
    val saved = youTubeTabStore.saved.value
    return saved.take(100).map { item ->
      val desc = MediaDescriptionCompat.Builder()
        .setMediaId("$PREFIX_YT${item.videoId}")
        .setTitle(item.title)
        .setSubtitle(item.channelName)
        .setIconUri(item.thumbnailUrl.takeIf(String::isNotBlank)?.let(Uri::parse))
        .build()
      MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)
    }.toMutableList()
  }

  private fun browsableItem(
    mediaId: String,
    title: String,
    subtitle: String? = null,
  ): MediaBrowserCompat.MediaItem {
    val desc = MediaDescriptionCompat.Builder()
      .setMediaId(mediaId)
      .setTitle(title)
      .setSubtitle(subtitle)
      .build()
    return MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_BROWSABLE)
  }

  private fun MusicSong.toVideo(): Video =
    Video(
      id = id,
      title = title,
      displayName = title,
      path = path,
      uri = uri,
      duration = durationMs,
      durationFormatted = DateUtils.formatElapsedTime(durationMs / 1000),
      size = size,
      sizeFormatted = "",
      dateModified = dateModified,
      dateAdded = dateAdded,
      mimeType = "audio/*",
      bucketId = "",
      bucketDisplayName = "",
      width = 0,
      height = 0,
      fps = 0f,
      resolution = "",
      isAudio = true,
      artist = artist,
    )
}
