/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.utils

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import app.video.player.ui.theme.rememberLowEndDevice
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.video.player.preferences.GesturePreferences
import app.video.player.preferences.PlayerPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.player.NavigationAnimStyle
import app.video.player.ui.player.LocalInAppMusicSheet
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.tv.isTelevision
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/** Page interaction is separate from the host lifecycle: swiping must not resume/rescan a library. */
internal val LocalNavigationPageActive = compositionLocalOf { true }

// A full-page horizontal gesture has one owner. Nested category tabs remain tappable.
private val LocalNavigationPagerPresent = staticCompositionLocalOf { false }
private val PassThroughPageScrollConnection = object : NestedScrollConnection {}

/**
 * Token-based synchronous gesture guard shared between horizontal rails/carousels/WebViews
 * and [NavigationPager]. While any guarded child holds an active pointer, outer tab swiping
 * stays completely disarmed — even when the child is short/non-scrollable or already at an edge.
 */
internal object TabSwipeCoordinator {
  private val activeTokens: MutableSet<Any> = Collections.newSetFromMap(ConcurrentHashMap())

  val isBlocked: Boolean
    get() = activeTokens.isNotEmpty()

  fun block(token: Any) {
    activeTokens.add(token)
  }

  fun unblock(token: Any) {
    activeTokens.remove(token)
  }
}

/**
 * Marks a horizontal carousel, chip strip, slider, or embedded WebView so touches starting inside it
 * never trigger a parent main-tab swipe — even at scroll edges or when items fit without scrolling.
 */
@Composable
internal fun Modifier.blockParentTabSwipe(enabled: Boolean = true): Modifier {
  if (!enabled) return this
  val token = remember { Any() }
  DisposableEffect(token) {
    onDispose { TabSwipeCoordinator.unblock(token) }
  }
  return this.pointerInput(token) {
    awaitPointerEventScope {
      try {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Initial)
          if (event.changes.any { it.pressed }) {
            TabSwipeCoordinator.block(token)
          } else {
            TabSwipeCoordinator.unblock(token)
          }
        }
      } finally {
        TabSwipeCoordinator.unblock(token)
      }
    }
  }
}

private fun clampPagerDelta(state: PagerState, rawDelta: Float, pageWidthPx: Float): Float {
  val lastPage = (state.pageCount - 1).coerceAtLeast(0).toFloat()
  val currentAbs = state.currentPage + state.currentPageOffsetFraction
  val nextAbs = (currentAbs + rawDelta / pageWidthPx).coerceIn(0f, lastPage)
  return (nextAbs - currentAbs) * pageWidthPx
}

/**
 * Replaces HorizontalPager's built-in drag + pageNestedScrollConnection with a strict,
 * zero-leak tab swipe recognizer:
 * - Runs on [PointerEventPass.Main] (bottom-up), so children always get first claim.
 * - Immediately aborts if [TabSwipeCoordinator.isBlocked] (touches starting on rails/carousels/WebViews)
 *   or if any child already consumed the pointer event.
 * - Locks decisively to vertical scrolling so curving a thumb mid-scroll never jumps tabs.
 * - Respects system edge-back gestures on the first/last tabs.
 * - Follows the finger 1:1 via [PagerState.dispatchRawDelta] and snaps smoothly on release.
 */
@Composable
private fun Modifier.seamlessTabSwipe(
  state: PagerState,
  enabled: Boolean,
  lowEnd: Boolean,
): Modifier {
  if (!enabled) return this
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val minFlingVelocityPx = with(LocalDensity.current) { 320.dp.toPx() }
  val scope = rememberCoroutineScope()
  var snapJob by remember(state) { mutableStateOf<Job?>(null) }

  return this.pointerInput(state, isRtl, lowEnd, minFlingVelocityPx) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
      if (state.pageCount <= 1) return@awaitEachGesture

      val pointerId = down.id
      val startPage = state.currentPage
      val startFraction = state.currentPageOffsetFraction
      val touchSlop = viewConfiguration.touchSlop
      val horizontalLockSlop = touchSlop * 1.2f
      var totalDx = 0f
      var totalDy = 0f
      var horizontalLocked = false
      var lastPos = down.position
      var fallbackPageWidth = size.width.toFloat().coerceAtLeast(1f)
      val velocityTracker = VelocityTracker().apply {
        addPosition(down.uptimeMillis, down.position)
      }

      try {
        while (true) {
          val event = awaitPointerEvent(PointerEventPass.Main)
          if (event.changes.count { it.pressed } > 1) {
            break
          }
          val change = event.changes.firstOrNull { it.id == pointerId } ?: event.changes.firstOrNull() ?: break
          if (!change.pressed) {
            velocityTracker.addPosition(change.uptimeMillis, change.position)
            break
          }

          if (!horizontalLocked) {
            if (TabSwipeCoordinator.isBlocked || change.isConsumed) {
              break
            }
            val step = change.position - lastPos
            lastPos = change.position
            totalDx += step.x
            totalDy += step.y
            velocityTracker.addPosition(change.uptimeMillis, change.position)

            // Vertical scroll always wins once detected.
            if (abs(totalDy) > touchSlop && abs(totalDy) >= abs(totalDx) * 0.85f) {
              break
            }
            if (abs(totalDx) > horizontalLockSlop && abs(totalDx) > abs(totalDy) * 1.4f) {
              val signedDx = if (isRtl) -totalDx else totalDx
              val atStartGoingBack = startPage == 0 && startFraction <= 0.001f && signedDx > 0f
              val atEndGoingForward =
                startPage >= state.pageCount - 1 && startFraction >= -0.001f && signedDx < 0f
              if (atStartGoingBack || atEndGoingForward) {
                break
              }
              horizontalLocked = true
              snapJob?.cancel()
              snapJob = null
              change.consume()
              val pageWidthPx =
                state.layoutInfo.pageSize.toFloat().takeIf { it > 1f } ?: fallbackPageWidth
              fallbackPageWidth = pageWidthPx
              val initialRaw = if (isRtl) totalDx else -totalDx
              val clamped = clampPagerDelta(state, initialRaw, pageWidthPx)
              if (clamped != 0f) {
                state.dispatchRawDelta(clamped)
              }
            }
          } else {
            if (TabSwipeCoordinator.isBlocked) {
              break
            }
            val step = change.position - lastPos
            lastPos = change.position
            velocityTracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            val pageWidthPx =
              state.layoutInfo.pageSize.toFloat().takeIf { it > 1f } ?: fallbackPageWidth
            val raw = if (isRtl) step.x else -step.x
            val clamped = clampPagerDelta(state, raw, pageWidthPx)
            if (clamped != 0f) {
              state.dispatchRawDelta(clamped)
            }
          }
        }
      } finally {
        if (horizontalLocked) {
          val rawVx = velocityTracker.calculateVelocity().x
          val directionalVx = if (isRtl) rawVx else -rawVx
          val movedFraction = (state.currentPage + state.currentPageOffsetFraction) - (startPage + startFraction)
          val lastPage = (state.pageCount - 1).coerceAtLeast(0)
          val targetPage = when {
            directionalVx > minFlingVelocityPx -> (startPage + 1).coerceAtMost(lastPage)
            directionalVx < -minFlingVelocityPx -> (startPage - 1).coerceAtLeast(0)
            movedFraction > 0.24f -> (startPage + 1).coerceAtMost(lastPage)
            movedFraction < -0.24f -> (startPage - 1).coerceAtLeast(0)
            else -> startPage.coerceIn(0, lastPage)
          }
          snapJob?.cancel()
          snapJob = scope.launch {
            state.animateScrollToPage(
              page = targetPage,
              animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (lowEnd) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
              ),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun NavigationBackHandler(enabled: Boolean = true, onBack: () -> Unit) {
  // The live music sheet shares this window. Covered browser pages must not consume its Back
  // gesture or change tabs, even if a lazy page registered its callback after the player.
  val musicSheet = LocalInAppMusicSheet.current
  BackHandler(
    enabled = enabled && LocalNavigationPageActive.current && musicSheet?.isVisible != true,
    onBack = {
      // Also cover a Back event arriving before the disabled state reaches the dispatcher.
      if (musicSheet?.isVisible == true) musicSheet.collapse() else onBack()
    },
  )
}

/**
 * Native finger-following page scrolling. Visual treatment is applied in a graphics layer so
 * swipes do not trigger relayout/recomposition of expensive media-library screens.
 *
 * On TV pages change only through tabs or the side rail: there is nothing to swipe with, and
 * pages composed beside the visible one would only be offscreen focus targets.
 * [activePageFocusRequester] follows the settled page so a host can send D-pad focus into it.
 */
@Composable
internal fun NavigationPager(
  state: PagerState,
  modifier: Modifier = Modifier,
  beyondViewportPageCount: Int = 1,
  userScrollEnabled: Boolean = true,
  key: ((Int) -> Any)? = null,
  allowNestedSwipes: Boolean = false,
  activePageFocusRequester: FocusRequester? = null,
  content: @Composable PagerScope.(Int) -> Unit,
) {
  val gesturePreferences = koinInject<GesturePreferences>()
  val playerPreferences = koinInject<PlayerPreferences>()
  val nestedTabSwipesEnabled by gesturePreferences.nestedTabSwipesEnabled.collectAsState()
  val style by playerPreferences.appNavStyle.collectAsState()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val lowEnd = rememberLowEndDevice()
  val isTelevision = isTelevision()
  val isNestedPager = LocalNavigationPagerPresent.current
  val ownsHorizontalSwipes =
    !isTelevision && userScrollEnabled && (!isNestedPager || (allowNestedSwipes && nestedTabSwipesEnabled))
  val smoothFlingBehavior = PagerDefaults.flingBehavior(
    state = state,
    snapPositionalThreshold = 0.28f,
    snapAnimationSpec = spring(
      dampingRatio = Spring.DampingRatioNoBouncy,
      stiffness = if (lowEnd) Spring.StiffnessMedium else Spring.StiffnessMediumLow,
    ),
  )

  CompositionLocalProvider(LocalNavigationPagerPresent provides true) {
    HorizontalPager(
      state = state,
      modifier = modifier
        .clipToBounds()
        .blockParentTabSwipe(enabled = isNestedPager && ownsHorizontalSwipes)
        .seamlessTabSwipe(
          state = state,
          enabled = ownsHorizontalSwipes,
          lowEnd = lowEnd,
        ),
      // Do not multiply offscreen library composition across outer and inner pagers.
      beyondViewportPageCount = if (isNestedPager || isTelevision) 0 else beyondViewportPageCount,
      // Always delegate drag handling to seamlessTabSwipe + PassThroughPageScrollConnection so
      // inner LazyRows, chip strips, sliders, and WebViews can never spill edge scrolls into tabs.
      userScrollEnabled = false,
      pageNestedScrollConnection = PassThroughPageScrollConnection,
      flingBehavior = smoothFlingBehavior,
      overscrollEffect = null,
      key = key,
    ) { page ->
      BrowserTabPage(
        pagerState = state,
        page = page,
        style = style,
        reduceMotion = reduceMotion || lowEnd,
        activePageFocusRequester = activePageFocusRequester,
      ) {
        content(page)
      }
    }
  }
}

/** A new tab request cancels the previous one instead of launching competing scrolls. */
@Composable
internal fun rememberTabNavigation(state: PagerState): (Int) -> Unit {
  val preferences = koinInject<PlayerPreferences>()
  val style by preferences.appNavStyle.collectAsState()
  val speed by preferences.animationSpeed.collectAsState()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val scope = rememberCoroutineScope()
  var job by remember(state) { mutableStateOf<Job?>(null) }

  return { page ->
    if (page in 0 until state.pageCount) {
      val isAlreadySettled = state.currentPage == page &&
        state.currentPageOffsetFraction == 0f && !state.isScrollInProgress
      job?.cancel()
      if (!isAlreadySettled) {
        job = scope.launch {
          if (style == NavigationAnimStyle.None || reduceMotion) {
            state.scrollToPage(page)
          } else {
            state.animateScrollToPage(
              page = page,
              animationSpec = navigationTabAnimationSpec(style, speed),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BrowserTabPage(
  pagerState: PagerState,
  page: Int,
  style: NavigationAnimStyle,
  reduceMotion: Boolean,
  activePageFocusRequester: FocusRequester?,
  content: @Composable () -> Unit,
) {
  val parentActive = LocalNavigationPageActive.current
  val isActive by remember(pagerState, page, parentActive) {
    derivedStateOf { parentActive && pagerState.settledPage == page }
  }

  // State is read from the layer block so a drag invalidates only the render layer, not the
  // media-library composition. All effects are alpha/scale transforms and remain GPU-friendly.
  val motionModifier =
    if (reduceMotion || style == NavigationAnimStyle.None) {
      Modifier
    } else {
      Modifier.graphicsLayer {
        val signedOffset =
          ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            .coerceIn(-1f, 1f)
        val distance = abs(signedOffset)

        when (style) {
          NavigationAnimStyle.None -> Unit
          NavigationAnimStyle.Minimal -> {
            if (distance > 0.001f) alpha = 1f - (0.08f * distance)
          }
          NavigationAnimStyle.FlipFade -> {
            if (distance > 0.001f) {
              alpha = 1f - (0.24f * distance)
              val scale = 1f - (0.012f * distance)
              scaleX = scale
              scaleY = scale
            }
          }
          NavigationAnimStyle.Depth -> {
            if (distance > 0.001f) {
              alpha = 1f - (0.14f * distance)
              val scale = 1f - (0.028f * distance)
              scaleX = scale
              scaleY = scale
              translationY = size.height * 0.010f * distance
            }
          }
          NavigationAnimStyle.Default -> {
            // Keep alpha at 1f on Default so full-screen media libraries skip expensive offscreen alpha layers.
            if (distance > 0.001f) {
              val scale = 1f - (0.012f * distance)
              scaleX = scale
              scaleY = scale
            }
          }
        }
      }
    }

  // Keep data collection and resume observers on the real screen lifecycle. A synthetic
  // CREATED -> RESUMED transition here used to restart them at the end of every swipe.
  val pageFocusRequester = remember { FocusRequester() }
  val television = isTelevision()
  val focusModifier =
    if (television) {
      // A boundary for the whole TV page: a plain Box cannot keep D-pad focus out of its children.
      Modifier
        .focusRequester(if (isActive) activePageFocusRequester ?: pageFocusRequester else pageFocusRequester)
        .focusProperties { onEnter = { if (!isActive) cancelFocusChange() } }
        .focusGroup()
    } else {
      Modifier.focusProperties { canFocus = isActive }
    }
  CompositionLocalProvider(LocalNavigationPageActive provides isActive) {
    Box(
      Modifier
        .fillMaxSize()
        .then(motionModifier)
        .then(focusModifier)
        .semantics { if (!isActive) hideFromAccessibility() },
    ) {
      content()
    }
  }
}
