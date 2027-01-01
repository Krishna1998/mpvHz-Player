/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.AppTextField
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.retroPaletteOrNull

/**
 * Streamlined Sniffer Browser settings focused strictly on:
 * Media Sniffing, AdBlock, History, Tabs/Incognito (including Close all tabs on exit), and UA/JS.
 */
@Composable
internal fun BrowserSettingsDialog(
  settings: StreamBrowserSettings,
  currentHost: String,
  hostAllowlisted: Boolean,
  blockedCount: Int,
  adStats: AdBlockerStats,
  surfaceStyle: SurfaceInterfaceStyle,
  onUpdateSettings: ((StreamBrowserSettings) -> StreamBrowserSettings) -> Unit,
  onToggleHostAllowlist: () -> Unit,
  onOpenHostsAndFilters: () -> Unit,
  onSyncFilters: () -> Unit,
  onClearCache: () -> Unit,
  onClearHistory: () -> Unit,
  onClearCookies: () -> Unit,
  onClearStorage: () -> Unit,
  onClearAll: () -> Unit,
  onDismiss: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val cardShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(14.dp)
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  var confirmClearAll by remember { mutableStateOf(false) }

  val bgColor = retro?.background ?: MaterialTheme.colorScheme.background
  val headerBg = retro?.surface ?: MaterialTheme.colorScheme.surface
  val inkColor = retro?.ink ?: MaterialTheme.colorScheme.onBackground
  var customUaDraft by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      color = bgColor,
      modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = headerBg, modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              Icons.RoundedFilled.ArrowBack,
              contentDescription = "Close settings",
              tint = inkColor,
              modifier = Modifier.size(26.dp).clickable(onClick = onDismiss),
            )
            Text(
              text = "Sniffer Browser Settings",
              style = MaterialTheme.typography.titleLarge,
              fontWeight = FontWeight.Bold,
              color = inkColor,
              modifier = Modifier.weight(1f),
            )
          }
        }
        HorizontalDivider(
          thickness = if (retro != null) 1.5.dp else 0.75.dp,
          color = retro?.border ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        )

        Column(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // 1. Media Sniffer
          SettingsCard(cardShape, surfaceStyle) {
            SettingSectionLabel("Media Sniffer", surfaceStyle)
            ToggleSettingRow("Capture audio/video", "Detect playable streams automatically", settings.captureMediaEnabled) { v ->
              onUpdateSettings { it.copy(captureMediaEnabled = v) }
            }
            ToggleSettingRow("Floating media button", "Show detected media count at bottom-right", settings.showFloatingDownloadButton) { v ->
              onUpdateSettings { it.copy(showFloatingDownloadButton = v) }
            }
            ToggleSettingRow("Landscape fullscreen video", "Auto-rotate on HTML5 fullscreen", settings.landscapeFullscreenVideo) { v ->
              onUpdateSettings { it.copy(landscapeFullscreenVideo = v) }
            }
            ToggleSettingRow("Use page title as filename", "Cleaner names for captured downloads", settings.usePageTitleAsFilename) { v ->
              onUpdateSettings { it.copy(usePageTitleAsFilename = v) }
            }
            ToggleSettingRow("Open Downloads on start", "Switch to Downloads when queued", settings.openDownloadsOnStart) { v ->
              onUpdateSettings { it.copy(openDownloadsOnStart = v) }
            }
            SettingDivider(surfaceStyle)
            Text(
              "Custom Sniffer Extensions",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
            )
            AppTextField(
              value = settings.customSnifferExtensions,
              onValueChange = { v -> onUpdateSettings { it.copy(customSnifferExtensions = v) } },
              singleLine = true,
              placeholder = { Text("avi, flac, zip, apk, pdf") },
              modifier = Modifier.fillMaxWidth(),
            )
            Text(
              "Custom MIME Types",
              style = MaterialTheme.typography.bodySmall,
              fontWeight = FontWeight.SemiBold,
              color = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
            )
            AppTextField(
              value = settings.customSnifferMimeTypes,
              onValueChange = { v -> onUpdateSettings { it.copy(customSnifferMimeTypes = v) } },
              singleLine = true,
              placeholder = { Text("application/pdf, application/zip") },
              modifier = Modifier.fillMaxWidth(),
            )
          }

          // 2. AdBlock & History
          SettingsCard(cardShape, surfaceStyle) {
            SettingSectionLabel("AdBlock & Privacy", surfaceStyle)
            ToggleSettingRow("Block Ads (uBO / EasyList)", "$blockedCount blocked • ${adStats.domainCount} domains", settings.adBlockEnabled) { v ->
              onUpdateSettings { it.copy(adBlockEnabled = v) }
            }
            if (currentHost.isNotBlank()) {
              ToggleSettingRow(
                "Pause AdBlock on $currentHost",
                if (hostAllowlisted) "AdBlocker disabled for this site" else "AdBlocker active on this site",
                hostAllowlisted,
              ) { _ -> onToggleHostAllowlist() }
            }
            ToggleSettingRow("Popup Blocker", "Stop popunders & spam redirects", settings.popupBlockEnabled) { v ->
              onUpdateSettings { it.copy(popupBlockEnabled = v) }
            }
            ToggleSettingRow("Cosmetic Filters", "Hide ad frames & overlays", settings.cosmeticBlockEnabled) { v ->
              onUpdateSettings { it.copy(cosmeticBlockEnabled = v) }
            }
            ToggleSettingRow("Skip adblock in Cloudflare", "Avoid breaking captcha/challenge pages", settings.skipAdblockInCloudflare) { v ->
              onUpdateSettings { it.copy(skipAdblockInCloudflare = v) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              FilledTonalButton(
                onClick = onSyncFilters,
                enabled = !adStats.isSyncing,
                shape = pillShape,
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Text(if (adStats.isSyncing) "Syncing…" else "Sync Filters", style = MaterialTheme.typography.labelMedium)
              }
              OutlinedButton(
                onClick = onOpenHostsAndFilters,
                shape = pillShape,
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else ButtonDefaults.outlinedButtonBorder(enabled = true),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              ) {
                Text("Hosts & Filters", style = MaterialTheme.typography.labelMedium)
              }
            }
            SettingDivider(surfaceStyle)
            ToggleSettingRow("Save browsing history", "Automatically paused in Incognito", settings.saveHistory) { v ->
              onUpdateSettings { it.copy(saveHistory = v) }
            }
          }

          // 3. Tabs, Incognito & On Exit
          SettingsCard(cardShape, surfaceStyle) {
            SettingSectionLabel("Tabs, Incognito & Exit", surfaceStyle)
            ToggleSettingRow("Default to Incognito tab", "Start new tabs in private mode", settings.defaultIncognito) { v ->
              onUpdateSettings { it.copy(defaultIncognito = v) }
            }
            ToggleSettingRow("Open new tabs in background", "Stay on current tab when opening links", settings.openNewTabsInBackground) { v ->
              onUpdateSettings { it.copy(openNewTabsInBackground = v) }
            }
            ToggleSettingRow("Swipe URL bar to switch tabs", "Slide left/right across the address bar", settings.swipeAddressBarToSwitchTabs) { v ->
              onUpdateSettings { it.copy(swipeAddressBarToSwitchTabs = v) }
            }
            ToggleSettingRow(
              "Close all tabs on exit",
              if (settings.clearTabsOnExit) "Enabled (turns off Restore tabs)" else "Automatically close every tab on close",
              settings.clearTabsOnExit,
            ) { v ->
              onUpdateSettings {
                if (v) it.copy(clearTabsOnExit = true, restoreTabsOnStart = false)
                else it.copy(clearTabsOnExit = false)
              }
            }
            ToggleSettingRow(
              "Restore tabs on start",
              if (settings.clearTabsOnExit) "Disabled while Close all tabs on exit is ON" else "Incognito tabs are never restored",
              settings.restoreTabsOnStart && !settings.clearTabsOnExit,
            ) { v ->
              onUpdateSettings {
                if (v) it.copy(restoreTabsOnStart = true, clearTabsOnExit = false)
                else it.copy(restoreTabsOnStart = false)
              }
            }
            SettingDivider(surfaceStyle)
            ToggleSettingRow("Clear history on exit", "Erase history when closing browser", settings.clearHistoryOnExit) { v ->
              onUpdateSettings { it.copy(clearHistoryOnExit = v) }
            }
            ToggleSettingRow("Clear cache on exit", "Delete cached assets on close", settings.clearCacheOnExit) { v ->
              onUpdateSettings { it.copy(clearCacheOnExit = v) }
            }
            ToggleSettingRow("Clear cookies on exit", "Sign out of sites when exiting", settings.clearCookiesOnExit) { v ->
              onUpdateSettings { it.copy(clearCookiesOnExit = v) }
            }
            SettingDivider(surfaceStyle)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              SmallActionBtn("Cache", pillShape, surfaceStyle, onClearCache)
              SmallActionBtn("History", pillShape, surfaceStyle, onClearHistory)
              SmallActionBtn("Cookies", pillShape, surfaceStyle, onClearCookies)
              SmallActionBtn("Storage", pillShape, surfaceStyle, onClearStorage)
              OutlinedButton(
                onClick = { confirmClearAll = true },
                shape = pillShape,
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else ButtonDefaults.outlinedButtonBorder(enabled = true),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
              ) {
                Text("Clear All", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
              }
            }
          }

          // 4. Minimal Core (UA & JS)
          SettingsCard(cardShape, surfaceStyle) {
            SettingSectionLabel("Browser Core", surfaceStyle)
            EnumChipRow(
              items = BrowserUserAgentMode.entries,
              selected = settings.userAgentMode,
              labelOf = { it.label },
              pillShape = pillShape,
              surfaceStyle = surfaceStyle,
              onSelect = { mode -> onUpdateSettings { it.copy(userAgentMode = mode) } },
            )
            if (settings.userAgentMode == BrowserUserAgentMode.CUSTOM) {
              AppTextField(
                value = customUaDraft,
                onValueChange = {
                  customUaDraft = it
                  onUpdateSettings { s -> s.copy(customUserAgent = it) }
                },
                label = { Text("Custom User-Agent") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
              )
            }
            ToggleSettingRow("Persistent desktop site", "Use desktop mode across all tabs", settings.persistentDesktopMode) { v ->
              onUpdateSettings { it.copy(persistentDesktopMode = v) }
            }
            ToggleSettingRow("Enable JavaScript", "Required by most video sites", settings.javascriptEnabled) { v ->
              onUpdateSettings { it.copy(javascriptEnabled = v) }
            }
          }
        }
      }
    }

    if (confirmClearAll) {
      AppAlertDialog(
        onDismissRequest = { confirmClearAll = false },
        title = { Text("Clear all browser data?") },
        text = { Text("This clears cache, history, cookies, and web storage.") },
        confirmButton = {
          AppDialogTextButton(
            onClick = {
              confirmClearAll = false
              onClearAll()
            },
          ) {
            Text("Clear All", color = MaterialTheme.colorScheme.error)
          }
        },
        dismissButton = {
          AppDialogTextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
        },
      )
    }
  }
}

@Composable
private fun SettingsCard(
  shape: Shape,
  surfaceStyle: SurfaceInterfaceStyle,
  content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  Surface(
    shape = shape,
    color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerLow,
    border = if (retro != null) BorderStroke(1.5.dp, retro.border) else BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

@Composable
private fun SettingSectionLabel(text: String, surfaceStyle: SurfaceInterfaceStyle) {
  val retro = surfaceStyle.retroPaletteOrNull()
  Text(
    text = text,
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.Bold,
    color = retro?.primary ?: MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun SettingDivider(surfaceStyle: SurfaceInterfaceStyle) {
  val retro = surfaceStyle.retroPaletteOrNull()
  HorizontalDivider(
    color = retro?.border?.copy(alpha = 0.35f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
    modifier = Modifier.padding(vertical = 2.dp),
  )
}

@Composable
private fun ToggleSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
      Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    IconSwitch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun <T> EnumChipRow(
  items: List<T>,
  selected: T,
  labelOf: (T) -> String,
  pillShape: Shape,
  surfaceStyle: SurfaceInterfaceStyle,
  onSelect: (T) -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    items.forEach { item ->
      val isSelected = item == selected
      Surface(
        onClick = { onSelect(item) },
        shape = pillShape,
        color =
          when {
            isSelected -> retro?.primary ?: MaterialTheme.colorScheme.primary
            retro != null -> retro.surface
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
          },
        border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
      ) {
        Text(
          labelOf(item),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
          color =
            when {
              isSelected -> retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
              retro != null -> retro.ink
              else -> MaterialTheme.colorScheme.onSurface
            },
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun SmallActionBtn(
  label: String,
  pillShape: Shape,
  surfaceStyle: SurfaceInterfaceStyle,
  onClick: () -> Unit,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  OutlinedButton(
    onClick = onClick,
    shape = pillShape,
    border = if (retro != null) BorderStroke(1.5.dp, retro.border) else ButtonDefaults.outlinedButtonBorder(enabled = true),
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall)
  }
}
