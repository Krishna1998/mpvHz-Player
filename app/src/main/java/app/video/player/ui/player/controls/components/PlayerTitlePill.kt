/* SPDX-License-Identifier: AGPL-3.0-or-later */

package app.video.player.ui.player.controls.components

import app.video.player.ui.components.AppTooltipIconButton

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import app.video.player.R
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.player.controls.LocalPlayerButtonsClickEvent
import app.video.player.ui.player.controls.playerTitleHeight
import app.video.player.ui.player.controls.playerTitleMarquee
import app.video.player.ui.theme.SignatureTypographyStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke

@Composable
internal fun PlayerTitlePill(
  title: String?,
  playlistInfo: String?,
  onOpenInfo: () -> Unit,
  onOpenPlaylist: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val height = playerTitleHeight(48.dp, MaterialTheme.typography.titleMedium.lineHeight)
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = interfaceStyle.retroPaletteOrNull()
  val sigPalette = interfaceStyle.signaturePaletteOrNull()
  val borderScale = rememberSurfaceBorderScale()
  val pillShape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    sigPalette != null -> RoundedCornerShape(sigPalette.controlCornerRadius)
    else -> CircleShape
  }
  val containerColor = when {
    retroPalette != null -> retroPalette.surfaceAlt.copy(alpha = 0.94f)
    sigPalette != null -> sigPalette.surfaceAlt.copy(alpha = 0.94f)
    else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = LocalPlayerButtonsOpacity.current.coerceIn(0.25f, 0.92f))
  }
  val foreground = when {
    retroPalette != null -> retroPalette.ink
    sigPalette != null -> sigPalette.ink
    else -> playerButtonContentColor()
  }
  val pillBorder = when {
    retroPalette != null -> BorderStroke(2.5.dp, retroPalette.border)
    sigPalette != null -> sigPalette.toBorderStroke(borderScale)
    else -> null
  }
  val fontFamily = when {
    retroPalette != null -> FontFamily.Monospace
    sigPalette?.typographyStyle == SignatureTypographyStyle.Mono -> FontFamily.Monospace
    sigPalette?.typographyStyle == SignatureTypographyStyle.Serif -> FontFamily.Serif
    else -> null
  }
  val clickEvent = LocalPlayerButtonsClickEvent.current
  androidx.compose.material3.Surface(
    shape = pillShape,
    color = containerColor,
    border = pillBorder,
    modifier = modifier
      .then(
        when {
          retroPalette != null -> Modifier.retroHardShadow(interfaceStyle, offset = 2.5.dp)
          sigPalette?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(interfaceStyle, offset = 2.5.dp, cornerRadius = sigPalette.controlCornerRadius)
          else -> Modifier
        },
      )
      .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = sigPalette?.controlCornerRadius ?: 0.dp)),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      AppTooltipIconButton(
        tooltipTitle = stringResource(R.string.ui_media_info),
        tooltipDescription = "View detailed codec and stream metadata",
        onClick = { clickEvent(); onOpenInfo() },
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Info,
          contentDescription = stringResource(R.string.ui_media_info),
          tint = foreground,
          modifier = Modifier.size(20.dp),
        )
      }
      if (!title.isNullOrBlank()) {
        Row(
          modifier = Modifier.weight(1f, fill = false)
            .heightIn(min = height)
            .then(
              if (onOpenPlaylist != null) {
                Modifier.clip(pillShape).clickable(role = Role.Button) {
                  clickEvent()
                  onOpenPlaylist()
                }
              } else Modifier,
            )
            .padding(end = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium.let { if (fontFamily != null) it.copy(fontFamily = fontFamily) else it },
            color = foreground,
            modifier = Modifier.weight(1f, fill = false).playerTitleMarquee(),
          )
          if (playlistInfo != null) {
            Text(
              text = " \u2022 $playlistInfo",
              maxLines = 1,
              style = MaterialTheme.typography.bodyMedium.let { if (fontFamily != null) it.copy(fontFamily = fontFamily) else it },
              color = foreground.copy(alpha = 0.78f),
            )
          }
        }
      }
    }
  }
}
