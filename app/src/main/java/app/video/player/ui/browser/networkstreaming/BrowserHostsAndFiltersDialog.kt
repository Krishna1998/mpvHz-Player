/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.preferences.DownloadPreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.AppDropdownMenu
import app.video.player.presentation.components.AppDropdownMenuItem
import app.video.player.presentation.components.AppTextField
import app.video.player.ui.components.AppToast
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

/**
 * Full-screen 1DM+-style AdBlock Hosts & Filters manager adapting to all 8 SurfaceInterfaceStyle
 * modes. Supports toggling 19 curated filter lists, adding multiple custom filter URLs, manual
 * domain/keyword rules, website allowlist, force update, cache clear, and reset to defaults.
 */
@Composable
internal fun BrowserHostsAndFiltersDialog(
  surfaceStyle: SurfaceInterfaceStyle,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val downloadPreferences = koinInject<DownloadPreferences>()
  val okHttpClient = koinInject<OkHttpClient>()

  val adStats by BrowserAdBlocker.stats.collectAsState()
  val enabledIdsRaw by downloadPreferences.browserEnabledFilterPresets.collectAsState()
  val customBlocklist by downloadPreferences.browserCustomBlocklist.collectAsState()
  val allowlist by downloadPreferences.browserAllowlist.collectAsState()
  val customListUrlsRaw by downloadPreferences.browserFilterListUrl.collectAsState()
  val lastSyncMs by downloadPreferences.browserFiltersLastSyncMs.collectAsState()

  val enabledIds =
    remember(enabledIdsRaw) {
      enabledIdsRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
  val customUrls =
    remember(customListUrlsRaw) {
      customListUrlsRaw.split('\n', ',', ';').map { it.trim() }.filter { it.startsWith("http", true) }.distinct()
    }
  val manualRuleCount =
    remember(customBlocklist) {
      customBlocklist.split('\n', ',', ';').count { it.trim().isNotBlank() }
    }
  val allowlistCount =
    remember(allowlist) {
      allowlist.split('\n', ',', ';').count { it.trim().isNotBlank() }
    }

  val retro = surfaceStyle.retroPaletteOrNull()
  val cardShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(14.dp)
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  val bgColor = retro?.background ?: MaterialTheme.colorScheme.background
  val headerBg = retro?.surface ?: MaterialTheme.colorScheme.surface
  val cardBg = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh
  val inkColor = retro?.ink ?: MaterialTheme.colorScheme.onBackground
  val mutedColor = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant
  val accentColor = retro?.primary ?: MaterialTheme.colorScheme.primary
  val borderStroke = if (retro != null) BorderStroke(1.5.dp, retro.border) else null

  var showSearch by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var showMenu by remember { mutableStateOf(false) }
  var showAddSource by remember { mutableStateOf(false) }
  var addSourceDraft by remember { mutableStateOf("") }
  var showManualEditor by remember { mutableStateOf(false) }
  var manualDraft by remember { mutableStateOf(customBlocklist) }
  var showWhitelistEditor by remember { mutableStateOf(false) }
  var whitelistDraft by remember { mutableStateOf(allowlist) }
  var confirmReset by remember { mutableStateOf(false) }

  val filteredPresets =
    remember(searchQuery) {
      val q = searchQuery.trim()
      if (q.isBlank()) BrowserAdBlocker.PRESETS
      else BrowserAdBlocker.PRESETS.filter {
        it.name.contains(q, true) || it.description.contains(q, true) || it.url.contains(q, true)
      }
    }

  val lastSyncText =
    remember(lastSyncMs) {
      if (lastSyncMs <= 0L) "Never synced"
      else "Updated ${DateUtils.getRelativeTimeSpanString(lastSyncMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)}"
    }

  fun togglePreset(id: String) {
    val next = if (id in enabledIds) enabledIds - id else enabledIds + id
    downloadPreferences.browserEnabledFilterPresets.set(next.joinToString(","))
  }

  fun syncNow(forceClearFirst: Boolean = false) {
    scope.launch {
      if (forceClearFirst) BrowserAdBlocker.clearRemoteCache(context)
      val res = BrowserAdBlocker.syncFilterLists(context, enabledIds, customListUrlsRaw, okHttpClient)
      res.fold(
        onSuccess = {
          downloadPreferences.browserFiltersLastSyncMs.set(System.currentTimeMillis())
          AppToast.makeText(
            context,
            "Synced ${it.domainCount} domains & ${it.cosmeticCount} cosmetic rules",
            AppToast.LENGTH_SHORT,
          ).show()
        },
        onFailure = {
          AppToast.makeText(context, it.message ?: "Filter update failed", AppToast.LENGTH_SHORT).show()
        },
      )
    }
  }

  val totalActive = adStats.domainCount + adStats.pathRuleCount + adStats.cosmeticCount + adStats.customCount

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      color = bgColor,
      modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
          // Header
          Surface(color = headerBg, modifier = Modifier.fillMaxWidth()) {
            Column {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.RoundedFilled.ArrowBack,
                  contentDescription = "Back",
                  tint = inkColor,
                  modifier = Modifier.size(26.dp).clickable { onDismiss() },
                )
                Text(
                  text = "Hosts & Filters",
                  style = MaterialTheme.typography.titleLarge,
                  fontWeight = FontWeight.Bold,
                  color = inkColor,
                  modifier = Modifier.weight(1f),
                )
                Icon(
                  if (showSearch) Icons.RoundedFilled.Close else Icons.RoundedFilled.Search,
                  contentDescription = "Search filter lists",
                  tint = inkColor,
                  modifier =
                    Modifier
                      .size(24.dp)
                      .clickable {
                        showSearch = !showSearch
                        if (!showSearch) searchQuery = ""
                      },
                )
                Box {
                  Icon(
                    Icons.RoundedFilled.MoreVert,
                    contentDescription = "Filter options",
                    tint = inkColor,
                    modifier = Modifier.size(24.dp).clickable { showMenu = true },
                  )
                  AppDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    AppDropdownMenuItem(
                      text = { Text("Add filter source") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Add, null, modifier = Modifier.size(18.dp)) },
                      onClick = { showMenu = false; addSourceDraft = ""; showAddSource = true },
                    )
                    AppDropdownMenuItem(
                      text = { Text("Update filters") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Refresh, null, modifier = Modifier.size(18.dp)) },
                      onClick = { showMenu = false; syncNow(forceClearFirst = false) },
                    )
                    AppDropdownMenuItem(
                      text = { Text("Force update filters") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Download, null, modifier = Modifier.size(18.dp)) },
                      onClick = { showMenu = false; syncNow(forceClearFirst = true) },
                    )
                    HorizontalDivider()
                    AppDropdownMenuItem(
                      text = { Text("Manage manual filters ($manualRuleCount)") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Edit, null, modifier = Modifier.size(18.dp)) },
                      onClick = { showMenu = false; manualDraft = customBlocklist; showManualEditor = true },
                    )
                    AppDropdownMenuItem(
                      text = { Text("Manage website whitelist ($allowlistCount)") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Check, null, modifier = Modifier.size(18.dp)) },
                      onClick = { showMenu = false; whitelistDraft = allowlist; showWhitelistEditor = true },
                    )
                    HorizontalDivider()
                    AppDropdownMenuItem(
                      text = { Text("Delete filter cache") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Delete, null, modifier = Modifier.size(18.dp)) },
                      onClick = {
                        showMenu = false
                        BrowserAdBlocker.clearRemoteCache(context)
                        downloadPreferences.browserFiltersLastSyncMs.set(0L)
                        AppToast.makeText(context, "Filter cache deleted", AppToast.LENGTH_SHORT).show()
                      },
                    )
                    AppDropdownMenuItem(
                      text = { Text("Reset AdBlocker to default") },
                      leadingIcon = { Icon(Icons.RoundedFilled.Security, null, modifier = Modifier.size(18.dp)) },
                      onClick = { showMenu = false; confirmReset = true },
                    )
                  }
                }
              }
              AnimatedVisibility(visible = showSearch) {
                AppTextField(
                  value = searchQuery,
                  onValueChange = { searchQuery = it },
                  singleLine = true,
                  placeholder = { Text("Search filter lists…") },
                  modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                )
              }
            }
          }
          HorizontalDivider(
            thickness = if (retro != null) 1.5.dp else 0.75.dp,
            color = retro?.border ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
          )

          // List
          LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item(key = "stats_header") {
              Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                Text(
                  text = "Total active filters: $totalActive",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = inkColor,
                )
                Text(
                  text = "${adStats.domainCount} domains • ${adStats.pathRuleCount} path • ${adStats.cosmeticCount} cosmetic • $lastSyncText",
                  style = MaterialTheme.typography.labelSmall,
                  color = mutedColor,
                )
                if (!adStats.lastError.isNullOrBlank()) {
                  Text(
                    text = adStats.lastError.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                  )
                }
              }
            }

            // Manual Filters Card
            item(key = "manual_filters") {
              Surface(
                onClick = { manualDraft = customBlocklist; showManualEditor = true },
                shape = cardShape,
                color = cardBg,
                border = borderStroke,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .then(if (retro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(surfaceStyle, offset = 2.dp) else Modifier),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(Icons.RoundedFilled.Edit, contentDescription = null, tint = accentColor, modifier = Modifier.size(22.dp))
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Manual filters", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = inkColor)
                    Text("Rules: $manualRuleCount • Whitelist: $allowlistCount hosts", style = MaterialTheme.typography.labelSmall, color = mutedColor)
                  }
                  Icon(Icons.RoundedFilled.ArrowForward, contentDescription = null, tint = mutedColor, modifier = Modifier.size(16.dp))
                }
              }
            }

            // Custom Added Filter URLs
            itemsIndexed(customUrls, key = { idx, url -> "custom_${url}#$idx" }) { _, url ->
              Surface(
                shape = cardShape,
                color = cardBg,
                border = borderStroke,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.RoundedFilled.Link, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Custom source", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = inkColor)
                    Text(url, style = MaterialTheme.typography.labelSmall, color = mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                  Icon(
                    Icons.RoundedFilled.Delete,
                    contentDescription = "Remove custom source",
                    tint = MaterialTheme.colorScheme.error,
                    modifier =
                      Modifier
                        .clip(pillShape)
                        .clickable {
                          val remaining = customUrls.filterNot { it == url }
                          downloadPreferences.browserFilterListUrl.set(remaining.joinToString("\n"))
                        }
                        .padding(6.dp)
                        .size(18.dp),
                  )
                }
              }
            }

            // Curated Filter Preset Cards
            items(filteredPresets, key = { it.id }) { preset ->
              val isEnabled = preset.id in enabledIds
              Surface(
                onClick = { togglePreset(preset.id) },
                shape = cardShape,
                color = cardBg,
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .then(if (retro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(surfaceStyle, offset = 2.dp) else Modifier),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    Icons.RoundedFilled.Language,
                    contentDescription = null,
                    tint = if (isEnabled) accentColor else mutedColor,
                    modifier = Modifier.size(22.dp),
                  )
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                      preset.name,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Bold,
                      color = inkColor,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                      preset.description,
                      style = MaterialTheme.typography.labelSmall,
                      color = mutedColor,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  IconSwitch(checked = isEnabled, onCheckedChange = { togglePreset(preset.id) })
                }
              }
            }
          }
        }

        // Save & Sync Floating Action Button (bottom-right)
        FloatingActionButton(
          onClick = { if (!adStats.isSyncing) syncNow(forceClearFirst = false) },
          shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape,
          containerColor = accentColor,
          contentColor = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
          modifier =
            Modifier
              .align(Alignment.BottomEnd)
              .padding(end = 18.dp, bottom = 18.dp)
              .then(if (retro != null) Modifier.retroHardShadow(surfaceStyle, offset = 2.dp) else Modifier),
        ) {
          if (adStats.isSyncing) {
            CircularProgressIndicator(
              color = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
              strokeWidth = 2.5.dp,
              modifier = Modifier.size(22.dp),
            )
          } else {
            Icon(Icons.RoundedFilled.Check, contentDescription = "Save and update filters", modifier = Modifier.size(24.dp))
          }
        }
      }
    }
  }

  if (showAddSource) {
    AppAlertDialog(
      onDismissRequest = { showAddSource = false },
      title = { Text("Add filter source") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Paste an EasyList / uBO / hosts file URL (https://…).", style = MaterialTheme.typography.bodySmall, color = mutedColor)
          AppTextField(
            value = addSourceDraft,
            onValueChange = { addSourceDraft = it },
            singleLine = true,
            placeholder = { Text("https://example.com/filters.txt") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            val clean = addSourceDraft.trim()
            if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
              val next = (customUrls + clean).distinct()
              downloadPreferences.browserFilterListUrl.set(next.joinToString("\n"))
              showAddSource = false
              AppToast.makeText(context, "Source added — tap checkmark to sync", AppToast.LENGTH_SHORT).show()
            } else {
              AppToast.makeText(context, "Enter a valid http/https URL", AppToast.LENGTH_SHORT).show()
            }
          },
        ) { Text("Add") }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { showAddSource = false }) { Text("Cancel") }
      },
    )
  }

  if (showManualEditor) {
    AppAlertDialog(
      onDismissRequest = { showManualEditor = false },
      title = { Text("Manual filters") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("One domain or keyword per line (e.g. ads.example.com).", style = MaterialTheme.typography.bodySmall, color = mutedColor)
          AppTextField(
            value = manualDraft,
            onValueChange = { manualDraft = it },
            singleLine = false,
            maxLines = 8,
            placeholder = { Text("doubleclick.net\npopads.net") },
            modifier = Modifier.fillMaxWidth().height(160.dp),
          )
        }
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            downloadPreferences.browserCustomBlocklist.set(manualDraft)
            BrowserAdBlocker.updateUserRules(manualDraft, allowlist)
            showManualEditor = false
            AppToast.makeText(context, "Manual filters saved", AppToast.LENGTH_SHORT).show()
          },
        ) { Text("Save") }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { showManualEditor = false }) { Text("Cancel") }
      },
    )
  }

  if (showWhitelistEditor) {
    AppAlertDialog(
      onDismissRequest = { showWhitelistEditor = false },
      title = { Text("Website whitelist") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("AdBlocker is paused on these hosts (one per line).", style = MaterialTheme.typography.bodySmall, color = mutedColor)
          AppTextField(
            value = whitelistDraft,
            onValueChange = { whitelistDraft = it },
            singleLine = false,
            maxLines = 8,
            placeholder = { Text("example.com") },
            modifier = Modifier.fillMaxWidth().height(160.dp),
          )
        }
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            downloadPreferences.browserAllowlist.set(whitelistDraft)
            BrowserAdBlocker.updateUserRules(customBlocklist, whitelistDraft)
            showWhitelistEditor = false
            AppToast.makeText(context, "Whitelist saved", AppToast.LENGTH_SHORT).show()
          },
        ) { Text("Save") }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { showWhitelistEditor = false }) { Text("Cancel") }
      },
    )
  }

  if (confirmReset) {
    AppAlertDialog(
      onDismissRequest = { confirmReset = false },
      title = { Text("Reset AdBlocker to default?") },
      text = { Text("Restores default filter lists and clears custom sources, manual filters, and whitelist.") },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            confirmReset = false
            downloadPreferences.browserEnabledFilterPresets.set(BrowserAdBlocker.DEFAULT_ENABLED_PRESET_IDS)
            downloadPreferences.browserFilterListUrl.set("")
            downloadPreferences.browserCustomBlocklist.set("")
            downloadPreferences.browserAllowlist.set("")
            downloadPreferences.browserFiltersLastSyncMs.set(0L)
            BrowserAdBlocker.updateUserRules("", "")
            BrowserAdBlocker.clearRemoteCache(context)
            AppToast.makeText(context, "AdBlocker reset to defaults", AppToast.LENGTH_SHORT).show()
          },
        ) { Text("Reset", color = MaterialTheme.colorScheme.error) }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { confirmReset = false }) { Text("Cancel") }
      },
    )
  }
}
