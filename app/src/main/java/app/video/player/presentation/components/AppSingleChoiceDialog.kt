/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.player.controls.components.rememberTvInitialFocusRequester
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.player.controls.components.tvInitialFocus
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull

/** The app-wide immediate-selection picker, including preference-backed settings. */
@Composable
fun <T> AppSingleChoiceDialog(
  value: T,
  values: List<T>,
  onValueChange: (T) -> Unit,
  onDismissRequest: () -> Unit,
  title: @Composable () -> Unit,
  valueToText: @Composable (T) -> AnnotatedString = { AnnotatedString(it.toString()) },
  trailingContent: (@Composable (T) -> Unit)? = null,
) {
  val selectedIndex = values.indexOf(value).coerceAtLeast(0)
  val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
  val initialFocus = rememberTvInitialFocusRequester(requestKey = selectedIndex)
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  AppAlertDialog(
    onDismissRequest = onDismissRequest,
    title = title,
    confirmButton = {
      AppDialogTextButton(onClick = onDismissRequest) {
        Text(stringResource(R.string.generic_cancel))
      }
    },
    text = {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
      ) {
        itemsIndexed(values) { index, itemValue ->
          val selected = itemValue == value
          val shape = when {
            retro != null -> RoundedCornerShape(0.dp)
            sig != null -> RoundedCornerShape(sig.controlCornerRadius)
            else -> rememberConnectedShape(index, values.size, ConnectedLayout.Vertical)
          }
          val rowBg = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainerLow
          }
          val rowFg = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          }
          val rowBorder = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
          } else {
            null
          }
          Surface(
            shape = shape,
            color = rowBg,
            contentColor = rowFg,
            border = rowBorder,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(if (index == selectedIndex) Modifier.tvInitialFocus(initialFocus) else Modifier)
                .tvFocusHighlight(shape, clipToShape = false)
                .selectable(selected = selected, role = Role.RadioButton, onClick = {
                  onDismissRequest()
                  onValueChange(itemValue)
                })
                .padding(horizontal = 14.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              RadioButton(selected = selected, onClick = null)
              Text(text = valueToText(itemValue), modifier = Modifier.weight(1f))
              trailingContent?.invoke(itemValue)
            }
          }
        }
      }
    },
  )
}
