/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.presentation.components

import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.unit.dp
import app.video.player.ui.components.AppActionTooltipBox
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RepeatingIconButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  tooltipTitle: String? = null,
  tooltipDescription: String? = null,
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  maxDelayMillis: Long = 300,
  minDelayMillis: Long = 20,
  delayDecayFactor: Float = .25f,
  content: @Composable () -> Unit,
) {
  val currentClickListener by rememberUpdatedState(onClick)
  var pressed by remember { mutableStateOf(false) }

  val btnStyle = rememberSurfaceInterfaceStyle()
  val btnRetro = btnStyle.retroPaletteOrNull()
  val btnSig = btnStyle.signaturePaletteOrNull()
  val btnBorderScale = rememberSurfaceBorderScale()
  val btnShape = when {
    btnRetro != null -> RoundedCornerShape(0.dp)
    btnSig != null -> RoundedCornerShape(btnSig.controlCornerRadius)
    else -> CircleShape
  }
  val btnBorder = when {
    btnRetro != null -> BorderStroke(1.5.dp, btnRetro.border)
    btnSig != null && !btnSig.useDashedBorders -> btnSig.toBorderStroke(btnBorderScale)
    else -> null
  }
  val dashedSig = btnSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || btnBorderScale > 0f) }

  AppActionTooltipBox(
    title = tooltipTitle.orEmpty(),
    description = tooltipDescription,
    enabled = !tooltipTitle.isNullOrBlank(),
  ) {
    FilledTonalIconButton(
      modifier =
        modifier
          .tvFocusHighlight(btnShape, enabled = enabled, focusedScale = 1.06f)
          .softClayHighlight(btnStyle, cornerRadius = btnSig?.controlCornerRadius ?: 24.dp)
          .then(
            if (dashedSig != null) {
              Modifier.voidDashedBorder(
                enabled = true,
                color = dashedSig.border.copy(alpha = (dashedSig.border.alpha * if (dashedSig.borderRespectsScale) btnBorderScale else 1f).coerceIn(0f, 1f)),
                cornerRadius = dashedSig.controlCornerRadius,
                strokeWidth = dashedSig.borderWidth,
              )
            } else {
              Modifier
            },
          )
          .then(if (btnBorder != null) Modifier.border(btnBorder, btnShape) else Modifier)
          .pointerInteropFilter {
            pressed =
              when (it.action) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> true
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> false
                else -> pressed
              }

            true
          },
      onClick = { currentClickListener() },
      enabled = enabled,
      shape = btnShape,
      colors =
        when {
          btnRetro != null ->
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = btnRetro.surfaceAlt,
              contentColor = btnRetro.ink,
            )
          btnSig != null ->
            IconButtonDefaults.filledTonalIconButtonColors(
              containerColor = btnSig.surfaceAlt,
              contentColor = btnSig.ink,
            )
          else -> IconButtonDefaults.filledTonalIconButtonColors()
        },
      interactionSource = interactionSource,
      content = content,
    )
  }

  LaunchedEffect(pressed, enabled) {
    var currentDelayMillis = maxDelayMillis

    while (enabled && pressed) {
      currentClickListener()
      delay(currentDelayMillis)
      currentDelayMillis =
        (currentDelayMillis - (currentDelayMillis * delayDecayFactor))
          .toLong()
          .coerceAtLeast(minDelayMillis)
    }
  }
}
