/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.video.player.preferences.AppearancePreferences
import app.video.player.ui.theme.DarkMode
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import org.koin.compose.koinInject

/** Surface treatment is independent of whether the renderer exposes a sampleable video layer. */
internal val LocalPlayerGlassSurfaceActive = staticCompositionLocalOf { false }

/** Shared material for player sheets and movable panels; one optical layer per container. */
@Composable
fun Modifier.playerGlassSurface(
  backdrop: Backdrop?,
  shape: Shape,
  containerColor: Color,
  enabled: Boolean = true,
): Modifier {
  if (!enabled) return this
  val safeShape = if (shape === RectangleShape || shape !is CornerBasedShape && shape::class.java.simpleName != "RoundedRectangularShape") {
    ZeroCornerGlassShape
  } else {
    shape
  }
  val preferences = koinInject<AppearancePreferences>()
  val interfaceStyle by preferences.surfaceInterfaceStyle.collectAsState()
  val borderScale = rememberSurfaceBorderScale()
  val darkMode by preferences.darkMode.collectAsState()
  val systemDark = isSystemInDarkTheme()
  val isDark = when (darkMode) {
    DarkMode.System -> systemDark
    DarkMode.Dark -> true
    DarkMode.Light -> false
  }
  val wallpaperActive = LocalAppWallpaperActive.current
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  if (!interfaceStyle.usesBlurBackdrop) {
    val styledBg = interfaceStyle.styledSolidBackground(isDark, containerColor.copy(alpha = 0.94f), wallpaperActive)
    val styledBorder = interfaceStyle.styledBorderStroke(isDark, borderScale)
    return clip(safeShape)
      .background(styledBg, safeShape)
      .then(if (styledBorder != null) Modifier.border(styledBorder, safeShape) else Modifier)
  }
  val settings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val tint = remember(containerColor, isSatin, isDark) {
    if (isSatin) {
      val sColor = containerColor.copy(alpha = 0.88f)
      Brush.verticalGradient(listOf(sColor, sColor))
    } else {
      // Preserve the player's original 80% frosted backing. Rows inside it provide lighter
      // 35% / 65% resting / selected surfaces, rather than opaque cards hiding the video.
      Brush.verticalGradient(
        0f to containerColor.copy(alpha = 0.86f),
        0.25f to containerColor.copy(alpha = 0.80f),
        1f to containerColor.copy(alpha = 0.80f),
      )
    }
  }
  // SurfaceView (HDR without the "liquid glass in HDR" opt-in) is composed by Android outside the
  // Compose scene. Keep HDR untouched and show it through the same translucent backing; do not
  // sample stale frames or fake a blur.
  if (backdrop == null) {
    val borderBrush = remember(settings.highlightStrength, isSatin) {
      Brush.verticalGradient(
        listOf(
          Color.White.copy(alpha = ((if (isSatin) 0.10f else 0.18f) * settings.highlightStrength).coerceIn(0f, 1f)),
          Color.White.copy(alpha = ((if (isSatin) 0.06f else 0.04f) * settings.highlightStrength).coerceIn(0f, 1f)),
        ),
      )
    }
    return background(tint, safeShape).then(
      if (settings.highlightWidth > 0f && settings.highlightStrength > 0f) {
        Modifier.border(
          1.dp * settings.highlightWidth,
          borderBrush,
          safeShape,
        )
      } else Modifier,
    )
  }
  val rememberedHighlight = remember(settings, reducedMotion, isSatin) {
    settings.highlight(Highlight.Ambient.copy(alpha = if (isSatin) 0.10f else if (reducedMotion) 0.15f else 0.30f))
  }
  val rememberedShadow = remember(isSatin) {
    Shadow(radius = if (isSatin) 6.dp else 16.dp, color = Color.Black.copy(alpha = if (isSatin) 0.14f else 0.25f))
  }
  val rememberedInnerShadow = remember(isSatin) {
    InnerShadow(radius = 2.dp, color = Color.White.copy(alpha = if (isSatin) 0.04f else 0.12f))
  }
  return drawBackdrop(
    backdrop = backdrop,
    shape = { safeShape },
    effects = {
      liquidGlassEffects(
        settings,
        blurRadius = if (isSatin) 26.dp.toPx() else 12.dp.toPx(),
        refractionHeight = 12.dp.toPx(),
        refractionAmount = 20.dp.toPx(),
        vibrant = !isSatin,
        refractionEnabled = !reducedMotion,
      )
    },
    highlight = { rememberedHighlight },
    shadow = { rememberedShadow },
    innerShadow = { rememberedInnerShadow },
    onDrawSurface = { drawShapeTint(safeShape, tint) },
  )
}

private val ZeroCornerGlassShape = RoundedCornerShape(0.dp)

/** Universal glass surface modifier for app-wide components (dialogs, cards, sheets, bars). */
@Composable
fun Modifier.appGlassSurface(
  shape: Shape = MaterialTheme.shapes.extraLarge,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  enabled: Boolean = liquidGlassActive(),
): Modifier {
  if (!enabled) return this
  return playerGlassSurface(
    backdrop = LocalKyantPlayerBackdrop.current,
    shape = shape,
    containerColor = containerColor,
    enabled = enabled,
  )
}
