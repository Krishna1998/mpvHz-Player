/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.liquidglass.drawShapeTint
import app.video.player.ui.liquidglass.connectedGlassRim
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.outsideShadow
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import androidx.compose.foundation.isSystemInDarkTheme
import app.video.player.ui.theme.DarkMode
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import androidx.compose.runtime.getValue
import app.video.player.ui.theme.LocalAppBackgroundBackdrop
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import androidx.compose.foundation.shape.RoundedCornerShape
import org.koin.compose.koinInject
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

typealias LiquidGlassBackdrop = LayerBackdrop

internal val LocalLiquidGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop = rememberLayerBackdrop()

fun Modifier.captureLiquidGlassBackdrop(
  backdrop: LiquidGlassBackdrop?,
  enabled: Boolean = true,
): Modifier = if (enabled && backdrop != null) layerBackdrop(backdrop) else this

/**
 * What a floating glass bar refracts: the app background captured at the top level (wallpaper and
 * animated background) with the screen layer [content] drawn over it. Screens turn transparent over
 * a wallpaper, so [content] alone leaves holes where the sharp content under the bar shows through
 * the glass. A bar can't sample one window-wide layer instead: it would be recording itself.
 * Returns null when [content] is null, which is how callers turn glass off.
 */
@Composable
fun rememberSceneGlassBackdrop(content: Backdrop?): Backdrop? {
  val background = LocalAppBackgroundBackdrop.current
  return when {
    content == null -> null
    background == null -> content
    else -> rememberCombinedBackdrop(background, content)
  }
}

@Composable
fun ProvideLiquidGlassBackdrop(
  backdrop: Backdrop,
  enabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(
    LocalLiquidGlassBackdrop provides backdrop.takeIf { enabled },
    content = content,
  )
}

enum class LiquidGlassStyle {
  MiniPlayer,
  Navigation,
}

/**
 * Kyant-backed liquid glass surface shared by mini players and floating action bars. It refracts
 * [backdrop] over the app background (see [rememberSceneGlassBackdrop]).
 */
@Composable
fun LiquidGlassSurface(
  shape: Shape,
  modifier: Modifier = Modifier,
  style: LiquidGlassStyle = LiquidGlassStyle.Navigation,
  glassColor: Color,
  fallbackColor: Color,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
  glowStrength: Float = 1f,
  cornerRadius: Dp? = null,
  connectionProgress: Float = 0f,
  content: @Composable BoxScope.() -> Unit,
) {
  val glassSettings = rememberLiquidGlassSettings()
  val preferences = koinInject<AppearancePreferences>()
  val glassEnabled by preferences.liquidGlassEnabled.collectAsState()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val wallpaperActive = LocalAppWallpaperActive.current
  val borderScale = rememberSurfaceBorderScale()
  val sceneBackdrop = rememberSceneGlassBackdrop(backdrop)
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val renderGlass = ((glassEnabled && interfaceStyle.usesLiquidGlass) || isSatin) && sceneBackdrop != null
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val connection = connectionProgress.coerceIn(0f, 1f)
  val baseLiquidTint = lerp(glassColor, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.34f), connection)
  val surfaceTint = if (isSatin) {
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(
      alpha = if (style == LiquidGlassStyle.MiniPlayer) {
        if (wallpaperActive) 0.76f else if (isDark) 0.84f else 0.90f
      } else {
        if (wallpaperActive) 0.62f else if (isDark) 0.74f else 0.84f
      },
    )
  } else {
    baseLiquidTint
  }
  val blurRadius = when {
    isSatin -> 26.dp
    style == LiquidGlassStyle.MiniPlayer -> 8.dp
    else -> 8.dp
  }
  val refractionHeight = when (style) {
    LiquidGlassStyle.MiniPlayer -> 24.dp
    LiquidGlassStyle.Navigation -> 14.dp
  }
  val refractionAmount = when (style) {
    LiquidGlassStyle.MiniPlayer -> 24.dp
    LiquidGlassStyle.Navigation -> 22.dp
  }
  val shadowElevation: Dp = if (style == LiquidGlassStyle.MiniPlayer) 10.dp else 8.dp
  val glassShape =
    when {
      cornerRadius != null -> RoundedRectangle(cornerRadius)
      style == LiquidGlassStyle.MiniPlayer -> shape
      else -> Capsule()
    }

  val surfaceModifier =
    if (renderGlass) {
      modifier
        .drawBackdrop(
          backdrop = checkNotNull(sceneBackdrop),
          shape = { glassShape },
          effects = {
            liquidGlassEffects(
              glassSettings, blurRadius.toPx(), refractionHeight.toPx(), refractionAmount.toPx(),
              vibrant = !isSatin,
              refractionEnabled = !reducedMotion,
            )
          },
          highlight = {
            glassSettings.highlight(
              Highlight.Ambient.copy(
                alpha = if (isSatin) 0.16f * borderScale else 0.58f * glowStrength * (1f - connection) * borderScale,
              ),
            )
          },
          shadow = {
            Shadow(
              radius = if (isSatin) 4.dp else shadowElevation,
              color = Color.Black.copy(alpha = (if (isSatin) 0.10f else 0.16f) * glowStrength * (1f - connection)),
            )
          },
          innerShadow = {
            InnerShadow(
              radius = 2.dp,
              color = Color.White.copy(alpha = if (isSatin) 0.05f * borderScale else 0.14f * glowStrength * (1f - connection) * borderScale),
            )
          },
          onDrawSurface = {
            drawShapeTint(glassShape, glassSettings.surfaceColor(surfaceTint))
          },
        )
        .then(
          if (isSatin && borderScale > 0f) {
            Modifier.border(
              BorderStroke(0.75.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.14f * borderScale)),
              shape,
            )
          } else if (!isSatin && borderScale > 0f && (style == LiquidGlassStyle.MiniPlayer || connection > 0f)) {
            Modifier.connectedGlassRim(
              glassShape,
              joinedAtTop = false,
              strength = (if (style == LiquidGlassStyle.MiniPlayer) 1f else connection) * glowStrength * glassSettings.highlightStrength.coerceAtMost(1f) * borderScale,
              connectionProgress = connection,
            )
          } else {
            Modifier
          },
        )
    } else {
      val retroPalette = interfaceStyle.retroPaletteOrNull()
      val sigPalette = interfaceStyle.signaturePaletteOrNull()
      val effectiveShape = when {
        retroPalette != null -> RoundedCornerShape(0.dp)
        sigPalette != null -> RoundedCornerShape(sigPalette.cardCornerRadius)
        else -> shape
      }
      val styledBg = if (isSatin) {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.88f else 0.94f)
      } else {
        interfaceStyle.styledSolidBackground(isDark, fallbackColor, wallpaperActive)
      }
      val styledBorder = if (retroPalette != null) {
        BorderStroke(2.5.dp, retroPalette.border)
      } else {
        interfaceStyle.styledBorderStroke(isDark, borderScale)
      }
      val showShadow =
        retroPalette == null &&
          sigPalette == null &&
          interfaceStyle != SurfaceInterfaceStyle.MinimalOutline &&
          interfaceStyle != SurfaceInterfaceStyle.AmoledMatte
      modifier
        .then(
          when {
            retroPalette != null -> Modifier.retroHardShadow(interfaceStyle, offset = 3.dp)
            sigPalette?.hardShadowColor != null ->
              Modifier.neoBrutalShadow(interfaceStyle, offset = 3.dp, cornerRadius = sigPalette.cardCornerRadius)
            else -> Modifier
          },
        )
        .then(if (showShadow) Modifier.outsideShadow(effectiveShape, radius = shadowElevation) else Modifier)
        .clip(effectiveShape)
        .background(styledBg, effectiveShape)
        .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = sigPalette?.cardCornerRadius ?: 0.dp))
        .then(if (styledBorder != null) Modifier.border(styledBorder, effectiveShape) else Modifier)
    }

  CompositionLocalProvider(LocalContentColor provides contentColor) {
    Box(modifier = surfaceModifier, content = content)
  }
}
