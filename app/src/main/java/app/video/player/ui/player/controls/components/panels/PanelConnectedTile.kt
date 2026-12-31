/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player.controls.components.panels

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull

/**
 * Consistent connected row for adjustable controls inside draggable player panels.
 * Keep the tonal fill visible even when the control is not selected or is disabled;
 * adjacent rows supply their position so only the group's exposed corners are large.
 */
@Composable
internal fun PanelConnectedTile(
  index: Int,
  itemCount: Int,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val shape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.controlCornerRadius)
    else -> rememberConnectedShape(index, itemCount, ConnectedLayout.Vertical)
  }
  val tileBorder = when {
    retro != null -> BorderStroke(1.dp, retro.border.copy(alpha = 0.45f))
    sig != null && !sig.useDashedBorders -> BorderStroke(1.dp, sig.border.copy(alpha = 0.35f))
    else -> null
  }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = retro?.surfaceAlt ?: sig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
    contentColor = retro?.ink ?: sig?.ink ?: MaterialTheme.colorScheme.onSurface,
    border = tileBorder,
  ) {
    content()
  }
}
