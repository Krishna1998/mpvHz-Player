/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.youtube

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import app.video.player.ui.browser.components.mediaItemMotion
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.graphics.Brush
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
import app.video.player.preferences.preference.collectAsState
import org.koin.compose.koinInject
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.video.player.R
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.data.youtube.YouTubeBackgroundBehavior
import app.video.player.data.youtube.YouTubeChannelContentMode
import app.video.player.data.youtube.YouTubeCountries
import app.video.player.data.youtube.YouTubeFeedCategory
import app.video.player.data.youtube.YouTubeMusicFeedbackEntry
import app.video.player.data.youtube.YouTubePlaylist
import app.video.player.data.youtube.YouTubeTabConfig
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.data.youtube.YouTubeViewMode
import app.video.player.domain.download.AppDownload
import app.video.player.domain.download.AppDownloadStatus
import app.video.player.domain.download.formatBytes
import app.video.player.presentation.components.RemoteImage
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.browser.NavigationBarState
import app.video.player.ui.browser.components.BrowserTopBar
import app.video.player.ui.browser.components.BrowserTopBarActionButton
import app.video.player.ui.browser.components.ProvideBrowserTopBarBackdrop
import app.video.player.ui.browser.components.withoutTop
import app.video.player.ui.browser.fab.FabPlacement
import app.video.player.ui.components.AppActionTooltipBox
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.components.InlineSearchBar
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LocalKyantPlayerBackdrop
import app.video.player.ui.tv.TvRefreshContainer
import app.video.player.ui.tv.focusableWhen
import app.video.player.ui.tv.isTelevision
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun YouTubeTabScreen(
  viewModel: YouTubeViewModel = viewModel(),
  modifier: Modifier = Modifier,
  onExitYouTube: (() -> Unit)? = null,
  isMusicHost: Boolean = false,
  sourceToggle: (@Composable () -> Unit)? = null,
  onExitMusicHost: (() -> Unit)? = null,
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
  val musicRecognitionState by viewModel.musicRecognitionState.collectAsStateWithLifecycle()
  val context = androidx.compose.ui.platform.LocalContext.current

  var isSearching by rememberSaveable { mutableStateOf(false) }
  var showSubscriptionsSheet by rememberSaveable { mutableStateOf(false) }
  var showMusicMoodSheet by remember { mutableStateOf(false) }
  var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
  var showImportPlaylistDialog by rememberSaveable { mutableStateOf(false) }
  var isPlaylistFabExpanded by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(uiState.selectedCategory, uiState.selectedPlaylistId, isSearching) {
    isPlaylistFabExpanded = false
  }
  var playlistPickerVideo by remember { mutableStateOf<YouTubeVideoItem?>(null) }
  val categoryGridStates = remember { YouTubeFeedCategory.entries.associateWith { LazyGridState() } }
  val categoryListStates = remember { YouTubeFeedCategory.entries.associateWith { LazyListState() } }
  val gridState = categoryGridStates.getValue(uiState.selectedCategory)
  val listState = categoryListStates.getValue(uiState.selectedCategory)
  val chipRowState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val reduceMotion = app.video.player.ui.theme.AppMotion.shouldReduceMotion()
  val categories =
    remember(isMusicHost) {
      if (isMusicHost) {
        listOf(
          YouTubeFeedCategory.MUSIC,
          YouTubeFeedCategory.PLAYLIST,
          YouTubeFeedCategory.DISLIKED,
          YouTubeFeedCategory.HISTORY,
          YouTubeFeedCategory.DOWNLOAD,
        )
      } else {
        YouTubeFeedCategory.entries.filter {
          it != YouTubeFeedCategory.MUSIC && it != YouTubeFeedCategory.DISLIKED
        }
      }
    }
  val rootCategory = if (isMusicHost) YouTubeFeedCategory.MUSIC else YouTubeFeedCategory.SUBSCRIPTIONS
  LaunchedEffect(isMusicHost, uiState.selectedCategory) {
    if (
      !isMusicHost &&
        (uiState.selectedCategory == YouTubeFeedCategory.MUSIC ||
          uiState.selectedCategory == YouTubeFeedCategory.DISLIKED)
    ) {
      viewModel.selectCategory(YouTubeFeedCategory.SUBSCRIPTIONS)
    }
  }
  val searchFocusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current

  LaunchedEffect(uiState.selectedCategory, uiState.activeSearchLabel) {
    val targetPage = categories.indexOf(uiState.selectedCategory).coerceAtLeast(0)
    runCatching { chipRowState.animateScrollToItem(targetPage) }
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
          listState.isScrollInProgress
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

  val activeCategory = uiState.selectedCategory
  val activeViewMode = config.viewModeFor(activeCategory)

  LaunchedEffect(
    activeViewMode,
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
      when (activeViewMode) {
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

  val playlistImportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.importPlaylistsFromUri(uri)
    }

  val playlistExportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) viewModel.exportPlaylistsToUri(uri)
    }

  val musicExportLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) viewModel.exportMusicLibraryToUri(uri)
    }

  val recordAudioPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) {
        viewModel.startMusicRecognition()
      } else {
        viewModel.notifyMicrophonePermissionDenied()
      }
    }

  val launchMusicRecognition = {
    keyboardController?.hide()
    val granted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    if (granted) {
      viewModel.startMusicRecognition()
    } else {
      recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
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
      uiState.selectedCategory != rootCategory

  BackHandler(enabled = handleYouTubeBack) {
    when {
      uiState.activeMusicCollection != null -> {
        viewModel.closeMusicCollection()
      }
      isSearching || uiState.activeSearchLabel.isNotBlank() -> {
        isSearching = false
        viewModel.updateSearchQuery("")
        val returnCat =
          if (uiState.selectedCategory == YouTubeFeedCategory.MUSIC || isMusicHost) {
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
      uiState.selectedCategory != rootCategory -> {
        viewModel.selectCategory(rootCategory)
      }
      isMusicHost -> {
        onExitMusicHost?.invoke()
      }
    }
  }

  val viewModeIcon =
    when (activeViewMode) {
      YouTubeViewMode.CARD -> Icons.RoundedFilled.ViewAgenda
      YouTubeViewMode.GRID -> Icons.RoundedFilled.ViewModule
      YouTubeViewMode.LIST -> Icons.RoundedFilled.ViewList
    }
  val cycleViewMode = {
    val next =
      when (activeViewMode) {
        YouTubeViewMode.CARD -> YouTubeViewMode.GRID
        YouTubeViewMode.GRID -> YouTubeViewMode.LIST
        YouTubeViewMode.LIST -> YouTubeViewMode.CARD
      }
    viewModel.updateConfig { it.withViewModeFor(activeCategory, next) }
  }

  val bottomClearance = maxOf(LocalNavigationBarHeight.current, NavigationBarState.miniPlayerClearance) + 16.dp

  val topBarReveal by animateFloatAsState(
    targetValue = if (isTopBarVisible || isSearching) 1f else 0f,
    animationSpec = if (reduceMotion) snap() else tween(durationMillis = 220, easing = FastOutSlowInEasing),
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
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isMusicSearch) {
                      AppTooltipIconButton(
                        tooltipTitle = "Identify song",
                        tooltipDescription = "Recognize music playing nearby",
                        onClick = launchMusicRecognition,
                        anchorPosition = TooltipAnchorPosition.Below,
                      ) {
                        Icon(
                          imageVector = Icons.RoundedFilled.GraphicEq,
                          contentDescription = "Identify song",
                        )
                      }
                    }
                    AppTooltipIconButton(
                      tooltipTitle = stringResource(R.string.generic_cancel),
                      tooltipDescription = "Close search bar",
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
                      anchorPosition = TooltipAnchorPosition.Below,
                    ) {
                      Icon(
                        imageVector = Icons.RoundedFilled.Close,
                        contentDescription = stringResource(R.string.generic_cancel),
                      )
                    }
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
            Column(modifier = Modifier.fillMaxWidth()) {
              BrowserTopBar(
                title = if (isMusicHost) stringResource(R.string.ui_music) else stringResource(R.string.ui_youtube),
                isInSelectionMode = false,
                selectedCount = 0,
                totalCount = uiState.videos.size,
                onBackClick = if (isMusicHost) null else onExitYouTube.takeIf { config.backButtonExitMode },
                onCancelSelection = {},
                onSearchClick = { isSearching = true },
                preSearchActions = {
                val showSubsButton = activeCategory == YouTubeFeedCategory.SUBSCRIPTIONS && subscriptions.isNotEmpty()
                val showMoodButton =
                  activeCategory == YouTubeFeedCategory.MUSIC &&
                    uiState.musicHome?.chips?.isNotEmpty() == true &&
                    uiState.activeMusicCollection == null &&
                    uiState.activeSearchLabel.isBlank()
                val isMoodFiltered = !uiState.selectedMusicChipParams.isNullOrBlank()
                val isChannelFiltered = !uiState.selectedSubscriptionChannelId.isNullOrBlank()
                val topActionStyle = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
                val topActionRetro = topActionStyle.retroPaletteOrNull()
                val topActionSig = topActionStyle.signaturePaletteOrNull()
                val defaultTopActionTint =
                  topActionRetro?.ink
                    ?: topActionSig?.ink
                    ?: MaterialTheme.colorScheme.onSurface
                val subsTint by animateColorAsState(
                  targetValue =
                    if (isChannelFiltered) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      defaultTopActionTint
                    },
                  animationSpec = tween(durationMillis = if (reduceMotion) 0 else 180),
                  label = "yt_subs_btn_tint",
                )
                val moodTint by animateColorAsState(
                  targetValue =
                    if (isMoodFiltered) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      defaultTopActionTint
                    },
                  animationSpec = tween(durationMillis = if (reduceMotion) 0 else 180),
                  label = "yt_mood_btn_tint",
                )
                AnimatedVisibility(
                  visible = showSubsButton,
                  enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
                  exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)) + scaleOut(targetScale = 0.85f, animationSpec = tween(120)),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    BrowserTopBarActionButton(
                      icon = Icons.RoundedFilled.Subscriptions,
                      contentDescription = "Subscriptions (${subscriptions.size})",
                      tooltipDescription = "Browse and filter subscribed channels",
                      tint = subsTint,
                      onClick = { showSubscriptionsSheet = true },
                    )
                    app.video.player.ui.browser.components.TopBarIslandDivider()
                  }
                }
                AnimatedVisibility(
                  visible = showMoodButton,
                  enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180)) + scaleIn(initialScale = 0.85f, animationSpec = tween(180)),
                  exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)) + scaleOut(targetScale = 0.85f, animationSpec = tween(120)),
                ) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Box {
                      BrowserTopBarActionButton(
                        icon = Icons.RoundedFilled.Tune,
                        contentDescription = "Moods",
                        tooltipDescription = "Filter YouTube Music by mood or genre",
                        tint = moodTint,
                        onClick = { showMusicMoodSheet = true },
                      )
                      if (isMoodFiltered) {
                        Box(
                          modifier =
                            Modifier
                              .align(Alignment.TopEnd)
                              .padding(top = 8.dp, end = 8.dp)
                              .size(7.dp)
                              .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                      }
                    }
                    app.video.player.ui.browser.components.TopBarIslandDivider()
                  }
                }
              },
              postSearchActions = {
                if (activeCategory == YouTubeFeedCategory.MUSIC) {
                  BrowserTopBarActionButton(
                    icon = Icons.RoundedFilled.GraphicEq,
                    contentDescription = "Identify song",
                    tooltipDescription = "Recognize music playing nearby",
                    onClick = launchMusicRecognition,
                  )
                  app.video.player.ui.browser.components.TopBarIslandDivider()
                } else if (activeCategory != YouTubeFeedCategory.DISLIKED) {
                  BrowserTopBarActionButton(
                    icon = viewModeIcon,
                    contentDescription = "Layout: ${activeViewMode.title}",
                    tooltipDescription = "Switch Card, Grid, or List layout for ${activeCategory.title}",
                    onClick = cycleViewMode,
                  )
                  app.video.player.ui.browser.components.TopBarIslandDivider()
                }
              },
              onSettingsClick = viewModel::openSettingsSheet,
              subCategoryVisible = isTopBarVisible || isSearching || uiState.activeSearchLabel.isNotBlank(),
              subCategoryDropdownOptions =
                categories.map { category ->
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
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = category.title,
                    icon = icon,
                    selected = uiState.activeSearchLabel.isBlank() && uiState.selectedCategory == category,
                    onClick = {
                      isSearching = false
                      viewModel.selectCategory(category)
                    },
                  )
                },
            )
              if (
                isMusicHost &&
                  sourceToggle != null &&
                  uiState.activeMusicCollection == null &&
                  uiState.selectedCategory == YouTubeFeedCategory.MUSIC &&
                  uiState.activeSearchLabel.isBlank()
              ) {
                sourceToggle()
              }
            }
          }
        }
      },
      floatingActionButton = {
        val isPlaylistOverviewFabVisible =
          !isSearching &&
            uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.PLAYLIST &&
            uiState.selectedPlaylistId == null
        if (isPlaylistOverviewFabVisible) {
          FloatingActionButtonMenu(
            modifier = Modifier.padding(bottom = FabPlacement.scaffoldBottomPadding()),
            expanded = isPlaylistFabExpanded,
            button = {
              AppActionTooltipBox(
                title = "Playlist Actions",
                description = "Create, sync, import, or export YouTube playlists",
              ) {
                ToggleFloatingActionButton(
                  modifier =
                    Modifier
                      .animateFloatingActionButton(
                        visible = isPlaylistOverviewFabVisible,
                        alignment = Alignment.BottomEnd,
                      ).focusableWhen(isPlaylistOverviewFabVisible),
                  checked = isPlaylistFabExpanded,
                  onCheckedChange = { isPlaylistFabExpanded = !isPlaylistFabExpanded },
                ) {
                  Icon(
                    imageVector = if (isPlaylistFabExpanded) Icons.RoundedFilled.Close else Icons.RoundedFilled.Add,
                    contentDescription = "Playlist Actions",
                  )
                }
              }
            },
          ) {
            FloatingActionButtonMenuItem(
              onClick = {
                isPlaylistFabExpanded = false
                showCreatePlaylistDialog = true
              },
              icon = { Icon(Icons.RoundedFilled.Add, contentDescription = null) },
              text = { Text("New") },
            )
            FloatingActionButtonMenuItem(
              onClick = {
                isPlaylistFabExpanded = false
                if (uiState.hasYouTubeSession) {
                  viewModel.syncAccountPlaylists(silent = false)
                } else {
                  viewModel.openVerificationDialog(null)
                }
              },
              icon = { Icon(Icons.RoundedFilled.Refresh, contentDescription = null) },
              text = {
                Text(
                  if (uiState.isLoadingPlaylist) {
                    "Syncing..."
                  } else if (uiState.hasYouTubeSession) {
                    "Sync"
                  } else {
                    "Sign in"
                  },
                )
              },
            )
            FloatingActionButtonMenuItem(
              onClick = {
                isPlaylistFabExpanded = false
                showImportPlaylistDialog = true
              },
              icon = { Icon(Icons.RoundedFilled.FileUpload, contentDescription = null) },
              text = { Text("Import") },
            )
            if (playlists.isNotEmpty()) {
              FloatingActionButtonMenuItem(
                onClick = {
                  isPlaylistFabExpanded = false
                  playlistExportLauncher.launch("horizon_youtube_playlists.json")
                },
                icon = { Icon(Icons.RoundedFilled.FileDownload, contentDescription = null) },
                text = { Text("Export") },
              )
            }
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
              showMoodSheet = showMusicMoodSheet,
              onDismissMoodSheet = { showMusicMoodSheet = false },
              onDismissBanner = viewModel::dismissStatusBanner,
              onSelectChip = viewModel::selectMusicChip,
              onSelectSearchFilter = viewModel::selectMusicSearchFilter,
              onPlayTracks = { tracks, startIndex, shuffle ->
                viewModel.playMusicTracks(tracks = tracks, startIndex = startIndex, shuffle = shuffle)
              },
              onQueueTrackNext = viewModel::enqueueMusicTrackNext,
              onStartRadio = { track -> viewModel.startEndlessRadio(track, audioOnly = true) },
              onOpenCollection = viewModel::openMusicCollection,
              onOpenLikedMusic = viewModel::openLikedMusicCollection,
              onOpenDisliked = {
                viewModel.selectCategory(YouTubeFeedCategory.DISLIKED)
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
                  viewMode = activeViewMode,
                  topClearance = contentTopClearance,
                  bottomClearance = bottomClearance,
                  onBack = viewModel::closeChannelPlaylist,
                  onPlayAll = { startIndex -> viewModel.playPlaylist(activeChannelPlaylist, startIndex) },
                  onShufflePlay = { viewModel.playPlaylist(activeChannelPlaylist, shuffled = true) },
                  onRefresh = { viewModel.openChannelPlaylist(activeChannelPlaylist) },
                  onMoreVideo = viewModel::openVideoSheet,
                  onDownloadVideo = viewModel::openDownloadPicker,
                  onAudioVideo = viewModel::quickPlayAudioMode,
                  onToggleSave = viewModel::toggleSaved,
                  onRemoveVideo = {},
                  onDeletePlaylist = {},
                )
              } else {
              val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
              val horizontalPad = if (isTablet) 14.dp else 12.dp
              if (activeViewMode == YouTubeViewMode.GRID) {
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
                      selectedSubscriptionChannelId = uiState.selectedSubscriptionChannelId,
                      channelContentMode = uiState.channelContentMode,
                      activeSearchLabel = uiState.activeSearchLabel,
                      selectedCategory = uiState.selectedCategory,
                      config = config,
                      onDismissBanner = viewModel::dismissStatusBanner,
                      onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                      onSelectChannelContentMode = viewModel::setChannelContentMode,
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
                        YouTubePlaylistGridCard(
                          playlist = playlist,
                          onClick = { viewModel.openChannelPlaylist(playlist) },
                          onPlayClick = { viewModel.playPlaylist(playlist, 0) },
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
                      selectedSubscriptionChannelId = uiState.selectedSubscriptionChannelId,
                      channelContentMode = uiState.channelContentMode,
                      activeSearchLabel = uiState.activeSearchLabel,
                      selectedCategory = uiState.selectedCategory,
                      config = config,
                      onDismissBanner = viewModel::dismissStatusBanner,
                      onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                      onSelectChannelContentMode = viewModel::setChannelContentMode,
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
                        contentType = { if (activeViewMode == YouTubeViewMode.CARD) "yt_channel_pl_card" else "yt_channel_pl_row" },
                      ) { playlist ->
                        if (activeViewMode == YouTubeViewMode.CARD) {
                          YouTubePlaylistGridCard(
                            playlist = playlist,
                            compact = false,
                            onClick = { viewModel.openChannelPlaylist(playlist) },
                            onPlayClick = if (playlist.videos.isNotEmpty()) ({ viewModel.playPlaylist(playlist, 0) }) else null,
                          )
                        } else {
                          YouTubePlaylistRowCard(
                            playlist = playlist,
                            onOpen = { viewModel.openChannelPlaylist(playlist) },
                            onPlay = if (playlist.videos.isNotEmpty()) ({ viewModel.playPlaylist(playlist, 0) }) else null,
                            onDelete = null,
                          )
                        }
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
            val showSubscriptionsHeader =
              uiState.activeSearchLabel.isBlank() &&
                uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS &&
                subscriptions.isNotEmpty()
            if (showSubscriptionsHeader) {
              val horizontalPad = if (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600) 14.dp else 12.dp
              Column(
                modifier =
                  Modifier
                    .fillMaxSize()
                    .padding(
                      top = contentTopClearance + 8.dp,
                      start = horizontalPad,
                      end = horizontalPad,
                      bottom = bottomClearance,
                    ),
              ) {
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
                  onRemoveChannel = viewModel::removeSubscription,
                  onSelectChannelContentMode = viewModel::setChannelContentMode,
                  onOpenSettings = viewModel::openSettingsSheet,
                )
                Box(
                  modifier = Modifier.fillMaxWidth().weight(1f),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator()
                }
              }
            } else {
              Box(
                modifier = Modifier.fillMaxSize().padding(top = contentTopClearance, bottom = bottomClearance),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator()
              }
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
                  text = if (isMusicHost) "No music history yet" else "No watch history yet",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
                Text(
                  text =
                    if (isMusicHost) {
                      "Songs you play in YouTube Music will appear here."
                    } else {
                      "Videos you play in the YouTube tab will appear here."
                    },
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
              isMusicScope = isMusicHost,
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
                  viewMode = activeViewMode,
                  topClearance = contentTopClearance,
                  bottomClearance = bottomClearance,
                  onBack = viewModel::closePlaylist,
                  onPlayAll = { startIndex -> viewModel.playPlaylist(currentPlaylist, startIndex) },
                  onShufflePlay = { viewModel.playPlaylist(currentPlaylist, shuffled = true) },
                  onRefresh = { viewModel.openPlaylist(currentPlaylist) },
                  onMoreVideo = viewModel::openVideoSheet,
                  onDownloadVideo = viewModel::openDownloadPicker,
                  onAudioVideo = viewModel::quickPlayAudioMode,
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
                  viewMode = activeViewMode,
                  topClearance = contentTopClearance,
                  bottomClearance = bottomClearance,
                  onDismissBanner = viewModel::dismissStatusBanner,
                  onOpenSettings = viewModel::openSettingsSheet,
                  onCreatePlaylist = { showCreatePlaylistDialog = true },
                  onImportPlaylists = { showImportPlaylistDialog = true },
                  onExportPlaylists = { playlistExportLauncher.launch("horizon_youtube_playlists.json") },
                  onSyncAccountPlaylists = {
                    if (uiState.hasYouTubeSession) {
                      viewModel.syncAccountPlaylists(silent = false)
                    } else {
                      viewModel.openVerificationDialog(null)
                    }
                  },
                  onOpenPlaylist = viewModel::openPlaylist,
                  onPlayPlaylist = { pl -> viewModel.playPlaylist(pl, 0) },
                  onDeletePlaylist = { pid -> viewModel.deleteCustomPlaylist(pid) },
                )
              }
            }
          }
          uiState.activeSearchLabel.isBlank() &&
            uiState.selectedCategory == YouTubeFeedCategory.DOWNLOAD -> {
            YouTubeDownloadsContent(
              downloads = downloadedVideos,
              statusBanner = uiState.statusBanner,
              viewMode = activeViewMode,
              listState = listState,
              topClearance = contentTopClearance,
              bottomClearance = bottomClearance,
              isMusicScope = isMusicHost,
              onDismissBanner = viewModel::dismissStatusBanner,
              onPlay = viewModel::playDownloadedVideo,
              onPause = viewModel::pauseDownloadedVideo,
              onResume = viewModel::resumeDownloadedVideo,
              onRetry = viewModel::retryDownloadedVideo,
              onCancel = viewModel::cancelDownloadedVideo,
              onDelete = viewModel::deleteDownloadedVideo,
            )
          }
          uiState.errorMessage != null && uiState.videos.isEmpty() -> {
            val showSubscriptionsHeader =
              uiState.activeSearchLabel.isBlank() &&
                uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS &&
                subscriptions.isNotEmpty()
            Column(
              modifier =
                Modifier
                  .fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(top = contentTopClearance + 8.dp, start = 14.dp, end = 14.dp, bottom = bottomClearance),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              if (showSubscriptionsHeader) {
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
                  onRemoveChannel = viewModel::removeSubscription,
                  onSelectChannelContentMode = viewModel::setChannelContentMode,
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
            val displayedVideos = uiState.videos
            val renderFeedHeader: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { headerHorizontalPad ->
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
                onDismissBanner = viewModel::dismissStatusBanner,
                onSelectChannel = viewModel::selectSubscriptionChannelFilter,
                onRemoveChannel = viewModel::removeSubscription,
                onSelectChannelContentMode = viewModel::setChannelContentMode,
                onOpenSettings = viewModel::openSettingsSheet,
                horizontalPadding = headerHorizontalPad,
              )
            }

            Crossfade(
              targetState = activeViewMode,
              animationSpec = tween(durationMillis = if (reduceMotion) 0 else 180),
              label = "yt_view_mode_crossfade",
            ) { currentViewMode ->
            when (currentViewMode) {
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
                    renderFeedHeader(0.dp)
                  }
                  gridItems(displayedVideos, key = { it.videoId }, contentType = { "yt_grid_card" }) { video ->
                    val isSaved = video.videoId in savedVideoIds
                    SwipeToQueueCard(
                      modifier = mediaItemMotion(),
                      onSwipeRightPlayNext = { viewModel.enqueueVideoNext(video) },
                      onSwipeLeftAddToQueue = { viewModel.appendVideoToQueue(video) },
                    ) {
                      YouTubeVideoCard(
                        video = video,
                        isSaved = isSaved,
                        compact = true,
                        channelAvatarUrl = uiState.channelAvatars[video.channelId],
                        watchProgress = uiState.watchProgress[video.videoId],
                        onClick = { viewModel.onVideoCardClick(video) },
                        onMoreClick = { viewModel.openVideoSheet(video) },
                        onToggleSave = { viewModel.toggleSaved(video) },
                        onDownloadClick = { viewModel.openDownloadPicker(video) },
                        onAudioClick = { viewModel.quickPlayAudioMode(video) },
                      )
                    }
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
                    renderFeedHeader(0.dp)
                  }
                  items(displayedVideos, key = { it.videoId }, contentType = { "yt_list_row" }) { video ->
                    val isSaved = video.videoId in savedVideoIds
                    SwipeToQueueCard(
                      modifier = mediaItemMotion(),
                      onSwipeRightPlayNext = { viewModel.enqueueVideoNext(video) },
                      onSwipeLeftAddToQueue = { viewModel.appendVideoToQueue(video) },
                    ) {
                      YouTubeVideoListRow(
                        video = video,
                        isSaved = isSaved,
                        channelAvatarUrl = uiState.channelAvatars[video.channelId],
                        watchProgress = uiState.watchProgress[video.videoId],
                        onClick = { viewModel.onVideoCardClick(video) },
                        onMoreClick = { viewModel.openVideoSheet(video) },
                        onToggleSave = { viewModel.toggleSaved(video) },
                        onDownloadClick = { viewModel.openDownloadPicker(video) },
                      )
                    }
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
                      start = 10.dp,
                      end = 10.dp,
                      top = contentTopClearance + 6.dp,
                      bottom = bottomClearance,
                    ),
                  verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  item(key = "feed_header") {
                    renderFeedHeader(0.dp)
                  }
                  items(displayedVideos, key = { it.videoId }, contentType = { "yt_list_row" }) { video ->
                    val isSaved = video.videoId in savedVideoIds
                    SwipeToQueueCard(
                      modifier = mediaItemMotion(),
                      onSwipeRightPlayNext = { viewModel.enqueueVideoNext(video) },
                      onSwipeLeftAddToQueue = { viewModel.appendVideoToQueue(video) },
                    ) {
                      YouTubeVideoCard(
                        video = video,
                        isSaved = isSaved,
                        compact = false,
                        channelAvatarUrl = uiState.channelAvatars[video.channelId],
                        watchProgress = uiState.watchProgress[video.videoId],
                        onClick = { viewModel.onVideoCardClick(video) },
                        onMoreClick = { viewModel.openVideoSheet(video) },
                        onToggleSave = { viewModel.toggleSaved(video) },
                        onDownloadClick = { viewModel.openDownloadPicker(video) },
                        onAudioClick = { viewModel.quickPlayAudioMode(video) },
                      )
                    }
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
      }
      val categoryAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
      val categorySlideX = remember { androidx.compose.animation.core.Animatable(0f) }
      val categorySlideDistancePx = with(androidx.compose.ui.platform.LocalDensity.current) { 96.dp.toPx() }
      var previousCategoryIndex by remember { mutableIntStateOf(categories.indexOf(uiState.selectedCategory).coerceAtLeast(0)) }
      LaunchedEffect(uiState.selectedCategory, reduceMotion, categorySlideDistancePx) {
        val nextIndex = categories.indexOf(uiState.selectedCategory).coerceAtLeast(0)
        val dir = if (nextIndex >= previousCategoryIndex) 1f else -1f
        previousCategoryIndex = nextIndex
        if (reduceMotion) {
          categoryAlpha.snapTo(1f)
          categorySlideX.snapTo(0f)
        } else {
          categoryAlpha.snapTo(0f)
          categorySlideX.snapTo(categorySlideDistancePx * dir)
          coroutineScope.launch {
            categoryAlpha.animateTo(1f, tween(durationMillis = 280, easing = FastOutSlowInEasing))
          }
          categorySlideX.animateTo(0f, tween(durationMillis = 340, easing = FastOutSlowInEasing))
        }
      }
      val swipeDensity = androidx.compose.ui.platform.LocalDensity.current
      val categorySwipeThresholdPx = with(swipeDensity) { 54.dp.toPx() }
      val categorySwipeFlingPx = with(swipeDensity) { 360.dp.toPx() }
      val categoryMaxVisualDragPx = with(swipeDensity) { 84.dp.toPx() }
      // Disable horizontal swipe switching between YouTube subcategories (switch via title dropdown).
      val canSwipeCategories = false
      val latestCategories by androidx.compose.runtime.rememberUpdatedState(categories)
      val latestSelectedCategory by androidx.compose.runtime.rememberUpdatedState(uiState.selectedCategory)
      val categoryDragOffsetPx = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
      var categorySettleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
      // Trap leftover horizontal nested-scroll/fling from inner carousels (MusicHeroDeck, Cosy season,
      // Song mixes, etc.) so hitting the start of a carousel inside YouTube Music/Playlist/Saved never
      // bubbles past YouTubeTabScreen straight into MainScreen's outer NavigationPager (Online Streaming).
      val latestIsSearching by androidx.compose.runtime.rememberUpdatedState(isSearching)
      val latestHasSearchLabel by androidx.compose.runtime.rememberUpdatedState(uiState.activeSearchLabel.isNotBlank())
      val youtubeHorizontalTrapConnection =
        remember {
          object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
              consumed: androidx.compose.ui.geometry.Offset,
              available: androidx.compose.ui.geometry.Offset,
              source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
              if (available.x == 0f || latestIsSearching || latestHasSearchLabel) {
                return androidx.compose.ui.geometry.Offset.Zero
              }
              val idx = latestCategories.indexOf(latestSelectedCategory).coerceAtLeast(0)
              val yieldRightToOuter = idx == 0 && available.x > 0f
              val yieldLeftToOuter = idx == latestCategories.lastIndex && available.x < 0f
              return if (yieldRightToOuter || yieldLeftToOuter) {
                androidx.compose.ui.geometry.Offset.Zero
              } else {
                androidx.compose.ui.geometry.Offset(x = available.x, y = 0f)
              }
            }

            override suspend fun onPostFling(
              consumed: androidx.compose.ui.unit.Velocity,
              available: androidx.compose.ui.unit.Velocity,
            ): androidx.compose.ui.unit.Velocity {
              if (available.x == 0f || latestIsSearching || latestHasSearchLabel) {
                return androidx.compose.ui.unit.Velocity.Zero
              }
              val idx = latestCategories.indexOf(latestSelectedCategory).coerceAtLeast(0)
              val yieldRightToOuter = idx == 0 && available.x > 0f
              val yieldLeftToOuter = idx == latestCategories.lastIndex && available.x < 0f
              return if (yieldRightToOuter || yieldLeftToOuter) {
                androidx.compose.ui.unit.Velocity.Zero
              } else {
                androidx.compose.ui.unit.Velocity(x = available.x, y = 0f)
              }
            }
          }
        }
      val pagerOrSearchBody: @Composable () -> Unit = {
        val ytWallpaperActive = app.video.player.ui.theme.LocalAppWallpaperActive.current
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .then(
                if (ytWallpaperActive && uiState.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS && uiState.activeSearchLabel.isBlank()) {
                  Modifier.background(Color.Black.copy(alpha = 0.28f))
                } else {
                  Modifier
                },
              )
              .nestedScroll(youtubeHorizontalTrapConnection)
              .then(
                if (canSwipeCategories) {
                  Modifier.pointerInput(
                    canSwipeCategories,
                    categorySwipeThresholdPx,
                    categorySwipeFlingPx,
                    categoryMaxVisualDragPx,
                  ) {
                    awaitEachGesture {
                      val down = awaitFirstDown(requireUnconsumed = false)
                      val startCategories = latestCategories
                      val idx = startCategories.indexOf(latestSelectedCategory).coerceAtLeast(0)
                      var rawTotalDx = 0f
                      var claimed = false
                      val velocityTracker = VelocityTracker()
                      velocityTracker.addPosition(down.uptimeMillis, down.position)
                      val change = awaitHorizontalTouchSlopOrCancellation(down.id) { pointerChange, overSlop ->
                        // At the start/end YouTube sub-tab, yield immediately so MainScreen's
                        // NavigationPager smoothly handles swiping to Online Streaming or the next main tab.
                        val goingRightAtStart = idx == 0 && overSlop > 0f
                        val goingLeftAtEnd = idx == startCategories.lastIndex && overSlop < 0f
                        if (!goingRightAtStart && !goingLeftAtEnd) {
                          pointerChange.consume()
                          rawTotalDx = overSlop
                          claimed = true
                          velocityTracker.addPosition(pointerChange.uptimeMillis, pointerChange.position)
                        }
                      }
                      if (!claimed || change == null) return@awaitEachGesture

                      // Cancel any pending spring-back and lock ownership for the full gesture
                      // so outer NavigationPager never steals mid-drag.
                      categorySettleJob?.cancel()
                      categoryDragOffsetPx.floatValue =
                        (rawTotalDx * 0.45f).coerceIn(-categoryMaxVisualDragPx, categoryMaxVisualDragPx)
                      var finished = false
                      try {
                        finished = horizontalDrag(change.id) { dragChange ->
                          val dx = dragChange.positionChange().x
                          dragChange.consume()
                          rawTotalDx += dx
                          val clampedRaw =
                            when {
                              idx == 0 && rawTotalDx > 0f -> rawTotalDx * 0.16f
                              idx == startCategories.lastIndex && rawTotalDx < 0f -> rawTotalDx * 0.16f
                              else -> rawTotalDx * 0.48f
                            }
                          categoryDragOffsetPx.floatValue =
                            clampedRaw.coerceIn(-categoryMaxVisualDragPx, categoryMaxVisualDragPx)
                          velocityTracker.addPosition(dragChange.uptimeMillis, dragChange.position)
                        }
                      } finally {
                        val vx = if (finished) velocityTracker.calculateVelocity().x else 0f
                        val goNext =
                          (rawTotalDx <= -categorySwipeThresholdPx || vx <= -categorySwipeFlingPx) &&
                            idx < startCategories.lastIndex
                        val goPrev =
                          (rawTotalDx >= categorySwipeThresholdPx || vx >= categorySwipeFlingPx) &&
                            idx > 0
                        when {
                          goNext -> {
                            categoryDragOffsetPx.floatValue = 0f
                            viewModel.selectCategory(startCategories[idx + 1])
                          }
                          goPrev -> {
                            categoryDragOffsetPx.floatValue = 0f
                            viewModel.selectCategory(startCategories[idx - 1])
                          }
                          else -> {
                            val startOffset = categoryDragOffsetPx.floatValue
                            if (kotlin.math.abs(startOffset) > 0.5f && !reduceMotion) {
                              categorySettleJob =
                                coroutineScope.launch {
                                  androidx.compose.animation.core.Animatable(startOffset).animateTo(
                                    targetValue = 0f,
                                    animationSpec =
                                      androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                        stiffness = androidx.compose.animation.core.Spring.StiffnessMedium,
                                      ),
                                  ) {
                                    categoryDragOffsetPx.floatValue = value
                                  }
                                }
                            } else {
                              categoryDragOffsetPx.floatValue = 0f
                            }
                          }
                        }
                      }
                    }
                  }
                } else {
                  Modifier
                },
              )
              .graphicsLayer {
                alpha = categoryAlpha.value
                translationX = categorySlideX.value + categoryDragOffsetPx.floatValue
              },
        ) {
          feedBody()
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

  // YouTube Watch / Quality / Up-Next Sheet
  uiState.selectedVideo?.let { selected ->
    val isSaved = savedVideos.any { it.videoId == selected.videoId }
    val isSubscribed = selected.channelId.isNotBlank() && subscriptions.any { it.channelId == selected.channelId }
    YouTubeWatchSheet(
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
      onRetry = { viewModel.retryVideoStream(selected) },
      onVerifyClick = { viewModel.openVerificationDialog(selected.videoId) },
      onPlayQuality = { video, option ->
        val streamSnapshot = uiState.resolvedStream
        val qualities = streamSnapshot?.qualities.orEmpty()
        val defaultOption = viewModel.resolveAutoQualityOption(qualities)
        val descSnapshot = uiState.selectedDescription
        val chaptersSnapshot = uiState.selectedChapters
        viewModel.launchPlayback(
          video = video,
          quality = option,
          availableQualities = qualities,
          resolvedStreamOverride = streamSnapshot,
          descriptionOverride = descSnapshot,
          chaptersOverride = chaptersSnapshot,
          rememberSelection = option != defaultOption,
        )
        viewModel.closeVideoSheet()
      },
      onPlayChapter = { video, option, startSeconds ->
        val streamSnapshot = uiState.resolvedStream
        val qualities = streamSnapshot?.qualities.orEmpty()
        val descSnapshot = uiState.selectedDescription
        val chaptersSnapshot = uiState.selectedChapters
        viewModel.launchPlayback(
          video = video,
          quality = option,
          availableQualities = qualities,
          resolvedStreamOverride = streamSnapshot,
          descriptionOverride = descSnapshot,
          chaptersOverride = chaptersSnapshot,
          startPositionSeconds = startSeconds,
        )
        viewModel.closeVideoSheet()
      },
      onDownloadQuality = viewModel::downloadVideoQuality,
      onLoadComments = { viewModel.loadComments() },
      onToggleSave = { viewModel.toggleSaved(selected) },
      onToggleSubscribe = { viewModel.toggleSubscription(selected.channelId, selected.channelName) },
      onAddToPlaylist = { playlistPickerVideo = selected },
      onStartEndlessRadio = {
        viewModel.startEndlessRadio(selected)
        viewModel.closeVideoSheet()
      },
      onPlayNext = {
        viewModel.enqueueVideoNext(selected)
        viewModel.closeVideoSheet()
      },
      onAddToQueue = {
        viewModel.appendVideoToQueue(selected)
        viewModel.closeVideoSheet()
      },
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

  if (showImportPlaylistDialog) {
    YouTubeImportPlaylistDialog(
      onDismiss = { showImportPlaylistDialog = false },
      onImportUrl = viewModel::importPlaylistFromUrl,
      onChooseFile = {
        playlistImportLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
      },
    )
  }

  if (musicRecognitionState !is MusicRecognitionUiState.Hidden) {
    YouTubeMusicRecognizerDialog(
      state = musicRecognitionState,
      onRetry = launchMusicRecognition,
      onPlayTrack = { tracks, index ->
        viewModel.playMusicTracks(tracks = tracks, startIndex = index, shuffle = false)
      },
      onSearchInMusic = { track ->
        isSearching = false
        viewModel.searchRecognizedSongInMusic(track)
      },
      onDismiss = viewModel::cancelMusicRecognition,
    )
  }

  uiState.downloadPickerVideo?.let { pickerVideo ->
    YouTubeDownloadQualityDialog(
      video = pickerVideo,
      qualities = uiState.downloadPickerQualities,
      isLoading = uiState.isLoadingDownloadPicker,
      errorMessage = uiState.downloadPickerError,
      onSelectQuality = { option ->
        viewModel.downloadVideoQuality(pickerVideo, option, uiState.downloadPickerCaptions)
        viewModel.closeDownloadPicker()
      },
      onRetry = { viewModel.openDownloadPicker(pickerVideo) },
      onDismiss = viewModel::closeDownloadPicker,
    )
  }

  uiState.verifyDialogUrl?.let { verifyUrl ->
    YouTubeVerifyWebViewDialog(
      url = verifyUrl,
      onDoneAndRetry = { viewModel.finishVerificationDialog(retryCurrentVideo = true) },
      onDismiss = { viewModel.finishVerificationDialog(retryCurrentVideo = false) },
    )
  }

  // Isolated In-Tab YouTube, Subscriptions Import/Export & SponsorBlock Options Dialog (scale + fade)
  YouTubeOptionsBottomSheet(
    visible = uiState.showSettingsSheet,
    isMusicHost = isMusicHost,
    config = config,
      subscriptionsCount = subscriptions.size,
      playlistsCount = playlists.size,
      hasMusicExportData = playlists.isNotEmpty() || uiState.musicHome?.likedSongs?.isNotEmpty() == true,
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
      onImportPlaylists = {
        viewModel.closeSettingsSheet()
        showImportPlaylistDialog = true
      },
      onExportPlaylists = {
        viewModel.closeSettingsSheet()
        playlistExportLauncher.launch("horizon_youtube_playlists.json")
      },
      onImportMusic = {
        viewModel.closeSettingsSheet()
        showImportPlaylistDialog = true
      },
      onExportMusic = {
        viewModel.closeSettingsSheet()
        musicExportLauncher.launch("horizon_youtube_music.json")
      },
      onClearHistory = {
        viewModel.clearHistory()
        viewModel.closeSettingsSheet()
      },
      onClearSubscriptions = {
        viewModel.clearSubscriptions()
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

  if (showSubscriptionsSheet) {
    YouTubeSubscriptionsPickerSheet(
      subscriptions = subscriptions,
      channelAvatars = uiState.channelAvatars,
      selectedChannelId = uiState.selectedSubscriptionChannelId,
      onSelectChannel = { channelId ->
        viewModel.selectSubscriptionChannelFilter(channelId)
        showSubscriptionsSheet = false
      },
      onUnsubscribe = { channelId ->
        viewModel.removeSubscription(channelId)
      },
      onDismiss = { showSubscriptionsSheet = false },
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
          AppTooltipIconButton(
            tooltipTitle = "Insert suggestion",
            tooltipDescription = "Copy suggestion into search box",
            onClick = { onSuggestionFill(suggestion) },
            modifier = Modifier.size(34.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.ArrowBackClassic,
              contentDescription = "Insert suggestion",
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
  visible: Boolean,
  isMusicHost: Boolean,
  config: YouTubeTabConfig,
  subscriptionsCount: Int,
  playlistsCount: Int,
  hasMusicExportData: Boolean,
  hasWatchHistory: Boolean,
  hasYouTubeSession: Boolean,
  onDismiss: () -> Unit,
  onUpdateConfig: ((YouTubeTabConfig) -> YouTubeTabConfig) -> Unit,
  onImportSubscriptions: () -> Unit,
  onExportSubscriptions: () -> Unit,
  onImportPlaylists: () -> Unit,
  onExportPlaylists: () -> Unit,
  onImportMusic: () -> Unit,
  onExportMusic: () -> Unit,
  onClearHistory: () -> Unit,
  onClearSubscriptions: () -> Unit,
  onOpenVerificationDialog: () -> Unit,
  onSignOutSession: () -> Unit,
  onSyncAccountSubscriptions: () -> Unit,
) {
  var showClearSubscriptionsConfirm by remember { mutableStateOf(false) }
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

  app.video.player.presentation.components.SmoothSettingsPanelDialog(
    visible = visible,
    onDismissRequest = onDismiss,
    floatingCard = true,
    containerColor = sheetBackdropColor,
  ) {
    CompositionLocalProvider(LocalKyantPlayerBackdrop provides sharedSheetBackdrop) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = if (isMusicHost) "YouTube Music Settings" else stringResource(R.string.youtube_options_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onDismiss) {
            Icon(imageVector = Icons.RoundedFilled.Close, contentDescription = "Close")
          }
        }
        HorizontalDivider(
          thickness = 0.75.dp,
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )
        LazyColumn(
          modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
          contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 22.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          item(key = "custom_instances_header", contentType = "header") {
          Text(
            text = "Fallback Backend Instances",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
        item(key = "custom_piped_url", contentType = "input") {
          OutlinedTextField(
            value = config.customPipedInstanceUrl,
            onValueChange = { url -> onUpdateConfig { it.copy(customPipedInstanceUrl = url) } },
            label = { Text("Custom Piped API URL (optional)") },
            placeholder = { Text("https://pipedapi.kavin.rocks") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
              if (config.customPipedInstanceUrl.isNotBlank()) {
                IconButton(onClick = { onUpdateConfig { it.copy(customPipedInstanceUrl = "") } }) {
                  Icon(Icons.RoundedFilled.Close, contentDescription = "Clear Piped URL")
                }
              }
            },
          )
        }
        item(key = "custom_invidious_url", contentType = "input") {
          OutlinedTextField(
            value = config.customInvidiousInstanceUrl,
            onValueChange = { url -> onUpdateConfig { it.copy(customInvidiousInstanceUrl = url) } },
            label = { Text("Custom Invidious URL (optional)") },
            placeholder = { Text("https://invidious.nerdvpn.de") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
              if (config.customInvidiousInstanceUrl.isNotBlank()) {
                IconButton(onClick = { onUpdateConfig { it.copy(customInvidiousInstanceUrl = "") } }) {
                  Icon(Icons.RoundedFilled.Close, contentDescription = "Clear Invidious URL")
                }
              }
            },
          )
        }
        item(key = "sb_section_divider", contentType = "divider") {
          YouTubeSettingsSectionDivider(title = "SponsorBlock")
        }
        item(key = "sb_enabled", contentType = "toggle") {
          YouTubeSettingsDividerBox {
            YouTubeToggleRow(
              title = "Enable SponsorBlock",
              subtitle = "Detect sponsors, self-promos, intros & interaction reminders",
              checked = config.sponsorBlockEnabled,
              onCheckedChange = { enabled -> onUpdateConfig { it.copy(sponsorBlockEnabled = enabled) } },
            )
          }
        }
        item(key = "sb_auto_skip", contentType = "toggle") {
          YouTubeSettingsDividerBox {
            YouTubeToggleRow(
              title = "Auto-skip SponsorBlock segments",
              subtitle = "Turn off to show a manual Skip button instead",
              checked = config.sponsorBlockAutoSkip,
              enabled = config.sponsorBlockEnabled,
              onCheckedChange = { auto -> onUpdateConfig { it.copy(sponsorBlockAutoSkip = auto) } },
            )
          }
        }
        if (!isMusicHost) {
          item(key = "sb_sponsor", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Skip Sponsors",
                checked = config.skipSponsor,
                enabled = config.sponsorBlockEnabled,
                onCheckedChange = { v -> onUpdateConfig { it.copy(skipSponsor = v) } },
              )
            }
          }
          item(key = "sb_promo", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Skip Self-Promotion & Reminders",
                checked = config.skipSelfPromo && config.skipInteraction,
                enabled = config.sponsorBlockEnabled,
                onCheckedChange = { v -> onUpdateConfig { it.copy(skipSelfPromo = v, skipInteraction = v) } },
              )
            }
          }
          item(key = "sb_intro_outro", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Skip Intros & Outros",
                checked = config.skipIntroOutro,
                enabled = config.sponsorBlockEnabled,
                onCheckedChange = { v -> onUpdateConfig { it.copy(skipIntroOutro = v) } },
              )
            }
          }
        }
        if (isMusicHost) {
          item(key = "sb_non_music", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Music Video: Skip Non-Music Intro/Outro",
                subtitle = "Skip dialogue skits & non-music sections (SponsorBlock music_offtopic)",
                checked = config.skipNonMusic,
                enabled = config.sponsorBlockEnabled,
                onCheckedChange = { v -> onUpdateConfig { it.copy(skipNonMusic = v) } },
              )
            }
          }
          item(key = "sb_auto_non_music_audio", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Auto-Skip Non-Music in Audio / Music Mode",
                subtitle = "Jump straight to the song when listening in Audio Mode",
                checked = config.autoSkipNonMusicInAudioMode,
                enabled = config.sponsorBlockEnabled && config.skipNonMusic,
                onCheckedChange = { v -> onUpdateConfig { it.copy(autoSkipNonMusicInAudioMode = v) } },
              )
            }
          }
        }
        item(key = "feed_section_divider", contentType = "divider") {
          YouTubeSettingsSectionDivider(title = if (isMusicHost) "Region & Lyrics" else "Feed & Playback")
        }
        if (!isMusicHost) {
          item(key = "show_shorts", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Show YouTube Shorts",
                subtitle = "Include vertical #shorts in Subscriptions, Search & Saved",
                checked = config.showShorts,
                onCheckedChange = { show -> onUpdateConfig { it.copy(showShorts = show) } },
              )
            }
          }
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
        if (!isMusicHost) {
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
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Remember selected quality",
                subtitle = "Automatically save your quality choice when switching quality in the player",
                checked = config.rememberQuality,
                onCheckedChange = { remember -> onUpdateConfig { it.copy(rememberQuality = remember) } },
              )
            }
          }
          item(key = "auto_subtitles", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Auto-show video subtitles",
                subtitle = "Automatically display captions when a YouTube video has subtitles (off lets you enable them manually)",
                checked = config.autoShowSubtitles,
                onCheckedChange = { show -> onUpdateConfig { it.copy(autoShowSubtitles = show) } },
              )
            }
          }
        }
        item(key = "auto_lyrics", contentType = "toggle") {
          YouTubeSettingsDividerBox {
            YouTubeToggleRow(
              title = "Sync lyrics for YouTube video & music",
              subtitle = "Automatically fetch and sync lyrics for YouTube songs and music videos",
              checked = config.autoSyncLyrics,
              onCheckedChange = { sync -> onUpdateConfig { it.copy(autoSyncLyrics = sync) } },
            )
          }
        }
        if (isMusicHost) {
          item(key = "audio_section_divider", contentType = "divider") {
            YouTubeSettingsSectionDivider(title = "Audio Quality")
          }
          item(key = "prefer_jiosaavn_320kbps", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "JioSaavn 320 kbps audio (YouTube Music)",
                subtitle = "Match YouTube Music songs on JioSaavn for 320 kbps AAC audio, with automatic YouTube fallback",
                checked = config.preferJioSaavn320kbps,
                onCheckedChange = { enabled -> onUpdateConfig { it.copy(preferJioSaavn320kbps = enabled) } },
              )
            }
          }
          item(key = "prefer_high_quality_yt_audio", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "High quality YouTube audio (Opus)",
                subtitle = "Prefer highest-bitrate Opus / audio streams for YouTube Music without a Premium account",
                checked = config.preferHighQualityYouTubeAudio,
                onCheckedChange = { enabled -> onUpdateConfig { it.copy(preferHighQualityYouTubeAudio = enabled) } },
              )
            }
          }
        }
        if (!isMusicHost) {
          item(key = "bg_section_divider", contentType = "divider") {
            YouTubeSettingsSectionDivider(title = "Background & Navigation")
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
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Open Watch Details & Description on tap",
                subtitle = "Shows description, quality options, and Up Next before playing",
                checked = config.askQualityOnPlay,
                onCheckedChange = { ask -> onUpdateConfig { it.copy(askQualityOnPlay = ask) } },
              )
            }
          }
          item(key = "show_description", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Show video description",
                subtitle = "Show or hide the description box in YouTube watch details",
                checked = config.showDescription,
                onCheckedChange = { show -> onUpdateConfig { it.copy(showDescription = show) } },
              )
            }
          }
          item(key = "autoplay_up_next", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "Auto-play Up Next queue",
                subtitle = "Queue related YouTube videos when starting playback",
                checked = config.autoPlayNext,
                onCheckedChange = { auto -> onUpdateConfig { it.copy(autoPlayNext = auto) } },
              )
            }
          }
          item(key = "back_button_exit", contentType = "toggle") {
            YouTubeSettingsDividerBox {
              YouTubeToggleRow(
                title = "YouTube back button & Back to close app",
                subtitle = "Hides bottom bar, shows top-left ← to return Home, and system Back exits app",
                checked = config.backButtonExitMode,
                onCheckedChange = { enabled -> onUpdateConfig { it.copy(backButtonExitMode = enabled) } },
              )
            }
          }
        }
        item(key = "data_section_divider", contentType = "divider") {
          YouTubeSettingsSectionDivider(title = "Library & Account")
        }
        if (!isMusicHost) {
          item(key = "subscriptions_actions", contentType = "actions") {
            val ytRetroPalette = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
            val ytBtnBorder: (Boolean) -> BorderStroke? = { enabledBtn ->
              ytRetroPalette?.let { p ->
                BorderStroke(if (enabledBtn) 2.5.dp else 1.5.dp, if (enabledBtn) p.border else p.border.copy(alpha = 0.55f))
              }
            }
            val ytBtnColors: @Composable (Boolean) -> ButtonColors = { enabledBtn ->
              if (ytRetroPalette != null) {
                ButtonDefaults.outlinedButtonColors(
                  containerColor = if (enabledBtn) ytRetroPalette.surfaceAlt else ytRetroPalette.surface,
                  contentColor = ytRetroPalette.ink,
                  disabledContainerColor = ytRetroPalette.surface,
                  disabledContentColor = ytRetroPalette.muted,
                )
              } else {
                ButtonDefaults.outlinedButtonColors()
              }
            }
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
                  border = ytBtnBorder(true) ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
                  colors = ytBtnColors(true),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(imageVector = Icons.RoundedFilled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.youtube_import_subs))
                }
                OutlinedButton(
                  onClick = onExportSubscriptions,
                  enabled = subscriptionsCount > 0,
                  border = ytBtnBorder(subscriptionsCount > 0) ?: ButtonDefaults.outlinedButtonBorder(enabled = subscriptionsCount > 0),
                  colors = ytBtnColors(subscriptionsCount > 0),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(imageVector = Icons.RoundedFilled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text(stringResource(R.string.youtube_export_subs))
                }
              }
              OutlinedButton(
                onClick = { showClearSubscriptionsConfirm = true },
                enabled = subscriptionsCount > 0,
                border = ytBtnBorder(subscriptionsCount > 0) ?: ButtonDefaults.outlinedButtonBorder(enabled = subscriptionsCount > 0),
                colors = ytBtnColors(subscriptionsCount > 0),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Icon(imageVector = Icons.RoundedFilled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Clear Subscriptions ($subscriptionsCount)")
              }
            }
          }
        }
        item(key = "playlists_actions", contentType = "actions") {
          val ytRetroPalette = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
          val ytBtnBorder: (Boolean) -> BorderStroke? = { enabledBtn ->
            ytRetroPalette?.let { p ->
              BorderStroke(if (enabledBtn) 2.5.dp else 1.5.dp, if (enabledBtn) p.border else p.border.copy(alpha = 0.55f))
            }
          }
          val ytBtnColors: @Composable (Boolean) -> ButtonColors = { enabledBtn ->
            if (ytRetroPalette != null) {
              ButtonDefaults.outlinedButtonColors(
                containerColor = if (enabledBtn) ytRetroPalette.surfaceAlt else ytRetroPalette.surface,
                contentColor = ytRetroPalette.ink,
                disabledContainerColor = ytRetroPalette.surface,
                disabledContentColor = ytRetroPalette.muted,
              )
            } else {
              ButtonDefaults.outlinedButtonColors()
            }
          }
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Playlists ($playlistsCount)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.primary,
            )
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = onImportPlaylists,
                border = ytBtnBorder(true) ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
                colors = ytBtnColors(true),
                modifier = Modifier.weight(1f),
              ) {
                Icon(imageVector = Icons.RoundedFilled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.youtube_import_playlists))
              }
              OutlinedButton(
                onClick = onExportPlaylists,
                enabled = playlistsCount > 0,
                border = ytBtnBorder(playlistsCount > 0) ?: ButtonDefaults.outlinedButtonBorder(enabled = playlistsCount > 0),
                colors = ytBtnColors(playlistsCount > 0),
                modifier = Modifier.weight(1f),
              ) {
                Icon(imageVector = Icons.RoundedFilled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.youtube_export_playlists))
              }
            }
          }
        }
        if (isMusicHost) {
          item(key = "youtube_music_actions", contentType = "actions") {
            val ytRetroPalette = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
            val ytBtnBorder: (Boolean) -> BorderStroke? = { enabledBtn ->
              ytRetroPalette?.let { p ->
                BorderStroke(if (enabledBtn) 2.5.dp else 1.5.dp, if (enabledBtn) p.border else p.border.copy(alpha = 0.55f))
              }
            }
            val ytBtnColors: @Composable (Boolean) -> ButtonColors = { enabledBtn ->
              if (ytRetroPalette != null) {
                ButtonDefaults.outlinedButtonColors(
                  containerColor = if (enabledBtn) ytRetroPalette.surfaceAlt else ytRetroPalette.surface,
                  contentColor = ytRetroPalette.ink,
                  disabledContainerColor = ytRetroPalette.surface,
                  disabledContentColor = ytRetroPalette.muted,
                )
              } else {
                ButtonDefaults.outlinedButtonColors()
              }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "YouTube Music",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = onImportMusic,
                  border = ytBtnBorder(true) ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
                  colors = ytBtnColors(true),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(imageVector = Icons.RoundedFilled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Import Music")
                }
                OutlinedButton(
                  onClick = onExportMusic,
                  enabled = hasMusicExportData,
                  border = ytBtnBorder(hasMusicExportData) ?: ButtonDefaults.outlinedButtonBorder(enabled = hasMusicExportData),
                  colors = ytBtnColors(hasMusicExportData),
                  modifier = Modifier.weight(1f),
                ) {
                  Icon(imageVector = Icons.RoundedFilled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Export Music")
                }
              }
            }
          }
        }
        item(key = "clear_history", contentType = "actions") {
          val ytRetroPalette = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
          val ytBtnBorder =
            ytRetroPalette?.let { p ->
              BorderStroke(if (hasWatchHistory) 2.5.dp else 1.5.dp, if (hasWatchHistory) p.border else p.border.copy(alpha = 0.55f))
            } ?: ButtonDefaults.outlinedButtonBorder(enabled = hasWatchHistory)
          val ytBtnColors =
            if (ytRetroPalette != null) {
              ButtonDefaults.outlinedButtonColors(
                containerColor = if (hasWatchHistory) ytRetroPalette.surfaceAlt else ytRetroPalette.surface,
                contentColor = ytRetroPalette.ink,
                disabledContainerColor = ytRetroPalette.surface,
                disabledContentColor = ytRetroPalette.muted,
              )
            } else {
              ButtonDefaults.outlinedButtonColors()
            }
          OutlinedButton(
            onClick = onClearHistory,
            enabled = hasWatchHistory,
            border = ytBtnBorder,
            colors = ytBtnColors,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Icon(imageVector = Icons.RoundedFilled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (isMusicHost) "Clear YouTube Music History" else stringResource(R.string.youtube_clear_history))
          }
        }
        item(key = "verification_session", contentType = "actions") {
          val ytRetroPalette = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
          val ytBtnBorder =
            ytRetroPalette?.let { p -> BorderStroke(2.5.dp, p.border) }
              ?: ButtonDefaults.outlinedButtonBorder(enabled = true)
          val ytBtnColors =
            if (ytRetroPalette != null) {
              ButtonDefaults.outlinedButtonColors(
                containerColor = ytRetroPalette.surfaceAlt,
                contentColor = ytRetroPalette.ink,
              )
            } else {
              ButtonDefaults.outlinedButtonColors()
            }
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
                border = ytBtnBorder,
                colors = ytBtnColors,
                modifier = Modifier.weight(1f),
              ) {
                Icon(imageVector = Icons.RoundedFilled.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (hasYouTubeSession) "YouTube Account" else "Sign in / Verify")
              }
              if (hasYouTubeSession) {
                OutlinedButton(
                  onClick = onSignOutSession,
                  border = ytBtnBorder,
                  colors = ytBtnColors,
                ) {
                  Text("Sign out", maxLines = 1)
                }
              }
            }
            if (hasYouTubeSession && !isMusicHost) {
              OutlinedButton(
                onClick = onSyncAccountSubscriptions,
                border = ytBtnBorder,
                colors = ytBtnColors,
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

  if (showClearSubscriptionsConfirm) {
    AlertDialog(
      onDismissRequest = { showClearSubscriptionsConfirm = false },
      title = { Text("Clear Subscriptions?") },
      text = {
        Text("Remove all $subscriptionsCount subscribed channel(s) and cached subscription feed items? You can re-import or sync from your YouTube account later.")
      },
      confirmButton = {
        TextButton(
          onClick = {
            showClearSubscriptionsConfirm = false
            onClearSubscriptions()
          },
        ) {
          Text("Clear", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearSubscriptionsConfirm = false }) {
          Text(stringResource(R.string.generic_cancel))
        }
      },
    )
  }
}

@Composable
private fun YouTubeSettingsSectionDivider(title: String) {
  val retro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  Column(
    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    HorizontalDivider(
      thickness = if (retro != null) 1.5.dp else 1.dp,
      color = retro?.border?.copy(alpha = 0.55f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
    )
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = retro?.primary ?: MaterialTheme.colorScheme.primary,
    )
  }
}

@Composable
private fun YouTubeSettingsDividerBox(content: @Composable () -> Unit) {
  val style = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val shape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.controlCornerRadius)
    else -> RoundedCornerShape(14.dp)
  }
  val bg = retro?.surfaceAlt ?: sig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
  val border = when {
    retro != null -> BorderStroke(1.5.dp, retro.border)
    sig != null -> BorderStroke(1.dp, sig.border.copy(alpha = 0.55f))
    else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
  }
  Surface(
    shape = shape,
    color = bg,
    border = border,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
      content()
    }
  }
}

@Composable
private fun FeedHeaderPreamble(
  banner: String?,
  isSubscriptionsTab: Boolean,
  subscriptions: List<app.video.player.data.youtube.YouTubeChannelSubscription>,
  channelAvatars: Map<String, String> = emptyMap(),
  selectedSubscriptionChannelId: String?,
  channelContentMode: YouTubeChannelContentMode = YouTubeChannelContentMode.VIDEOS,
  activeSearchLabel: String,
  selectedCategory: YouTubeFeedCategory,
  config: app.video.player.data.youtube.YouTubeTabConfig,
  onDismissBanner: () -> Unit,
  onSelectChannel: (String?) -> Unit,
  onRemoveChannel: (String) -> Unit = {},
  onSelectChannelContentMode: (YouTubeChannelContentMode) -> Unit = {},
  onOpenSettings: () -> Unit,
  horizontalPadding: androidx.compose.ui.unit.Dp = 0.dp,
) {
  val reduceMotion = app.video.player.ui.theme.AppMotion.shouldReduceMotion()
  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    AnimatedVisibility(
      visible = banner != null,
      enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(160)) + expandVertically(tween(180)),
      exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)) + shrinkVertically(tween(150)),
    ) {
      if (banner != null) {
        YouTubeStatusBanner(banner = banner, onDismiss = onDismissBanner)
      }
    }

    val showChannelModeToggle =
      isSubscriptionsTab && !selectedSubscriptionChannelId.isNullOrBlank() && activeSearchLabel.isBlank()

    AnimatedVisibility(
      visible = activeSearchLabel.isNotBlank() || showChannelModeToggle,
      enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(160)) + expandVertically(tween(180)),
      exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(120)) + shrinkVertically(tween(150)),
    ) {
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
          val selectedChannel = subscriptions.firstOrNull { it.channelId == selectedSubscriptionChannelId }
          YouTubeGlassPillButton(
            text = "All (${subscriptions.size})",
            icon = Icons.RoundedFilled.ArrowBackClassic,
            onClick = { onSelectChannel(null) },
            modifier = Modifier.height(32.dp),
          )
          if (selectedChannel != null) {
            YouTubeGlassPillButton(
              text = selectedChannel.name,
              highlighted = true,
              onClick = {},
              modifier = Modifier.height(32.dp),
            )
          }
          YouTubeChannelContentMode.entries.forEach { mode ->
            YouTubeGlassPillButton(
              text = mode.title,
              highlighted = channelContentMode == mode,
              onClick = { onSelectChannelContentMode(mode) },
              modifier = Modifier.height(32.dp),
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
  val style = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val dashedSig = sig?.takeIf { it.useDashedBorders }
  val borderScale = app.video.player.ui.liquidglass.rememberSurfaceBorderScale()
  val hasShadow = retro != null || sig?.hardShadowColor != null
  val bannerCorner = when {
    retro != null -> 0.dp
    sig != null -> sig.controlCornerRadius
    else -> 14.dp
  }
  val bannerShape = RoundedCornerShape(bannerCorner)
  val iconCorner = when {
    retro != null -> 0.dp
    sig != null -> (sig.controlCornerRadius * 0.55f).coerceAtLeast(3.dp)
    else -> 999.dp
  }
  val iconShape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(iconCorner)
    else -> CircleShape
  }
  val dismissCorner = iconCorner
  val dismissShape = iconShape
  val shadowMod = when {
    retro != null -> Modifier.retroHardShadow(style, offset = 2.dp)
    sig?.hardShadowColor != null ->
      Modifier.neoBrutalShadow(style, offset = 2.dp, cornerRadius = bannerCorner)
    else -> Modifier
  }
  val bannerBorder = when {
    retro != null -> BorderStroke(2.dp, retro.border)
    dashedSig != null -> null
    sig != null -> sig.toBorderStroke(borderScale)
    borderScale > 0f -> BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f * borderScale))
    else -> null
  }
  val dismissBorder = when {
    retro != null -> BorderStroke(1.5.dp, retro.border)
    dashedSig != null -> null
    sig != null && (!sig.borderRespectsScale || borderScale > 0f) ->
      BorderStroke(
        if (!sig.borderRespectsScale) 1.25.dp else 1.dp,
        sig.border.copy(alpha = if (sig.borderRespectsScale) (sig.border.alpha * borderScale).coerceIn(0f, 1f) else sig.border.alpha),
      )
    sig == null && borderScale > 0f ->
      BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f * borderScale))
    else -> null
  }
  val isErrorBanner = remember(banner) {
    val lower = banner.lowercase()
    lower.contains("fail") || lower.contains("unable") || lower.contains("error") || lower.contains("required") || lower.contains("invalid")
  }
  val badgeColor = when {
    isErrorBanner -> MaterialTheme.colorScheme.error
    retro != null -> retro.primary
    sig != null -> sig.primary
    else -> MaterialTheme.colorScheme.primary
  }
  val badgeInk = when {
    isErrorBanner -> MaterialTheme.colorScheme.onError
    retro != null -> retro.onPrimary
    sig != null -> sig.onPrimary
    else -> MaterialTheme.colorScheme.onPrimary
  }
  val inkColor = retro?.ink ?: sig?.ink ?: MaterialTheme.colorScheme.onSecondaryContainer

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .then(if (hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
      .then(shadowMod)
      .clip(bannerShape)
      .background(
        retro?.surfaceAlt ?: sig?.surfaceAlt ?: MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f),
        bannerShape,
      )
      .then(Modifier.softClayHighlight(style, cornerRadius = bannerCorner))
      .then(
        when {
          dashedSig != null -> Modifier.voidDashedBorder(
            enabled = true,
            color = if (isErrorBanner) MaterialTheme.colorScheme.error else dashedSig.border.copy(
              alpha = if (dashedSig.borderRespectsScale) (dashedSig.border.alpha * borderScale).coerceIn(0f, 1f) else dashedSig.border.alpha,
            ),
            cornerRadius = bannerCorner,
            strokeWidth = dashedSig.borderWidth,
          )
          bannerBorder != null -> Modifier.border(bannerBorder, bannerShape)
          else -> Modifier
        },
      )
      .padding(horizontal = 10.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
      Box(
        modifier = Modifier
          .size(22.dp)
          .clip(iconShape)
          .background(badgeColor, iconShape)
          .then(
            if (retro != null) Modifier.border(1.5.dp, retro.border, iconShape)
            else Modifier,
          ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (isErrorBanner) Icons.RoundedFilled.Warning else Icons.RoundedFilled.Check,
          contentDescription = null,
          tint = badgeInk,
          modifier = Modifier.size(13.dp),
        )
      }
      Text(
        text = banner,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = inkColor,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Box(
        modifier = Modifier
          .then(if (hasShadow) Modifier.padding(end = 1.dp, bottom = 1.dp) else Modifier)
          .then(
            when {
              retro != null -> Modifier.retroHardShadow(style, offset = 1.dp)
              sig?.hardShadowColor != null ->
                Modifier.neoBrutalShadow(style, offset = 1.dp, cornerRadius = dismissCorner)
              else -> Modifier
            },
          )
          .clip(dismissShape)
          .background(retro?.surface ?: sig?.surface ?: MaterialTheme.colorScheme.surface, dismissShape)
          .then(
            when {
              dashedSig != null -> Modifier.voidDashedBorder(
                enabled = true,
                color = dashedSig.border.copy(
                  alpha = if (dashedSig.borderRespectsScale) (dashedSig.border.alpha * borderScale).coerceIn(0f, 1f) else dashedSig.border.alpha,
                ),
                cornerRadius = dismissCorner,
                strokeWidth = 0.9.dp,
                dashLength = 3.dp,
                gapLength = 2.dp,
              )
              dismissBorder != null -> Modifier.border(dismissBorder, dismissShape)
              else -> Modifier
            },
          )
          .clickable(onClick = onDismiss)
          .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stringResource(R.string.youtube_dismiss),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.Bold,
          color = inkColor,
          maxLines = 1,
        )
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
      YouTubeGlassPillButton(
        text = label,
        onClick = onLoadMore,
      )
    }
  }
}

private val PLAYLIST_DIGIT_REGEX = Regex("""\d+""")

private enum class YouTubePlaylistFilter(val label: String) {
  ALL("All"),
  YOUTUBE("YouTube"),
  CUSTOM("Custom"),
}

@Composable
private fun YouTubePlaylistsOverviewContent(
  playlists: List<YouTubePlaylist>,
  hasYouTubeSession: Boolean,
  isSyncing: Boolean,
  statusBanner: String?,
  viewMode: YouTubeViewMode,
  topClearance: androidx.compose.ui.unit.Dp,
  bottomClearance: androidx.compose.ui.unit.Dp,
  onDismissBanner: () -> Unit,
  onOpenSettings: () -> Unit,
  onCreatePlaylist: () -> Unit,
  onImportPlaylists: () -> Unit,
  onExportPlaylists: () -> Unit,
  onSyncAccountPlaylists: () -> Unit,
  onOpenPlaylist: (YouTubePlaylist) -> Unit,
  onPlayPlaylist: (YouTubePlaylist) -> Unit,
  onDeletePlaylist: (String) -> Unit,
) {
  var selectedFilter by rememberSaveable { mutableStateOf(YouTubePlaylistFilter.ALL) }
  val filteredPlaylists =
    remember(playlists, selectedFilter) {
      when (selectedFilter) {
        YouTubePlaylistFilter.ALL -> playlists
        YouTubePlaylistFilter.YOUTUBE -> playlists.filter { it.isFromAccount }
        YouTubePlaylistFilter.CUSTOM -> playlists.filter { !it.isFromAccount }
      }
    }
  val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
  val isGrid = viewMode == YouTubeViewMode.GRID

  val headerSection: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      if (!statusBanner.isNullOrBlank()) {
        YouTubeStatusBanner(banner = statusBanner, onDismiss = onDismissBanner)
      }

      if (isSyncing) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          Text(
            text = "Syncing playlists...",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (playlists.isNotEmpty()) {
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 32.dp) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            items(YouTubePlaylistFilter.entries, key = { it.name }, contentType = { "yt_pl_filter_chip" }) { filter ->
              val selected = selectedFilter == filter
              val count =
                when (filter) {
                  YouTubePlaylistFilter.ALL -> playlists.size
                  YouTubePlaylistFilter.YOUTUBE -> playlists.count { it.isFromAccount }
                  YouTubePlaylistFilter.CUSTOM -> playlists.count { !it.isFromAccount }
                }
              FilterChip(
                selected = selected,
                onClick = { selectedFilter = filter },
                shape = CircleShape,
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
                    text = "${filter.label} ($count)",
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
    }
  }

  val emptySection: @Composable () -> Unit = {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 16.dp),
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
        text = if (playlists.isEmpty()) "No playlists yet" else "No ${selectedFilter.label.lowercase()} playlists",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "Create a custom playlist, import from a URL or file, or sync your YouTube account playlists.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }

  if (isGrid && filteredPlaylists.isNotEmpty()) {
    LazyVerticalGrid(
      columns = if (isTablet) GridCells.Adaptive(minSize = 230.dp) else GridCells.Fixed(2),
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 14.dp,
          end = 14.dp,
          top = topClearance + 8.dp,
          bottom = bottomClearance,
        ),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(span = { GridItemSpan(maxLineSpan) }, key = "playlist_header", contentType = "yt_pl_header") {
        headerSection()
      }
      gridItems(filteredPlaylists, key = { it.playlistId }, contentType = { "yt_playlist_grid" }) { playlist ->
        YouTubePlaylistGridCard(
          playlist = playlist,
          compact = true,
          onClick = { onOpenPlaylist(playlist) },
          onPlayClick = if (playlist.videos.isNotEmpty()) ({ onPlayPlaylist(playlist) }) else null,
        )
      }
    }
  } else {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 14.dp,
          end = 14.dp,
          top = topClearance + 8.dp,
          bottom = bottomClearance,
        ),
      verticalArrangement = Arrangement.spacedBy(if (viewMode == YouTubeViewMode.CARD) 14.dp else 10.dp),
    ) {
      item(key = "playlist_header", contentType = "yt_pl_header") {
        headerSection()
      }
      if (filteredPlaylists.isEmpty()) {
        item(key = "playlist_empty", contentType = "yt_pl_empty") {
          emptySection()
        }
      } else {
        items(
          filteredPlaylists,
          key = { it.playlistId },
          contentType = { if (viewMode == YouTubeViewMode.CARD) "yt_playlist_card" else "yt_playlist_row" },
        ) { playlist ->
          if (viewMode == YouTubeViewMode.CARD) {
            YouTubePlaylistGridCard(
              playlist = playlist,
              compact = false,
              onClick = { onOpenPlaylist(playlist) },
              onPlayClick = if (playlist.videos.isNotEmpty()) ({ onPlayPlaylist(playlist) }) else null,
              onDeleteClick = if (!playlist.isFromAccount) ({ onDeletePlaylist(playlist.playlistId) }) else null,
            )
          } else {
            YouTubePlaylistRowCard(
              playlist = playlist,
              onOpen = { onOpenPlaylist(playlist) },
              onPlay = if (playlist.videos.isNotEmpty()) ({ onPlayPlaylist(playlist) }) else null,
              onDelete = if (!playlist.isFromAccount) ({ onDeletePlaylist(playlist.playlistId) }) else null,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun YouTubePlaylistRowCard(
  playlist: YouTubePlaylist,
  onOpen: () -> Unit,
  onPlay: (() -> Unit)? = null,
  onDelete: (() -> Unit)?,
) {
  val shape = RoundedCornerShape(18.dp)
  val accentColor =
    if (playlist.isFromAccount) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.secondary
    }
  val isNarrowPhone = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
  val cover = playlist.thumbnailUrl.ifBlank { playlist.videos.firstOrNull()?.thumbnailUrl.orEmpty() }
  val countText =
    playlist.videoCountText.ifBlank {
      if (playlist.videos.size == 1) "1 video" else "${playlist.videos.size} videos"
    }
  val sourceText = if (playlist.channelName.isNotBlank()) playlist.channelName else if (playlist.isFromAccount) "YouTube" else "Custom"

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
        .border(0.75.dp, accentColor.copy(alpha = 0.24f), shape)
        .clickable(onClick = onOpen)
        .padding(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
          modifier =
            Modifier
              .width(if (isNarrowPhone) 90.dp else 104.dp)
              .height(4.dp)
              .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
              .background(accentColor.copy(alpha = 0.34f)),
        )
        Box(
          modifier =
            Modifier
              .width(if (isNarrowPhone) 108.dp else 124.dp)
              .aspectRatio(16f / 9f)
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHighest),
          contentAlignment = Alignment.Center,
        ) {
          if (cover.isNotBlank()) {
            RemoteImage(
              url = cover,
              contentDescription = playlist.title,
              contentScale = ContentScale.Crop,
              maxDimensionPx = 360,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              imageVector = Icons.RoundedFilled.PlaylistPlay,
              contentDescription = null,
              tint = accentColor,
              modifier = Modifier.size(28.dp),
            )
          }
          Box(
            modifier =
              Modifier
                .align(Alignment.BottomEnd)
                .padding(5.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.PlaylistPlay,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
              )
              Text(
                text = PLAYLIST_DIGIT_REGEX.find(countText)?.value ?: "${playlist.videos.size}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        Surface(
          shape = CircleShape,
          color = accentColor.copy(alpha = 0.16f),
        ) {
          Text(
            text = if (playlist.isFromAccount) "YouTube Playlist" else "Custom Collection",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
          )
        }
        Text(
          text = playlist.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "$sourceText • $countText",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (onPlay != null) {
          Surface(
            onClick = onPlay,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            modifier = Modifier.size(34.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.PlayArrow,
                contentDescription = "Play playlist",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
        if (onDelete != null) {
          AppTooltipIconButton(
            tooltipTitle = "Delete playlist",
            tooltipDescription = "Remove this custom playlist",
            onClick = onDelete,
            modifier = Modifier.size(32.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Delete,
              contentDescription = "Delete playlist",
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
          }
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
  viewMode: YouTubeViewMode = YouTubeViewMode.LIST,
  topClearance: androidx.compose.ui.unit.Dp,
  bottomClearance: androidx.compose.ui.unit.Dp,
  onBack: () -> Unit,
  onPlayAll: (Int) -> Unit,
  onShufflePlay: () -> Unit,
  onRefresh: () -> Unit,
  onMoreVideo: (YouTubeVideoItem) -> Unit,
  onDownloadVideo: (YouTubeVideoItem) -> Unit,
  onAudioVideo: (YouTubeVideoItem) -> Unit,
  onToggleSave: (YouTubeVideoItem) -> Unit,
  onRemoveVideo: (YouTubeVideoItem) -> Unit,
  onDeletePlaylist: () -> Unit,
) {
  var episodeQuery by rememberSaveable(playlist.playlistId) { mutableStateOf("") }
  val savedVideoIds = remember(savedVideos) { savedVideos.mapTo(HashSet()) { it.videoId } }
  val filteredItems =
    remember(playlist.videos, episodeQuery) {
      val q = episodeQuery.trim()
      val indexed = playlist.videos.mapIndexed { idx, video -> idx to video }
      if (q.isBlank()) {
        indexed
      } else {
        indexed.filter { (_, v) ->
          v.title.contains(q, ignoreCase = true) || v.channelName.contains(q, ignoreCase = true)
        }
      }
    }
  val cover = playlist.thumbnailUrl.ifBlank { playlist.videos.firstOrNull()?.thumbnailUrl.orEmpty() }
  val countText =
    playlist.videoCountText.ifBlank {
      if (playlist.videos.size == 1) "1 video" else "${playlist.videos.size} videos"
    }
  val heroShape = RoundedCornerShape(22.dp)
  val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
  val isGrid = viewMode == YouTubeViewMode.GRID

  val detailHeaderSection: @Composable () -> Unit = {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(heroShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.64f))
            .background(
              Brush.radialGradient(
                colors =
                  listOf(
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                    Color.Transparent,
                  ),
              ),
            ).border(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f), heroShape)
            .padding(14.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Surface(
              onClick = onBack,
              shape = CircleShape,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
              border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
              modifier = Modifier.size(34.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.RoundedFilled.ArrowBack,
                  contentDescription = stringResource(R.string.back),
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
            ) {
              Text(
                text = if (playlist.isFromAccount) "YOUTUBE • $countText" else "CUSTOM • $countText",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
              )
            }
            Spacer(Modifier.weight(1f))
            if (isLoading) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .width(120.dp)
                  .aspectRatio(16f / 9f)
                  .clip(RoundedCornerShape(14.dp))
                  .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                  .border(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
              contentAlignment = Alignment.Center,
            ) {
              if (cover.isNotBlank()) {
                RemoteImage(
                  url = cover,
                  contentDescription = playlist.title,
                  contentScale = ContentScale.Crop,
                  maxDimensionPx = 420,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Icon(
                  imageVector = Icons.RoundedFilled.PlaylistPlay,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(32.dp),
                )
              }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = playlist.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              if (playlist.channelName.isNotBlank()) {
                Text(
                  text = playlist.channelName,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (playlist.videos.isNotEmpty()) {
              Button(
                onClick = { onPlayAll(0) },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                  ),
                modifier = Modifier.heightIn(min = 36.dp),
              ) {
                Icon(imageVector = Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play All", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
              }
              YouTubeGlassPillButton(
                text = "Shuffle",
                icon = Icons.RoundedFilled.Shuffle,
                onClick = onShufflePlay,
              )
            }
            if (playlist.isFromAccount) {
              YouTubeGlassPillButton(
                text = "Refresh",
                icon = Icons.RoundedFilled.Refresh,
                onClick = onRefresh,
              )
            } else {
              YouTubeGlassPillButton(
                text = "Delete Playlist",
                icon = Icons.RoundedFilled.Delete,
                onClick = onDeletePlaylist,
              )
            }
          }
        }
      }

      if (playlist.videos.size > 4) {
        OutlinedTextField(
          value = episodeQuery,
          onValueChange = { episodeQuery = it },
          placeholder = { Text("Filter episodes or titles…") },
          leadingIcon = { Icon(Icons.RoundedFilled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
          trailingIcon = {
            if (episodeQuery.isNotEmpty()) {
              AppTooltipIconButton(
                tooltipTitle = "Clear filter",
                tooltipDescription = "Reset episode filter search",
                onClick = { episodeQuery = "" },
              ) {
                Icon(Icons.RoundedFilled.Close, contentDescription = "Clear filter", modifier = Modifier.size(18.dp))
              }
            }
          },
          singleLine = true,
          shape = CircleShape,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }

  val loadingBlock: @Composable () -> Unit = {
    Box(
      modifier = Modifier.fillMaxWidth().padding(32.dp),
      contentAlignment = Alignment.Center,
    ) {
      CircularProgressIndicator()
    }
  }

  val emptyBlock: @Composable () -> Unit = {
    Text(
      text =
        when {
          episodeQuery.isNotBlank() -> "No episodes matched \"$episodeQuery\"."
          playlist.isFromAccount -> "No playable videos loaded for this YouTube playlist."
          else -> "No videos added yet. Open any video and tap Playlist to add it here."
        },
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(16.dp),
    )
  }

  if (isGrid && filteredItems.isNotEmpty()) {
    LazyVerticalGrid(
      columns = if (isTablet) GridCells.Adaptive(minSize = 245.dp) else GridCells.Fixed(2),
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 12.dp,
          end = 12.dp,
          top = topClearance + 8.dp,
          bottom = bottomClearance,
        ),
      horizontalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 10.dp),
      verticalArrangement = Arrangement.spacedBy(if (isTablet) 12.dp else 10.dp),
    ) {
      item(span = { GridItemSpan(maxLineSpan) }, key = "playlist_detail_header") {
        detailHeaderSection()
      }
      gridItems(
        items = filteredItems,
        key = { (idx, video) -> "${playlist.playlistId}_${video.videoId}_$idx" },
        contentType = { "playlist_video_grid" },
      ) { (idx, video) ->
        val isSaved = video.videoId in savedVideoIds
        YouTubeVideoCard(
          video = video,
          isSaved = isSaved,
          compact = true,
          channelAvatarUrl = channelAvatars[video.channelId],
          watchProgress = watchProgress[video.videoId],
          onClick = { onPlayAll(idx) },
          onMoreClick = { onMoreVideo(video) },
          onToggleSave = { onToggleSave(video) },
          onDownloadClick = { onDownloadVideo(video) },
          onAudioClick = { onAudioVideo(video) },
        )
      }
    }
  } else {
    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      contentPadding =
        PaddingValues(
          start = 14.dp,
          end = 14.dp,
          top = topClearance + 8.dp,
          bottom = bottomClearance,
        ),
      verticalArrangement = Arrangement.spacedBy(if (viewMode == YouTubeViewMode.CARD) 14.dp else 10.dp),
    ) {
      item(key = "playlist_detail_header") {
        detailHeaderSection()
      }

      if (isLoading && playlist.videos.isEmpty()) {
        item(key = "playlist_loading") {
          loadingBlock()
        }
      } else if (filteredItems.isEmpty()) {
        item(key = "playlist_detail_empty") {
          emptyBlock()
        }
      } else {
        items(
          items = filteredItems,
          key = { (idx, video) -> "${playlist.playlistId}_${video.videoId}_$idx" },
          contentType = { if (viewMode == YouTubeViewMode.CARD) "playlist_video_card" else "playlist_video_row" },
        ) { (idx, video) ->
          val isSaved = video.videoId in savedVideoIds
          if (viewMode == YouTubeViewMode.CARD) {
            YouTubeVideoCard(
              video = video,
              isSaved = isSaved,
              compact = false,
              channelAvatarUrl = channelAvatars[video.channelId],
              watchProgress = watchProgress[video.videoId],
              onClick = { onPlayAll(idx) },
              onMoreClick = { onMoreVideo(video) },
              onToggleSave = { onToggleSave(video) },
              onDownloadClick = { onDownloadVideo(video) },
              onAudioClick = { onAudioVideo(video) },
            )
          } else {
            YouTubePlaylistEpisodeCard(
              index = idx,
              video = video,
              isSaved = isSaved,
              channelAvatarUrl = channelAvatars[video.channelId],
              watchProgress = watchProgress[video.videoId],
              canRemove = !playlist.isFromAccount,
              onPlay = { onPlayAll(idx) },
              onDownload = { onDownloadVideo(video) },
              onAudio = { onAudioVideo(video) },
              onToggleSave = { onToggleSave(video) },
              onMore = { onMoreVideo(video) },
              onRemove = { onRemoveVideo(video) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun YouTubePlaylistEpisodeCard(
  index: Int,
  video: YouTubeVideoItem,
  isSaved: Boolean,
  channelAvatarUrl: String?,
  watchProgress: app.video.player.data.youtube.YouTubeWatchProgress?,
  canRemove: Boolean,
  onPlay: () -> Unit,
  onDownload: () -> Unit,
  onAudio: () -> Unit,
  onToggleSave: () -> Unit,
  onMore: () -> Unit,
  onRemove: () -> Unit,
) {
  val shape = RoundedCornerShape(18.dp)
  val isNarrowPhone = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.56f))
        .border(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)
        .clickable(onClick = onPlay)
        .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .width(if (isNarrowPhone) 120.dp else 138.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
      ) {
        RemoteImage(
          url = video.thumbnailUrl,
          contentDescription = video.title,
          contentScale = ContentScale.Crop,
          maxDimensionPx = 512,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier
              .align(Alignment.TopStart)
              .padding(5.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.72f))
              .padding(horizontal = 7.dp, vertical = 2.dp),
        ) {
          Text(
            text = String.format(java.util.Locale.US, "%02d", index + 1),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold,
          )
        }
        if (video.isMembersOnly) {
          YouTubeMembersOnlyBadge(
            modifier = Modifier.align(Alignment.TopStart).padding(5.dp),
          )
        }
        val badge =
          when {
            video.isLive -> "LIVE"
            video.isUpcoming -> "UPCOMING"
            else -> video.durationText
          }
        if (badge.isNotBlank()) {
          YouTubeDurationBadge(
            durationText = badge,
            isLive = video.isLive,
            isUpcoming = video.isUpcoming,
            modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
          )
        }
        YouTubeThumbnailProgressBar(
          watchProgress = watchProgress,
          modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = video.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          YouTubeChannelAvatar(
            name = video.channelName,
            channelId = video.channelId,
            avatarUrl = channelAvatarUrl ?: video.channelAvatarUrl,
            size = 18.dp,
          )
          Text(
            text = video.channelName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        val timeOrStatus = if (video.isUpcoming && video.upcomingText.isNotBlank()) video.upcomingText else video.uploadedText
        val meta = listOf(video.viewCountText, timeOrStatus).filter { it.isNotBlank() }.distinct().joinToString(" • ")
        if (meta.isNotBlank()) {
          Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        YouTubeCardActionPill(
          icon = Icons.RoundedFilled.Download,
          label = "Download",
          contentDescription = "Download",
          accentTint = MaterialTheme.colorScheme.secondary,
          active = true,
          compact = false,
          onClick = onDownload,
        )
        YouTubeCardActionPill(
          icon = Icons.RoundedFilled.Headset,
          label = "Audio",
          contentDescription = "Audio Mode",
          compact = false,
          onClick = onAudio,
        )
        YouTubeCardActionPill(
          icon = Icons.RoundedFilled.Bookmark,
          label = if (isSaved) "Saved" else "Save",
          contentDescription = if (isSaved) "Saved" else "Save",
          accentTint = MaterialTheme.colorScheme.primary,
          active = isSaved,
          compact = false,
          onClick = onToggleSave,
        )
      }
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (canRemove) {
          YouTubeCardActionPill(
            icon = Icons.RoundedFilled.Close,
            label = null,
            contentDescription = "Remove from playlist",
            accentTint = MaterialTheme.colorScheme.error,
            compact = true,
            onClick = onRemove,
          )
        }
        YouTubeCardActionPill(
          icon = Icons.RoundedFilled.MoreVert,
          label = null,
          contentDescription = "Watch details & quality",
          compact = false,
          onClick = onMore,
        )
      }
    }
  }
}

@Composable
private fun SwipeToQueueCard(
  modifier: Modifier = Modifier,
  onSwipeRightPlayNext: () -> Unit,
  onSwipeLeftAddToQueue: () -> Unit,
  content: @Composable () -> Unit,
) {
  // Horizontal swipe-to-Play-Next / Add-to-Queue disabled on YouTube video posters per user preference.
  Box(modifier = modifier.fillMaxWidth()) {
    content()
  }
}

@Composable
private fun YouTubeDownloadsContent(
  downloads: List<AppDownload>,
  statusBanner: String?,
  viewMode: YouTubeViewMode = YouTubeViewMode.LIST,
  listState: androidx.compose.foundation.lazy.LazyListState,
  topClearance: androidx.compose.ui.unit.Dp,
  bottomClearance: androidx.compose.ui.unit.Dp,
  isMusicScope: Boolean = false,
  onDismissBanner: () -> Unit,
  onPlay: (AppDownload) -> Unit,
  onPause: (AppDownload) -> Unit,
  onResume: (AppDownload) -> Unit,
  onRetry: (AppDownload) -> Unit,
  onCancel: (AppDownload) -> Unit,
  onDelete: (AppDownload) -> Unit,
) {
  val activeCount = remember(downloads) { downloads.count { it.isActive } }
  val pausedCount = remember(downloads) { downloads.count { it.isPaused } }
  val readyCount = remember(downloads) { downloads.count { it.isCompleted } }
  val totalStoredBytes = remember(downloads) { downloads.filter { it.isCompleted }.sumOf { it.entity.totalBytes.coerceAtLeast(0L) } }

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
    verticalArrangement = Arrangement.spacedBy(if (viewMode == YouTubeViewMode.CARD) 14.dp else 10.dp),
  ) {
    if (!statusBanner.isNullOrBlank()) {
      item(key = "downloads_banner") {
        YouTubeStatusBanner(banner = statusBanner, onDismiss = onDismissBanner)
      }
    }
    if (downloads.isNotEmpty()) {
      item(key = "downloads_summary") {
        val summary =
          buildString {
            append("$readyCount offline ready")
            if (activeCount > 0) append(" • $activeCount active")
            if (pausedCount > 0) append(" • $pausedCount paused")
            if (totalStoredBytes > 0L) append(" • ${formatBytes(totalStoredBytes)}")
          }
        Text(
          text = summary,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (downloads.isEmpty()) {
      item(key = "downloads_empty") {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Download,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.secondary,
          )
          Text(
            text = if (isMusicScope) "No audio downloads yet" else "No downloads yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text =
              if (isMusicScope) {
                "Audio tracks downloaded from YouTube Music will appear here."
              } else {
                "Videos downloaded from YouTube will appear here."
              },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(downloads, key = { "yt_dl_${it.id}" }, contentType = { "yt_dl_row" }) { item ->
        YouTubeDownloadingRow(
          download = item,
          onPlay = { onPlay(item) },
          onPause = { onPause(item) },
          onResume = { onResume(item) },
          onRetry = { onRetry(item) },
          onCancel = { onCancel(item) },
          onDelete = { onDelete(item) },
        )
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
  isMusicScope: Boolean = false,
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
          text = if (isMusicScope) "No disliked songs yet" else "No disliked videos yet",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            if (isMusicScope) {
              "Songs marked \"Not recommended next time\" in YouTube Music appear here so you can restore them anytime."
            } else {
              "Videos marked disliked in the YouTube tab appear here separately from YouTube Music."
            },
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
        selectedSubscriptionChannelId = null,
        activeSearchLabel = "",
        selectedCategory = YouTubeFeedCategory.DISLIKED,
        config = config,
        onDismissBanner = onDismissBanner,
        onSelectChannel = {},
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
        YouTubeGlassPillButton(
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
    AppTooltipIconButton(
      tooltipTitle = "Recommend next time",
      tooltipDescription = "Restore and mark song as liked in recommendations",
      onClick = onLike,
    ) {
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
    (slideInHorizontally(animationSpec = tween(340, easing = FastOutSlowInEasing)) { it / 3 } +
      fadeIn(animationSpec = tween(280, easing = FastOutSlowInEasing)))
      .togetherWith(
        slideOutHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing)) { -it / 4 } +
          fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)),
      )
  } else {
    (slideInHorizontally(animationSpec = tween(340, easing = FastOutSlowInEasing)) { -it / 3 } +
      fadeIn(animationSpec = tween(280, easing = FastOutSlowInEasing)))
      .togetherWith(
        slideOutHorizontally(animationSpec = tween(300, easing = FastOutSlowInEasing)) { it / 4 } +
          fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing)),
      )
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YouTubeSubscriptionsPickerSheet(
  subscriptions: List<app.video.player.data.youtube.YouTubeChannelSubscription>,
  channelAvatars: Map<String, String>,
  selectedChannelId: String?,
  onSelectChannel: (String?) -> Unit,
  onUnsubscribe: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var query by rememberSaveable { mutableStateOf("") }
  val filteredSubscriptions =
    remember(subscriptions, query) {
      val q = query.trim()
      if (q.isEmpty()) subscriptions
      else subscriptions.filter { it.name.contains(q, ignoreCase = true) }
    }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
  ) {
    app.video.player.presentation.components.SmoothSheetContent(placeholderMinHeight = 360.dp) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(max = 580.dp)
          .padding(horizontal = 16.dp)
          .padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Subscriptions (${subscriptions.size})",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
        TextButton(onClick = onDismiss) {
          Text("Done")
        }
      }

      OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        placeholder = { Text("Search subscribed channels") },
        leadingIcon = {
          Icon(
            imageVector = Icons.RoundedFilled.Search,
            contentDescription = null,
          )
        },
        trailingIcon = {
          AnimatedVisibility(
            visible = query.isNotEmpty(),
            enter = fadeIn(tween(140)) + scaleIn(initialScale = 0.85f, animationSpec = tween(140)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.85f, animationSpec = tween(100)),
          ) {
            IconButton(onClick = { query = "" }) {
              Icon(
                imageVector = Icons.RoundedFilled.Close,
                contentDescription = stringResource(R.string.generic_clear),
              )
            }
          }
        },
      )

      LazyColumn(
        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (query.isBlank()) {
          item(key = "all_subscriptions") {
            val allSelected = selectedChannelId == null
            Surface(
              onClick = { onSelectChannel(null) },
              shape = RoundedCornerShape(14.dp),
              color =
                if (allSelected) {
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                  MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                },
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Subscriptions,
                  contentDescription = null,
                  tint = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(24.dp),
                )
                Text(
                  text = "All Subscriptions (${subscriptions.size})",
                  style = MaterialTheme.typography.bodyLarge,
                  fontWeight = if (allSelected) FontWeight.Bold else FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f),
                )
              }
            }
          }
        }

        items(filteredSubscriptions, key = { it.channelId }, contentType = { "yt_sub_picker_row" }) { sub ->
          val selected = selectedChannelId == sub.channelId
          val reduceMotion = app.video.player.ui.theme.AppMotion.shouldReduceMotion()
          Surface(
            onClick = { onSelectChannel(sub.channelId) },
            shape = RoundedCornerShape(14.dp),
            color =
              if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
              } else {
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
              },
            modifier = Modifier.fillMaxWidth().then(if (reduceMotion) Modifier else Modifier.animateItem()),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              YouTubeChannelAvatar(
                name = sub.name,
                channelId = sub.channelId,
                avatarUrl = channelAvatars[sub.channelId] ?: sub.avatarUrl,
                size = 36.dp,
                highlighted = selected,
              )
              Text(
                text = sub.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              TextButton(
                onClick = { onUnsubscribe(sub.channelId) },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
              ) {
                Text(
                  text = "Unsubscribe",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.error,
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
