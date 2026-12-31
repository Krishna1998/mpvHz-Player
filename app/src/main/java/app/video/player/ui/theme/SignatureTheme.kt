/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.preferences.SurfaceInterfaceStyle
import kotlin.math.roundToInt

enum class SignatureTypographyStyle { Sans, Serif, Mono }

data class SignatureThemePalette(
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
  val onTertiary: Color,
  val border: Color,
  val borderWidth: Dp,
  val borderRespectsScale: Boolean,
  val cardCornerRadius: Dp,
  val controlCornerRadius: Dp,
  val typographyStyle: SignatureTypographyStyle,
  val hardShadowColor: Color? = null,
  val showDraftingGrid: Boolean = false,
  val useDashedBorders: Boolean = false,
)

val NeoBrutalPopPalette = SignatureThemePalette(
  isDark = false,
  background = Color(0xFFFFF6E5),
  surface = Color(0xFFFFFFFF),
  surfaceAlt = Color(0xFFFFE6A7),
  surfaceHighest = Color(0xFFFFD875),
  ink = Color(0xFF141414),
  muted = Color(0xFF4A4A4A),
  primary = Color(0xFFFF5A5F),
  onPrimary = Color(0xFFFFFFFF),
  secondary = Color(0xFF7B61FF),
  onSecondary = Color(0xFFFFFFFF),
  tertiary = Color(0xFFFFD23F),
  onTertiary = Color(0xFF141414),
  border = Color(0xFF141414),
  borderWidth = 2.dp,
  borderRespectsScale = false,
  cardCornerRadius = 12.dp,
  controlCornerRadius = 8.dp,
  typographyStyle = SignatureTypographyStyle.Sans,
  hardShadowColor = Color(0xFF141414),
)

val SwissStudioPalette = SignatureThemePalette(
  isDark = true,
  background = Color(0xFF111111),
  surface = Color(0xFF181818),
  surfaceAlt = Color(0xFF222222),
  surfaceHighest = Color(0xFF2C2C2C),
  ink = Color(0xFFF5F5F0),
  muted = Color(0xFF9E9E98),
  primary = Color(0xFFFF4500),
  onPrimary = Color(0xFFFFFFFF),
  secondary = Color(0xFFF5F5F0),
  onSecondary = Color(0xFF111111),
  tertiary = Color(0xFFE8B931),
  onTertiary = Color(0xFF111111),
  border = Color(0xFF333333),
  borderWidth = 1.dp,
  borderRespectsScale = false,
  cardCornerRadius = 4.dp,
  controlCornerRadius = 2.dp,
  typographyStyle = SignatureTypographyStyle.Sans,
)

val CozySepiaPaperPalette = SignatureThemePalette(
  isDark = false,
  background = Color(0xFFF4ECD8),
  surface = Color(0xFFFAF5E8),
  surfaceAlt = Color(0xFFE9DEC3),
  surfaceHighest = Color(0xFFDFD1B0),
  ink = Color(0xFF2D231B),
  muted = Color(0xFF6E5B4B),
  primary = Color(0xFFB85233),
  onPrimary = Color(0xFFFFF9F0),
  secondary = Color(0xFF3F6A58),
  onSecondary = Color(0xFFFFF9F0),
  tertiary = Color(0xFFD19B41),
  onTertiary = Color(0xFF241907),
  border = Color(0xFFCBBBA0),
  borderWidth = 1.dp,
  borderRespectsScale = true,
  cardCornerRadius = 14.dp,
  controlCornerRadius = 8.dp,
  typographyStyle = SignatureTypographyStyle.Serif,
)

val NordicAuroraPalette = SignatureThemePalette(
  isDark = true,
  background = Color(0xFF0D1520),
  surface = Color(0xFF152130),
  surfaceAlt = Color(0xFF1D2C3F),
  surfaceHighest = Color(0xFF26384F),
  ink = Color(0xFFECF5F8),
  muted = Color(0xFF9BB2C4),
  primary = Color(0xFF6CE5C7),
  onPrimary = Color(0xFF06201B),
  secondary = Color(0xFFA7B6FF),
  onSecondary = Color(0xFF101633),
  tertiary = Color(0xFFFFD494),
  onTertiary = Color(0xFF241700),
  border = Color(0xFF9BB2C4).copy(alpha = 0.24f),
  borderWidth = 1.dp,
  borderRespectsScale = true,
  cardCornerRadius = 18.dp,
  controlCornerRadius = 12.dp,
  typographyStyle = SignatureTypographyStyle.Sans,
)

val BlueprintHudPalette = SignatureThemePalette(
  isDark = true,
  background = Color(0xFF0A1E36),
  surface = Color(0xFF0E2847),
  surfaceAlt = Color(0xFF14345A),
  surfaceHighest = Color(0xFF1B4370),
  ink = Color(0xFFEBF7FF),
  muted = Color(0xFF8FC4E8),
  primary = Color(0xFF4CC9F0),
  onPrimary = Color(0xFF051926),
  secondary = Color(0xFFF8FAFC),
  onSecondary = Color(0xFF0A1E36),
  tertiary = Color(0xFFFFB703),
  onTertiary = Color(0xFF1D1400),
  border = Color(0xFF4CC9F0).copy(alpha = 0.58f),
  borderWidth = 1.2.dp,
  borderRespectsScale = false,
  cardCornerRadius = 4.dp,
  controlCornerRadius = 2.dp,
  typographyStyle = SignatureTypographyStyle.Mono,
  showDraftingGrid = true,
)

val SoftClay3DPalette = SignatureThemePalette(
  isDark = true,
  background = Color(0xFF1A1724),
  surface = Color(0xFF2B263D),
  surfaceAlt = Color(0xFF36304C),
  surfaceHighest = Color(0xFF423A5C),
  ink = Color(0xFFF7F3FF),
  muted = Color(0xFFC0B6D6),
  primary = Color(0xFFFF8B73),
  onPrimary = Color(0xFF260D08),
  secondary = Color(0xFF9BF0D0),
  onSecondary = Color(0xFF08241A),
  tertiary = Color(0xFFFFD670),
  onTertiary = Color(0xFF241B00),
  border = Color.White.copy(alpha = 0.16f),
  borderWidth = 1.2.dp,
  borderRespectsScale = true,
  cardCornerRadius = 20.dp,
  controlCornerRadius = 14.dp,
  typographyStyle = SignatureTypographyStyle.Sans,
)

val VoidDotRedPalette = SignatureThemePalette(
  isDark = true,
  background = Color(0xFF000000),
  surface = Color(0xFF000000),
  surfaceAlt = Color(0xFF0C0C0E),
  surfaceHighest = Color(0xFF1A1A1E),
  ink = Color(0xFFF5F5F5),
  muted = Color(0xFF9A9AA2),
  primary = Color(0xFFFF002B),
  onPrimary = Color(0xFFFFFFFF),
  secondary = Color(0xFFFFFFFF),
  onSecondary = Color(0xFF000000),
  tertiary = Color(0xFFFF3352),
  onTertiary = Color(0xFF000000),
  border = Color.White.copy(alpha = 0.48f),
  borderWidth = 1.dp,
  borderRespectsScale = true,
  cardCornerRadius = 14.dp,
  controlCornerRadius = 8.dp,
  typographyStyle = SignatureTypographyStyle.Mono,
  useDashedBorders = true,
)

fun SurfaceInterfaceStyle.signaturePaletteOrNull(): SignatureThemePalette? = when (this) {
  SurfaceInterfaceStyle.NeoBrutalPop -> NeoBrutalPopPalette
  SurfaceInterfaceStyle.VoidDotRed -> VoidDotRedPalette
  SurfaceInterfaceStyle.SwissStudio -> SwissStudioPalette
  SurfaceInterfaceStyle.CozySepiaPaper -> CozySepiaPaperPalette
  SurfaceInterfaceStyle.NordicAurora -> NordicAuroraPalette
  SurfaceInterfaceStyle.BlueprintHud -> BlueprintHudPalette
  SurfaceInterfaceStyle.SoftClay3D -> SoftClay3DPalette
  else -> null
}

fun SignatureThemePalette.toBorderStroke(borderScale: Float): BorderStroke? =
  if (!borderRespectsScale) {
    BorderStroke(borderWidth, border)
  } else if (borderScale > 0f) {
    BorderStroke(borderWidth, border.copy(alpha = (border.alpha * borderScale).coerceIn(0f, 1f)))
  } else {
    null
  }

fun signatureColorScheme(palette: SignatureThemePalette): ColorScheme =
  if (palette.isDark) {
    darkColorScheme(
      primary = palette.primary,
      onPrimary = palette.onPrimary,
      primaryContainer = palette.primary.copy(alpha = 0.22f).compositeOver(palette.surface),
      onPrimaryContainer = palette.primary,
      secondary = palette.secondary,
      onSecondary = palette.onSecondary,
      secondaryContainer = palette.surfaceAlt,
      onSecondaryContainer = palette.ink,
      tertiary = palette.tertiary,
      onTertiary = palette.onTertiary,
      tertiaryContainer = palette.tertiary.copy(alpha = 0.20f).compositeOver(palette.surface),
      onTertiaryContainer = palette.tertiary,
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
      outlineVariant = palette.border,
      error = Color(0xFFFF6B7A),
      onError = Color(0xFF1F0308),
    )
  } else {
    lightColorScheme(
      primary = palette.primary,
      onPrimary = palette.onPrimary,
      primaryContainer = palette.primary.copy(alpha = 0.16f).compositeOver(palette.surface),
      onPrimaryContainer = palette.ink,
      secondary = palette.secondary,
      onSecondary = palette.onSecondary,
      secondaryContainer = palette.surfaceAlt,
      onSecondaryContainer = palette.ink,
      tertiary = palette.tertiary,
      onTertiary = palette.onTertiary,
      tertiaryContainer = palette.tertiary.copy(alpha = 0.22f).compositeOver(palette.surface),
      onTertiaryContainer = palette.ink,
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
      outlineVariant = palette.border.copy(alpha = 0.58f),
      error = Color(0xFFB3261E),
      onError = Color.White,
    )
  }

fun signatureShapes(palette: SignatureThemePalette): Shapes {
  val ctrl = palette.controlCornerRadius
  val card = palette.cardCornerRadius
  val lg = (card + 4.dp).coerceAtLeast(card)
  return Shapes(
    extraSmall = RoundedCornerShape((ctrl / 2f).coerceAtLeast(2.dp)),
    small = RoundedCornerShape(ctrl),
    medium = RoundedCornerShape(card),
    large = RoundedCornerShape(card),
    largeIncreased = RoundedCornerShape(lg),
    extraLarge = RoundedCornerShape(lg),
    extraLargeIncreased = RoundedCornerShape(lg),
    extraExtraLarge = RoundedCornerShape(lg),
  )
}

private fun TextStyle.withFamily(family: FontFamily, boldBoost: Boolean = false): TextStyle = copy(
  fontFamily = family,
  fontWeight = if (boldBoost && (fontWeight?.weight ?: 400) >= 600) FontWeight.ExtraBold else fontWeight,
)

fun signatureTypography(base: Typography, palette: SignatureThemePalette): Typography {
  val (family, boost) =
    when (palette.typographyStyle) {
      SignatureTypographyStyle.Sans -> return base
      SignatureTypographyStyle.Serif -> FontFamily.Serif to false
      SignatureTypographyStyle.Mono -> FontFamily.Monospace to true
    }
  return base.copy(
    displayLarge = base.displayLarge.withFamily(family, boost),
    displayMedium = base.displayMedium.withFamily(family, boost),
    displaySmall = base.displaySmall.withFamily(family, boost),
    headlineLarge = base.headlineLarge.withFamily(family, boost),
    headlineMedium = base.headlineMedium.withFamily(family, boost),
    headlineSmall = base.headlineSmall.withFamily(family, boost),
    titleLarge = base.titleLarge.withFamily(family, boost),
    titleMedium = base.titleMedium.withFamily(family, boost),
    titleSmall = base.titleSmall.withFamily(family, boost),
    bodyLarge = base.bodyLarge.withFamily(family, boost),
    bodyMedium = base.bodyMedium.withFamily(family, boost),
    bodySmall = base.bodySmall.withFamily(family, boost),
    labelLarge = base.labelLarge.withFamily(family, boost),
    labelMedium = base.labelMedium.withFamily(family, boost),
    labelSmall = base.labelSmall.withFamily(family, boost),
  )
}

/** GPU-tiled cyan technical drafting grid for Blueprint HUD mode (1 draw call/frame). */
fun Modifier.blueprintGridOverlay(): Modifier =
  drawWithCache {
    val gridPx = 22.dp.toPx().roundToInt().coerceAtLeast(12)
    val bitmap = ImageBitmap(gridPx, gridPx)
    val canvas = Canvas(bitmap)
    val paint =
      Paint().apply {
        color = Color(0xFF4CC9F0).copy(alpha = 0.15f)
        strokeWidth = 1.2f
      }
    canvas.drawLine(Offset(0.5f, 0f), Offset(0.5f, gridPx.toFloat()), paint)
    canvas.drawLine(Offset(0f, 0.5f), Offset(gridPx.toFloat(), 0.5f), paint)
    val brush = ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
    onDrawWithContent {
      drawContent()
      drawRect(brush = brush)
    }
  }

/** Soft top-lit clay bevel rim + inner sheen for Soft Clay 3D surfaces. */
fun Modifier.softClayHighlight(
  style: SurfaceInterfaceStyle,
  cornerRadius: Dp = 20.dp,
): Modifier {
  if (style != SurfaceInterfaceStyle.SoftClay3D) return this
  return drawBehind {
    val cr = cornerRadius.toPx()
    drawRoundRect(
      brush = androidx.compose.ui.graphics.Brush.verticalGradient(
        colors = listOf(
          Color.White.copy(alpha = 0.13f),
          Color.Transparent,
          Color.Black.copy(alpha = 0.24f),
        ),
      ),
      cornerRadius = CornerRadius(cr, cr),
    )
  }
}

/** Hard offset pop shadow used by Neo-Brutal Pop cards and floating surfaces. */
fun Modifier.neoBrutalShadow(
  style: SurfaceInterfaceStyle,
  offset: Dp = 3.dp,
  cornerRadius: Dp = 12.dp,
): Modifier {
  val shadowColor = style.signaturePaletteOrNull()?.hardShadowColor ?: return this
  return drawBehind {
    val px = offset.toPx()
    val cr = cornerRadius.toPx().coerceIn(0f, size.minDimension / 2f)
    drawRoundRect(
      color = shadowColor,
      topLeft = Offset(px, px),
      size = size,
      cornerRadius = CornerRadius(cr, cr),
    )
  }
}

/** GPU-cached dashed rounded-rect outline for Void Dot-Red OLED surfaces (supports per-corner radii). */
fun Modifier.voidDashedBorder(
  enabled: Boolean,
  color: Color,
  cornerRadius: Dp = 14.dp,
  topCornerRadius: Dp = cornerRadius,
  bottomCornerRadius: Dp = cornerRadius,
  strokeWidth: Dp = 1.dp,
  dashLength: Dp = 4.dp,
  gapLength: Dp = 3.dp,
): Modifier {
  if (!enabled) return this
  return drawWithCache {
    val sw = strokeWidth.toPx()
    val half = sw / 2f
    val maxCr = minOf(size.width - sw, size.height - sw).coerceAtLeast(0f) / 2f
    val topCr = (topCornerRadius.toPx() - half).coerceIn(0f, maxCr)
    val botCr = (bottomCornerRadius.toPx() - half).coerceIn(0f, maxCr)
    val path = androidx.compose.ui.graphics.Path().apply {
      addRoundRect(
        androidx.compose.ui.geometry.RoundRect(
          left = half,
          top = half,
          right = (size.width - half).coerceAtLeast(half),
          bottom = (size.height - half).coerceAtLeast(half),
          topLeftCornerRadius = CornerRadius(topCr, topCr),
          topRightCornerRadius = CornerRadius(topCr, topCr),
          bottomRightCornerRadius = CornerRadius(botCr, botCr),
          bottomLeftCornerRadius = CornerRadius(botCr, botCr),
        ),
      )
    }
    val stroke =
      Stroke(
        width = sw,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLength.toPx(), gapLength.toPx()), 0f),
      )
    onDrawWithContent {
      drawContent()
      drawPath(path = path, color = color, style = stroke)
    }
  }
}
