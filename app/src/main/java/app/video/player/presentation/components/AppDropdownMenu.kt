/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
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
  val borderScale = rememberSurfaceBorderScale()
  val menuRetro = menuStyle.retroPaletteOrNull()
  val menuSig = menuStyle.signaturePaletteOrNull()
  val resolvedShape = when {
    menuRetro != null -> RoundedCornerShape(0.dp)
    menuSig != null -> RoundedCornerShape(menuSig.cardCornerRadius)
    else -> shape
  }
  val resolvedColor = menuRetro?.surface ?: menuSig?.surface ?: containerColor
  val resolvedBorder = when {
    menuRetro != null -> BorderStroke(2.dp, menuRetro.border)
    menuSig != null && menuSig.useDashedBorders -> null
    menuSig != null -> menuSig.toBorderStroke(borderScale)
    else -> border
  }
  val dashedMenuSig =
    menuSig?.takeIf {
      it.useDashedBorders && (!it.borderRespectsScale || borderScale > 0f)
    }
  androidx.compose.material3.DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    modifier =
      modifier
        .widthIn(min = 200.dp, max = 320.dp)
        .softClayHighlight(menuStyle, cornerRadius = menuSig?.cardCornerRadius ?: 24.dp)
        .then(
          if (dashedMenuSig != null) {
            Modifier.voidDashedBorder(
              enabled = true,
              color = dashedMenuSig.border.copy(
                alpha = (dashedMenuSig.border.alpha * if (dashedMenuSig.borderRespectsScale) borderScale else 1f).coerceIn(0f, 1f),
              ),
              cornerRadius = dashedMenuSig.cardCornerRadius,
              strokeWidth = dashedMenuSig.borderWidth,
            )
          } else {
            Modifier
          },
        ),
    offset = offset,
    scrollState = scrollState,
    properties = properties,
    shape = resolvedShape,
    containerColor = resolvedColor,
    tonalElevation = if (menuRetro != null || menuSig != null) 0.dp else tonalElevation,
    shadowElevation = if (menuRetro != null || menuSig != null) 0.dp else shadowElevation,
    border = resolvedBorder,
    content = content,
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
  val itemStyle = rememberSurfaceInterfaceStyle()
  val itemRetro = itemStyle.retroPaletteOrNull()
  val itemSig = itemStyle.signaturePaletteOrNull()
  val rowShape = when {
    itemRetro != null -> RoundedCornerShape(0.dp)
    itemSig != null -> RoundedCornerShape(itemSig.controlCornerRadius)
    index != null && itemCount != null && itemCount > 0 && index in 0 until itemCount ->
      rememberConnectedShape(index, itemCount, ConnectedLayout.Vertical, tokens = AppConnectedControlShapeTokens)
    else -> RoundedCornerShape(6.dp)
  }
  val rowColor = when {
    itemRetro != null && selected -> itemRetro.primary
    itemRetro != null -> itemRetro.surfaceAlt
    itemSig != null && selected -> itemSig.primary.copy(alpha = if (itemSig.isDark) 0.24f else 0.18f)
    itemSig != null -> itemSig.surfaceAlt
    selected -> MaterialTheme.colorScheme.primaryContainer
    else -> MaterialTheme.colorScheme.surfaceContainerHighest
  }
  val contentColor = when {
    itemRetro != null && selected -> itemRetro.onPrimary
    itemRetro != null -> itemRetro.ink
    itemSig != null -> itemSig.ink
    selected -> MaterialTheme.colorScheme.onPrimaryContainer
    else -> MaterialTheme.colorScheme.onSurface
  }
  val iconTintColor = when {
    itemSig != null && selected -> itemSig.primary
    else -> contentColor
  }

  DropdownMenuItem(
    text = text,
    onClick = onClick,
    modifier =
      modifier
        .padding(horizontal = 6.dp, vertical = 2.dp)
        .clip(rowShape)
        .background(rowColor)
        .softClayHighlight(itemStyle, cornerRadius = itemSig?.controlCornerRadius ?: 6.dp)
        .then(
          when {
            itemRetro != null && selected -> Modifier.border(1.5.dp, itemRetro.border, rowShape)
            itemSig != null && itemSig.useDashedBorders && selected ->
              Modifier.voidDashedBorder(
                enabled = true,
                color = itemSig.primary,
                cornerRadius = itemSig.controlCornerRadius,
                strokeWidth = 1.dp,
              )
            itemSig != null && selected ->
              Modifier.border(
                1.dp,
                itemSig.primary.copy(alpha = if (itemSig.isDark) 0.55f else 0.72f),
                rowShape,
              )
            else -> Modifier
          },
        ),
    enabled = enabled,
    leadingIcon = leadingIcon,
    trailingIcon = trailingIcon,
    contentPadding = PaddingValues(horizontal = 14.dp),
    colors = MenuDefaults.itemColors(
      textColor = contentColor,
      leadingIconColor = iconTintColor,
      trailingIconColor = iconTintColor,
    ),
  )
}
