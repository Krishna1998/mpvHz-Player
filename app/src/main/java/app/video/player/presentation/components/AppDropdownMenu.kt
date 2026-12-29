/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.draw.clip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.video.player.ui.theme.AppConnectedControlShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import androidx.compose.ui.window.PopupProperties

@Composable
fun AppDropdownMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  offset: DpOffset = DpOffset(0.dp, 0.dp),
  scrollState: ScrollState = rememberScrollState(),
  properties: PopupProperties = PopupProperties(focusable = true),
  shape: Shape = RoundedCornerShape(24.dp),
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
  tonalElevation: Dp = MenuDefaults.TonalElevation,
  shadowElevation: Dp = MenuDefaults.ShadowElevation,
  border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
  content: @Composable ColumnScope.() -> Unit,
) {
  val menuStyle = rememberSurfaceInterfaceStyle()
  val menuRetro = menuStyle.retroPaletteOrNull()
  val menuSig = menuStyle.signaturePaletteOrNull()
  val resolvedShape = when {
    menuRetro != null -> RoundedCornerShape(0.dp)
    menuSig != null -> RoundedCornerShape(menuSig.cardCornerRadius)
    else -> shape
  }
  val resolvedColor = menuRetro?.surface ?: menuSig?.surface ?: containerColor
  val resolvedBorder = menuRetro?.let { BorderStroke(2.dp, it.border) } ?: menuSig?.toBorderStroke(1f) ?: border
  androidx.compose.material3.DropdownMenu(
    expanded = expanded, onDismissRequest = onDismissRequest,
    modifier = modifier.widthIn(min = 200.dp, max = 320.dp),
    offset = offset, scrollState = scrollState, properties = properties, shape = resolvedShape,
    containerColor = resolvedColor, tonalElevation = if (menuRetro != null || menuSig != null) 0.dp else tonalElevation,
    shadowElevation = if (menuRetro != null || menuSig != null) 0.dp else shadowElevation,
    border = resolvedBorder, content = content,
  )
}

/**
 * Shared expressive menu option. Tonal rows are inset from the outer rounded
 * popup so actions have their own visible but unclipped interaction surfaces.
 */
@Composable
fun AppDropdownMenuItem(
  text: @Composable () -> Unit,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  selected: Boolean = false,
  index: Int? = null,
  itemCount: Int? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
) {
  // A popup has one rounded outer shell. Its inner rows use small shared corners;
  // when the item positions are known the exposed group corners stay expressive.
  val itemRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val rowShape = when {
    itemRetro != null -> RoundedCornerShape(0.dp)
    index != null && itemCount != null && itemCount > 0 && index in 0 until itemCount ->
      rememberConnectedShape(index, itemCount, ConnectedLayout.Vertical, tokens = AppConnectedControlShapeTokens)
    else -> RoundedCornerShape(6.dp)
  }
  val rowColor = when {
    itemRetro != null && selected -> itemRetro.primary.copy(alpha = 0.22f)
    itemRetro != null -> itemRetro.surfaceAlt
    selected -> MaterialTheme.colorScheme.secondaryContainer
    else -> MaterialTheme.colorScheme.surfaceContainerHighest
  }
  val contentColor = when {
    itemRetro != null -> itemRetro.ink
    selected -> MaterialTheme.colorScheme.onSecondaryContainer
    else -> MaterialTheme.colorScheme.onSurface
  }

  DropdownMenuItem(
    text = text,
    onClick = onClick,
    modifier =
      modifier
        .padding(horizontal = 6.dp, vertical = 2.dp)
        .clip(rowShape)
        .background(rowColor),
    enabled = enabled,
    leadingIcon = leadingIcon,
    trailingIcon = trailingIcon,
    contentPadding = PaddingValues(horizontal = 14.dp),
    colors = MenuDefaults.itemColors(
      textColor = contentColor,
      leadingIconColor = contentColor,
      trailingIconColor = contentColor,
    ),
  )
}
