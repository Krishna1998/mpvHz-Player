/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.video.player.ui.icons.AnimatedIcon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LiquidControlColors
import app.video.player.ui.liquidglass.LiquidToggle
import app.video.player.ui.liquidglass.LocalKyantPlayerBackdrop
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.rememberLowEndDevice
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroKeycapPress
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.utils.rememberAppHaptics
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop

@Composable
fun IconSwitch(
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val haptics = rememberAppHaptics()
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = surfaceStyle.retroPaletteOrNull()
  if (retroPalette != null) {
    val reduceMotion = AppMotion.shouldReduceMotion()
    val trackColor by animateColorAsState(
      targetValue = if (checked) retroPalette.primary else retroPalette.surfaceAlt,
      animationSpec = if (reduceMotion) snap() else tween(110),
      label = "retroSwitchTrack",
    )
    val thumbOffset by animateDpAsState(
      targetValue = if (checked) 25.dp else 3.dp,
      animationSpec = if (reduceMotion) snap() else tween(110),
      label = "retroSwitchThumb",
    )
    val interaction = remember { MutableInteractionSource() }
    val squareShape = RoundedCornerShape(0.dp)
    Box(
      modifier =
        modifier
          .padding(end = 2.dp, bottom = 2.dp)
          .retroKeycapPress(interaction, enabled = onCheckedChange != null && enabled, offset = 1.dp)
          .size(width = 50.dp, height = 28.dp)
          .alpha(if (enabled) 1f else 0.45f)
          .retroHardShadow(surfaceStyle, offset = 2.dp)
          .background(trackColor, squareShape)
          .border(1.5.dp, retroPalette.border, squareShape)
          .then(
            if (onCheckedChange != null) {
              Modifier.clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Switch,
              ) {
                val next = !checked
                onCheckedChange(next)
                haptics.selection(next)
              }
            } else {
              Modifier
            },
          ),
      contentAlignment = Alignment.CenterStart,
    ) {
      Box(
        modifier =
          Modifier
            .offset(x = thumbOffset)
            .size(width = 20.dp, height = 20.dp)
            .background(if (checked) retroPalette.onPrimary else retroPalette.surface, squareShape)
            .border(1.5.dp, retroPalette.border, squareShape),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier
              .size(6.dp)
              .background(if (checked) retroPalette.primary else retroPalette.border, squareShape),
        )
      }
    }
    return
  }

  val liquidGlassEnabled = liquidGlassActive()

  // Avoid a separate sampled glass layer for each settings switch on budget devices.
  val lowEndDevice = rememberLowEndDevice()
  if (liquidGlassEnabled && !lowEndDevice) {
    val switchBackdropColor = MaterialTheme.colorScheme.surfaceContainer
    val backdrop =
      LocalKyantPlayerBackdrop.current ?: rememberCanvasBackdrop { drawRect(switchBackdropColor) }
    LiquidToggle(
      selected = { checked },
      onSelect = { newValue ->
        if (enabled && newValue != checked) {
          onCheckedChange?.invoke(newValue)
          haptics.selection(newValue)
        }
      },
      backdrop = backdrop,
      modifier = modifier,
      accentColor = LiquidControlColors.accent,
      enabled = enabled,
      isInteractive = onCheckedChange != null,
    )
    return
  }

  val sigPalette = surfaceStyle.signaturePaletteOrNull()
  val switchColors =
    if (sigPalette != null) {
      SwitchDefaults.colors(
        checkedThumbColor = sigPalette.onPrimary,
        checkedTrackColor = sigPalette.primary,
        checkedBorderColor = sigPalette.border,
        checkedIconColor = sigPalette.primary,
        uncheckedThumbColor = sigPalette.muted,
        uncheckedTrackColor = sigPalette.surfaceAlt,
        uncheckedBorderColor = sigPalette.border,
        uncheckedIconColor = sigPalette.surfaceAlt,
      )
    } else {
      SwitchDefaults.colors()
    }
  Switch(
    checked = checked,
    onCheckedChange =
      onCheckedChange?.let { callback ->
        { value ->
          if (value != checked) {
            callback(value)
            haptics.selection(value)
          }
        }
      },
    modifier = modifier,
    enabled = enabled,
    colors = switchColors,
    thumbContent = {
      AnimatedIcon(
        imageVector = if (checked) Icons.RoundedFilled.Check else Icons.RoundedFilled.Close,
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize),
      )
    },
  )
}
