/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player.controls

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.preferences.VideoPlayerButtonStyle
import app.video.player.ui.player.controls.components.AnimatedPlayPauseIcon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.controls.components.LocalBorderlessPlayerControls
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.appPressFeedback

@Suppress("CompositionLocalAllowlist")
internal val LocalVideoPlayerButtonStyle = staticCompositionLocalOf { VideoPlayerButtonStyle.Default }

internal fun VideoPlayerButtonStyle.usesClearCenterDock(): Boolean =
  this == VideoPlayerButtonStyle.FullIslandDock ||
    this == VideoPlayerButtonStyle.TrioGlassPills ||
    this == VideoPlayerButtonStyle.GhostPill ||
    this == VideoPlayerButtonStyle.SoftSquircle

private val IslandDarkBg = Color(0xFF0E0F14).copy(alpha = 0.68f)
private val IslandTopBg = Color(0xFF0E0F14).copy(alpha = 0.56f)
private val IslandInnerPillBg = Color.White.copy(alpha = 0.08f)
private val IslandBorderBrush = Brush.verticalGradient(
  listOf(
    Color.White.copy(alpha = 0.24f),
    Color.White.copy(alpha = 0.08f),
  ),
)
private val TrioPillBg = Color(0xFF101117).copy(alpha = 0.56f)
private val TrioPillBorder = Color.White.copy(alpha = 0.14f)
private val TrioCoreBg = Color(0xFF14151C).copy(alpha = 0.66f)
private val TrioCoreBorder = Color.White.copy(alpha = 0.18f)

// Ghost Pill (ultra-light round capsules, hairline rims)
private val GhostTopBg = Color.Black.copy(alpha = 0.22f)
private val GhostTopBorder = Color.White.copy(alpha = 0.30f)
private val GhostSideBg = Color.Black.copy(alpha = 0.18f)
private val GhostSideBorder = Color.White.copy(alpha = 0.20f)
private val GhostCoreBg = Color.Black.copy(alpha = 0.24f)
private val GhostCoreBorder = Color.White.copy(alpha = 0.28f)

// Soft Squircle (ultra-light rounded-square capsules, hairline rims)
private val SquircleTopShape = RoundedCornerShape(10.dp)
private val SquircleSideShape = RoundedCornerShape(11.dp)
private val SquircleCoreShape = RoundedCornerShape(12.dp)
private val SquircleTitleBg = Color.Black.copy(alpha = 0.16f)
private val SquircleTitleBorder = Color.White.copy(alpha = 0.20f)
private val SquircleTopBg = Color.Black.copy(alpha = 0.20f)
private val SquircleTopBorder = Color.White.copy(alpha = 0.26f)
private val SquircleSideBg = Color.Black.copy(alpha = 0.18f)
private val SquircleSideBorder = Color.White.copy(alpha = 0.20f)
private val SquircleCoreBg = Color.Black.copy(alpha = 0.22f)
private val SquircleCoreBorder = Color.White.copy(alpha = 0.26f)

private val IslandTopShape = RoundedCornerShape(12.dp)

@Composable
internal fun Modifier.videoIslandDockSurface(): Modifier {
  val shape = RoundedCornerShape(22.dp)
  return this
    .clip(shape)
    .background(IslandDarkBg, shape)
    .border(BorderStroke(0.75.dp, IslandBorderBrush), shape)
}

@Composable
internal fun Modifier.videoTrioSidePillSurface(): Modifier =
  this
    .clip(CircleShape)
    .background(TrioPillBg, CircleShape)
    .border(0.6.dp, TrioPillBorder, CircleShape)

@Composable
internal fun Modifier.videoTrioTopCircleSurface(): Modifier =
  this
    .clip(CircleShape)
    .background(TrioPillBg.copy(alpha = 0.52f), CircleShape)
    .border(0.6.dp, TrioPillBorder, CircleShape)

@Composable
internal fun Modifier.videoDockTopBackSurface(style: VideoPlayerButtonStyle): Modifier =
  when (style) {
    VideoPlayerButtonStyle.FullIslandDock ->
      this
        .clip(IslandTopShape)
        .background(IslandTopBg, IslandTopShape)
        .border(BorderStroke(0.75.dp, IslandBorderBrush), IslandTopShape)
    VideoPlayerButtonStyle.TrioGlassPills ->
      this.videoTrioTopCircleSurface()
    VideoPlayerButtonStyle.GhostPill ->
      this
        .clip(CircleShape)
        .background(GhostTopBg, CircleShape)
        .border(0.75.dp, GhostTopBorder, CircleShape)
    VideoPlayerButtonStyle.SoftSquircle ->
      this
        .clip(SquircleTopShape)
        .background(SquircleTopBg, SquircleTopShape)
        .border(0.7.dp, SquircleTopBorder, SquircleTopShape)
    VideoPlayerButtonStyle.Default -> this
  }

@Composable
internal fun Modifier.videoDockTopTitleSurface(style: VideoPlayerButtonStyle): Modifier =
  when (style) {
    VideoPlayerButtonStyle.FullIslandDock ->
      this
        .clip(IslandTopShape)
        .background(IslandTopBg.copy(alpha = 0.48f), IslandTopShape)
        .border(BorderStroke(0.75.dp, IslandBorderBrush), IslandTopShape)
    VideoPlayerButtonStyle.SoftSquircle ->
      this
        .clip(SquircleTopShape)
        .background(SquircleTitleBg, SquircleTopShape)
        .border(0.7.dp, SquircleTitleBorder, SquircleTopShape)
    else -> this
  }

@Composable
internal fun Modifier.videoDockTopRightSurface(style: VideoPlayerButtonStyle): Modifier =
  when (style) {
    VideoPlayerButtonStyle.FullIslandDock ->
      this
        .clip(IslandTopShape)
        .background(IslandTopBg, IslandTopShape)
        .border(BorderStroke(0.75.dp, IslandBorderBrush), IslandTopShape)
        .padding(horizontal = 6.dp, vertical = 2.dp)
    VideoPlayerButtonStyle.TrioGlassPills ->
      this
        .videoTrioSidePillSurface()
        .padding(horizontal = 6.dp, vertical = 2.dp)
    VideoPlayerButtonStyle.GhostPill ->
      this
        .clip(CircleShape)
        .background(GhostTopBg, CircleShape)
        .border(0.75.dp, GhostTopBorder, CircleShape)
        .padding(horizontal = 6.dp, vertical = 2.dp)
    VideoPlayerButtonStyle.SoftSquircle ->
      this
        .clip(SquircleTopShape)
        .background(SquircleTopBg, SquircleTopShape)
        .border(0.7.dp, SquircleTopBorder, SquircleTopShape)
        .padding(horizontal = 6.dp, vertical = 2.dp)
    VideoPlayerButtonStyle.Default -> this
  }

@Composable
internal fun videoDockTopTitleHasBorder(style: VideoPlayerButtonStyle): Boolean =
  style == VideoPlayerButtonStyle.FullIslandDock || style == VideoPlayerButtonStyle.SoftSquircle

@Composable
internal fun PillCoreTransport(
  style: VideoPlayerButtonStyle,
  isPlaying: Boolean,
  showSkipButtons: Boolean,
  hasPrevious: Boolean,
  hasNext: Boolean,
  scaleFactor: Float,
  onPrevious: () -> Unit,
  onPlayPause: () -> Unit,
  onNext: () -> Unit,
  modifier: Modifier = Modifier,
  playButtonModifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val reduceMotion = AppMotion.playerReducedMotion()
  val isIsland = style == VideoPlayerButtonStyle.FullIslandDock
  val isGhost = style == VideoPlayerButtonStyle.GhostPill
  val isSoftSquircle = style == VideoPlayerButtonStyle.SoftSquircle
  val scale = scaleFactor.coerceIn(0.75f, 1.3f)
  val pillShape = if (isSoftSquircle) SquircleCoreShape else CircleShape
  val pillBg = when {
    isIsland -> IslandInnerPillBg
    isGhost -> GhostCoreBg
    isSoftSquircle -> SquircleCoreBg
    else -> TrioCoreBg
  }
  val pillBorder = when {
    isIsland -> Color.White.copy(alpha = 0.12f)
    isGhost -> GhostCoreBorder
    isSoftSquircle -> SquircleCoreBorder
    else -> TrioCoreBorder
  }
  val pillBorderBrush = Brush.verticalGradient(listOf(pillBorder.copy(alpha = (pillBorder.alpha * 1.25f).coerceAtMost(1f)), pillBorder.copy(alpha = pillBorder.alpha * 0.7f)))
  val navSize = (36.dp * scale).coerceIn(30.dp, 46.dp)
  val playHeight = (38.dp * scale).coerceIn(32.dp, 48.dp)
  val playWidth by animateDpAsState(
    targetValue = when {
      isGhost -> (40.dp * scale).coerceIn(34.dp, 48.dp)
      isPlaying -> (46.dp * scale).coerceIn(38.dp, 56.dp)
      else -> playHeight
    },
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 420f),
    label = "pillCorePlayWidth",
  )
  val playCorner by animateDpAsState(
    targetValue = when {
      isSoftSquircle -> (9.dp * scale).coerceIn(7.dp, 12.dp)
      isGhost -> playHeight / 2f
      isPlaying -> (13.dp * scale).coerceIn(10.dp, 16.dp)
      else -> playHeight / 2f
    },
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.72f, stiffness = 420f),
    label = "pillCorePlayCorner",
  )
  val playShape = RoundedCornerShape(playCorner)
  val accentColor = MaterialTheme.colorScheme.primary
  val targetPlayBg =
    when {
      isIsland || isGhost || isSoftSquircle -> Color.White.copy(alpha = 0.94f)
      isPlaying -> accentColor
      else -> Color.White
    }
  val playBg by animateColorAsState(
    targetValue = targetPlayBg,
    animationSpec = if (reduceMotion) snap() else tween(180),
    label = "pillCorePlayBg",
  )
  val playFg = if (playBg.luminance() > 0.45f) Color(0xFF09090D) else Color.White
  val hPad = if (isIsland) 5.dp else 6.dp
  val vPad = if (isIsland) 3.dp else 4.dp
  val borderWidth = if (isGhost || isSoftSquircle) 0.75.dp else 0.6.dp

  Row(
    modifier =
      modifier
        .clip(pillShape)
        .background(pillBg, pillShape)
        .border(BorderStroke(borderWidth, pillBorderBrush), pillShape)
        .padding(horizontal = hPad, vertical = vPad),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (showSkipButtons) {
      val prevInteraction = remember { MutableInteractionSource() }
      val prevEnabled = enabled && hasPrevious
      Box(
        modifier =
          Modifier
            .size(navSize)
            .clip(CircleShape)
            .tvFocusHighlight(CircleShape, enabled = prevEnabled)
            .appPressFeedback(prevInteraction, enabled = prevEnabled, pressedScale = 0.86f, reduceMotion = reduceMotion)
            .clickable(
              enabled = prevEnabled,
              role = Role.Button,
              interactionSource = prevInteraction,
              indication = ripple(bounded = true),
              onClick = onPrevious,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.SkipPrevious,
          contentDescription = stringResource(R.string.pref_gesture_media_previous),
          tint = Color.White.copy(alpha = if (prevEnabled) 0.92f else 0.36f),
          modifier = Modifier.size((20.dp * scale).coerceIn(16.dp, 26.dp)),
        )
      }
    }

    val playInteraction = remember { MutableInteractionSource() }
    Box(
      modifier =
        playButtonModifier
          .widthIn(min = playWidth)
          .height(playHeight)
          .clip(playShape)
          .background(playBg, playShape)
          .tvFocusHighlight(playShape, enabled = enabled)
          .appPressFeedback(playInteraction, enabled = enabled, pressedScale = 0.90f, reduceMotion = reduceMotion)
          .clickable(
            enabled = enabled,
            role = Role.Button,
            interactionSource = playInteraction,
            indication = ripple(bounded = true),
            onClick = onPlayPause,
          ),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedPlayPauseIcon(
        isPlaying = isPlaying,
        tint = playFg,
        modifier = Modifier.size((20.dp * scale).coerceIn(17.dp, 26.dp)),
      )
    }

    if (showSkipButtons) {
      val nextInteraction = remember { MutableInteractionSource() }
      val nextEnabled = enabled && hasNext
      Box(
        modifier =
          Modifier
            .size(navSize)
            .clip(CircleShape)
            .tvFocusHighlight(CircleShape, enabled = nextEnabled)
            .appPressFeedback(nextInteraction, enabled = nextEnabled, pressedScale = 0.86f, reduceMotion = reduceMotion)
            .clickable(
              enabled = nextEnabled,
              role = Role.Button,
              interactionSource = nextInteraction,
              indication = ripple(bounded = true),
              onClick = onNext,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.SkipNext,
          contentDescription = stringResource(R.string.pref_gesture_media_next),
          tint = Color.White.copy(alpha = if (nextEnabled) 0.92f else 0.36f),
          modifier = Modifier.size((20.dp * scale).coerceIn(16.dp, 26.dp)),
        )
      }
    }
  }
}

@Composable
internal fun BottomIslandDockShell(
  modifier: Modifier = Modifier,
  seekbarContent: (@Composable () -> Unit)?,
  controlsContent: @Composable () -> Unit,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .videoIslandDockSurface()
        .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (seekbarContent != null) {
      seekbarContent()
    }
    CompositionLocalProvider(LocalBorderlessPlayerControls provides true) {
      controlsContent()
    }
  }
}

@Composable
internal fun DockSidePillWrapper(
  style: VideoPlayerButtonStyle,
  hasContent: Boolean,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  if (!hasContent) return
  CompositionLocalProvider(LocalBorderlessPlayerControls provides true) {
    Box(
      modifier =
        modifier.then(
          when (style) {
            VideoPlayerButtonStyle.TrioGlassPills ->
              Modifier.videoTrioSidePillSurface().padding(horizontal = 6.dp, vertical = 2.dp)
            VideoPlayerButtonStyle.GhostPill ->
              Modifier
                .clip(CircleShape)
                .background(GhostSideBg, CircleShape)
                .border(0.75.dp, GhostSideBorder, CircleShape)
                .padding(horizontal = 6.dp, vertical = 2.dp)
            VideoPlayerButtonStyle.SoftSquircle ->
              Modifier
                .clip(SquircleSideShape)
                .background(SquircleSideBg, SquircleSideShape)
                .border(0.7.dp, SquircleSideBorder, SquircleSideShape)
                .padding(horizontal = 6.dp, vertical = 2.dp)
            else -> Modifier
          },
        ),
      contentAlignment = Alignment.Center,
    ) {
      content()
    }
  }
}
