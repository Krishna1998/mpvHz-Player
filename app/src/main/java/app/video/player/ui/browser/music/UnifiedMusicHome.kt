/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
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
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.AppShapeScale
import app.video.player.ui.theme.appPressFeedback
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

  // Freeze deck order for this library snapshot so tapping/playing never teleports or hides spines
  val libraryKey = remember(songs) { songs.map { it.path } }
  val smartDeckSongs = remember(libraryKey, favoritePaths) {
    SongPlayCountTracker.getSmartDeckSongs(
      allSongs = songs,
      favoritePaths = favoritePaths,
      currentPlayingUriOrPath = null,
      limit = 15,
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

  val folderCount = remember(songs) {
    songs.mapNotNull { File(it.path).parent?.takeIf(String::isNotBlank) }.distinct().size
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
  val preSongsItemCount = remember(artists.isNotEmpty()) {
    var count = 1 // songs_header
    if (artists.isNotEmpty()) count += 1
    count
  }

  val musicStyle = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val musicRetro = musicStyle.retroPaletteOrNull()
  val musicSig = musicStyle.signaturePaletteOrNull()
  val hasHardShadow = musicRetro != null || musicSig?.hardShadowColor != null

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
      verticalArrangement = Arrangement.spacedBy(if (hasHardShadow) 2.dp else 3.dp),
    ) {
      // 1. Artists Horizontal Rail (quick links moved into Music ▾ top bar dropdown)
      if (artists.isNotEmpty()) {
        item(key = "artists_rail", contentType = "artists_rail") {
          val reduceMotion = AppMotion.shouldReduceMotion()
          Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
            SectionTitleRow(title = "Artists")
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
              modifier = Modifier.fillMaxWidth().nestedScroll(horizontalEdgeTrap),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
              itemsIndexed(
                items = artists,
                key = { _, it -> it.id },
                contentType = { _, _ -> "artist_avatar_item" },
              ) { _, artist ->
                val interactionSource = remember(artist.id) { MutableInteractionSource() }
                Column(
                  modifier = Modifier
                    .width(94.dp)
                    .appPressFeedback(interactionSource, pressedScale = 0.94f, reduceMotion = reduceMotion)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(interactionSource = interactionSource, indication = null) { onArtistClick(artist) }
                    .padding(horizontal = 2.dp, vertical = 4.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                  ArtistAvatarImage(
                    artistName = artist.name,
                    modifier = Modifier.size(72.dp),
                    iconSize = 30.dp,
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = artist.name,
                    style = MaterialTheme.typography.labelMedium.copy(lineHeight = 14.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
          }
        }
      }

      // All Songs Header + Spotify-grade Toolbar
      item(key = "all_songs_header", contentType = "songs_header") {
        val dashedSig = musicSig?.takeIf { it.useDashedBorders }
        val btnCorner = when {
          musicRetro != null -> 0.dp
          musicSig != null -> musicSig.controlCornerRadius
          else -> 999.dp
        }
        val musicBtnShape = when {
          musicRetro != null -> RoundedCornerShape(0.dp)
          musicSig != null -> RoundedCornerShape(btnCorner)
          else -> CircleShape
        }
        val countCorner = when {
          musicRetro != null -> 0.dp
          musicSig != null -> (musicSig.controlCornerRadius * 0.55f).coerceAtLeast(3.dp)
          else -> 999.dp
        }
        val countShape = when {
          musicRetro != null -> RoundedCornerShape(0.dp)
          musicSig != null -> RoundedCornerShape(countCorner)
          else -> CircleShape
        }
        val countBorder = when {
          musicRetro != null -> BorderStroke(1.5.dp, musicRetro.border)
          dashedSig != null -> null
          musicSig != null -> musicSig.toBorderStroke(borderScale)
          borderScale > 0f -> BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f * borderScale))
          else -> null
        }
        val btnBorder = when {
          musicRetro != null -> BorderStroke(2.dp, musicRetro.border)
          dashedSig != null -> null
          musicSig != null -> musicSig.toBorderStroke(borderScale)
          else -> cardPalette.border
        }
        val playAllBorder = when {
          musicRetro != null -> BorderStroke(2.dp, musicRetro.border)
          dashedSig != null -> null
          musicSig != null -> musicSig.toBorderStroke(borderScale)
          borderScale > 0f -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f * borderScale))
          else -> null
        }
        val btnShadowMod = when {
          musicRetro != null -> Modifier.retroHardShadow(musicStyle, offset = 2.dp)
          musicSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(musicStyle, offset = 2.dp, cornerRadius = btnCorner)
          else -> Modifier
        }
        val countShadowMod = when {
          musicRetro != null -> Modifier.retroHardShadow(musicStyle, offset = 1.5.dp)
          musicSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(musicStyle, offset = 1.5.dp, cornerRadius = countCorner)
          else -> Modifier
        }

        Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "All Songs",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = musicRetro?.ink ?: musicSig?.ink ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Box(
                modifier = Modifier
                  .then(if (hasHardShadow) Modifier.padding(end = 1.5.dp, bottom = 1.5.dp) else Modifier)
                  .then(countShadowMod)
                  .clip(countShape)
                  .background(
                    musicRetro?.surfaceAlt ?: musicSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                    countShape,
                  )
                  .then(
                    when {
                      dashedSig != null -> Modifier.voidDashedBorder(
                        enabled = true,
                        color = dashedSig.border.copy(
                          alpha = if (dashedSig.borderRespectsScale) (dashedSig.border.alpha * borderScale).coerceIn(0f, 1f) else dashedSig.border.alpha,
                        ),
                        cornerRadius = countCorner,
                        strokeWidth = dashedSig.borderWidth,
                        dashLength = 3.dp,
                        gapLength = 2.dp,
                      )
                      countBorder != null -> Modifier.border(countBorder, countShape)
                      else -> Modifier
                    },
                  )
                  .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${songs.size}",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.ExtraBold,
                  color = musicRetro?.ink ?: musicSig?.ink ?: MaterialTheme.colorScheme.onSurface,
                  maxLines = 1,
                )
              }
            }
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Box(
                modifier = Modifier
                  .then(if (hasHardShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
                  .size(38.dp)
                  .then(btnShadowMod)
                  .clip(musicBtnShape)
                  .background(
                    musicRetro?.surface ?: musicSig?.surface ?: cardPalette.containerColor,
                    musicBtnShape,
                  )
                  .then(Modifier.softClayHighlight(musicStyle, cornerRadius = musicSig?.controlCornerRadius ?: 0.dp))
                  .then(
                    when {
                      dashedSig != null -> Modifier.voidDashedBorder(
                        enabled = true,
                        color = dashedSig.border.copy(
                          alpha = if (dashedSig.borderRespectsScale) (dashedSig.border.alpha * borderScale).coerceIn(0f, 1f) else dashedSig.border.alpha,
                        ),
                        cornerRadius = btnCorner,
                        strokeWidth = dashedSig.borderWidth,
                      )
                      btnBorder != null -> Modifier.border(btnBorder, musicBtnShape)
                      else -> Modifier
                    },
                  )
                  .clickable { onShuffleAll() },
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Shuffle,
                  contentDescription = "Shuffle All",
                  tint = musicRetro?.ink ?: musicSig?.ink ?: MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(18.dp),
                )
              }
              Box(
                modifier = Modifier
                  .then(if (hasHardShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
                  .height(38.dp)
                  .then(btnShadowMod)
                  .clip(musicBtnShape)
                  .background(
                    musicRetro?.primary ?: musicSig?.primary ?: MaterialTheme.colorScheme.primary,
                    musicBtnShape,
                  )
                  .then(Modifier.softClayHighlight(musicStyle, cornerRadius = musicSig?.controlCornerRadius ?: 0.dp))
                  .then(
                    when {
                      dashedSig != null -> Modifier.voidDashedBorder(
                        enabled = true,
                        color = Color.White.copy(alpha = 0.72f),
                        cornerRadius = btnCorner,
                        strokeWidth = dashedSig.borderWidth,
                      )
                      playAllBorder != null -> Modifier.border(playAllBorder, musicBtnShape)
                      else -> Modifier
                    },
                  )
                  .clickable { onPlayAll() }
                  .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  val playAllInk = musicRetro?.onPrimary ?: musicSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
                  Icon(
                    imageVector = Icons.RoundedFilled.PlayArrow,
                    contentDescription = null,
                    tint = playAllInk,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Play All",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = playAllInk,
                  )
                }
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
          onFavoriteClick = null,
          showFormatBadge = true,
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
  var selectedPath by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

  val activeSongIndex = remember(deckSongs, selectedPath, playingUri, recentlyPlayedFilePath, isPlaybackActive) {
    val selectedIdx = selectedPath?.let { path ->
      deckSongs.indexOfFirst { it.path == path }.takeIf { it >= 0 }
    }
    if (selectedIdx != null) {
      selectedIdx
    } else if (isPlaybackActive) {
      deckSongs.indexOfFirst {
        (playingUri != null && (it.uri.toString() == playingUri || it.path == playingUri)) ||
          (playingUri == null && recentlyPlayedFilePath != null && it.path == recentlyPlayedFilePath)
      }.takeIf { it >= 0 } ?: 0
    } else {
      0
    }
  }

  LaunchedEffect(activeSongIndex) {
    if (activeSongIndex in deckSongs.indices) {
      val visible = shelfState.layoutInfo.visibleItemsInfo
      val alreadyVisible = visible.any { it.index == activeSongIndex }
      if (!alreadyVisible) {
        shelfState.animateScrollToItem((activeSongIndex - 1).coerceAtLeast(0))
      }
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
      itemsIndexed(
        items = deckSongs,
        key = { _, s -> "deck_${s.id}" },
        contentType = { _, _ -> "deck_spine" },
      ) { index, song ->
        val isActive = index == activeSongIndex
        val isThisPlaying = isPlaybackActive && isSessionPlaying && (
          (playingUri != null && (song.uri.toString() == playingUri || song.path == playingUri)) ||
            (playingUri == null && recentlyPlayedFilePath != null && song.path == recentlyPlayedFilePath)
          )
        val reduceMotion = AppMotion.shouldReduceMotion()
        val width by animateDpAsState(
          targetValue = if (isActive) 182.dp else 46.dp,
          animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
          label = "spineWidth",
        )
        val interactionSource = remember(song.id) { MutableInteractionSource() }
        val borderStroke = when {
          isActive -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
          spineBorderScale > 0f -> BorderStroke(1.dp, Color.White.copy(alpha = 0.16f * spineBorderScale))
          else -> null
        }

        val spineShape = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)
        Surface(
          modifier = Modifier
            .width(width)
            .height(166.dp)
            .appPressFeedback(interactionSource, pressedScale = 0.96f, reduceMotion = reduceMotion)
            .clip(spineShape)
            .clickable(interactionSource = interactionSource, indication = null) {
              if (isActive) {
                onTogglePlaySong(song)
              } else {
                // Expand spine smoothly right where tapped; tap again or press the play button to play
                selectedPath = song.path
              }
            },
          shape = spineShape,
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
            AnimatedContent(
              targetState = isActive,
              transitionSpec = {
                if (reduceMotion) {
                  EnterTransition.None togetherWith ExitTransition.None
                } else {
                  fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(tween(120, easing = FastOutSlowInEasing))
                }
              },
              label = "spineOverlayContent",
            ) { expanded ->
              if (expanded) {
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
                  val pillShape = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else CircleShape
                  Surface(
                    shape = pillShape,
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
                      shape = pillShape,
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
                  .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = song.title,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                  fontWeight = FontWeight.Bold,
                  color = Color.White.copy(alpha = 0.94f),
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier
                    .layout { measurable, constraints ->
                      val rotatedMaxWidth = 136.dp.roundToPx()
                      val placeable = measurable.measure(
                        constraints.copy(
                          minWidth = 0,
                          maxWidth = rotatedMaxWidth,
                          minHeight = 0,
                          maxHeight = constraints.maxWidth.coerceAtLeast(1),
                        ),
                      )
                      layout(placeable.height, placeable.width) {
                        placeable.place(
                          x = (placeable.height - placeable.width) / 2,
                          y = (placeable.width - placeable.height) / 2,
                        )
                      }
                    }
                    .rotate(-90f),
                )
              }
            }
          }
          }
        }
      }
    }
  }
}

@Composable
private fun SlimQuickActionChip(
  label: String,
  icon: AppIcon,
  iconTint: Color,
  shape: androidx.compose.ui.graphics.Shape,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val palette = rememberUnifiedMediaCardPalette()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val interactionSource = remember { MutableInteractionSource() }
  Surface(
    modifier = modifier
      .height(38.dp)
      .appPressFeedback(interactionSource, pressedScale = 0.96f, reduceMotion = reduceMotion)
      .clip(shape)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = shape,
    color = palette.containerColor,
    border = palette.border,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = iconTint,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = palette.titleColor,
        maxLines = 1,
      )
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
  val reduceMotion = AppMotion.shouldReduceMotion()
  val interactionSource = remember { MutableInteractionSource() }
  val tileCardShape = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else AppShapeScale.medium
  Surface(
    modifier = modifier
      .height(56.dp)
      .appPressFeedback(interactionSource, pressedScale = 0.96f, reduceMotion = reduceMotion)
      .clip(tileCardShape)
      .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
    shape = tileCardShape,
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
      val tileShape = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(tileShape)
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
    val backShape = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else CircleShape
    Surface(
      modifier = Modifier
        .clip(backShape)
        .clickable(onClick = onBackClick),
      shape = backShape,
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
