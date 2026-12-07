/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.youtube

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.video.player.R
import app.video.player.data.youtube.YouTubeBackgroundBehavior
import app.video.player.data.youtube.YouTubeChannelContentMode
import app.video.player.data.youtube.YouTubeCountries
import app.video.player.data.youtube.YouTubeFeedCategory
import app.video.player.data.youtube.YouTubeMusicFeedbackEntry
import app.video.player.data.youtube.YouTubePlaylist
import app.video.player.data.youtube.YouTubeTabConfig
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.data.youtube.YouTubeViewMode
import app.video.player.presentation.components.RemoteImage
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.browser.NavigationBarState
import app.video.player.ui.browser.components.BrowserTopBar
import app.video.player.ui.browser.components.BrowserTopBarActionButton
import app.video.player.ui.browser.components.ProvideBrowserTopBarBackdrop
import app.video.player.ui.browser.components.withoutTop
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.components.InlineSearchBar
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LocalKyantPlayerBackdrop
import app.video.player.ui.tv.TvRefreshContainer
import app.video.player.ui.tv.isTelevision
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YouTubeTabScreen(
  viewModel: YouTubeViewModel = viewModel(),
  modifier: Modifier = Modifier,
  onExitYouTube: (() -> Unit)? = null,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val config by viewModel.config.collectAsStateWithLifecycle()
  val watchHistory by viewModel.history.collectAsStateWithLifecycle()
  val savedVideos by viewModel.saved.collectAsStateWithLifecycle()
  val subscriptions by viewModel.subscriptions.collectAsStateWithLifecycle()
  val playlists by viewModel.playlists.collectAsStateWithLifecycle()
  val customPlaylists by viewModel.customPlaylists.collectAsStateWithLifecycle()
  val dislikedMusic by viewModel.dislikedMusic.collectAsStateWithLifecycle()
  val downloadedVideos by viewModel.youtubeDownloads.collectAsStateWithLifecycle()

  var isSearching by rememberSaveable { mutableStateOf(false) }
  var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
  var playlistPickerVideo by remember { mutableStateOf<YouTubeVideoItem?>(null) }
  val gridState = rememberLazyGridState()
  val listState = rememberLazyListState()
  val chipRowState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val reduceMotion = app.video.player.ui.theme.AppMotion.shouldReduceMotion()
  val categories = remember { YouTubeFeedCategory.entries }
  val categoryPagerState =
    rememberPagerState(
      initialPage = categories.indexOf(uiState.selectedCategory).coerceAtLeast(0),
      pageCount = { categories.size },
    )
  val searchFocusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current

  LaunchedEffect(categoryPagerState, uiState.activeSearchLabel) {
    if (uiState.activeSearchLabel.isNotBlank()) return@LaunchedEffect
    snapshotFlow { categoryPagerState.settledPage }
      .distinctUntilChanged()
      .collect { page ->
        val settledCategory = categories.getOrNull(page) ?: return@collect
        if (settledCategory != uiState.selectedCategory && categoryPagerState.currentPage == page) {
          isSearching = false
          viewModel.selectCategory(settledCategory)
        }
      }
  }

  LaunchedEffect(uiState.selectedCategory, uiState.activeSearchLabel) {
    val targetPage = categories.indexOf(uiState.selectedCategory).coerceAtLeast(0)
    runCatching { chipRowState.animateScrollToItem(targetPage) }
    if (uiState.activeSearchLabel.isBlank() && categoryPagerState.currentPage != targetPage) {
      runCatching { categoryPagerState.animateScrollToPage(targetPage) }
    }
  }

  val lastScrollUptimeMs = remember { longArrayOf(0L) }
  var isTopBarVisible by rememberSaveable { mutableStateOf(true) }
  var topBarHeightPx by remember { mutableIntStateOf(0) }
  val scrollDeltaThresholdPx = with(LocalDensity.current) { 20.dp.toPx() }
  val topBarScrollConnection =
    remember(scrollDeltaThresholdPx) {
      var accumulatedDelta = 0f
      object : NestedScrollConnection {
        override fun onPreScroll(
          available: Offset,
          source: NestedScrollSource,
        ): Offset {
          if (kotlin.math.abs(available.y) > 0.5f) {
            lastScrollUptimeMs[0] = android.os.SystemClock.uptimeMillis()
          }
          return Offset.Zero
        }

        override fun onPostScroll(
          consumed: Offset,
          available: Offset,
          source: NestedScrollSource,
        ): Offset {
          val dy = consumed.y
          if (kotlin.math.abs(dy) > 0.5f || kotlin.math.abs(available.y) > 0.5f) {
            lastScrollUptimeMs[0] = android.os.SystemClock.uptimeMillis()
          }
          when {
            dy < -1f -> {
              accumulatedDelta = if (accumulatedDelta < 0f) accumulatedDelta + dy else dy
              if (accumulatedDelta <= -scrollDeltaThresholdPx) {
                isTopBarVisible = false
                accumulatedDelta = 0f
              }
            }
            dy > 1f -> {
              accumulatedDelta = if (accumulatedDelta > 0f) accumulatedDelta + dy else dy
              if (accumulatedDelta >= scrollDeltaThresholdPx) {
                isTopBarVisible = true
                accumulatedDelta = 0f
              }
            }
          }
          return Offset.Zero
        }
      }
    }

  LaunchedEffect(isTopBarVisible, isSearching) {
    if (isTopBarVisible || isSearching) return@LaunchedEffect
    while (true) {
      val nowMs = android.os.SystemClock.uptimeMillis()
      val isScrollingNow =
        gridState.isScrollInProgress ||
          listState.isScrollInProgress ||
          categoryPagerState.isScrollInProgress
      if (isScrollingNow) {
        lastScrollUptimeMs[0] = nowMs
        delay(100L)
        continue
      }
      val elapsedMs = nowMs - lastScrollUptimeMs[0]
      val remainingMs = 500L - elapsedMs
      if (remainingMs <= 0L) {
        isTopBarVisible = true
        break
      }
      delay(remainingMs.coerceAtLeast(50L))
    }
  }

  LaunchedEffect(
    uiState.selectedCategory,
    uiState.selectedSubscriptionChannelId,
    uiState.activeSearchLabel,
    uiState.selectedPlaylistId,
    uiState.activeChannelPlaylist,
    isSearching,
  ) {
    isTopBarVisible = true
  }

  LaunchedEffect(uiState.selectedCategory, uiState.selectedSubscriptionChannelId, uiState.activeSearchLabel) {
    runCatching { gridState.scrollToItem(0) }
    runCatching { listState.scrollToItem(0) }
  }

  LaunchedEffect(
    config.viewMode,
    uiState.channelContinuationToken,
    uiState.channelPlaylistsContinuationToken,
    uiState.channelContentMode,
    uiState.selectedSubscriptionChannelId,
    uiState.isLoadingMore,
  ) {
    val activeToken =
      if (uiState.selectedSubscriptionChannelId != null &&
        uiState.channelContentMode == YouTubeChannelContentMode.PLAYLISTS
      ) {
        uiState.channelPlaylistsContinuationToken
      } else {
        uiState.channelContinuationToken
      }
    if (activeToken == null || uiState.isLoadingMore) return@LaunchedEffect
    snapshotFlow {
      when (config.viewMode) {
        YouTubeViewMode.GRID -> {
          val info = gridState.layoutInfo
          val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
          last to info.totalItemsCount
        }
        else -> {
          val info = listState.layoutInfo
          val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
          last to info.totalItemsCount
        }
      }
    }.collect { (lastVisible, total) ->
      if (total > 0 && lastVisible >= total - 6) {
        if (uiState.selectedSubscriptionChannelId != null &&
          uiState.channelContentMode == YouTubeChannelContentMode.PLAYLISTS
        ) {
          viewModel.loadMoreChannelPlaylists()
        } else {
          viewModel.loadMoreChannelVideos()
        }
      }
    }
  }

  val importLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.importSubscriptionsFromUri(uri)
    }

  val exportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) viewModel.exportSubscriptionsToUri(uri)
    }

  LaunchedEffect(isSearching) {
    if (isSearching) {
      runCatching { searchFocusRequester.requestFocus() }
    }
  }

  val handleYouTubeBack =
    isSearching ||
      uiState.activeSearchLabel.isNotBlank() ||
      uiState.activeMusicCollection != null ||
      uiState.activeChannelPlaylist != null ||
      uiState.selectedPlaylistId != null ||
      uiState.selectedSubscriptionChannelId != null ||
      uiState.selectedCategory != YouTubeFeedCategory.SUBSCRIPTIONS

  BackHandler(enabled = handleYouTubeBack) {
    when {
      uiState.activeMusicCollection != null -> {
        viewModel.closeMusicCollection()
      }
      isSearching || uiState.activeSearchLabel.isNotBlank() -> {
        isSearching = false
        viewModel.updateSearchQuery("")
        val returnCat =
          if (uiState.selectedCategory == YouTubeFeedCategory.MUSIC) {
            YouTubeFeedCategory.MUSIC
          } else {
            YouTubeFeedCategory.SUBSCRIPTIONS
          }
        viewModel.selectCategory(returnCat)
      }
      uiState.activeChannelPlaylist != null -> {
        viewModel.closeChannelPlaylist()
      }
      uiState.selectedPlaylistId != null -> {
        viewModel.closePlaylist()
      }
      uiState.selectedSubscriptionChannelId != null &&
        uiState.channelContentMode == YouTubeChannelContentMode.PLAYLISTS -> {
        viewModel.setChannelContentMode(YouTubeChannelContentMode.VIDEOS)
      }
      uiState.selectedSubscriptionChannelId != null -> {
        viewModel.selectSubscriptionChannelFilter(null)
      }
      uiState.selectedCategory != YouTubeFeedCategory.SUBSCRIPTIONS -> {
        viewModel.selectCategory(YouTubeFeedCategory.SUBSCRIPTIONS)
      }
    }
  }

  val viewModeIcon =
    when (config.viewMode) {
      YouTubeViewMode.CARD -> Icons.RoundedFilled.ViewAgenda
      YouTubeViewMode.GRID -> Icons.RoundedFilled.ViewModule
      YouTubeViewMode.LIST -> Icons.RoundedFilled.ViewList
    }
  val cycleViewMode = {
    val next =
      when (config.viewMode) {
        YouTubeViewMode.CARD -> YouTubeViewMode.GRID
        YouTubeViewMode.GRID -> YouTubeViewMode.LIST
        YouTubeViewMode.LIST -> YouTubeViewMode.CARD
      }
    viewModel.updateConfig { it.copy(viewMode = next) }
  }

  val bottomClearance = maxOf(LocalNavigationBarHeight.current, NavigationBarState.miniPlayerClearance) + 16.dp

  val topBarReveal by animateFloatAsState(
    targetValue = if (isTopBarVisible || isSearching) 1f else 0f,
    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
    label = "yt_top_bar_reveal",
  )

  ProvideBrowserTopBarBackdrop { topBarSourceModifier ->
    Scaffold(
      modifier = modifier.fillMaxSize(),
      containerColor = app.video.player.ui.theme.wallpaperAwareBackgroundColor(),
      topBar = {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .onSizeChanged { if (it.height > 0) topBarHeightPx = it.height }
              .graphicsLayer {
                translationY = if (topBarHeightPx > 0) -topBarHeightPx * (1f - topBarReveal) else 0f
                alpha = topBarReveal
              },
        ) {
          if (isSearching) {
            val isMusicSearch = uiState.selectedCategory == YouTubeFeedCategory.MUSIC
            val searchPlaceholder =
              if (isMusicSearch) "Search YouTube Music" else stringResource(R.string.youtube_search_hint)
            Column(modifier = Modifier.fillMaxWidth()) {
              InlineSearchBar(
                query = uiState.searchQuery,
                onQueryChange = viewModel::updateSearchQuery,
                onSearch = { submitted ->
                  keyboardController?.hide()
                  viewModel.search(submitted)
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                inputFieldModifier = Modifier.focusRequester(searchFocusRequester),
                placeholder = { Text(searchPlaceholder) },
                leadingIcon = {
                  Icon(
                    imageVector = Icons.RoundedFilled.Search,
                    contentDescription = searchPlaceholder,
                  )
                },
                trailingIcon = {
                  IconButton(
                    onClick = {
                      keyboardController?.hide()
                      isSearching = false
                      viewModel.updateSearchQuery("")
                      if (uiState.activeSearchLabel.isNotBlank()) {
                        viewModel.selectCategory(
                          if (isMusicSearch) YouTubeFeedCategory.MUSIC else YouTubeFeedCategory.SUBSCRIPTIONS,
                        )
                      }
                    },
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Close,
                      contentDescription = stringResource(R.string.generic_cancel),
                    )
                  }
                },
                shape = RoundedCornerShape(28.dp),
                tonalElevation = 6.dp,
              )
              AnimatedVisibility(
                visible = uiState.searchSuggestions.isNotEmpty() && uiState.searchQuery.isNotBlank(),
                enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(140)) + expandVertically(tween(180)),
                exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(110)) + shrinkVertically(tween(140)),
              ) {
                YouTubeSearchSuggestionsList(
                  suggestions = uiState.searchSuggestions,
                  onSuggestionClick = { suggestion ->
                    keyboardController?.hide()
                    viewModel.search(suggestion)
                  },
                  onSuggestionFill = viewModel::updateSearchQuery,
                )
              }
            }
          } else {
            BrowserTopBar(
              title = stringResource(R.string.ui_youtube),
              isInSelectionMode = false,
              selectedCount = 0,
              totalCount = uiState.videos.size,
              onBackClick = onExitYouTube.takeIf { config.backButtonExitMode },
              onCancelSelection = {},
              onSearchClick = { isSearching = true },
              postSearchActions = {
                if (uiState.selectedCategory != YouTubeFeedCategory.MUSIC) {
                  BrowserTopBarActionButton(
                    icon = viewModeIcon,
                    contentDescription = "Layout: ${config.viewMode.title}",
                    onClick = cycleViewMode,
                  )
                }
              },
              onSettingsClick = viewModel::openSettingsSheet,
              subCategoryContent = {
                val chipColors =
                  FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                LazyRow(
                  state = chipRowState,
                  modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                  contentPadding = PaddingValues(horizontal = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600) 12.dp else 16.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  items(
                    count = categories.size,
                    key = { idx -> categories[idx].name },
                    contentType = { "youtube_category_chip" },
                  ) { idx ->
                    val category = categories[idx]
                    val selected = uiState.activeSearchLabel.isBlank() && uiState.selectedCategory == category
                    val label =
                      when (category) {
                        YouTubeFeedCategory.SUBSCRIPTIONS ->
                          if (subscriptions.isNotEmpty()) "${category.title} (${subscriptions.size})" else category.title
                        YouTubeFeedCategory.MUSIC -> category.title
                        YouTubeFeedCategory.PLAYLIST ->
                          if (playlists.isNotEmpty()) "${category.title} (${playlists.size})" else category.title
                        YouTubeFeedCategory.SAVED ->
                          if (savedVideos.isNotEmpty()) "${category.title} (${savedVideos.size})" else category.title
                        YouTubeFeedCategory.DISLIKED ->
                          if (dislikedMusic.isNotEmpty()) "${category.title} (${dislikedMusic.size})" else category.title
                        YouTubeFeedCategory.HISTORY ->
                          if (watchHistory.isNotEmpty()) "${category.title} (${watchHistory.size})" else category.title
                        YouTubeFeedCategory.DOWNLOAD ->
                          if (downloadedVideos.isNotEmpty()) "${category.title} (${downloadedVideos.size})" else category.title
                      }
                    val icon =
                      when (category) {
                        YouTubeFeedCategory.SUBSCRIPTIONS -> Icons.RoundedFilled.Subscriptions
                        YouTubeFeedCategory.MUSIC -> Icons.RoundedFilled.Audiotrack
                        YouTubeFeedCategory.PLAYLIST -> Icons.RoundedFilled.PlaylistPlay
                        YouTubeFeedCategory.SAVED -> Icons.RoundedFilled.Bookmark
                        YouTubeFeedCategory.DISLIKED -> Icons.RoundedFilled.ThumbDown
                        YouTubeFeedCategory.HISTORY -> Icons.RoundedFilled.History
                        YouTubeFeedCategory.DOWNLOAD -> Icons.RoundedFilled.Download
                      }
                    FilterChip(
                      selected = selected,
                      onClick = {
                        isSearching = false
                        viewModel.selectCategory(category)
                        coroutineScope.launch { categoryPagerState.animateScrollToPage(idx) }
                      },
                      label = { Text(label) },
                      leadingIcon = {
                        Icon(
                          imageVector = icon,
                          contentDescription = null,
                          modifier = Modifier.size(16.dp),
                        )
                      },
                      colors = chipColors,
                    )
                  }
                }
              },
            )
          }
        }
      },
    ) { padding ->
      val contentTopClearance = padding.calculateTopPadding()
      val bodyPadding = padding.withoutTop()

      val isPullRefreshing =
        uiState.isLoading &&
          (uiState.videos.isNotEmpty() || uiState.channelPlaylists.isNotEmpty() || uiState.musicHome != null)
      val pullRefreshState = rememberPullToRefreshState()
      val isChannelPlaylistsMode =
        uiState.activeSearchLabel.isBlank() &&
          uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS &&
          uiState.selectedSubscriptionChannelId != null &&
          uiState.channelContentMode == YouTubeChannelContentMode.PLAYLISTS
      val feedBody: @Composable () -> Unit = {
        when {
          uiState.selectedCategory == YouTubeFeedCategory.MUSIC -> {
            YouTubeMusicHubContent(
              uiState = uiState,
              listState = listState,
              contentTopClearance = contentTopClearance,
              bottomClearance = bottomClearance,
              dislikedCount = dislikedMusic.size,
              onDismissBanner = viewModel::dismissStatusBanner,
              onSelectChip = viewModel::selectMusicChip,
              onSelectSearchFilter = viewModel::selectMusicSearchFilter,
              onPlayTracks = { tracks, startIndex, shuffle ->
                viewModel.playMusicTracks(tracks = tracks, startIndex = startIndex, shuffle = shuffle)
              },
              onQueueTrackNext = viewModel::enqueueMusicTrackNext,
              onOpenCollection = viewModel::openMusicCollection,
              onOpenLikedMusic = viewModel::openLikedMusicCollection,
              onOpenDisliked = {
                viewModel.selectCategory(YouTubeFeedCategory.DISLIKED)
                val dislikedIdx = categories.indexOf(YouTubeFeedCategory.DISLIKED)
                if (dislikedIdx >= 0) {
                  coroutineScope.launch { categoryPagerState.animateScrollToPage(dislikedIdx) }
                }
              },
              onCloseCollection = viewModel::closeMusicCollection,
              onLoadMoreHome = viewModel::loadMoreMusicHome,
              onLoadMoreSearch = viewModel::loadMoreMusicSearch,
              onLoadMoreCollectionTracks = viewModel::loadMoreMusicCollectionTracks,
              onOpenTrackMenu = viewModel::openVideoSheet,
              onRefresh = viewModel::refreshCurrent,
            )
          }
          isChannelPlaylistsMode -> {
            AnimatedContent(
              targetState = uiState.activeChannelPlaylist,
              contentKey = { it?.playlistId ?: "channel_playlists_grid" },
              transitionSpec = { youtubeDetailSlideTransition(isForward = targetState != null, reduceMotion = reduceMotion) },
              label = "channelPlaylistDetailTransition",
            ) { activeChannelPlaylist ->
              if (activeChannelPlaylist != null) {
                YouTubePlaylistDetailContent(
                  playlist = activeChannelPlaylist,
                  savedVideos = savedVideos,
                  watchProgress = uiState.watchProgress,
                  channelAvatars = uiState.channelAvatars,
                  isLoading = uiState.isLoadingPlaylist,
                  topClearance = contentTopClearance,
                  bottomClearance = bottomClearance,
                  onBack = viewModel::closeChannelPlaylist,
                  onPlayAll = { startIndex -> viewModel.playPlaylist(activeChannelPlaylist, startIndex) },
                  onRefresh = { viewModel.openChannelPlaylist(activeChannelPlaylist) },
                  onMoreVideo = viewModel::openVideoSheet,
                  onToggleSave = viewModel::toggleSaved,
                  onRemoveVideo = {},
                  onDeletePlaylist = {},
                )
              } else {
              val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
              val horizontalPad = if (isTablet) 14.dp else 12.dp
              if (config.viewMode == YouTubeViewMode.GRID) {
                LazyVerticalGrid(
                  state = gridState,
                  columns = GridCells.Adaptive(minSize = if (isTablet) 245.dp else 160.dp),
                  modifier = Modifier.fillMaxSize(),
                  contentPadding =
                    PaddingValues(
                      start = horizontalPad,
                      end = horizontalPad,
                      top = contentTopClearance + 8.dp,
                      bottom = bottomClearance,
                    ),
                  horizontalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 10.dp),
                  verticalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 10.dp),
                ) {
                  item(span = { GridItemSpan(maxLineSpan) }, key = "feed_header") {
                    FeedHeaderPreamble(
                      banner = uiState.statusBanner,
                      isSubscriptionsTab = true,
                      subscriptions = subscriptions,
                      channelAvatars = uiState.channelAvatars,
                      selectedSubscriptionChannelId = uiState.selectedSubscriptionChannelId,
                      channelContentMode = uiState.channelContentMode,
                      activeSearchLabel = uiState.activeSearchLabel,
                      selectedCategory = uiState.selectedCategory,
                      config = config,
                      onDismissBanner = viewModel::dismissStatusBanner,
                      onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                      onSelectChannelContentMode = viewModel::setChannelContentMode,
                      onRemoveChannel = viewModel::removeSubscription,
                      onOpenSettings = viewModel::openSettingsSheet,
                    )
                  }
                  when {
                    uiState.isLoading && uiState.channelPlaylists.isEmpty() -> {
                      item(span = { GridItemSpan(maxLineSpan) }, key = "channel_pl_loading") {
                        Box(
                          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                          contentAlignment = Alignment.Center,
                        ) {
                          CircularProgressIndicator()
                        }
                      }
                    }
                    uiState.errorMessage != null && uiState.channelPlaylists.isEmpty() -> {
                      item(span = { GridItemSpan(maxLineSpan) }, key = "channel_pl_error") {
                        Column(
                          modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp),
                          horizontalAlignment = Alignment.CenterHorizontally,
                          verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                          Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                          Button(onClick = viewModel::refreshCurrent) {
                            Text(stringResource(R.string.youtube_retry))
                          }
                        }
                      }
                    }
                    else -> {
                      gridItems(
                        uiState.channelPlaylists,
                        key = { "ch_pl_${it.playlistId}" },
                        contentType = { "yt_channel_pl_grid" },
                      ) { playlist ->
                        MeeTubePlaylistGridCard(
                          playlist = playlist,
                          onClick = { viewModel.openChannelPlaylist(playlist) },
                        )
                      }
                      if (uiState.isLoadingMore || uiState.channelPlaylistsContinuationToken != null) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "channel_pl_more") {
                          ChannelLoadMoreFooter(
                            isLoadingMore = uiState.isLoadingMore,
                            label = "Load more playlists",
                            onLoadMore = viewModel::loadMoreChannelPlaylists,
                          )
                        }
                      }
                    }
                  }
                }
              } else {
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
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  item(key = "feed_header") {
                    FeedHeaderPreamble(
                      banner = uiState.statusBanner,
                      isSubscriptionsTab = true,
                      subscriptions = subscriptions,
                      channelAvatars = uiState.channelAvatars,
                      selectedSubscriptionChannelId = uiState.selectedSubscriptionChannelId,
                      channelContentMode = uiState.channelContentMode,
                      activeSearchLabel = uiState.activeSearchLabel,
                      selectedCategory = uiState.selectedCategory,
                      config = config,
                      onDismissBanner = viewModel::dismissStatusBanner,
                      onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                      onSelectChannelContentMode = viewModel::setChannelContentMode,
                      onRemoveChannel = viewModel::removeSubscription,
                      onOpenSettings = viewModel::openSettingsSheet,
                    )
                  }
                  when {
                    uiState.isLoading && uiState.channelPlaylists.isEmpty() -> {
                      item(key = "channel_pl_loading") {
                        Box(
                          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                          contentAlignment = Alignment.Center,
                        ) {
                          CircularProgressIndicator()
                        }
                      }
                    }
                    uiState.errorMessage != null && uiState.channelPlaylists.isEmpty() -> {
                      item(key = "channel_pl_error") {
                        Column(
                          modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp),
                          horizontalAlignment = Alignment.CenterHorizontally,
                          verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                          Text(
                            text = uiState.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                          Button(onClick = viewModel::refreshCurrent) {
                            Text(stringResource(R.string.youtube_retry))
                          }
                        }
                      }
                    }
                    else -> {
                      items(
                        uiState.channelPlaylists,
                        key = { "ch_pl_${it.playlistId}" },
                        contentType = { "yt_channel_pl_row" },
                      ) { playlist ->
                        YouTubePlaylistRowCard(
                          playlist = playlist,
                          onOpen = { viewModel.openChannelPlaylist(playlist) },
                          onDelete = null,
                        )
                      }
                      if (uiState.isLoadingMore || uiState.channelPlaylistsContinuationToken != null) {
                        item(key = "channel_pl_more") {
                          ChannelLoadMoreFooter(
                            isLoadingMore = uiState.isLoadingMore,
                            label = "Load more playlists",
                            onLoadMore = viewModel::loadMoreChannelPlaylists,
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
          uiState.isLoading && uiState.videos.isEmpty() -> {
            Box(
              modifier = Modifier.fillMaxSize().padding(top = contentTopClearance, bottom = bottomClearance),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS &&
            subscriptions.isEmpty() -> {
            Column(
              modifier = Modifier.fillMaxSize().padding(top = contentTopClearance + 16.dp, bottom = bottomClearance),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              uiState.statusBanner?.let { banner ->
                YouTubeStatusBanner(banner = banner, onDismiss = viewModel::dismissStatusBanner)
              }
              Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Subscriptions,
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                  Text(
                    text = stringResource(R.string.youtube_no_subs_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = stringResource(R.string.youtube_no_subs_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }) {
                    Icon(imageVector = Icons.RoundedFilled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.youtube_import_subs))
                  }
                }
              }
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.SAVED &&
            uiState.videos.isEmpty() -> {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(top = contentTopClearance, start = 24.dp, end = 24.dp, bottom = bottomClearance),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Bookmark,
                  contentDescription = null,
                  modifier = Modifier.size(48.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "No saved videos yet",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Tap the bookmark icon on any video to save it here.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.HISTORY &&
            uiState.videos.isEmpty() -> {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(top = contentTopClearance, start = 24.dp, end = 24.dp, bottom = bottomClearance),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.History,
                  contentDescription = null,
                  modifier = Modifier.size(48.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "No watch history yet",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Videos you play in the YouTube tab will appear here.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.DISLIKED -> {
            YouTubeDislikedContent(
              entries = dislikedMusic,
              statusBanner = uiState.statusBanner,
              config = config,
              listState = listState,
              topClearance = contentTopClearance,
              bottomClearance = bottomClearance,
              onDismissBanner = viewModel::dismissStatusBanner,
              onOpenSettings = viewModel::openSettingsSheet,
              onPlayTrack = viewModel::playDislikedMusicTrack,
              onLikeTrack = viewModel::likeDislikedMusicTrack,
              onRestoreTrack = viewModel::restoreDislikedMusicTrack,
              onRestoreAll = viewModel::clearAllDislikedMusic,
            )
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.PLAYLIST -> {
            val activePlaylist =
              uiState.selectedPlaylistId?.let { pid -> playlists.firstOrNull { it.playlistId == pid } }
            AnimatedContent(
              targetState = activePlaylist,
              contentKey = { it?.playlistId ?: "playlists_overview" },
              transitionSpec = { youtubeDetailSlideTransition(isForward = targetState != null, reduceMotion = reduceMotion) },
              label = "playlistDetailTransition",
            ) { currentPlaylist ->
              if (currentPlaylist != null) {
                YouTubePlaylistDetailContent(
                  playlist = currentPlaylist,
                  savedVideos = savedVideos,
                  watchProgress = uiState.watchProgress,
                  channelAvatars = uiState.channelAvatars,
                  isLoading = uiState.isLoadingPlaylist,
                  topClearance = contentTopClearance,
                  bottomClearance = bottomClearance,
                  onBack = viewModel::closePlaylist,
                  onPlayAll = { startIndex -> viewModel.playPlaylist(currentPlaylist, startIndex) },
                  onRefresh = { viewModel.openPlaylist(currentPlaylist) },
                  onMoreVideo = viewModel::openVideoSheet,
                  onToggleSave = viewModel::toggleSaved,
                  onRemoveVideo = { video ->
                    viewModel.toggleVideoInCustomPlaylist(currentPlaylist.playlistId, video)
                  },
                  onDeletePlaylist = { viewModel.deleteCustomPlaylist(currentPlaylist.playlistId) },
                )
              } else {
                YouTubePlaylistsOverviewContent(
                  playlists = playlists,
                  hasYouTubeSession = uiState.hasYouTubeSession,
                  isSyncing = uiState.isLoadingPlaylist,
                  statusBanner = uiState.statusBanner,
                  config = config,
                  topClearance = contentTopClearance,
                  bottomClearance = bottomClearance,
                  onDismissBanner = viewModel::dismissStatusBanner,
                  onOpenSettings = viewModel::openSettingsSheet,
                  onCreatePlaylist = { showCreatePlaylistDialog = true },
                  onSyncAccountPlaylists = {
                    if (uiState.hasYouTubeSession) {
                      viewModel.syncAccountPlaylists(silent = false)
                    } else {
                      viewModel.openVerificationDialog(null)
                    }
                  },
                  onOpenPlaylist = viewModel::openPlaylist,
                  onDeletePlaylist = { pid -> viewModel.deleteCustomPlaylist(pid) },
                )
              }
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.DOWNLOAD &&
            downloadedVideos.isEmpty() -> {
            Box(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(top = contentTopClearance, start = 24.dp, end = 24.dp, bottom = bottomClearance),
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Download,
                  contentDescription = null,
                  modifier = Modifier.size(48.dp),
                  tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                  text = "No downloads yet",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text = "Tap Download on any YouTube video to save it in Download/HorizonPlayer/YouTube.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.DOWNLOAD -> {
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
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              item(key = "feed_header") {
                FeedHeaderPreamble(
                  banner = uiState.statusBanner,
                  isSubscriptionsTab = false,
                  subscriptions = subscriptions,
                  channelAvatars = uiState.channelAvatars,
                  selectedSubscriptionChannelId = null,
                  activeSearchLabel = "",
                  selectedCategory = uiState.selectedCategory,
                  config = config,
                  onDismissBanner = viewModel::dismissStatusBanner,
                  onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                  onRemoveChannel = viewModel::removeSubscription,
                  onOpenSettings = viewModel::openSettingsSheet,
                )
              }
              items(downloadedVideos, key = { "yt_dl_${it.id}" }, contentType = { "yt_dl_row" }) { item ->
                MeeTubeDownloadRow(
                  download = item,
                  onPlay = { viewModel.playDownloadedVideo(item) },
                  onDelete = { viewModel.deleteDownloadedVideo(item) },
                )
              }
            }
          }
          uiState.errorMessage != null && uiState.videos.isEmpty() -> {
            val isChannelFeed =
              uiState.activeSearchLabel.isBlank() &&
                uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS &&
                uiState.selectedSubscriptionChannelId != null
            Column(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(top = contentTopClearance + 8.dp, start = 14.dp, end = 14.dp, bottom = bottomClearance),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              if (isChannelFeed) {
                FeedHeaderPreamble(
                  banner = uiState.statusBanner,
                  isSubscriptionsTab = true,
                  subscriptions = subscriptions,
                  channelAvatars = uiState.channelAvatars,
                  selectedSubscriptionChannelId = uiState.selectedSubscriptionChannelId,
                  channelContentMode = uiState.channelContentMode,
                  activeSearchLabel = uiState.activeSearchLabel,
                  selectedCategory = uiState.selectedCategory,
                  config = config,
                  onDismissBanner = viewModel::dismissStatusBanner,
                  onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                  onSelectChannelContentMode = viewModel::setChannelContentMode,
                  onRemoveChannel = viewModel::removeSubscription,
                  onOpenSettings = viewModel::openSettingsSheet,
                )
              }
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 10.dp),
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
                  Button(onClick = viewModel::refreshCurrent) {
                    Text(stringResource(R.string.youtube_retry))
                  }
                }
              }
            }
          }
          else -> {
            val isSubscriptionsTab =
              uiState.activeSearchLabel.isBlank() && uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS
            val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
            val horizontalPad = if (isTablet) 14.dp else 12.dp
            val savedVideoIds =
              remember(savedVideos) {
                savedVideos.mapTo(HashSet(savedVideos.size.coerceAtLeast(1))) { it.videoId }
              }
            var selectedFeedFilter by rememberSaveable { mutableStateOf(YouTubeSubscriptionFeedFilter.ALL) }
            LaunchedEffect(uiState.selectedCategory, uiState.selectedSubscriptionChannelId, uiState.activeSearchLabel) {
              selectedFeedFilter = YouTubeSubscriptionFeedFilter.ALL
            }
            val displayedVideos =
              remember(uiState.videos, selectedFeedFilter, isSubscriptionsTab, uiState.watchProgress, savedVideoIds) {
                if (!isSubscriptionsTab) {
                  uiState.videos
                } else {
                  when (selectedFeedFilter) {
                    YouTubeSubscriptionFeedFilter.ALL -> uiState.videos
                    YouTubeSubscriptionFeedFilter.TODAY ->
                      uiState.videos.filter { video ->
                        video.isLive || isUploadedWithinDay(video.uploadedText)
                      }
                    YouTubeSubscriptionFeedFilter.CONTINUE ->
                      uiState.videos.filter { video ->
                        val p = uiState.watchProgress[video.videoId]
                        p != null && !p.isWatched && p.positionSeconds > 5
                      }
                    YouTubeSubscriptionFeedFilter.SAVED ->
                      uiState.videos.filter { it.videoId in savedVideoIds }
                    YouTubeSubscriptionFeedFilter.LIVE ->
                      uiState.videos.filter { it.isLive }
                  }
                }
              }
            val featuredHeroVideo =
              remember(isSubscriptionsTab, selectedFeedFilter, displayedVideos, uiState.watchProgress) {
                if (!isSubscriptionsTab || selectedFeedFilter != YouTubeSubscriptionFeedFilter.ALL || displayedVideos.isEmpty()) {
                  null
                } else {
                  displayedVideos.firstOrNull { v ->
                    val p = uiState.watchProgress[v.videoId]
                    p != null && !p.isWatched && p.positionSeconds > 5
                  } ?: displayedVideos.firstOrNull()
                }
              }
            val renderFeedHeader: @Composable () -> Unit = {
              FeedHeaderPreamble(
                banner = uiState.statusBanner,
                isSubscriptionsTab = isSubscriptionsTab,
                subscriptions = subscriptions,
                channelAvatars = uiState.channelAvatars,
                selectedSubscriptionChannelId = uiState.selectedSubscriptionChannelId,
                channelContentMode = uiState.channelContentMode,
                activeSearchLabel = uiState.activeSearchLabel,
                selectedCategory = uiState.selectedCategory,
                config = config,
                selectedFeedFilter = selectedFeedFilter,
                showFeedFilters = isSubscriptionsTab && uiState.videos.isNotEmpty(),
                featuredVideo = featuredHeroVideo,
                featuredVideoSaved = featuredHeroVideo?.videoId in savedVideoIds,
                featuredVideoProgress = featuredHeroVideo?.let { uiState.watchProgress[it.videoId] },
                onSelectFeedFilter = { selectedFeedFilter = it },
                onWatchFeatured = { featuredHeroVideo?.let(viewModel::onVideoCardClick) },
                onDownloadFeatured = { featuredHeroVideo?.let(viewModel::quickDownloadVideo) },
                onAudioFeatured = { featuredHeroVideo?.let(viewModel::quickPlayAudioMode) },
                onToggleSaveFeatured = { featuredHeroVideo?.let(viewModel::toggleSaved) },
                onDismissBanner = viewModel::dismissStatusBanner,
                onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                onSelectChannelContentMode = viewModel::setChannelContentMode,
                onRemoveChannel = viewModel::removeSubscription,
                onOpenSettings = viewModel::openSettingsSheet,
              )
            }

            when (config.viewMode) {
              YouTubeViewMode.GRID -> {
                LazyVerticalGrid(
                  state = gridState,
                  columns = if (isTablet) GridCells.Adaptive(minSize = 245.dp) else GridCells.Fixed(2),
                  modifier = Modifier.fillMaxSize(),
                  contentPadding =
                    PaddingValues(
                      start = horizontalPad,
                      end = horizontalPad,
                      top = contentTopClearance + 8.dp,
                      bottom = bottomClearance,
                    ),
                  horizontalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 10.dp),
                  verticalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 10.dp),
                ) {
                  item(span = { GridItemSpan(maxLineSpan) }, key = "feed_header") {
                    renderFeedHeader()
                  }
                  gridItems(displayedVideos, key = { it.videoId }, contentType = { "yt_grid_card" }) { video ->
                    val isSaved = video.videoId in savedVideoIds
                    MeeTubeVideoCard(
                      video = video,
                      isSaved = isSaved,
                      compact = true,
                      channelAvatarUrl = uiState.channelAvatars[video.channelId],
                      watchProgress = uiState.watchProgress[video.videoId],
                      onClick = { viewModel.onVideoCardClick(video) },
                      onMoreClick = { viewModel.openVideoSheet(video) },
                      onToggleSave = { viewModel.toggleSaved(video) },
                      onDownloadClick = { viewModel.quickDownloadVideo(video) },
                      onAudioClick = { viewModel.quickPlayAudioMode(video) },
                    )
                  }
                  if (uiState.isLoadingMore || uiState.channelContinuationToken != null) {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "load_more_footer") {
                      ChannelLoadMoreFooter(
                        isLoadingMore = uiState.isLoadingMore,
                        onLoadMore = viewModel::loadMoreChannelVideos,
                      )
                    }
                  }
                }
              }

              YouTubeViewMode.LIST -> {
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
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  item(key = "feed_header") {
                    renderFeedHeader()
                  }
                  items(displayedVideos, key = { it.videoId }, contentType = { "yt_list_row" }) { video ->
                    val isSaved = video.videoId in savedVideoIds
                    MeeTubeVideoListRow(
                      video = video,
                      isSaved = isSaved,
                      channelAvatarUrl = uiState.channelAvatars[video.channelId],
                      watchProgress = uiState.watchProgress[video.videoId],
                      onClick = { viewModel.onVideoCardClick(video) },
                      onMoreClick = { viewModel.openVideoSheet(video) },
                      onToggleSave = { viewModel.toggleSaved(video) },
                      onDownloadClick = { viewModel.quickDownloadVideo(video) },
                    )
                  }
                  if (uiState.isLoadingMore || uiState.channelContinuationToken != null) {
                    item(key = "load_more_footer") {
                      ChannelLoadMoreFooter(
                        isLoadingMore = uiState.isLoadingMore,
                        onLoadMore = viewModel::loadMoreChannelVideos,
                      )
                    }
                  }
                }
              }

              YouTubeViewMode.CARD -> {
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
                  verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                  item(key = "feed_header") {
                    renderFeedHeader()
                  }
                  items(displayedVideos, key = { it.videoId }, contentType = { "yt_list_row" }) { video ->
                    val isSaved = video.videoId in savedVideoIds
                    MeeTubeVideoCard(
                      video = video,
                      isSaved = isSaved,
                      compact = false,
                      channelAvatarUrl = uiState.channelAvatars[video.channelId],
                      watchProgress = uiState.watchProgress[video.videoId],
                      onClick = { viewModel.onVideoCardClick(video) },
                      onMoreClick = { viewModel.openVideoSheet(video) },
                      onToggleSave = { viewModel.toggleSaved(video) },
                      onDownloadClick = { viewModel.quickDownloadVideo(video) },
                      onAudioClick = { viewModel.quickPlayAudioMode(video) },
                    )
                  }
                  if (uiState.isLoadingMore || uiState.channelContinuationToken != null) {
                    item(key = "load_more_footer") {
                      ChannelLoadMoreFooter(
                        isLoadingMore = uiState.isLoadingMore,
                        onLoadMore = viewModel::loadMoreChannelVideos,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
      val pagerOrSearchBody: @Composable () -> Unit = {
        Crossfade(
          targetState = uiState.activeSearchLabel.isNotBlank(),
          animationSpec = tween(if (reduceMotion) 0 else 200),
          label = "youtubeSearchPagerCrossfade",
        ) { isSearchMode ->
          if (isSearchMode) {
            feedBody()
          } else {
            HorizontalPager(
              state = categoryPagerState,
              beyondViewportPageCount = 0,
              modifier = Modifier.fillMaxSize(),
            ) { pageIndex ->
              val pageCategory = categories[pageIndex]
              Crossfade(
                targetState = pageCategory == uiState.selectedCategory,
                animationSpec = tween(if (reduceMotion) 0 else 180),
                label = "youtubeCategoryPageCrossfade",
              ) { isActivePage ->
                if (isActivePage) {
                  feedBody()
                } else {
                  Box(
                    modifier = Modifier.fillMaxSize().padding(top = contentTopClearance, bottom = bottomClearance),
                    contentAlignment = Alignment.Center,
                  ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                  }
                }
              }
            }
          }
        }
      }
      if (isTelevision()) {
        TvRefreshContainer(
          isRefreshing = isPullRefreshing,
          onRefresh = viewModel::refreshCurrent,
          modifier = Modifier.fillMaxSize().padding(bodyPadding).nestedScroll(topBarScrollConnection).then(topBarSourceModifier),
        ) {
          pagerOrSearchBody()
        }
      } else {
        PullToRefreshBox(
          isRefreshing = isPullRefreshing,
          onRefresh = viewModel::refreshCurrent,
          state = pullRefreshState,
          modifier = Modifier.fillMaxSize().padding(bodyPadding).nestedScroll(topBarScrollConnection).then(topBarSourceModifier),
          indicator = {
            PullToRefreshDefaults.Indicator(
              state = pullRefreshState,
              isRefreshing = isPullRefreshing,
              modifier = Modifier.align(Alignment.TopCenter).padding(top = contentTopClearance),
            )
          },
        ) {
          pagerOrSearchBody()
        }
      }
    }
  }

  // MeeTube Watch / Quality / Up-Next Sheet
  uiState.selectedVideo?.let { selected ->
    val isSaved = savedVideos.any { it.videoId == selected.videoId }
    val isSubscribed = selected.channelId.isNotBlank() && subscriptions.any { it.channelId == selected.channelId }
    MeeTubeWatchSheet(
      selected = selected,
      channelAvatarUrl = uiState.channelAvatars[selected.channelId],
      description = uiState.selectedDescription,
      chapters = uiState.selectedChapters.ifEmpty { uiState.resolvedStream?.chapters.orEmpty() },
      isLoadingDescription = uiState.isLoadingDescription,
      watchProgress = uiState.watchProgress[selected.videoId],
      comments = uiState.comments,
      commentsContinuationToken = uiState.commentsContinuationToken,
      isLoadingComments = uiState.isLoadingComments,
      commentsError = uiState.commentsError,
      isSaved = isSaved,
      isSubscribed = isSubscribed,
      isResolvingStream = uiState.isResolvingStream,
      resolveError = uiState.resolveError,
      requiresBotVerification = uiState.requiresBotVerification,
      resolvedStream = uiState.resolvedStream,
      config = config,
      resolveAutoQualityOption = viewModel::resolveAutoQualityOption,
      onDismiss = viewModel::closeVideoSheet,
      onRetry = { viewModel.openVideoSheet(selected) },
      onVerifyClick = { viewModel.openVerificationDialog(selected.videoId) },
      onPlayQuality = { video, option ->
        val qualities = uiState.resolvedStream?.qualities.orEmpty()
        val defaultOption = viewModel.resolveAutoQualityOption(qualities)
        viewModel.closeVideoSheet()
        viewModel.launchPlayback(
          video = video,
          quality = option,
          availableQualities = qualities,
          rememberSelection = option != defaultOption,
        )
      },
      onPlayChapter = { video, option, startSeconds ->
        val qualities = uiState.resolvedStream?.qualities.orEmpty()
        viewModel.closeVideoSheet()
        viewModel.launchPlayback(
          video = video,
          quality = option,
          availableQualities = qualities,
          startPositionSeconds = startSeconds,
        )
      },
      onDownloadQuality = viewModel::downloadVideoQuality,
      onLoadComments = { viewModel.loadComments() },
      onToggleSave = { viewModel.toggleSaved(selected) },
      onToggleSubscribe = { viewModel.toggleSubscription(selected.channelId, selected.channelName) },
      onAddToPlaylist = { playlistPickerVideo = selected },
      onOpenRelated = { nextVideo -> viewModel.onVideoCardClick(nextVideo) },
    )
  }

  playlistPickerVideo?.let { targetVideo ->
    YouTubePlaylistPickerSheet(
      videos = listOf(targetVideo),
      playlists = customPlaylists,
      onDismiss = { playlistPickerVideo = null },
      onSelectPlaylist = { playlist -> viewModel.toggleVideoInCustomPlaylist(playlist.playlistId, targetVideo) },
      onCreateWithVideos = { title ->
        viewModel.createCustomPlaylist(title, initialVideo = targetVideo)
        playlistPickerVideo = null
      },
    )
  }

  if (showCreatePlaylistDialog) {
    YouTubeCreatePlaylistDialog(
      onDismiss = { showCreatePlaylistDialog = false },
      onCreate = { title ->
        viewModel.createCustomPlaylist(title)
        showCreatePlaylistDialog = false
      },
    )
  }

  uiState.verifyDialogUrl?.let { verifyUrl ->
    MeeTubeVerifyWebViewDialog(
      url = verifyUrl,
      onDoneAndRetry = { viewModel.finishVerificationDialog(retryCurrentVideo = true) },
      onDismiss = { viewModel.finishVerificationDialog(retryCurrentVideo = false) },
    )
  }

  // Isolated In-Tab YouTube, Subscriptions Import/Export & SponsorBlock Options Sheet
  if (uiState.showSettingsSheet) {
    YouTubeOptionsBottomSheet(
      config = config,
      subscriptionsCount = subscriptions.size,
      hasWatchHistory = watchHistory.isNotEmpty(),
      hasYouTubeSession = uiState.hasYouTubeSession,
      onDismiss = viewModel::closeSettingsSheet,
      onUpdateConfig = viewModel::updateConfig,
      onImportSubscriptions = {
        viewModel.closeSettingsSheet()
        importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
      },
      onExportSubscriptions = {
        viewModel.closeSettingsSheet()
        exportLauncher.launch("horizon_youtube_subscriptions.json")
      },
      onClearHistory = {
        viewModel.clearHistory()
        viewModel.closeSettingsSheet()
      },
      onOpenVerificationDialog = {
        viewModel.closeSettingsSheet()
        viewModel.openVerificationDialog(null)
      },
      onSignOutSession = {
        viewModel.signOutYouTubeSession()
        viewModel.closeSettingsSheet()
      },
      onSyncAccountSubscriptions = {
        viewModel.syncAccountSubscriptions(silent = false, forceFeedReload = true)
        viewModel.closeSettingsSheet()
      },
    )
  }
}

@Composable
private fun YouTubeSearchSuggestionsList(
  suggestions: List<String>,
  onSuggestionClick: (String) -> Unit,
  onSuggestionFill: (String) -> Unit,
) {
  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    tonalElevation = 4.dp,
    shadowElevation = 6.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
    ) {
      suggestions.forEachIndexed { index, suggestion ->
        if (index > 0) {
          HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
          )
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .clickable { onSuggestionClick(suggestion) }
              .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = suggestion,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(
            onClick = { onSuggestionFill(suggestion) },
            modifier = Modifier.size(34.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.ArrowBackClassic,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = 45f },
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YouTubeOptionsBottomSheet(
  config: YouTubeTabConfig,
  subscriptionsCount: Int,
  hasWatchHistory: Boolean,
  hasYouTubeSession: Boolean,
  onDismiss: () -> Unit,
  onUpdateConfig: ((YouTubeTabConfig) -> YouTubeTabConfig) -> Unit,
  onImportSubscriptions: () -> Unit,
  onExportSubscriptions: () -> Unit,
  onClearHistory: () -> Unit,
  onOpenVerificationDialog: () -> Unit,
  onSignOutSession: () -> Unit,
  onSyncAccountSubscriptions: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val sheetBackdropColor = MaterialTheme.colorScheme.surfaceContainerLow
  val sharedSheetBackdrop = rememberCanvasBackdrop { drawRect(sheetBackdropColor) }
  val qualityPresets =
    remember {
      listOf(
        -1 to "Auto",
        360 to "360p",
        480 to "480p",
        720 to "720p",
        1080 to "1080p",
        1440 to "1440p",
        2160 to "4K",
        0 to "Audio Only",
      )
    }
  val countries = remember { YouTubeCountries.OPTIONS }
  val backgroundBehaviors = remember { YouTubeBackgroundBehavior.entries }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    CompositionLocalProvider(LocalKyantPlayerBackdrop provides sharedSheetBackdrop) {
      LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "title", contentType = "header") {
          Text(
            text = stringResource(R.string.youtube_options_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        }
        item(key = "sb_enabled", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Enable SponsorBlock",
            subtitle = "Detect sponsors, self-promos, intros & interaction reminders",
            checked = config.sponsorBlockEnabled,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(sponsorBlockEnabled = enabled) } },
          )
        }
        item(key = "sb_auto_skip", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Auto-skip SponsorBlock segments",
            subtitle = "Turn off to show a manual Skip button instead",
            checked = config.sponsorBlockAutoSkip,
            enabled = config.sponsorBlockEnabled,
            onCheckedChange = { auto -> onUpdateConfig { it.copy(sponsorBlockAutoSkip = auto) } },
          )
        }
        item(key = "sb_sponsor", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Skip Sponsors",
            checked = config.skipSponsor,
            enabled = config.sponsorBlockEnabled,
            onCheckedChange = { v -> onUpdateConfig { it.copy(skipSponsor = v) } },
          )
        }
        item(key = "sb_promo", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Skip Self-Promotion & Reminders",
            checked = config.skipSelfPromo && config.skipInteraction,
            enabled = config.sponsorBlockEnabled,
            onCheckedChange = { v -> onUpdateConfig { it.copy(skipSelfPromo = v, skipInteraction = v) } },
          )
        }
        item(key = "sb_intro_outro", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Skip Intros / Outros / Off-Topic Music",
            checked = config.skipIntroOutro && config.skipNonMusic,
            enabled = config.sponsorBlockEnabled,
            onCheckedChange = { v -> onUpdateConfig { it.copy(skipIntroOutro = v, skipNonMusic = v) } },
          )
        }
        item(key = "show_shorts", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Show YouTube Shorts",
            subtitle = "Include vertical #shorts in Subscriptions, Search & Saved",
            checked = config.showShorts,
            onCheckedChange = { show -> onUpdateConfig { it.copy(showShorts = show) } },
          )
        }
        item(key = "country_section", contentType = "chips") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Content Country / Region",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            LazyRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(items = countries, key = { it.code }, contentType = { "chip" }) { country ->
                FilterChip(
                  selected = config.countryCode.equals(country.code, ignoreCase = true),
                  onClick = { onUpdateConfig { it.copy(countryCode = country.code) } },
                  label = { Text(country.label) },
                )
              }
            }
          }
        }
        item(key = "quality_section", contentType = "chips") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Default Stream Quality",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            LazyRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(items = qualityPresets, key = { it.first }, contentType = { "chip" }) { (height, label) ->
                FilterChip(
                  selected = config.preferredQualityHeight == height,
                  onClick = { onUpdateConfig { it.copy(preferredQualityHeight = height) } },
                  label = { Text(label) },
                )
              }
            }
          }
        }
        item(key = "remember_quality", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Remember selected quality",
            subtitle = "Automatically save your quality choice when switching quality in the player",
            checked = config.rememberQuality,
            onCheckedChange = { remember -> onUpdateConfig { it.copy(rememberQuality = remember) } },
          )
        }
        item(key = "auto_subtitles", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Auto-show video subtitles",
            subtitle = "Automatically display captions when a YouTube video has subtitles",
            checked = config.autoShowSubtitles,
            onCheckedChange = { show -> onUpdateConfig { it.copy(autoShowSubtitles = show) } },
          )
        }
        item(key = "auto_lyrics", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Sync lyrics for YouTube video & music",
            subtitle = "Automatically fetch and sync lyrics for YouTube songs and music videos",
            checked = config.autoSyncLyrics,
            onCheckedChange = { sync -> onUpdateConfig { it.copy(autoSyncLyrics = sync) } },
          )
        }
        item(key = "background_behavior_section", contentType = "chips") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "When YouTube Video Goes to Background",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            LazyRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              items(items = backgroundBehaviors, key = { it.name }, contentType = { "chip" }) { behavior ->
                FilterChip(
                  selected = config.videoBackgroundBehavior == behavior,
                  onClick = { onUpdateConfig { it.copy(videoBackgroundBehavior = behavior) } },
                  label = { Text(behavior.label) },
                )
              }
            }
            Text(
              text =
                when (config.videoBackgroundBehavior) {
                  YouTubeBackgroundBehavior.BACKGROUND_AUDIO ->
                    "Audio continues playing when you switch apps or go to Recents."
                  YouTubeBackgroundBehavior.PIP ->
                    "Enters floating Picture-in-Picture window when leaving the player."
                  YouTubeBackgroundBehavior.PAUSE ->
                    "Pauses playback when leaving YouTube video mode."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        item(key = "watch_details_on_tap", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Open Watch Details & Description on tap",
            subtitle = "Shows description, quality options, and Up Next before playing",
            checked = config.askQualityOnPlay,
            onCheckedChange = { ask -> onUpdateConfig { it.copy(askQualityOnPlay = ask) } },
          )
        }
        item(key = "autoplay_up_next", contentType = "toggle") {
          YouTubeToggleRow(
            title = "Auto-play Up Next queue",
            subtitle = "Queue related YouTube videos when starting playback",
            checked = config.autoPlayNext,
            onCheckedChange = { auto -> onUpdateConfig { it.copy(autoPlayNext = auto) } },
          )
        }
        item(key = "back_button_exit", contentType = "toggle") {
          YouTubeToggleRow(
            title = "YouTube back button & Back to close app",
            subtitle = "Hides bottom bar, shows top-left ← to return Home, and system Back exits app",
            checked = config.backButtonExitMode,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(backButtonExitMode = enabled) } },
          )
        }
        item(key = "subscriptions_actions", contentType = "actions") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Subscriptions ($subscriptionsCount)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = onImportSubscriptions,
                modifier = Modifier.weight(1f),
              ) {
                Icon(imageVector = Icons.RoundedFilled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.youtube_import_subs))
              }
              OutlinedButton(
                onClick = onExportSubscriptions,
                enabled = subscriptionsCount > 0,
                modifier = Modifier.weight(1f),
              ) {
                Icon(imageVector = Icons.RoundedFilled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.youtube_export_subs))
              }
            }
          }
        }
        item(key = "clear_history", contentType = "actions") {
          OutlinedButton(
            onClick = onClearHistory,
            enabled = hasWatchHistory,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(imageVector = Icons.RoundedFilled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.youtube_clear_history))
          }
        }
        item(key = "verification_session", contentType = "actions") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "YouTube Verification & Session",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = onOpenVerificationDialog,
                modifier = Modifier.weight(1f),
              ) {
                Icon(imageVector = Icons.RoundedFilled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (hasYouTubeSession) "YouTube Account" else "Sign in / Verify")
              }
              if (hasYouTubeSession) {
                OutlinedButton(onClick = onSignOutSession) {
                  Text("Sign out", maxLines = 1)
                }
              }
            }
            if (hasYouTubeSession) {
              OutlinedButton(
                onClick = onSyncAccountSubscriptions,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(imageVector = Icons.RoundedFilled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sync Subscriptions from YouTube Account", maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }
  }
}

internal enum class YouTubeSubscriptionFeedFilter(val label: String) {
  ALL("All Uploads"),
  TODAY("Today"),
  CONTINUE("Continue"),
  SAVED("Saved"),
  LIVE("Live"),
}

private fun isUploadedWithinDay(uploadedText: String): Boolean {
  val lower = uploadedText.lowercase()
  return lower.contains("min") ||
    lower.contains("hr") ||
    lower.contains("hour") ||
    lower.contains("sec") ||
    lower.contains("just") ||
    lower.contains("today") ||
    lower.contains("live")
}

@Composable
private fun FeedHeaderPreamble(
  banner: String?,
  isSubscriptionsTab: Boolean,
  subscriptions: List<app.video.player.data.youtube.YouTubeChannelSubscription>,
  channelAvatars: Map<String, String>,
  selectedSubscriptionChannelId: String?,
  channelContentMode: YouTubeChannelContentMode = YouTubeChannelContentMode.VIDEOS,
  activeSearchLabel: String,
  selectedCategory: YouTubeFeedCategory,
  config: app.video.player.data.youtube.YouTubeTabConfig,
  selectedFeedFilter: YouTubeSubscriptionFeedFilter = YouTubeSubscriptionFeedFilter.ALL,
  showFeedFilters: Boolean = false,
  featuredVideo: app.video.player.data.youtube.YouTubeVideoItem? = null,
  featuredVideoSaved: Boolean = false,
  featuredVideoProgress: app.video.player.data.youtube.YouTubeWatchProgress? = null,
  onSelectFeedFilter: (YouTubeSubscriptionFeedFilter) -> Unit = {},
  onWatchFeatured: () -> Unit = {},
  onDownloadFeatured: () -> Unit = {},
  onAudioFeatured: () -> Unit = {},
  onToggleSaveFeatured: () -> Unit = {},
  onDismissBanner: () -> Unit,
  onSelectChannel: (String?) -> Unit,
  onSelectChannelContentMode: (YouTubeChannelContentMode) -> Unit = {},
  onRemoveChannel: (String) -> Unit,
  onOpenSettings: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (banner != null) {
      YouTubeStatusBanner(banner = banner, onDismiss = onDismissBanner)
    }

    if (isSubscriptionsTab) {
      MeeTubeSubscriptionsStrip(
        subscriptions = subscriptions,
        channelAvatars = channelAvatars,
        selectedChannelId = selectedSubscriptionChannelId,
        onSelectChannel = onSelectChannel,
        onRemoveChannel = onRemoveChannel,
      )
    }

    if (showFeedFilters) {
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 32.dp) {
        LazyRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          items(YouTubeSubscriptionFeedFilter.entries, key = { it.name }) { filter ->
            val selected = selectedFeedFilter == filter
            FilterChip(
              selected = selected,
              onClick = { onSelectFeedFilter(filter) },
              shape = androidx.compose.foundation.shape.CircleShape,
              colors =
                FilterChipDefaults.filterChipColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.56f),
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                  selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                ),
              border =
                FilterChipDefaults.filterChipBorder(
                  enabled = true,
                  selected = selected,
                  borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                  selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.78f),
                  borderWidth = 0.75.dp,
                  selectedBorderWidth = 1.dp,
                ),
              label = {
                Text(
                  text = filter.label,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                  maxLines = 1,
                )
              },
            )
          }
        }
      }
    }

    if (featuredVideo != null) {
      MeeTubeFeaturedVideoHero(
        video = featuredVideo,
        isSaved = featuredVideoSaved,
        channelAvatarUrl = channelAvatars[featuredVideo.channelId],
        watchProgress = featuredVideoProgress,
        onWatchClick = onWatchFeatured,
        onDownloadClick = onDownloadFeatured,
        onAudioClick = onAudioFeatured,
        onToggleSave = onToggleSaveFeatured,
      )
    }

    val showChannelModeToggle =
      isSubscriptionsTab && !selectedSubscriptionChannelId.isNullOrBlank() && activeSearchLabel.isBlank()

    if (activeSearchLabel.isNotBlank() || showChannelModeToggle) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp).horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (activeSearchLabel.isNotBlank()) {
          Text(
            text = "Search: $activeSearchLabel",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (showChannelModeToggle) {
          YouTubeChannelContentMode.entries.forEach { mode ->
            MeeTubeGlassPillButton(
              text = mode.title,
              highlighted = channelContentMode == mode,
              onClick = { onSelectChannelContentMode(mode) },
              modifier = Modifier.height(30.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun YouTubeStatusBanner(
  banner: String,
  onDismiss: () -> Unit,
) {
  Surface(
    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
    shape = MaterialTheme.shapes.medium,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = banner,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.youtube_dismiss))
      }
    }
  }
}

@Composable
private fun YouTubeToggleRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  subtitle: String? = null,
  enabled: Boolean = true,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
        .padding(vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    IconSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
  }
}

@Composable
internal fun ChannelLoadMoreFooter(
  isLoadingMore: Boolean,
  label: String = "Load more videos",
  onLoadMore: () -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    if (isLoadingMore) {
      CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
    } else {
      MeeTubeGlassPillButton(
        text = label,
        onClick = onLoadMore,
      )
    }
  }
}

@Composable
private fun YouTubePlaylistsOverviewContent(
  playlists: List<YouTubePlaylist>,
  hasYouTubeSession: Boolean,
  isSyncing: Boolean,
  statusBanner: String?,
  config: app.video.player.data.youtube.YouTubeTabConfig,
  topClearance: androidx.compose.ui.unit.Dp,
  bottomClearance: androidx.compose.ui.unit.Dp,
  onDismissBanner: () -> Unit,
  onOpenSettings: () -> Unit,
  onCreatePlaylist: () -> Unit,
  onSyncAccountPlaylists: () -> Unit,
  onOpenPlaylist: (YouTubePlaylist) -> Unit,
  onDeletePlaylist: (String) -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = 14.dp,
        end = 14.dp,
        top = topClearance + 8.dp,
        bottom = bottomClearance,
      ),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item(key = "playlist_header") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!statusBanner.isNullOrBlank()) {
          YouTubeStatusBanner(banner = statusBanner, onDismiss = onDismissBanner)
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MeeTubeGlassPillButton(
            text = "New Playlist",
            icon = Icons.RoundedFilled.Add,
            highlighted = true,
            onClick = onCreatePlaylist,
          )
          MeeTubeGlassPillButton(
            text = if (isSyncing) "Syncing..." else if (hasYouTubeSession) "Sync YouTube" else "Sign in to Sync",
            icon = Icons.RoundedFilled.Refresh,
            onClick = onSyncAccountPlaylists,
          )
        }
      }
    }

    if (playlists.isEmpty()) {
      item(key = "playlist_empty") {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.PlaylistPlay,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = "No playlists yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "Create a custom playlist or sync your signed-in YouTube account playlists.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(playlists, key = { it.playlistId }, contentType = { "yt_playlist_row" }) { playlist ->
        YouTubePlaylistRowCard(
          playlist = playlist,
          onOpen = { onOpenPlaylist(playlist) },
          onDelete = if (!playlist.isFromAccount) ({ onDeletePlaylist(playlist.playlistId) }) else null,
        )
      }
    }
  }
}

@Composable
private fun YouTubePlaylistRowCard(
  playlist: YouTubePlaylist,
  onOpen: () -> Unit,
  onDelete: (() -> Unit)?,
) {
  val shape = RoundedCornerShape(16.dp)
  Surface(
    shape = shape,
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .clickable(onClick = onOpen),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val isNarrowPhone = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
      Box(
        modifier =
          Modifier
            .width(if (isNarrowPhone) 100.dp else 116.dp)
            .height(if (isNarrowPhone) 58.dp else 66.dp)
            .clip(RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
      ) {
        val cover = playlist.thumbnailUrl.ifBlank { playlist.videos.firstOrNull()?.thumbnailUrl.orEmpty() }
        if (cover.isNotBlank()) {
          RemoteImage(
            url = cover,
            contentDescription = playlist.title,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 320,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxSize(),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.PlaylistPlay,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
              )
            }
          }
        }
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = playlist.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val countText =
          playlist.videoCountText.ifBlank {
            if (playlist.videos.size == 1) "1 video" else "${playlist.videos.size} videos"
          }
        val sourceText = if (playlist.channelName.isNotBlank()) playlist.channelName else if (playlist.isFromAccount) "YouTube" else "Custom"
        Text(
          text = "$sourceText • $countText",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
      if (onDelete != null) {
        IconButton(onClick = onDelete) {
          Icon(
            imageVector = Icons.RoundedFilled.Delete,
            contentDescription = "Delete playlist",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun YouTubePlaylistDetailContent(
  playlist: YouTubePlaylist,
  savedVideos: List<YouTubeVideoItem>,
  watchProgress: Map<String, app.video.player.data.youtube.YouTubeWatchProgress>,
  channelAvatars: Map<String, String>,
  isLoading: Boolean,
  topClearance: androidx.compose.ui.unit.Dp,
  bottomClearance: androidx.compose.ui.unit.Dp,
  onBack: () -> Unit,
  onPlayAll: (Int) -> Unit,
  onRefresh: () -> Unit,
  onMoreVideo: (YouTubeVideoItem) -> Unit,
  onToggleSave: (YouTubeVideoItem) -> Unit,
  onRemoveVideo: (YouTubeVideoItem) -> Unit,
  onDeletePlaylist: () -> Unit,
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = 14.dp,
        end = 14.dp,
        top = topClearance + 8.dp,
        bottom = bottomClearance,
      ),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item(key = "playlist_detail_header") {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.RoundedFilled.ArrowBack,
              contentDescription = stringResource(R.string.back),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = playlist.title,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val countText =
              playlist.videoCountText.ifBlank {
                if (playlist.videos.size == 1) "1 video" else "${playlist.videos.size} videos"
              }
            Text(
              text = "${if (playlist.isFromAccount) "YouTube" else "Custom"} • $countText",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (playlist.videos.isNotEmpty()) {
            MeeTubeGlassPillButton(
              text = "Play All",
              icon = Icons.RoundedFilled.PlayArrow,
              highlighted = true,
              onClick = { onPlayAll(0) },
            )
          }
          if (playlist.isFromAccount) {
            MeeTubeGlassPillButton(
              text = "Refresh",
              icon = Icons.RoundedFilled.Refresh,
              onClick = onRefresh,
            )
          } else {
            MeeTubeGlassPillButton(
              text = "Delete Playlist",
              icon = Icons.RoundedFilled.Delete,
              onClick = onDeletePlaylist,
            )
          }
        }
      }
    }

    if (isLoading && playlist.videos.isEmpty()) {
      item(key = "playlist_loading") {
        Box(
          modifier = Modifier.fillMaxWidth().padding(32.dp),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      }
    } else if (playlist.videos.isEmpty()) {
      item(key = "playlist_detail_empty") {
        Text(
          text =
            if (playlist.isFromAccount) {
              "No playable videos loaded for this YouTube playlist."
            } else {
              "No videos added yet. Open any video and tap Playlist to add it here."
            },
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(16.dp),
        )
      }
    } else {
      items(
        count = playlist.videos.size,
        key = { idx -> "${playlist.playlistId}_${playlist.videos[idx].videoId}_$idx" },
        contentType = { "playlist_video_row" },
      ) { idx ->
        val video = playlist.videos[idx]
        val isSaved = savedVideos.any { it.videoId == video.videoId }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(modifier = Modifier.weight(1f)) {
            MeeTubeVideoListRow(
              video = video,
              isSaved = isSaved,
              channelAvatarUrl = channelAvatars[video.channelId],
              watchProgress = watchProgress[video.videoId],
              onClick = { onPlayAll(idx) },
              onMoreClick = { onMoreVideo(video) },
              onToggleSave = { onToggleSave(video) },
            )
          }
          if (!playlist.isFromAccount) {
            IconButton(onClick = { onRemoveVideo(video) }) {
              Icon(
                imageVector = Icons.RoundedFilled.Close,
                contentDescription = "Remove from playlist",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun YouTubeDislikedContent(
  entries: List<YouTubeMusicFeedbackEntry>,
  statusBanner: String?,
  config: YouTubeTabConfig,
  listState: androidx.compose.foundation.lazy.LazyListState,
  topClearance: androidx.compose.ui.unit.Dp,
  bottomClearance: androidx.compose.ui.unit.Dp,
  onDismissBanner: () -> Unit,
  onOpenSettings: () -> Unit,
  onPlayTrack: (YouTubeMusicFeedbackEntry) -> Unit,
  onLikeTrack: (YouTubeMusicFeedbackEntry) -> Unit,
  onRestoreTrack: (YouTubeMusicFeedbackEntry) -> Unit,
  onRestoreAll: () -> Unit,
) {
  if (entries.isEmpty()) {
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(top = topClearance, start = 24.dp, end = 24.dp, bottom = bottomClearance),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.ThumbDown,
          contentDescription = null,
          modifier = Modifier.size(48.dp),
          tint = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "No disliked songs yet",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = "Songs marked \"Not recommended next time\" in YouTube Music appear here so you can restore them anytime.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    return
  }

  LazyColumn(
    state = listState,
    modifier = Modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = 14.dp,
        end = 14.dp,
        top = topClearance + 8.dp,
        bottom = bottomClearance,
      ),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    item(key = "disliked_header") {
      FeedHeaderPreamble(
        banner = statusBanner,
        isSubscriptionsTab = false,
        subscriptions = emptyList(),
        channelAvatars = emptyMap(),
        selectedSubscriptionChannelId = null,
        activeSearchLabel = "",
        selectedCategory = YouTubeFeedCategory.DISLIKED,
        config = config,
        onDismissBanner = onDismissBanner,
        onSelectChannel = {},
        onRemoveChannel = {},
        onOpenSettings = onOpenSettings,
      )
    }
    item(key = "disliked_toolbar") {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = if (entries.size == 1) "1 Disliked Song" else "${entries.size} Disliked Songs",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "Tap Restore to recommend again or Play to listen",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        MeeTubeGlassPillButton(
          text = "Restore All",
          icon = Icons.RoundedFilled.Refresh,
          onClick = onRestoreAll,
        )
      }
    }
    items(items = entries, key = { "yt_disliked_${it.videoId}" }, contentType = { "yt_disliked_row" }) { entry ->
      YouTubeDislikedRow(
        entry = entry,
        onPlay = { onPlayTrack(entry) },
        onLike = { onLikeTrack(entry) },
        onRestore = { onRestoreTrack(entry) },
      )
    }
  }
}

@Composable
private fun YouTubeDislikedRow(
  entry: YouTubeMusicFeedbackEntry,
  onPlay: () -> Unit,
  onLike: () -> Unit,
  onRestore: () -> Unit,
) {
  val shape = RoundedCornerShape(16.dp)
  val thumb =
    entry.thumbnailUrl.ifBlank {
      "https://i.ytimg.com/vi/${entry.videoId}/hqdefault.jpg"
    }
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.52f))
        .border(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)
        .clickable(onClick = onPlay)
        .padding(8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    RemoteImage(
      url = thumb,
      contentDescription = entry.title,
      contentScale = ContentScale.Crop,
      maxDimensionPx = 256,
      modifier =
        Modifier
          .size(56.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = entry.title.ifBlank { "YouTube Music" },
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = entry.channelName.ifBlank { "YouTube Music" },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(onClick = onLike) {
      Icon(
        imageVector = Icons.RoundedFilled.ThumbUp,
        contentDescription = "Recommend next time",
        tint = Color(0xFF4CAF50),
      )
    }
    OutlinedButton(
      onClick = onRestore,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
      Text("Restore", maxLines = 1)
    }
  }
}

/** Shared horizontal slide + fade transition when entering or leaving YouTube detail views. */
internal fun youtubeDetailSlideTransition(
  isForward: Boolean,
  reduceMotion: Boolean,
): androidx.compose.animation.ContentTransform =
  if (reduceMotion) {
    EnterTransition.None togetherWith ExitTransition.None
  } else if (isForward) {
    (slideInHorizontally(animationSpec = tween(240, easing = FastOutSlowInEasing)) { it / 6 } +
      fadeIn(animationSpec = tween(220)))
      .togetherWith(
        slideOutHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { -it / 10 } +
          fadeOut(animationSpec = tween(160)),
      )
  } else {
    (slideInHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 6 } +
      fadeIn(animationSpec = tween(200)))
      .togetherWith(
        slideOutHorizontally(animationSpec = tween(200, easing = FastOutSlowInEasing)) { it / 6 } +
          fadeOut(animationSpec = tween(160)),
      )
  }
