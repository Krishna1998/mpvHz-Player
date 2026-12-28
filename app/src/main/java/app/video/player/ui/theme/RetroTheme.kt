/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.theme

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import app.video.player.preferences.RetroScanlineIntensity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.preferences.SurfaceInterfaceStyle
import kotlin.math.roundToInt

data class RetroThemePalette(
  val isDark: Boolean,
  val background: Color,
  val surface: Color,
  val surfaceAlt: Color,
  val surfaceHighest: Color,
  val ink: Color,
  val muted: Color,
  val primary: Color,
  val onPrimary: Color,
  val secondary: Color,
  val onSecondary: Color,
  val tertiary: Color,
  val border: Color,
  val shadow: Color,
  val scanlines: Boolean,
)

val RetroArcadePalette = RetroThemePalette(
  isDark = true,
  background = Color(0xFF0C0D1A),
  surface = Color(0xFF161830),
  surfaceAlt = Color(0xFF1F2242),
  surfaceHighest = Color(0xFF282C54),
  ink = Color(0xFFF4F7FF),
  muted = Color(0xFFC2CCF5),
  primary = Color(0xFF38F2FF),
  onPrimary = Color(0xFF08101C),
  secondary = Color(0xFFFF4FD8),
  onSecondary = Color(0xFF140718),
  tertiary = Color(0xFFFFD84D),
  border = Color(0xFF3D4480),
  shadow = Color(0xFF05060F),
  scanlines = false,
)

val RetroGameBoyPalette = RetroThemePalette(
  isDark = false,
  background = Color(0xFF9BBC0F),
  surface = Color(0xFF8BAC0F),
  surfaceAlt = Color(0xFF7B9A0D),
  surfaceHighest = Color(0xFF6B8A0B),
  ink = Color(0xFF0F380F),
  muted = Color(0xFF1E4B1E),
  primary = Color(0xFF0F380F),
  onPrimary = Color(0xFF9BBC0F),
  secondary = Color(0xFF306230),
  onSecondary = Color(0xFF9BBC0F),
  tertiary = Color(0xFF0F380F),
  border = Color(0xFF0F380F),
  shadow = Color(0xFF0A260A),
  scanlines = false,
)

val RetroSnesPalette = RetroThemePalette(
  isDark = false,
  background = Color(0xFFE7E1D5),
  surface = Color(0xFFF4EFE6),
  surfaceAlt = Color(0xFFD8D0C1),
  surfaceHighest = Color(0xFFCCC3B2),
  ink = Color(0xFF1E2028),
  muted = Color(0xFF5B5E6B),
  primary = Color(0xFFC83E37),
  onPrimary = Color(0xFFFFFAF2),
  secondary = Color(0xFF2D5DA1),
  onSecondary = Color(0xFFFFFAF2),
  tertiary = Color(0xFFD99B18),
  border = Color(0xFF23252C),
  shadow = Color(0xFF23252C),
  scanlines = false,
)

fun SurfaceInterfaceStyle.retroPaletteOrNull(): RetroThemePalette? = when (this) {
  SurfaceInterfaceStyle.RetroArcade -> RetroArcadePalette
  SurfaceInterfaceStyle.RetroGameBoy -> RetroGameBoyPalette
  SurfaceInterfaceStyle.RetroSnes -> RetroSnesPalette
  else -> null
}

fun retroColorScheme(palette: RetroThemePalette): ColorScheme =
  if (palette.isDark) {
    darkColorScheme(
      primary = palette.primary,
      onPrimary = palette.onPrimary,
      primaryContainer = palette.primary.copy(alpha = 0.24f).compositeOver(palette.surface),
      onPrimaryContainer = palette.primary,
      secondary = palette.secondary,
      onSecondary = palette.onSecondary,
      secondaryContainer = palette.surfaceAlt,
      onSecondaryContainer = palette.ink,
      tertiary = palette.tertiary,
      onTertiary = Color(0xFF101010),
      background = palette.background,
      onBackground = palette.ink,
      surface = palette.surface,
      onSurface = palette.ink,
      surfaceVariant = palette.surfaceAlt,
      onSurfaceVariant = palette.muted,
      surfaceContainerLowest = palette.background,
      surfaceContainerLow = palette.surface,
      surfaceContainer = palette.surface,
      surfaceContainerHigh = palette.surfaceAlt,
      surfaceContainerHighest = palette.surfaceHighest,
      outline = palette.muted,
      outlineVariant = palette.border.copy(alpha = 0.65f),
      error = Color(0xFFFF4D6D),
      onError = Color(0xFF16040A),
    )
  } else {
    lightColorScheme(
      primary = palette.primary,
      onPrimary = palette.onPrimary,
      primaryContainer = palette.primary.copy(alpha = if (palette === RetroGameBoyPalette) 0.20f else 0.16f).compositeOver(palette.surface),
      onPrimaryContainer = palette.ink,
      secondary = palette.secondary,
      onSecondary = palette.onSecondary,
      secondaryContainer = palette.surfaceAlt,
      onSecondaryContainer = palette.ink,
      tertiary = palette.tertiary,
      onTertiary = palette.ink,
      background = palette.background,
      onBackground = palette.ink,
      surface = palette.surface,
      onSurface = palette.ink,
      surfaceVariant = palette.surfaceAlt,
      onSurfaceVariant = palette.muted,
      surfaceContainerLowest = palette.background,
      surfaceContainerLow = palette.surface,
      surfaceContainer = palette.surface,
      surfaceContainerHigh = palette.surfaceAlt,
      surfaceContainerHighest = palette.surfaceHighest,
      outline = palette.border,
      outlineVariant = palette.border.copy(alpha = 0.55f),
      error = if (palette === RetroGameBoyPalette) palette.ink else Color(0xFFB3261E),
      onError = if (palette === RetroGameBoyPalette) palette.background else Color.White,
    )
  }

val RetroShapes: Shapes = Shapes(
  extraSmall = RoundedCornerShape(0.dp),
  small = RoundedCornerShape(0.dp),
  medium = RoundedCornerShape(0.dp),
  large = RoundedCornerShape(0.dp),
  largeIncreased = RoundedCornerShape(0.dp),
  extraLarge = RoundedCornerShape(0.dp),
  extraLargeIncreased = RoundedCornerShape(0.dp),
  extraExtraLarge = RoundedCornerShape(0.dp),
)

private fun TextStyle.asRetro(): TextStyle = copy(
  fontFamily = FontFamily.Monospace,
  fontWeight = if ((fontWeight?.weight ?: 400) >= 600) FontWeight.ExtraBold else FontWeight.SemiBold,
)

fun retroTypography(base: Typography): Typography = base.copy(
  displayLarge = base.displayLarge.asRetro(),
  displayMedium = base.displayMedium.asRetro(),
  displaySmall = base.displaySmall.asRetro(),
  headlineLarge = base.headlineLarge.asRetro(),
  headlineMedium = base.headlineMedium.asRetro(),
  headlineSmall = base.headlineSmall.asRetro(),
  titleLarge = base.titleLarge.asRetro(),
  titleMedium = base.titleMedium.asRetro(),
  titleSmall = base.titleSmall.asRetro(),
  bodyLarge = base.bodyLarge.asRetro(),
  bodyMedium = base.bodyMedium.asRetro(),
  bodySmall = base.bodySmall.asRetro(),
  labelLarge = base.labelLarge.asRetro(),
  labelMedium = base.labelMedium.asRetro(),
  labelSmall = base.labelSmall.asRetro(),
)

/** Ultra-lightweight GPU-tiled pixel grid + optional CRT scanline overlay (1–2 draw calls/frame). */
fun Modifier.retroScreenOverlay(
  style: SurfaceInterfaceStyle,
  scanlinesEnabled: Boolean = false,
  scanlineIntensity: RetroScanlineIntensity = RetroScanlineIntensity.Light,
): Modifier {
  val palette = style.retroPaletteOrNull() ?: return this
  val gridColor = if (palette.isDark) Color.White.copy(alpha = 0.025f) else Color.Black.copy(alpha = 0.035f)
  val scanAlpha =
    when (scanlineIntensity) {
      RetroScanlineIntensity.Light -> if (palette.isDark) 0.06f else 0.03f
      RetroScanlineIntensity.Classic -> if (palette.isDark) 0.14f else 0.06f
    }
  val scanlineColor = Color.Black.copy(alpha = scanAlpha)
  return drawWithCache {
    val gridPx = 16.dp.toPx().roundToInt().coerceAtLeast(8)
    val gridBitmap = ImageBitmap(gridPx, gridPx)
    val gridCanvas = Canvas(gridBitmap)
    val gridPaint =
      Paint().apply {
        color = gridColor
        strokeWidth = 1f
      }
    gridCanvas.drawLine(Offset(0.5f, 0f), Offset(0.5f, gridPx.toFloat()), gridPaint)
    gridCanvas.drawLine(Offset(0f, 0.5f), Offset(gridPx.toFloat(), 0.5f), gridPaint)
    val gridBrush = ShaderBrush(ImageShader(gridBitmap, TileMode.Repeated, TileMode.Repeated))

    val scanBrush =
      if (scanlinesEnabled) {
        val scanPx = 3.dp.toPx().roundToInt().coerceAtLeast(2)
        val scanThickness = 1.dp.toPx().coerceAtLeast(1f)
        val scanBitmap = ImageBitmap(1, scanPx)
        val scanCanvas = Canvas(scanBitmap)
        val scanPaint = Paint().apply { color = scanlineColor }
        scanCanvas.drawRect(0f, 0f, 1f, scanThickness, scanPaint)
        ShaderBrush(ImageShader(scanBitmap, TileMode.Repeated, TileMode.Repeated))
      } else {
        null
      }

    onDrawWithContent {
      drawContent()
      drawRect(brush = gridBrush)
      if (scanBrush != null) {
        drawRect(brush = scanBrush)
      }
    }
  }
}

/** Tactile 8-bit keycap press shift (1.5dp down-right) with zero recomposition or layout churn. */
@Composable
fun Modifier.retroKeycapPress(
  interactionSource: MutableInteractionSource,
  enabled: Boolean = true,
  offset: Dp = 1.5.dp,
): Modifier {
  if (!enabled) return this
  val pressed by interactionSource.collectIsPressedAsState()
  return graphicsLayer {
    if (pressed) {
      val px = offset.toPx()
      translationX = px
      translationY = px
    }
  }
}

/** Crisp 8-bit hard drop shadow with zero blur overhead. */
fun Modifier.retroHardShadow(
  style: SurfaceInterfaceStyle,
  offset: Dp = 3.dp,
): Modifier {
  val palette = style.retroPaletteOrNull() ?: return this
  return drawBehind {
    val px = offset.toPx()
    drawRect(
      color = palette.shadow,
      topLeft = Offset(px, px),
      size = size,
    )
  }
}
