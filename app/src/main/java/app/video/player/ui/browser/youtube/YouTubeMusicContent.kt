/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.youtube

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.data.youtube.YouTubeMusicChip
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.data.youtube.YouTubeMusicCollection
import app.video.player.data.youtube.YouTubeMusicCollectionDetail
import app.video.player.data.youtube.YouTubeMusicSearchFilter
import app.video.player.data.youtube.YouTubeMusicShelf
import app.video.player.data.youtube.YouTubeMusicShelfItem
import app.video.player.data.youtube.YouTubeMusicShelfStyle
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.presentation.components.RemoteImage
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.PlaybackPhase
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.player.YouTubePlaybackResolver
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.rememberLowEndDevice
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import kotlin.math.absoluteValue

private enum class MusicHubStage { COLLECTION, SEARCH, LOADING, ERROR, HOME }

private data class MusicHubSnapshot(
  val stage: MusicHubStage,
  val collection: YouTubeMusicCollection? = null,
  val searchKey: String = "",
)

@Composable
internal fun YouTubeMusicHubContent(
  uiState: YouTubeUiState,
  listState: LazyListState,
  contentTopClearance: Dp,
  bottomClearance: Dp,
  dislikedCount: Int = 0,
  onDismissBanner: () -> Unit,
  onSelectChip: (YouTubeMusicChip?) -> Unit,
  onSelectSearchFilter: (YouTubeMusicSearchFilter) -> Unit,
  onPlayTracks: (tracks: List<YouTubeVideoItem>, startIndex: Int, shuffle: Boolean) -> Unit,
  onQueueTrackNext: (YouTubeVideoItem) -> Unit = {},
  onStartRadio: (YouTubeVideoItem) -> Unit = {},
  onOpenCollection: (YouTubeMusicCollection) -> Unit,
  onOpenLikedMusic: () -> Unit,
  onOpenDisliked: () -> Unit = {},
  onCloseCollection: () -> Unit,
  onLoadMoreHome: () -> Unit,
  onLoadMoreSearch: () -> Unit,
  onLoadMoreCollectionTracks: () -> Unit,
  onOpenTrackMenu: (YouTubeVideoItem) -> Unit,
  onRefresh: () -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val playbackState by PlaybackSession.state.collectAsStateWithLifecycle()
  val activePlaybackItem = playbackState.currentItem
  val activeVideoId =
    remember(activePlaybackItem, playbackState.phase) {
      if (playbackState.phase == PlaybackPhase.STOPPING || playbackState.phase == PlaybackPhase.IDLE) {
        null
      } else {
        activePlaybackItem?.let(YouTubePlaybackResolver::extractVideoId)
      }
    }
  val activeCollection = uiState.activeMusicCollection
  val hasActiveMood =
    activeCollection == null &&
      uiState.activeSearchLabel.isBlank() &&
      uiState.selectedMusicChipParams != null
  if (activeCollection != null) {
    BackHandler(enabled = true) { onCloseCollection() }
  } else if (hasActiveMood) {
    BackHandler(enabled = true) { onSelectChip(null) }
  }

  var showMoodSheet by remember { mutableStateOf(false) }

  val home = uiState.musicHome
  val targetSnapshot =
    when {
      activeCollection != null -> MusicHubSnapshot(MusicHubStage.COLLECTION, collection = activeCollection)
      uiState.activeSearchLabel.isNotBlank() -> MusicHubSnapshot(MusicHubStage.SEARCH, searchKey = uiState.activeSearchLabel)
      uiState.isLoading && home == null -> MusicHubSnapshot(MusicHubStage.LOADING)
      uiState.errorMessage != null && home == null -> MusicHubSnapshot(MusicHubStage.ERROR)
      else -> MusicHubSnapshot(MusicHubStage.HOME)
    }

  AnimatedContent(
    targetState = targetSnapshot,
    contentKey = { snap ->
      when (snap.stage) {
        MusicHubStage.COLLECTION -> "col:${snap.collection?.browseId}"
        MusicHubStage.SEARCH -> "search:${snap.searchKey}"
        MusicHubStage.LOADING -> "loading"
        MusicHubStage.ERROR -> "error"
        MusicHubStage.HOME -> "home"
      }
    },
    transitionSpec = {
      when {
        reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
        targetState.stage == MusicHubStage.COLLECTION && initialState.stage != MusicHubStage.COLLECTION ->
          youtubeDetailSlideTransition(isForward = true, reduceMotion = false)
        initialState.stage == MusicHubStage.COLLECTION && targetState.stage != MusicHubStage.COLLECTION ->
          youtubeDetailSlideTransition(isForward = false, reduceMotion = false)
        else ->
          fadeIn(animationSpec = tween(200)) togetherWith fadeOut(animationSpec = tween(150))
      }
    },
    label = "youtubeMusicHubStage",
  ) { snap ->
    when (snap.stage) {
      MusicHubStage.COLLECTION -> {
        val snapCollection = snap.collection ?: return@AnimatedContent
        MusicCollectionDetailView(
          collection = snapCollection,
          detail = uiState.musicCollectionDetail,
          isLoading = uiState.isLoadingMusicCollection,
          isLoadingMore = uiState.isLoadingMore,
          resolvingVideoId = uiState.musicResolvingVideoId,
          activeVideoId = activeVideoId,
          listState = listState,
          contentTopClearance = contentTopClearance,
          bottomClearance = bottomClearance,
          onBack = onCloseCollection,
          onPlayTracks = onPlayTracks,
          onQueueTrackNext = onQueueTrackNext,
          onStartRadio = onStartRadio,
          onOpenCollection = onOpenCollection,
          onLoadMore = onLoadMoreCollectionTracks,
          onOpenTrackMenu = onOpenTrackMenu,
        )
      }
      MusicHubStage.SEARCH -> {
        MusicSearchResultsView(
          uiState = uiState,
          activeVideoId = activeVideoId,
          listState = listState,
          contentTopClearance = contentTopClearance,
          bottomClearance = bottomClearance,
          onDismissBanner = onDismissBanner,
          onSelectSearchFilter = onSelectSearchFilter,
          onPlayTracks = onPlayTracks,
          onQueueTrackNext = onQueueTrackNext,
          onStartRadio = onStartRadio,
          onOpenCollection = onOpenCollection,
          onLoadMore = onLoadMoreSearch,
          onOpenTrackMenu = onOpenTrackMenu,
          onRetry = onRefresh,
        )
      }
      MusicHubStage.LOADING -> {
        Box(
          modifier = Modifier.fillMaxSize().padding(top = contentTopClearance, bottom = bottomClearance),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      }
      MusicHubStage.ERROR -> {
        Box(
          modifier = Modifier.fillMaxSize().padding(top = contentTopClearance, start = 24.dp, end = 24.dp, bottom = bottomClearance),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text(
              text = uiState.errorMessage.orEmpty(),
              style = MaterialTheme.typography.bodyLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onRefresh) {
              Text("Retry")
            }
          }
        }
      }
      MusicHubStage.HOME -> {
        LaunchedEffect(listState, home?.continuationToken, uiState.isLoading, uiState.isLoadingMore) {
          if (home?.continuationToken.isNullOrBlank()) return@LaunchedEffect
          snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && lastVisible >= info.totalItemsCount - 2
          }.collect { nearEnd ->
            if (nearEnd && !uiState.isLoading && !uiState.isLoadingMore) {
              onLoadMoreHome()
            }
          }
        }

        val isCompactPhone = LocalConfiguration.current.screenWidthDp < 600
        val lowEnd = rememberLowEndDevice()
        val wallpaperActive = LocalAppWallpaperActive.current
        val style = rememberSurfaceInterfaceStyle()
        val isDark = rememberSurfaceIsDark()
        val borderScale = rememberSurfaceBorderScale()
        val horizontalPad = if (isCompactPhone) 12.dp else 16.dp
        val likedSongs = home?.likedSongs.orEmpty()
        val shelves = home?.shelves.orEmpty()
        val chips = home?.chips.orEmpty()
        val activeChip =
          remember(chips, uiState.selectedMusicChipParams) {
            uiState.selectedMusicChipParams?.let { params -> chips.firstOrNull { it.params == params } }
          }
        val headingShadow =
          remember(wallpaperActive) {
            if (wallpaperActive) {
              Shadow(
                color = Color.Black.copy(alpha = 0.88f),
                offset = Offset(0f, 1.5f),
                blurRadius = 7f,
              )
            } else {
              null
            }
          }

        // Build swipeable Featured Hero Deck (max 5 real playable/openable items)
        val heroData =
          remember(shelves, likedSongs, uiState.selectedMusicChipParams) {
            val picked = ArrayList<MusicDeckItem>(5)
            val seenIds = HashSet<String>(8)
            // Prefer collections from first carousel shelf for gorgeous editorial hero cards
            shelves.asSequence()
              .filter { it.style == YouTubeMusicShelfStyle.CAROUSEL_CARDS }
              .flatMap { it.items.asSequence() }
              .forEach { item ->
                if (picked.size >= 3) return@forEach
                when (item) {
                  is YouTubeMusicShelfItem.Collection -> {
                    val key = "c:${item.collection.browseId}"
                    if (item.collection.thumbnailUrl.isNotBlank() && seenIds.add(key)) {
                      picked.add(MusicDeckItem.Collection(item.collection))
                    }
                  }
                  is YouTubeMusicShelfItem.Track -> {
                    val key = "t:${item.video.videoId}"
                    if (item.video.thumbnailUrl.isNotBlank() && seenIds.add(key)) {
                      picked.add(MusicDeckItem.Track(item.video, listOf(item.video)))
                    }
                  }
                }
              }
            // Top up with Liked Songs (when unfiltered) or first Quick Picks tracks
            val quickTracks =
              shelves.firstOrNull { it.style == YouTubeMusicShelfStyle.QUICK_PICKS }
                ?.items
                ?.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
                .orEmpty()
            val seedTracks =
              if (uiState.selectedMusicChipParams == null && likedSongs.isNotEmpty()) {
                likedSongs + quickTracks
              } else {
                quickTracks
              }
            for (track in seedTracks) {
              if (picked.size >= 5) break
              val key = "t:${track.videoId}"
              if (track.thumbnailUrl.isNotBlank() && seenIds.add(key)) {
                picked.add(MusicDeckItem.Track(track, seedTracks))
              }
            }
            // If still empty, accept any remaining items
            if (picked.isEmpty()) {
              shelves.asSequence().flatMap { it.items.asSequence() }.forEach { item ->
                if (picked.size >= 5) return@forEach
                when (item) {
                  is YouTubeMusicShelfItem.Collection ->
                    if (seenIds.add("c:${item.collection.browseId}")) picked.add(MusicDeckItem.Collection(item.collection))
                  is YouTubeMusicShelfItem.Track ->
                    if (seenIds.add("t:${item.video.videoId}")) picked.add(MusicDeckItem.Track(item.video, listOf(item.video)))
                }
              }
            }
            picked
          }

        // Build Spotify-style 2×3 Bento Quick-Tap Grid (6 distinct items)
        val bentoData =
          remember(shelves, likedSongs, uiState.selectedMusicChipParams, heroData) {
            val heroIds =
              heroData.mapTo(HashSet()) { item ->
                when (item) {
                  is MusicDeckItem.Track -> "t:${item.video.videoId}"
                  is MusicDeckItem.Collection -> "c:${item.collection.browseId}"
                }
              }
            val result = ArrayList<MusicDeckItem>(6)
            val seen = HashSet<String>(12)
            val quickTracks =
              shelves.firstOrNull { it.style == YouTubeMusicShelfStyle.QUICK_PICKS }
                ?.items
                ?.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
                .orEmpty()
            val primaryTracks =
              if (uiState.selectedMusicChipParams == null && likedSongs.isNotEmpty()) {
                likedSongs.take(3) + quickTracks
              } else {
                quickTracks
              }
            for (track in primaryTracks) {
              if (result.size >= 4) break
              val k = "t:${track.videoId}"
              if (k !in heroIds && seen.add(k)) {
                result.add(MusicDeckItem.Track(track, primaryTracks))
              }
            }
            shelves.asSequence()
              .filter { it.style == YouTubeMusicShelfStyle.CAROUSEL_CARDS }
              .flatMap { it.items.asSequence() }
              .forEach { item ->
                if (result.size >= 6) return@forEach
                when (item) {
                  is YouTubeMusicShelfItem.Collection -> {
                    val k = "c:${item.collection.browseId}"
                    if (k !in heroIds && seen.add(k)) {
                      result.add(MusicDeckItem.Collection(item.collection))
                    }
                  }
                  is YouTubeMusicShelfItem.Track -> {
                    val k = "t:${item.video.videoId}"
                    if (k !in heroIds && seen.add(k)) {
                      result.add(MusicDeckItem.Track(item.video, listOf(item.video)))
                    }
                  }
                }
              }
            // Fallback fill from tracks so 2×3 looks balanced whenever enough data exists
            if (result.size < 6) {
              for (track in primaryTracks) {
                if (result.size >= 6) break
                val k = "t:${track.videoId}"
                if (seen.add(k)) {
                  result.add(MusicDeckItem.Track(track, primaryTracks))
                }
              }
            }
            result
          }

        val showInlineLoading = uiState.isLoading && home != null
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = horizontalPad,
              end = horizontalPad,
              top = contentTopClearance + 12.dp,
              bottom = bottomClearance,
            ),
          verticalArrangement = Arrangement.spacedBy(if (isCompactPhone) 16.dp else 20.dp),
        ) {
          uiState.statusBanner?.let { banner ->
            item(key = "music_status_banner", contentType = "music_status_banner") {
              YouTubeStatusBanner(banner = banner, onDismiss = onDismissBanner)
            }
          }

          // Clean single-row header with Option 1 + Alternate A inline Split Mood Pill (zero extra chip/reset rows!)
          item(key = "music_hub_header", contentType = "music_hub_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                  Text(
                    text = if (activeChip != null) "${activeChip.title} mixes" else "For you",
                    style = MaterialTheme.typography.titleLarge.copy(shadow = headingShadow),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (wallpaperActive) Color.White else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (chips.isNotEmpty()) {
                  MusicMoodSplitPill(
                    activeChip = activeChip,
                    style = style,
                    isDark = isDark,
                    borderScale = borderScale,
                    wallpaperActive = wallpaperActive,
                    reduceMotion = reduceMotion,
                    onOpenSheet = { showMoodSheet = true },
                    onClearMood = { onSelectChip(null) },
                  )
                }
              }
              AnimatedVisibility(
                visible = showInlineLoading,
                enter = if (reduceMotion) EnterTransition.None else expandVertically(tween(180)) + fadeIn(tween(160)),
                exit = if (reduceMotion) ExitTransition.None else shrinkVertically(tween(140)) + fadeOut(tween(120)),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                  horizontalArrangement = Arrangement.Center,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "Updating YouTube Music...",
                    style = MaterialTheme.typography.bodySmall.copy(shadow = headingShadow),
                    color = if (wallpaperActive) Color.White.copy(alpha = 0.9f) else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }

          // Swipeable Featured Hero Deck
          if (heroData.isNotEmpty()) {
            item(key = "music_hero_deck_${uiState.selectedMusicChipParams.orEmpty()}", contentType = "music_hero_deck") {
              MusicHeroDeck(
                items = heroData,
                activeVideoId = activeVideoId,
                resolvingVideoId = uiState.musicResolvingVideoId,
                isCompactPhone = isCompactPhone,
                lowEnd = lowEnd,
                reduceMotion = reduceMotion,
                style = style,
                isDark = isDark,
                borderScale = borderScale,
                onPlayTrack = { track, queue ->
                  val idx = queue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
                  onPlayTracks(queue, idx, false)
                },
                onOpenCollection = onOpenCollection,
              )
            }
          }

          // Spotify-style 2×3 Bento Quick-Tap Grid
          if (bentoData.size >= 2) {
            item(key = "music_bento_grid_${uiState.selectedMusicChipParams.orEmpty()}", contentType = "music_bento_grid") {
              MusicBentoGrid(
                items = bentoData,
                activeVideoId = activeVideoId,
                resolvingVideoId = uiState.musicResolvingVideoId,
                style = style,
                isDark = isDark,
                borderScale = borderScale,
                wallpaperActive = wallpaperActive,
                lowEnd = lowEnd,
                reduceMotion = reduceMotion,
                onPlayTrack = { track, queue ->
                  val idx = queue.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
                  onPlayTracks(queue, idx, false)
                },
                onOpenCollection = onOpenCollection,
              )
            }
          }

    // Account Quick Access: Liked Music
    if (likedSongs.isNotEmpty() && uiState.selectedMusicChipParams == null) {
      item(key = "music_liked_songs_shelf", contentType = "music_quick_picks") {
        val previewTracks = remember(likedSongs) { likedSongs.take(12) }
        MusicQuickPicksShelfBlock(
          title = "Liked music",
          strapline = "FROM YOUR YOUTUBE ACCOUNT",
          tracks = previewTracks,
          resolvingVideoId = uiState.musicResolvingVideoId,
          activeVideoId = activeVideoId,
          actionLabel = "See all",
          onHeaderAction = onOpenLikedMusic,
          onShuffleAll = { onPlayTracks(likedSongs, 0, true) },
          onPlayAll = { onPlayTracks(likedSongs, 0, false) },
          onTrackClick = { idx -> onPlayTracks(likedSongs, idx, false) },
          onQueueNext = onQueueTrackNext,
          onStartRadio = onStartRadio,
          onTrackMoreClick = onOpenTrackMenu,
        )
      }
    }

    items(shelves, key = { it.id }, contentType = { it.style.name }) { shelf ->
      when (shelf.style) {
        YouTubeMusicShelfStyle.QUICK_PICKS -> {
          val tracks =
            remember(shelf.items) {
              shelf.items.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
            }
          if (tracks.isNotEmpty()) {
            MusicQuickPicksShelfBlock(
              title = shelf.title.ifBlank { "Quick picks" },
              strapline = shelf.strapline,
              tracks = tracks,
              resolvingVideoId = uiState.musicResolvingVideoId,
              activeVideoId = activeVideoId,
              onShuffleAll = { onPlayTracks(tracks, 0, true) },
              onPlayAll = { onPlayTracks(tracks, 0, false) },
              onTrackClick = { idx -> onPlayTracks(tracks, idx, false) },
              onQueueNext = onQueueTrackNext,
              onStartRadio = onStartRadio,
              onTrackMoreClick = onOpenTrackMenu,
            )
          }
        }
        YouTubeMusicShelfStyle.CAROUSEL_CARDS,
        YouTubeMusicShelfStyle.SEARCH_LIST,
        -> {
          MusicCarouselShelfBlock(
            title = shelf.title.ifBlank { "Recommended" },
            strapline = shelf.strapline,
            items = shelf.items,
            onPlayTrack = { track, shelfTracks ->
              val idx = shelfTracks.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
              onPlayTracks(shelfTracks, idx, false)
            },
            onOpenCollection = onOpenCollection,
          )
        }
      }
    }

    if (uiState.isLoadingMore || home?.continuationToken != null) {
      item(key = "music_home_load_more") {
        ChannelLoadMoreFooter(
          isLoadingMore = uiState.isLoadingMore,
          label = "Load more music",
          onLoadMore = onLoadMoreHome,
        )
      }
    }
        }
      }
    }
  }

  if (showMoodSheet && home?.chips?.isNotEmpty() == true) {
    MusicMoodPickerSheet(
      chips = home.chips,
      selectedParams = uiState.selectedMusicChipParams,
      onDismiss = { showMoodSheet = false },
      onSelectChip = { chip ->
        showMoodSheet = false
        onSelectChip(chip)
      },
    )
  }
}

private val MusicSquareCardShape = RoundedCornerShape(16.dp)
private val MusicSquareArtShape = RoundedCornerShape(14.dp)
private val MusicTrackRowShape = RoundedCornerShape(14.dp)
private val MusicTrackArtShape = RoundedCornerShape(10.dp)
private val MusicCollectionRowShape = RoundedCornerShape(10.dp)
private val MusicCollectionArtShape = RoundedCornerShape(8.dp)
private val MusicHeroCardShape = RoundedCornerShape(22.dp)
private val MusicBentoTileShape = RoundedCornerShape(14.dp)

private sealed interface MusicDeckItem {
  data class Track(val video: YouTubeVideoItem, val queue: List<YouTubeVideoItem>) : MusicDeckItem
  data class Collection(val collection: YouTubeMusicCollection) : MusicDeckItem
}

/**
 * Option 1 + Alternate A inline mood split pill:
 * - Unfiltered: `[ Tune Moods ▾ ]`
 * - Filtered:   `[ 🌊 Relax | ✕ ]` (tap mood = reopen sheet, tap X = instant 1-tap reset)
 * Zero extra rows or layout jump.
 */
@Composable
private fun MusicMoodSplitPill(
  activeChip: YouTubeMusicChip?,
  style: SurfaceInterfaceStyle,
  isDark: Boolean,
  borderScale: Float,
  wallpaperActive: Boolean,
  reduceMotion: Boolean,
  onOpenSheet: () -> Unit,
  onClearMood: () -> Unit,
) {
  val isFiltered = activeChip != null
  val containerColor by animateColorAsState(
    targetValue =
      when {
        isFiltered -> MaterialTheme.colorScheme.primary.copy(alpha = if (wallpaperActive) 0.88f else 0.28f)
        wallpaperActive ->
          style.styledSolidBackground(
            isDark = isDark,
            fallbackColor = Color(0xFF101318).copy(alpha = 0.82f),
            wallpaperActive = true,
          )
        else ->
          style.styledSolidBackground(
            isDark = isDark,
            fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
            wallpaperActive = false,
          )
      },
    animationSpec = tween(if (reduceMotion) 0 else 180),
    label = "moodPillBg",
  )
  val contentColor =
    when {
      isFiltered && wallpaperActive -> MaterialTheme.colorScheme.onPrimary
      isFiltered -> MaterialTheme.colorScheme.onSurface
      wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass -> Color.White
      else -> MaterialTheme.colorScheme.onSurface
    }
  val borderStroke =
    when {
      isFiltered -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.85f))
      style == SurfaceInterfaceStyle.LiquidGlass ->
        if (borderScale > 0f || wallpaperActive) {
          BorderStroke(0.75.dp, Color.White.copy(alpha = if (wallpaperActive) 0.24f else 0.14f * borderScale))
        } else null
      else -> style.styledBorderStroke(isDark, borderScale)
    }

  Surface(
    shape = CircleShape,
    color = containerColor,
    border = borderStroke,
    modifier =
      Modifier
        .height(34.dp)
        .then(if (reduceMotion) Modifier else Modifier.animateContentSize(AppMotion.IntSizeSpring)),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Row(
        modifier =
          Modifier
            .fillMaxHeight()
            .clickable(onClick = onOpenSheet)
            .padding(start = 11.dp, end = if (isFiltered) 8.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        if (activeChip != null) {
          val glyph = remember(activeChip.title) { musicMoodGlyph(activeChip.title) }
          Text(
            text = if (glyph.isNotEmpty()) "$glyph ${activeChip.title}" else activeChip.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        } else {
          Icon(
            imageVector = Icons.RoundedFilled.Tune,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "Moods",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
          )
          Icon(
            imageVector = Icons.RoundedFilled.ArrowDropDown,
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.85f),
            modifier = Modifier.size(16.dp),
          )
        }
      }
      if (isFiltered) {
        Box(
          modifier =
            Modifier
              .width(1.dp)
              .height(16.dp)
              .background(contentColor.copy(alpha = 0.30f)),
        )
        Box(
          modifier =
            Modifier
              .width(30.dp)
              .fillMaxHeight()
              .clickable(onClick = onClearMood),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Close,
            contentDescription = "Clear mood filter",
            tint = contentColor,
            modifier = Modifier.size(15.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicMoodPickerSheet(
  chips: List<YouTubeMusicChip>,
  selectedParams: String?,
  onDismiss: () -> Unit,
  onSelectChip: (YouTubeMusicChip?) -> Unit,
) {
  val style = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val sheetBg =
    when (style) {
      SurfaceInterfaceStyle.AmoledMatte -> if (isDark) Color(0xFF0E1014) else Color(0xFFF3F4F6)
      SurfaceInterfaceStyle.MinimalOutline -> if (isDark) Color(0xFF060608) else Color(0xFFFFFFFF)
      SurfaceInterfaceStyle.MaterialExpressive -> MaterialTheme.colorScheme.surfaceContainerHigh
      SurfaceInterfaceStyle.FrostedSatin -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
      SurfaceInterfaceStyle.LiquidGlass -> if (isDark) Color(0xFF12161D) else MaterialTheme.colorScheme.surfaceContainerHigh
      SurfaceInterfaceStyle.Retro,
      SurfaceInterfaceStyle.RetroArcade,
      SurfaceInterfaceStyle.RetroGameBoy,
      SurfaceInterfaceStyle.RetroSnes,
      -> style.retroPaletteOrNull()?.surface ?: MaterialTheme.colorScheme.surfaceContainerHigh
      SurfaceInterfaceStyle.NeoBrutalPop,
      SurfaceInterfaceStyle.SwissStudio,
      SurfaceInterfaceStyle.CozySepiaPaper,
      SurfaceInterfaceStyle.NordicAurora,
      SurfaceInterfaceStyle.BlueprintHud,
      SurfaceInterfaceStyle.SoftClay3D,
      -> style.signaturePaletteOrNull()?.surface ?: MaterialTheme.colorScheme.surfaceContainerHigh
    }
  val rows = remember(chips) { chips.chunked(2) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
    containerColor = sheetBg,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Choose a mood",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        if (selectedParams != null) {
          Surface(
            onClick = { onSelectChip(null) },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
          ) {
            Text(
              text = "Reset",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { pair ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            pair.forEach { chip ->
              val selected = chip.params == selectedParams
              val glyph = remember(chip.title) { musicMoodGlyph(chip.title) }
              val gradient = remember(chip.title) { musicMoodGradient(chip.title) }
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(gradient))
                    .then(
                      if (selected) {
                        Modifier.border(2.dp, Color.White, RoundedCornerShape(16.dp))
                      } else {
                        Modifier.border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                      },
                    )
                    .clickable { onSelectChip(if (selected) null else chip) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = chip.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                  )
                  if (selected) {
                    Icon(
                      imageVector = Icons.RoundedFilled.CheckCircle,
                      contentDescription = "Selected",
                      tint = Color.White,
                      modifier = Modifier.size(18.dp),
                    )
                  } else if (glyph.isNotEmpty()) {
                    Text(
                      text = glyph,
                      style = MaterialTheme.typography.titleMedium,
                    )
                  }
                }
              }
            }
            if (pair.size == 1) {
              Spacer(modifier = Modifier.weight(1f))
            }
          }
        }
      }
    }
  }
}

private fun musicMoodGradient(title: String): List<Color> =
  when {
    title.contains("podcast", ignoreCase = true) -> listOf(Color(0xFF28415B), Color(0xFF152230))
    title.contains("feel", ignoreCase = true) -> listOf(Color(0xFFBA6D1D), Color(0xFF61310F))
    title.contains("relax", ignoreCase = true) -> listOf(Color(0xFF1D6F7A), Color(0xFF0E3440))
    title.contains("romanc", ignoreCase = true) -> listOf(Color(0xFF872B6A), Color(0xFF3F1436))
    title.contains("energ", ignoreCase = true) -> listOf(Color(0xFFB53B2E), Color(0xFF561B16))
    title.contains("workout", ignoreCase = true) -> listOf(Color(0xFF1E7552), Color(0xFF0E3827))
    title.contains("party", ignoreCase = true) -> listOf(Color(0xFF703DC7), Color(0xFF2E175A))
    title.contains("sleep", ignoreCase = true) -> listOf(Color(0xFF394578), Color(0xFF181D38))
    title.contains("focus", ignoreCase = true) -> listOf(Color(0xFF3C536B), Color(0xFF1A2633))
    title.contains("commut", ignoreCase = true) -> listOf(Color(0xFF5B4A73), Color(0xFF281F36))
    title.contains("sad", ignoreCase = true) -> listOf(Color(0xFF3D4B5C), Color(0xFF1A212B))
    else -> listOf(Color(0xFF474E5E), Color(0xFF222630))
  }

/**
 * Swipeable Featured Hero Deck with rich bottom scrim for guaranteed readability on any artwork.
 */
@Composable
private fun MusicHeroDeck(
  items: List<MusicDeckItem>,
  activeVideoId: String?,
  resolvingVideoId: String?,
  isCompactPhone: Boolean,
  lowEnd: Boolean,
  reduceMotion: Boolean,
  style: SurfaceInterfaceStyle,
  isDark: Boolean,
  borderScale: Float,
  onPlayTrack: (YouTubeVideoItem, List<YouTubeVideoItem>) -> Unit,
  onOpenCollection: (YouTubeMusicCollection) -> Unit,
) {
  val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size })
  val cardHeight = if (isCompactPhone) 174.dp else 208.dp
  val deckBorder =
    when (style) {
      SurfaceInterfaceStyle.MinimalOutline -> BorderStroke(1.dp, Color.White.copy(alpha = 0.28f))
      SurfaceInterfaceStyle.LiquidGlass ->
        if (borderScale > 0f) BorderStroke(0.85.dp, Color.White.copy(alpha = 0.22f * borderScale)) else null
      else -> style.styledBorderStroke(isDark, borderScale)
    }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    HorizontalPager(
      state = pagerState,
      pageSpacing = 12.dp,
      contentPadding = PaddingValues(end = if (items.size > 1 && isCompactPhone) 28.dp else 0.dp),
      beyondViewportPageCount = if (lowEnd) 0 else 1,
      modifier = Modifier.fillMaxWidth(),
    ) { page ->
      val item = items[page]
      val title: String
      val subtitle: String
      val badge: String
      val imageUrl: String
      val isPlaying: Boolean
      val isResolving: Boolean
      when (item) {
        is MusicDeckItem.Track -> {
          title = item.video.title
          subtitle = item.video.channelName.ifBlank { item.video.durationText }
          badge = if (activeVideoId == item.video.videoId) "NOW PLAYING" else "FEATURED"
          imageUrl = item.video.thumbnailUrl
          isPlaying = activeVideoId == item.video.videoId
          isResolving = resolvingVideoId == item.video.videoId
        }
        is MusicDeckItem.Collection -> {
          title = item.collection.title
          subtitle = item.collection.subtitle
          badge = if (item.collection.isArtist) "ARTIST" else if (item.collection.isAlbum) "ALBUM" else "MIX"
          imageUrl = item.collection.thumbnailUrl
          isPlaying = false
          isResolving = false
        }
      }

      val pageModifier =
        if (!lowEnd && !reduceMotion) {
          Modifier.graphicsLayer {
            val pageOffset =
              ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            val scale = lerp(0.95f, 1f, 1f - pageOffset)
            scaleX = scale
            scaleY = scale
            alpha = lerp(0.84f, 1f, 1f - pageOffset)
          }
        } else {
          Modifier
        }

      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .then(pageModifier)
            .clip(MusicHeroCardShape)
            .background(Color(0xFF12161C))
            .then(if (deckBorder != null) Modifier.border(deckBorder, MusicHeroCardShape) else Modifier)
            .clickable {
              when (item) {
                is MusicDeckItem.Track -> onPlayTrack(item.video, item.queue)
                is MusicDeckItem.Collection -> onOpenCollection(item.collection)
              }
            },
      ) {
        if (imageUrl.isNotBlank()) {
          RemoteImage(
            url = imageUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 640,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Box(
            modifier = Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF283044), Color(0xFF11141C)))),
          )
        }
        // Deep readable bottom scrim — guarantees crisp contrast on every bright/white thumbnail
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  0.0f to Color.Black.copy(alpha = 0.22f),
                  0.38f to Color.Black.copy(alpha = 0.30f),
                  0.72f to Color.Black.copy(alpha = 0.74f),
                  1.0f to Color.Black.copy(alpha = 0.92f),
                ),
              ),
        )
        // Badge pill
        Surface(
          shape = CircleShape,
          color = if (isPlaying) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.62f),
          border = if (isPlaying) null else BorderStroke(0.6.dp, Color.White.copy(alpha = 0.28f)),
          modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) {
          Text(
            text = badge,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (isPlaying) MaterialTheme.colorScheme.onPrimary else Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          )
        }
        // Title + Play button
        Row(
          modifier =
            Modifier
              .align(Alignment.BottomStart)
              .fillMaxWidth()
              .padding(start = 14.dp, end = 12.dp, bottom = 12.dp),
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Text(
              text = title,
              style =
                MaterialTheme.typography.titleMedium.copy(
                  shadow = Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 1.5f), 8f),
                ),
              fontWeight = FontWeight.ExtraBold,
              color = Color.White,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
              Text(
                text = subtitle,
                style =
                  MaterialTheme.typography.bodySmall.copy(
                    shadow = Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 6f),
                  ),
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(42.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              if (isResolving) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              } else {
                Icon(
                  imageVector = if (isPlaying) Icons.RoundedFilled.Equalizer else Icons.RoundedFilled.PlayArrow,
                  contentDescription = "Play $title",
                  tint = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          }
        }
      }
    }

    if (items.size > 1) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        repeat(items.size) { index ->
          val active = pagerState.currentPage == index
          val dotWidth by animateDpAsState(
            targetValue = if (active) 20.dp else 6.dp,
            animationSpec = tween(if (reduceMotion) 0 else 220),
            label = "heroDotWidth",
          )
          Box(
            modifier =
              Modifier
                .padding(horizontal = 3.dp)
                .height(6.dp)
                .width(dotWidth)
                .clip(CircleShape)
                .background(
                  if (active) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    Color.White.copy(alpha = 0.36f)
                  },
                ),
          )
        }
      }
    }
  }
}

/**
 * Spotify-style 2×3 quick-tap Bento grid with crisp high-readability tiles across every surface style.
 */
@Composable
private fun MusicBentoGrid(
  items: List<MusicDeckItem>,
  activeVideoId: String?,
  resolvingVideoId: String?,
  style: SurfaceInterfaceStyle,
  isDark: Boolean,
  borderScale: Float,
  wallpaperActive: Boolean,
  lowEnd: Boolean,
  reduceMotion: Boolean,
  onPlayTrack: (YouTubeVideoItem, List<YouTubeVideoItem>) -> Unit,
  onOpenCollection: (YouTubeMusicCollection) -> Unit,
) {
  val rows = remember(items) { items.take(6).chunked(2) }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    rows.forEach { pair ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        pair.forEach { item ->
          val title: String
          val imageUrl: String
          val isPlaying: Boolean
          val isResolving: Boolean
          when (item) {
            is MusicDeckItem.Track -> {
              title = item.video.title
              imageUrl = item.video.thumbnailUrl
              isPlaying = activeVideoId == item.video.videoId
              isResolving = resolvingVideoId == item.video.videoId
            }
            is MusicDeckItem.Collection -> {
              title = item.collection.title
              imageUrl = item.collection.thumbnailUrl
              isPlaying = false
              isResolving = false
            }
          }
          val interaction = remember { MutableInteractionSource() }
          val pressed by interaction.collectIsPressedAsState()
          val scale by animateFloatAsState(
            targetValue = if (pressed && !lowEnd && !reduceMotion) 0.96f else 1f,
            animationSpec = if (pressed) AppMotion.Spatial.Press else AppMotion.Spatial.Release,
            label = "bentoScale",
          )
          val tileBg =
            when {
              isPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = if (wallpaperActive) 0.86f else 0.26f)
              wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass ->
                Color(0xFF0E1217).copy(alpha = 0.80f)
              else ->
                style.styledSolidBackground(
                  isDark = isDark,
                  fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                  wallpaperActive = wallpaperActive,
                )
            }
          val tileTextColor =
            when {
              isPlaying && wallpaperActive -> MaterialTheme.colorScheme.onPrimary
              isPlaying -> MaterialTheme.colorScheme.onSurface
              wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass -> Color.White
              else -> MaterialTheme.colorScheme.onSurface
            }
          val tileBorder =
            when {
              isPlaying -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.9f))
              style == SurfaceInterfaceStyle.LiquidGlass ->
                if (borderScale > 0f || wallpaperActive) {
                  BorderStroke(0.7.dp, Color.White.copy(alpha = if (wallpaperActive) 0.16f else 0.12f * borderScale))
                } else null
              else -> style.styledBorderStroke(isDark, borderScale)
            }

          Surface(
            shape = MusicBentoTileShape,
            color = tileBg,
            border = tileBorder,
            modifier =
              Modifier
                .weight(1f)
                .height(58.dp)
                .then(
                  if (!lowEnd && !reduceMotion) {
                    Modifier.graphicsLayer {
                      scaleX = scale
                      scaleY = scale
                    }
                  } else Modifier,
                )
                .clip(MusicBentoTileShape)
                .clickable(
                  interactionSource = interaction,
                  indication = null,
                  onClick = {
                    when (item) {
                      is MusicDeckItem.Track -> onPlayTrack(item.video, item.queue)
                      is MusicDeckItem.Collection -> onOpenCollection(item.collection)
                    }
                  },
                ),
          ) {
            Row(
              modifier = Modifier.fillMaxSize(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(58.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
              ) {
                if (imageUrl.isNotBlank()) {
                  RemoteImage(
                    url = imageUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    maxDimensionPx = 160,
                    modifier = Modifier.fillMaxSize(),
                  )
                } else {
                  Icon(
                    imageVector = Icons.RoundedFilled.Audiotrack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                  )
                }
              }
              Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tileTextColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 9.dp, end = 6.dp),
              )
              if (isResolving) {
                CircularProgressIndicator(
                  modifier = Modifier.padding(end = 9.dp).size(15.dp),
                  strokeWidth = 2.dp,
                  color = tileTextColor,
                )
              } else if (isPlaying) {
                Icon(
                  imageVector = Icons.RoundedFilled.Equalizer,
                  contentDescription = "Now playing",
                  tint = tileTextColor,
                  modifier = Modifier.padding(end = 9.dp).size(16.dp),
                )
              }
            }
          }
        }
        if (pair.size == 1) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun MusicQuickPicksShelfBlock(
  title: String,
  strapline: String,
  tracks: List<YouTubeVideoItem>,
  resolvingVideoId: String?,
  activeVideoId: String? = null,
  actionLabel: String = "Play all",
  onHeaderAction: (() -> Unit)? = null,
  onShuffleAll: (() -> Unit)? = null,
  onPlayAll: () -> Unit,
  onTrackClick: (Int) -> Unit,
  onQueueNext: ((YouTubeVideoItem) -> Unit)? = null,
  onStartRadio: ((YouTubeVideoItem) -> Unit)? = null,
  onTrackMoreClick: (YouTubeVideoItem) -> Unit,
) {
  val configuration = LocalConfiguration.current
  val screenWidthDp = configuration.screenWidthDp
  val isWide = screenWidthDp >= 600
  val columnWidth =
    remember(screenWidthDp) {
      if (screenWidthDp < 600) {
        (screenWidthDp - 44).dp.coerceIn(248.dp, 340.dp)
      } else {
        (screenWidthDp * 0.44f).dp.coerceIn(300.dp, 380.dp)
      }
    }
  val chunkedColumns = remember(tracks) { tracks.chunked(4) }

  val style = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val borderScale = rememberSurfaceBorderScale()
  val wallpaperActive = LocalAppWallpaperActive.current
  val sheetShape = RoundedCornerShape(18.dp)
  val sheetBg = style.styledSolidBackground(
    isDark = isDark,
    fallbackColor =
      if (wallpaperActive) Color(0xFF0D1116).copy(alpha = 0.80f)
      else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.44f),
    wallpaperActive = wallpaperActive,
  )
  val sheetBorder = when (style) {
    SurfaceInterfaceStyle.LiquidGlass ->
      if (borderScale > 0f || wallpaperActive) {
        BorderStroke(0.75.dp, Color.White.copy(alpha = if (wallpaperActive) 0.14f else 0.12f * borderScale))
      } else null
    else -> style.styledBorderStroke(isDark, borderScale)
  }
  val dividerColor = if (isDark || wallpaperActive) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.07f)
  val headingShadow =
    remember(wallpaperActive) {
      if (wallpaperActive) {
        Shadow(
          color = Color.Black.copy(alpha = 0.90f),
          offset = Offset(0f, 1.5f),
          blurRadius = 7f,
        )
      } else null
    }
  val headerTitleColor = if (wallpaperActive) Color.White else MaterialTheme.colorScheme.onSurface

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
        if (strapline.isNotBlank()) {
          Text(
            text = strapline,
            style = MaterialTheme.typography.labelSmall.copy(shadow = headingShadow),
            color = if (wallpaperActive) Color.White.copy(alpha = 0.86f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(shadow = headingShadow),
          fontWeight = FontWeight.Bold,
          color = headerTitleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (onShuffleAll != null && tracks.size > 1) {
          val shuffleBg =
            if (wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass) {
              Color(0xFF0E1217).copy(alpha = 0.82f)
            } else {
              style.styledSolidBackground(
                isDark = isDark,
                fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
                wallpaperActive = wallpaperActive,
              )
            }
          val shuffleTint =
            if (wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass) Color.White
            else MaterialTheme.colorScheme.onSurface
          Surface(
            onClick = onShuffleAll,
            shape = CircleShape,
            color = shuffleBg,
            border = BorderStroke(0.75.dp, shuffleTint.copy(alpha = 0.24f)),
            modifier = Modifier.heightIn(min = 32.dp),
          ) {
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Shuffle,
                contentDescription = "Shuffle $title",
                tint = shuffleTint,
                modifier = Modifier.size(15.dp),
              )
            }
          }
        }
        val actionBg =
          when {
            onHeaderAction == null -> MaterialTheme.colorScheme.primary
            wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass -> Color(0xFF0E1217).copy(alpha = 0.84f)
            else ->
              style.styledSolidBackground(
                isDark = isDark,
                fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                wallpaperActive = wallpaperActive,
              )
          }
        val actionTint =
          when {
            onHeaderAction == null -> MaterialTheme.colorScheme.onPrimary
            wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass -> Color.White
            else -> MaterialTheme.colorScheme.onSurface
          }
        Surface(
          onClick = onHeaderAction ?: onPlayAll,
          shape = CircleShape,
          color = actionBg,
          border = if (onHeaderAction == null) null else BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
          modifier = Modifier.heightIn(min = 32.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          ) {
            if (onHeaderAction == null) {
              Icon(
                imageVector = Icons.RoundedFilled.PlayArrow,
                contentDescription = null,
                tint = actionTint,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
            }
            Text(
              actionLabel,
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.Bold,
              color = actionTint,
              maxLines = 1,
            )
          }
        }
      }
    }

    if (tracks.size <= 4) {
      if (isWide && tracks.size > 1) {
        val rows = remember(tracks) { tracks.chunked(2) }
        Surface(
          shape = sheetShape,
          color = sheetBg,
          border = sheetBorder,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            rows.forEachIndexed { rIdx, pair ->
              if (rIdx > 0) {
                Box(modifier = Modifier.fillMaxWidth().height(0.6.dp).background(dividerColor))
              }
              Row(modifier = Modifier.fillMaxWidth()) {
                pair.forEachIndexed { cIdx, track ->
                  val idx = rIdx * 2 + cIdx
                  Box(modifier = Modifier.weight(1f)) {
                    MusicTrackRow(
                      track = track,
                      isResolving = resolvingVideoId == track.videoId,
                      isPlaying = activeVideoId == track.videoId,
                      compact = true,
                      embeddedInSheet = true,
                      onClick = { onTrackClick(idx) },
                      onQueueNext = onQueueNext?.let { handler -> { handler(track) } },
                      onStartRadio = onStartRadio?.let { handler -> { handler(track) } },
                      onMoreClick = { onTrackMoreClick(track) },
                    )
                  }
                }
                if (pair.size == 1) {
                  Spacer(modifier = Modifier.weight(1f))
                }
              }
            }
          }
        }
      } else {
        Surface(
          shape = sheetShape,
          color = sheetBg,
          border = sheetBorder,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            tracks.forEachIndexed { idx, track ->
              if (idx > 0) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 62.dp)
                    .height(0.6.dp)
                    .background(dividerColor),
                )
              }
              MusicTrackRow(
                track = track,
                isResolving = resolvingVideoId == track.videoId,
                isPlaying = activeVideoId == track.videoId,
                compact = true,
                embeddedInSheet = true,
                onClick = { onTrackClick(idx) },
                onQueueNext = onQueueNext?.let { handler -> { handler(track) } },
                onStartRadio = onStartRadio?.let { handler -> { handler(track) } },
                onMoreClick = { onTrackMoreClick(track) },
              )
            }
          }
        }
      }
    } else {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(
          chunkedColumns,
          key = { colIdx, col -> "qp_${title}_${colIdx}_${col.firstOrNull()?.videoId}" },
          contentType = { _, _ -> "music_quick_picks_col" },
        ) { colIdx, colTracks ->
          Surface(
            shape = sheetShape,
            color = sheetBg,
            border = sheetBorder,
            modifier = Modifier.width(columnWidth),
          ) {
            Column(modifier = Modifier.fillMaxWidth()) {
              colTracks.forEachIndexed { rowIdx, track ->
                val absoluteIndex = colIdx * 4 + rowIdx
                if (rowIdx > 0) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(start = 62.dp)
                      .height(0.6.dp)
                      .background(dividerColor),
                  )
                }
                MusicTrackRow(
                  track = track,
                  isResolving = resolvingVideoId == track.videoId,
                  isPlaying = activeVideoId == track.videoId,
                  compact = true,
                  embeddedInSheet = true,
                  onClick = { onTrackClick(absoluteIndex) },
                  onQueueNext = onQueueNext?.let { handler -> { handler(track) } },
                  onStartRadio = onStartRadio?.let { handler -> { handler(track) } },
                  onMoreClick = { onTrackMoreClick(track) },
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
private fun MusicCarouselShelfBlock(
  title: String,
  strapline: String,
  items: List<YouTubeMusicShelfItem>,
  onPlayTrack: (YouTubeVideoItem, List<YouTubeVideoItem>) -> Unit,
  onOpenCollection: (YouTubeMusicCollection) -> Unit,
) {
  val shelfTracks =
    remember(items) {
      items.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
    }
  val wallpaperActive = LocalAppWallpaperActive.current
  val headingShadow =
    remember(wallpaperActive) {
      if (wallpaperActive) {
        Shadow(
          color = Color.Black.copy(alpha = 0.90f),
          offset = Offset(0f, 1.5f),
          blurRadius = 7f,
        )
      } else null
    }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Column {
      if (strapline.isNotBlank()) {
        Text(
          text = strapline,
          style = MaterialTheme.typography.labelSmall.copy(shadow = headingShadow),
          color = if (wallpaperActive) Color.White.copy(alpha = 0.84f) else MaterialTheme.colorScheme.onSurfaceVariant,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium.copy(shadow = headingShadow),
        fontWeight = FontWeight.Bold,
        color = if (wallpaperActive) Color.White else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      itemsIndexed(
        items,
        key = { idx, item ->
          when (item) {
            is YouTubeMusicShelfItem.Track -> "mc_t_${idx}_${item.video.videoId}"
            is YouTubeMusicShelfItem.Collection -> "mc_c_${idx}_${item.collection.browseId}"
          }
        },
        contentType = { _, item ->
          when (item) {
            is YouTubeMusicShelfItem.Track -> "music_carousel_track"
            is YouTubeMusicShelfItem.Collection -> "music_carousel_col"
          }
        },
      ) { _, item ->
        when (item) {
          is YouTubeMusicShelfItem.Track -> {
            MusicCollectionSquareCard(
              title = item.video.title,
              subtitle = item.video.channelName,
              thumbnailUrl = item.video.thumbnailUrl,
              isArtist = false,
              showPlayBadge = true,
              onClick = { onPlayTrack(item.video, shelfTracks) },
            )
          }
          is YouTubeMusicShelfItem.Collection -> {
            MusicCollectionSquareCard(
              title = item.collection.title,
              subtitle = item.collection.subtitle,
              thumbnailUrl = item.collection.thumbnailUrl,
              isArtist = item.collection.isArtist,
              showPlayBadge = !item.collection.isArtist,
              badgeLabel = if (item.collection.isArtist) "Artist" else "Mix",
              onClick = { onOpenCollection(item.collection) },
            )
          }
        }
      }
    }
  }
}

private fun musicMoodGlyph(title: String): String =
  when {
    title.contains("podcast", ignoreCase = true) -> "🎧"
    title.contains("feel", ignoreCase = true) -> "✨"
    title.contains("energ", ignoreCase = true) -> "⚡"
    title.contains("romanc", ignoreCase = true) -> "💜"
    title.contains("relax", ignoreCase = true) -> "🌊"
    title.contains("workout", ignoreCase = true) -> "🔥"
    title.contains("party", ignoreCase = true) -> "🎉"
    title.contains("commut", ignoreCase = true) -> "🚗"
    title.contains("sleep", ignoreCase = true) -> "🌙"
    title.contains("focus", ignoreCase = true) -> "🎯"
    title.contains("sad", ignoreCase = true) -> "🌧"
    else -> ""
  }

@Composable
private fun MusicCollectionSquareCard(
  title: String,
  subtitle: String,
  thumbnailUrl: String,
  isArtist: Boolean,
  showPlayBadge: Boolean,
  badgeLabel: String = "",
  onClick: () -> Unit,
) {
  val isCompactPhone = LocalConfiguration.current.screenWidthDp < 600
  val cardSize = if (isCompactPhone) 132.dp else 152.dp
  val cardPalette = rememberUnifiedMediaCardPalette()
  // Option A — Single Flush Card: artwork + caption joined seamlessly inside one surface-style-aware card.
  Surface(
    shape = MusicSquareCardShape,
    color = cardPalette.containerColor,
    border = cardPalette.border,
    modifier =
      Modifier
        .width(cardSize)
        .clip(MusicSquareCardShape)
        .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .then(
              if (isArtist) {
                Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp).height(cardSize - 20.dp).clip(CircleShape)
              } else {
                Modifier.height(cardSize)
              },
            )
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
      ) {
        if (thumbnailUrl.isNotBlank()) {
          RemoteImage(
            url = thumbnailUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 384,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.Audiotrack,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(36.dp),
            )
          }
        }
        if (!isArtist) {
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    0.50f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = 0.40f),
                  ),
                ),
          )
        }
        if (badgeLabel.isNotBlank() && !isArtist) {
          Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.58f),
            border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f)),
            modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
          ) {
            Text(
              text = badgeLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
        if (showPlayBadge) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.94f),
            modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp).size(30.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = 9.dp, vertical = 8.dp),
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Bold,
          color = cardPalette.titleColor,
          minLines = if (isArtist) 1 else 2,
          maxLines = if (isArtist) 1 else 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle.ifBlank { " " },
          style = MaterialTheme.typography.labelSmall,
          color = cardPalette.subtitleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun MusicTrackRow(
  track: YouTubeVideoItem,
  isResolving: Boolean,
  isPlaying: Boolean = false,
  compact: Boolean = false,
  embeddedInSheet: Boolean = false,
  indexNumber: Int? = null,
  onClick: () -> Unit,
  onQueueNext: (() -> Unit)? = null,
  onStartRadio: (() -> Unit)? = null,
  onMoreClick: () -> Unit,
) {
  val style = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  val wallpaperActive = LocalAppWallpaperActive.current
  val rowBg = when {
    isPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = if (wallpaperActive && !embeddedInSheet) 0.34f else 0.22f)
    embeddedInSheet -> Color.Transparent
    wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass -> Color(0xFF0E1217).copy(alpha = 0.80f)
    else -> style.styledSolidBackground(isDark, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f), wallpaperActive)
  }
  val usesDarkWallpaperGlass = wallpaperActive && style == SurfaceInterfaceStyle.LiquidGlass
  val primaryTextColor =
    if (usesDarkWallpaperGlass) Color.White
    else MaterialTheme.colorScheme.onSurface
  val secondaryTextColor =
    if (usesDarkWallpaperGlass) Color.White.copy(alpha = 0.80f)
    else MaterialTheme.colorScheme.onSurfaceVariant
  val rowBorder = when {
    embeddedInSheet -> null
    isPlaying -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.72f))
    style == SurfaceInterfaceStyle.LiquidGlass ->
      if (borderScale > 0f) BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f * borderScale)) else null
    else -> style.styledBorderStroke(isDark, borderScale)
  }
  Surface(
    shape = if (embeddedInSheet) androidx.compose.ui.graphics.RectangleShape else MusicTrackRowShape,
    color = rowBg,
    border = rowBorder,
    modifier =
      Modifier
        .fillMaxWidth()
        .then(if (embeddedInSheet) Modifier else Modifier.clip(MusicTrackRowShape))
        .clickable(onClick = onClick),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(
            start = if (indexNumber != null) 10.dp else 8.dp,
            end = 4.dp,
            top = if (compact) 6.dp else 8.dp,
            bottom = if (compact) 6.dp else 8.dp,
          ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (indexNumber != null) {
        Text(
          text = indexNumber.toString(),
          style = MaterialTheme.typography.labelMedium,
          color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.width(20.dp),
        )
      }
      Box(
        modifier =
          Modifier
            .size(if (compact) 48.dp else 52.dp)
            .clip(MusicTrackArtShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
      ) {
        if (track.thumbnailUrl.isNotBlank()) {
          RemoteImage(
            url = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 160,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.RoundedFilled.Audiotrack,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
          )
        }
        if (isResolving) {
          Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f)),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
          }
        } else if (isPlaying) {
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.42f)),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Equalizer,
              contentDescription = "Now playing",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = track.title,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          color = if (isPlaying) MaterialTheme.colorScheme.primary else primaryTextColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val meta =
          remember(track.channelName, track.durationText, track.viewCountText, compact) {
            buildList {
              if (track.channelName.isNotBlank()) add(track.channelName)
              if (track.durationText.isNotBlank()) add(track.durationText)
              if (!compact && track.viewCountText.isNotBlank()) add(track.viewCountText)
            }.joinToString(" • ")
          }
        if (meta.isNotBlank()) {
          Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            color = secondaryTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (onStartRadio != null) {
        AppTooltipIconButton(
          tooltipTitle = "Start Endless Radio",
          tooltipDescription = "Play this song and queue a YouTube Radio Mix",
          onClick = onStartRadio,
          modifier = Modifier.size(34.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.QueueMusic,
            contentDescription = "Start Endless Radio",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp),
          )
        }
      }
      if (onQueueNext != null) {
        AppTooltipIconButton(
          tooltipTitle = "Play next",
          tooltipDescription = "Insert track right after current song in queue",
          onClick = onQueueNext,
          modifier = Modifier.size(34.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.AddToQueue,
            contentDescription = "Play next",
            tint = secondaryTextColor,
            modifier = Modifier.size(17.dp),
          )
        }
      }
      AppTooltipIconButton(
        tooltipTitle = "Track options",
        tooltipDescription = "Download, save, view radio, or manage song",
        onClick = onMoreClick,
        modifier = Modifier.size(34.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.MoreVert,
          contentDescription = "Track options",
          tint = secondaryTextColor,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun MusicCollectionRow(
  collection: YouTubeMusicCollection,
  onClick: () -> Unit,
) {
  val style = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  val wallpaperActive = LocalAppWallpaperActive.current
  val rowPalette = rememberUnifiedMediaCardPalette(wallpaperActive = wallpaperActive)
  Surface(
    shape = MusicCollectionRowShape,
    color = rowPalette.containerColor,
    border = rowPalette.border,
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(MusicCollectionRowShape)
        .clickable(onClick = onClick),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(52.dp)
            .clip(if (collection.isArtist) CircleShape else MusicCollectionArtShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
      ) {
        if (collection.thumbnailUrl.isNotBlank()) {
          RemoteImage(
            url = collection.thumbnailUrl,
            contentDescription = collection.title,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 160,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(imageVector = Icons.RoundedFilled.PlaylistPlay, contentDescription = null)
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = collection.title,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (collection.subtitle.isNotBlank()) {
          Text(
            text = collection.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun MusicSearchResultsView(
  uiState: YouTubeUiState,
  activeVideoId: String?,
  listState: LazyListState,
  contentTopClearance: Dp,
  bottomClearance: Dp,
  onDismissBanner: () -> Unit,
  onSelectSearchFilter: (YouTubeMusicSearchFilter) -> Unit,
  onPlayTracks: (List<YouTubeVideoItem>, Int, Boolean) -> Unit,
  onQueueTrackNext: (YouTubeVideoItem) -> Unit,
  onStartRadio: (YouTubeVideoItem) -> Unit = {},
  onOpenCollection: (YouTubeMusicCollection) -> Unit,
  onLoadMore: () -> Unit,
  onOpenTrackMenu: (YouTubeVideoItem) -> Unit,
  onRetry: () -> Unit,
) {
  val searchData = uiState.musicSearchData
  LazyColumn(
    state = listState,
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = 14.dp,
        end = 14.dp,
        top = contentTopClearance + 8.dp,
        bottom = bottomClearance,
      ),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    uiState.statusBanner?.let { banner ->
      item(key = "ms_banner", contentType = "ms_banner") {
        YouTubeStatusBanner(banner = banner, onDismiss = onDismissBanner)
      }
    }

    item(key = "ms_filters", contentType = "ms_filters") {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(YouTubeMusicSearchFilter.entries, key = { it.name }, contentType = { "ms_filter_chip" }) { filter ->
          FilterChip(
            selected = uiState.musicSearchFilter == filter,
            onClick = { onSelectSearchFilter(filter) },
            label = { Text(filter.label) },
          )
        }
      }
    }

    if (uiState.isLoading) {
      item(key = "ms_loading", contentType = "ms_loading") {
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      return@LazyColumn
    }

    if (uiState.errorMessage != null && (searchData == null || (searchData.topResult == null && searchData.shelves.isEmpty()))) {
      item(key = "ms_error", contentType = "ms_error") {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = uiState.errorMessage,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(onClick = onRetry) { Text("Retry") }
        }
      }
      return@LazyColumn
    }

    searchData?.topResult?.let { top ->
      item(key = "ms_top_result_hdr", contentType = "ms_header") {
        Text(
          text = "Top result",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      item(key = "ms_top_result", contentType = "ms_top_result") {
        when (top) {
          is YouTubeMusicShelfItem.Track -> {
            MusicTrackRow(
              track = top.video,
              isResolving = uiState.musicResolvingVideoId == top.video.videoId,
              isPlaying = activeVideoId == top.video.videoId,
              onClick = { onPlayTracks(listOf(top.video), 0, false) },
              onQueueNext = { onQueueTrackNext(top.video) },
              onStartRadio = { onStartRadio(top.video) },
              onMoreClick = { onOpenTrackMenu(top.video) },
            )
          }
          is YouTubeMusicShelfItem.Collection -> {
            MusicCollectionRow(
              collection = top.collection,
              onClick = { onOpenCollection(top.collection) },
            )
          }
        }
      }
    }

    searchData?.shelves?.forEach { shelf ->
      val shelfTracks = shelf.items.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
      item(key = "ms_hdr_${shelf.id}", contentType = "ms_header") {
        Row(
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = shelf.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          if (shelfTracks.size > 1) {
            TextButton(onClick = { onPlayTracks(shelfTracks, 0, false) }) {
              Text("Play all")
            }
          }
        }
      }
      itemsIndexed(
        shelf.items,
        key = { idx, item ->
          when (item) {
            is YouTubeMusicShelfItem.Track -> "ms_${shelf.id}_t_${item.video.videoId}_$idx"
            is YouTubeMusicShelfItem.Collection -> "ms_${shelf.id}_c_${item.collection.browseId}_$idx"
          }
        },
        contentType = { _, item ->
          when (item) {
            is YouTubeMusicShelfItem.Track -> "ms_track"
            is YouTubeMusicShelfItem.Collection -> "ms_col"
          }
        },
      ) { _, item ->
        when (item) {
          is YouTubeMusicShelfItem.Track -> {
            val tIdx = shelfTracks.indexOfFirst { it.videoId == item.video.videoId }.coerceAtLeast(0)
            MusicTrackRow(
              track = item.video,
              isResolving = uiState.musicResolvingVideoId == item.video.videoId,
              isPlaying = activeVideoId == item.video.videoId,
              onClick = { onPlayTracks(shelfTracks, tIdx, false) },
              onQueueNext = { onQueueTrackNext(item.video) },
              onStartRadio = { onStartRadio(item.video) },
              onMoreClick = { onOpenTrackMenu(item.video) },
            )
          }
          is YouTubeMusicShelfItem.Collection -> {
            MusicCollectionRow(
              collection = item.collection,
              onClick = { onOpenCollection(item.collection) },
            )
          }
        }
      }
    }

    if (uiState.isLoadingMore || searchData?.continuationToken != null) {
      item(key = "ms_load_more", contentType = "ms_load_more") {
        ChannelLoadMoreFooter(
          isLoadingMore = uiState.isLoadingMore,
          label = "Load more results",
          onLoadMore = onLoadMore,
        )
      }
    }
  }
}

@Composable
private fun MusicCollectionDetailView(
  collection: YouTubeMusicCollection,
  detail: YouTubeMusicCollectionDetail?,
  isLoading: Boolean,
  isLoadingMore: Boolean,
  resolvingVideoId: String?,
  activeVideoId: String?,
  listState: LazyListState,
  contentTopClearance: Dp,
  bottomClearance: Dp,
  onBack: () -> Unit,
  onPlayTracks: (List<YouTubeVideoItem>, Int, Boolean) -> Unit,
  onQueueTrackNext: (YouTubeVideoItem) -> Unit,
  onStartRadio: (YouTubeVideoItem) -> Unit = {},
  onOpenCollection: (YouTubeMusicCollection) -> Unit,
  onLoadMore: () -> Unit,
  onOpenTrackMenu: (YouTubeVideoItem) -> Unit,
) {
  val tracks = detail?.tracks.orEmpty()
  val related = detail?.relatedCollections.orEmpty()
  val screenWidthDp = LocalConfiguration.current.screenWidthDp
  val isCompactPhone = screenWidthDp < 600
  val isNarrowPhone = screenWidthDp < 420
  val horizontalPad = if (isCompactPhone) 12.dp else 16.dp
  val artSize = if (isNarrowPhone) 88.dp else 108.dp

  LazyColumn(
    state = listState,
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = horizontalPad,
        end = horizontalPad,
        top = contentTopClearance + 8.dp,
        bottom = bottomClearance,
      ),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item(key = "mcd_header") {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppTooltipIconButton(
            tooltipTitle = "Back",
            tooltipDescription = "Return to Music hub",
            onClick = onBack,
          ) {
            Icon(imageVector = Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
          }
          Text(
            text = if (collection.isArtist) "Artist" else if (collection.isAlbum) "Album" else "Playlist",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 12.dp else 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .size(artSize)
                .clip(if (collection.isArtist) CircleShape else RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
          ) {
            val cover = collection.thumbnailUrl.ifBlank { tracks.firstOrNull()?.thumbnailUrl.orEmpty() }
            if (cover.isNotBlank()) {
              RemoteImage(
                url = cover,
                contentDescription = collection.title,
                contentScale = ContentScale.Crop,
                maxDimensionPx = 384,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Icon(
                imageVector = Icons.RoundedFilled.Audiotrack,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
              )
            }
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = collection.title,
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (collection.subtitle.isNotBlank()) {
              Text(
                text = collection.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (tracks.isNotEmpty()) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onPlayTracks(tracks, 0, false) },
                  modifier = Modifier.heightIn(min = 36.dp),
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                  Icon(imageVector = Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Play", maxLines = 1)
                }
                OutlinedButton(
                  onClick = { onPlayTracks(tracks, 0, true) },
                  modifier = Modifier.heightIn(min = 36.dp),
                  contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                  Icon(imageVector = Icons.RoundedFilled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(4.dp))
                  Text("Shuffle", maxLines = 1)
                }
              }
            }
          }
        }
      }
    }

    if (isLoading && tracks.isEmpty()) {
      item(key = "mcd_loading") {
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 42.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
    }

    if (tracks.isNotEmpty()) {
      itemsIndexed(
        tracks,
        key = { idx, t -> "mcd_t_${idx}_${t.videoId}" },
        contentType = { _, _ -> "mcd_track" },
      ) { idx, track ->
        MusicTrackRow(
          track = track,
          isResolving = resolvingVideoId == track.videoId,
          isPlaying = activeVideoId == track.videoId,
          indexNumber = idx + 1,
          onClick = { onPlayTracks(tracks, idx, false) },
          onQueueNext = { onQueueTrackNext(track) },
          onStartRadio = { onStartRadio(track) },
          onMoreClick = { onOpenTrackMenu(track) },
        )
      }
    }

    if (related.isNotEmpty()) {
      item(key = "mcd_related_hdr", contentType = "mcd_header") {
        Text(
          text = "Albums & Releases",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(top = 8.dp),
        )
      }
      item(key = "mcd_related_row", contentType = "mcd_related_row") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          items(related, key = { it.browseId }, contentType = { "mcd_related_card" }) { rel ->
            MusicCollectionSquareCard(
              title = rel.title,
              subtitle = rel.subtitle,
              thumbnailUrl = rel.thumbnailUrl,
              isArtist = rel.isArtist,
              showPlayBadge = false,
              onClick = { onOpenCollection(rel) },
            )
          }
        }
      }
    }

    if (isLoadingMore || detail?.continuationToken != null) {
      item(key = "mcd_load_more") {
        ChannelLoadMoreFooter(
          isLoadingMore = isLoadingMore,
          label = "Load more songs",
          onLoadMore = onLoadMore,
        )
      }
    }
  }
}
