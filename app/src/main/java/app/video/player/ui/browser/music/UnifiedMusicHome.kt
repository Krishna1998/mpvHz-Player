/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import android.text.format.DateUtils
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.database.entities.PlaylistEntity
import app.video.player.domain.media.model.Video
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.browser.cards.MediaSelectionListGap
import app.video.player.ui.browser.cards.mediaSelectionNeighbors
import app.video.player.ui.browser.components.ExpressiveScrollBar
import app.video.player.ui.browser.components.LocalBrowserTopBarContentPadding
import app.video.player.ui.browser.components.fastScrollGlyph
import app.video.player.ui.browser.components.mediaItemMotion
import app.video.player.ui.browser.components.rememberSwipePlaybackInfo
import app.video.player.ui.browser.components.rememberVideoSwipeActions
import app.video.player.ui.browser.selection.SelectionManager
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.theme.AppShapeScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private fun songCodecLabel(song: MusicSong): String {
  val ext = song.path.substringAfterLast('.', "").uppercase()
  return when (ext) {
    "FLAC", "WAV", "ALAC", "AIFF", "AIF", "DSF", "DFF" -> "FLAC"
    "OPUS", "OGG" -> "OPUS"
    "M4A", "AAC" -> "M4A"
    "MP3" -> "MP3"
    else -> ext.takeIf { it.length in 2..4 } ?: "AUDIO"
  }
}

private data class AudioFolderSummary(
  val path: String,
  val name: String,
  val count: Int,
)

@Composable
internal fun UnifiedMusicHomeContent(
  songs: List<MusicSong>,
  albums: List<MusicAlbum>,
  artists: List<MusicArtist>,
  playlists: List<PlaylistEntity>,
  favoritePaths: Set<String>,
  recentlyPlayedFilePath: String?,
  isPlaybackActive: Boolean,
  coverArtSizeDp: Int,
  selectionManager: SelectionManager<MusicSong, Long>,
  listState: LazyListState,
  onSongClick: (MusicSong) -> Unit,
  onSongLongClick: (MusicSong) -> Unit,
  onToggleFavorite: (MusicSong) -> Unit,
  onSongsChanged: () -> Unit,
  onShuffleAll: () -> Unit,
  onPlayAll: () -> Unit,
  onOpenFavorites: () -> Unit,
  onOpenPlaylists: () -> Unit,
  onOpenFolders: () -> Unit,
  onOpenFolderPath: () -> Unit,
  onAlbumClick: (MusicAlbum) -> Unit,
  onArtistClick: (MusicArtist) -> Unit,
  onPlaylistClick: (PlaylistEntity) -> Unit,
  onSmartPlaylistClick: (SmartPlaylistKind) -> Unit,
  onCreatePlaylist: () -> Unit,
) {
  if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()) {
    EmptyMusicState(text = "No songs found")
    return
  }

  val context = LocalContext.current
  val navBarHeight = LocalNavigationBarHeight.current
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  val cardPalette = rememberUnifiedMediaCardPalette()
  val borderScale = rememberSurfaceBorderScale()

  val playStats by SongPlayCountTracker.stats.collectAsState()
  val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()
  val playingUri = sessionState.currentItem?.originalUri
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val isSessionPlaying = paused != true

  fun MusicSong.isNowPlaying(): Boolean =
    when {
      !isPlaybackActive -> false
      playingUri != null -> uri.toString() == playingUri || path == playingUri
      else -> recentlyPlayedFilePath != null && path == recentlyPlayedFilePath
    }

  val smartDeckSongs = remember(songs, favoritePaths, playingUri, playStats) {
    SongPlayCountTracker.getSmartDeckSongs(
      allSongs = songs,
      favoritePaths = favoritePaths,
      currentPlayingUriOrPath = playingUri ?: recentlyPlayedFilePath,
      limit = 12,
      statsSnapshot = playStats,
    )
  }

  val codecCounts = remember(songs) {
    var flac = 0
    var opus = 0
    var m4a = 0
    for (s in songs) {
      when (songCodecLabel(s)) {
        "FLAC" -> flac++
        "OPUS" -> opus++
        "M4A" -> m4a++
      }
    }
    Triple(flac, opus, m4a)
  }

  val folderSummaries = remember(songs) {
    songs
      .groupBy { File(it.path).parent ?: "" }
      .filterKeys { it.isNotBlank() }
      .map { (path, list) ->
        AudioFolderSummary(
          path = path,
          name = File(path).name.ifBlank { path },
          count = list.size,
        )
      }
      .sortedByDescending { it.count }
      .take(12)
  }

  val albumArtByArtist = remember(songs) {
    val map = HashMap<String, MusicSong>()
    for (s in songs) {
      val key = s.artist.lowercase().trim()
      if (key !in map) map[key] = s
    }
    map
  }

  val smartCounts = remember(songs, playStats) {
    SmartPlaylistKind.entries.associateWith { kind ->
      resolveSmartPlaylistSongs(kind, songs, playStats).size
    }
  }

  val swipeVideos by produceState(initialValue = emptyList<Video>(), songs) {
    value = withContext(Dispatchers.Default) { songs.map { it.toVideo() } }
  }
  val swipePlaybackInfo = rememberSwipePlaybackInfo(swipeVideos)
  val swipeActions = rememberVideoSwipeActions(audioOnly = true, onChanged = onSongsChanged)

  val horizontalEdgeTrap = remember {
    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
      override fun onPostScroll(
        consumed: androidx.compose.ui.geometry.Offset,
        available: androidx.compose.ui.geometry.Offset,
        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
      ): androidx.compose.ui.geometry.Offset =
        if (available.x != 0f) androidx.compose.ui.geometry.Offset(x = available.x, y = 0f)
        else androidx.compose.ui.geometry.Offset.Zero

      override suspend fun onPostFling(
        consumed: androidx.compose.ui.unit.Velocity,
        available: androidx.compose.ui.unit.Velocity,
      ): androidx.compose.ui.unit.Velocity =
        if (available.x != 0f) androidx.compose.ui.unit.Velocity(x = available.x, y = 0f)
        else androidx.compose.ui.unit.Velocity.Zero
    }
  }

  val canScroll by remember(listState) {
    derivedStateOf { listState.canScrollBackward || listState.canScrollForward }
  }

  // Compute song section header offset so scrollbar glyphs map accurately to All Songs rows
  val preSongsItemCount = remember(smartDeckSongs.isNotEmpty(), artists.isNotEmpty(), albums.isNotEmpty(), folderSummaries.isNotEmpty()) {
    var count = 2 // quick_grid + songs_header
    if (smartDeckSongs.isNotEmpty()) count += 1
    if (artists.isNotEmpty()) count += 1
    if (albums.isNotEmpty()) count += 1
    count += 1 // playlists rail (always includes smart playlists + New)
    if (folderSummaries.isNotEmpty()) count += 1
    count
  }

  Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
      state = listState,
      modifier = Modifier.fillMaxSize(),
      contentPadding = PaddingValues(
        start = 10.dp,
        top = topBarPadding + 6.dp,
        end = 10.dp,
        bottom = navBarHeight + 12.dp,
      ),
      verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap),
    ) {
      // 1. Swipeable Smart 12-Spine Poster Now Deck (no arrow buttons)
      if (smartDeckSongs.isNotEmpty()) {
        item(key = "smart_now_deck", contentType = "now_deck") {
          SwipeablePosterSpineDeck(
            deckSongs = smartDeckSongs,
            playingUri = playingUri,
            recentlyPlayedFilePath = recentlyPlayedFilePath,
            isPlaybackActive = isPlaybackActive,
            isSessionPlaying = isSessionPlaying,
            horizontalEdgeTrap = horizontalEdgeTrap,
            onSongClick = { song -> onSongClick(song) },
            onTogglePlaySong = { song ->
              if (song.isNowPlaying()) {
                PlaybackSession.togglePause()
              } else {
                onSongClick(song)
              }
            },
          )
        }
      }

      // 2. Spotify-style 2x2 Quick Library Tiles (Favorites, Playlists, Folders, Shuffle All)
      item(key = "quick_library_grid", contentType = "quick_grid") {
        val favCount = remember(songs, favoritePaths) { songs.count { it.path in favoritePaths } }
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            QuickLibraryTile(
              title = "Favorites",
              subtitle = "$favCount songs",
              icon = Icons.RoundedFilled.Favorite,
              iconTint = MaterialTheme.colorScheme.error,
              iconBg = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
              onClick = onOpenFavorites,
              modifier = Modifier.weight(1f),
            )
            QuickLibraryTile(
              title = "Playlists",
              subtitle = "${playlists.size + SmartPlaylistKind.entries.size} lists",
              icon = Icons.RoundedFilled.QueueMusic,
              iconTint = MaterialTheme.colorScheme.primary,
              iconBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
              onClick = onOpenPlaylists,
              modifier = Modifier.weight(1f),
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            QuickLibraryTile(
              title = "Folders",
              subtitle = "${folderSummaries.size} dirs",
              icon = Icons.RoundedFilled.Folder,
              iconTint = MaterialTheme.colorScheme.tertiary,
              iconBg = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.14f),
              onClick = onOpenFolders,
              modifier = Modifier.weight(1f),
            )
            QuickLibraryTile(
              title = "Shuffle All",
              subtitle = "${songs.size} tracks",
              icon = Icons.RoundedFilled.Shuffle,
              iconTint = MaterialTheme.colorScheme.secondary,
              iconBg = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
              onClick = onShuffleAll,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      // 3. Artists Horizontal Rail
      if (artists.isNotEmpty()) {
        item(key = "artists_rail", contentType = "artists_rail") {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            SectionTitleRow(title = "Artists", trailing = "${artists.size}")
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
              modifier = Modifier.fillMaxWidth().nestedScroll(horizontalEdgeTrap),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
              itemsIndexed(artists.take(24), key = { _, it -> it.id }) { _, artist ->
                val sampleSong = albumArtByArtist[artist.name.lowercase().trim()]
                Column(
                  modifier = Modifier
                    .width(78.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onArtistClick(artist) }
                    .padding(vertical = 4.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  Box(
                    modifier = Modifier
                      .size(70.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (sampleSong != null) {
                      LocalAlbumArtImage(
                        uri = sampleSong.albumArtUri,
                        audioSong = sampleSong,
                        contentDescription = artist.name,
                        modifier = Modifier.fillMaxSize(),
                      )
                    } else {
                      ArtistAvatarImage(artistName = artist.name, modifier = Modifier.fillMaxSize(), iconSize = 30.dp)
                    }
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = artist.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = if (artist.songCount == 1) "1 song" else "${artist.songCount} songs",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }
            }
          }
        }
      }

      // 4. Albums Horizontal Rail
      if (albums.isNotEmpty()) {
        item(key = "albums_rail", contentType = "albums_rail") {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            SectionTitleRow(title = "Albums", trailing = "${albums.size}")
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
              modifier = Modifier.fillMaxWidth().nestedScroll(horizontalEdgeTrap),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
              itemsIndexed(albums.take(24), key = { _, it -> it.id }) { _, album ->
                Column(
                  modifier = Modifier
                    .width(118.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onAlbumClick(album) },
                ) {
                  Box(
                    modifier = Modifier
                      .size(118.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                  ) {
                    LocalAlbumArtImage(
                      uri = album.albumArtUri,
                      audioSong = album.artworkSong,
                      contentDescription = album.title,
                      modifier = Modifier.fillMaxSize(),
                    )
                  }
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = album.title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    text = album.artist,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }

      // 5. Playlists Horizontal Rail (Smart + User + New)
      item(key = "playlists_rail", contentType = "playlists_rail") {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
          SectionTitleRow(
            title = "Playlists",
            trailing = "Manage ›",
            onTrailingClick = onOpenPlaylists,
          )
          Spacer(modifier = Modifier.height(8.dp))
          LazyRow(
            modifier = Modifier.fillMaxWidth().nestedScroll(horizontalEdgeTrap),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
          ) {
            itemsIndexed(SmartPlaylistKind.entries, key = { _, k -> "smart_${k.name}" }) { _, kind ->
              val count = smartCounts[kind] ?: 0
              Surface(
                modifier = Modifier
                  .width(164.dp)
                  .height(62.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { onSmartPlaylistClick(kind) },
                shape = RoundedCornerShape(14.dp),
                color = cardPalette.containerColor,
                border = cardPalette.border,
              ) {
                Row(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.QueueMusic,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(20.dp),
                    )
                  }
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = kind.title,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      color = cardPalette.titleColor,
                    )
                    Text(
                      text = "$count songs",
                      style = MaterialTheme.typography.labelSmall,
                      color = cardPalette.subtitleColor,
                      maxLines = 1,
                    )
                  }
                }
              }
            }
            itemsIndexed(playlists, key = { _, p -> "pl_${p.id}" }) { _, playlist ->
              Surface(
                modifier = Modifier
                  .width(156.dp)
                  .height(62.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { onPlaylistClick(playlist) },
                shape = RoundedCornerShape(14.dp),
                color = cardPalette.containerColor,
                border = cardPalette.border,
              ) {
                Row(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(40.dp)
                      .clip(RoundedCornerShape(10.dp))
                      .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.PlaylistPlay,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.secondary,
                      modifier = Modifier.size(22.dp),
                    )
                  }
                  Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = cardPalette.titleColor,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
            }
            item(key = "create_playlist_chip") {
              Surface(
                modifier = Modifier
                  .height(62.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .clickable { onCreatePlaylist() },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                border = if (borderScale > 0f) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f * borderScale)) else null,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 16.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Add,
                    contentDescription = "New Playlist",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Text(
                    text = "New",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }

      // 6. Folders Compact Horizontal Strip
      if (folderSummaries.isNotEmpty()) {
        item(key = "folders_strip", contentType = "folders_strip") {
          Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            SectionTitleRow(
              title = "Folders",
              trailing = "Browse ›",
              onTrailingClick = onOpenFolders,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
              modifier = Modifier.fillMaxWidth().nestedScroll(horizontalEdgeTrap),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
              itemsIndexed(folderSummaries, key = { _, f -> f.path }) { _, folder ->
                Surface(
                  modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenFolderPath() },
                  shape = RoundedCornerShape(12.dp),
                  color = cardPalette.containerColor,
                  border = cardPalette.border,
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Folder,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                    Text(
                      text = folder.name,
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.SemiBold,
                      color = cardPalette.titleColor,
                      maxLines = 1,
                    )
                    Surface(
                      shape = CircleShape,
                      color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                      Text(
                        text = "${folder.count}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 7. All Songs Header + Spotify-grade Toolbar
      item(key = "all_songs_header", contentType = "songs_header") {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "All Songs (${songs.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
              )
              val (flac, opus, m4a) = codecCounts
              val specParts = buildList {
                if (flac > 0) add("$flac FLAC")
                if (opus > 0) add("$opus OPUS")
                if (m4a > 0) add("$m4a M4A")
              }
              if (specParts.isNotEmpty()) {
                Text(
                  text = specParts.joinToString(" · "),
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = FontFamily.Monospace,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                modifier = Modifier
                  .size(38.dp)
                  .clip(CircleShape)
                  .clickable { onShuffleAll() },
                shape = CircleShape,
                color = cardPalette.containerColor,
                border = cardPalette.border,
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Shuffle,
                    contentDescription = "Shuffle All",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Button(
                onClick = onPlayAll,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.PlayArrow,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                  text = "Play All",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.Bold,
                )
              }
            }
          }
        }
      }

      // 8. Full All Songs Catalog
      itemsIndexed(
        items = songs,
        key = { _, song -> song.id },
        contentType = { _, _ -> "song_list_row" },
      ) { index, song ->
        val video = remember(song) { song.toVideo() }
        val isWatched = swipePlaybackInfo[song.path]?.isWatched ?: false
        SongListItem(
          song = song,
          modifier = mediaItemMotion(),
          isSelected = selectionManager.isSelected(song),
          selectionNeighbors = mediaSelectionNeighbors(index, songs.size, 1) { neighbor ->
            selectionManager.isSelected(songs[neighbor])
          },
          isPlaying = song.isNowPlaying(),
          coverArtSizeDp = coverArtSizeDp,
          isFavorite = song.path in favoritePaths,
          onFavoriteClick = { onToggleFavorite(song) },
          onClick = { onSongClick(song) },
          onLongClick = { onSongLongClick(song) },
          isWatched = isWatched,
          onSwipeAction = if (selectionManager.isInSelectionMode || !song.path.startsWith('/')) null else {
            action -> swipeActions.video(video, isWatched, action)
          },
        )
      }
    }

    if (canScroll && songs.size >= 8) {
      ExpressiveScrollBar(
        listState = listState,
        dragLabelProvider = { listIndex ->
          val songIndex = listIndex - preSongsItemCount
          if (songIndex in songs.indices) fastScrollGlyph(songs[songIndex].title) else null
        },
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .padding(end = 2.dp, top = topBarPadding + 6.dp, bottom = navBarHeight + 6.dp),
      )
    }
  }
}

@Composable
private fun SwipeablePosterSpineDeck(
  deckSongs: List<MusicSong>,
  playingUri: String?,
  recentlyPlayedFilePath: String?,
  isPlaybackActive: Boolean,
  isSessionPlaying: Boolean,
  horizontalEdgeTrap: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
  onSongClick: (MusicSong) -> Unit,
  onTogglePlaySong: (MusicSong) -> Unit,
) {
  val shelfState = rememberLazyListState()
  var selectedPath by remember { mutableStateOf<String?>(null) }

  val activeSongIndex = remember(deckSongs, selectedPath, playingUri, recentlyPlayedFilePath, isPlaybackActive) {
    val playingIdx = if (isPlaybackActive) {
      deckSongs.indexOfFirst {
        (playingUri != null && (it.uri.toString() == playingUri || it.path == playingUri)) ||
          (playingUri == null && recentlyPlayedFilePath != null && it.path == recentlyPlayedFilePath)
      }
    } else -1
    when {
      playingIdx >= 0 -> playingIdx
      selectedPath != null -> deckSongs.indexOfFirst { it.path == selectedPath }.takeIf { it >= 0 } ?: 0
      else -> 0
    }
  }

  LaunchedEffect(activeSongIndex) {
    if (activeSongIndex in deckSongs.indices) {
      shelfState.animateScrollToItem((activeSongIndex - 1).coerceAtLeast(0))
    }
  }

  val spineBorderScale = rememberSurfaceBorderScale()
  val collapsedScrim = remember {
    Brush.verticalGradient(
      listOf(Color.Black.copy(alpha = 0.20f), Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.90f)),
    )
  }
  val expandedScrim = remember {
    Brush.verticalGradient(
      listOf(Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.08f), Color.Black.copy(alpha = 0.92f)),
    )
  }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 2.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = "Now Deck",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "${(activeSongIndex + 1).toString().padStart(2, '0')} / ${deckSongs.size.toString().padStart(2, '0')} · SWIPE",
        style = MaterialTheme.typography.labelSmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(modifier = Modifier.height(6.dp))

    LazyRow(
      state = shelfState,
      modifier = Modifier
        .fillMaxWidth()
        .height(166.dp)
        .nestedScroll(horizontalEdgeTrap),
      horizontalArrangement = Arrangement.spacedBy(7.dp),
      contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
      itemsIndexed(deckSongs, key = { _, s -> "deck_${s.id}" }) { index, song ->
        val isActive = index == activeSongIndex
        val isThisPlaying = isPlaybackActive && isSessionPlaying && (
          (playingUri != null && (song.uri.toString() == playingUri || song.path == playingUri)) ||
            (playingUri == null && recentlyPlayedFilePath != null && song.path == recentlyPlayedFilePath)
          )
        val width by animateDpAsState(
          targetValue = if (isActive) 182.dp else 46.dp,
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
          label = "spineWidth",
        )
        val borderStroke = when {
          isActive -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
          spineBorderScale > 0f -> BorderStroke(1.dp, Color.White.copy(alpha = 0.16f * spineBorderScale))
          else -> null
        }

        Surface(
          modifier = Modifier
            .width(width)
            .height(166.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable {
              if (isActive) {
                onTogglePlaySong(song)
              } else {
                selectedPath = song.path
                onSongClick(song)
              }
            },
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.surfaceVariant,
          border = borderStroke,
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            LocalAlbumArtImage(
              uri = song.albumArtUri,
              audioSong = song,
              contentDescription = song.title,
              modifier = Modifier.fillMaxSize(),
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(if (isActive) expandedScrim else collapsedScrim),
            )
            if (isActive) {
              Column(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(11.dp),
                verticalArrangement = Arrangement.SpaceBetween,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.58f),
                  ) {
                    Text(
                      text = songCodecLabel(song),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                      color = Color.White,
                      modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                  }
                  if (song.durationMs > 0L) {
                    Surface(
                      shape = CircleShape,
                      color = Color.Black.copy(alpha = 0.58f),
                    ) {
                      Text(
                        text = DateUtils.formatElapsedTime(song.durationMs / 1000L),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                      )
                    }
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.Bottom,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                      text = song.title,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.ExtraBold,
                      color = Color.White,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = song.artist,
                      style = MaterialTheme.typography.labelSmall,
                      color = Color.White.copy(alpha = 0.85f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Surface(
                    modifier = Modifier
                      .size(36.dp)
                      .clip(CircleShape)
                      .clickable { onTogglePlaySong(song) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = if (isThisPlaying) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
                        contentDescription = if (isThisPlaying) "Pause" else "Play",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(19.dp),
                      )
                    }
                  }
                }
              }
            } else {
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .padding(vertical = 10.dp, horizontal = 2.dp),
                contentAlignment = Alignment.BottomCenter,
              ) {
                Text(
                  text = song.title,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                  fontWeight = FontWeight.Bold,
                  color = Color.White.copy(alpha = 0.92f),
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .rotate(-90f)
                    .width(120.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun QuickLibraryTile(
  title: String,
  subtitle: String,
  icon: AppIcon,
  iconTint: Color,
  iconBg: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = rememberUnifiedMediaCardPalette()
  Surface(
    modifier = modifier
      .height(56.dp)
      .clip(AppShapeScale.medium)
      .clickable(onClick = onClick),
    shape = AppShapeScale.medium,
    color = palette.containerColor,
    border = palette.border,
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(start = 7.dp, end = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(iconBg),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = iconTint,
          modifier = Modifier.size(20.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = palette.titleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.labelSmall,
          fontFamily = FontFamily.Monospace,
          color = palette.subtitleColor,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun SectionTitleRow(
  title: String,
  trailing: String? = null,
  onTrailingClick: (() -> Unit)? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.ExtraBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    if (!trailing.isNullOrBlank()) {
      Text(
        text = trailing,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = if (onTrailingClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (onTrailingClick != null) {
          Modifier
            .clip(CircleShape)
            .clickable(onClick = onTrailingClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
        } else {
          Modifier
        },
      )
    }
  }
}

@Composable
internal fun InlineMusicBackStrip(
  title: String,
  onBackClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  val palette = rememberUnifiedMediaCardPalette()
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(start = 12.dp, end = 12.dp, top = topBarPadding + 6.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Surface(
      modifier = Modifier
        .clip(CircleShape)
        .clickable(onClick = onBackClick),
      shape = CircleShape,
      color = palette.containerColor,
      border = palette.border,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.ArrowBack,
          contentDescription = "Back",
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "All Music",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.ExtraBold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}
