/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.panels

import app.video.player.ui.components.AppActionTooltipBox

import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.OutlinedButton

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.preferences.SubtitlesPreferences
import app.video.player.presentation.components.OutlinedNumericChooser
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.spacing
import app.video.player.ui.theme.AppConnectedControlShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.utils.currentMpvConfigOverrideOptions
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Composable
fun SubtitleDelayPanel(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val preferences = koinInject<SubtitlesPreferences>()
  val configOwnedOptions = currentMpvConfigOverrideOptions()
  val delayEnabled = SUB_DELAY_PROPERTY !in configOwnedOptions
  val secondaryDelayEnabled = SECONDARY_SUB_DELAY_PROPERTY !in configOwnedOptions
  val speedEnabled = "sub-speed" !in configOwnedOptions

  /**
   * mpv keeps `sub-delay` and `secondary-sub-delay` as two independent properties, but
   * setupSubtitlesOptions initialises both from the same default. Writing only `sub-delay`
   * left the secondary track stuck on the startup value, so a secondary subtitle could never
   * be synced at all. Keep the two in lockstep, each one only while HorizonPlayer still owns it.
   */
  fun setSubtitleDelay(
    seconds: Float,
  ) {
    if (delayEnabled) PlaybackSession.setPropertyDouble(SUB_DELAY_PROPERTY, seconds.toDouble())
    if (secondaryDelayEnabled) PlaybackSession.setPropertyDouble(SECONDARY_SUB_DELAY_PROPERTY, seconds.toDouble())
  }

  DraggablePanel(
    modifier = modifier,
    header = {
      DraggablePanelHeader(
        title = stringResource(R.string.player_sheets_sub_delay_card_title),
        onDismissRequest = onDismissRequest,
      )
    },
  ) {
    val delay by PlaybackSession.propDouble[SUB_DELAY_PROPERTY].collectAsState()
    val delayFloat by remember { derivedStateOf { (delay ?: 0.0).toFloat() } }
    val speed by PlaybackSession.propDouble["sub-speed"].collectAsState()
    val speedFloat by remember { derivedStateOf { (speed ?: 1.0).toFloat() } }

    // We unwrap the card content here because DraggablePanel already provides the card
    SubtitleDelayCardContent(
      delay = delayFloat,
      onDelayChange = ::setSubtitleDelay,
      speed = speedFloat,
      onSpeedChange = { PlaybackSession.setPropertyDouble("sub-speed", it.toDouble()) },
      onApply = {
        if (delayEnabled) preferences.defaultSubDelay.set((delayFloat * 1000).roundToInt())
        val currentSpeed = speed ?: 1.0
        if (speedEnabled && currentSpeed in 0.1..10.0) preferences.defaultSubSpeed.set(currentSpeed.toFloat())
      },
      onReset = {
        setSubtitleDelay(preferences.defaultSubDelay.get() / 1000f)
        if (speedEnabled) PlaybackSession.setPropertyDouble("sub-speed", preferences.defaultSubSpeed.get().toDouble())
      },
      delayEnabled = delayEnabled,
      speedEnabled = speedEnabled,
    )
  }
}

private const val SUB_DELAY_PROPERTY = "sub-delay"
private const val SECONDARY_SUB_DELAY_PROPERTY = "secondary-sub-delay"

// Extracted content to avoid nested cards since DraggablePanel has a Card
@Composable
private fun SubtitleDelayCardContent(
  delay: Float,
  onDelayChange: (Float) -> Unit,
  speed: Float,
  onSpeedChange: (Float) -> Unit,
  onApply: () -> Unit,
  onReset: () -> Unit,
  delayEnabled: Boolean,
  speedEnabled: Boolean,
) {
  DelayCardContent(
    delay = delay,
    onDelayChange = onDelayChange,
    onApply = onApply,
    onReset = onReset,
    delayType = DelayType.Subtitle,
    delayControlEnabled = delayEnabled,
    actionsEnabled = delayEnabled || speedEnabled,
    extraSettings = {
      OutlinedNumericChooser(
        label = { Text(stringResource(R.string.player_sheets_sub_delay_card_speed)) },
        value = speed,
        onChange = onSpeedChange,
        max = 10f,
        step = 0.01f,
        min = 0.1f,
        increaseIcon = Icons.RoundedFilled.Add,
        decreaseIcon = Icons.RoundedFilled.Remove,
        valueFormatter = { "%.2f".format(it) },
        enabled = speedEnabled,
      )
    },
  )
}

@Suppress("LambdaParameterInRestartableEffect")
@Composable
fun DelayCardContent( // Renamed from DelayCard and removed the Card wrapper
  delay: Float,
  onDelayChange: (Float) -> Unit,
  onApply: () -> Unit,
  onReset: () -> Unit,
  delayType: DelayType,
  delayControlEnabled: Boolean = true,
  actionsEnabled: Boolean = true,
  extraSettings: @Composable ColumnScope.() -> Unit = {},
) {
  // Note: verticalScroll is now handled by DraggablePanel
  val delayStyle = rememberSurfaceInterfaceStyle()
  val delayRetro = delayStyle.retroPaletteOrNull()
  val delaySig = delayStyle.signaturePaletteOrNull()
  val delayActionBorder = when {
    delayRetro != null -> BorderStroke(1.5.dp, delayRetro.border)
    delaySig != null -> BorderStroke(delaySig.borderWidth, delaySig.border)
    else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
  }
  val delayLeftShape = when {
    delayRetro != null -> RoundedCornerShape(0.dp)
    delaySig != null -> RoundedCornerShape(delaySig.controlCornerRadius)
    else -> rememberConnectedShape(0, 2, ConnectedLayout.Horizontal, tokens = AppConnectedControlShapeTokens)
  }
  val delayRightShape = when {
    delayRetro != null -> RoundedCornerShape(0.dp)
    delaySig != null -> RoundedCornerShape(delaySig.controlCornerRadius)
    else -> rememberConnectedShape(1, 2, ConnectedLayout.Horizontal, tokens = AppConnectedControlShapeTokens)
  }
  Column(
    Modifier.padding(MaterialTheme.spacing.medium),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    OutlinedNumericChooser(
      label = { Text(stringResource(R.string.player_sheets_sub_delay_card_delay)) },
      value = delay,
      onChange = onDelayChange,
      step = 0.1f,
      min = Float.NEGATIVE_INFINITY,
      max = Float.POSITIVE_INFINITY,
      suffix = {
        Text(
          androidx.compose.ui.res
            .stringResource(app.video.player.R.string.ui_s),
        )
      },
      increaseIcon = Icons.RoundedFilled.Add,
      decreaseIcon = Icons.RoundedFilled.Remove,
      valueFormatter = { "%.1f".format(it) },
      enabled = delayControlEnabled,
    )
    Column(
      modifier = Modifier.animateContentSize(),
    ) { extraSettings() }
    // true (heard -> spotted), false (spotted -> heard)
    var isDirectionPositive by remember { mutableStateOf<Boolean?>(null) }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppConnectedControlShapeTokens.spacing),
    ) {
      var timerStart by remember { mutableStateOf<Long?>(null) }
      var finalDelay by remember { mutableStateOf(delay) }
      LaunchedEffect(isDirectionPositive) {
        if (isDirectionPositive == null) {
          onDelayChange(finalDelay)
          return@LaunchedEffect
        }
        finalDelay = delay
        val startTime = System.currentTimeMillis()
        timerStart = startTime
        val startingDelay: Float = finalDelay
        while (isDirectionPositive != null && timerStart != null) {
          val elapsed = System.currentTimeMillis() - startTime
          val direction = isDirectionPositive ?: break
          finalDelay = startingDelay + (if (direction) elapsed / 1000f else -elapsed / 1000f)
          // Arbitrary delay of 20ms
          delay(20)
        }
      }
      OutlinedButton(
        onClick = {
          isDirectionPositive = if (isDirectionPositive == null) delayType == DelayType.Audio else null
        },
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = delayLeftShape,
        border = delayActionBorder,
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = if (isDirectionPositive == (delayType == DelayType.Audio)) {
            (delayRetro?.primary ?: delaySig?.primary ?: MaterialTheme.colorScheme.primaryContainer).copy(alpha = 0.22f)
          } else {
            delayRetro?.surfaceAlt ?: delaySig?.surfaceAlt ?: androidx.compose.ui.graphics.Color.Transparent
          },
          contentColor = delayRetro?.ink ?: delaySig?.ink ?: MaterialTheme.colorScheme.onSurface,
        ),
        enabled = delayControlEnabled && isDirectionPositive != (delayType == DelayType.Audio),
      ) {
        Text(
          stringResource(
            if (delayType == DelayType.Audio) {
              R.string.player_sheets_sub_delay_audio_sound_heard
            } else {
              R.string.player_sheets_sub_delay_subtitle_voice_heard
            },
          ),
        )
      }
      OutlinedButton(
        onClick = {
          isDirectionPositive = if (isDirectionPositive == null) delayType != DelayType.Audio else null
        },
        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
        shape = delayRightShape,
        border = delayActionBorder,
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = if (isDirectionPositive == (delayType != DelayType.Audio)) {
            (delayRetro?.primary ?: delaySig?.primary ?: MaterialTheme.colorScheme.primaryContainer).copy(alpha = 0.22f)
          } else {
            delayRetro?.surfaceAlt ?: delaySig?.surfaceAlt ?: androidx.compose.ui.graphics.Color.Transparent
          },
          contentColor = delayRetro?.ink ?: delaySig?.ink ?: MaterialTheme.colorScheme.onSurface,
        ),
        enabled = delayControlEnabled && isDirectionPositive != (delayType == DelayType.Subtitle),
      ) {
        Text(
          stringResource(
            if (delayType == DelayType.Audio) {
              R.string.player_sheets_sub_delay_sound_sound_spotted
            } else {
              R.string.player_sheets_sub_delay_subtitle_text_seen
            },
          ),
        )
      }
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Button(
        onClick = onApply,
        modifier = Modifier.weight(1f).heightIn(min = 46.dp),
        shape = delayLeftShape,
        border = delayRetro?.let { BorderStroke(1.5.dp, it.border) },
        colors = ButtonDefaults.buttonColors(
          containerColor = delayRetro?.primary ?: delaySig?.primary ?: MaterialTheme.colorScheme.primary,
          contentColor = delayRetro?.onPrimary ?: delaySig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
        ),
        enabled = actionsEnabled && isDirectionPositive == null,
      ) {
        Text(stringResource(R.string.player_sheets_delay_set_as_default))
      }
      AppActionTooltipBox(
        title = stringResource(R.string.generic_reset),
        description = "Reset delay back to 0.0 s",
      ) {
        FilledIconButton(
          onClick = onReset,
          modifier =
            Modifier
              .size(46.dp)
              .then(
                if (delayRetro != null) Modifier.border(BorderStroke(1.5.dp, delayRetro.border), delayRightShape)
                else if (delaySig != null) Modifier.border(BorderStroke(delaySig.borderWidth, delaySig.border), delayRightShape)
                else Modifier,
              ),
          shape = delayRightShape,
          colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = delayRetro?.surfaceAlt ?: delaySig?.surfaceAlt ?: MaterialTheme.colorScheme.secondaryContainer,
            contentColor = delayRetro?.ink ?: delaySig?.ink ?: MaterialTheme.colorScheme.onSecondaryContainer,
          ),
          enabled = actionsEnabled && isDirectionPositive == null,
        ) {
          Icon(Icons.RoundedFilled.Refresh, contentDescription = stringResource(R.string.generic_reset))
        }
      }
    }
  }
}

enum class DelayType {
  Audio,
  Subtitle,
}
