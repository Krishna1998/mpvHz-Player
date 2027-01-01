/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser

import android.annotation.SuppressLint
import android.os.Build
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import app.video.player.ui.utils.NavigationPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt
import app.video.player.R
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.BottomNavigationBarStyle
import app.video.player.preferences.BrowserPreferences
import app.video.player.preferences.MediaLibraryType
import app.video.player.preferences.PlayerPreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.presentation.Screen
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.ProvideLiquidGlassBackdrop
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.navigateTo
import app.video.player.ui.browser.components.FloatingSearchButton
import app.video.player.ui.browser.folderlist.FolderListScreen
import app.video.player.ui.browser.music.MusicLibraryContent
import app.video.player.ui.browser.music.MusicLibraryViewModel
import app.video.player.ui.browser.music.MusicTab
import app.video.player.ui.browser.networkstreaming.NetworkStreamingScreen
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.controls.components.rememberTvInitialFocusRequester
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.player.controls.components.tvInitialFocus
import app.video.player.ui.player.NavigationAnimStyle
import app.video.player.ui.utils.navigationDurationMillis
import app.video.player.ui.utils.navigationTabAnimationSpec
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppBackgroundBackdrop
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.wallpaperAwareBackgroundColor
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import app.video.player.ui.liquidglass.drawShapeTint
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import app.video.player.ui.tv.RegisterTvContentFocus
import app.video.player.ui.tv.TvEdgeToEdgeScreen
import app.video.player.ui.tv.TvFocusMemory
import app.video.player.ui.tv.TvSafeArea
import app.video.player.ui.tv.tryRequestFocus

@Serializable
object MainScreen : Screen, TvEdgeToEdgeScreen {
  internal enum class MainTab {
    HOME,
    MOVIES,
    VIDEOS,
    MUSIC,
    NETWORK,
    YOUTUBE,
    PROFILE,
  }

  /**
   * Update selection state and navigation bar visibility
   * This method should be called whenever selection changes
   */
  fun updateSelectionState(
    isInSelectionMode: Boolean,
    isOnlyVideosSelected: Boolean,
    selectionManager: Any?,
  ) {
    NavigationBarState.updateSelectionState(
      inSelectionMode = isInSelectionMode,
      onlyVideos = isOnlyVideosSelected,
    )
  }

  /**
   * Update permission state to control FAB visibility
   */
  fun updatePermissionState(isDenied: Boolean) {
    NavigationBarState.updatePermissionState(isDenied)
  }

  /**
   * Get current permission denied state
   */
  fun getPermissionDeniedState(): Boolean = NavigationBarState.isPermissionDenied

  /**
   * Opens directly on the YouTube tab when relaunching after closing the app if
   * background playback is currently active for a YouTube video or YouTube music track.
   */
  private fun resolveInitialMainTab(visibleTabs: List<MainTab>): MainTab {
    if (MainTab.YOUTUBE !in visibleTabs) return MainTab.HOME
    val sessionState = app.video.player.ui.player.PlaybackSession.state.value
    val currentItem = sessionState.currentItem ?: return MainTab.HOME
    val isPlaybackActive =
      app.video.player.ui.player.MediaPlaybackService.isNotificationOwnerReady() ||
        app.video.player.ui.player.MediaPlaybackService.isRunning() ||
        NavigationBarState.isMiniPlayerVisible ||
        sessionState.phase == app.video.player.ui.player.PlaybackPhase.LOADING ||
        sessionState.phase == app.video.player.ui.player.PlaybackPhase.READY ||
        sessionState.phase == app.video.player.ui.player.PlaybackPhase.BACKGROUND
    return if (isPlaybackActive && app.video.player.ui.player.YouTubePlaybackResolver.isYouTubeItem(currentItem)) {
      MainTab.YOUTUBE
    } else {
      MainTab.HOME
    }
  }

  /**
   * Update bottom navigation bar visibility based on floating bottom bar state
   */
  fun updateBottomBarVisibility(shouldShow: Boolean) {
    NavigationBarState.updateBottomBarVisibility(shouldShow)
  }

  @SuppressLint("ComposableNaming")
  @Composable
  override fun Content() {
    val backStack = LocalBackStack.current
    val appearancePreferences = koinInject<AppearancePreferences>()
    val browserPreferences = koinInject<BrowserPreferences>()
    val playerPreferences = koinInject<PlayerPreferences>()
    val navStyle by playerPreferences.appNavStyle.collectAsState()
    val animSpeed by playerPreferences.animationSpeed.collectAsState()
    val duration = navigationDurationMillis(animSpeed)
    val reduceMotion = AppMotion.shouldReduceMotion()
    val musicLibraryViewModel: MusicLibraryViewModel = androidx.lifecycle.viewmodel.compose.viewModel()
    val localMusicTabs by musicLibraryViewModel.visibleTabs.collectAsStateWithLifecycle()
    val showProfileTab by appearancePreferences.showProfileTab.collectAsState()
    val showNetworkTab by appearancePreferences.showNetworkTab.collectAsState()
    val showYouTubeTab by appearancePreferences.showYouTubeTab.collectAsState()
    val liquidGlassEnabled by appearancePreferences.liquidGlassEnabled.collectAsState()
    val mainSurfaceStyle = rememberSurfaceInterfaceStyle()
    val captureLayerBackdrop =
      (liquidGlassEnabled && mainSurfaceStyle.usesLiquidGlass) ||
        mainSurfaceStyle == SurfaceInterfaceStyle.FrostedSatin
    val progressiveNavigationBlur by appearancePreferences.progressiveNavigationBlur.collectAsState()
    val appBackgroundBackdrop = LocalAppBackgroundBackdrop.current
    val backdropBackgroundColor = MaterialTheme.colorScheme.background
    val liquidLayerBackdrop = rememberLayerBackdrop {
      // Previews or other hosts without a background capture still need an opaque source.
      if (appBackgroundBackdrop == null) drawRect(backdropBackgroundColor)
      drawContent()
    }
    // Transparent pages contain text without the wallpaper behind it. Composite the real
    // background before blur/refraction so the original sharp text cannot show through.
    val liquidNavigationBackdrop =
      if (appBackgroundBackdrop != null) {
        rememberCombinedBackdrop(appBackgroundBackdrop, liquidLayerBackdrop)
      } else {
        liquidLayerBackdrop
      }
    val hideNavigationBar = NavigationBarState.shouldHideNavigationBar
    val isPermissionDenied = NavigationBarState.isPermissionDenied
    val isDualPaneFolderSelected = NavigationBarState.isDualPaneFolderSelected
    val isMiniPlayerVisible = NavigationBarState.isMiniPlayerVisible

    val bottomNavigationOrder by appearancePreferences.bottomNavigationOrder.collectAsState()
    val enabledBottomNavTabs by appearancePreferences.enabledBottomNavTabs.collectAsState()
    val bottomNavBarStyle by appearancePreferences.bottomNavigationBarStyle.collectAsState()
    val swipeBetweenMainTabs by appearancePreferences.swipeBetweenMainTabs.collectAsState()
    val visibleTabs =
      remember(showProfileTab, showNetworkTab, showYouTubeTab, bottomNavigationOrder, enabledBottomNavTabs) {
        mainNavigationTabs(
          showProfile = showProfileTab,
          showNetwork = showNetworkTab,
          showYouTube = showYouTubeTab,
          order = bottomNavigationOrder,
          enabledTabs = enabledBottomNavTabs,
        )
      }
    var persistentSelectedTab by rememberSaveable {
      mutableStateOf(resolveInitialMainTab(visibleTabs))
    }
    val navigationTabs = visibleTabs.takeIf { it.size > 1 }.orEmpty()
    val isTelevision = app.video.player.utils.device.DeviceFormFactor.isTelevision(
      androidx.compose.ui.platform.LocalContext.current,
    )
    // The legacy bar spans the bottom edge, so it would ride on top of the keyboard while typing.
    // It leaves as soon as the keyboard starts to open and returns once it has fully closed.
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val isImeOpen by remember(imeInsets, density) { derivedStateOf { imeInsets.getBottom(density) > 0 } }
    val showBottomNavigation =
      !isTelevision && !hideNavigationBar && navigationTabs.isNotEmpty() && !isPermissionDenied &&
        !isImeOpen
    val showTvRail = isTelevision && visibleTabs.isNotEmpty() && !isPermissionDenied
    val tvRailFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    // TV: follows the settled tab page, so the rail and the screen host can send focus into it.
    val tvContentFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
    var isTvRailFocused by remember { mutableStateOf(false) }
    var isTvScreenFocused by remember { mutableStateOf(false) }
    RegisterTvContentFocus(tvContentFocusRequester)
    // The exact card that was left when focus went to the rail, else the current tab's first item.
    val focusTvContent: () -> Boolean = {
      TvFocusMemory.restore(MainScreen) || tvContentFocusRequester.tryRequestFocus()
    }

    // Track whether the floating pill nav bar is on screen so the mini player can
    // sit at the very bottom when navigating to screens without it.
    DisposableEffect(Unit) {
      onDispose {
        NavigationBarState.isNavBarVisible = false
        NavigationBarState.isDualPaneLayout = false
        NavigationBarState.dockBackdrop = null
      }
    }
    SideEffect {
      NavigationBarState.dockBackdrop = liquidLayerBackdrop
      NavigationBarState.navigationBarBottomSpacing =
        if (bottomNavBarStyle.isFullDockedBar) 0.dp else NavigationBarState.floatingBarSpacing
    }

    val coroutineScope = rememberCoroutineScope()

    val initialPageIndex =
      remember(visibleTabs) {
        visibleTabs.indexOf(persistentSelectedTab).coerceAtLeast(0)
      }

    // The page count and key provider must belong to the same tab snapshot. Reusing the old
    // PagerState while tabs are removed lets its key-index map request an already-removed page.
    val pagerState = key(visibleTabs) {
      rememberPagerState(
        initialPage = initialPageIndex,
        pageCount = { visibleTabs.size },
      )
    }
    var tabNavigationJob by remember { mutableStateOf<Job?>(null) }
    var activeAnimationTargetTab by remember { mutableStateOf<MainTab?>(null) }
    val tabTransitionProgress = remember { Animatable(1f) }
    var tabTransitionDirection by remember { mutableStateOf(1f) }
    val lowEndDevice = app.video.player.ui.theme.rememberLowEndDevice()
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    var isDirectTabJumpInProgress by remember { mutableStateOf(false) }

    // Adjacent tabs are pre-composed for instant swipes, but not during startup: composing Music
    // beside Home doubled first-frame work and started its library scan and cover decoding while
    // Home was being scrolled. Pre-compose once the lists have been idle for a moment.
    var adjacentTabsWarm by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
      if (adjacentTabsWarm) return@LaunchedEffect
      delay(ADJACENT_TAB_WARMUP_DELAY_MS)
      while (true) {
        val idleFor = android.os.SystemClock.uptimeMillis() - NavigationBarState.lastContentScrollUptimeMs
        if (idleFor >= ADJACENT_TAB_IDLE_MS) break
        delay(ADJACENT_TAB_IDLE_MS - idleFor)
      }
      adjacentTabsWarm = true
    }

    LaunchedEffect(pagerState, visibleTabs) {
      tabNavigationJob?.cancelAndJoin()
      tabNavigationJob = null
      tabTransitionProgress.snapTo(1f)
      isDirectTabJumpInProgress = false
      if (visibleTabs.isEmpty()) {
        persistentSelectedTab = MainTab.HOME
        return@LaunchedEffect
      }

      val restorePage = visibleTabs.indexOf(persistentSelectedTab).takeIf { it >= 0 } ?: 0
      val isRestorePageSettled =
        pagerState.settledPage == restorePage &&
          pagerState.currentPage == restorePage &&
          pagerState.currentPageOffsetFraction == 0f
      if (!isRestorePageSettled) {
        pagerState.scrollToPage(restorePage)
      }

      snapshotFlow { pagerState.settledPage }
        .collect { page ->
          visibleTabs.getOrNull(page)?.let { settledTab ->
            persistentSelectedTab = settledTab
            if (settledTab != MainTab.HOME) {
              NavigationBarState.isDualPaneFolderSelected = false
            }
          }
        }
    }

    val youTubeTabStore = koinInject<app.video.player.data.youtube.YouTubeTabStore>()
    val youTubeConfig by youTubeTabStore.config.collectAsStateWithLifecycle()
    val targetPage = pagerState.targetPage.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0))
    val selectedTab = activeAnimationTargetTab ?: visibleTabs.getOrNull(targetPage) ?: visibleTabs.firstOrNull() ?: MainTab.HOME
    val isYouTubeFocusMode = selectedTab == MainTab.YOUTUBE && youTubeConfig.backButtonExitMode
    SideEffect {
      NavigationBarState.isHomeTabActive = (selectedTab == MainTab.HOME)
      NavigationBarState.isNavBarVisible =
        backStack.lastOrNull() == MainScreen && showBottomNavigation && !isYouTubeFocusMode
    }

    LaunchedEffect(persistentSelectedTab) {
      if (persistentSelectedTab == MainTab.MUSIC) {
        musicLibraryViewModel.setTab(localMusicTabs.firstOrNull() ?: MusicTab.SONGS)
      }
    }

    var navigationPillResetKey by remember { mutableStateOf(0) }

    val performTabSelection: (MainScreen.MainTab) -> Unit = { tab ->
      NavigationBarState.clearSearchTrigger()
      if (tab == MainTab.HOME) {
        NavigationBarState.dismissSearch()
        browserPreferences.includeAudioBrowser.set(true)
        browserPreferences.mediaLibraryType.set(MediaLibraryType.All)
        NavigationBarState.requestAllMediaTab()
      }
      val targetIndex = visibleTabs.indexOf(tab)
      val isAlreadySettled =
        targetIndex >= 0 &&
          pagerState.settledPage == targetIndex &&
          !pagerState.isScrollInProgress &&
          pagerState.currentPageOffsetFraction == 0f
      if (targetIndex >= 0 && !isAlreadySettled) {
        // Bottom-nav taps switch between independent full-screen tabs cleanly using fade + instant
        // pager switch instead of sliding two full-screen blurred Scaffolds side-by-side.
        tabNavigationJob?.cancel()
        val previousPageIndex = pagerState.currentPage
        val rawDir = if (targetIndex >= previousPageIndex) 1f else -1f
        val dirSign = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Rtl) -rawDir else rawDir
        activeAnimationTargetTab = tab
        tabNavigationJob =
          coroutineScope.launch {
            tabTransitionProgress.stop()

            if (navStyle == NavigationAnimStyle.None || reduceMotion) {
              isDirectTabJumpInProgress = true
              try {
                pagerState.scrollToPage(targetIndex)
              } finally {
                tabTransitionProgress.snapTo(1f)
                isDirectTabJumpInProgress = false
                if (activeAnimationTargetTab == tab) activeAnimationTargetTab = null
              }
            } else {
              isDirectTabJumpInProgress = true
              try {
                tabTransitionDirection = dirSign
                tabTransitionProgress.snapTo(0f)
                pagerState.scrollToPage(targetIndex)
                tabTransitionProgress.animateTo(
                  targetValue = 1f,
                  animationSpec =
                    tween(
                      durationMillis = navigationDurationMillis(animSpeed, 210),
                      easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
                    ),
                )
              } finally {
                tabTransitionProgress.snapTo(1f)
                isDirectTabJumpInProgress = false
                if (activeAnimationTargetTab == tab) activeAnimationTargetTab = null
              }
            }
          }
      }
    }

    val onTabSelected: (MainScreen.MainTab) -> Unit = { tab ->
      performTabSelection(tab)
    }

    LaunchedEffect(NavigationBarState.tabSwitchRequestId) {
      val reqId = NavigationBarState.tabSwitchRequestId
      val targetName = NavigationBarState.tabSwitchRequestTarget
      if (reqId != 0L && !targetName.isNullOrBlank()) {
        NavigationBarState.clearTabSwitchRequest()
        val requestedTab = MainTab.entries.firstOrNull { it.name == targetName }
        val resolvedTab =
          when {
            requestedTab == null -> null
            requestedTab in visibleTabs -> requestedTab
            requestedTab == MainTab.VIDEOS && MainTab.MOVIES in visibleTabs -> MainTab.MOVIES
            requestedTab == MainTab.MOVIES && MainTab.VIDEOS in visibleTabs -> MainTab.VIDEOS
            else -> null
          }
        if (resolvedTab != null) {
          performTabSelection(resolvedTab)
        }
      }
    }

    val shouldReturnHome by remember(pagerState) {
      derivedStateOf {
        pagerState.settledPage != 0 || pagerState.currentPage != 0 || pagerState.isScrollInProgress
      }
    }
    // Register before page content: selection, search and nested navigation handle Back first.
    val activityContext = androidx.compose.ui.platform.LocalContext.current
    BackHandler(enabled = backStack.lastOrNull() == MainScreen && shouldReturnHome) {
      if (selectedTab == MainTab.YOUTUBE && youTubeConfig.backButtonExitMode) {
        (activityContext as? android.app.Activity)?.finish()
      } else {
        onTabSelected(MainTab.HOME)
      }
    }
    // TV: Back from page content first moves focus to the side rail (NuvioTV behaviour); once the
    // rail owns focus, Back falls through to the return-home handler above and then exits.
    BackHandler(enabled = showTvRail && backStack.lastOrNull() == MainScreen && !isTvRailFocused) {
      runCatching { tvRailFocusRequester.requestFocus() }
    }
    val onTvTabSelected: (MainTab) -> Unit = { tab ->
      onTabSelected(tab)
      val pendingJob = tabNavigationJob
      coroutineScope.launch {
        pendingJob?.join()
        // The new tab may still be loading. Retry briefly; if it never gets anything focusable,
        // or the user moves on first, focus simply stays where it is.
        repeat(TV_TAB_FOCUS_ATTEMPTS) {
          withFrameNanos { }
          if (!isTvRailFocused || tvContentFocusRequester.tryRequestFocus()) return@launch
          delay(TV_TAB_FOCUS_RETRY_MS)
        }
      }
    }
    // Focus must never be left on nothing: if a tab change took the focused item with it, move
    // into the tab that is now showing. Opening the screen is left to the screen host.
    LaunchedEffect(isTelevision, pagerState) {
      if (!isTelevision) return@LaunchedEffect
      snapshotFlow { pagerState.settledPage }
        .drop(1)
        .collect {
          withFrameNanos { }
          if (!isTvScreenFocused && !isTvRailFocused && backStack.lastOrNull() == MainScreen) focusTvContent()
        }
    }

    // Keep the app's established Haze path for the normal navigation bar. Liquid Glass uses the
    // separate Kyant layer backdrop declared with the screen state above.
    val navigationBackdrop = rememberHazeState()

    val mainNavBar = @Composable { modifier: Modifier ->
      ExpressivePillNavigationBar(
        visibleTabs = navigationTabs,
        selectedTab = selectedTab,
        onTabSelected = onTabSelected,
        pagerState = pagerState,
        hazeBackdrop = navigationBackdrop,
        kyantBackdrop = liquidNavigationBackdrop,
        liquidGlassEnabled = liquidGlassEnabled,
        selectionResetKey = navigationPillResetKey,
        modifier = modifier,
      )
    }

    val isDualPaneLayout = !isPermissionDenied &&
      isDualPaneFolderSelected && selectedTab == MainTab.HOME
    SideEffect {
      NavigationBarState.isDualPaneLayout = backStack.lastOrNull() == MainScreen && isDualPaneLayout
    }
    val contentBottomPadding =
      when {
        // Lists still scroll to the screen edge, but their last row rests above the overscan
        // margin, the selection bar and the mini player card.
        isTelevision -> TvSafeArea.Vertical + NavigationBarState.bottomOverlayClearance
        isDualPaneLayout -> NavigationBarState.bottomBarClearance
        else -> NavigationBarState.bottomOverlayClearance
      }
    // TV: reserve the rail on the start edge, but avoid wasting a full overscan gutter on
    // the trailing edge. TV lists reserve their own clearance for scaled focus highlights.
    val tvContentPadding =
      if (isTelevision) {
        PaddingValues(
          start = if (showTvRail) TvSideNavigationDefaults.CollapsedWidth else TvSafeArea.Horizontal,
          top = TvSafeArea.Vertical,
          end = 12.dp,
        )
      } else {
        PaddingValues(0.dp)
      }
    val context = androidx.compose.ui.platform.LocalContext.current
    val networkStreamingViewModel: app.video.player.ui.browser.networkstreaming.NetworkStreamingViewModel =
      androidx.lifecycle.viewmodel.compose.viewModel(
        factory =
          app.video.player.ui.browser.networkstreaming.NetworkStreamingViewModel.factory(
            context.applicationContext as android.app.Application,
          ),
      )
    // Scaffold with bottom navigation bar
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = wallpaperAwareBackgroundColor(),
    ) { paddingValues ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .onFocusChanged { isTvScreenFocused = it.hasFocus },
      ) {
        if (visibleTabs.isEmpty()) {
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .padding(tvContentPadding)
                .then(
                    when {
                      captureLayerBackdrop -> Modifier.layerBackdrop(liquidLayerBackdrop)
                      else -> Modifier.hazeSource(navigationBackdrop)
                    },
                  ),
          ) {
            CompositionLocalProvider(
              LocalNavigationBarHeight provides contentBottomPadding,
              LocalMainNavigationBar provides mainNavBar,
              LocalIsMainTabPage provides true,
            ) {
              FolderListScreen.Content()
            }
          }
        } else {
          CompositionLocalProvider(
            LocalNavigationBarHeight provides contentBottomPadding,
            LocalMainNavigationBar provides mainNavBar,
            LocalIsMainTabPage provides true,
          ) {
            NavigationPager(
              state = pagerState,
              modifier =
                Modifier
                  .fillMaxSize()
                  .padding(tvContentPadding)
                  .clipToBounds()
                  .graphicsLayer {
                    val p = tabTransitionProgress.value
                    alpha = 0.40f + 0.60f * p
                    translationX = tabTransitionDirection * (1f - p) * 18.dp.toPx()
                    val s = 0.986f + 0.014f * p
                    scaleX = s
                    scaleY = s
                  }
                  .nestedScroll(NavigationBarState.navScrollConnection)
                  .then(
                    when {
                      captureLayerBackdrop -> Modifier.layerBackdrop(liquidLayerBackdrop)
                      else -> Modifier.hazeSource(navigationBackdrop)
                    },
                  ),
              key = { page -> visibleTabs.getOrNull(page)?.name ?: "removed-tab-$page" },
              beyondViewportPageCount =
                when {
                  !adjacentTabsWarm -> 0
                  lowEndDevice -> 1
                  else -> (visibleTabs.size - 1).coerceIn(1, 4)
                },
              userScrollEnabled = swipeBetweenMainTabs && !isTelevision,
              activePageFocusRequester = tvContentFocusRequester.takeIf { isTelevision },
            ) { page ->
              val tab = visibleTabs.getOrNull(page) ?: return@NavigationPager
              when (tab) {
                MainTab.HOME -> FolderListScreen.Content(forcedTab = app.video.player.ui.browser.medialibrary.MediaLibraryTabItem.All)
                MainTab.MOVIES -> FolderListScreen.Content(forcedTab = app.video.player.ui.browser.medialibrary.MediaLibraryTabItem.Movies)
                MainTab.VIDEOS -> FolderListScreen.Content(forcedTab = app.video.player.ui.browser.medialibrary.MediaLibraryTabItem.Video)
                MainTab.NETWORK -> NetworkStreamingScreen.Content(networkStreamingViewModel)
                MainTab.MUSIC -> MusicLibraryContent(
                  musicViewModel = musicLibraryViewModel,
                )
                MainTab.YOUTUBE -> app.video.player.ui.browser.youtube.YouTubeTabScreen(
                  onExitYouTube = { onTabSelected(MainTab.HOME) },
                )
                MainTab.PROFILE -> app.video.player.ui.browser.profile.ProfileScreen.Content()
              }
            }
          }
        }

        // Soft status-bar fade scrim so scrolled content (e.g. Home greeting) fades cleanly
        // behind the clock & system icons instead of overlapping them.
        if (!isTelevision) {
          val scrimDensity = LocalDensity.current
          val statusTopDp = with(scrimDensity) { WindowInsets.statusBars.getTop(this).toDp() }
          if (statusTopDp > 0.dp) {
            val scrimWallpaperActive = LocalAppWallpaperActive.current
            val scrimSurfaceIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
            val scrimBaseColor =
              when {
                scrimWallpaperActive && scrimSurfaceIsDark -> Color.Black.copy(alpha = 0.65f)
                scrimWallpaperActive -> Color.White.copy(alpha = 0.65f)
                else -> MaterialTheme.colorScheme.background
              }
            val scrimBrush =
              remember(scrimBaseColor, scrimWallpaperActive) {
                androidx.compose.ui.graphics.Brush.verticalGradient(
                  0.0f to scrimBaseColor,
                  0.68f to scrimBaseColor.copy(alpha = if (scrimWallpaperActive) 0.52f else 0.88f),
                  1.0f to Color.Transparent,
                )
              }
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(statusTopDp + 2.dp)
                  .align(Alignment.TopCenter)
                  .background(scrimBrush),
            )
          }
        }

        if (showTvRail) {
          TvSideNavigation(
            tabs = visibleTabs,
            selectedTab = selectedTab,
            onTabSelected = onTvTabSelected,
            onOpenSettings = { backStack.navigateTo(app.video.player.ui.preferences.PreferencesScreen) },
            selectedItemFocusRequester = tvRailFocusRequester,
            onRailFocusChanged = { isTvRailFocused = it },
            onFocusContent = focusTvContent,
            modifier = Modifier.align(Alignment.CenterStart),
          )
        }

        // Animated bottom navigation bar with slide animations
        val isTopMainScreen = backStack.lastOrNull() == MainScreen
        val curtainStyle = rememberSurfaceInterfaceStyle()
        val showMiniPlayerCurtain =
          (NavigationBarState.isMiniPlayerVisible || showBottomNavigation) &&
            !NavigationBarState.isInSelectionMode &&
            isTopMainScreen &&
            !isTelevision &&
            !isYouTubeFocusMode
        val curtainAlpha by animateFloatAsState(
          targetValue = if (showMiniPlayerCurtain) 1f else 0f,
          animationSpec =
            if (reduceMotion || NavigationBarState.isInSelectionMode) snap()
            else tween(240, easing = FastOutSlowInEasing),
          label = "mini_player_bottom_curtain",
        )
        if (curtainAlpha > 0.01f) {
          val curtainWallpaperActive = LocalAppWallpaperActive.current
          val curtainIsDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
          val curtainBase =
            when {
              curtainWallpaperActive && curtainIsDark -> Color.Black
              curtainWallpaperActive -> Color.White
              else -> MaterialTheme.colorScheme.background
            }
          val curtainPeakAlpha = if (curtainWallpaperActive) 0.78f else 0.96f
          val curtainMidAlpha = if (curtainWallpaperActive) 0.58f else 0.86f
          val curtainLowAlpha = if (curtainWallpaperActive) 0.26f else 0.42f
          val curtainBrush =
            remember(curtainBase, curtainPeakAlpha, curtainMidAlpha, curtainLowAlpha) {
              Brush.verticalGradient(
                0.0f to Color.Transparent,
                0.28f to curtainBase.copy(alpha = curtainLowAlpha),
                0.64f to curtainBase.copy(alpha = curtainMidAlpha),
                1.0f to curtainBase.copy(alpha = curtainPeakAlpha),
              )
            }
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(NavigationBarState.bottomOverlayClearance + 28.dp)
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = curtainAlpha }
                .background(curtainBrush),
          )
        }
        ProvideLiquidGlassBackdrop(
          backdrop = liquidLayerBackdrop,
          enabled = captureLayerBackdrop,
        ) {
          AnimatedVisibility(
            visible = showBottomNavigation && isTopMainScreen && !isYouTubeFocusMode,
            enter = if (navStyle == NavigationAnimStyle.None) EnterTransition.None else
              slideInVertically(
                animationSpec = tween(duration, easing = FastOutSlowInEasing),
                initialOffsetY = { fullHeight -> fullHeight / 2 },
              ) + fadeIn(tween((duration * 0.82f).roundToInt())),
            exit = if (navStyle == NavigationAnimStyle.None) ExitTransition.None else
              slideOutVertically(
                animationSpec = tween((duration * 0.78f).roundToInt(), easing = FastOutSlowInEasing),
                targetOffsetY = { fullHeight -> fullHeight / 2 },
              ) + fadeOut(tween((duration * 0.62f).roundToInt())),
            modifier =
              Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart),
          ) {
            val isFullDockedBar = bottomNavBarStyle.isFullDockedBar
            Box(Modifier.fillMaxWidth()) {
              Box(Modifier.matchParentSize()) {
                // Haze progressive strip only runs behind floating bars; full-docked bars blur directly within their shape.
                if (!liquidGlassEnabled && progressiveNavigationBlur && !isFullDockedBar) {
                  ProgressiveNavigationBackdrop(
                    state = navigationBackdrop,
                    modifier =
                      Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(if (isDualPaneFolderSelected && selectedTab == MainTab.HOME) 0.4f else 1f)
                        .align(Alignment.BottomStart),
                  )
                }
              }
              BoxWithConstraints(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .then(
                      if (isFullDockedBar) {
                        Modifier.padding(top = 12.dp, bottom = 0.dp)
                      } else {
                        Modifier
                          .windowInsetsPadding(
                            WindowInsets.safeDrawing
                              .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                          )
                          .padding(
                            top = 24.dp,
                            bottom = NavigationBarState.floatingBarSpacing,
                          )
                      },
                    ),
              ) {
                val hideNavBarLabels by appearancePreferences.hideNavigationBarLabels.collectAsState()
                val shrinkNavBarOnScroll by appearancePreferences.shrinkNavigationBarOnScroll.collectAsState()
                LaunchedEffect(shrinkNavBarOnScroll) {
                  NavigationBarState.allowShrinkOnScroll = shrinkNavBarOnScroll
                  if (!shrinkNavBarOnScroll) {
                    NavigationBarState.expandNavLabels()
                  }
                }
                val effectiveNavLabelVisibility = if (shrinkNavBarOnScroll) NavigationBarState.navLabelVisibility else 1f
                val horizontalMargin by animateDpAsState(
                  targetValue = when {
                    isFullDockedBar -> 0.dp
                    NavigationBarState.isMiniPlayerDocked -> NavigationBarState.floatingBarSpacing
                    else -> NavigationBarState.navigationPillMaxMargin - 30.dp * (if (hideNavBarLabels) 0f else effectiveNavLabelVisibility)
                  },
                  animationSpec = if (navStyle == NavigationAnimStyle.None) snap() else tween(300, easing = NavigationBarEasing),
                  label = "navigation_margin",
                )
                val centerFraction = animateFloatAsState(
                  targetValue = when {
                    isDualPaneFolderSelected && selectedTab == MainTab.HOME -> 0.2f
                    else -> 0.5f
                  },
                  animationSpec = if (navStyle == NavigationAnimStyle.None) snap() else tween(duration, easing = FastOutSlowInEasing),
                  label = "pill_alignment",
                )

                val compactIcons = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
                val labelStyle = if (compactIcons) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium
                val labelHeight = with(density) { labelStyle.lineHeight.toDp() }.coerceIn(12.dp, 16.dp)
                val labelFraction by animateFloatAsState(
                  targetValue = if (hideNavBarLabels) 0f else effectiveNavLabelVisibility,
                  animationSpec = if (navStyle == NavigationAnimStyle.None) snap() else tween(300, easing = NavigationBarEasing),
                  label = "navigation_labels",
                )
                val safeDrawingInsets = WindowInsets.safeDrawing
                val bottomSystemInsetDp = with(density) { safeDrawingInsets.getBottom(density).toDp() }

                val searchButtonSize = 48.dp + labelHeight * labelFraction

                  val navModifier = Modifier
                    .layout { measurable, constraints ->
                      val margin = horizontalMargin.roundToPx()
                      val paneWidth =
                        if (isDualPaneFolderSelected && selectedTab == MainTab.HOME) {
                          (constraints.maxWidth * 0.4f).roundToInt()
                        } else {
                          constraints.maxWidth
                        }
                      val availableWidth = (paneWidth - margin * 2).coerceAtLeast(0)
                      val targetMaxWidth = if (isFullDockedBar) availableWidth else minOf(NavigationBarState.navigationPillMaxWidth.roundToPx(), availableWidth)
                      val placeable =
                        measurable.measure(
                          constraints.copy(
                            minWidth = if (isFullDockedBar) targetMaxWidth else 0,
                            maxWidth = targetMaxWidth,
                          ),
                        )
                      layout(constraints.maxWidth, placeable.height) {
                        val desired =
                          if (isFullDockedBar) 0
                          else (constraints.maxWidth * centerFraction.value - placeable.width / 2f).roundToInt()
                        val maxStart = (paneWidth - margin - placeable.width).coerceAtLeast(margin)
                        val start = desired.coerceIn(margin, maxStart)
                        placeable.placeRelative(start, 0)
                      }
                    }

                  Row(
                    modifier =
                      navModifier
                        .onGloballyPositioned { coordinates ->
                          NavigationBarState.navbarWidth = with(density) { coordinates.size.width.toDp() }
                          val rawHeight = with(density) { coordinates.size.height.toDp() }
                          NavigationBarState.navigationPillHeight =
                            if (isFullDockedBar) (rawHeight - bottomSystemInsetDp).coerceAtLeast(48.dp) else rawHeight
                          NavigationBarState.navbarLeftOffset = with(density) { coordinates.positionInRoot().x.toDp() }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    ExpressivePillNavigationBar(
                      visibleTabs = navigationTabs,
                      selectedTab = selectedTab,
                      onTabSelected = onTabSelected,
                      pagerState = pagerState,
                      hazeBackdrop = navigationBackdrop,
                      kyantBackdrop = liquidNavigationBackdrop,
                      liquidGlassEnabled = liquidGlassEnabled,
                      labelFraction = labelFraction,
                      navBarStyle = bottomNavBarStyle,
                      selectionResetKey = navigationPillResetKey,
                      modifier = if (isFullDockedBar) Modifier.fillMaxWidth() else Modifier.weight(1f, fill = false),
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
private fun ProgressiveNavigationBackdrop(
  state: HazeState,
  modifier: Modifier = Modifier,
) {
  val surfaceColor = MaterialTheme.colorScheme.surface
  BoxWithConstraints(modifier = modifier) {
    val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val blurStyle = remember(surfaceColor, heightPx) {
      HazeBlurStyle {
        blurRadius(28.dp)
        noiseFactor(0f)
        backgroundColor(surfaceColor)
        colorEffects(listOf(HazeColorEffect.tint(surfaceColor.copy(alpha = 0.16f))))
        fallbackColorEffect(HazeColorEffect.tint(surfaceColor.copy(alpha = 0.85f)))
        progressive(HazeProgressive.verticalGradient(endY = heightPx * 0.75f))
        mask(
          Brush.verticalGradient(
            0f to Color.Transparent,
            0.5f to Color.Black,
            1f to Color.Black,
          ),
        )
      }
    }
    Box(Modifier.fillMaxSize().hazeBlur(input = HazeInput.Sources(state), style = blurStyle))
  }
}

private fun mainTabGlowColor(tab: MainScreen.MainTab): Color =
  when (tab) {
    MainScreen.MainTab.HOME -> Color(0xFF38BDF8)
    MainScreen.MainTab.MUSIC -> Color(0xFFFF4D97)
    MainScreen.MainTab.MOVIES -> Color(0xFFB77DFF)
    MainScreen.MainTab.VIDEOS -> Color(0xFF00E676)
    MainScreen.MainTab.NETWORK -> Color(0xFF4F8BFF)
    MainScreen.MainTab.YOUTUBE -> Color(0xFFFF3B30)
    MainScreen.MainTab.PROFILE -> Color(0xFFFFB300)
  }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExpressivePillNavigationBar(
  visibleTabs: List<MainScreen.MainTab>,
  selectedTab: MainScreen.MainTab,
  onTabSelected: (MainScreen.MainTab) -> Unit,
  modifier: Modifier = Modifier,
  pagerState: PagerState? = null,
  hazeBackdrop: HazeState? = null,
  kyantBackdrop: Backdrop? = null,
  liquidGlassEnabled: Boolean = false,
  labelFraction: Float? = null,
  navBarStyle: BottomNavigationBarStyle = BottomNavigationBarStyle.FloatingLiquidGlass,
  selectionResetKey: Int = 0,
) {
  if (visibleTabs.isEmpty()) return

  val glassSettings = rememberLiquidGlassSettings()
  val initialFocusRequester = rememberTvInitialFocusRequester(visibleTabs.isNotEmpty())
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val selectedIndex = visibleTabs.indexOf(selectedTab).takeIf { it in visibleTabs.indices }
    ?: pagerState?.targetPage?.takeIf { it in visibleTabs.indices }
    ?: 0
  val labels = visibleTabs.map { tab -> mainNavigationLabel(tab) }
  fun visualIndex(index: Int) = if (isRtl) visibleTabs.lastIndex - index else index
  val motion = remember(visibleTabs, isRtl) { NavigationJellyMotion(visualIndex(selectedIndex), visibleTabs.size) }
  val playerPreferences = koinInject<PlayerPreferences>()
  val navStyle by playerPreferences.appNavStyle.collectAsState()
  val reducedMotion = AppMotion.shouldReduceMotion() || navStyle == NavigationAnimStyle.None
  val density = LocalDensity.current
  val currentSelectedTab by rememberUpdatedState(selectedTab)
  val currentOnTabSelected by rememberUpdatedState(onTabSelected)
  val appearancePreferences = koinInject<AppearancePreferences>()
  val navigationHaptics = app.video.player.ui.utils.rememberAppHaptics()
  val glowEnabled by appearancePreferences.navigationBarGlow.collectAsState()
  val isFullDocked = navBarStyle.isFullDockedBar
  val isFullDockedClean = navBarStyle == BottomNavigationBarStyle.FullDockedClean
  val isSlimHairline = navBarStyle == BottomNavigationBarStyle.FloatingSlimHairline
  val navStylePreview = rememberSurfaceInterfaceStyle()
  val navSigPreview = navStylePreview.signaturePaletteOrNull()
  val isFloatingOpticalLens =
    navBarStyle == BottomNavigationBarStyle.FloatingLiquidGlass &&
      !isFullDocked &&
      !isSlimHairline &&
      navStylePreview.retroPaletteOrNull() == null &&
      navSigPreview == null
  motion.calmMode = isFloatingOpticalLens
  val suppressNeonGlow =
    navStylePreview.isRetro || navSigPreview != null || isFloatingOpticalLens
  val isTabGlowStyle =
    !suppressNeonGlow &&
      (navBarStyle == BottomNavigationBarStyle.FloatingGlow || navBarStyle == BottomNavigationBarStyle.FullDocked)
  val glowStrength by animateFloatAsState(
    targetValue = if (glowEnabled) 1f else 0f,
    animationSpec = if (reducedMotion) snap() else tween(420, easing = NavigationBarEasing),
    label = "navigation_glow",
  )
  val activeTabGlowColor by animateColorAsState(
    targetValue = mainTabGlowColor(selectedTab),
    animationSpec = if (reducedMotion) snap() else tween(220, easing = FastOutSlowInEasing),
    label = "navigation_tab_glow_color",
  )
  val compactIcons = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
  val iconSize = when {
    isFloatingOpticalLens -> 22.dp
    compactIcons -> 24.dp
    else -> 26.dp
  }
  val labelStyle = if (compactIcons || isFloatingOpticalLens) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium
  val activeLabelStyle =
    if (compactIcons || isFloatingOpticalLens) MaterialTheme.typography.labelSmallEmphasized else MaterialTheme.typography.labelMediumEmphasized
  val labelHeight = with(density) { labelStyle.lineHeight.toDp() }.coerceIn(12.dp, 16.dp)
  val hideNavBarLabels by appearancePreferences.hideNavigationBarLabels.collectAsState()
  val shrinkNavBarOnScroll by appearancePreferences.shrinkNavigationBarOnScroll.collectAsState()
  val effectiveNavLabelVisibility = if (shrinkNavBarOnScroll) NavigationBarState.navLabelVisibility else 1f
  val animatedLabelFraction by animateFloatAsState(
    targetValue = if (hideNavBarLabels) 0f else effectiveNavLabelVisibility,
    animationSpec = if (reducedMotion) snap() else tween(300, easing = NavigationBarEasing),
    label = "navigation_labels",
  )
  val effectiveLabelFraction = if (isSlimHairline) 0f else (labelFraction ?: animatedLabelFraction)
  val dockProgress = NavigationBarState.dockProgress
  val standaloneCorner = (48.dp + labelHeight * effectiveLabelFraction) / 2f
  val joiningCorner = standaloneCorner * (1f - dockProgress) + NavigationBarState.connectedDockCorner * dockProgress
  val outsideCorner = standaloneCorner * (1f - dockProgress) + 20.dp * dockProgress
  val navInterfaceStyle = rememberSurfaceInterfaceStyle()
  val retroNavPalette = navInterfaceStyle.retroPaletteOrNull()
  val navigationShape = when {
    retroNavPalette != null -> RoundedCornerShape(0.dp)
    navSigPreview != null && isFullDocked ->
      RoundedCornerShape(
        topStart = navSigPreview.cardCornerRadius,
        topEnd = navSigPreview.cardCornerRadius,
        bottomStart = 0.dp,
        bottomEnd = 0.dp,
      )
    navSigPreview != null -> RoundedCornerShape(navSigPreview.cardCornerRadius)
    isFullDocked -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
    dockProgress <= 0f -> CircleShape
    else -> RoundedCornerShape(
      topStart = joiningCorner,
      topEnd = joiningCorner,
      bottomEnd = outsideCorner,
      bottomStart = outsideCorner,
    )
  }
  var hasInitializedSelection by remember(motion) { mutableStateOf(false) }
  LaunchedEffect(selectedTab) { NavigationBarState.expandNavLabels() }
  LaunchedEffect(selectedIndex, motion, reducedMotion, selectionResetKey) {
    if (!hasInitializedSelection || reducedMotion) {
      hasInitializedSelection = true
      motion.snapTo(visualIndex(selectedIndex))
    } else {
      motion.select(visualIndex(selectedIndex))
    }
  }
  LaunchedEffect(motion.running, motion.dragging, reducedMotion) {
    if ((!motion.running && !motion.dragging) || reducedMotion) return@LaunchedEffect
    var previousFrame = withFrameNanos { it }
    while (motion.running || motion.dragging) {
      withFrameNanos { now ->
        motion.advance((now - previousFrame) / 1_000_000_000.0)
        previousFrame = now
      }
    }
  }

  val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val accentColor = when {
    navSigPreview != null -> navSigPreview.primary
    isTabGlowStyle -> activeTabGlowColor
    else -> MaterialTheme.colorScheme.primary
  }
  val selectedSurface = when {
    isFloatingOpticalLens ->
      if (isDarkTheme) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    navSigPreview != null -> navSigPreview.primary.copy(alpha = if (navSigPreview.isDark) 0.24f else 0.16f)
    isTabGlowStyle -> activeTabGlowColor.copy(alpha = if (isDarkTheme) 0.22f else 0.14f)
    isFullDockedClean -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (isDarkTheme) 0.60f else 0.75f)
    isDarkTheme -> Color.White.copy(alpha = 0.22f)
    else -> accentColor.copy(alpha = 0.16f)
  }

  val tabRow: @Composable () -> Unit = {
      Row(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(horizontal = if (isFloatingOpticalLens) 5.dp else 4.dp, vertical = 4.dp)
            .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
      ) {
        visibleTabs.forEachIndexed { index, tab ->
          key(tab) {
            val label = labels[index]
            val isTabSelected = index == selectedIndex
            val baseColor = when {
              navSigPreview != null -> navSigPreview.primary
              isFullDockedClean -> MaterialTheme.colorScheme.primary
              else -> mainTabGlowColor(tab)
            }
            val targetContentColor =
              when {
                isFloatingOpticalLens && isTabSelected ->
                  if (isDarkTheme) Color.White else MaterialTheme.colorScheme.onSurface
                isFloatingOpticalLens ->
                  if (isDarkTheme) Color.White.copy(alpha = 0.62f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.56f)
                isSlimHairline && isTabSelected && retroNavPalette != null -> retroNavPalette.primary
                isSlimHairline && isTabSelected && navSigPreview != null -> navSigPreview.primary
                isSlimHairline && isTabSelected -> if (isDarkTheme) Color.White else MaterialTheme.colorScheme.onSurface
                isSlimHairline && retroNavPalette != null -> retroNavPalette.ink.copy(alpha = 0.54f)
                isSlimHairline && navSigPreview != null -> navSigPreview.muted.copy(alpha = 0.72f)
                isSlimHairline -> if (isDarkTheme) Color.White.copy(alpha = 0.52f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
                retroNavPalette != null && isTabSelected -> retroNavPalette.onPrimary
                retroNavPalette != null -> retroNavPalette.ink.copy(alpha = 0.78f)
                navSigPreview != null && isTabSelected -> navSigPreview.primary
                navSigPreview != null -> navSigPreview.muted
                isTabSelected && isTabGlowStyle ->
                  androidx.compose.ui.graphics.lerp(baseColor, Color.White, if (isDarkTheme) 0.42f else 0.10f)
                isTabSelected -> baseColor
                isDarkTheme ->
                  androidx.compose.ui.graphics.lerp(Color.White.copy(alpha = 0.55f), baseColor, 0.38f)
                else ->
                  androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f), baseColor, 0.42f)
              }
            val contentColor by animateColorAsState(
              targetValue = targetContentColor,
              animationSpec = if (reducedMotion) snap() else tween(180, easing = FastOutSlowInEasing),
              label = "nav_tab_content_color",
            )

            val iconPopScale by animateFloatAsState(
              targetValue = when {
                isFloatingOpticalLens && isTabSelected -> 1.03f
                isFloatingOpticalLens -> 1.0f
                isTabSelected -> 1.08f
                else -> 0.98f
              },
              animationSpec = when {
                reducedMotion -> snap()
                isFloatingOpticalLens -> tween(180, easing = FastOutSlowInEasing)
                else -> spring(dampingRatio = 0.78f, stiffness = 480f)
              },
              label = "nav_tab_icon_pop",
            )
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .graphicsLayer {
                    scaleX = iconPopScale
                    scaleY = iconPopScale
                    if (isSlimHairline && isTabSelected) {
                      translationY = -2.dp.toPx()
                    }
                  },
              contentAlignment = Alignment.Center,
            ) {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxHeight(),
              ) {
                MainTabIcon(tab, contentColor, null, iconSize)
                if (effectiveLabelFraction > 0f && (!isSlimHairline && (isTabSelected || isFloatingOpticalLens))) {
                  Spacer(Modifier.height(2.dp * effectiveLabelFraction))
                  Box(
                    modifier = Modifier
                      .height(labelHeight * effectiveLabelFraction)
                      .fillMaxWidth()
                      .clipToBounds()
                      .graphicsLayer { alpha = effectiveLabelFraction },
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = label,
                      style = if (isTabSelected) activeLabelStyle else labelStyle,
                      color = contentColor,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Ellipsis,
                      textAlign = TextAlign.Center,
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
  }

  val trackHeight = (if (isFloatingOpticalLens) 52.dp else 48.dp) + labelHeight * effectiveLabelFraction
  val wallpaperActive = LocalAppWallpaperActive.current
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val usesBlur = interfaceStyle.usesBlurBackdrop
  val isAmoledBlack = MaterialTheme.colorScheme.background == Color.Black
  val canRealFullDockedBlur =
    usesBlur && ((liquidGlassEnabled && kyantBackdrop != null) ||
      (!liquidGlassEnabled && hazeBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S))
  // Mirror BrowserTopBar.fullDockedTopBarSurface frosted translucency and blur so bottom and top bars match.
  val fullDockedSurface = when {
    !usesBlur -> interfaceStyle.styledSolidBackground(isDarkTheme, MaterialTheme.colorScheme.surfaceContainer, wallpaperActive)
    isSatin ->
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (wallpaperActive) 0.50f else if (isDarkTheme) 0.68f else 0.80f,
      )
    wallpaperActive -> Color.Black.copy(alpha = if (canRealFullDockedBlur) 0.24f else 0.42f)
    isAmoledBlack -> Color(0xFF14171E).copy(alpha = if (canRealFullDockedBlur) 0.52f else 0.84f)
    isDarkTheme -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (canRealFullDockedBlur) 0.56f else 0.86f)
    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (canRealFullDockedBlur) 0.68f else 0.88f)
  }
  val fullDockedBlurBg = when {
    wallpaperActive -> Color.Transparent
    isDarkTheme -> Color(0xFF0D0F14).copy(alpha = if (isSatin) 0.80f else 0.68f)
    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isSatin) 0.86f else 0.78f)
  }
  val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
  val fullDockedBlurStyle = remember(fullDockedBlurBg, isTablet, isSatin) {
    HazeBlurStyle {
      blurRadius(if (isSatin) 26.dp else if (isTablet) 16.dp else 28.dp)
      backgroundColor(fullDockedBlurBg)
      colorEffects(listOf(HazeColorEffect.tint(Color.Transparent)))
      noiseFactor(0f)
    }
  }
  val styledSolidBorder = interfaceStyle.styledBorderStroke(isDarkTheme, borderScale)
  val barBackdrop: @Composable (Modifier) -> Unit = { backdropModifier ->
    if (isFloatingOpticalLens) {
      val cleanGlassTint =
        if (isDarkTheme) {
          Color(0xFF14171E).copy(alpha = if (wallpaperActive) 0.48f else 0.58f)
        } else {
          Color(0xFFF6F7FB).copy(alpha = if (wallpaperActive) 0.66f else 0.76f)
        }
      val cleanGlassRim =
        Brush.verticalGradient(
          if (isDarkTheme) {
            listOf(
              Color.White.copy(alpha = 0.24f * borderScale.coerceAtLeast(0.5f)),
              Color.White.copy(alpha = 0.06f * borderScale.coerceAtLeast(0.5f)),
              Color.White.copy(alpha = 0.14f * borderScale.coerceAtLeast(0.5f)),
            )
          } else {
            listOf(
              Color.White.copy(alpha = 0.85f),
              Color.Black.copy(alpha = 0.08f),
              Color.White.copy(alpha = 0.42f),
            )
          },
        )
      if (!usesBlur) {
        val solidBg = interfaceStyle.styledSolidBackground(isDarkTheme, surfaceColor, wallpaperActive)
        Box(
          modifier = backdropModifier
            .clip(navigationShape)
            .background(solidBg, navigationShape)
            .then(if (styledSolidBorder != null) Modifier.border(styledSolidBorder, navigationShape) else Modifier),
        )
      } else if (kyantBackdrop != null && (liquidGlassEnabled || isSatin)) {
        Box(
          modifier = backdropModifier.drawBackdrop(
            backdrop = kyantBackdrop,
            shape = { navigationShape },
            effects = {
              blur(if (isSatin) 26.dp.toPx() else 20.dp.toPx())
            },
            highlight = {
              glassSettings.highlight(
                Highlight.Ambient.copy(alpha = if (isSatin) 0.16f else 0.28f),
              )
            },
            shadow = {
              Shadow(
                radius = 12.dp,
                color = Color.Black.copy(alpha = if (isDarkTheme) 0.30f else 0.12f),
              )
            },
            innerShadow = {
              InnerShadow(
                radius = 1.5.dp,
                color = Color.White.copy(alpha = if (isDarkTheme) 0.16f else 0.45f),
              )
            },
            onDrawSurface = {
              drawShapeTint(navigationShape, cleanGlassTint)
            },
          ).border(0.75.dp, cleanGlassRim, navigationShape),
        )
      } else if (hazeBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Box(
          modifier = backdropModifier
            .clip(navigationShape)
            .hazeBlur(
              input = HazeInput.Sources(hazeBackdrop),
              style = fullDockedBlurStyle,
            )
            .background(cleanGlassTint, navigationShape)
            .border(0.75.dp, cleanGlassRim, navigationShape),
        )
      } else {
        val fallbackBg =
          if (isDarkTheme) Color(0xFF161920).copy(alpha = 0.84f)
          else Color(0xFFF5F6FA).copy(alpha = 0.90f)
        Box(
          modifier = backdropModifier
            .clip(navigationShape)
            .background(fallbackBg, navigationShape)
            .border(0.75.dp, cleanGlassRim, navigationShape),
        )
      }
    } else if (!usesBlur) {
      val styledBg =
        when {
          retroNavPalette != null -> retroNavPalette.surfaceAlt
          isFullDocked -> fullDockedSurface
          else -> interfaceStyle.styledSolidBackground(isDarkTheme, surfaceColor, wallpaperActive)
        }
      val sigNavPalette = interfaceStyle.signaturePaletteOrNull()
      val effectiveNavBorder =
        if (retroNavPalette != null) BorderStroke(2.5.dp, retroNavPalette.border) else styledSolidBorder
      Box(
        modifier = backdropModifier
          .then(
            when {
              retroNavPalette != null -> Modifier.retroHardShadow(interfaceStyle, offset = 3.dp)
              sigNavPalette?.hardShadowColor != null ->
                Modifier.neoBrutalShadow(interfaceStyle, offset = 3.dp, cornerRadius = sigNavPalette.cardCornerRadius)
              else -> Modifier
            },
          )
          .clip(navigationShape)
          .background(styledBg, navigationShape)
          .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = sigNavPalette?.cardCornerRadius ?: 0.dp))
          .then(if (effectiveNavBorder != null) Modifier.border(effectiveNavBorder, navigationShape) else Modifier)
          .drawWithContent {
            drawContent()
            if (retroNavPalette == null && sigNavPalette == null) {
              if (isFullDocked) {
                drawNavigationDockedHeaderTopAccent(
                  motion.frame,
                  visibleTabs.size,
                  activeTabGlowColor,
                  isDarkTheme,
                  drawAccentBar = isTabGlowStyle,
                )
              } else if (!isSlimHairline) {
                drawNavigationJellyGlow(motion.frame, accentColor.copy(alpha = glowStrength))
              }
            }
          },
      )
    } else if (((liquidGlassEnabled && interfaceStyle.usesLiquidGlass) || isSatin) && kyantBackdrop != null) {
      Box(
        modifier =
          backdropModifier
            .drawBackdrop(
              backdrop = kyantBackdrop,
              shape = { navigationShape },
              effects = {
                liquidGlassEffects(
                  glassSettings,
                  if (isSatin) 24.dp.toPx() else 8.dp.toPx(),
                  24.dp.toPx(),
                  24.dp.toPx(),
                  vibrant = !isSatin,
                  refractionEnabled = !reducedMotion && !isSatin,
                )
              },
              highlight = {
                glassSettings.highlight(
                  Highlight.Ambient.copy(alpha = if (isFullDocked) 0f else if (isSatin) 0.14f else 0.58f * glowStrength * (1f - dockProgress)),
                )
              },
              shadow = {
                Shadow(
                  radius = if (isFullDocked) 0.dp else if (isSatin) 4.dp else 8.dp,
                  color = Color.Black.copy(alpha = if (isFullDocked) 0f else (if (isSatin) 0.08f else 0.14f) * glowStrength * (1f - dockProgress)),
                )
              },
              onDrawSurface = {
                drawShapeTint(
                  navigationShape,
                  glassSettings.surfaceColor((if (isFullDocked) fullDockedSurface else if (isSatin) fullDockedSurface else surfaceColor.copy(alpha = 0.34f))),
                )
              },
            ).then(
              when {
                isFullDocked -> Modifier
                isSatin -> if (borderScale > 0f) Modifier.border(0.75.dp, (if (isDarkTheme) Color.White else Color.Black).copy(alpha = 0.14f * borderScale), navigationShape) else Modifier
                else -> Modifier.navigationGlassRim(glowStrength * glassSettings.highlightStrength.coerceAtMost(1f), navigationShape, dockProgress)
              },
            )
            .drawWithContent {
              drawContent()
              if (isFullDocked) {
                drawNavigationDockedHeaderTopAccent(
                  motion.frame,
                  visibleTabs.size,
                  activeTabGlowColor,
                  isDarkTheme,
                  drawAccentBar = isTabGlowStyle,
                )
              } else if (!isSlimHairline) {
                drawNavigationJellyGlow(motion.frame, accentColor.copy(alpha = glowStrength))
              }
            },
      )
    } else if (isFullDocked) {
      val frostedBlurModifier =
        if (hazeBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          Modifier.hazeBlur(input = HazeInput.Sources(hazeBackdrop), style = fullDockedBlurStyle)
        } else {
          Modifier
        }
      Box(
        modifier = backdropModifier
          .clip(navigationShape)
          .then(frostedBlurModifier)
          .background(fullDockedSurface, navigationShape)
          .drawWithContent {
            drawContent()
            drawNavigationDockedHeaderTopAccent(
              motion.frame,
              visibleTabs.size,
              activeTabGlowColor,
              isDarkTheme,
              drawAccentBar = isTabGlowStyle,
            )
          },
      )
    } else {
      Box(
        modifier = backdropModifier
          .clip(navigationShape)
          .drawWithContent {
            drawContent()
            if (!isSlimHairline) {
              drawNavigationJellyGlow(motion.frame, accentColor.copy(alpha = glowStrength))
            }
          },
      ) {
        NavigationGlassSurface(hazeBackdrop, surfaceColor, if (isSatin || isSlimHairline) 0f else glowStrength, Modifier.matchParentSize(), navigationShape, dockProgress)
      }
    }
  }

  val dragTouchModifier = if (reducedMotion) {
    Modifier
  } else {
    Modifier.pointerInput(motion, density, isRtl, navigationHaptics) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        motion.begin(down.position.x / density.density, down.position.y / density.density)
        var claimed = false
        var finished = false
        try {
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (!motion.dragging) { finished = true; break }
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (event.changes.count { it.pressed } > 1) break
            val delta = change.position - down.position
            if (maxOf(kotlin.math.abs(delta.x), kotlin.math.abs(delta.y)) > viewConfiguration.touchSlop) claimed = true
            if (claimed) change.consume()
            awaitPointerEvent(PointerEventPass.Main)
            if (!motion.dragging) { finished = true; break }
            if (change.isConsumed && !claimed) break
            motion.drag(delta.x / density.density, delta.y / density.density)
            if (!change.pressed) {
              val target = motion.finish()
              finished = true
              if (claimed) {
                val targetTab = visibleTabs[if (isRtl) visibleTabs.lastIndex - target else target]
                if (targetTab != currentSelectedTab) {
                  navigationHaptics.selection(true)
                }
                currentOnTabSelected(targetTab)
              }
              change.consume()
              break
            }
          }
        } finally {
          if (!finished) {
            val restoreIndex = visualIndex(visibleTabs.indexOf(currentSelectedTab).coerceAtLeast(0))
            if (reducedMotion) motion.snapTo(restoreIndex) else motion.select(restoreIndex)
          }
        }
      }
    }
  }

  val containerModifier =
    if (isFullDocked) {
      modifier
        .fillMaxWidth()
        .graphicsLayer {
          if (!reducedMotion) {
            translationY = motion.frame.trackOffsetY * 0.45f
          }
        }
        .then(
          if (isTabGlowStyle) {
            Modifier.drawWithContent {
              drawNavigationOuterTabBloom(motion.frame, visibleTabs.size, activeTabGlowColor, intensity = 0.72f)
              drawContent()
            }
          } else {
            Modifier
          },
        )
    } else {
      modifier
        .widthIn(max = NavigationBarState.navigationPillMaxWidth)
        .fillMaxWidth()
        .height(trackHeight)
        .graphicsLayer {
          if (!reducedMotion) {
            val f = motion.frame
            translationX = f.panelOffset
            translationY = f.trackOffsetY
            scaleX = f.trackScale * f.trackScaleX
            scaleY = f.trackScale
            transformOrigin =
              androidx.compose.ui.graphics.TransformOrigin(
                pivotFractionX = if (size.width > 0f) (f.originX / size.width).coerceIn(0f, 1f) else 0.5f,
                pivotFractionY = 0.5f,
              )
          }
        }
        .then(
          if (isTabGlowStyle) {
            Modifier.drawWithContent {
              drawNavigationOuterTabBloom(motion.frame, visibleTabs.size, activeTabGlowColor, intensity = 1f)
              drawContent()
            }
          } else {
            Modifier
          },
        )
    }

  val trackModifier =
    Modifier
      .fillMaxWidth()
      .height(trackHeight)
      .onSizeChanged {
        motion.resize(it.width / density.density, it.height / density.density)
      }
      .onGloballyPositioned { coordinates ->
        // When not hosted inside outer Row with search button, measure pill for mini-player clearance.
        if (NavigationBarState.navbarWidth <= 0.dp) {
          NavigationBarState.navbarWidth = with(density) { coordinates.size.width.toDp() }
          NavigationBarState.navigationPillHeight = with(density) { coordinates.size.height.toDp() }
          NavigationBarState.navbarLeftOffset = with(density) { coordinates.positionInRoot().x.toDp() }
        }
      }
      .then(dragTouchModifier)

  Box(containerModifier) {
    if (isFullDocked) {
      barBackdrop(Modifier.matchParentSize())
    }
    Box(
      modifier =
        if (isFullDocked) {
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .then(trackModifier)
        } else {
          Modifier
            .matchParentSize()
            .then(trackModifier)
        },
    ) {
      if (!isFullDocked) {
        barBackdrop(Modifier.matchParentSize())
      }
      val pillOutlineStrokePx = with(LocalDensity.current) {
        if (isTabGlowStyle) 1.2.dp.toPx() else 1.dp.toPx()
      }
      val pillBorderStroke = remember(pillOutlineStrokePx) { Stroke(width = pillOutlineStrokePx) }
      val pillBorderBrush = remember(isTabGlowStyle, isDarkTheme, activeTabGlowColor, accentColor) {
        Brush.verticalGradient(
          when {
            isTabGlowStyle -> listOf(
              activeTabGlowColor.copy(alpha = 0.92f),
              Color.White.copy(alpha = 0.42f),
              activeTabGlowColor.copy(alpha = 0.62f),
            )
            isDarkTheme -> listOf(
              Color.White.copy(alpha = 0.50f),
              Color.White.copy(alpha = 0.12f),
              Color.White.copy(alpha = 0.35f),
            )
            else -> listOf(
              accentColor.copy(alpha = 0.45f),
              Color.White.copy(alpha = 0.35f),
              accentColor.copy(alpha = 0.25f),
            )
          },
        )
      }
      val isSharpNav = retroNavPalette != null || (navSigPreview != null && navSigPreview.cardCornerRadius <= 4.dp)
      val innerPillCornerDp = when {
        isSharpNav -> 0.dp
        navSigPreview != null -> (navSigPreview.cardCornerRadius - 4.dp).coerceAtLeast(2.dp)
        else -> null
      }
      val innerPillCornerPx = innerPillCornerDp?.let { with(density) { it.toPx() } }
      val innerPillClipShape = when {
        isSharpNav -> RoundedCornerShape(0.dp)
        innerPillCornerDp != null -> RoundedCornerShape(innerPillCornerDp)
        else -> CircleShape
      }
      // Pure GPU smooth sliding pill indicator — zero refraction smear, zero bounce flicker.
      Box(Modifier.matchParentSize().clip(navigationShape).drawWithContent {
        val insetPx = if (isFloatingOpticalLens) 5.dp.toPx() else 4.dp.toPx()
        val count = visibleTabs.size.coerceAtLeast(1)
        val usableW = (size.width - insetPx * 2f).coerceAtLeast(0f)
        val slotW = usableW / count
        val f = motion.frame
        val currentPos = f.position
        if (isSlimHairline) {
          val centerX = insetPx + slotW * (currentPos + 0.5f)
          if (retroNavPalette != null) {
            val boxW = (slotW * 0.72f * f.pillScaleX).coerceIn(36.dp.toPx(), slotW - 4.dp.toPx())
            val boxH = (size.height - 14.dp.toPx()).coerceAtLeast(30.dp.toPx())
            val boxLeft = (centerX - boxW / 2f).coerceIn(insetPx, (size.width - insetPx - boxW).coerceAtLeast(insetPx))
            val boxTop = (size.height - boxH) / 2f
            val shadowPx = 1.5.dp.toPx()
            val boxOffset = androidx.compose.ui.geometry.Offset(boxLeft, boxTop)
            val boxSize = androidx.compose.ui.geometry.Size(boxW, boxH)
            drawRect(
              color = retroNavPalette.shadow,
              topLeft = androidx.compose.ui.geometry.Offset(boxLeft + shadowPx, boxTop + shadowPx),
              size = boxSize,
            )
            drawRect(
              color = retroNavPalette.surface,
              topLeft = boxOffset,
              size = boxSize,
            )
            drawRect(
              color = retroNavPalette.border,
              topLeft = boxOffset,
              size = boxSize,
              style = Stroke(width = 1.5.dp.toPx()),
            )
          } else {
            val barW = (16.dp.toPx() * f.pillScaleX).coerceIn(12.dp.toPx(), slotW * 0.72f)
            val barH = (2.5.dp.toPx() * f.pillScaleY).coerceIn(2.dp.toPx(), 4.dp.toPx())
            val topY = (size.height - barH - 5.dp.toPx()).coerceAtLeast(0f)
            val indicatorColor =
              when {
                navSigPreview != null -> navSigPreview.primary
                isDarkTheme -> Color.White
                else -> accentColor
              }
            val cornerR =
              if (isSharpNav) androidx.compose.ui.geometry.CornerRadius.Zero
              else androidx.compose.ui.geometry.CornerRadius(barH / 2f, barH / 2f)
            drawRoundRect(
              color = indicatorColor,
              topLeft = androidx.compose.ui.geometry.Offset(centerX - barW / 2f, topY),
              size = androidx.compose.ui.geometry.Size(barW, barH),
              cornerRadius = cornerR,
            )
          }
        } else {
          val basePillH = (size.height - insetPx * 2f).coerceAtLeast(0f)
          val maxPillH = (size.height - insetPx * 1.4f).coerceAtLeast(0f)
          val pillW =
            if (isFloatingOpticalLens) (slotW - 2.dp.toPx()).coerceIn(36.dp.toPx(), usableW)
            else (slotW * f.pillScaleX).coerceIn(slotW * 0.84f, usableW)
          val pillH =
            if (isFloatingOpticalLens) basePillH
            else (basePillH * f.pillScaleY).coerceIn(basePillH * 0.82f, maxPillH)
          val centerX = insetPx + slotW * (currentPos + 0.5f)
          val pillLeft = (centerX - pillW / 2f).coerceIn(insetPx, (size.width - insetPx - pillW).coerceAtLeast(insetPx))
          val pillTop = ((size.height - pillH) / 2f).coerceAtLeast(insetPx * 0.7f)
          val pillCornerPx =
            when {
              isSharpNav -> 0f
              innerPillCornerPx != null -> innerPillCornerPx
              else -> minOf(pillW, pillH) / 2f
            }
          val cornerR = androidx.compose.ui.geometry.CornerRadius(pillCornerPx, pillCornerPx)
          val pillOffset = androidx.compose.ui.geometry.Offset(pillLeft, pillTop)
          val pillSize = androidx.compose.ui.geometry.Size(pillW, pillH)
          if (isFloatingOpticalLens) {
            drawRoundRect(
              brush = Brush.verticalGradient(
                if (isDarkTheme) {
                  listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.11f))
                } else {
                  listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.05f))
                },
                startY = pillTop,
                endY = pillTop + pillH,
              ),
              topLeft = pillOffset,
              size = pillSize,
              cornerRadius = cornerR,
            )
            drawRoundRect(
              brush = Brush.verticalGradient(
                if (isDarkTheme) {
                  listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f))
                } else {
                  listOf(Color.White.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.08f))
                },
                startY = pillTop,
                endY = pillTop + pillH,
              ),
              topLeft = pillOffset,
              size = pillSize,
              cornerRadius = cornerR,
              style = Stroke(width = 0.75.dp.toPx()),
            )
          } else {
            drawRoundRect(
              color = if (retroNavPalette != null) retroNavPalette.primary else selectedSurface,
              topLeft = pillOffset,
              size = pillSize,
              cornerRadius = cornerR,
            )
          }
          when {
            isFloatingOpticalLens -> Unit
            retroNavPalette != null ->
              drawRoundRect(
                color = retroNavPalette.border,
                topLeft = pillOffset,
                size = pillSize,
                cornerRadius = cornerR,
                style = Stroke(width = 1.5.dp.toPx()),
              )
            navSigPreview != null ->
              drawRoundRect(
                color = navSigPreview.primary.copy(alpha = 0.85f),
                topLeft = pillOffset,
                size = pillSize,
                cornerRadius = cornerR,
                style = Stroke(
                  width = navSigPreview.borderWidth.toPx().coerceAtLeast(1f),
                  pathEffect = if (navSigPreview.useDashedBorders) {
                    androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                      floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                      0f,
                    )
                  } else {
                    null
                  },
                ),
              )
            !isFullDockedClean ->
              drawRoundRect(
                brush = pillBorderBrush,
                topLeft = pillOffset,
                size = pillSize,
                cornerRadius = cornerR,
                style = pillBorderStroke,
              )
          }
        }
        this@drawWithContent.drawContent()
      }) {
        tabRow()
      }
      Row(Modifier.matchParentSize().padding(horizontal = if (isFloatingOpticalLens) 5.dp else 4.dp).selectableGroup()) {
        visibleTabs.forEachIndexed { index, tab ->
          androidx.compose.runtime.key(tab) {
          Box(
            Modifier.weight(1f).fillMaxHeight()
              .then(if (tab == selectedTab) Modifier.tvInitialFocus(initialFocusRequester) else Modifier)
              .tvFocusHighlight(innerPillClipShape, focusedScale = 1.04f)
              .clip(innerPillClipShape)
              .selectable(
                selected = tab == selectedTab,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) {
                if (tab != selectedTab) navigationHaptics.selection(true)
                onTabSelected(tab)
              }
              .semantics { contentDescription = labels[index] },
          )
          }
        }
      }
    }
  }
}

@Composable
internal fun mainNavigationLabel(tab: MainScreen.MainTab): String =
  stringResource(when (tab) {
    MainScreen.MainTab.HOME -> R.string.ui_home
    MainScreen.MainTab.MOVIES -> R.string.ui_movies
    MainScreen.MainTab.VIDEOS -> R.string.ui_videos
    MainScreen.MainTab.NETWORK -> R.string.ui_network
    MainScreen.MainTab.MUSIC -> R.string.ui_music
    MainScreen.MainTab.YOUTUBE -> R.string.ui_youtube
    MainScreen.MainTab.PROFILE -> R.string.ui_profile
  })

@Composable
internal fun MainTabIcon(
  tab: MainScreen.MainTab,
  tint: Color,
  contentDescription: String?,
  iconSize: androidx.compose.ui.unit.Dp = MainNavigationIconSize,
) {
  if (tab == MainScreen.MainTab.PROFILE) {
    app.video.player.ui.browser.profile.ProfileAvatar(
      size = iconSize,
      tint = tint,
      contentDescription = contentDescription,
    )
    return
  }
  val icon = when (tab) {
    MainScreen.MainTab.HOME -> Icons.RoundedFilled.Home
    MainScreen.MainTab.MOVIES -> Icons.RoundedFilled.Movie
    MainScreen.MainTab.VIDEOS -> Icons.RoundedFilled.VideoLibrary
    MainScreen.MainTab.NETWORK -> Icons.RoundedFilled.CloudDownload
    MainScreen.MainTab.MUSIC -> Icons.RoundedFilled.Audiotrack
    MainScreen.MainTab.YOUTUBE -> Icons.RoundedFilled.SmartDisplay
    MainScreen.MainTab.PROFILE -> Icons.RoundedFilled.AccountCircle
  }
  Icon(
    icon,
    contentDescription = contentDescription,
    tint = tint,
    modifier = Modifier.size(iconSize),
  )
}

private val MainNavigationIconSize = 28.dp
private val NavigationBarEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
private const val ADJACENT_TAB_WARMUP_DELAY_MS = 2_500L
private const val ADJACENT_TAB_IDLE_MS = 1_200L
private const val TV_TAB_FOCUS_ATTEMPTS = 6
private const val TV_TAB_FOCUS_RETRY_MS = 100L

/**
 * Bottom-navigation tab order. Home is the permanent root so Back never exits directly from another
 * tab. The Profile tab absorbs Recents, Playlists and Snapshots, which stay reachable from inside it.
 */
internal fun mainNavigationTabs(
  showProfile: Boolean,
  showNetwork: Boolean = true,
  showYouTube: Boolean = true,
  order: List<String> = emptyList(),
  enabledTabs: Set<String> = setOf("HOME", "MOVIES", "MUSIC", "NETWORK"),
): List<MainScreen.MainTab> {
  val available = buildList {
    add(MainScreen.MainTab.HOME)
    if ("MOVIES" in enabledTabs || "VIDEOS" in enabledTabs) add(MainScreen.MainTab.MOVIES)
    if ("MUSIC" in enabledTabs) add(MainScreen.MainTab.MUSIC)
    if (showNetwork && "NETWORK" in enabledTabs) add(MainScreen.MainTab.NETWORK)
    if (showYouTube) add(MainScreen.MainTab.YOUTUBE)
    if (showProfile) add(MainScreen.MainTab.PROFILE)
  }
  val byName = available.associateBy { it.name }
  return listOf(MainScreen.MainTab.HOME) +
    (order.mapNotNull(byName::get) + available)
      .distinct()
      .filterNot { it == MainScreen.MainTab.HOME }
}

// Content clearance above the visible app bars, excluding system insets.
val LocalNavigationBarHeight = compositionLocalOf { 0.dp }

// True for a screen hosted as a bottom-navigation page; false when the same screen is pushed on the back stack.
val LocalIsMainTabPage = compositionLocalOf { false }

// CompositionLocal for main navigation bar
val LocalMainNavigationBar =
  compositionLocalOf<@Composable (Modifier) -> Unit> {
    { }
  }
