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
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.unit.sp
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
import app.video.player.ui.theme.voidDashedBorder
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
      NavigationBarState.isMoviesTabActive = (selectedTab == MainTab.MOVIES)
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
        if (!browserPreferences.includeAudioBrowser.get()) {
          browserPreferences.includeAudioBrowser.set(true)
        }
        if (browserPreferences.mediaLibraryType.get() != MediaLibraryType.All) {
          browserPreferences.mediaLibraryType.set(MediaLibraryType.All)
        }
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
                // Let the target tab complete its initial measure/layout before starting the glide.
                withFrameNanos { }
                tabTransitionProgress.animateTo(
                  targetValue = 1f,
                  animationSpec =
                    tween(
                      durationMillis = navigationDurationMillis(animSpeed, 320),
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
                    // Avoid full-screen alpha/scale re-flattening over live blur backdrops during tab switch.
                    alpha = if (captureLayerBackdrop) 1f else (0.35f + 0.65f * p)
                    translationX = tabTransitionDirection * (1f - p) * 72.dp.toPx()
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
                  lowEndDevice || LocalAppWallpaperActive.current -> 1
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
        // Absorb accidental taps/drags in the empty spacing below, beside, and (when stacked)
        // in the gap between the floating bottom navigation bar and the audio mini player so
        // items scrolling behind them cannot start playing unexpectedly.
        if (
          showBottomNavigation &&
            isTopMainScreen &&
            !isTelevision &&
            !isYouTubeFocusMode &&
            !NavigationBarState.isInSelectionMode
        ) {
          val bottomSystemInset = with(density) { WindowInsets.safeDrawing.getBottom(density).toDp() }
          val audioMiniPlayerStackedAboveNav =
            NavigationBarState.isMiniPlayerVisible &&
              NavigationBarState.miniPlayerConnectionEnabled &&
              !NavigationBarState.isMiniPlayerBesideNavigation &&
              !NavigationBarState.isDualPaneLayout
          val navTouchShieldHeight =
            if (audioMiniPlayerStackedAboveNav) {
              // Matches MainActivity's stacked mini player bottom offset (+2.dp).
              NavigationBarState.miniPlayerBottomSpacing + 2.dp + bottomSystemInset
            } else {
              NavigationBarState.navigationPillHeight +
                NavigationBarState.navigationBarBottomSpacing +
                bottomSystemInset
            }
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(navTouchShieldHeight)
                .align(Alignment.BottomCenter)
                .pointerInput(Unit) {
                  awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                    down.consume()
                    do {
                      val event = awaitPointerEvent(PointerEventPass.Main)
                      event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                  }
                },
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
                if (!captureLayerBackdrop && progressiveNavigationBlur && !isFullDockedBar) {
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

private fun mainTabGlowColor(tab: MainScreen.MainTab, isLight: Boolean = false): Color =
  if (isLight) {
    when (tab) {
      MainScreen.MainTab.HOME -> Color(0xFFD96B00)
      MainScreen.MainTab.MOVIES -> Color(0xFF0277BD)
      MainScreen.MainTab.VIDEOS -> Color(0xFF047857)
      MainScreen.MainTab.MUSIC -> Color(0xFFC2185B)
      MainScreen.MainTab.NETWORK -> Color(0xFF00796B)
      MainScreen.MainTab.YOUTUBE -> Color(0xFFC62828)
      MainScreen.MainTab.PROFILE -> Color(0xFF6D28D9)
    }
  } else {
    when (tab) {
      MainScreen.MainTab.HOME -> Color(0xFFFF9F43)
      MainScreen.MainTab.MOVIES -> Color(0xFF38BDF8)
      MainScreen.MainTab.VIDEOS -> Color(0xFF34D399)
      MainScreen.MainTab.MUSIC -> Color(0xFFFF4D8D)
      MainScreen.MainTab.NETWORK -> Color(0xFF2DD4BF)
      MainScreen.MainTab.YOUTUBE -> Color(0xFFFF4D4F)
      MainScreen.MainTab.PROFILE -> Color(0xFFA78BFA)
    }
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
  navBarStyle: BottomNavigationBarStyle = BottomNavigationBarStyle.SlimHairlineMultiGlow,
  selectionResetKey: Int = 0,
) {
  if (visibleTabs.isEmpty()) return

  val initialFocusRequester = rememberTvInitialFocusRequester(visibleTabs.isNotEmpty())
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val selectedIndex = visibleTabs.indexOf(selectedTab).takeIf { it in visibleTabs.indices }
    ?: pagerState?.targetPage?.takeIf { it in visibleTabs.indices }
    ?: 0
  val labels = visibleTabs.map { tab -> mainNavigationLabel(tab) }
  fun visualIndex(index: Int) = if (isRtl) visibleTabs.lastIndex - index else index
  val motion = remember(visibleTabs, isRtl) { NavigationJellyMotion(visualIndex(selectedIndex), visibleTabs.size) }
  motion.calmMode = true

  val playerPreferences = koinInject<PlayerPreferences>()
  val appearancePreferences = koinInject<AppearancePreferences>()
  val navigationHaptics = app.video.player.ui.utils.rememberAppHaptics()
  val navAnimStyle by playerPreferences.appNavStyle.collectAsState()
  val reducedMotion = AppMotion.shouldReduceMotion() || navAnimStyle == NavigationAnimStyle.None
  val glowEnabled by appearancePreferences.navigationBarGlow.collectAsState()
  val perTabColorsEnabled by appearancePreferences.navigationBarPerTabColors.collectAsState()
  val hideNavBarLabels by appearancePreferences.hideNavigationBarLabels.collectAsState()
  val shrinkNavBarOnScroll by appearancePreferences.shrinkNavigationBarOnScroll.collectAsState()
  val density = LocalDensity.current
  val currentSelectedTab by rememberUpdatedState(selectedTab)
  val currentOnTabSelected by rememberUpdatedState(onTabSelected)

  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val glassSettings = rememberLiquidGlassSettings()
  val retroPalette = interfaceStyle.retroPaletteOrNull()
  val sigPalette = interfaceStyle.signaturePaletteOrNull()
  val isDarkTheme = MaterialTheme.colorScheme.surface.luminance() < 0.5f
  val wallpaperActive = LocalAppWallpaperActive.current
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val isLiquid = interfaceStyle == SurfaceInterfaceStyle.LiquidGlass
  val usesRealBackdropGlass = (isSatin || (isLiquid && liquidGlassEnabled)) && kyantBackdrop != null
  val usesHazeFallback = (isSatin || (isLiquid && liquidGlassEnabled)) && !usesRealBackdropGlass && hazeBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val isGlassReducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val isMonoRetro =
    retroPalette === app.video.player.ui.theme.RetroGameBoyPalette ||
      retroPalette === app.video.player.ui.theme.RetroPocketGreyPalette
  val usePerTabColors = perTabColorsEnabled && !isMonoRetro
  val themeAccent = retroPalette?.primary ?: sigPalette?.primary ?: MaterialTheme.colorScheme.primary

  fun tabColor(tab: MainScreen.MainTab): Color =
    if (usePerTabColors) mainTabGlowColor(tab, isLight = !isDarkTheme) else themeAccent

  val targetActiveAccent = tabColor(selectedTab)
  val smoothEase = remember { androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
  val activeAccent by animateColorAsState(
    targetValue = targetActiveAccent,
    animationSpec = if (reducedMotion) snap() else tween(280, easing = smoothEase),
    label = "nav_active_accent",
  )
  val glowStrength by animateFloatAsState(
    targetValue = if (glowEnabled) 1f else 0f,
    animationSpec = if (reducedMotion) snap() else tween(280, easing = smoothEase),
    label = "navigation_glow",
  )

  val isFullDocked = navBarStyle.isFullDockedBar
  val isPrismExpand = navBarStyle == BottomNavigationBarStyle.PrismExpandPill
  val isSlimIconsOnly = navBarStyle == BottomNavigationBarStyle.SlimHairlineMultiGlow
  val isLabeledAurora = navBarStyle == BottomNavigationBarStyle.HairlineLabeledAurora
  val showLabelsStyle = isLabeledAurora || isPrismExpand || isFullDocked

  val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
  val iconSize = when {
    isSlimIconsOnly -> 22.dp
    isPrismExpand -> 20.dp
    compactIconsOrTablet(isTablet) -> 22.dp
    else -> 21.dp
  }
  val labelStyle = MaterialTheme.typography.labelSmall
  val labelHeight = with(density) { labelStyle.lineHeight.toDp() }.coerceIn(11.dp, 14.dp)
  val effectiveNavLabelVisibility = if (shrinkNavBarOnScroll) NavigationBarState.navLabelVisibility else 1f
  val animatedLabelFraction by animateFloatAsState(
    targetValue = if (!showLabelsStyle || hideNavBarLabels) 0f else effectiveNavLabelVisibility,
    animationSpec = if (reducedMotion) snap() else tween(240, easing = smoothEase),
    label = "navigation_labels",
  )
  val effectiveLabelFraction = when {
    isSlimIconsOnly -> 0f
    isPrismExpand -> if (hideNavBarLabels) 0f else 1f
    else -> (labelFraction ?: animatedLabelFraction)
  }

  val baseTrackHeight = when (navBarStyle) {
    BottomNavigationBarStyle.SlimHairlineMultiGlow -> 50.dp
    BottomNavigationBarStyle.PrismExpandPill -> 52.dp
    BottomNavigationBarStyle.HairlineLabeledAurora -> 46.dp + labelHeight * effectiveLabelFraction
    BottomNavigationBarStyle.HorizonColorBeamDock -> 48.dp + labelHeight * effectiveLabelFraction
  }

  val barCornerDp = when {
    retroPalette != null -> 0.dp
    sigPalette != null -> sigPalette.cardCornerRadius
    else -> 28.dp
  }
  val ctrlCornerDp = when {
    retroPalette != null -> 0.dp
    sigPalette != null -> sigPalette.controlCornerRadius
    else -> 14.dp
  }
  val navigationShape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    isFullDocked -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape(sigPalette.cardCornerRadius)
    else -> CircleShape
  }
  val innerPillClipShape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape(sigPalette.controlCornerRadius)
    else -> CircleShape
  }
  val useDashed = sigPalette?.useDashedBorders == true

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

  // Theme-matched bar surface; FrostedSatin and LiquidGlass render over a real blurred backdrop.
  val glassTint = when {
    isSatin ->
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (wallpaperActive) 0.62f else if (isDarkTheme) 0.74f else 0.84f,
      )
    else ->
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (wallpaperActive) 0.42f else if (isDarkTheme) 0.52f else 0.68f,
      )
  }
  val navHazeStyle = remember(isDarkTheme, isSatin, wallpaperActive) {
    val bgColor = when {
      wallpaperActive -> Color.Transparent
      isDarkTheme -> Color(0xFF0D0F14).copy(alpha = if (isSatin) 0.80f else 0.68f)
      else -> Color(0xFFF3F6FC).copy(alpha = if (isSatin) 0.86f else 0.78f)
    }
    HazeBlurStyle {
      blurRadius(if (isSatin) 26.dp else 24.dp)
      backgroundColor(bgColor)
      colorEffects(listOf(HazeColorEffect.tint(Color.Transparent)))
      noiseFactor(0f)
    }
  }
  val barSurfaceColor = when {
    retroPalette != null -> retroPalette.surfaceAlt
    sigPalette != null -> sigPalette.surface
    isLiquid ->
      if (isDarkTheme) Color(0xFF101827).copy(alpha = 0.92f)
      else Color(0xFFF3F6FC).copy(alpha = 0.95f)
    isSatin ->
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDarkTheme) 0.92f else 0.95f)
    else -> interfaceStyle.styledSolidBackground(isDarkTheme, MaterialTheme.colorScheme.surfaceContainerHigh, wallpaperActive).let {
      if (it.alpha < 0.86f && !wallpaperActive) it.copy(alpha = 0.92f) else it
    }
  }
  val baseBorderColor = when {
    retroPalette != null -> retroPalette.border
    sigPalette != null -> sigPalette.border
    isDarkTheme -> Color.White.copy(alpha = 0.24f * borderScale.coerceAtLeast(0.4f))
    else -> Color.Black.copy(alpha = 0.14f * borderScale.coerceAtLeast(0.4f))
  }
  val outerBorderColor = when {
    retroPalette != null -> retroPalette.border
    sigPalette?.hardShadowColor != null -> sigPalette.border
    isSlimIconsOnly || isLabeledAurora || isFullDocked ->
      androidx.compose.ui.graphics.lerp(baseBorderColor, activeAccent, (0.48f * glowStrength).coerceIn(0f, 0.72f))
    else -> baseBorderColor
  }
  val outerBorderWidth = when {
    retroPalette != null -> 1.5.dp
    sigPalette != null -> sigPalette.borderWidth
    else -> 1.dp
  }
  val inactiveBaseTint = when {
    retroPalette != null -> retroPalette.ink.copy(alpha = 0.56f)
    sigPalette != null -> sigPalette.muted.copy(alpha = 0.78f)
    isDarkTheme -> Color.White.copy(alpha = 0.54f)
    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f)
  }

  val dragTouchModifier = if (reducedMotion || isPrismExpand) {
    Modifier
  } else {
    Modifier.pointerInput(motion, density, isRtl, navigationHaptics) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var startedDrag = false
        var finished = false
        try {
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (event.changes.count { it.pressed } > 1) break
            val delta = change.position - down.position
            // Only engage jelly drag tracking once movement exceeds touchSlop so simple taps
            // dispatch immediately to .selectable without an extra Main-pass delay or frame loop.
            if (!startedDrag && maxOf(kotlin.math.abs(delta.x), kotlin.math.abs(delta.y)) > viewConfiguration.touchSlop) {
              startedDrag = true
              motion.begin(down.position.x / density.density, down.position.y / density.density)
            }
            if (!startedDrag) {
              if (!change.pressed) {
                finished = true
                break
              }
              continue
            }
            change.consume()
            motion.drag(delta.x / density.density, delta.y / density.density)
            if (!change.pressed) {
              val target = motion.finish()
              finished = true
              val targetTab = visibleTabs[if (isRtl) visibleTabs.lastIndex - target else target]
              if (targetTab != currentSelectedTab) {
                navigationHaptics.selection(true)
              }
              currentOnTabSelected(targetTab)
              break
            }
          }
        } finally {
          if (startedDrag && !finished) {
            val restoreIndex = visualIndex(visibleTabs.indexOf(currentSelectedTab).coerceAtLeast(0))
            if (reducedMotion) motion.snapTo(restoreIndex) else motion.select(restoreIndex)
          }
        }
      }
    }
  }

  val containerModifier =
    if (isFullDocked) {
      modifier.fillMaxWidth()
    } else {
      modifier
        .widthIn(max = NavigationBarState.navigationPillMaxWidth)
        .fillMaxWidth()
        .height(baseTrackHeight)
    }

  val trackModifier =
    Modifier
      .fillMaxWidth()
      .height(baseTrackHeight)
      .onSizeChanged {
        motion.resize(it.width / density.density, it.height / density.density)
      }
      .onGloballyPositioned { coordinates ->
        if (NavigationBarState.navbarWidth <= 0.dp) {
          NavigationBarState.navbarWidth = with(density) { coordinates.size.width.toDp() }
          NavigationBarState.navigationPillHeight = with(density) { coordinates.size.height.toDp() }
          NavigationBarState.navbarLeftOffset = with(density) { coordinates.positionInRoot().x.toDp() }
        }
      }
      .then(dragTouchModifier)

  Box(containerModifier) {
    // Real blurred backdrop for FrostedSatin / LiquidGlass; theme-matched solid surface otherwise.
    val backdropFillModifier = when {
      usesRealBackdropGlass ->
        Modifier.drawBackdrop(
          backdrop = checkNotNull(kyantBackdrop),
          shape = { navigationShape },
          effects = {
            liquidGlassEffects(
              glassSettings,
              blurRadius = when {
                isSatin && wallpaperActive -> 18.dp.toPx()
                isSatin -> 26.dp.toPx()
                wallpaperActive -> 8.dp.toPx()
                else -> 10.dp.toPx()
              },
              refractionHeight = 14.dp.toPx(),
              refractionAmount = 22.dp.toPx(),
              vibrant = !isSatin,
              refractionEnabled = !isGlassReducedMotion && !wallpaperActive,
            )
          },
          highlight = {
            glassSettings.highlight(
              Highlight.Ambient.copy(
                alpha = if (isSatin) 0.16f * borderScale else 0.48f * borderScale,
              ),
            )
          },
          shadow = {
            if (isFullDocked) {
              Shadow(radius = 0.dp, color = Color.Transparent)
            } else {
              Shadow(
                radius = if (isSatin) 4.dp else 8.dp,
                color = Color.Black.copy(alpha = if (isSatin) 0.10f else 0.16f),
              )
            }
          },
          innerShadow = {
            InnerShadow(
              radius = 2.dp,
              color = Color.White.copy(alpha = if (isSatin) 0.05f * borderScale else 0.12f * borderScale),
            )
          },
          onDrawSurface = {
            drawShapeTint(navigationShape, glassSettings.surfaceColor(glassTint))
          },
        )
      usesHazeFallback ->
        Modifier
          .clip(navigationShape)
          .hazeBlur(input = HazeInput.Sources(checkNotNull(hazeBackdrop)), style = navHazeStyle)
          .background(glassTint, navigationShape)
      else ->
        Modifier
          .clip(navigationShape)
          .background(barSurfaceColor, navigationShape)
    }
    val surfaceBoxModifier =
      if (isFullDocked) {
        Modifier
          .matchParentSize()
          .then(backdropFillModifier)
          .drawWithContent {
            drawContent()
            val sw = outerBorderWidth.toPx()
            val dash = if (useDashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f) else null
            drawLine(
              color = outerBorderColor,
              start = androidx.compose.ui.geometry.Offset(0f, sw / 2f),
              end = androidx.compose.ui.geometry.Offset(size.width, sw / 2f),
              strokeWidth = sw,
              pathEffect = dash,
            )
          }
      } else {
        Modifier
          .matchParentSize()
          .retroHardShadow(interfaceStyle, offset = 3.dp)
          .neoBrutalShadow(interfaceStyle, offset = 3.dp, cornerRadius = barCornerDp)
          .then(backdropFillModifier)
          .softClayHighlight(interfaceStyle, cornerRadius = barCornerDp)
          .voidDashedBorder(
            enabled = useDashed,
            color = outerBorderColor,
            cornerRadius = barCornerDp,
            strokeWidth = outerBorderWidth,
          )
          .then(
            if (!useDashed && borderScale >= 0f && (retroPalette != null || sigPalette != null || borderScale > 0f)) {
              Modifier.border(outerBorderWidth, outerBorderColor, navigationShape)
            } else {
              Modifier
            },
          )
      }

    Box(surfaceBoxModifier)
    Box(
      modifier =
        if (isFullDocked) {
          Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .then(trackModifier)
        } else {
          Modifier
            .matchParentSize()
            .then(trackModifier)
        },
    ) {
      if (isPrismExpand) {
        // Style 3: Prism Expand Pill — snappy tween avoids lingering per-frame Row.weight() relayouts
        val expandSpec = if (reducedMotion) snap<Float>() else tween(175, easing = smoothEase)
        val colorSpec = if (reducedMotion) snap<Color>() else tween(180, easing = smoothEase)
        val dashEffect = remember(useDashed, density) {
          if (useDashed) {
            androidx.compose.ui.graphics.PathEffect.dashPathEffect(
              floatArrayOf(with(density) { 4.dp.toPx() }, with(density) { 3.dp.toPx() }),
              0f,
            )
          } else {
            null
          }
        }
        val pillStrokeWidthPx = with(density) { (if (retroPalette != null) 1.5.dp else 1.dp).toPx() }
        val pillCornerPx = with(density) {
          when {
            retroPalette != null -> 0f
            sigPalette != null -> sigPalette.controlCornerRadius.toPx()
            else -> 24.dp.toPx()
          }
        }
        Row(
          modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 5.dp, vertical = 5.dp)
            .selectableGroup(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          visibleTabs.forEachIndexed { index, tab ->
            key(tab) {
              val isSelected = index == selectedIndex
              val accent = tabColor(tab)
              val expandProgress by animateFloatAsState(
                targetValue = if (isSelected) 1f else 0f,
                animationSpec = expandSpec,
                label = "prism_expand_$index",
              )
              val contentColor by animateColorAsState(
                targetValue = if (isSelected) accent else inactiveBaseTint,
                animationSpec = colorSpec,
                label = "prism_color_$index",
              )
              val bgMaxAlpha = if (isDarkTheme) 0.18f else 0.14f
              Box(
                modifier = Modifier
                  .weight(1f + 1.05f * expandProgress)
                  .fillMaxHeight()
                  .then(if (isSelected) Modifier.tvInitialFocus(initialFocusRequester) else Modifier)
                  .tvFocusHighlight(innerPillClipShape, focusedScale = 1.02f)
                  .clip(innerPillClipShape)
                  .drawBehind {
                    val p = expandProgress.coerceIn(0f, 1f)
                    if (p > 0.005f) {
                      val cr = if (retroPalette != null || sigPalette != null) pillCornerPx else size.height / 2f
                      val cornerR = androidx.compose.ui.geometry.CornerRadius(cr, cr)
                      drawRoundRect(
                        color = accent.copy(alpha = bgMaxAlpha * p),
                        cornerRadius = cornerR,
                      )
                      drawRoundRect(
                        color = accent.copy(alpha = 0.85f * p),
                        cornerRadius = cornerR,
                        style = Stroke(width = pillStrokeWidthPx, pathEffect = dashEffect),
                      )
                    }
                  }
                  .selectable(
                    selected = isSelected,
                    role = Role.Tab,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                  ) {
                    if (tab != selectedTab) navigationHaptics.selection(true)
                    onTabSelected(tab)
                  }
                  .semantics { contentDescription = labels[index] },
                contentAlignment = Alignment.Center,
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.Center,
                  modifier = Modifier.padding(horizontal = 8.dp),
                ) {
                  MainTabIcon(tab, contentColor, null, iconSize)
                  androidx.compose.animation.AnimatedVisibility(
                    visible = isSelected && effectiveLabelFraction > 0f,
                    enter = androidx.compose.animation.fadeIn(
                      if (reducedMotion) snap() else tween(200, delayMillis = 45, easing = smoothEase),
                    ) + androidx.compose.animation.expandHorizontally(
                      animationSpec = if (reducedMotion) snap() else tween(240, easing = smoothEase),
                      expandFrom = Alignment.Start,
                    ),
                    exit = androidx.compose.animation.fadeOut(
                      if (reducedMotion) snap() else tween(110, easing = FastOutSlowInEasing),
                    ) + androidx.compose.animation.shrinkHorizontally(
                      animationSpec = if (reducedMotion) snap() else tween(180, easing = FastOutSlowInEasing),
                      shrinkTowards = Alignment.Start,
                    ),
                  ) {
                    Text(
                      text = labels[index],
                      style = labelStyle.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                      color = contentColor,
                      maxLines = 1,
                      softWrap = false,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.padding(start = 5.dp),
                    )
                  }
                }
              }
            }
          }
        }
      } else {
        // Silky cached GPU-cheap sliding glow indicator for SlimHairlineMultiGlow, HairlineLabeledAurora, HorizonColorBeamDock
        val haloBrush = remember(activeAccent, glowStrength) {
          Brush.radialGradient(
            colors = listOf(activeAccent.copy(alpha = 0.25f * glowStrength), Color.Transparent),
            center = androidx.compose.ui.geometry.Offset.Zero,
            radius = 120f,
          )
        }
        val beamCornerZero = retroPalette != null
        Box(
          Modifier
            .matchParentSize()
            .then(if (isFullDocked) Modifier else Modifier.clip(navigationShape))
            .drawWithContent {
              val insetPx = 6.dp.toPx()
              val count = visibleTabs.size.coerceAtLeast(1)
              val usableW = (size.width - insetPx * 2f).coerceAtLeast(0f)
              val slotW = usableW / count
              val centerX = insetPx + slotW * (motion.frame.position + 0.5f)
              val slotLeft = insetPx + slotW * motion.frame.position
              when (navBarStyle) {
                BottomNavigationBarStyle.SlimHairlineMultiGlow -> {
                  if (glowStrength > 0.01f) {
                    val scaleR = maxOf(slotW * 0.58f, size.height * 0.58f) / 120f
                    drawContext.canvas.save()
                    drawContext.canvas.translate(centerX, size.height * 0.54f)
                    drawContext.canvas.scale(scaleR, scaleR)
                    drawCircle(brush = haloBrush, radius = 120f, center = androidx.compose.ui.geometry.Offset.Zero)
                    drawContext.canvas.restore()
                  }
                  val beamW = 26.dp.toPx().coerceAtMost(slotW * 0.65f)
                  val beamH = 2.5.dp.toPx()
                  val beamTop = size.height - beamH - 4.dp.toPx()
                  if (glowStrength > 0.01f) {
                    drawRoundRect(
                      color = activeAccent.copy(alpha = 0.30f * glowStrength),
                      topLeft = androidx.compose.ui.geometry.Offset(centerX - beamW * 0.65f, beamTop - 2.dp.toPx()),
                      size = androidx.compose.ui.geometry.Size(beamW * 1.3f, beamH + 4.dp.toPx()),
                      cornerRadius = if (beamCornerZero) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(beamH),
                    )
                  }
                  drawRoundRect(
                    color = activeAccent,
                    topLeft = androidx.compose.ui.geometry.Offset(centerX - beamW / 2f, beamTop),
                    size = androidx.compose.ui.geometry.Size(beamW, beamH),
                    cornerRadius = if (beamCornerZero) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(beamH / 2f),
                  )
                }
                BottomNavigationBarStyle.HairlineLabeledAurora -> {
                  if (glowStrength > 0.01f) {
                    val scaleX = maxOf(slotW * 0.78f, size.height * 0.90f) / 120f
                    val scaleY = (size.height * 1.05f) / 120f
                    drawContext.canvas.save()
                    drawContext.canvas.translate(centerX, size.height * 0.98f)
                    drawContext.canvas.scale(scaleX, scaleY)
                    drawCircle(brush = haloBrush, radius = 120f, center = androidx.compose.ui.geometry.Offset.Zero)
                    drawContext.canvas.restore()
                  }
                  val beamW = 30.dp.toPx().coerceAtMost(slotW * 0.70f)
                  val beamH = 2.5.dp.toPx()
                  val beamTop = size.height - beamH - 2.5.dp.toPx()
                  if (glowStrength > 0.01f) {
                    drawRoundRect(
                      color = activeAccent.copy(alpha = 0.28f * glowStrength),
                      topLeft = androidx.compose.ui.geometry.Offset(centerX - beamW * 0.62f, beamTop - 1.5.dp.toPx()),
                      size = androidx.compose.ui.geometry.Size(beamW * 1.24f, beamH + 3.dp.toPx()),
                      cornerRadius = if (beamCornerZero) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(beamH),
                    )
                  }
                  drawRoundRect(
                    color = activeAccent,
                    topLeft = androidx.compose.ui.geometry.Offset(centerX - beamW / 2f, beamTop),
                    size = androidx.compose.ui.geometry.Size(beamW, beamH),
                    cornerRadius = if (beamCornerZero) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(beamH / 2f),
                  )
                }
                BottomNavigationBarStyle.HorizonColorBeamDock -> {
                  if (glowStrength > 0.01f) {
                    drawRect(
                      brush = Brush.verticalGradient(
                        colors = listOf(activeAccent.copy(alpha = 0.24f * glowStrength), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.85f,
                      ),
                      topLeft = androidx.compose.ui.geometry.Offset(slotLeft, 0f),
                      size = androidx.compose.ui.geometry.Size(slotW, size.height * 0.85f),
                    )
                  }
                  val beamW = 40.dp.toPx().coerceAtMost(slotW * 0.72f)
                  val beamH = 3.dp.toPx()
                  if (glowStrength > 0.01f) {
                    drawRoundRect(
                      color = activeAccent.copy(alpha = 0.30f * glowStrength),
                      topLeft = androidx.compose.ui.geometry.Offset(centerX - beamW * 0.62f, 0f),
                      size = androidx.compose.ui.geometry.Size(beamW * 1.24f, beamH + 3.dp.toPx()),
                      cornerRadius = if (beamCornerZero) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(beamH),
                    )
                  }
                  drawRoundRect(
                    color = activeAccent,
                    topLeft = androidx.compose.ui.geometry.Offset(centerX - beamW / 2f, 0f),
                    size = androidx.compose.ui.geometry.Size(beamW, beamH),
                    cornerRadius = if (beamCornerZero) androidx.compose.ui.geometry.CornerRadius.Zero else androidx.compose.ui.geometry.CornerRadius(beamH / 2f),
                  )
                }
                BottomNavigationBarStyle.PrismExpandPill -> Unit
              }
              this@drawWithContent.drawContent()
            },
        ) {
          Row(
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 6.dp, vertical = 3.dp)
              .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
          ) {
            visibleTabs.forEachIndexed { index, tab ->
              key(tab) {
                val isSelected = index == selectedIndex
                val perColor = tabColor(tab)
                val targetContentColor = if (isSelected) perColor else inactiveBaseTint
                val contentColor by animateColorAsState(
                  targetValue = targetContentColor,
                  animationSpec = if (reducedMotion) snap() else tween(260, easing = smoothEase),
                  label = "nav_tab_content_color",
                )
                val iconScale by animateFloatAsState(
                  targetValue = if (isSelected) 1.06f else 1f,
                  animationSpec = if (reducedMotion) snap() else tween(240, easing = smoothEase),
                  label = "nav_tab_scale",
                )
                val iconOffsetY by animateFloatAsState(
                  targetValue = if (isSelected && isSlimIconsOnly) -1.5f else if (isSelected && isLabeledAurora) -1f else 0f,
                  animationSpec = if (reducedMotion) snap() else tween(240, easing = smoothEase),
                  label = "nav_tab_lift",
                )
                Box(
                  modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .graphicsLayer {
                      translationY = iconOffsetY * density.density
                      scaleX = iconScale
                      scaleY = iconScale
                    },
                  contentAlignment = Alignment.Center,
                ) {
                  Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxHeight(),
                  ) {
                    MainTabIcon(tab, contentColor, null, iconSize)
                    if (effectiveLabelFraction > 0f && !isSlimIconsOnly) {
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
                          text = labels[index],
                          style = labelStyle.copy(
                            fontWeight = if (isSelected) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                            fontSize = 10.sp,
                          ),
                          color = contentColor,
                          maxLines = 1,
                          softWrap = false,
                          overflow = TextOverflow.Ellipsis,
                          textAlign = TextAlign.Center,
                          modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
        // Interactive hit target row matching slot positions exactly
        Row(
          Modifier
            .matchParentSize()
            .padding(horizontal = 6.dp)
            .selectableGroup(),
        ) {
          visibleTabs.forEachIndexed { index, tab ->
            key(tab) {
              Box(
                Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .then(if (tab == selectedTab) Modifier.tvInitialFocus(initialFocusRequester) else Modifier)
                  .tvFocusHighlight(innerPillClipShape, focusedScale = 1.03f)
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
}

private fun compactIconsOrTablet(isTablet: Boolean): Boolean = isTablet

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
