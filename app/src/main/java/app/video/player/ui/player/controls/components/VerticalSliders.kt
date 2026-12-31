/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import app.video.player.preferences.preference.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.R
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.VolumeAndBrightnessHudStyle
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LocalKyantPlayerBackdrop
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.voidDashedBorder
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import org.koin.compose.koinInject

fun percentage(
  value: Float,
  range: ClosedFloatingPointRange<Float>,
): Float = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

private val LevelPillWidth = 42.dp
private val LevelPillHeight = 220.dp
private val LevelPillInset = 14.dp
private val LevelPillIconSize = 20.dp
private val LevelPillLabelHeight = 18.dp

/**
 * Android TV style level indicator: one capsule filled from the bottom with the theme gradient,
 * the value inside at the top and the icon inside at the bottom. Label and icon switch to the
 * fill's content colour once the level rises under them, so they stay readable at any level.
 */
@Composable
private fun LevelPill(
  fraction: Float,
  overflowFraction: Float,
  label: String,
  icon: AppIcon,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = surfaceStyle.retroPaletteOrNull()
  val sigPalette = surfaceStyle.signaturePaletteOrNull()
  val enableLiquidGlass = liquidGlassActive()
  val glassSettings = rememberLiquidGlassSettings()
  // Glass needs the player's sampled video layer. Until it exists (first frames, renderer switches)
  // the pill keeps its regular darker form instead of drawing a glass rim around nothing.
  val glassBackdrop = LocalKyantPlayerBackdrop.current?.takeIf { enableLiquidGlass && retroPalette == null && sigPalette == null }
  val density = LocalDensity.current
  val shape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape(sigPalette.controlCornerRadius)
    else -> CircleShape
  }
  val fillSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 380f)
  val level by animateFloatAsState(fraction.coerceIn(0f, 1f), fillSpring, label = "level_pill_fill")
  val overflow by animateFloatAsState(overflowFraction.coerceIn(0f, 1f), fillSpring, label = "level_pill_overflow")
  val covered = maxOf(level, overflow)
  val iconCovered = covered >= (LevelPillInset + LevelPillIconSize / 2) / LevelPillHeight
  val labelCovered = covered >= 1f - (LevelPillInset + LevelPillLabelHeight / 2) / LevelPillHeight
  val overflowOnTop = overflow >= level
  val baseIconInk = retroPalette?.ink ?: sigPalette?.ink ?: Color.White
  val baseLabelInk = retroPalette?.ink ?: sigPalette?.ink ?: Color.White
  val iconTint by animateColorAsState(
    when {
      !iconCovered -> baseIconInk
      overflowOnTop -> colors.onError
      retroPalette != null -> retroPalette.onPrimary
      sigPalette != null -> sigPalette.onPrimary
      else -> colors.onPrimary
    },
    label = "level_pill_icon",
  )
  val labelColor by animateColorAsState(
    when {
      !labelCovered -> baseLabelInk
      overflowOnTop -> colors.onErrorContainer
      retroPalette != null -> retroPalette.onPrimary
      sigPalette != null -> sigPalette.onPrimary
      else -> colors.onPrimaryContainer
    },
    label = "level_pill_label",
  )
  // Same gradient as before: primaryContainer at the top of the fill, primary at its base.
  val fillBrush = remember(colors.primaryContainer, colors.primary, retroPalette, sigPalette) {
    when {
      retroPalette != null -> Brush.verticalGradient(listOf(retroPalette.primary, retroPalette.primary))
      sigPalette != null -> Brush.verticalGradient(listOf(sigPalette.primary, sigPalette.primary))
      colors.primary.luminance() < 0.25f -> Brush.verticalGradient(listOf(Color.White, Color.White.copy(alpha = 0.85f)))
      else -> Brush.verticalGradient(listOf(colors.primaryContainer, colors.primary))
    }
  }
  val overflowBrush = remember(colors.errorContainer, colors.error) {
    Brush.verticalGradient(listOf(colors.error, colors.errorContainer))
  }

  Box(
    modifier =
      modifier
        .size(LevelPillWidth, LevelPillHeight)
        .then(
          if (retroPalette != null) {
            Modifier.retroHardShadow(surfaceStyle, offset = 3.dp)
          } else if (glassBackdrop != null) {
            Modifier.drawBackdrop(
              backdrop = glassBackdrop,
              shape = { shape },
              effects = {
                liquidGlassEffects(
                  glassSettings,
                  with(density) { 10.dp.toPx() },
                  with(density) { 10.dp.toPx() },
                  with(density) { 16.dp.toPx() },
                )
              },
              highlight = { glassSettings.highlight(Highlight.Default) },
              shadow = { Shadow(color = Color.Black.copy(alpha = 0.25f), radius = 8.dp) },
              innerShadow = { InnerShadow(color = Color.White.copy(alpha = 0.15f), radius = 1.5.dp) },
            )
          } else {
            Modifier
          },
        ).clip(shape)
        .background(retroPalette?.surfaceAlt ?: Color.Black.copy(alpha = if (glassBackdrop != null) 0.35f else 0.72f))
        .border(
          if (retroPalette != null) 2.5.dp else 1.dp,
          retroPalette?.border ?: Color.White.copy(alpha = 0.20f),
          shape,
        ),
  ) {
    Box(
      Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .fillMaxHeight(level)
        .background(fillBrush),
    )
    if (overflow > 0f) {
      Box(
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .fillMaxHeight(overflow)
          .background(overflowBrush),
      )
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.withTabularDigits(),
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      color = labelColor,
      maxLines = 1,
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .padding(top = LevelPillInset)
          .height(LevelPillLabelHeight)
          .stableNumericWidth(label),
    )
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = LevelPillInset)
          .size(LevelPillIconSize),
    )
  }
}

/**
 * Top floating liquid capsule (Dynamic Island style).
 */
@Composable
private fun DynamicIslandHud(
  fraction: Float,
  overflowFraction: Float,
  label: String,
  icon: AppIcon,
  isVolume: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = surfaceStyle.retroPaletteOrNull()
  val sigPalette = surfaceStyle.signaturePaletteOrNull()
  val enableLiquidGlass = liquidGlassActive()
  val glassSettings = rememberLiquidGlassSettings()
  val glassBackdrop = LocalKyantPlayerBackdrop.current?.takeIf { enableLiquidGlass && retroPalette == null && sigPalette == null }
  val density = LocalDensity.current
  val shape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape(sigPalette.controlCornerRadius)
    else -> CircleShape
  }
  val fillSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 380f)
  val level by animateFloatAsState(fraction.coerceIn(0f, 1f), fillSpring, label = "di_level")
  val overflow by animateFloatAsState(overflowFraction.coerceIn(0f, 1f), fillSpring, label = "di_overflow")

  val highContrastAccent =
    when {
      retroPalette != null -> retroPalette.ink
      sigPalette != null -> sigPalette.ink
      colors.primary.luminance() < 0.28f -> Color.White
      else -> colors.primary
    }
  val fillBrush = remember(colors.primaryContainer, colors.primary, retroPalette, sigPalette) {
    when {
      retroPalette != null -> Brush.horizontalGradient(listOf(retroPalette.primary, retroPalette.primary))
      sigPalette != null -> Brush.horizontalGradient(listOf(sigPalette.primary, sigPalette.primary))
      colors.primary.luminance() < 0.28f -> Brush.horizontalGradient(listOf(Color.White, Color.White.copy(alpha = 0.82f)))
      else -> Brush.horizontalGradient(listOf(colors.primary, colors.primaryContainer))
    }
  }
  val overflowBrush = remember(colors.errorContainer, colors.error) {
    Brush.horizontalGradient(listOf(colors.error, colors.errorContainer))
  }

  val hasHardShadow = retroPalette != null || sigPalette?.hardShadowColor != null
  val dashedHudSig = sigPalette?.takeIf { it.useDashedBorders }
  val hudCorner = when {
    retroPalette != null -> 0.dp
    sigPalette != null -> sigPalette.controlCornerRadius
    else -> 17.dp
  }
  Box(
    modifier = modifier
      .then(if (hasHardShadow) Modifier.padding(end = 2.5.dp, bottom = 2.5.dp) else Modifier)
      .widthIn(min = 200.dp, max = 236.dp)
      .height(34.dp)
      .then(
        when {
          retroPalette != null -> Modifier.retroHardShadow(surfaceStyle, offset = 2.5.dp)
          sigPalette?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(surfaceStyle, offset = 2.5.dp, cornerRadius = hudCorner)
          glassBackdrop != null ->
            Modifier.drawBackdrop(
              backdrop = glassBackdrop,
              shape = { shape },
              effects = {
                liquidGlassEffects(
                  glassSettings,
                  with(density) { 10.dp.toPx() },
                  with(density) { 10.dp.toPx() },
                  with(density) { 16.dp.toPx() },
                )
              },
              highlight = { glassSettings.highlight(Highlight.Default) },
              shadow = { Shadow(color = Color.Black.copy(alpha = 0.30f), radius = 8.dp) },
              innerShadow = { InnerShadow(color = Color.White.copy(alpha = 0.15f), radius = 1.5.dp) },
            )
          else -> Modifier
        },
      )
      .clip(shape)
      .background(
        retroPalette?.surfaceAlt
          ?: sigPalette?.surfaceAlt?.copy(alpha = 0.94f)
          ?: Color.Black.copy(alpha = if (glassBackdrop != null) 0.48f else 0.78f),
      )
      .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = hudCorner))
      .then(
        when {
          dashedHudSig != null ->
            Modifier.voidDashedBorder(
              enabled = true,
              color = dashedHudSig.border,
              cornerRadius = hudCorner,
              strokeWidth = dashedHudSig.borderWidth,
            )
          else ->
            Modifier.border(
              when {
                retroPalette != null -> 2.dp
                sigPalette != null -> sigPalette.borderWidth
                else -> 1.dp
              },
              retroPalette?.border ?: sigPalette?.border ?: Color.White.copy(alpha = 0.22f),
              shape,
            )
        },
      )
      .padding(horizontal = 12.dp),
    contentAlignment = Alignment.CenterStart,
  ) {
    Row(
      modifier = Modifier.fillMaxSize(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (overflow > 0f) colors.error else highContrastAccent,
        modifier = Modifier.size(18.dp),
      )

      Spacer(modifier = Modifier.width(8.dp))

      Box(
        modifier = Modifier
          .weight(1f)
          .height(if (retroPalette != null || sigPalette?.hardShadowColor != null) 7.dp else 6.dp)
          .clip(shape)
          .background(
            when {
              retroPalette != null -> retroPalette.surfaceHighest
              sigPalette != null && !sigPalette.isDark -> sigPalette.ink.copy(alpha = 0.20f)
              sigPalette != null -> sigPalette.surfaceHighest
              else -> Color.White.copy(alpha = 0.22f)
            },
          )
          .then(
            when {
              retroPalette != null -> Modifier.border(1.dp, retroPalette.border, shape)
              sigPalette != null && !sigPalette.useDashedBorders ->
                Modifier.border(sigPalette.borderWidth.coerceAtMost(1.dp), sigPalette.border, shape)
              else -> Modifier
            },
          ),
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(level)
            .background(fillBrush),
        )
        if (overflow > 0f) {
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .fillMaxWidth(overflow)
              .background(overflowBrush),
          )
        }
      }

      Spacer(modifier = Modifier.width(8.dp))

      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.withTabularDigits().copy(fontSize = 12.sp),
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.End,
        color = if (overflow > 0f) colors.error else (retroPalette?.ink ?: sigPalette?.ink ?: Color.White),
        maxLines = 1,
        modifier = Modifier.stableNumericWidth(label),
      )

      if (overflow > 0f && isVolume) {
        Spacer(modifier = Modifier.width(4.dp))
        Box(
          modifier = Modifier
            .clip(if (retroPalette != null) RoundedCornerShape(0.dp) else RoundedCornerShape(4.dp))
            .background(colors.error.copy(alpha = 0.22f))
            .padding(horizontal = 3.dp, vertical = 1.dp),
        ) {
          Text(
            text = "+dB",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.ExtraBold),
            color = colors.error,
          )
        }
      }
    }
  }
}

/**
 * Discrete futuristic glass blocks (Segmented Blocks style).
 */
@Composable
private fun SegmentedBlocksHud(
  fraction: Float,
  overflowFraction: Float,
  label: String,
  icon: AppIcon,
  isVolume: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = surfaceStyle.retroPaletteOrNull()
  val sigPalette = surfaceStyle.signaturePaletteOrNull()
  val enableLiquidGlass = liquidGlassActive()
  val glassSettings = rememberLiquidGlassSettings()
  val glassBackdrop = LocalKyantPlayerBackdrop.current?.takeIf { enableLiquidGlass && retroPalette == null && sigPalette == null }
  val density = LocalDensity.current
  val shape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape(sigPalette.cardCornerRadius)
    else -> RoundedCornerShape(16.dp)
  }
  val blockShape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape((sigPalette.controlCornerRadius * 0.4f).coerceIn(0.dp, 4.dp))
    else -> RoundedCornerShape(3.5.dp)
  }
  val accentColor = retroPalette?.primary ?: sigPalette?.primary ?: colors.primary
  val inkColor = retroPalette?.ink ?: sigPalette?.ink ?: accentColor
  val inactiveBlock = when {
    retroPalette != null -> retroPalette.surfaceHighest
    sigPalette != null && !sigPalette.isDark -> sigPalette.ink.copy(alpha = 0.18f)
    sigPalette != null -> sigPalette.surfaceHighest
    else -> Color.White.copy(alpha = 0.10f)
  }
  val fillSpring = spring<Float>(dampingRatio = 0.85f, stiffness = 380f)
  val level by animateFloatAsState(fraction.coerceIn(0f, 1f), fillSpring, label = "seg_level")
  val overflow by animateFloatAsState(overflowFraction.coerceIn(0f, 1f), fillSpring, label = "seg_overflow")

  val totalSegments = 10
  val activeSegments = (level * totalSegments).toInt().coerceIn(0, totalSegments)
  val overflowSegments = if (overflow > 0f) (overflow * 3).toInt().coerceAtLeast(1) else 0

  Box(
    modifier = modifier
      .width(48.dp)
      .height(232.dp)
      .then(
        when {
          retroPalette != null -> Modifier.retroHardShadow(surfaceStyle, offset = 3.dp)
          sigPalette?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(surfaceStyle, offset = 3.dp, cornerRadius = sigPalette.cardCornerRadius)
          glassBackdrop != null ->
            Modifier.drawBackdrop(
              backdrop = glassBackdrop,
              shape = { shape },
              effects = {
                liquidGlassEffects(
                  glassSettings,
                  with(density) { 10.dp.toPx() },
                  with(density) { 10.dp.toPx() },
                  with(density) { 16.dp.toPx() },
                )
              },
              highlight = { glassSettings.highlight(Highlight.Default) },
              shadow = { Shadow(color = Color.Black.copy(alpha = 0.3f), radius = 8.dp) },
              innerShadow = { InnerShadow(color = Color.White.copy(alpha = 0.15f), radius = 1.5.dp) },
            )
          else -> Modifier
        },
      )
      .clip(shape)
      .background(
        retroPalette?.surfaceAlt
          ?: sigPalette?.surfaceAlt?.copy(alpha = 0.94f)
          ?: Color.Black.copy(alpha = if (glassBackdrop != null) 0.30f else 0.58f),
      )
      .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = sigPalette?.cardCornerRadius ?: 0.dp))
      .border(
        when {
          retroPalette != null -> 2.5.dp
          sigPalette != null -> sigPalette.borderWidth
          else -> 1.dp
        },
        retroPalette?.border ?: sigPalette?.border ?: Color.White.copy(alpha = 0.14f),
        shape,
      )
      .padding(vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      modifier = Modifier.fillMaxHeight(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.withTabularDigits(),
        fontWeight = FontWeight.ExtraBold,
        textAlign = TextAlign.Center,
        color = if (overflow > 0f) colors.error else inkColor,
        maxLines = 1,
        modifier = Modifier.stableNumericWidth(label),
      )

      Column(
        verticalArrangement = Arrangement.spacedBy(3.5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        for (i in 9 downTo 0) {
          val isActive = i < activeSegments
          val isBoosted = overflowSegments > 0 && i >= (totalSegments - overflowSegments)
          val blockColor = when {
            isBoosted -> colors.error
            isActive -> accentColor
            else -> inactiveBlock
          }

          Box(
            modifier = Modifier
              .width(30.dp)
              .height(8.5.dp)
              .clip(blockShape)
              .background(blockColor),
          )
        }
      }

      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = if (overflow > 0f) colors.error else inkColor,
        modifier = Modifier.size(19.dp),
      )
    }
  }
}

@Composable
private fun MasterHud(
  fraction: Float,
  overflowFraction: Float,
  label: String,
  icon: AppIcon,
  isVolume: Boolean,
  modifier: Modifier = Modifier,
) {
  val appearancePreferences = koinInject<AppearancePreferences>()
  val hudStyle by appearancePreferences.volumeAndBrightnessHudStyle.collectAsState()

  when (hudStyle) {
    VolumeAndBrightnessHudStyle.DynamicIsland ->
      DynamicIslandHud(
        fraction = fraction,
        overflowFraction = overflowFraction,
        label = label,
        icon = icon,
        isVolume = isVolume,
        modifier = modifier,
      )
    VolumeAndBrightnessHudStyle.SegmentedBlocks ->
      SegmentedBlocksHud(
        fraction = fraction,
        overflowFraction = overflowFraction,
        label = label,
        icon = icon,
        isVolume = isVolume,
        modifier = modifier,
      )
    VolumeAndBrightnessHudStyle.ClassicCapsule ->
      LevelPill(
        fraction = fraction,
        overflowFraction = overflowFraction,
        label = label,
        icon = icon,
        modifier = modifier,
      )
  }
}

@Composable
fun BrightnessSlider(
  brightness: Float,
  positiveRange: ClosedFloatingPointRange<Float>,
  negativeRange: ClosedFloatingPointRange<Float>,
  modifier: Modifier = Modifier,
) {
  val coercedBrightness = brightness.coerceIn(-negativeRange.endInclusive, positiveRange.endInclusive)
  val percentInt = (coercedBrightness * 100).toInt()
  val percentText = remember(percentInt) { "$percentInt%" }
  val level = percentage(coercedBrightness.coerceIn(0f, positiveRange.endInclusive), positiveRange)
  MasterHud(
    fraction = level,
    overflowFraction = percentage((-coercedBrightness).coerceIn(0f, negativeRange.endInclusive), negativeRange),
    label = percentText,
    icon =
      when {
        coercedBrightness < 0 -> Icons.RoundedFilled.Brightness6
        level <= 0.3f -> Icons.RoundedFilled.BrightnessLow
        level <= 0.6f -> Icons.RoundedFilled.BrightnessMedium
        else -> Icons.RoundedFilled.BrightnessHigh
      },
    isVolume = false,
    modifier = modifier,
  )
}

@Composable
fun VolumeSlider(
  volume: Int,
  volumePercentage: Int,
  mpvVolume: Int,
  range: ClosedRange<Int>,
  boostRange: ClosedRange<Int>?,
  modifier: Modifier = Modifier,
  displayAsPercentage: Boolean = false,
) {
  val volumePercent = volumePercentage.coerceIn(0, 100)
  val boostVolume = mpvVolume - 100
  val textStr = getVolumeSliderText(volume, mpvVolume, boostVolume, volumePercent, displayAsPercentage)
  val volumeText = remember(textStr, displayAsPercentage) {
    textStr + if (displayAsPercentage && !textStr.contains('%')) "%" else ""
  }
  val level =
    if (displayAsPercentage) {
      volumePercent / 100f
    } else {
      percentage(volume.toFloat(), range.start.toFloat()..range.endInclusive.toFloat())
    }
  val boostLevel =
    boostRange?.let {
      percentage(boostVolume.toFloat(), it.start.toFloat()..it.endInclusive.toFloat())
    } ?: 0f
  MasterHud(
    fraction = level,
    overflowFraction = boostLevel,
    label = volumeText,
    icon =
      when (volumePercent) {
        0 -> Icons.RoundedFilled.VolumeOff
        in 0..30 -> Icons.RoundedFilled.VolumeMute
        in 30..60 -> Icons.RoundedFilled.VolumeDown
        in 60..100 -> Icons.RoundedFilled.VolumeUp
        else -> Icons.RoundedFilled.VolumeOff
      },
    isVolume = true,
    modifier = modifier,
  )
}

@Composable
fun getVolumeSliderText(
  volume: Int,
  mpvVolume: Int,
  boostVolume: Int,
  percentage: Int,
  displayAsPercentage: Boolean,
): String {
  return when {
    mpvVolume == 100 ->
      if (displayAsPercentage) {
        "$percentage"
      } else {
        "$volume"
      }

    mpvVolume > 100 -> {
      if (displayAsPercentage) {
        "${percentage + boostVolume}"
      } else {
        stringResource(R.string.volume_slider_absolute_value, volume + boostVolume)
      }
    }

    else -> {
      if (displayAsPercentage) {
        "$percentage"
      } else {
        "$volume"
      }
    }
  }
}
