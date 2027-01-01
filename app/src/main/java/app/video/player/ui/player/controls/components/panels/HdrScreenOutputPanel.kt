/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.HdrScreenMode
import app.video.player.ui.player.PlayerViewModel
import app.video.player.ui.theme.AppShapeScale
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.spacing
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun HdrScreenOutputPanel(
  viewModel: PlayerViewModel,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val mode by viewModel.hdrScreenMode.collectAsState()
  val boostSdrToHdr by viewModel.boostSdrToHdr.collectAsState()
  val pipelineReady by viewModel.isHdrScreenOutputPipelineReady.collectAsState()
  val isLinearHdrAvailable by viewModel.isLinearHdrAvailable.collectAsState()

  DraggablePanel(
    modifier = modifier,
    header = {
      DraggablePanelHeader(
        title = stringResource(app.video.player.R.string.ui_hdr_output),
        onDismissRequest = onDismissRequest,
      )
    },
  ) {
    Column(
      modifier = Modifier.padding(MaterialTheme.spacing.medium),
      verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
    ) {
      if (!pipelineReady) {
        HdrPipelineUnavailableStatus()
      }
      // OFF is the default state controlled by the HDR toggle button, not shown here.
      // Only the four selectable HDR modes are presented in the panel.
      Column(verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing)) {
        HdrScreenMode.selectableModes.forEachIndexed { index, option ->
          HdrModeOption(
            mode = option,
            selected = mode == option,
            enabled = pipelineReady && (option != HdrScreenMode.LINEAR || isLinearHdrAvailable),
            onClick = { viewModel.setHdrScreenMode(option) },
            shape = rememberConnectedShape(index, HdrScreenMode.selectableModes.size, ConnectedLayout.Vertical),
          )
        }
      }
      val boostEnabled = pipelineReady && mode == HdrScreenMode.LINEAR
      val hdrRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .clip(if (hdrRetro != null) RoundedCornerShape(0.dp) else AppShapeScale.largeIncreased)
          .clickable(enabled = boostEnabled) { viewModel.setBoostSdrToHdr(!boostSdrToHdr) },
        shape = if (hdrRetro != null) RoundedCornerShape(0.dp) else AppShapeScale.largeIncreased,
        color = hdrRetro?.surface ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
        border = hdrRetro?.let { BorderStroke(1.5.dp, it.border) },
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(app.video.player.R.string.pref_decoder_boost_sdr_to_hdr_title),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (boostEnabled) 1f else 0.45f),
            )
            Text(
              text = stringResource(app.video.player.R.string.pref_decoder_boost_sdr_to_hdr_summary),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (boostEnabled) 1f else 0.45f),
            )
          }
          Switch(
            checked = boostSdrToHdr,
            onCheckedChange = { viewModel.setBoostSdrToHdr(it) },
            enabled = boostEnabled,
          )
        }
      }
    }
  }
}

@Composable
private fun HdrPipelineUnavailableStatus(modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  val containerColor = colors.errorContainer.copy(alpha = 0.72f)
  val contentColor = colors.onErrorContainer

  val hdrRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = if (hdrRetro != null) RoundedCornerShape(0.dp) else AppShapeScale.largeIncreased,
    color = hdrRetro?.surfaceAlt ?: containerColor,
    contentColor = contentColor,
    border = BorderStroke(if (hdrRetro != null) 1.5.dp else 1.dp, hdrRetro?.border ?: contentColor.copy(alpha = 0.16f)),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(38.dp)
            .clip(if (hdrRetro != null) RoundedCornerShape(0.dp) else CircleShape)
            .background(contentColor.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.HdrOff,
          contentDescription = null,
          modifier = Modifier.size(22.dp),
          tint = contentColor,
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text =
            androidx.compose.ui.res
              .stringResource(app.video.player.R.string.ui_hdr_cannot_be_enabled),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text =
            androidx.compose.ui.res.stringResource(
              app.video.player.R.string.ui_enable_gpu_next_and_vulkan_before_using_hdr_modes,
            ),
          style = MaterialTheme.typography.bodySmall,
          color = contentColor.copy(alpha = 0.78f),
        )
      }
    }
  }
}

@Composable
private fun HdrModeOption(
  mode: HdrScreenMode,
  selected: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  shape: Shape,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val containerColor =
    when {
      selected -> colors.primaryContainer.copy(alpha = 0.78f)
      else -> colors.surfaceContainerHigh.copy(alpha = 0.9f)
    }
  val contentColor =
    when {
      !enabled -> colors.onSurface.copy(alpha = 0.38f)
      selected -> colors.onPrimaryContainer
      else -> colors.onSurface
    }
  val borderColor =
    when {
      selected -> colors.primary.copy(alpha = 0.45f)
      else -> colors.outlineVariant.copy(alpha = 0.28f)
    }

  val modeRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .clickable(enabled = enabled, onClick = onClick),
    shape = shape,
    color = modeRetro?.let { if (selected) it.surfaceAlt else it.surface } ?: containerColor,
    contentColor = contentColor,
    border = BorderStroke(
      if (modeRetro != null) 1.5.dp else 1.dp,
      modeRetro?.let { if (selected) it.primary else it.border } ?: borderColor,
    ),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(42.dp)
            .clip(if (modeRetro != null) RoundedCornerShape(0.dp) else CircleShape)
            .background(
              if (selected) {
                colors.primary.copy(alpha = 0.14f)
              } else {
                colors.surfaceVariant.copy(alpha = 0.86f)
              },
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (mode == HdrScreenMode.OFF) Icons.RoundedFilled.HdrOff else Icons.RoundedFilled.HdrOn,
          contentDescription = null,
          modifier = Modifier.size(24.dp),
          tint =
            if (selected) {
              colors.primary
            } else {
              contentColor.copy(alpha = 0.78f)
            },
        )
      }

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = stringResource(mode.titleRes),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        Text(
          text = stringResource(mode.descriptionRes),
          style = MaterialTheme.typography.bodySmall,
          color = contentColor.copy(alpha = 0.72f),
        )
      }

      RadioButton(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
      )
    }
  }
}
