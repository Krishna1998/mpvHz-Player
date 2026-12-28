/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.ui.preferences

import androidx.annotation.StringRes

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.tv.TvReorderButtons
import app.video.player.ui.tv.isTelevision
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem

internal data class ReorderableTabItem(
  val id: String,
  val title: String,
  val summary: String,
  val enabled: Boolean,
  val required: Boolean = false,
  @StringRes val titleRes: Int? = null,
)

/** REX-style animated drag-and-drop with the app's normal connected preference surfaces. */
@Composable
internal fun ReorderableTabPreferences(
  tabs: List<ReorderableTabItem>,
  onEnabledChange: (String, Boolean) -> Unit,
  onMove: (String, Int) -> Unit,
) {
  val isTelevision = isTelevision()
  ReorderableColumn(
    list = tabs,
    onSettle = { from, to ->
      tabs.getOrNull(from)?.let { item ->
        if (!item.required && from != to) onMove(item.id, to)
      }
    },
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) { index, tab, isDragging ->
    val elevation by animateDpAsState(
      targetValue = if (isDragging) 8.dp else 0.dp,
      label = "reorderElevation",
    )
    val isRetro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro
    val tileShape = if (isRetro) {
      RoundedCornerShape(0.dp)
    } else if (isDragging) {
      RoundedCornerShape(AppConnectedShapeTokens.outerCorner)
    } else {
      rememberConnectedShape(
        index = index,
        itemCount = tabs.size,
        layout = ConnectedLayout.Vertical,
      )
    }
    key(tab.id) {
      ReorderableItem {
        ExpressivePreferenceTile(
          index = index,
          itemCount = tabs.size,
          shape = tileShape,
          modifier = Modifier
            .then(tab.titleRes?.let { Modifier.settingsSearchTarget(it) } ?: Modifier)
            .graphicsLayer {
              shadowElevation = elevation.toPx()
              shape = tileShape
              clip = isDragging
              alpha = if (isDragging) 0.95f else 1f
              scaleX = if (isDragging) 1.02f else 1f
              scaleY = if (isDragging) 1.02f else 1f
            },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
              .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            if (isTelevision && !tab.required) {
              // A remote cannot drag: explicit steps, and the moved row keeps focus.
              TvReorderButtons(
                canMoveUp = index > 0,
                canMoveDown = index < tabs.lastIndex,
                onMoveUp = { onMove(tab.id, index - 1) },
                onMoveDown = { onMove(tab.id, index + 1) },
              )
            } else {
              Icon(
                imageVector = Icons.RoundedFilled.DragHandle,
                contentDescription = if (tab.required) "Fixed tab" else "Drag to reorder ${tab.title}",
                modifier = Modifier.size(32.dp).then(if (tab.required) Modifier else Modifier.draggableHandle()),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(tab.title, style = MaterialTheme.typography.bodyLarge)
              if (tab.summary.isNotBlank()) {
                Text(tab.summary, style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
            IconSwitch(
              checked = tab.enabled,
              onCheckedChange = if (tab.required) null else { value -> onEnabledChange(tab.id, value) },
            )
          }
        }
      }
    }
  }
}
