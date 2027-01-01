/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.components

import androidx.compose.foundation.layout.widthIn

import android.app.Activity
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.format.DateUtils
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import app.video.player.ui.theme.appPressFeedback
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.video.player.R
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.domain.thumbnail.EmbeddedArtworkResolver
import app.video.player.domain.thumbnail.getArtwork
import app.video.player.domain.thumbnail.isLocalArtworkSource
import app.video.player.ui.player.EmbeddedMotionArtwork
import app.video.player.ui.player.MotionArtworkImage
import app.video.player.ui.player.rememberMotionArtworkDrawable
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.presentation.components.LiquidGlassStyle
import app.video.player.presentation.components.LiquidGlassSurface
import app.video.player.preferences.PlayerPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.browser.NavigationBarState
import app.video.player.ui.browser.rememberMiniPlayerShape
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.AnimatedIcon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.player.DeclaredPlaybackMediaKind
import app.video.player.ui.player.LocalInAppMusicSheet
import app.video.player.ui.player.MediaPlaybackService
import app.video.player.ui.player.PlaybackPhase
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.player.PlayerActivity
import app.video.player.ui.player.PlayerSheetDestination
import app.video.player.ui.player.PlayerSheetTransitions
import app.video.player.ui.player.TrackNode
import app.video.player.ui.player.YouTubePlaybackResolver
import app.video.player.ui.player.effectiveMediaKind
import app.video.player.ui.player.inAppMusicSheetDrag
import app.video.player.ui.player.playerSheetAnchor
import app.video.player.ui.player.swipeUpToFullPlayer
import app.video.player.ui.player.toObject
import app.video.player.ui.player.controls.components.AbLoopIcon
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.utils.device.DeviceFormFactor
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.utils.LocalBackStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@Composable
fun MiniPlayer(modifier: Modifier = Modifier) {
  val isServiceRunning by MediaPlaybackService.foregroundActive.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()

  val backstack = LocalBackStack.current
  val currentScreen = backstack.lastOrNull()
  val isSettingsScreen = currentScreen != null &&
    (currentScreen.javaClass.name.startsWith("app.video.player.ui.preferences") ||
     currentScreen.javaClass.name.startsWith("app.video.player.ui.editor"))

  val currentItem = sessionState.currentItem
  val trackListNode by PlaybackSession.propNode["track-list"].collectAsStateWithLifecycle()
  val json: Json = koinInject()

  val tracks = remember(trackListNode) { trackListNode?.toObject<List<TrackNode>>(json).orEmpty() }
  val hasRealVideo = tracks.any { it.isVideo && !it.isAlbumArtwork }
  val hasAlbumArt = tracks.any { it.isAlbumArtwork }

  val isAudioOnlyItem =
    when (currentItem?.effectiveMediaKind() ?: DeclaredPlaybackMediaKind.UNKNOWN) {
      DeclaredPlaybackMediaKind.AUDIO -> true
      DeclaredPlaybackMediaKind.VIDEO -> false
      DeclaredPlaybackMediaKind.UNKNOWN -> !hasRealVideo && (hasAlbumArt || tracks.any { it.isAudio })
    }

  // Allow audio items, YouTube videos (in-app video mini player), and detached background playback.
  val isYouTubeVideoItem =
    !isAudioOnlyItem &&
      currentItem != null &&
      YouTubePlaybackResolver.isYouTubeItem(currentItem) &&
      !app.video.player.ui.tv.isTelevision()
  val isMiniPlayerAllowed = isAudioOnlyItem || isYouTubeVideoItem || isServiceRunning

  // A full-player collapse lands here before the service flips to foreground; showing the mini
  // player only after that would make it pop out and slide back in under the finished morph.
  val collapseHoldId = PlayerSheetTransitions.collapsedMediaId?.takeIf { it == currentItem?.stableId }
  val expansionHoldId = PlayerSheetTransitions.expandingMediaId?.takeIf { it == currentItem?.stableId }
  val sheetMotion = PlayerSheetTransitions.motion?.takeIf { it.endpoints.full.mediaId == currentItem?.stableId }
  LaunchedEffect(collapseHoldId) {
    val heldId = collapseHoldId ?: return@LaunchedEffect
    withTimeoutOrNull(2_000L) {
      MediaPlaybackService.foregroundActive.first { it }
    }
    PlayerSheetTransitions.releaseCollapsedHold(heldId)
  }

  val isTransitioningQueue by MediaPlaybackService.isTransitioningQueueItem.collectAsStateWithLifecycle()
  val hasActiveMedia = (isServiceRunning || isTransitioningQueue || collapseHoldId != null || expansionHoldId != null) && currentItem != null &&
    !isSettingsScreen &&
    !(NavigationBarState.isAllMediaTabActive && NavigationBarState.isHomeTabActive) &&
    isMiniPlayerAllowed &&
    (isTransitioningQueue || (
      sessionState.phase != PlaybackPhase.IDLE &&
        sessionState.phase != PlaybackPhase.STOPPING &&
        sessionState.phase != PlaybackPhase.UNINITIALIZED &&
        sessionState.phase != PlaybackPhase.ERROR
      ))

  // A tossed-away card is already off-screen when it reports in, so it leaves without an exit
  // animation and the session ends only then, never re-laying out the card mid-flight.
  var dismissedMediaId by remember { mutableStateOf<String?>(null) }
  var exitAfterToss by remember { mutableStateOf(false) }
  LaunchedEffect(dismissedMediaId, hasActiveMedia) {
    val dismissed = dismissedMediaId ?: return@LaunchedEffect
    // Playback that refused to stop must never be left without its controls.
    if (hasActiveMedia) delay(DISMISS_RESTORE_TIMEOUT_MS)
    if (dismissedMediaId == dismissed) dismissedMediaId = null
  }
  val isMediaActive = hasActiveMedia && dismissedMediaId != currentItem.stableId
  LaunchedEffect(isMediaActive) { if (isMediaActive) exitAfterToss = false }
  val dismissPlayer: () -> Unit = remember(context) {
    {
      exitAfterToss = true
      dismissedMediaId = PlaybackSession.state.value.currentItem?.stableId
      context.startService(
        Intent(context, MediaPlaybackService::class.java).setAction(
          MediaPlaybackService.ACTION_NOTIFICATION_STOP,
        ),
      )
    }
  }

  // Keep the mini player alive while browser selection mode is active. Its outer
  // placement is lifted above the selection actions instead of hiding/overlapping.
  val visibilityState = remember { MutableTransitionState(false) }
  visibilityState.targetState = isMediaActive
  val isMiniPlayerVisible = visibilityState.currentState || visibilityState.targetState
  SideEffect {
    NavigationBarState.isMiniPlayerVisible = isMiniPlayerVisible
    NavigationBarState.miniPlayerConnectionEnabled = visibilityState.targetState && !isYouTubeVideoItem
  }
  DisposableEffect(Unit) {
    onDispose {
      NavigationBarState.isMiniPlayerVisible = false
      NavigationBarState.miniPlayerConnectionEnabled = false
    }
  }

  val reduceMotion = AppMotion.shouldReduceMotion()
  AnimatedVisibility(
    visibleState = visibilityState,
    enter = if (collapseHoldId != null || sheetMotion != null || reduceMotion) {
      EnterTransition.None
    } else {
      // Weighted GPU spring slide + smooth fade for silky mini player arrival
      slideInVertically(
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 360f, visibilityThreshold = IntOffset(0, 1)),
        initialOffsetY = { it },
      ) + fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing))
    },
    exit = when {
      expansionHoldId != null || sheetMotion != null || exitAfterToss || reduceMotion -> ExitTransition.None
      else ->
        slideOutVertically(
          animationSpec = tween(200, easing = FastOutLinearInEasing),
          targetOffsetY = { it },
        ) + fadeOut(animationSpec = tween(170, easing = FastOutLinearInEasing))
    },
    modifier = modifier,
  ) {
    MiniPlayerContent(
      context = context,
      enableVideoMiniPlayer = isYouTubeVideoItem,
      isAudioOnlyItem = isAudioOnlyItem,
      hasRealVideo = hasRealVideo,
      detachedPlaybackActive = isServiceRunning && expansionHoldId == null,
      onDismiss = dismissPlayer,
    )
  }
}

private const val DISMISS_RESTORE_TIMEOUT_MS = 3_000L

/** Tilt per card width of travel; the card pivots at its bottom like a held card being thrown. */
private const val DISMISS_TILT_DEGREES = 8f
private const val DISMISS_MAX_TILT_DEGREES = 14f

/** Slightly underdamped, so a short drag wobbles home instead of sliding back flat. */
private val DismissSettleSpring = spring(
  dampingRatio = 0.6f,
  stiffness = 420f,
  visibilityThreshold = 0.5f,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MiniPlayerContent(
  context: Context,
  enableVideoMiniPlayer: Boolean,
  isAudioOnlyItem: Boolean,
  hasRealVideo: Boolean,
  detachedPlaybackActive: Boolean,
  onDismiss: () -> Unit,
) {
  val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()
  val queueState by PlaybackSession.queue.collectAsStateWithLifecycle()
  val currentItem = sessionState.currentItem
  val paused by PlaybackSession.propBoolean["pause"].collectAsStateWithLifecycle()
  val rawMediaTitle by PlaybackSession.propString["media-title"].collectAsStateWithLifecycle()
  val duration by PlaybackSession.propInt["duration"].collectAsStateWithLifecycle()
  val positionState = PlaybackSession.propInt["time-pos"].collectAsStateWithLifecycle()
  val videoAspectRaw by PlaybackSession.propDouble["video-params/aspect"].collectAsStateWithLifecycle()
  val videoWidth by PlaybackSession.propLong["video-params/w"].collectAsStateWithLifecycle()
  val videoHeight by PlaybackSession.propLong["video-params/h"].collectAsStateWithLifecycle()
  val videoRotate by PlaybackSession.propInt["video-params/rotate"].collectAsStateWithLifecycle()
  val loopA by PlaybackSession.propDouble["ab-loop-a"].collectAsStateWithLifecycle()
  val loopB by PlaybackSession.propDouble["ab-loop-b"].collectAsStateWithLifecycle()
  val isLoopASet = loopA?.let { it.isFinite() && it >= 0.0 } == true
  val isLoopBSet = loopB?.let { it.isFinite() && it >= 0.0 } == true

  val isPlaying = paused == false
  val activeBook by app.video.player.ui.player.AudiobookPlayback.book.collectAsStateWithLifecycle()
  val audiobook = activeBook?.takeIf { it.book.id == currentItem?.audiobook?.bookId }
  val isAudiobook = currentItem?.audiobook != null

  val bookOffsetSec = currentItem?.audiobook?.let { audiobook?.positionInBook(it.trackId, 0) }?.div(1000f) ?: 0f
  val totalDurSec = if (audiobook != null && audiobook.durationMs > 0) audiobook.durationMs / 1000f else (duration?.toFloat() ?: 0f)
  // Position ticks every second. Read it only where it is shown (the progress fill draws it, and
  // audiobooks print it) so playback does not recompose the whole mini player each second.
  fun totalPosSec(): Float {
    val currentPosSec = positionState.value?.toFloat() ?: 0f
    return if (audiobook != null) (bookOffsetSec + currentPosSec).coerceIn(0f, audiobook.durationMs / 1000f) else currentPosSec
  }
  fun progressFraction(): Float = if (totalDurSec > 0f) (totalPosSec() / totalDurSec).coerceIn(0f, 1f) else 0f

  val isYouTubeSource = app.video.player.utils.media.HttpUtils.isYouTubeUrl(currentItem?.originalUri)
  val title =
    audiobook?.book?.title
      ?: currentItem?.title?.takeIf { queueState.isExplicitQueue && it.isNotBlank() }
      ?: rawMediaTitle?.takeIf { it.isNotBlank() && (!isYouTubeSource || !app.video.player.utils.media.HttpUtils.isLikelyJunkTitle(it)) }
      ?: currentItem?.title?.takeIf { it.isNotBlank() }
      ?: "Media Track"

  // Service ownership changes before the Activity animation ends. Keep the same content/height
  // through that handoff; changing to the audio row destroys the Surface and visibly resizes it.
  val isVideoMode = !isAudioOnlyItem && enableVideoMiniPlayer &&
    (hasRealVideo || currentItem?.effectiveMediaKind() == DeclaredPlaybackMediaKind.VIDEO)

  val coverArtPath =
    currentItem?.originalUri?.takeIf { it.isNotBlank() }
      ?: currentItem?.playableUri?.takeIf { it.isNotBlank() }
  val effectiveArtworkUri = currentItem?.artworkUri
    ?: audiobook?.book?.coverUri?.takeIf { it.isNotBlank() }
  val artwork =
    rememberMiniPlayerArtwork(
      pathOrUri = if (!isVideoMode) coverArtPath else null,
      artworkUri = if (!isVideoMode) effectiveArtworkUri else null,
      isAudio = isAudioOnlyItem,
      title = currentItem?.title,
      artist = currentItem?.artist,
    )
  val coverArt = artwork?.bitmap

  val coroutineScope = rememberCoroutineScope()
  val videoSurface = remember { arrayOfNulls<MiniPlayerSurfaceView>(1) }
  var dismissOffset by remember { mutableFloatStateOf(0f) }
  var dismissOffsetY by remember { mutableFloatStateOf(0f) }
  // +1 = Previous (left->right), -1 = Next (right->left), 0 = neutral
  var trackSlideDirection by remember { mutableIntStateOf(0) }
  val dismissMotion = remember { arrayOfNulls<Job>(1) }
  val dismissYMotion = remember { arrayOfNulls<Job>(1) }
  val cardCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
  // Once thrown, the card ignores further touches and is never pulled back by state changes.
  var tossed by remember { mutableStateOf(false) }
  // Resting left, right and window width, so the throw always clears the screen edge.
  val restBounds = remember { FloatArray(3) }
  val itemId = currentItem?.stableId
  LaunchedEffect(itemId) {
    if (itemId == null || tossed) return@LaunchedEffect
    if (dismissMotion[0]?.isActive != true) {
      dismissOffset = 0f
    }
    if (dismissYMotion[0]?.isActive != true) {
      dismissOffsetY = 0f
    }
  }
  val actionHaptics = app.video.player.ui.utils.rememberAppHaptics()
  val density = LocalDensity.current
  val dismissThresholdPx = with(density) { 100.dp.toPx() }
  val dismissFlingVelocityPx = with(density) { 700.dp.toPx() }
  val trackSwipeThresholdPx = with(density) { 64.dp.toPx() }
  val trackSwipeMaxOffsetPx = with(density) { 110.dp.toPx() }
  val trackSwipeFlingVelocityPx = with(density) { 550.dp.toPx() }
  val dismissDownThresholdPx = with(density) { 26.dp.toPx() }
  val dismissDownFlingVelocityPx = with(density) { 260.dp.toPx() }
  val dismissDownGuardPx = with(density) { 14.dp.toPx() }
  val dismissDownExitPx = with(density) { 88.dp.toPx() }
  val tossClearancePx = with(density) { 32.dp.toPx() }
  val buttonTossVelocityPx = with(density) { 1_600.dp.toPx() }
  val anticipationPx = with(density) { 14.dp.toPx() }
  val towardCloseButton = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
  val reduceMotion = AppMotion.playerReducedMotion()
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  val musicSheet = LocalInAppMusicSheet.current
  val useInAppSheet = isAudioOnlyItem && musicSheet?.isAvailable == true
  val isTelevision = DeviceFormFactor.isTelevision(context)

  val launchPlayer = remember(context, isAudioOnlyItem, reduceMotion, musicSheet) {
    launch@{
      // Music opens as a live sheet in this window; video and TV keep the player screen.
      if (isAudioOnlyItem && musicSheet?.isAvailable == true) return@launch musicSheet.expand()
      val mediaId = PlaybackSession.state.value.currentItem?.stableId
      if (!PlayerSheetTransitions.holdExpansion(mediaId)) return@launch false
      videoSurface[0]?.setPlaybackActive(false)

      fun openPlayer(sheetArrived: Boolean): Boolean {
        val intent = Intent(context, PlayerActivity::class.java).apply {
          action = MediaPlaybackService.ACTION_OPEN_PLAYER
          putExtra("is_audio", isAudioOnlyItem)
          putExtra("internal_launch", true)
          putExtra("launch_source", "mini_player")
          flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val enterAnimation = if (sheetArrived || reduceMotion) 0 else R.anim.slide_in_up
        try {
          // Supply the animation at launch; setting it only in the destination's onCreate can
          // leave a default window animation running underneath the Compose sheet transition.
          context.startActivity(intent, ActivityOptions.makeCustomAnimation(context, enterAnimation, 0).toBundle())
        } catch (error: Exception) {
          PlayerSheetTransitions.releaseExpansionHold()
          android.util.Log.e("MiniPlayer", "Unable to expand player", error)
          return false
        }
        if (context is Activity && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
          @Suppress("DEPRECATION")
          context.overridePendingTransition(enterAnimation, 0)
        }
        return true
      }

      // The browser is idle and already on screen, so it runs the whole expansion. PlayerActivity
      // is created only once the sheet rests full screen, so its startup never stalls the motion.
      val animateSheet = isAudioOnlyItem && PlayerSheetTransitions.begin(PlayerSheetDestination.FULL, mediaId) { arrived ->
        val stillVisible = (context as? androidx.lifecycle.LifecycleOwner)
          ?.lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) != false
        when {
          arrived -> if (!openPlayer(sheetArrived = true)) PlayerSheetTransitions.abandonExpansion()
          // The morph could not run; still honor the tap unless the user already left the app.
          stillVisible -> openPlayer(sheetArrived = false)
          else -> PlayerSheetTransitions.releaseExpansionHold()
        }
      }
      animateSheet || openPlayer(sheetArrived = false)
    }
  }

  val deckShape = remember { RoundedCornerShape(14.dp) }
  val isDarkSurface = rememberSurfaceIsDark()
  val isWallpaperActive = LocalAppWallpaperActive.current
  val deckFallbackBg =
    when {
      isWallpaperActive && isDarkSurface -> Color(0xFF0C0F16)
      isWallpaperActive && !isDarkSurface -> Color.White
      isDarkSurface -> Color(0xFF0F1116)
      else -> Color.White
    }
  val miniPlayerShape = if (isAudioOnlyItem) deckShape else rememberMiniPlayerShape()

  /**
   * Throws the card off the screen edge in [direction], keeping the release velocity and tilt.
   * Playback is silenced at once; the session itself ends once the card has left the screen.
   */
  fun tossAway(direction: Float, velocity: Float, anticipate: Boolean) {
    if (tossed) return
    tossed = true
    actionHaptics.confirm()
    PlaybackSession.setPropertyBoolean("pause", true)
    dismissMotion[0]?.cancel()
    dismissMotion[0] = coroutineScope.launch {
      try {
        if (!reduceMotion) {
          if (anticipate) {
            // A small wind-up away from the throw makes the button toss read as deliberate.
            animate(dismissOffset, -direction * anticipationPx, animationSpec = tween(110, easing = FastOutSlowInEasing)) { value, _ ->
              dismissOffset = value
            }
          }
          val (left, right, windowWidth) = restBounds
          val clearance = (right - left) * 0.2f + tossClearancePx
          val target = if (direction > 0f) windowWidth - left + clearance else -(right + clearance)
          val launchVelocity = if (anticipate) direction * buttonTossVelocityPx else velocity
          // Ends once well past the edge instead of creeping through the spring's tail.
          val toss = spring(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = clearance * 0.5f)
          animate(dismissOffset, target, launchVelocity, toss) { value, _ -> dismissOffset = value }
        }
      } finally {
        currentOnDismiss()
      }
    }
  }

  /** Throws the card past the edge it was dragged toward, or wobbles it back home. */
  fun settleDismissOffset(velocity: Float) {
    if (tossed) return
    val offset = dismissOffset
    val towardEdge = offset != 0f && sign(velocity) == sign(offset)
    val flung = towardEdge && abs(velocity) > dismissFlingVelocityPx
    val pulledBack = !towardEdge && abs(velocity) > dismissFlingVelocityPx
    if (offset != 0f && (flung || (abs(offset) > dismissThresholdPx && !pulledBack))) {
      tossAway(sign(offset), velocity, anticipate = false)
      return
    }
    dismissMotion[0]?.cancel()
    dismissMotion[0] = coroutineScope.launch {
      if (reduceMotion) {
        dismissOffset = 0f
      } else {
        animate(offset, 0f, velocity, DismissSettleSpring) { value, _ -> dismissOffset = value }
      }
    }
  }

  /** Audio mini player horizontal swipe: left->right = Previous, right->left = Next. */
  fun settleTrackSwipe(velocity: Float) {
    if (tossed) return
    val offset = dismissOffset
    val towardEdge = offset != 0f && sign(velocity) == sign(offset)
    val flung = towardEdge && abs(velocity) > trackSwipeFlingVelocityPx
    val pulledBack = !towardEdge && abs(velocity) > trackSwipeFlingVelocityPx
    val triggered = offset != 0f && (flung || (abs(offset) > trackSwipeThresholdPx && !pulledBack))
    if (triggered) {
      actionHaptics.tick()
      trackSlideDirection = if (offset > 0f) 1 else -1
      val action =
        if (offset > 0f) MediaPlaybackService.ACTION_NOTIFICATION_PREVIOUS
        else MediaPlaybackService.ACTION_NOTIFICATION_NEXT
      context.startService(Intent(context, MediaPlaybackService::class.java).setAction(action))
    }
    dismissMotion[0]?.cancel()
    dismissMotion[0] = coroutineScope.launch {
      if (reduceMotion) {
        dismissOffset = 0f
      } else {
        val returnSpring = spring(dampingRatio = 0.74f, stiffness = 460f, visibilityThreshold = 0.5f)
        animate(offset, 0f, velocity, returnSpring) { value, _ -> dismissOffset = value }
      }
    }
  }

  /** Audio mini player downward swipe: dismisses/closes playback smoothly. */
  fun settleDismissDown(velocity: Float) {
    if (tossed) return
    val offset = dismissOffsetY
    val flungDown = velocity > dismissDownFlingVelocityPx
    val pulledUp = velocity < -dismissDownFlingVelocityPx
    if (offset > 0f && (flungDown || (offset > dismissDownThresholdPx && !pulledUp))) {
      tossed = true
      actionHaptics.confirm()
      PlaybackSession.setPropertyBoolean("pause", true)
      dismissYMotion[0]?.cancel()
      dismissYMotion[0] = coroutineScope.launch {
        try {
          if (!reduceMotion) {
            val target = maxOf(offset + dismissDownExitPx, dismissDownExitPx * 1.25f)
            val exitSpring = spring(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = 1f)
            animate(offset, target, velocity.coerceAtLeast(0f), exitSpring) { value, _ -> dismissOffsetY = value }
          }
        } finally {
          currentOnDismiss()
        }
      }
      return
    }
    dismissYMotion[0]?.cancel()
    dismissYMotion[0] = coroutineScope.launch {
      if (reduceMotion) {
        dismissOffsetY = 0f
      } else {
        val snapBackSpring = spring(dampingRatio = 0.94f, stiffness = 540f, visibilityThreshold = 0.5f)
        animate(offset, 0f, velocity, snapBackSpring) { value, _ -> dismissOffsetY = value }
      }
    }
  }

  // TV: the title area is the "open player" button, a focus stop beside the playback buttons.
  val tvOpenPlayer =
    if (isTelevision) {
      Modifier
        .tvFocusHighlight(RoundedCornerShape(12.dp))
        .clickable { if (!tossed) launchPlayer() }
        .padding(horizontal = 8.dp, vertical = 4.dp)
    } else {
      Modifier
    }

  val borderScale = rememberSurfaceBorderScale()
  val gestureCardModifier = Modifier
    .then(if (!isTelevision) Modifier.systemGestureExclusion() else Modifier)
    .onPlaced { cardCoords[0] = it }
    .onGloballyPositioned { coordinates ->
      NavigationBarState.miniPlayerHeight = with(density) { coordinates.size.height.toDp() }
      // Measured before the toss offset, so these stay the card's resting bounds.
      val bounds = coordinates.boundsInRoot()
      restBounds[0] = bounds.left
      restBounds[1] = bounds.right
      restBounds[2] = coordinates.findRootCoordinates().size.width.toFloat()
    }
    .graphicsLayer {
      translationX = dismissOffset
      translationY = dismissOffsetY
      val width = size.width.takeIf { it > 0f } ?: 1f
      val tiltScale = if (isAudioOnlyItem) DISMISS_TILT_DEGREES * 0.45f else DISMISS_TILT_DEGREES
      rotationZ = (dismissOffset / width * tiltScale)
        .coerceIn(-DISMISS_MAX_TILT_DEGREES, DISMISS_MAX_TILT_DEGREES)
      if (dismissOffsetY > 0f) {
        val frac = (dismissOffsetY / dismissDownExitPx).coerceIn(0f, 1f)
        val scale = 1f - frac * 0.05f
        scaleX = scale
        scaleY = scale
        alpha = (1f - frac * 1.05f).coerceIn(0f, 1f)
      }
      transformOrigin = TransformOrigin(0.5f, 1f)
    }
    .then(
      if (isAudioOnlyItem) {
        Modifier.playerSheetAnchor(
          PlayerSheetDestination.MINI,
          currentItem?.stableId,
          deckShape,
          deckFallbackBg,
        )
      } else {
        Modifier
      },
    )
    .then(
      when {
        // A remote cannot drag; the title and the buttons cover expanding and dismissing.
        isTelevision -> Modifier
        useInAppSheet ->
          // The live sheet follows the finger from the first pixel; touching down starts warming it.
          Modifier.inAppMusicSheetDrag(
            state = musicSheet,
            collapsing = false,
            enabled = !tossed,
            onDown = musicSheet::prewarm,
          )
        else ->
          Modifier.swipeUpToFullPlayer(
            mediaId = currentItem?.stableId,
            animateSheet = isAudioOnlyItem,
            onExpand = { !tossed && launchPlayer() },
          )
      },
    )
    .pointerInput(isAudioOnlyItem, dismissThresholdPx, trackSwipeThresholdPx, dismissFlingVelocityPx, reduceMotion, isTelevision) {
      if (isTelevision) return@pointerInput
      val velocityTracker = VelocityTracker()
      var armed = false
      var rawTrackOffset = 0f
      val activeThreshold = if (isAudioOnlyItem) trackSwipeThresholdPx else dismissThresholdPx
      detectHorizontalDragGestures(
        onDragStart = {
          if (!tossed) {
            dismissMotion[0]?.cancel()
            velocityTracker.resetTracking()
            rawTrackOffset = dismissOffset
            armed = abs(dismissOffset) > activeThreshold
          }
        },
        onDragEnd = {
          val vx = velocityTracker.calculateVelocity().x
          if (isAudioOnlyItem) settleTrackSwipe(vx) else settleDismissOffset(vx)
        },
        onDragCancel = {
          if (isAudioOnlyItem) settleTrackSwipe(0f) else settleDismissOffset(0f)
        },
        onHorizontalDrag = { change, dragAmount ->
          change.consume()
          if (!tossed) {
            if (isAudioOnlyItem) {
              rawTrackOffset += dragAmount
              val mag = abs(rawTrackOffset)
              val damped =
                if (mag <= trackSwipeThresholdPx) rawTrackOffset
                else sign(rawTrackOffset) * (trackSwipeThresholdPx + (mag - trackSwipeThresholdPx) * 0.35f)
                  .coerceAtMost(trackSwipeMaxOffsetPx)
              dismissOffset = damped
              velocityTracker.addPosition(change.uptimeMillis, Offset(rawTrackOffset, 0f))
            } else {
              dismissOffset += dragAmount
              // The card moves with the finger, so track its offset rather than local positions.
              velocityTracker.addPosition(change.uptimeMillis, Offset(dismissOffset, 0f))
            }
            val crossed = abs(dismissOffset) > activeThreshold
            if (crossed != armed) {
              armed = crossed
              if (crossed) actionHaptics.tick()
            }
          }
        },
      )
    }
    .then(
      if (isAudioOnlyItem && !isTelevision) {
        Modifier.pointerInput(dismissDownThresholdPx, dismissDownFlingVelocityPx, dismissDownGuardPx, reduceMotion) {
          fun rootY(change: androidx.compose.ui.input.pointer.PointerInputChange): Float =
            cardCoords[0]?.takeIf { it.isAttached }?.localToRoot(change.position)?.y ?: change.position.y

          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var overSlop = 0f
            val slopChange =
              awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                val dx = abs(change.position.x - down.position.x)
                val dy = change.position.y - down.position.y
                // Only claim downward drags when vertical motion dominates and horizontal swipe hasn't taken over.
                if (over > 0f && !tossed && abs(dismissOffset) <= dismissDownGuardPx && dy >= dx) {
                  change.consume()
                  overSlop = over
                }
              } ?: return@awaitEachGesture

            dismissYMotion[0]?.cancel()
            val tracker = VelocityTracker()
            var lastY = rootY(slopChange)
            var armed = false
            dismissOffsetY = overSlop.coerceAtLeast(0f)
            tracker.addPosition(slopChange.uptimeMillis, Offset(0f, dismissOffsetY))
            var released = false
            try {
              while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == slopChange.id } ?: break
                if (!change.pressed) {
                  change.consume()
                  released = true
                  settleDismissDown(tracker.calculateVelocity().y)
                  break
                }
                val y = rootY(change)
                val delta = y - lastY
                lastY = y
                dismissOffsetY = (dismissOffsetY + delta).coerceIn(0f, dismissDownExitPx * 1.25f)
                tracker.addPosition(change.uptimeMillis, Offset(0f, dismissOffsetY))
                val crossed = dismissOffsetY > dismissDownThresholdPx
                if (crossed != armed) {
                  armed = crossed
                  if (crossed) actionHaptics.tick()
                }
                change.consume()
              }
            } finally {
              if (!released && !tossed) settleDismissDown(0f)
            }
          }
        }
      } else {
        Modifier
      },
    )
    .then(
      when {
        isTelevision ->
          // A clickable card is a single focus stop that hides its own buttons from the D-pad.
          Modifier.tvFocusHighlight(miniPlayerShape, clipToShape = false).focusGroup()
        isVideoMode ->
          // Video mini player handles single-tap internally to toggle its Option C1 overlay controls.
          Modifier
        else ->
          Modifier.clickable { if (!tossed) launchPlayer() }
      },
    )

  if (isVideoMode) {
    // YouTube PiP-style floating video mini-player (Option C1): unobstructed video by default,
    // single tap fades in micro corner Fullscreen/Close buttons + centered Play/Pause (auto-hides in 3s).
    var showVideoControls by remember { mutableStateOf(false) }
    var videoControlsTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(showVideoControls, isPlaying, videoControlsTick) {
      if (showVideoControls && isPlaying) {
        delay(3_000L)
        showVideoControls = false
      }
    }
    val vw = videoWidth
    val vh = videoHeight
    val sourceAspect = videoAspectRaw?.toFloat()?.takeIf { it.isFinite() && it > 0f }
      ?: if (vw != null && vh != null && vw > 0L && vh > 0L) {
        vw.toFloat() / vh.toFloat()
      } else {
        16f / 9f
      }
    val rotation = ((videoRotate ?: 0) % 360 + 360) % 360
    val aspect = if (rotation == 90 || rotation == 270) 1f / sourceAspect else sourceAspect
    val safeAspect = aspect.coerceIn(0.62f, 2.0f)
    val cardWidth = if (safeAspect < 1f) 124.dp else 212.dp
    val videoCardShape = RoundedCornerShape(14.dp)

    val videoAccentStart = MaterialTheme.colorScheme.primary
    val videoAccentEnd = MaterialTheme.colorScheme.tertiary

    Box(
      modifier = Modifier.fillMaxWidth(),
      contentAlignment = Alignment.BottomEnd,
    ) {
      Box(
        modifier = gestureCardModifier
          .then(
            if (!isTelevision) {
              Modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
              ) {
                if (!tossed) {
                  showVideoControls = !showVideoControls
                  videoControlsTick++
                }
              }
            } else {
              Modifier
            },
          )
          .miniPlayerHorizonEffect(
            cornerRadius = 14.dp,
            glowStart = videoAccentStart,
            glowEnd = videoAccentEnd,
            glowAlpha = if (isDarkSurface) 0.44f else 0.28f,
            scrimAlpha = if (isDarkSurface) 0.46f else 0.20f,
            rimTopColor = if (borderScale > 0f) Color.White.copy(alpha = 0.38f * borderScale) else Color.Transparent,
            rimSideColor = if (borderScale > 0f) Color.White.copy(alpha = 0.16f * borderScale) else Color.Transparent,
          )
          .shadow(
            elevation = 12.dp,
            shape = videoCardShape,
            ambientColor = Color.Black.copy(alpha = 0.55f),
            spotColor = Color.Black.copy(alpha = 0.55f),
          )
          .clip(videoCardShape)
          .background(Color.Black)
          .then(
            if (borderScale > 0f) {
              Modifier.border(1.dp, Color.White.copy(alpha = 0.18f * borderScale), videoCardShape)
            } else {
              Modifier
            },
          )
          .width(cardWidth)
          .aspectRatio(safeAspect),
      ) {
        // Full edge-to-edge live MPV video surface
        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { MiniPlayerSurfaceView(it).also { surface -> videoSurface[0] = surface } },
          onReset = null,
          update = { it.setPlaybackActive(detachedPlaybackActive) },
          onRelease = {
            it.releaseRenderer()
            if (videoSurface[0] === it) videoSurface[0] = null
          },
        )

        // Option C1 tap-to-show overlay: micro corner Fullscreen/Close + centered Play/Pause.
        AnimatedVisibility(
          visible = showVideoControls,
          enter = fadeIn(tween(if (reduceMotion) 0 else 180)),
          exit = fadeOut(tween(if (reduceMotion) 0 else 220)),
          modifier = Modifier.fillMaxSize(),
        ) {
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Color(0xFF080A0F).copy(alpha = 0.40f)),
          ) {
            // Top-left micro Fullscreen / Expand button (explicit 26dp size, no 48dp bloat)
            val expandLabel = stringResource(R.string.scopes_expand)
            val expandInteraction = remember { MutableInteractionSource() }
            Box(
              modifier = Modifier
                .align(Alignment.TopStart)
                .padding(7.dp)
                .size(26.dp)
                .appPressFeedback(expandInteraction, pressedScale = 0.88f, reduceMotion = reduceMotion)
                .clip(CircleShape)
                .background(Color(0xFF0A0C10).copy(alpha = 0.62f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(interactionSource = expandInteraction, indication = null) {
                  if (!tossed) {
                    showVideoControls = false
                    launchPlayer()
                  }
                }
                .semantics { contentDescription = expandLabel },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.ZoomOutMap,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(13.dp),
              )
            }

            // Top-right micro Close button (explicit 26dp size, no 48dp bloat)
            val closeLabel = stringResource(R.string.ui_close)
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
              modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
                .size(26.dp)
                .appPressFeedback(closeInteraction, pressedScale = 0.88f, reduceMotion = reduceMotion)
                .clip(CircleShape)
                .background(Color(0xFF0A0C10).copy(alpha = 0.62f))
                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                .clickable(interactionSource = closeInteraction, indication = null) {
                  tossAway(towardCloseButton, velocity = 0f, anticipate = true)
                }
                .semantics { contentDescription = closeLabel },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Close,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp),
              )
            }

            // Center 38dp Play/Pause button
            val videoPlayLabel = stringResource(if (isPlaying) R.string.audiobook_pause else R.string.ui_play)
            val playInteraction = remember { MutableInteractionSource() }
            Box(
              modifier = Modifier
                .align(Alignment.Center)
                .size(38.dp)
                .appPressFeedback(playInteraction, pressedScale = 0.90f, reduceMotion = reduceMotion)
                .clip(CircleShape)
                .background(Color(0xFF0A0C10).copy(alpha = 0.72f))
                .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                .clickable(interactionSource = playInteraction, indication = null) {
                  actionHaptics.selection(true)
                  videoControlsTick++
                  context.startService(
                    Intent(context, MediaPlaybackService::class.java).setAction(
                      MediaPlaybackService.ACTION_NOTIFICATION_PLAY_PAUSE,
                    ),
                  )
                }
                .semantics { contentDescription = videoPlayLabel },
              contentAlignment = Alignment.Center,
            ) {
              AnimatedIcon(
                imageVector = if (isPlaying) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
                reduceMotion = reduceMotion,
              )
            }
          }
        }

        // Bottom edge thin YouTube-style progress line (draws without recomposing card every tick)
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .height(2.5.dp)
            .align(Alignment.BottomCenter)
            .drawBehind {
              drawRect(color = Color.White.copy(alpha = 0.28f))
              val frac = progressFraction().coerceIn(0f, 1f)
              if (frac > 0f) {
                drawRect(
                  color = Color(0xFFFF0033),
                  size = Size(size.width * frac, size.height),
                )
              }
            },
        )
      }
    }
    return
  }

  // M3 · Deck Match Audio Mini Player: matches Now Deck 14dp corners, edge-to-edge 56dp poster,
  // separated circular controls, live elapsed/total time, and automatic adaptation to all 5
  // SurfaceInterfaceStyles (Dark / Light / Wallpaper).
  val interfaceStyle = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val retroPalette = interfaceStyle.retroPaletteOrNull()
  val sigPalette = interfaceStyle.signaturePaletteOrNull()
  val activeDeckShape = remember(retroPalette, sigPalette) {
    when {
      retroPalette != null -> RoundedCornerShape(0.dp)
      sigPalette != null -> RoundedCornerShape(sigPalette.cardCornerRadius)
      else -> deckShape
    }
  }
  val fallbackBg =
    when {
      retroPalette != null -> retroPalette.surface
      sigPalette != null -> sigPalette.surface
      isWallpaperActive && isDarkSurface -> deckFallbackBg.copy(alpha = 0.88f)
      isWallpaperActive && !isDarkSurface -> deckFallbackBg.copy(alpha = 0.90f)
      else -> deckFallbackBg
    }
  val glassTint =
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(
      alpha = if (isDarkSurface) 0.56f else 0.72f,
    )
  val deckFg =
    when {
      retroPalette != null -> retroPalette.ink
      sigPalette != null -> sigPalette.ink
      interfaceStyle == SurfaceInterfaceStyle.MaterialExpressive ||
        interfaceStyle == SurfaceInterfaceStyle.FrostedSatin ||
        interfaceStyle == SurfaceInterfaceStyle.LiquidGlass -> MaterialTheme.colorScheme.onSurface
      isDarkSurface -> Color(0xFFF5F7FA)
      else -> Color(0xFF111318)
    }
  val controlBg =
    when {
      retroPalette != null -> retroPalette.surfaceAlt
      sigPalette != null -> sigPalette.surfaceAlt
      interfaceStyle == SurfaceInterfaceStyle.MinimalOutline -> Color.Transparent
      else -> deckFg.copy(alpha = if (isDarkSurface) 0.10f else 0.07f)
    }
  val controlBorder =
    when {
      retroPalette != null -> BorderStroke(2.dp, retroPalette.border)
      sigPalette != null -> sigPalette.toBorderStroke(1f)
      interfaceStyle == SurfaceInterfaceStyle.MinimalOutline -> BorderStroke(0.9.dp, deckFg.copy(alpha = 0.28f))
      else -> null
    }
  val progressColor = MaterialTheme.colorScheme.primary
  val progressTrackColor = deckFg.copy(alpha = if (isDarkSurface) 0.16f else 0.12f)
  val playIconTint = MaterialTheme.colorScheme.onPrimary

  val sendTransportAction: (String) -> Unit = { action ->
    context.startService(
      Intent(context, MediaPlaybackService::class.java).setAction(action),
    )
  }

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .graphicsLayer { clip = dismissOffsetY > 0f },
  ) {
    // Live GPU-driven swipe hint badges tucked behind the sliding card edges
    if (dismissOffset > 4f || dismissOffset < -4f) {
      val prevFraction = (dismissOffset / trackSwipeThresholdPx).coerceIn(0f, 1f)
      val nextFraction = (-dismissOffset / trackSwipeThresholdPx).coerceIn(0f, 1f)
      val hintShape = if (retroPalette != null) RoundedCornerShape(0.dp) else CircleShape
      if (prevFraction > 0f) {
        val armed = prevFraction >= 1f
        Box(
          modifier = Modifier
            .align(Alignment.CenterStart)
            .padding(start = 14.dp)
            .size(36.dp)
            .graphicsLayer {
              alpha = prevFraction
              val s = 0.72f + 0.28f * prevFraction + (if (armed) 0.08f else 0f)
              scaleX = s
              scaleY = s
            }
            .clip(hintShape)
            .background(if (armed) progressColor else deckFg.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.SkipPrevious,
            contentDescription = null,
            tint = if (armed) playIconTint else deckFg,
            modifier = Modifier.size(19.dp),
          )
        }
      }
      if (nextFraction > 0f) {
        val armed = nextFraction >= 1f
        Box(
          modifier = Modifier
            .align(Alignment.CenterEnd)
            .padding(end = 14.dp)
            .size(36.dp)
            .graphicsLayer {
              alpha = nextFraction
              val s = 0.72f + 0.28f * nextFraction + (if (armed) 0.08f else 0f)
              scaleX = s
              scaleY = s
            }
            .clip(hintShape)
            .background(if (armed) progressColor else deckFg.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.SkipNext,
            contentDescription = null,
            tint = if (armed) playIconTint else deckFg,
            modifier = Modifier.size(19.dp),
          )
        }
      }
    }

  val cardCornerDp = when {
    retroPalette != null -> 0.dp
    sigPalette != null -> sigPalette.cardCornerRadius
    else -> 14.dp
  }
  val hasHardShadow = retroPalette != null || sigPalette?.hardShadowColor != null
  val defaultHorizonStart = MaterialTheme.colorScheme.primary
  val defaultHorizonEnd = MaterialTheme.colorScheme.tertiary
  val sampledHorizonColors by produceState<Pair<Color, Color>?>(initialValue = null, key1 = coverArt, key2 = hasHardShadow) {
    value =
      if (hasHardShadow || coverArt == null) null
      else withContext(Dispatchers.Default) { sampleMiniPlayerHorizonColors(coverArt) }
  }
  val sampled = sampledHorizonColors
  val targetHorizonStart =
    when {
      sigPalette != null && sigPalette.isDark -> sigPalette.primary
      sampled != null -> sampled.first
      else -> defaultHorizonStart
    }
  val targetHorizonEnd =
    when {
      sigPalette != null && sigPalette.isDark -> sigPalette.primary
      sampled != null -> sampled.second
      else -> defaultHorizonEnd
    }
  val animatedHorizonStart by androidx.compose.animation.animateColorAsState(
    targetValue = targetHorizonStart,
    animationSpec = if (reduceMotion) tween(0) else tween(420, easing = FastOutSlowInEasing),
    label = "miniHorizonGlowStart",
  )
  val animatedHorizonEnd by androidx.compose.animation.animateColorAsState(
    targetValue = targetHorizonEnd,
    animationSpec = if (reduceMotion) tween(0) else tween(420, easing = FastOutSlowInEasing),
    label = "miniHorizonGlowEnd",
  )
  val rimTopColor =
    when {
      borderScale <= 0f -> Color.Transparent
      sigPalette != null -> sigPalette.primary.copy(alpha = (if (sigPalette.isDark) 0.54f else 0.30f) * borderScale)
      isDarkSurface -> Color.White.copy(alpha = (if (isWallpaperActive) 0.44f else 0.40f) * borderScale)
      else -> Color.Black.copy(alpha = 0.14f * borderScale)
    }
  val rimSideColor =
    when {
      borderScale <= 0f -> Color.Transparent
      sigPalette != null -> sigPalette.primary.copy(alpha = (if (sigPalette.isDark) 0.24f else 0.14f) * borderScale)
      isDarkSurface -> Color.White.copy(alpha = (if (isWallpaperActive) 0.18f else 0.15f) * borderScale)
      else -> Color.Black.copy(alpha = 0.08f * borderScale)
    }

  LiquidGlassSurface(
    modifier = gestureCardModifier.miniPlayerHorizonEffect(
      cornerRadius = cardCornerDp,
      glowStart = animatedHorizonStart,
      glowEnd = animatedHorizonEnd,
      glowAlpha = when {
        hasHardShadow -> 0f
        sigPalette != null && sigPalette.isDark -> 0.42f
        isDarkSurface -> 0.50f
        else -> 0.30f
      },
      scrimAlpha = when {
        hasHardShadow -> 0f
        isDarkSurface && isWallpaperActive -> 0.50f
        isDarkSurface -> 0.44f
        else -> 0.18f
      },
      rimTopColor = rimTopColor,
      rimSideColor = rimSideColor,
      enabled = !hasHardShadow,
    ),
    shape = activeDeckShape,
    style = LiquidGlassStyle.MiniPlayer,
    glassColor = glassTint,
    fallbackColor = fallbackBg,
    contentColor = deckFg,
    cornerRadius = cardCornerDp,
  ) {
    val posterLeftCorner = when {
      retroPalette != null -> 0.dp
      sigPalette != null -> sigPalette.cardCornerRadius
      else -> 14.dp
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(64.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Edge-to-edge 64dp square poster matching Now Deck
        val artworkPlayingScale by animateFloatAsState(
          targetValue = if (isPlaying) 1f else 0.92f,
          animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.60f, stiffness = 360f),
          label = "miniArtworkPlayingScale",
        )
        Box(
          modifier = Modifier
            .size(64.dp)
            .graphicsLayer {
              scaleX = artworkPlayingScale
              scaleY = artworkPlayingScale
            }
            .clip(RoundedCornerShape(topStart = posterLeftCorner, bottomStart = posterLeftCorner))
            .background(deckFg.copy(alpha = 0.08f)),
          contentAlignment = Alignment.Center,
        ) {
          val artworkImageBitmap = remember(coverArt) { coverArt?.asImageBitmap() }
          var lastArtworkBitmap by remember { mutableStateOf(artworkImageBitmap) }
          SideEffect {
            if (artworkImageBitmap != null) lastArtworkBitmap = artworkImageBitmap
          }
          val displayBitmap = artworkImageBitmap ?: lastArtworkBitmap
          val animatedDrawable = rememberMotionArtworkDrawable(artwork?.motionArtwork)
          AnimatedContent(
            targetState = Pair(animatedDrawable != null, displayBitmap),
            transitionSpec = {
              if (reduceMotion) {
                EnterTransition.None togetherWith ExitTransition.None
              } else {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                  scaleIn(spring(dampingRatio = 0.72f, stiffness = 420f), initialScale = 0.88f))
                  .togetherWith(
                    fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                      scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = 1.06f),
                  )
              }
            },
            label = "miniAudioArtworkCrossfade",
          ) { (hasMotion, imgBitmap) ->
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              if (hasMotion && animatedDrawable != null) {
                MotionArtworkImage(
                  drawable = animatedDrawable,
                  isPlaying = isPlaying,
                  modifier = Modifier.fillMaxSize(),
                )
              } else if (imgBitmap != null) {
                Image(
                  bitmap = imgBitmap,
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize(),
                )
              } else {
                Icon(
                  imageVector = if (isAudioOnlyItem) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.Videocam,
                  contentDescription = null,
                  tint = progressColor,
                  modifier = Modifier.size(22.dp),
                )
              }
            }
          }
        }
        Box(
          modifier = Modifier
            .width(
              when {
                retroPalette != null || sigPalette?.hardShadowColor != null -> 1.5.dp
                else -> 1.dp
              },
            )
            .height(64.dp)
            .background(
              retroPalette?.border
                ?: sigPalette?.border?.copy(alpha = if (sigPalette.borderRespectsScale) (sigPalette.border.alpha * borderScale).coerceIn(0f, 1f) else sigPalette.border.alpha)
                ?: deckFg.copy(alpha = if (borderScale > 0f) 0.12f * borderScale else 0f),
            ),
        )

      // Title & Artist / Live Status
      Column(
        modifier = Modifier.weight(1f).then(tvOpenPlayer),
        verticalArrangement = Arrangement.Center,
      ) {
        MiniTrackTitleText(
          trackKey = currentItem?.stableId ?: currentItem?.originalUri ?: audiobook?.book?.id ?: title,
          title = title,
          slideDirection = trackSlideDirection,
          reduceMotion = reduceMotion,
        )
        val artistName = currentItem?.artist?.takeIf { it.isNotBlank() }
        val stateLabel = stringResource(if (isPlaying) R.string.notification_playing else R.string.downloads_paused)
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (!isAudioOnlyItem) {
            Icon(
              imageVector = Icons.RoundedFilled.Videocam,
              contentDescription = null,
              tint = progressColor,
              modifier = Modifier.size(12.dp),
            )
          }
          if (isLoopASet || isLoopBSet) {
            val loopDescription = stringResource(R.string.btn_label_ab_loop)
            AbLoopIcon(
              modifier = Modifier.size(16.dp).semantics { contentDescription = loopDescription },
              tint = progressColor,
              isASet = isLoopASet,
              isBSet = isLoopBSet,
            )
          }
          MiniPlayerStatusText(
            audiobookAuthor = audiobook?.book?.author?.takeIf { it.isNotBlank() },
            audiobookDurationMs = audiobook?.durationMs,
            isAudioOnlyItem = isAudioOnlyItem,
            artistName = artistName,
            stateLabel = stateLabel,
            totalPosSec = { totalPosSec() },
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Play/Pause (with circular progress ring) + Next; Previous is handled by left->right swipe.
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val dashedSig = sigPalette?.takeIf { it.useDashedBorders }
        val btnCorner = when {
          retroPalette != null -> 0.dp
          sigPalette != null && sigPalette.controlCornerRadius <= 4.dp -> sigPalette.controlCornerRadius
          else -> 999.dp
        }
        val playShape = when {
          retroPalette != null -> RoundedCornerShape(0.dp)
          sigPalette != null && sigPalette.controlCornerRadius <= 4.dp -> RoundedCornerShape(sigPalette.controlCornerRadius)
          else -> CircleShape
        }
        val audioPlayLabel = stringResource(if (isPlaying) R.string.audiobook_pause else R.string.ui_play)
        val playInteraction = remember { MutableInteractionSource() }
        val playToggleScale by animateFloatAsState(
          targetValue = if (isPlaying) 1f else 0.94f,
          animationSpec = if (reduceMotion) tween(0) else spring(dampingRatio = 0.62f, stiffness = 460f),
          label = "miniPlayToggleScale",
        )
        Box(
          modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
              scaleX = playToggleScale
              scaleY = playToggleScale
            }
            .appPressFeedback(playInteraction, pressedScale = 0.90f, reduceMotion = reduceMotion)
            .drawBehind {
              if (retroPalette != null) {
                // Crisp square retro frame track + bottom-to-top fill bar
                val strokePx = 2.5.dp.toPx()
                val inset = strokePx / 2f
                drawRect(
                  color = progressTrackColor,
                  topLeft = Offset(inset, inset),
                  size = Size(size.width - strokePx, size.height - strokePx),
                  style = Stroke(width = strokePx),
                )
                val fraction = progressFraction().coerceIn(0f, 1f)
                if (fraction > 0f) {
                  val barH = 3.5.dp.toPx()
                  drawRect(
                    color = progressColor,
                    topLeft = Offset(0f, size.height - barH),
                    size = Size(size.width * fraction, barH),
                  )
                }
              } else {
                val strokePx = 2.6.dp.toPx()
                val inset = strokePx / 2f
                val arcTopLeft = Offset(inset, inset)
                val arcSize = Size(size.width - strokePx, size.height - strokePx)
                val ringStroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                drawArc(
                  color = progressTrackColor,
                  startAngle = 0f,
                  sweepAngle = 360f,
                  useCenter = false,
                  topLeft = arcTopLeft,
                  size = arcSize,
                  style = ringStroke,
                )
                val fraction = progressFraction().coerceIn(0f, 1f)
                if (fraction > 0f) {
                  drawArc(
                    color = progressColor,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = ringStroke,
                  )
                }
              }
            }
            .clickable(interactionSource = playInteraction, indication = null) {
              actionHaptics.selection(true)
              sendTransportAction(MediaPlaybackService.ACTION_NOTIFICATION_PLAY_PAUSE)
            }
            .semantics { contentDescription = audioPlayLabel },
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .size(38.dp)
              .then(if (hasHardShadow) Modifier.padding(end = 1.5.dp, bottom = 1.5.dp) else Modifier)
              .then(
                when {
                  retroPalette != null -> Modifier.retroHardShadow(interfaceStyle, offset = 1.5.dp)
                  sigPalette?.hardShadowColor != null ->
                    Modifier.neoBrutalShadow(interfaceStyle, offset = 1.5.dp, cornerRadius = btnCorner)
                  else -> Modifier
                },
              )
              .clip(playShape)
              .background(progressColor, playShape)
              .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = if (btnCorner > 20.dp) 19.dp else btnCorner))
              .then(
                when {
                  retroPalette != null -> Modifier.border(2.dp, retroPalette.border, playShape)
                  dashedSig != null -> Modifier.voidDashedBorder(
                    enabled = true,
                    color = Color.White.copy(alpha = 0.85f),
                    cornerRadius = btnCorner,
                    strokeWidth = 0.9.dp,
                    dashLength = 3.dp,
                    gapLength = 2.dp,
                  )
                  sigPalette != null ->
                    sigPalette.toBorderStroke(borderScale)?.let { Modifier.border(it, playShape) } ?: Modifier
                  else -> Modifier
                },
              ),
            contentAlignment = Alignment.Center,
          ) {
            AnimatedIcon(
              imageVector = if (isPlaying) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
              contentDescription = null,
              tint = playIconTint,
              modifier = Modifier.size(20.dp),
              reduceMotion = reduceMotion,
            )
          }
        }

        val nextShape = playShape
        val nextLabel = stringResource(R.string.pref_gesture_media_next)
        val nextInteraction = remember { MutableInteractionSource() }
        val nextKickX = remember { androidx.compose.animation.core.Animatable(0f) }
        Box(
          modifier = Modifier
            .size(36.dp)
            .graphicsLayer { translationX = nextKickX.value }
            .appPressFeedback(nextInteraction, pressedScale = 0.86f, reduceMotion = reduceMotion)
            .then(if (hasHardShadow) Modifier.padding(end = 1.5.dp, bottom = 1.5.dp) else Modifier)
            .then(
              when {
                retroPalette != null -> Modifier.retroHardShadow(interfaceStyle, offset = 1.5.dp)
                sigPalette?.hardShadowColor != null ->
                  Modifier.neoBrutalShadow(interfaceStyle, offset = 1.5.dp, cornerRadius = btnCorner)
                else -> Modifier
              },
            )
            .clip(nextShape)
            .background(controlBg, nextShape)
            .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = if (btnCorner > 18.dp) 18.dp else btnCorner))
            .then(
              when {
                dashedSig != null -> Modifier.voidDashedBorder(
                  enabled = true,
                  color = dashedSig.border.copy(
                    alpha = if (dashedSig.borderRespectsScale) (dashedSig.border.alpha * borderScale).coerceIn(0f, 1f) else dashedSig.border.alpha,
                  ),
                  cornerRadius = btnCorner,
                  strokeWidth = 0.9.dp,
                  dashLength = 3.dp,
                  gapLength = 2.dp,
                )
                controlBorder != null -> Modifier.border(controlBorder, nextShape)
                else -> Modifier
              },
            )
            .clickable(interactionSource = nextInteraction, indication = null) {
              actionHaptics.tick()
              trackSlideDirection = -1
              if (!reduceMotion) {
                coroutineScope.launch {
                  nextKickX.snapTo(6f)
                  nextKickX.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 600f))
                }
              }
              sendTransportAction(MediaPlaybackService.ACTION_NOTIFICATION_NEXT)
            }
            .semantics { contentDescription = nextLabel },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.SkipNext,
            contentDescription = null,
            tint = deckFg,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      }
    }
  }
  }
}

/** A stable surface across the mini player's enter/exit animation and service handoff. */
private class MiniPlayerSurfaceView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
  private var playbackActive = false
  private var previousSubtitleVisibility: Boolean? = null

  init {
    setZOrderMediaOverlay(true)
    holder.addCallback(this)
  }

  fun setPlaybackActive(active: Boolean) {
    playbackActive = active
    if (active) {
      attachIfReady()
      if (PlaybackSession.isRendererReadyFor(this)) hideSubtitles()
    } else {
      restoreSubtitleVisibility()
    }
    // Keep the outgoing Surface until the fullscreen owner replaces it or Android destroys it.
    // An ownership flag alone must not blank the source while its window is still visible.
  }

  private fun attachIfReady() {
    if (!playbackActive || !isAttachedToWindow || !holder.surface.isValid ||
      !MediaPlaybackService.isForegroundActive() || PlaybackSession.isSurfaceAttachedTo(this)
    ) return
    PlaybackSession.bindSurface(
      surface = holder.surface,
      width = width,
      height = height,
      owner = this,
      ownerIsActive = { playbackActive && isAttachedToWindow && MediaPlaybackService.isForegroundActive() },
      onRendererReady = {
        if (playbackActive && MediaPlaybackService.isForegroundActive() && PlaybackSession.isRendererReadyFor(this)) {
          hideSubtitles()
          if (PlaybackSession.getPropertyBoolean("pause") == true) {
            PlaybackSession.redrawVideoFrame()
          }
        }
      },
    )
  }

  private fun hideSubtitles() {
    if (previousSubtitleVisibility != null) return
    previousSubtitleVisibility = PlaybackSession.getPropertyBoolean("sub-visibility") ?: true
    PlaybackSession.setPropertyBoolean("sub-visibility", false)
  }

  private fun restoreSubtitleVisibility() {
    val previous = previousSubtitleVisibility ?: return
    previousSubtitleVisibility = null
    if (PlaybackSession.isSurfaceAttachedTo(this)) {
      PlaybackSession.setPropertyBoolean("sub-visibility", previous)
    }
  }

  fun releaseRenderer() {
    playbackActive = false
    restoreSubtitleVisibility()
    PlaybackSession.unbindSurface(this)
  }

  override fun surfaceCreated(holder: SurfaceHolder) = attachIfReady()

  override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
    if (!PlaybackSession.resizeSurface(width, height, this)) attachIfReady()
  }

  override fun surfaceDestroyed(holder: SurfaceHolder) {
    // Retain the active flag: Android can recreate this Surface without a Compose update.
    restoreSubtitleVisibility()
    PlaybackSession.unbindSurface(this)
  }
}

private data class MiniPlayerArtwork(
  val bitmap: Bitmap?,
  val motionArtwork: ByteArray? = null,
)

/** Only the current audio mini-player decodes motion frames; notifications remain static. */
@Composable
private fun rememberMiniPlayerArtwork(
  pathOrUri: String?,
  artworkUri: String?,
  isAudio: Boolean = true,
  title: String? = null,
  artist: String? = null,
): MiniPlayerArtwork? {
  val context = LocalContext.current
  val repository = koinInject<app.video.player.domain.thumbnail.ThumbnailRepository>()
  val revision by repository.cacheRevision.collectAsState()
  val generator by koinInject<app.video.player.preferences.BrowserPreferences>().thumbnailGenerator.collectAsState()
  var artwork by remember(pathOrUri, artworkUri, isAudio, title, artist, generator, revision) {
    mutableStateOf<MiniPlayerArtwork?>(null)
  }

  LaunchedEffect(pathOrUri, artworkUri, isAudio, title, artist, generator, revision) {
    if (pathOrUri.isNullOrBlank() && artworkUri.isNullOrBlank()) {
      artwork = null
      return@LaunchedEffect
    }
    artwork = withContext(Dispatchers.IO) {
      val replaceEmbedded = isAudio && repository.browserPreferences.replaceEmbeddedWithOnlineMusicArtwork.get()
      if (replaceEmbedded) {
        val cached = repository.onlineMusicArtworkRepository.getCachedArtworkBitmap(pathOrUri, title, artist, 168, 168)
        if (cached != null) {
          return@withContext MiniPlayerArtwork(bitmap = cached)
        }
      }
      val nativeArtworkUri = artworkUri?.takeUnless {
        isLocalArtworkSource(pathOrUri) && runCatching { Uri.parse(it).authority == android.provider.MediaStore.AUTHORITY }.getOrDefault(false)
      }
      if (!nativeArtworkUri.isNullOrBlank()) {
        EmbeddedArtworkResolver.decodeArtworkUri(context, nativeArtworkUri)?.let {
          return@withContext MiniPlayerArtwork(bitmap = it)
        }
      }
      if (isLocalArtworkSource(pathOrUri)) {
        val repoArt = repository.getArtwork(
          source = pathOrUri,
          artworkUri = artworkUri,
          isAudio = isAudio,
          widthPx = 168,
          heightPx = 168,
          title = title,
          artist = artist,
        )
        if (repoArt != null) {
          return@withContext MiniPlayerArtwork(bitmap = repoArt)
        }
      }
      val localEmbedded = runCatching {
        if (pathOrUri.isNullOrBlank()) return@runCatching null
        val cleanPath =
          when {
            pathOrUri.startsWith("file://", ignoreCase = true) -> Uri.parse(pathOrUri).path
            pathOrUri.startsWith("content://", ignoreCase = true) -> null
            else -> pathOrUri
          }
        val retriever = MediaMetadataRetriever()
        try {
          if (cleanPath != null) {
            retriever.setDataSource(cleanPath)
          } else {
            retriever.setDataSource(context, Uri.parse(pathOrUri))
          }
          val pictureBytes = retriever.embeddedPicture
          val bmp = EmbeddedArtworkResolver.decodeEmbeddedArtwork(cleanPath, retriever, pictureBytes)
          if (bmp != null) {
            MiniPlayerArtwork(
              bitmap = bmp,
              motionArtwork = EmbeddedMotionArtwork.animatedBytes(pictureBytes),
            )
          } else null
        } finally {
          runCatching { retriever.release() }
        }
      }.getOrNull()

      if (localEmbedded != null) return@withContext localEmbedded

      if (isAudio) {
        val cached = repository.onlineMusicArtworkRepository.getCachedArtworkBitmap(pathOrUri, title, artist, 168, 168)
        if (cached != null) {
          return@withContext MiniPlayerArtwork(bitmap = cached)
        }
      }
      null
    }
  }

  LaunchedEffect(pathOrUri, artworkUri, isAudio, title, artist) {
    if (!pathOrUri.isNullOrBlank()) {
      repository.thumbnailReadyKeys.collect { readyKey ->
        val matchesCurrent =
          readyKey == pathOrUri ||
            (!artworkUri.isNullOrBlank() && readyKey == artworkUri) ||
            readyKey.contains(pathOrUri)
        if (!matchesCurrent) return@collect
        val cached = withContext(Dispatchers.IO) {
          val online = if (isAudio) {
            repository.onlineMusicArtworkRepository.getCachedArtworkBitmap(pathOrUri, title, artist, 168, 168)
          } else {
            null
          }
          online ?: repository.getArtwork(pathOrUri, artworkUri, isAudio = isAudio, widthPx = 168, heightPx = 168, title = title, artist = artist)
        }
        if (cached != null) {
          artwork = MiniPlayerArtwork(bitmap = cached)
        }
      }
    }
  }

  return artwork
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MiniTrackTitleText(
  trackKey: Any,
  title: String,
  slideDirection: Int = 0,
  reduceMotion: Boolean,
) {
  AnimatedContent(
    targetState = trackKey to title,
    contentKey = { it.first },
    transitionSpec = {
      if (reduceMotion) {
        EnterTransition.None togetherWith ExitTransition.None
      } else if (slideDirection != 0) {
        // Horizontal slide matching swipe direction (-1 = Next, +1 = Previous)
        val enterSign = if (slideDirection < 0) 1 else -1
        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
          slideInHorizontally(spring(dampingRatio = 0.80f, stiffness = 420f)) { w -> enterSign * (w * 0.25f).toInt() })
          .togetherWith(
            fadeOut(tween(140, easing = FastOutSlowInEasing)) +
              slideOutHorizontally(tween(160, easing = FastOutSlowInEasing)) { w -> -enterSign * (w * 0.25f).toInt() },
          )
      } else {
        (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
          slideInVertically(tween(240, easing = FastOutSlowInEasing)) { h -> (h * 0.35f).toInt() })
          .togetherWith(
            fadeOut(tween(140, easing = FastOutSlowInEasing)) +
              slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { h -> -(h * 0.35f).toInt() },
          )
      }
    },
    label = "miniTrackTitleTransition",
  ) { (_, activeTitle) ->
    Text(
      text = activeTitle,
      style = MaterialTheme.typography.bodyMediumEmphasized,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = if (reduceMotion) {
        Modifier
      } else {
        Modifier
          .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
          .drawWithContent {
            drawContent()
            drawRect(
              brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                0f to Color.Black,
                0.88f to Color.Black,
                1f to Color.Transparent,
              ),
              blendMode = BlendMode.DstIn,
            )
          }
          .basicMarquee()
      },
    )
  }
}

/**
 * Samples vibrant left/right ambient colors from a non-hardware artwork bitmap for the
 * Mini Player's top-lip Horizon glow. Runs off the main thread.
 */
private fun sampleMiniPlayerHorizonColors(bitmap: android.graphics.Bitmap): Pair<Color, Color>? =
  runCatching {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
      bitmap.config == android.graphics.Bitmap.Config.HARDWARE
    ) {
      return null
    }
    fun avgSide(startX: Int, endX: Int): Int {
      var rSum = 0L
      var gSum = 0L
      var bSum = 0L
      var count = 0L
      val xStep = ((endX - startX) / 4).coerceAtLeast(1)
      val yStep = (bitmap.height / 6).coerceAtLeast(1)
      var y = yStep / 2
      while (y < bitmap.height) {
        var x = startX + xStep / 2
        while (x < endX) {
          val p = bitmap.getPixel(x.coerceIn(0, bitmap.width - 1), y.coerceIn(0, bitmap.height - 1))
          rSum += android.graphics.Color.red(p)
          gSum += android.graphics.Color.green(p)
          bSum += android.graphics.Color.blue(p)
          count++
          x += xStep
        }
        y += yStep
      }
      if (count == 0L) return android.graphics.Color.rgb(168, 85, 247)
      val hsv = FloatArray(3)
      android.graphics.Color.RGBToHSV(
        (rSum / count).toInt(),
        (gSum / count).toInt(),
        (bSum / count).toInt(),
        hsv,
      )
      hsv[1] = hsv[1].coerceIn(0.32f, 0.88f)
      hsv[2] = hsv[2].coerceIn(0.66f, 0.96f)
      return android.graphics.Color.HSVToColor(hsv)
    }
    val mid = (bitmap.width / 2).coerceAtLeast(1)
    Color(avgSide(0, mid)) to Color(avgSide(mid, bitmap.width))
  }.getOrNull()

/**
 * Horizon Combo visibility effect strictly outside the card:
 * - Soft dark drop shadow framing all 4 sides
 * - Dynamic top-lip horizontal artwork/accent glow (pure GPU layered gradient ovals)
 * - Crisp top-specular rim fading gently along the sides
 */
private fun Modifier.miniPlayerHorizonEffect(
  cornerRadius: Dp,
  glowStart: Color,
  glowEnd: Color,
  glowAlpha: Float,
  scrimAlpha: Float,
  rimTopColor: Color,
  rimSideColor: Color,
  spread: Dp = 16.dp,
  enabled: Boolean = true,
): Modifier {
  if (!enabled) return this
  return drawWithCache {
    val rPx = cornerRadius.toPx().coerceAtLeast(0f)
    val spreadPx = spread.toPx()
    val cardPath = Path().apply {
      addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(rPx, rPx)))
    }
    val scrimSteps = 9
    val glowBrush =
      Brush.horizontalGradient(
        0.0f to Color.Transparent,
        0.16f to glowStart.copy(alpha = glowAlpha),
        0.50f to androidx.compose.ui.graphics.lerp(glowStart, glowEnd, 0.5f).copy(alpha = glowAlpha * 0.92f),
        0.84f to glowEnd.copy(alpha = glowAlpha),
        1.0f to Color.Transparent,
      )
    val rimWidthPx = 1.25.dp.toPx()
    val rimStroke = Stroke(width = rimWidthPx)
    val rimBrush =
      Brush.verticalGradient(
        0.0f to rimTopColor,
        0.38f to rimSideColor,
        1.0f to rimSideColor.copy(alpha = rimSideColor.alpha * 0.65f),
      )
    val lipGlowH = 30.dp.toPx()
    val lipGlowInsetX = 6.dp.toPx()
    val lipLayers = 6
    onDrawBehind {
      clipPath(cardPath, ClipOp.Difference) {
        // 1. Soft grounding shadow all around
        if (scrimAlpha > 0f) {
          for (i in scrimSteps downTo 1) {
            val frac = i.toFloat() / scrimSteps.toFloat()
            val pad = spreadPx * frac
            val layerAlpha = scrimAlpha * (1f - frac * 0.85f) * 0.25f
            drawRoundRect(
              color = Color.Black.copy(alpha = layerAlpha.coerceIn(0f, 1f)),
              topLeft = Offset(-pad, -pad * 0.72f + 2.dp.toPx() * frac),
              size = Size(size.width + pad * 2f, size.height + pad * 2f),
              cornerRadius = CornerRadius(rPx + pad, rPx + pad),
            )
          }
        }
        // 2. Dynamic Horizon top-lip glow bleeding softly upward from behind the top edge
        if (glowAlpha > 0f && size.width > lipGlowInsetX * 2f) {
          for (i in lipLayers downTo 1) {
            val frac = i.toFloat() / lipLayers.toFloat()
            val layerH = lipGlowH * frac
            val insetX = lipGlowInsetX * (1f - frac * 0.55f)
            val topY = -layerH * 0.58f
            val alphaScale = (1f - frac * 0.78f) * 0.34f
            drawOval(
              brush = glowBrush,
              topLeft = Offset(insetX, topY),
              size = Size(size.width - insetX * 2f, layerH),
              alpha = alphaScale.coerceIn(0f, 1f),
            )
          }
        }
        // 3. Crisp top-specular rim fading gently along sides & bottom
        if (rimTopColor.alpha > 0f || rimSideColor.alpha > 0f) {
          val halfRim = rimWidthPx / 2f
          drawRoundRect(
            brush = rimBrush,
            topLeft = Offset(-halfRim, -halfRim),
            size = Size(size.width + rimWidthPx, size.height + rimWidthPx),
            cornerRadius = CornerRadius(rPx + halfRim, rPx + halfRim),
            style = rimStroke,
          )
        }
      }
    }
  }
}

@Composable
private fun MiniPlayerStatusText(
  audiobookAuthor: String?,
  audiobookDurationMs: Long?,
  isAudioOnlyItem: Boolean,
  artistName: String?,
  stateLabel: String,
  totalPosSec: () -> Float,
  modifier: Modifier = Modifier,
) {
  val statusText = when {
    audiobookDurationMs != null -> {
      val durText = DateUtils.formatElapsedTime(audiobookDurationMs / 1000)
      val posText = DateUtils.formatElapsedTime(totalPosSec().toLong())
      val timeInfo = "$posText / $durText"
      if (audiobookAuthor != null) "$audiobookAuthor • $timeInfo" else timeInfo
    }
    !isAudioOnlyItem -> {
      val prefix = artistName ?: stringResource(R.string.btn_label_background_playback)
      "$prefix • $stateLabel"
    }
    artistName != null -> "$artistName • $stateLabel"
    else -> stateLabel
  }
  Text(
    text = statusText,
    style = MaterialTheme.typography.labelSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = modifier,
  )
}
