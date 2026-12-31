/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.sheets

import app.video.player.ui.player.PlaybackSession

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.components.AppSlider as Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.preferences.AudioPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.components.PlayerSheet
import app.video.player.presentation.components.PlayerSheetAction
import app.video.player.presentation.components.PlayerSheetCloseButton
import app.video.player.presentation.components.RepeatingIconButton
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.preferences.components.SwitchPreference
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.spacing
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import org.koin.compose.koinInject
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun PlaybackSpeedSheet(
  speed: Float,
  speedPresets: List<Float>,
  onSpeedChange: (Float) -> Unit,
  onAddSpeedPreset: (Float) -> Unit,
  onRemoveSpeedPreset: (Float) -> Unit,
  onResetPresets: () -> Unit,
  onMakeDefault: (Float) -> Unit,
  onResetDefault: () -> Unit,
  onDismissRequest: () -> Unit,
  speedControlEnabled: Boolean = true,
  pitchCorrectionEnabled: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val speedHaptics = app.video.player.ui.utils.rememberAdjustmentHaptics(0.05f, 4f, landmarks = listOf(1f))
  val actionHaptics = app.video.player.ui.utils.rememberAppHaptics()
  val adjustSpeed: (Float) -> Unit = { target ->
    if (kotlin.math.abs(target - speed) > 0.001f) {
      onSpeedChange(target)
      speedHaptics.move(speed, target)
    }
  }
  val speedStyle = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val speedRetro = speedStyle.retroPaletteOrNull()
  val speedSig = speedStyle.signaturePaletteOrNull()
  val speedChipShape = when {
    speedRetro != null -> RoundedCornerShape(0.dp)
    speedSig != null -> RoundedCornerShape(speedSig.controlCornerRadius)
    else -> RoundedCornerShape(10.dp)
  }
  val speedBorderWidth = if (speedRetro != null) 1.5.dp else 1.dp

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.btn_label_speed),
    actions = { PlayerSheetCloseButton(onClick = onDismissRequest) },
    bottomBar = {
      val actionShape = when {
        speedRetro != null -> RoundedCornerShape(0.dp)
        speedSig != null -> RoundedCornerShape(speedSig.controlCornerRadius)
        else -> ButtonDefaults.shape
      }
      val actionBorder = when {
        speedRetro != null -> BorderStroke(1.5.dp, speedRetro.border)
        speedSig != null -> BorderStroke(speedSig.borderWidth, speedSig.border)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
      }
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          modifier = Modifier.weight(1f),
          onClick = { onMakeDefault(speed) },
          enabled = speedControlEnabled,
          shape = actionShape,
          border = actionBorder,
          colors = ButtonDefaults.outlinedButtonColors(
            contentColor = speedRetro?.ink ?: speedSig?.ink ?: MaterialTheme.colorScheme.onSurface,
          ),
        ) {
          Text(text = stringResource(id = R.string.player_sheets_speed_make_default))
        }
        Button(
          onClick = {
            onResetDefault()
            onResetPresets()
            onSpeedChange(1.0f)
          },
          enabled = speedControlEnabled,
          shape = actionShape,
          border = speedRetro?.let { BorderStroke(1.5.dp, it.border) },
          colors = ButtonDefaults.buttonColors(
            containerColor = speedRetro?.primary ?: speedSig?.primary ?: MaterialTheme.colorScheme.primary,
            contentColor = speedRetro?.onPrimary ?: speedSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
          ),
        ) {
          Text(text = stringResource(id = R.string.generic_reset))
        }
      }
    },
  ) {
    Column(
      modifier
        .verticalScroll(rememberScrollState())
        .padding(vertical = 4.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "${speed.toFixed(2)}x",
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
      )

      // Slider and +/- Buttons
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
      ) {
        RepeatingIconButton(
          onClick = { adjustSpeed((speed - 0.05f).coerceAtLeast(0.05f)) },
          enabled = speedControlEnabled,
          tooltipTitle = stringResource(R.string.generic_decrease),
          tooltipDescription = "Tap or hold to slow playback speed by 0.05x",
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.RoundedFilled.Remove, null, modifier = Modifier.size(24.dp))
        }

        Slider(
          value = speed,
          onValueChange = {
            // Snap to nearest 0.05
            val snapped = (it * 20).roundToInt() / 20f
            adjustSpeed(snapped)
          },
          valueRange = 0.1f..4.0f,
          enabled = speedControlEnabled,
          modifier =
            Modifier
              .weight(1f)
              .tvFocusHighlight(MaterialTheme.shapes.small, enabled = speedControlEnabled),
        )

        RepeatingIconButton(
          onClick = { adjustSpeed((speed + 0.05f).coerceAtMost(4.0f)) },
          enabled = speedControlEnabled,
          tooltipTitle = stringResource(R.string.generic_increase),
          tooltipDescription = "Tap or hold to speed up playback by 0.05x",
          modifier = Modifier.size(48.dp),
        ) {
          Icon(Icons.RoundedFilled.Add, null, modifier = Modifier.size(24.dp))
        }
      }

      // Chips and Add/Remove Button
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = MaterialTheme.spacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
      ) {
        val defaultPresets =
          remember {
            listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f)
          }

        LazyRow(
          modifier =
            Modifier
              .weight(1f)
              .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
              .drawWithContent {
                drawContent()
                drawRect(
                  brush = Brush.horizontalGradient(
                    0f to Color.Black,
                    0.88f to Color.Black,
                    1f to Color.Transparent,
                  ),
                  blendMode = BlendMode.DstIn,
                )
              },
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          items(speedPresets, key = { it }) { presetSpeed ->
            val isDefault = defaultPresets.any { kotlin.math.abs(it - presetSpeed) < 0.001f }
            val isSelected = kotlin.math.abs(presetSpeed - speed) < 0.01f

            FilterChip(
              selected = isSelected,
              onClick = {
                if (kotlin.math.abs(presetSpeed - speed) > 0.001f) {
                  onSpeedChange(presetSpeed)
                  actionHaptics.selection(true)
                }
              },
              label = { Text("${presetSpeed.toFixed(2)}") },
              leadingIcon = null,
              enabled = speedControlEnabled,
              shape = speedChipShape,
              border = FilterChipDefaults.filterChipBorder(
                enabled = speedControlEnabled,
                selected = isSelected,
                borderColor = speedRetro?.border ?: speedSig?.border ?: MaterialTheme.colorScheme.outlineVariant,
                selectedBorderColor = speedRetro?.border ?: speedSig?.primary ?: MaterialTheme.colorScheme.primary,
                borderWidth = speedBorderWidth,
                selectedBorderWidth = speedBorderWidth,
              ),
              colors =
                FilterChipDefaults.filterChipColors(
                  containerColor = when {
                    !isDefault -> MaterialTheme.colorScheme.tertiaryContainer
                    speedRetro != null -> speedRetro.surfaceAlt
                    speedSig != null -> speedSig.surfaceAlt
                    else -> playerSheetSelectionColor(false)
                  },
                  labelColor = when {
                    !isDefault -> MaterialTheme.colorScheme.onTertiaryContainer
                    speedRetro != null -> speedRetro.ink
                    speedSig != null -> speedSig.ink
                    else -> MaterialTheme.colorScheme.onSurface
                  },
                  selectedContainerColor = speedRetro?.primary ?: speedSig?.primary ?: MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = speedRetro?.onPrimary ?: speedSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
          }
        }

        // Add / Remove Preset Buttons
        val isCurrentSpeedSaved = speedPresets.any { kotlin.math.abs(it - speed) < 0.001f }

        if (isCurrentSpeedSaved) {
          PlayerSheetAction(
            icon = Icons.RoundedFilled.Remove,
            label = stringResource(R.string.ui_remove),
            onClick = { onRemoveSpeedPreset(speed) },
            enabled = speedControlEnabled,
          )
        } else {
          PlayerSheetAction(
            icon = Icons.RoundedFilled.Add,
            label = stringResource(R.string.ui_add),
            onClick = { onAddSpeedPreset(speed) },
            enabled = speedControlEnabled,
          )
        }
      }

      val audioPreferences = koinInject<AudioPreferences>()
      val pitchCorrection by audioPreferences.audioPitchCorrection.collectAsState()
      SwitchPreference(
        value = pitchCorrection,
        enabled = pitchCorrectionEnabled,
        onValueChange = { newValue ->
          audioPreferences.audioPitchCorrection.set(newValue)
          PlaybackSession.setPropertyBoolean("audio-pitch-correction", newValue)
        },
        title = { Text(stringResource(R.string.pref_audio_pitch_correction_title)) },
        summary = { Text(stringResource(R.string.pref_audio_pitch_correction_summary)) },
        titleStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        summaryStyle = MaterialTheme.typography.bodySmall,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      )
    }
  }
}

fun Float.toFixed(precision: Int = 1): Float {
  val factor = 10.0f.pow(precision)
  return (this * factor).roundToInt() / factor
}
