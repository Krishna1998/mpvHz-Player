/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.domain.download.MediaUrlClassifier
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.AppTextField
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.UnifiedMediaCardPalette
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroKeycapPress
import app.video.player.ui.theme.retroPaletteOrNull

internal data class BrowserLongPressTarget(
  val url: String,
  val isImage: Boolean,
  val linkTitle: String = "",
)

@Composable
internal fun BrowserTabSwitcherDialog(
  tabs: List<BrowserTabState>,
  activeTabId: String,
  surfaceStyle: SurfaceInterfaceStyle,
  isDark: Boolean,
  cardPalette: UnifiedMediaCardPalette,
  onSelectTab: (String) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewTab: (incognito: Boolean) -> Unit,
  onCloseAll: (incognitoOnly: Boolean) -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val isMinimalOutline = surfaceStyle == SurfaceInterfaceStyle.MinimalOutline
  val cardShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  val bg = retro?.background ?: MaterialTheme.colorScheme.background
  val ink = retro?.ink ?: MaterialTheme.colorScheme.onBackground
  val muted = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant
  val border =
    when {
      retro != null -> BorderStroke(1.5.dp, retro.border)
      isMinimalOutline -> BorderStroke(1.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.24f))
      else -> cardPalette.border
    }

  var showIncognitoOnly by remember { mutableStateOf(tabs.firstOrNull { it.id == activeTabId }?.isIncognito == true) }
  val normalCount = remember(tabs) { tabs.count { !it.isIncognito } }
  val incognitoCount = remember(tabs) { tabs.count { it.isIncognito } }
  val visibleTabs = remember(tabs, showIncognitoOnly) { tabs.filter { it.isIncognito == showIncognitoOnly } }
  val incognitoAccent = Color(0xFFA855F7)

  val reduceMotion = AppMotion.shouldReduceMotion()
  var visible by remember { mutableStateOf(reduceMotion) }
  androidx.compose.runtime.LaunchedEffect(Unit) {
    if (!visible) visible = true
  }
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    AnimatedVisibility(
      visible = visible,
      enter = if (reduceMotion) androidx.compose.animation.EnterTransition.None else fadeIn(tween(170)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190)),
      exit = if (reduceMotion) androidx.compose.animation.ExitTransition.None else fadeOut(tween(120)) + scaleOut(targetScale = 0.97f, animationSpec = tween(120)),
    ) {
    Surface(
      color = bg,
      modifier = Modifier.fillMaxSize(),
    ) {
      Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Header
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Tabs",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = ink,
            modifier = Modifier.weight(1f),
          )
          if ((showIncognitoOnly && incognitoCount > 0) || (!showIncognitoOnly && normalCount > 0)) {
            OutlinedButton(
              onClick = { onCloseAll(showIncognitoOnly) },
              shape = pillShape,
              border = border ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              colors =
                if (retro != null) {
                  ButtonDefaults.outlinedButtonColors(
                    containerColor = retro.surfaceAlt,
                    contentColor = MaterialTheme.colorScheme.error,
                  )
                } else {
                  ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                },
            ) {
              Text(
                if (showIncognitoOnly) "Close Private" else "Close All",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
          Surface(
            onClick = onDismiss,
            shape = pillShape,
            color = retro?.surfaceAlt ?: cardPalette.containerColor,
            border = border,
          ) {
            Icon(
              Icons.RoundedFilled.Close,
              contentDescription = "Close tab switcher",
              tint = ink,
              modifier = Modifier.padding(8.dp).size(18.dp),
            )
          }
        }

        // Normal vs Incognito filter
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(false to "Normal ($normalCount)", true to "Incognito ($incognitoCount)").forEach { (incog, label) ->
            val selected = showIncognitoOnly == incog
            val accent = if (incog) incognitoAccent else (retro?.primary ?: MaterialTheme.colorScheme.primary)
            val interaction = remember { MutableInteractionSource() }
            Surface(
              onClick = { showIncognitoOnly = incog },
              shape = pillShape,
              color =
                when {
                  selected -> accent
                  retro != null -> retro.surfaceAlt
                  isMinimalOutline -> Color.Transparent
                  else -> cardPalette.containerColor
                },
              border =
                when {
                  retro != null -> BorderStroke(1.5.dp, retro.border)
                  selected -> null
                  else -> border
                },
              interactionSource = interaction,
              modifier =
                if (retro != null) {
                  Modifier.padding(end = 2.dp, bottom = 2.dp)
                    .retroKeycapPress(interaction, enabled = true, offset = 1.dp)
                    .retroHardShadow(surfaceStyle, offset = 2.dp)
                } else {
                  Modifier
                },
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  if (incog) Icons.RoundedFilled.VisibilityOff else Icons.RoundedFilled.Language,
                  contentDescription = null,
                  tint = if (selected) (if (incog) Color.White else retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary) else ink,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  color = if (selected) (if (incog) Color.White else retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary) else ink,
                )
              }
            }
          }
        }

        // Tabs grid
        if (visibleTabs.isEmpty()) {
          Box(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                if (showIncognitoOnly) Icons.RoundedFilled.VisibilityOff else Icons.RoundedFilled.Language,
                contentDescription = null,
                tint = if (showIncognitoOnly) incognitoAccent else muted,
                modifier = Modifier.size(40.dp),
              )
              Text(
                if (showIncognitoOnly) "No incognito tabs open" else "No tabs open",
                style = MaterialTheme.typography.titleMedium,
                color = ink,
              )
              if (showIncognitoOnly) {
                Text(
                  "Incognito tabs are never saved to history or restored after restart.",
                  style = MaterialTheme.typography.bodySmall,
                  color = muted,
                )
              }
            }
          }
        } else {
          LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(visibleTabs, key = { it.id }) { tab ->
              val isActive = tab.id == activeTabId
              val accent = if (tab.isIncognito) incognitoAccent else (retro?.primary ?: MaterialTheme.colorScheme.primary)
              val tabBorder =
                when {
                  isActive -> BorderStroke(2.dp, accent)
                  retro != null -> BorderStroke(1.5.dp, retro.border)
                  else -> border
                }
              val badgeShape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(8.dp)
              Surface(
                onClick = { onSelectTab(tab.id) },
                shape = cardShape,
                color = retro?.surface ?: cardPalette.containerColor,
                border = tabBorder,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .then(
                      if (retro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(surfaceStyle, offset = 2.dp)
                      else Modifier,
                    ),
              ) {
                Column(modifier = Modifier.fillMaxSize()) {
                  // Top bar
                  Row(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .background(
                          if (isActive) accent.copy(alpha = if (retro != null) 0.25f else 0.16f)
                          else (retro?.surfaceAlt ?: Color.Transparent),
                        )
                        .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Box(
                      modifier = Modifier.size(20.dp).clip(badgeShape).background(accent.copy(alpha = 0.22f)),
                      contentAlignment = Alignment.Center,
                    ) {
                      if (tab.isIncognito) {
                        Icon(
                          Icons.RoundedFilled.VisibilityOff,
                          contentDescription = null,
                          tint = incognitoAccent,
                          modifier = Modifier.size(13.dp),
                        )
                      } else {
                        Text(
                          text = tab.domain.firstOrNull()?.uppercase() ?: "H",
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = FontWeight.ExtraBold,
                          color = accent,
                        )
                      }
                    }
                    Text(
                      text = tab.title.ifBlank { "New Tab" },
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                      color = ink,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    Icon(
                      Icons.RoundedFilled.Close,
                      contentDescription = "Close tab",
                      tint = muted,
                      modifier =
                        Modifier
                          .clip(pillShape)
                          .clickable { onCloseTab(tab.id) }
                          .padding(4.dp)
                          .size(16.dp),
                    )
                  }
                  HorizontalDivider(
                    thickness = if (retro != null) 1.dp else 0.6.dp,
                    color = retro?.border?.copy(alpha = 0.35f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                  )
                  Column(
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = if (tab.url.isBlank()) (if (tab.isIncognito) "Private Home" else "Speed Dial Home") else tab.domain.ifBlank { tab.url },
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.Medium,
                      color = if (tab.url.isBlank()) muted else accent,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      text = tab.url.ifBlank { "Tap to browse or search" },
                      style = MaterialTheme.typography.labelSmall,
                      color = muted,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          }
        }

        // Bottom actions
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          val newInteraction = remember { MutableInteractionSource() }
          Button(
            onClick = { onNewTab(false) },
            shape = pillShape,
            border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
            interactionSource = newInteraction,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = retro?.primary ?: MaterialTheme.colorScheme.primary,
                contentColor = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
              ),
            modifier =
              Modifier
                .weight(1f)
                .then(
                  if (retro != null) {
                    Modifier.padding(end = 2.dp, bottom = 2.dp)
                      .retroKeycapPress(newInteraction, enabled = true, offset = 1.dp)
                      .retroHardShadow(surfaceStyle, offset = 2.dp)
                  } else {
                    Modifier
                  },
                ),
          ) {
            Icon(Icons.RoundedFilled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("New Tab", fontWeight = FontWeight.Bold)
          }
          val incogInteraction = remember { MutableInteractionSource() }
          FilledTonalButton(
            onClick = { onNewTab(true) },
            shape = pillShape,
            border = if (retro != null) BorderStroke(1.5.dp, retro.border) else border,
            interactionSource = incogInteraction,
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = if (retro != null) retro.surfaceAlt else incognitoAccent.copy(alpha = 0.2f),
                contentColor = if (retro != null) retro.ink else incognitoAccent,
              ),
            modifier =
              Modifier
                .weight(1f)
                .then(
                  if (retro != null) {
                    Modifier.padding(end = 2.dp, bottom = 2.dp)
                      .retroKeycapPress(incogInteraction, enabled = true, offset = 1.dp)
                      .retroHardShadow(surfaceStyle, offset = 2.dp)
                  } else {
                    Modifier
                  },
                ),
          ) {
            Icon(Icons.RoundedFilled.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Incognito", fontWeight = FontWeight.Bold)
          }
        }
      }
    }
    }
  }
}

@Composable
internal fun BrowserBookmarksDialog(
  bookmarks: List<BrowserBookmark>,
  currentUrl: String,
  currentTitle: String,
  surfaceStyle: SurfaceInterfaceStyle,
  cardPalette: UnifiedMediaCardPalette,
  onOpen: (String, Boolean) -> Unit,
  onAdd: (String, String) -> Unit,
  onUpdate: (String, String, String) -> Unit,
  onDelete: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val rowShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
  var query by remember { mutableStateOf("") }
  var editing by remember { mutableStateOf<BrowserBookmark?>(null) }
  var showAdd by remember { mutableStateOf(false) }
  var draftTitle by remember { mutableStateOf("") }
  var draftUrl by remember { mutableStateOf("") }

  val filtered =
    remember(bookmarks, query) {
      val q = query.trim()
      if (q.isBlank()) bookmarks
      else bookmarks.filter { it.title.contains(q, true) || it.url.contains(q, true) }
    }

  AppAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Bookmarks (${bookmarks.size})") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          placeholder = { Text("Search bookmarks") },
          modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilledTonalButton(
            onClick = {
              draftTitle = currentTitle
              draftUrl = currentUrl
              editing = null
              showAdd = true
            },
            shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Icon(Icons.RoundedFilled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Add", style = MaterialTheme.typography.labelMedium)
          }
        }
        if (filtered.isEmpty()) {
          Text(
            text = if (bookmarks.isEmpty()) "No bookmarks yet. Tap the star icon in the address bar or Add above." else "No matching bookmarks.",
            style = MaterialTheme.typography.bodySmall,
            color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(filtered, key = { it.id }) { bm ->
              Surface(
                onClick = {
                  onOpen(bm.url, false)
                  onDismiss()
                },
                shape = rowShape,
                color = retro?.surfaceAlt ?: cardPalette.containerColor,
                border = if (retro != null) BorderStroke(1.dp, retro.border) else cardPalette.border,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    Icons.RoundedFilled.Bookmark,
                    contentDescription = null,
                    tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      bm.title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = retro?.ink ?: cardPalette.titleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      bm.url,
                      style = MaterialTheme.typography.labelSmall,
                      color = retro?.muted ?: cardPalette.subtitleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Icon(
                    Icons.RoundedFilled.Add,
                    contentDescription = "Open in new tab",
                    tint = retro?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                      Modifier
                        .clip(CircleShape)
                        .clickable {
                          onOpen(bm.url, true)
                          onDismiss()
                        }
                        .padding(4.dp)
                        .size(18.dp),
                  )
                  Icon(
                    Icons.RoundedFilled.Edit,
                    contentDescription = "Edit bookmark",
                    tint = retro?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                      Modifier
                        .clip(CircleShape)
                        .clickable {
                          draftTitle = bm.title
                          draftUrl = bm.url
                          editing = bm
                          showAdd = true
                        }
                        .padding(4.dp)
                        .size(17.dp),
                  )
                  Icon(
                    Icons.RoundedFilled.Delete,
                    contentDescription = "Delete bookmark",
                    tint = MaterialTheme.colorScheme.error,
                    modifier =
                      Modifier
                        .clip(CircleShape)
                        .clickable { onDelete(bm.id) }
                        .padding(4.dp)
                        .size(17.dp),
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      AppDialogTextButton(onClick = onDismiss) { Text("Close") }
    },
  )

  if (showAdd) {
    AppAlertDialog(
      onDismissRequest = { showAdd = false },
      title = { Text(if (editing == null) "Add Bookmark" else "Edit Bookmark") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          AppTextField(
            value = draftTitle,
            onValueChange = { draftTitle = it },
            singleLine = true,
            label = { Text("Title") },
            modifier = Modifier.fillMaxWidth(),
          )
          AppTextField(
            value = draftUrl,
            onValueChange = { draftUrl = it },
            singleLine = true,
            label = { Text("URL") },
            placeholder = { Text("https://example.com") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            if (draftUrl.isNotBlank()) {
              val editItem = editing
              if (editItem == null) onAdd(draftTitle, draftUrl)
              else onUpdate(editItem.id, draftTitle, draftUrl)
              showAdd = false
            }
          },
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { showAdd = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
internal fun BrowserHistoryDialog(
  history: List<BrowserHistoryEntry>,
  surfaceStyle: SurfaceInterfaceStyle,
  cardPalette: UnifiedMediaCardPalette,
  onOpen: (String, Boolean) -> Unit,
  onDelete: (String) -> Unit,
  onClearAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val rowShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
  var query by remember { mutableStateOf("") }
  var confirmClear by remember { mutableStateOf(false) }

  val filtered =
    remember(history, query) {
      val q = query.trim()
      if (q.isBlank()) history
      else history.filter { it.title.contains(q, true) || it.url.contains(q, true) }
    }

  AppAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("History (${history.size})") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppTextField(
          value = query,
          onValueChange = { query = it },
          singleLine = true,
          placeholder = { Text("Search history") },
          modifier = Modifier.fillMaxWidth(),
        )
        if (filtered.isEmpty()) {
          Text(
            text = if (history.isEmpty()) "Browsing history is empty." else "No matching history entries.",
            style = MaterialTheme.typography.bodySmall,
            color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 12.dp),
          )
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            items(filtered, key = { it.id }) { entry ->
              val relTime = remember(entry.visitedAt) {
                DateUtils.getRelativeTimeSpanString(entry.visitedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
              }
              Surface(
                onClick = {
                  onOpen(entry.url, false)
                  onDismiss()
                },
                shape = rowShape,
                color = retro?.surfaceAlt ?: cardPalette.containerColor,
                border = if (retro != null) BorderStroke(1.dp, retro.border) else cardPalette.border,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    Icons.RoundedFilled.History,
                    contentDescription = null,
                    tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      entry.title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.SemiBold,
                      color = retro?.ink ?: cardPalette.titleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      "$relTime • ${entry.url}",
                      style = MaterialTheme.typography.labelSmall,
                      color = retro?.muted ?: cardPalette.subtitleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Icon(
                    Icons.RoundedFilled.Add,
                    contentDescription = "Open in new tab",
                    tint = retro?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                      Modifier
                        .clip(CircleShape)
                        .clickable {
                          onOpen(entry.url, true)
                          onDismiss()
                        }
                        .padding(4.dp)
                        .size(18.dp),
                  )
                  Icon(
                    Icons.RoundedFilled.Close,
                    contentDescription = "Remove entry",
                    tint = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier =
                      Modifier
                        .clip(CircleShape)
                        .clickable { onDelete(entry.id) }
                        .padding(4.dp)
                        .size(16.dp),
                  )
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      AppDialogTextButton(onClick = onDismiss) { Text("Close") }
    },
    dismissButton = {
      if (history.isNotEmpty()) {
        AppDialogTextButton(onClick = { confirmClear = true }) {
          Text("Clear All", color = MaterialTheme.colorScheme.error)
        }
      }
    },
  )

  if (confirmClear) {
    AppAlertDialog(
      onDismissRequest = { confirmClear = false },
      title = { Text("Clear browsing history?") },
      text = { Text("All ${history.size} saved history entries will be removed.") },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            confirmClear = false
            onClearAll()
          },
        ) {
          Text("Clear", color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { confirmClear = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
internal fun SpeedDialEditorDialog(
  initial: SpeedDialShortcut?,
  onSave: (title: String, url: String) -> Unit,
  onDelete: (() -> Unit)?,
  onDismiss: () -> Unit,
) {
  var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
  var url by remember(initial) { mutableStateOf(initial?.url.orEmpty()) }

  AppAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (initial == null) "Add Shortcut" else "Edit Shortcut") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AppTextField(
          value = title,
          onValueChange = { title = it },
          singleLine = true,
          label = { Text("Name") },
          placeholder = { Text("YouTube, Reddit…") },
          modifier = Modifier.fillMaxWidth(),
        )
        AppTextField(
          value = url,
          onValueChange = { url = it },
          singleLine = true,
          label = { Text("Website URL") },
          placeholder = { Text("https://example.com") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      AppDialogTextButton(
        onClick = {
          if (url.isNotBlank()) {
            onSave(title, url)
            onDismiss()
          }
        },
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      Row {
        if (onDelete != null) {
          AppDialogTextButton(
            onClick = {
              onDelete()
              onDismiss()
            },
          ) {
            Text("Delete", color = MaterialTheme.colorScheme.error)
          }
        }
        AppDialogTextButton(onClick = onDismiss) { Text("Cancel") }
      }
    },
  )
}

@Composable
internal fun BrowserLongPressDialog(
  target: BrowserLongPressTarget,
  surfaceStyle: SurfaceInterfaceStyle,
  onOpenNewTab: () -> Unit,
  onOpenIncognito: () -> Unit,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onDownload: () -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val rowShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)
  AppAlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (target.isImage) "Image Options" else "Link Options",
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = target.url,
          style = MaterialTheme.typography.labelSmall,
          color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(bottom = 4.dp),
        )
        listOf(
          Triple(Icons.RoundedFilled.Add, "Open in new tab", onOpenNewTab),
          Triple(Icons.RoundedFilled.VisibilityOff, "Open in incognito tab", onOpenIncognito),
          Triple(Icons.RoundedFilled.ContentCopy, "Copy link address", onCopy),
          Triple(Icons.RoundedFilled.Share, "Share link", onShare),
          Triple(Icons.RoundedFilled.Download, if (target.isImage) "Download image" else "Download link", onDownload),
        ).forEach { (icon, label, action) ->
          Surface(
            onClick = {
              action()
              onDismiss()
            },
            shape = rowShape,
            color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (retro != null) BorderStroke(1.dp, retro.border) else null,
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                icon,
                contentDescription = null,
                tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    },
    confirmButton = {
      AppDialogTextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}

@Composable
internal fun BrowserSniffedMediaDialog(
  items: List<SniffedMediaUrl>,
  surfaceStyle: SurfaceInterfaceStyle,
  cardPalette: UnifiedMediaCardPalette,
  youtubePageUrl: String? = null,
  onYouTubeStream: ((String) -> Unit)? = null,
  onYouTubeDownload: ((String) -> Unit)? = null,
  onStream: (SniffedMediaUrl) -> Unit,
  onDownload: (SniffedMediaUrl) -> Unit,
  onClear: () -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val rowShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  val uniqueItems = remember(items) { items.distinctBy { MediaUrlClassifier.streamDedupeKey(it.url) } }

  AppAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(if (youtubePageUrl != null) "YouTube Media (${uniqueItems.size})" else "Detected Media (${uniqueItems.size})") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (youtubePageUrl != null && (onYouTubeStream != null || onYouTubeDownload != null)) {
          Surface(
            shape = rowShape,
            color = (retro?.primary ?: MaterialTheme.colorScheme.primary).copy(alpha = if (retro != null) 0.14f else 0.12f),
            border = BorderStroke(if (retro != null) 1.5.dp else 1.dp, retro?.primary ?: MaterialTheme.colorScheme.primary),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(10.dp),
              verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Text(
                "YouTube Engine (Recommended)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = retro?.ink ?: cardPalette.titleColor,
              )
              Text(
                "YouTube splits audio & video into SABR chunks. Use the built-in engine for 1080p/720p/Audio with proper muxing.",
                style = MaterialTheme.typography.labelSmall,
                color = retro?.muted ?: cardPalette.subtitleColor,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onYouTubeStream != null) {
                  Button(
                    onClick = {
                      onYouTubeStream(youtubePageUrl)
                      onDismiss()
                    },
                    shape = pillShape,
                    border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = retro?.primary ?: MaterialTheme.colorScheme.primary,
                        contentColor = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
                      ),
                  ) {
                    Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stream", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                  }
                }
                if (onYouTubeDownload != null) {
                  FilledTonalButton(
                    onClick = {
                      onYouTubeDownload(youtubePageUrl)
                      onDismiss()
                    },
                    shape = pillShape,
                    border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                  ) {
                    Icon(Icons.RoundedFilled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Qualities", style = MaterialTheme.typography.labelMedium)
                  }
                }
              }
            }
          }
        }
        if (items.isEmpty()) {
          if (youtubePageUrl == null) {
            Text(
              "No audio/video streams detected on this page yet. Start playing a video and it will appear here automatically.",
              style = MaterialTheme.typography.bodySmall,
              color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        } else {
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = if (youtubePageUrl != null) 280.dp else 380.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
          itemsIndexed(uniqueItems, key = { index, item -> "${index}_${item.kind.name}_${item.url}" }) { _, item ->
            Surface(
              shape = rowShape,
              color = retro?.surfaceAlt ?: cardPalette.containerColor,
              border = if (retro != null) BorderStroke(1.dp, retro.border) else cardPalette.border,
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    when (item.kind) {
                      SniffedTrackKind.AUDIO_ONLY -> Icons.RoundedFilled.Audiotrack
                      SniffedTrackKind.VIDEO_ONLY -> Icons.RoundedFilled.Videocam
                      SniffedTrackKind.PROGRESSIVE -> Icons.RoundedFilled.Movie
                    },
                    contentDescription = null,
                    tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      item.label,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Bold,
                      color = retro?.ink ?: cardPalette.titleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      item.downloadTitle,
                      style = MaterialTheme.typography.labelSmall,
                      color = retro?.muted ?: cardPalette.subtitleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(
                    onClick = {
                      onStream(item)
                      onDismiss()
                    },
                    shape = pillShape,
                    border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = retro?.primary ?: MaterialTheme.colorScheme.primary,
                        contentColor = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
                      ),
                  ) {
                    Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stream", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                  }
                  FilledTonalButton(
                    onClick = {
                      onDownload(item)
                      onDismiss()
                    },
                    shape = pillShape,
                    border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                  ) {
                    Icon(Icons.RoundedFilled.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Download", style = MaterialTheme.typography.labelMedium)
                  }
                }
              }
            }
          }
        }
      }
      }
    },
    confirmButton = {
      AppDialogTextButton(onClick = onDismiss) { Text("Close") }
    },
    dismissButton = {
      if (uniqueItems.isNotEmpty()) {
        AppDialogTextButton(onClick = onClear) { Text("Clear") }
      }
    },
  )
}

internal data class PageResourceItem(
  val url: String,
  val label: String,
  val kind: String, // "media", "image", "file", "link"
)

@Composable
internal fun BrowserPageResourcesDialog(
  items: List<PageResourceItem>,
  surfaceStyle: SurfaceInterfaceStyle,
  cardPalette: UnifiedMediaCardPalette,
  onDownloadSelected: (List<PageResourceItem>) -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val rowShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  var filter by remember { mutableStateOf("all") }
  val selected = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }

  val filtered =
    remember(items, filter) {
      if (filter == "all") items else items.filter { it.kind == filter }
    }
  val selectedList = filtered.filter { selected[it.url] == true }

  AppAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Page Resources (${items.size})") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf("all" to "All", "media" to "Media", "image" to "Images", "file" to "Files").forEach { (key, title) ->
            val active = filter == key
            Surface(
              onClick = { filter = key },
              shape = pillShape,
              color = if (active) (retro?.primary ?: MaterialTheme.colorScheme.primary) else (retro?.surfaceAlt ?: cardPalette.containerColor),
              border = if (retro != null) BorderStroke(1.dp, retro.border) else null,
            ) {
              Text(
                title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) (retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary) else (retro?.ink ?: cardPalette.titleColor),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              )
            }
          }
        }
        if (filtered.isEmpty()) {
          Text(
            "No resources found for this category.",
            style = MaterialTheme.typography.bodySmall,
            color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              "${selectedList.size} selected",
              style = MaterialTheme.typography.labelSmall,
              color = retro?.muted ?: cardPalette.subtitleColor,
              modifier = Modifier.weight(1f),
            )
            Text(
              if (selectedList.size == filtered.size && filtered.isNotEmpty()) "Clear All" else "Select All",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = retro?.primary ?: MaterialTheme.colorScheme.primary,
              modifier =
                Modifier.clickable {
                  val selectAll = selectedList.size != filtered.size
                  filtered.forEach { selected[it.url] = selectAll }
                }.padding(4.dp),
            )
          }
          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            itemsIndexed(filtered, key = { index, item -> "${index}_${item.kind}:${item.url}" }) { _, item ->
              val checked = selected[item.url] == true
              Surface(
                onClick = { selected[item.url] = !checked },
                shape = rowShape,
                color = retro?.surfaceAlt ?: cardPalette.containerColor,
                border = BorderStroke(if (retro != null) 1.dp else 0.5.dp, if (checked) (retro?.primary ?: MaterialTheme.colorScheme.primary) else (retro?.border ?: MaterialTheme.colorScheme.outlineVariant)),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    when (item.kind) {
                      "media" -> Icons.RoundedFilled.Movie
                      "image" -> Icons.RoundedFilled.Image
                      "file" -> Icons.RoundedFilled.InsertDriveFile
                      else -> Icons.RoundedFilled.Link
                    },
                    contentDescription = null,
                    tint = if (checked) (retro?.primary ?: MaterialTheme.colorScheme.primary) else (retro?.muted ?: cardPalette.subtitleColor),
                    modifier = Modifier.size(16.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      item.label,
                      style = MaterialTheme.typography.bodySmall,
                      fontWeight = FontWeight.SemiBold,
                      color = retro?.ink ?: cardPalette.titleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      item.url,
                      style = MaterialTheme.typography.labelSmall,
                      color = retro?.muted ?: cardPalette.subtitleColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Box(
                    modifier =
                      Modifier
                        .size(20.dp)
                        .clip(if (retro != null) RoundedCornerShape(0.dp) else CircleShape)
                        .background(if (checked) (retro?.primary ?: MaterialTheme.colorScheme.primary) else Color.Transparent)
                        .border(
                          BorderStroke(
                            1.5.dp,
                            if (checked) (retro?.primary ?: MaterialTheme.colorScheme.primary) else (retro?.border ?: MaterialTheme.colorScheme.outline),
                          ),
                          if (retro != null) RoundedCornerShape(0.dp) else CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                  ) {
                    if (checked) {
                      Icon(
                        Icons.RoundedFilled.Check,
                        contentDescription = null,
                        tint = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(13.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      AppDialogTextButton(
        onClick = {
          if (selectedList.isNotEmpty()) {
            onDownloadSelected(selectedList)
            onDismiss()
          }
        },
      ) {
        Text(if (selectedList.isNotEmpty()) "Download (${selectedList.size})" else "Download")
      }
    },
    dismissButton = {
      AppDialogTextButton(onClick = onDismiss) { Text("Close") }
    },
  )
}
