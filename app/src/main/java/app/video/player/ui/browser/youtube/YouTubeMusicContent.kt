/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.youtube

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.data.youtube.YouTubeMusicChip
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
import app.video.player.ui.utils.NavigationBackHandler as BackHandler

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
  val playbackQueue by PlaybackSession.queue.collectAsStateWithLifecycle()
  val activePlaybackItem = playbackState.currentItem
  val activeVideoId =
    remember(activePlaybackItem, playbackState.phase) {
      if (playbackState.phase == PlaybackPhase.STOPPING || playbackState.phase == PlaybackPhase.IDLE) {
        null
      } else {
        activePlaybackItem?.let(YouTubePlaybackResolver::extractVideoId)
      }
    }
  val isSessionPlaying = activeVideoId != null && !playbackState.paused
  val queueCount = playbackQueue.items.size
  val activeCollection = uiState.activeMusicCollection
  if (activeCollection != null) {
    BackHandler(enabled = true) { onCloseCollection() }
  }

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
            if (nearEnd && !uiState.isLoading && !uiState.isLoadingMore && home.continuationToken != null) {
              onLoadMoreHome()
            }
          }
        }

        val isCompactPhone = LocalConfiguration.current.screenWidthDp < 600
        val horizontalPad = if (isCompactPhone) 12.dp else 16.dp
        val likedSongs = home?.likedSongs.orEmpty()
        val shelves = home?.shelves.orEmpty()
        val allHomeTracks =
          remember(likedSongs, shelves) {
            buildList {
              shelves.forEach { shelf ->
                shelf.items.forEach { entry ->
                  if (entry is YouTubeMusicShelfItem.Track) add(entry.video)
                }
              }
              addAll(likedSongs)
            }.distinctBy { it.videoId }
          }
        val spotlightTrack =
          remember(activeVideoId, activePlaybackItem, allHomeTracks) {
            if (activeVideoId != null && activePlaybackItem != null) {
              YouTubePlaybackResolver.toYouTubeVideoItem(activePlaybackItem)
                ?: allHomeTracks.firstOrNull { it.videoId == activeVideoId }
                ?: allHomeTracks.firstOrNull()
            } else {
              allHomeTracks.firstOrNull()
            }
          }
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = horizontalPad,
              end = horizontalPad,
              top = contentTopClearance + 14.dp,
              bottom = bottomClearance,
            ),
          verticalArrangement = Arrangement.spacedBy(if (isCompactPhone) 16.dp else 20.dp),
        ) {
          uiState.statusBanner?.let { banner ->
            item(key = "music_status_banner", contentType = "music_status_banner") {
              YouTubeStatusBanner(banner = banner, onDismiss = onDismissBanner)
            }
          }

          val chips = home?.chips.orEmpty()
          val showInlineLoading = uiState.isLoading && home != null
          if (chips.isNotEmpty() || showInlineLoading) {
            item(key = "music_mood_chips", contentType = "music_mood_chips") {
              Column(modifier = Modifier.padding(vertical = 2.dp)) {
                if (chips.isNotEmpty()) {
                  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 34.dp) {
                    LazyRow(
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      items(chips, key = { it.params }, contentType = { "music_mood_chip" }) { chip ->
                        val selected = chip.params == uiState.selectedMusicChipParams
                        val chipGlyph = remember(chip.title) { musicMoodGlyph(chip.title) }
                        FilterChip(
                          selected = selected,
                          onClick = { onSelectChip(if (selected) null else chip) },
                          shape = CircleShape,
                          colors =
                            FilterChipDefaults.filterChipColors(
                              containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.58f),
                              labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                              selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                              selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                            ),
                          border =
                            FilterChipDefaults.filterChipBorder(
                              enabled = true,
                              selected = selected,
                              borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                              selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                              borderWidth = 0.75.dp,
                              selectedBorderWidth = 1.dp,
                            ),
                          label = {
                            Text(
                              text = if (chipGlyph.isNotEmpty()) "$chipGlyph ${chip.title}" else chip.title,
                              maxLines = 1,
                              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                          },
                        )
                      }
                    }
                  }
                }
                AnimatedVisibility(
                  visible = showInlineLoading,
                  enter = if (reduceMotion) EnterTransition.None else expandVertically(tween(200)) + fadeIn(tween(180)),
                  exit = if (reduceMotion) ExitTransition.None else shrinkVertically(tween(160)) + fadeOut(tween(140)),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = "Updating YouTube Music...",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                }
              }
            }
          }

          if (spotlightTrack != null || likedSongs.isNotEmpty() || dislikedCount > 0) {
            item(key = "music_hero_spotlight", contentType = "music_hero_spotlight") {
              MusicHeroSpotlightSection(
                spotlightTrack = spotlightTrack,
                isLiveActiveTrack = activeVideoId != null && spotlightTrack?.videoId == activeVideoId,
                isSessionPlaying = isSessionPlaying,
                likedCount = likedSongs.size,
                queueCount = queueCount,
                dislikedCount = dislikedCount,
                hasAllTracks = allHomeTracks.isNotEmpty(),
                onPlaySpotlightOrToggle = {
                  val target = spotlightTrack ?: return@MusicHeroSpotlightSection
                  if (activeVideoId != null && target.videoId == activeVideoId) {
                    PlaybackSession.setPropertyBoolean("pause", isSessionPlaying)
                  } else {
                    val idx = allHomeTracks.indexOfFirst { it.videoId == target.videoId }.coerceAtLeast(0)
                    onPlayTracks(allHomeTracks.ifEmpty { listOf(target) }, idx, false)
                  }
                },
                onShuffleAll = {
                  if (allHomeTracks.isNotEmpty()) {
                    onPlayTracks(allHomeTracks, 0, true)
                  }
                },
                onShuffleLiked = {
                  if (likedSongs.isNotEmpty()) {
                    onPlayTracks(likedSongs, 0, true)
                  } else {
                    onOpenLikedMusic()
                  }
                },
                onOpenLiked = onOpenLikedMusic,
                onOpenDisliked = onOpenDisliked,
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (onShuffleAll != null && tracks.size > 1) {
          OutlinedButton(
            onClick = onShuffleAll,
            modifier = Modifier.heightIn(min = 32.dp),
            shape = CircleShape,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Shuffle,
              contentDescription = "Shuffle $title",
              modifier = Modifier.size(15.dp),
            )
          }
        }
        OutlinedButton(
          onClick = onHeaderAction ?: onPlayAll,
          modifier = Modifier.heightIn(min = 32.dp),
          shape = CircleShape,
          border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        ) {
          if (onHeaderAction == null) {
            Icon(
              imageVector = Icons.RoundedFilled.PlayArrow,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
          }
          Text(actionLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
      }
    }

    if (tracks.size <= 4) {
      if (isWide && tracks.size > 1) {
        val rows = remember(tracks) { tracks.chunked(2) }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          rows.forEachIndexed { rIdx, pair ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              pair.forEachIndexed { cIdx, track ->
                val idx = rIdx * 2 + cIdx
                Box(modifier = Modifier.weight(1f)) {
                  MusicTrackRow(
                    track = track,
                    isResolving = resolvingVideoId == track.videoId,
                    isPlaying = activeVideoId == track.videoId,
                    compact = true,
                    onClick = { onTrackClick(idx) },
                    onQueueNext = onQueueNext?.let { handler -> { handler(track) } },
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
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          tracks.forEachIndexed { idx, track ->
            MusicTrackRow(
              track = track,
              isResolving = resolvingVideoId == track.videoId,
              isPlaying = activeVideoId == track.videoId,
              compact = true,
              onClick = { onTrackClick(idx) },
              onQueueNext = onQueueNext?.let { handler -> { handler(track) } },
              onMoreClick = { onTrackMoreClick(track) },
            )
          }
        }
      }
    } else {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(chunkedColumns, key = { colIdx, col -> "qp_${title}_${colIdx}_${col.firstOrNull()?.videoId}" }) { colIdx, colTracks ->
          Column(
            modifier = Modifier.width(columnWidth),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            colTracks.forEachIndexed { rowIdx, track ->
              val absoluteIndex = colIdx * 4 + rowIdx
              MusicTrackRow(
                track = track,
                isResolving = resolvingVideoId == track.videoId,
                isPlaying = activeVideoId == track.videoId,
                compact = true,
                onClick = { onTrackClick(absoluteIndex) },
                onQueueNext = onQueueNext?.let { handler -> { handler(track) } },
                onMoreClick = { onTrackMoreClick(track) },
              )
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
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column {
      if (strapline.isNotBlank()) {
        Text(
          text = strapline,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      itemsIndexed(items, key = { idx, item ->
        when (item) {
          is YouTubeMusicShelfItem.Track -> "mc_t_${idx}_${item.video.videoId}"
          is YouTubeMusicShelfItem.Collection -> "mc_c_${idx}_${item.collection.browseId}"
        }
      }) { _, item ->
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

@Composable
private fun MusicHeroSpotlightSection(
  spotlightTrack: YouTubeVideoItem?,
  isLiveActiveTrack: Boolean,
  isSessionPlaying: Boolean,
  likedCount: Int,
  queueCount: Int,
  dislikedCount: Int,
  hasAllTracks: Boolean,
  onPlaySpotlightOrToggle: () -> Unit,
  onShuffleAll: () -> Unit,
  onShuffleLiked: () -> Unit,
  onOpenLiked: () -> Unit,
  onOpenDisliked: () -> Unit,
) {
  val isWide = LocalConfiguration.current.screenWidthDp >= 600
  val heroCard: @Composable (Modifier) -> Unit = { mod ->
    val heroShape = RoundedCornerShape(22.dp)
    val glowBrush =
      Brush.radialGradient(
        colors =
          listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = if (isLiveActiveTrack) 0.28f else 0.20f),
            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.08f),
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.66f),
          ),
      )
    Box(
      modifier =
        mod
          .clip(heroShape)
          .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.60f))
          .background(glowBrush)
          .border(
            width = if (isLiveActiveTrack) 1.dp else 0.75.dp,
            color =
              if (isLiveActiveTrack) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
              } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
              },
            shape = heroShape,
          )
          .clickable(enabled = spotlightTrack != null, onClick = onPlaySpotlightOrToggle)
          .padding(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .size(if (isWide) 84.dp else 72.dp)
              .clip(RoundedCornerShape(16.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHighest),
          contentAlignment = Alignment.Center,
        ) {
          val thumbUrl = spotlightTrack?.thumbnailUrl.orEmpty()
          if (thumbUrl.isNotBlank()) {
            RemoteImage(
              url = thumbUrl,
              contentDescription = spotlightTrack?.title ?: "Spotlight",
              contentScale = ContentScale.Crop,
              maxDimensionPx = 280,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.RoundedFilled.Audiotrack,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(30.dp),
            )
          }
          if (isLiveActiveTrack) {
            Box(
              modifier =
                Modifier
                  .align(Alignment.BottomEnd)
                  .padding(5.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary)
                  .padding(4.dp),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Equalizer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(13.dp),
              )
            }
          }
        }

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(6.dp)
                  .clip(CircleShape)
                  .background(
                    if (isSessionPlaying) {
                      Color(0xFF4ADE80)
                    } else {
                      MaterialTheme.colorScheme.primary
                    },
                  ),
            )
            Text(
              text =
                when {
                  isSessionPlaying -> "NOW PLAYING • HI-RES AUDIO"
                  isLiveActiveTrack -> "PAUSED IN QUEUE • TAP TO RESUME"
                  else -> "FEATURED VIBE SPOTLIGHT"
                },
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Text(
            text = spotlightTrack?.title ?: "YouTube Music Hub",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              spotlightTrack?.channelName?.takeIf { it.isNotBlank() }
                ?: "Ad-free instant radio mixes & personalized shelves",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Button(
              onClick = onPlaySpotlightOrToggle,
              enabled = spotlightTrack != null,
              shape = CircleShape,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
              modifier = Modifier.heightIn(min = 34.dp),
            ) {
              Icon(
                imageVector =
                  if (isLiveActiveTrack && isSessionPlaying) {
                    Icons.RoundedFilled.Pause
                  } else {
                    Icons.RoundedFilled.PlayArrow
                  },
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                text =
                  when {
                    isLiveActiveTrack && isSessionPlaying -> "Pause"
                    isLiveActiveTrack -> "Resume"
                    else -> "Start Radio"
                  },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            }
            if (hasAllTracks) {
              OutlinedButton(
                onClick = onShuffleAll,
                shape = CircleShape,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.heightIn(min = 34.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Shuffle,
                  contentDescription = null,
                  modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                  text = "Shuffle",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }

  if (isWide) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      heroCard(Modifier.weight(1.55f))
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          MusicBentoActionTile(
            icon = Icons.RoundedFilled.Favorite,
            badgeText = if (likedCount > 0) "$likedCount" else "Mix",
            title = "Liked Mix",
            subtitle = if (likedCount > 0) "Shuffle favorites" else "Open Liked",
            accented = true,
            onClick = onShuffleLiked,
            modifier = Modifier.weight(1f),
          )
          MusicBentoActionTile(
            icon = Icons.RoundedFilled.QueueMusic,
            badgeText = queueCount.toString(),
            title = "Live Queue",
            subtitle = if (queueCount > 0) "Active tracks" else "Use + Next",
            accented = false,
            onClick = onOpenLiked,
            modifier = Modifier.weight(1f),
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          MusicBentoActionTile(
            icon = Icons.RoundedFilled.Shuffle,
            badgeText = "All",
            title = "Instant Mix",
            subtitle = "Shuffle all shelves",
            accented = false,
            onClick = onShuffleAll,
            modifier = Modifier.weight(1f),
          )
          MusicBentoActionTile(
            icon = Icons.RoundedFilled.ThumbDown,
            badgeText = dislikedCount.toString(),
            title = "Disliked",
            subtitle = "Review & restore",
            accented = false,
            onClick = onOpenDisliked,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  } else {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      heroCard(Modifier.fillMaxWidth())
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        MusicBentoActionTile(
          icon = Icons.RoundedFilled.Favorite,
          badgeText = if (likedCount > 0) "$likedCount" else "",
          title = "Liked Mix",
          subtitle = "Shuffle",
          accented = true,
          onClick = onShuffleLiked,
          modifier = Modifier.weight(1f),
        )
        MusicBentoActionTile(
          icon = Icons.RoundedFilled.QueueMusic,
          badgeText = queueCount.toString(),
          title = "Queue",
          subtitle = "Up next",
          accented = false,
          onClick = onOpenLiked,
          modifier = Modifier.weight(1f),
        )
        MusicBentoActionTile(
          icon = Icons.RoundedFilled.ThumbDown,
          badgeText = dislikedCount.toString(),
          title = "Disliked",
          subtitle = "Manage",
          accented = false,
          onClick = onOpenDisliked,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun MusicBentoActionTile(
  icon: app.video.player.ui.icons.AppIcon,
  badgeText: String,
  title: String,
  subtitle: String,
  accented: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tileShape = RoundedCornerShape(16.dp)
  Surface(
    onClick = onClick,
    modifier = modifier,
    shape = tileShape,
    color =
      if (accented) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.54f)
      },
    border =
      BorderStroke(
        width = 0.75.dp,
        color =
          if (accented) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
          } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
          },
      ),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint =
            if (accented) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          modifier = Modifier.size(16.dp),
        )
        if (badgeText.isNotBlank()) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color =
              if (accented) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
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
  val cardShape = RoundedCornerShape(16.dp)
  Surface(
    onClick = onClick,
    shape = cardShape,
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f),
    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
    modifier = Modifier.width(cardSize),
  ) {
    Column(
      modifier = Modifier.padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(cardSize - 16.dp)
            .clip(if (isArtist) CircleShape else RoundedCornerShape(12.dp))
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
                    0.45f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = 0.45f),
                  ),
                ),
          )
        }
        if (badgeLabel.isNotBlank() && !isArtist) {
          Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.56f),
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
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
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
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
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
  indexNumber: Int? = null,
  onClick: () -> Unit,
  onQueueNext: (() -> Unit)? = null,
  onMoreClick: () -> Unit,
) {
  val rowShape = RoundedCornerShape(14.dp)
  Surface(
    shape = rowShape,
    color =
      if (isPlaying) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.48f)
      },
    border =
      BorderStroke(
        width = if (isPlaying) 1.dp else 0.75.dp,
        color =
          if (isPlaying) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
          } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
          },
      ),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(rowShape)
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
            .clip(RoundedCornerShape(10.dp))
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
          color = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val meta =
          buildList {
            if (track.channelName.isNotBlank()) add(track.channelName)
            if (track.durationText.isNotBlank()) add(track.durationText)
            if (!compact && track.viewCountText.isNotBlank()) add(track.viewCountText)
          }.joinToString(" • ")
        if (meta.isNotBlank()) {
          Text(
            text = meta,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      if (onQueueNext != null) {
        IconButton(onClick = onQueueNext, modifier = Modifier.size(34.dp)) {
          Icon(
            imageVector = Icons.RoundedFilled.AddToQueue,
            contentDescription = "Play next",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(17.dp),
          )
        }
      }
      IconButton(onClick = onMoreClick, modifier = Modifier.size(34.dp)) {
        Icon(
          imageVector = Icons.RoundedFilled.MoreVert,
          contentDescription = "Track options",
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
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.55f),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(10.dp))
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
            .clip(if (collection.isArtist) CircleShape else RoundedCornerShape(8.dp))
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
      item(key = "ms_banner") {
        YouTubeStatusBanner(banner = banner, onDismiss = onDismissBanner)
      }
    }

    item(key = "ms_filters") {
      LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(YouTubeMusicSearchFilter.entries, key = { it.name }) { filter ->
          FilterChip(
            selected = uiState.musicSearchFilter == filter,
            onClick = { onSelectSearchFilter(filter) },
            label = { Text(filter.label) },
          )
        }
      }
    }

    if (uiState.isLoading) {
      item(key = "ms_loading") {
        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      return@LazyColumn
    }

    if (uiState.errorMessage != null && (searchData == null || (searchData.topResult == null && searchData.shelves.isEmpty()))) {
      item(key = "ms_error") {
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
      item(key = "ms_top_result_hdr") {
        Text(
          text = "Top result",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
      item(key = "ms_top_result") {
        when (top) {
          is YouTubeMusicShelfItem.Track -> {
            MusicTrackRow(
              track = top.video,
              isResolving = uiState.musicResolvingVideoId == top.video.videoId,
              isPlaying = activeVideoId == top.video.videoId,
              onClick = { onPlayTracks(listOf(top.video), 0, false) },
              onQueueNext = { onQueueTrackNext(top.video) },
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
      item(key = "ms_hdr_${shelf.id}") {
        val shelfTracks =
          remember(shelf.items) {
            shelf.items.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
          }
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
      val shelfTracks = shelf.items.mapNotNull { (it as? YouTubeMusicShelfItem.Track)?.video }
      itemsIndexed(shelf.items, key = { idx, item -> "ms_${shelf.id}_$idx" }) { _, item ->
        when (item) {
          is YouTubeMusicShelfItem.Track -> {
            val tIdx = shelfTracks.indexOfFirst { it.videoId == item.video.videoId }.coerceAtLeast(0)
            MusicTrackRow(
              track = item.video,
              isResolving = uiState.musicResolvingVideoId == item.video.videoId,
              isPlaying = activeVideoId == item.video.videoId,
              onClick = { onPlayTracks(shelfTracks, tIdx, false) },
              onQueueNext = { onQueueTrackNext(item.video) },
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
      item(key = "ms_load_more") {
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
          IconButton(onClick = onBack) {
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
      itemsIndexed(tracks, key = { idx, t -> "mcd_t_${idx}_${t.videoId}" }) { idx, track ->
        MusicTrackRow(
          track = track,
          isResolving = resolvingVideoId == track.videoId,
          isPlaying = activeVideoId == track.videoId,
          indexNumber = idx + 1,
          onClick = { onPlayTracks(tracks, idx, false) },
          onQueueNext = { onQueueTrackNext(track) },
          onMoreClick = { onOpenTrackMenu(track) },
        )
      }
    }

    if (related.isNotEmpty()) {
      item(key = "mcd_related_hdr") {
        Text(
          text = "Albums & Releases",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(top = 8.dp),
        )
      }
      item(key = "mcd_related_row") {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          items(related, key = { it.browseId }) { rel ->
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
