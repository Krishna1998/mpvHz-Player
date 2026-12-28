/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.preferences.SurfaceInterfaceStyle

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
  muted = Color(0xFF98A2D6),
  primary = Color(0xFF38F2FF),
  onPrimary = Color(0xFF08101C),
  secondary = Color(0xFFFF4FD8),
  onSecondary = Color(0xFF140718),
  tertiary = Color(0xFFFFD84D),
  border = Color(0xFF3D4480),
  shadow = Color(0xFF05060F),
  scanlines = true,
)

val RetroGameBoyPalette = RetroThemePalette(
  isDark = false,
  background = Color(0xFF9BBC0F),
  surface = Color(0xFF8BAC0F),
  surfaceAlt = Color(0xFF7B9A0D),
  surfaceHighest = Color(0xFF6B8A0B),
  ink = Color(0xFF0F380F),
  muted = Color(0xFF306230),
  primary = Color(0xFF0F380F),
  onPrimary = Color(0xFF9BBC0F),
  secondary = Color(0xFF306230),
  onSecondary = Color(0xFF9BBC0F),
  tertiary = Color(0xFF0F380F),
  border = Color(0xFF0F380F),
  shadow = Color(0xFF0A260A),
  scanlines = true,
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
      primaryContainer = palette.primary.copy(alpha = 0.22f),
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
      outline = palette.border,
      outlineVariant = palette.border.copy(alpha = 0.65f),
      error = Color(0xFFFF4D6D),
      onError = Color(0xFF16040A),
    )
  } else {
    lightColorScheme(
      primary = palette.primary,
      onPrimary = palette.onPrimary,
      primaryContainer = palette.primary.copy(alpha = if (palette === RetroGameBoyPalette) 0.22f else 0.16f),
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
  medium = RoundedCornerShape(2.dp),
  large = RoundedCornerShape(2.dp),
  extraLarge = RoundedCornerShape(2.dp),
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

/** Ultra-lightweight GPU pixel grid + optional CRT scanline overlay (zero allocations per frame). */
fun Modifier.retroScreenOverlay(style: SurfaceInterfaceStyle): Modifier {
  val palette = style.retroPaletteOrNull() ?: return this
  val gridColor = if (palette.isDark) Color.White.copy(alpha = 0.025f) else Color.Black.copy(alpha = 0.035f)
  val scanlineColor = if (palette.isDark) Color.Black.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.055f)
  return drawWithCache {
    val gridStep = 16.dp.toPx()
    val scanStep = 3.dp.toPx()
    val scanThickness = 1.dp.toPx()
    onDrawWithContent {
      drawContent()
      var x = 0f
      while (x < size.width) {
        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += gridStep
      }
      var y = 0f
      while (y < size.height) {
        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += gridStep
      }
      if (palette.scanlines) {
        var sy = 0f
        while (sy < size.height) {
          drawRect(scanlineColor, topLeft = Offset(0f, sy), size = Size(size.width, scanThickness))
          sy += scanStep
        }
      }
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
