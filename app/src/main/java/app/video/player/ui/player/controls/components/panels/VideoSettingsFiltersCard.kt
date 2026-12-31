/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.panels

import app.video.player.ui.player.PlaybackSession

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.R
import app.video.player.preferences.DecoderPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.preferences.preference.deleteAndGet
import app.video.player.presentation.components.ExpandableCard
import app.video.player.presentation.components.SliderItem
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.VideoFilters
import app.video.player.ui.player.controls.CARDS_MAX_WIDTH
import app.video.player.ui.player.controls.panelCardsColors
import app.video.player.ui.theme.spacing
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.utils.currentMpvConfigOverrideOptions
import me.zhanghai.compose.preference.FooterPreference
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.koin.compose.koinInject

@Composable
fun VideoSettingsFiltersCard(
  modifier: Modifier = Modifier,
  shape: Shape = MaterialTheme.shapes.large,
) {
  val decoderPreferences = koinInject<DecoderPreferences>()
  val configOwnedOptions = currentMpvConfigOverrideOptions()
  val hasOwnedFilter = VideoFilters.entries.any { it.mpvProperty in configOwnedOptions }
  var isExpanded by remember { mutableStateOf(true) }

  ExpandableCard(
    isExpanded = isExpanded,
    onExpand = { isExpanded = !isExpanded },
    title = {
      Row(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium),
      ) {
        Icon(Icons.RoundedFilled.Tune, null)
        Text(stringResource(R.string.player_sheets_filters_title))
      }
    },
    colors = panelCardsColors(),
    modifier = modifier.widthIn(max = CARDS_MAX_WIDTH),
    shape = shape,
  ) {
    ProvidePreferenceLocals {
      Column(verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing)) {
        val fStyle = rememberSurfaceInterfaceStyle()
        val fRetro = fStyle.retroPaletteOrNull()
        val fSig = fStyle.signaturePaletteOrNull()
        val resetShape = when {
          fRetro != null -> RoundedCornerShape(0.dp)
          fSig != null -> RoundedCornerShape(fSig.controlCornerRadius)
          else -> CircleShape
        }
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Adjustments",
            style = MaterialTheme.typography.labelMedium,
            color = fRetro?.muted ?: fSig?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedButton(
            enabled = !hasOwnedFilter,
            shape = resetShape,
            border = BorderStroke(
              if (fRetro != null) 1.5.dp else 1.dp,
              fRetro?.border ?: fSig?.border ?: MaterialTheme.colorScheme.outlineVariant,
            ),
            colors = ButtonDefaults.outlinedButtonColors(
              contentColor = fRetro?.ink ?: fSig?.ink ?: MaterialTheme.colorScheme.onSurface,
            ),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            onClick = {
              VideoFilters.entries.forEach {
                PlaybackSession.setPropertyInt(it.mpvProperty, it.preference(decoderPreferences).deleteAndGet())
              }
            },
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.RoundedFilled.Refresh, null, modifier = Modifier.size(16.dp))
              Text(text = stringResource(id = R.string.generic_reset), style = MaterialTheme.typography.labelMedium)
            }
          }
        }

        VideoFilters.entries.forEachIndexed { index, filter ->
          val value by filter.preference(decoderPreferences).collectAsState()
          PanelConnectedTile(index = index, itemCount = VideoFilters.entries.size) {
            SliderItem(
              label = stringResource(filter.titleRes),
              value = value,
              valueText = value.toString(),
              onChange = {
                filter.preference(decoderPreferences).set(it)
                PlaybackSession.setPropertyInt(filter.mpvProperty, it)
              },
              max = filter.max,
              min = filter.min,
              enabled = filter.mpvProperty !in configOwnedOptions,
            )
          }
        }

        if (!decoderPreferences.gpuNext.get()) {
          val bannerShape = when {
            fRetro != null -> RoundedCornerShape(0.dp)
            fSig != null -> RoundedCornerShape(fSig.controlCornerRadius)
            else -> RoundedCornerShape(10.dp)
          }
          val accent = fRetro?.primary ?: fSig?.primary ?: MaterialTheme.colorScheme.primary
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .clip(bannerShape)
                .background(accent.copy(alpha = 0.08f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .width(3.dp)
                  .height(22.dp)
                  .background(accent),
            )
            Icon(
              Icons.RoundedFilled.Info,
              contentDescription = null,
              tint = accent,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = stringResource(id = R.string.player_sheets_filters_warning),
              style = MaterialTheme.typography.bodySmall,
              color = fRetro?.muted ?: fSig?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}
