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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.preferences.VideoPlayerButtonStyle
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.player.controls.components.AnimatedPlayPauseIcon
import app.video.player.ui.player.controls.components.LocalBorderlessPlayerControls
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.appPressFeedback
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder

@Suppress("CompositionLocalAllowlist")
internal val LocalVideoPlayerButtonStyle = staticCompositionLocalOf { VideoPlayerButtonStyle.Default }

internal fun VideoPlayerButtonStyle.usesClearCenterDock(): Boolean =
  this == VideoPlayerButtonStyle.FullIslandDock ||
    this == VideoPlayerButtonStyle.GhostPill ||
    this == VideoPlayerButtonStyle.SoftSquircle

/**
 * Single theme-derived palette shared by every dock surface, top chip, timestamp, and button
 * icon so foreground ink always matches its container surface across light, dark, Retro, and
 * Signature interface styles (preventing invisible dark-on-dark controls).
 */
@Immutable
internal data class VideoDockPalette(
  val isDark: Boolean,
  val dockBg: Color,
  val topBg: Color,
  val titleBg: Color,
  val sideBg: Color,
  val coreBg: Color,
  val ink: Color,
  val mutedInk: Color,
  val borderColor: Color,
  val borderWidth: Dp,
  val useVerticalRim: Boolean,
  val accent: Color,
  val onAccent: Color,
  val playBg: Color,
  val playFg: Color,
  val dockShape: Shape,
  val topShape: Shape,
  val sideShape: Shape,
  val coreShape: Shape,
  val isRetro: Boolean,
  val isSignatureHardShadow: Boolean,
  val isDashed: Boolean,
  val hardShadowCorner: Dp,
  val dockCornerDp: Dp,
)

@Composable
internal fun rememberVideoDockPalette(style: VideoPlayerButtonStyle): VideoDockPalette {
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val retro = surfaceStyle.retroPaletteOrNull()
  val sig = surfaceStyle.signaturePaletteOrNull()
  val borderScale = rememberSurfaceBorderScale()
  val scheme = MaterialTheme.colorScheme
  val isIsland = style == VideoPlayerButtonStyle.FullIslandDock
  val isGhost = style == VideoPlayerButtonStyle.GhostPill

  return when {
    retro != null -> {
      val playColor = retro.primary
      val playText = retro.onPrimary
      VideoDockPalette(
        isDark = retro.isDark,
        dockBg = retro.surface.copy(alpha = 0.90f),
        topBg = retro.surfaceAlt.copy(alpha = 0.90f),
        titleBg = retro.surface.copy(alpha = 0.88f),
        sideBg = retro.surfaceAlt.copy(alpha = if (isIsland) 0.85f else 0.78f),
        coreBg = retro.surfaceHighest.copy(alpha = 0.92f),
        ink = retro.ink,
        mutedInk = retro.muted,
        borderColor = retro.border,
        borderWidth = 2.dp,
        useVerticalRim = false,
        accent = retro.primary,
        onAccent = retro.onPrimary,
        playBg = playColor,
        playFg = playText,
        dockShape = RoundedCornerShape(0.dp),
        topShape = RoundedCornerShape(0.dp),
        sideShape = RoundedCornerShape(0.dp),
        coreShape = RoundedCornerShape(0.dp),
        isRetro = true,
        isSignatureHardShadow = false,
        isDashed = false,
        hardShadowCorner = 0.dp,
        dockCornerDp = 0.dp,
      )
    }

    sig != null -> {
      val lightSig = !sig.isDark
      val baseDockAlpha = when {
        isIsland && lightSig -> 0.92f
        isIsland -> 0.80f
        lightSig -> 0.84f
        else -> 0.44f
      }
      val baseTopAlpha = when {
        isIsland && lightSig -> 0.92f
        isIsland -> 0.74f
        lightSig -> 0.82f
        else -> 0.40f
      }
      val scaledBorder = sig.toBorderStroke(borderScale)
      val bw = scaledBorder?.width ?: sig.borderWidth
      val radius = sig.controlCornerRadius
      val topShape = if (isGhost) CircleShape else RoundedCornerShape(radius)
      val sideShape = if (isGhost) CircleShape else RoundedCornerShape((radius + 1.dp).coerceAtMost(14.dp))
      val coreShape = if (isGhost) CircleShape else RoundedCornerShape((radius + 2.dp).coerceAtMost(16.dp))
      val dockCorner = sig.cardCornerRadius.coerceAtLeast(14.dp)
      val dockShape = RoundedCornerShape(dockCorner)
      VideoDockPalette(
        isDark = sig.isDark,
        dockBg = sig.surface.copy(alpha = baseDockAlpha),
        topBg = sig.surface.copy(alpha = baseTopAlpha),
        titleBg = sig.surface.copy(alpha = if (lightSig) 0.90f else 0.68f),
        sideBg = sig.surfaceAlt.copy(alpha = if (lightSig) 0.86f else 0.44f),
        coreBg = sig.surfaceHighest.copy(alpha = if (lightSig) 0.92f else 0.62f),
        ink = sig.ink,
        mutedInk = sig.muted,
        borderColor = sig.border.copy(alpha = if (lightSig) 1f else 0.72f),
        borderWidth = if (isGhost && !lightSig) bw.coerceAtMost(0.9.dp) else bw,
        useVerticalRim = false,
        accent = sig.primary,
        onAccent = sig.onPrimary,
        playBg = sig.primary,
        playFg = sig.onPrimary,
        dockShape = dockShape,
        topShape = topShape,
        sideShape = sideShape,
        coreShape = coreShape,
        isRetro = false,
        isSignatureHardShadow = sig.hardShadowColor != null,
        isDashed = sig.useDashedBorders,
        hardShadowCorner = if (isGhost) 999.dp else radius,
        dockCornerDp = dockCorner,
      )
    }

    else -> {
      val darkTheme = scheme.surface.luminance() < 0.45f
      val ink = scheme.onSurface
      val muted = scheme.onSurfaceVariant
      val rimBase = if (darkTheme) Color.White else scheme.outline
      val dockFill = when {
        darkTheme -> scheme.surfaceContainerLow.copy(alpha = 0.74f)
        else -> scheme.surface.copy(alpha = 0.88f)
      }
      val topFill = when {
        isIsland && darkTheme -> scheme.surfaceContainer.copy(alpha = 0.64f)
        isIsland -> scheme.surface.copy(alpha = 0.88f)
        darkTheme -> scheme.surfaceContainerLowest.copy(alpha = 0.48f)
        else -> scheme.surface.copy(alpha = 0.84f)
      }
      val titleFill = when {
        darkTheme -> scheme.surfaceContainer.copy(alpha = if (isIsland) 0.64f else 0.58f)
        else -> scheme.surface.copy(alpha = 0.88f)
      }
      val sideFill = when {
        darkTheme -> scheme.surfaceContainerLowest.copy(alpha = 0.30f)
        else -> scheme.surfaceContainerHigh.copy(alpha = 0.72f)
      }
      val coreFill = when {
        isIsland && darkTheme -> Color.White.copy(alpha = 0.10f)
        isIsland -> scheme.surfaceContainerHighest.copy(alpha = 0.86f)
        darkTheme -> scheme.surfaceContainerLowest.copy(alpha = 0.42f)
        else -> scheme.surfaceContainerHighest.copy(alpha = 0.82f)
      }
      val borderAlpha = when {
        isIsland -> if (darkTheme) 0.24f else 0.35f
        isGhost -> if (darkTheme) 0.28f else 0.40f
        else -> if (darkTheme) 0.24f else 0.38f
      }
      VideoDockPalette(
        isDark = darkTheme,
        dockBg = dockFill,
        topBg = topFill,
        titleBg = titleFill,
        sideBg = sideFill,
        coreBg = coreFill,
        ink = ink,
        mutedInk = muted,
        borderColor = rimBase.copy(alpha = borderAlpha),
        borderWidth = if (isIsland) 0.75.dp else 0.7.dp,
        useVerticalRim = darkTheme,
        accent = scheme.primary,
        onAccent = scheme.onPrimary,
        playBg = scheme.primary,
        playFg = scheme.onPrimary,
        dockShape = RoundedCornerShape(22.dp),
        topShape = when {
          isIsland -> RoundedCornerShape(12.dp)
          isGhost -> CircleShape
          else -> RoundedCornerShape(10.dp)
        },
        sideShape = if (isGhost) CircleShape else RoundedCornerShape(11.dp),
        coreShape = if (isGhost) CircleShape else RoundedCornerShape(12.dp),
        isRetro = false,
        isSignatureHardShadow = false,
        isDashed = false,
        hardShadowCorner = if (isGhost) 999.dp else 10.dp,
        dockCornerDp = 20.dp,
      )
    }
  }
}

private fun Modifier.dockBorderChrome(
  palette: VideoDockPalette,
  shape: Shape,
  cornerRadius: Dp,
  alphaScale: Float = 1f,
): Modifier =
  if (palette.isDashed) {
    this.voidDashedBorder(
      enabled = true,
      color = palette.borderColor.copy(alpha = (palette.borderColor.alpha * alphaScale).coerceIn(0f, 1f)),
      cornerRadius = cornerRadius,
      strokeWidth = palette.borderWidth,
      dashLength = 4.dp,
      gapLength = 3.dp,
    )
  } else {
    this.border(BorderStroke(palette.borderWidth, dockBorderBrush(palette, alphaScale)), shape)
  }

private fun dockBorderBrush(palette: VideoDockPalette, alphaScale: Float = 1f): Brush {
  val topAlpha = (palette.borderColor.alpha * alphaScale).coerceIn(0f, 1f)
  val botAlpha = if (palette.useVerticalRim) (topAlpha * 0.38f).coerceIn(0f, 1f) else topAlpha
  return Brush.verticalGradient(
    listOf(
      palette.borderColor.copy(alpha = topAlpha),
      palette.borderColor.copy(alpha = botAlpha),
    ),
  )
}

@Composable
private fun Modifier.applyDockShadow(palette: VideoDockPalette, shapeCorner: Dp = palette.hardShadowCorner): Modifier {
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  return when {
    palette.isRetro -> this.retroHardShadow(surfaceStyle, offset = 2.dp)
    palette.isSignatureHardShadow -> this.neoBrutalShadow(surfaceStyle, offset = 2.dp, cornerRadius = shapeCorner)
    else -> this
  }
}

@Composable
internal fun Modifier.videoIslandDockSurface(): Modifier {
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val palette = rememberVideoDockPalette(VideoPlayerButtonStyle.FullIslandDock)
  val hasShadow = palette.isRetro || palette.isSignatureHardShadow
  return this
    .then(if (hasShadow) Modifier.padding(end = 2.5.dp, bottom = 2.5.dp) else Modifier)
    .then(
      when {
        palette.isRetro -> Modifier.retroHardShadow(surfaceStyle, offset = 2.5.dp)
        palette.isSignatureHardShadow -> Modifier.neoBrutalShadow(surfaceStyle, offset = 2.5.dp, cornerRadius = palette.dockCornerDp)
        else -> Modifier
      },
    )
    .clip(palette.dockShape)
    .background(palette.dockBg, palette.dockShape)
    .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = palette.dockCornerDp))
    .dockBorderChrome(palette, palette.dockShape, palette.dockCornerDp)
}

@Composable
internal fun Modifier.videoDockTopBackSurface(style: VideoPlayerButtonStyle): Modifier {
  if (style == VideoPlayerButtonStyle.Default) return this
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val palette = rememberVideoDockPalette(style)
  val hasShadow = palette.isRetro || palette.isSignatureHardShadow
  return this
    .then(if (hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
    .applyDockShadow(palette)
    .clip(palette.topShape)
    .background(palette.topBg, palette.topShape)
    .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = palette.hardShadowCorner.coerceAtMost(20.dp)))
    .dockBorderChrome(palette, palette.topShape, palette.hardShadowCorner)
}

@Composable
internal fun Modifier.videoDockTopTitleSurface(style: VideoPlayerButtonStyle): Modifier {
  if (!videoDockTopTitleHasBorder(style)) return this
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val palette = rememberVideoDockPalette(style)
  val hasShadow = palette.isRetro || palette.isSignatureHardShadow
  return this
    .then(if (hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
    .applyDockShadow(palette)
    .clip(palette.topShape)
    .background(palette.topBg, palette.topShape)
    .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = palette.hardShadowCorner.coerceAtMost(20.dp)))
    .dockBorderChrome(palette, palette.topShape, palette.hardShadowCorner)
}

@Composable
internal fun Modifier.videoDockTopRightSurface(style: VideoPlayerButtonStyle): Modifier {
  if (style == VideoPlayerButtonStyle.Default) return this
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val palette = rememberVideoDockPalette(style)
  val hasShadow = palette.isRetro || palette.isSignatureHardShadow
  return this
    .then(if (hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
    .applyDockShadow(palette)
    .clip(palette.topShape)
    .background(palette.topBg, palette.topShape)
    .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = palette.hardShadowCorner.coerceAtMost(20.dp)))
    .dockBorderChrome(palette, palette.topShape, palette.hardShadowCorner)
    .padding(horizontal = 6.dp, vertical = 2.dp)
}

internal fun videoDockTopTitleHasBorder(style: VideoPlayerButtonStyle): Boolean =
  style.usesClearCenterDock()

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
  val palette = rememberVideoDockPalette(style)
  val isIsland = style == VideoPlayerButtonStyle.FullIslandDock
  val isGhost = style == VideoPlayerButtonStyle.GhostPill
  val isSoftSquircle = style == VideoPlayerButtonStyle.SoftSquircle
  val scale = scaleFactor.coerceIn(0.75f, 1.3f)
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
      palette.isRetro -> 0.dp
      isSoftSquircle -> (9.dp * scale).coerceIn(7.dp, 12.dp)
      isGhost -> playHeight / 2f
      isPlaying -> (13.dp * scale).coerceIn(10.dp, 16.dp)
      else -> playHeight / 2f
    },
    animationSpec = if (reduceMotion || palette.isRetro) snap() else spring(dampingRatio = 0.72f, stiffness = 420f),
    label = "pillCorePlayCorner",
  )
  val playShape = RoundedCornerShape(playCorner.coerceAtLeast(0.dp))
  val playBg by animateColorAsState(
    targetValue = palette.playBg,
    animationSpec = if (reduceMotion) snap() else tween(180),
    label = "pillCorePlayBg",
  )
  val playFg = if (playBg.luminance() > 0.55f) Color(0xFF0E0E12) else palette.playFg
  val hPad = if (isIsland) 5.dp else 6.dp
  val vPad = if (isIsland) 3.dp else 4.dp
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val hasShadow = palette.isRetro || palette.isSignatureHardShadow
  val playCornerDp = playCorner.coerceAtLeast(0.dp)

  val playButtonContent: @Composable (Boolean) -> Unit = { isSolo ->
    val playInteraction = remember { MutableInteractionSource() }
    Box(
      modifier =
        playButtonModifier
          .then(if (isSolo && hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
          .widthIn(min = if (isSolo) (playWidth + 6.dp) else playWidth)
          .height(if (isSolo) (playHeight + 2.dp) else playHeight)
          .then(if (isSolo) Modifier.applyDockShadow(palette, shapeCorner = playCornerDp) else Modifier)
          .clip(playShape)
          .background(playBg, playShape)
          .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = playCornerDp))
          .then(
            when {
              palette.isDashed -> Modifier.voidDashedBorder(
                enabled = true,
                color = Color.White.copy(alpha = 0.85f),
                cornerRadius = playCornerDp,
                strokeWidth = 1.dp,
                dashLength = 3.dp,
                gapLength = 2.dp,
              )
              palette.isRetro || palette.isSignatureHardShadow ->
                Modifier.border(if (isSolo) 2.dp else 1.5.dp, palette.borderColor, playShape)
              isSolo -> Modifier.border(BorderStroke(palette.borderWidth, dockBorderBrush(palette)), playShape)
              else -> Modifier
            },
          )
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
  }

  // Solo playback (e.g. 1/1 video): render standalone button to avoid double-nested box border
  if (!showSkipButtons) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
      playButtonContent(true)
    }
  } else {
    Row(
      modifier =
        modifier
          .then(if (hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
          .applyDockShadow(palette)
          .clip(palette.coreShape)
          .background(palette.coreBg, palette.coreShape)
          .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = palette.hardShadowCorner.coerceAtMost(20.dp)))
          .dockBorderChrome(palette, palette.coreShape, palette.hardShadowCorner)
          .padding(horizontal = hPad, vertical = vPad),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val prevInteraction = remember { MutableInteractionSource() }
      val prevEnabled = enabled && hasPrevious
      Box(
        modifier =
          Modifier
            .size(navSize)
            .clip(if (palette.isRetro) RoundedCornerShape(0.dp) else CircleShape)
            .tvFocusHighlight(if (palette.isRetro) RoundedCornerShape(0.dp) else CircleShape, enabled = prevEnabled)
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
          tint = palette.ink.copy(alpha = if (prevEnabled) 0.94f else 0.36f),
          modifier = Modifier.size((20.dp * scale).coerceIn(16.dp, 26.dp)),
        )
      }

      playButtonContent(false)

      val nextInteraction = remember { MutableInteractionSource() }
      val nextEnabled = enabled && hasNext
      Box(
        modifier =
          Modifier
            .size(navSize)
            .clip(if (palette.isRetro) RoundedCornerShape(0.dp) else CircleShape)
            .tvFocusHighlight(if (palette.isRetro) RoundedCornerShape(0.dp) else CircleShape, enabled = nextEnabled)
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
          tint = palette.ink.copy(alpha = if (nextEnabled) 0.94f else 0.36f),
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
  val palette = rememberVideoDockPalette(VideoPlayerButtonStyle.FullIslandDock)
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .videoIslandDockSurface()
        .padding(horizontal = 12.dp, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(1.dp),
  ) {
    CompositionLocalProvider(
      LocalContentColor provides palette.ink,
      LocalBorderlessPlayerControls provides true,
    ) {
      if (seekbarContent != null) {
        seekbarContent()
      }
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
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val palette = rememberVideoDockPalette(style)
  val hasShadow = palette.isRetro || palette.isSignatureHardShadow
  val wrapSide = style == VideoPlayerButtonStyle.GhostPill || style == VideoPlayerButtonStyle.SoftSquircle
  CompositionLocalProvider(
    LocalBorderlessPlayerControls provides true,
    LocalContentColor provides palette.ink,
  ) {
    Box(
      modifier =
        modifier.then(
          if (wrapSide) {
            Modifier
              .then(if (hasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
              .applyDockShadow(palette)
              .clip(palette.sideShape)
              .background(palette.sideBg, palette.sideShape)
              .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = palette.hardShadowCorner.coerceAtMost(20.dp)))
              .dockBorderChrome(palette, palette.sideShape, palette.hardShadowCorner, alphaScale = 0.88f)
              .padding(horizontal = 6.dp, vertical = 2.dp)
          } else {
            Modifier
          },
        ),
      contentAlignment = Alignment.Center,
    ) {
      content()
    }
  }
}
