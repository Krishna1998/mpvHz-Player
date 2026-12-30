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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.AppTextField
import app.video.player.ui.components.AppSlider
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.retroPaletteOrNull

internal enum class BrowserSettingsSection(
  val title: String,
  val subtitle: String,
) {
  GENERAL("General Settings", "User-Agent, search engine, homepage, JS"),
  DISPLAY("Display Settings", "Dark mode, zoom, bottom bar, text size"),
  MEDIA("Media Settings", "Sniffer, fullscreen video, download naming"),
  PRIVACY("Privacy & AdBlock", "uBO filters, cookies, DNT, WebRTC, clear data"),
  ADVANCED("Advanced Settings", "Tabs, gestures, text selection, encoding"),
  PERMISSIONS("Website Permissions", "Camera, microphone, location & external apps"),
}

@Composable
internal fun BrowserSettingsDialog(
  settings: StreamBrowserSettings,
  currentHost: String,
  hostAllowlisted: Boolean,
  blockedCount: Int,
  adStats: AdBlockerStats,
  surfaceStyle: SurfaceInterfaceStyle,
  initialSection: BrowserSettingsSection? = null,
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
  val rowShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  var section by remember(initialSection) { mutableStateOf(initialSection) }
  var confirmClearAll by remember { mutableStateOf(false) }

  val bgColor = retro?.background ?: MaterialTheme.colorScheme.background
  val headerBg = retro?.surface ?: MaterialTheme.colorScheme.surface
  val inkColor = retro?.ink ?: MaterialTheme.colorScheme.onBackground

  Dialog(
    onDismissRequest = {
      if (section != null) section = null else onDismiss()
    },
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      color = bgColor,
      modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        // Full-screen top bar
        Surface(
          color = headerBg,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              Icons.RoundedFilled.ArrowBack,
              contentDescription = if (section != null) "Back to categories" else "Close settings",
              tint = inkColor,
              modifier =
                Modifier
                  .size(26.dp)
                  .clickable {
                    if (section != null) section = null else onDismiss()
                  },
            )
            Text(
              text = section?.title ?: "Horizon Browser Settings",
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
          modifier =
            Modifier
              .weight(1f)
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        when (section) {
          null -> {
            // 1DM+-style categorized settings hub
            val categories =
              listOf(
                BrowserSettingsSection.GENERAL to Icons.RoundedFilled.Settings,
                BrowserSettingsSection.DISPLAY to Icons.RoundedFilled.ZoomIn,
                BrowserSettingsSection.MEDIA to Icons.RoundedFilled.Videocam,
                BrowserSettingsSection.PRIVACY to Icons.RoundedFilled.Security,
                BrowserSettingsSection.ADVANCED to Icons.RoundedFilled.Code,
                BrowserSettingsSection.PERMISSIONS to Icons.RoundedFilled.Lock,
              )
            categories.forEach { (cat, icon) ->
              Surface(
                onClick = { section = cat },
                shape = rowShape,
                color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                  Icon(
                    icon,
                    contentDescription = null,
                    tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                  )
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      cat.title,
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = FontWeight.Bold,
                      color = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      cat.subtitle,
                      style = MaterialTheme.typography.labelSmall,
                      color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Icon(
                    Icons.RoundedFilled.ArrowForward,
                    contentDescription = null,
                    tint = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
            }
            // Direct shortcut to full-screen Hosts & Filters manager
            Surface(
              onClick = onOpenHostsAndFilters,
              shape = rowShape,
              color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
              border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                Icon(
                  Icons.RoundedFilled.Language,
                  contentDescription = null,
                  tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    "Hosts & Filters",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
                  )
                  Text(
                    "${BrowserAdBlocker.PRESETS.size} filter lists, custom URLs, manual rules & whitelist",
                    style = MaterialTheme.typography.labelSmall,
                    color = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  Icons.RoundedFilled.ArrowForward,
                  contentDescription = null,
                  tint = retro?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }

          BrowserSettingsSection.GENERAL -> {
            var customUaDraft by remember(settings.customUserAgent) { mutableStateOf(settings.customUserAgent) }
            var homepageDraft by remember(settings.homepageUrl) { mutableStateOf(settings.homepageUrl) }

            SettingSectionLabel("User Agent", surfaceStyle)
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
            ToggleSettingRow("Persistent desktop site", "Apply desktop mode across all tabs", settings.persistentDesktopMode) { v ->
              onUpdateSettings { it.copy(persistentDesktopMode = v) }
            }

            SettingDivider(surfaceStyle)
            SettingSectionLabel("Search Engine (Normal)", surfaceStyle)
            EnumChipRow(
              items = BrowserSearchEngine.entries,
              selected = settings.searchEngineNormal,
              labelOf = { it.label },
              pillShape = pillShape,
              surfaceStyle = surfaceStyle,
              onSelect = { eng -> onUpdateSettings { it.copy(searchEngineNormal = eng) } },
            )
            SettingSectionLabel("Search Engine (Incognito)", surfaceStyle)
            EnumChipRow(
              items = BrowserSearchEngine.entries,
              selected = settings.searchEngineIncognito,
              labelOf = { it.label },
              pillShape = pillShape,
              surfaceStyle = surfaceStyle,
              onSelect = { eng -> onUpdateSettings { it.copy(searchEngineIncognito = eng) } },
            )

            SettingDivider(surfaceStyle)
            AppTextField(
              value = homepageDraft,
              onValueChange = {
                homepageDraft = it
                onUpdateSettings { s -> s.copy(homepageUrl = it.trim()) }
              },
              label = { Text("Custom Homepage URL") },
              placeholder = { Text("Leave blank for Speed Dial") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            ToggleSettingRow("Use simple homepage", "Hide Speed Dial shortcuts on new tabs", settings.simpleHomepage) { v ->
              onUpdateSettings { it.copy(simpleHomepage = v) }
            }
            ToggleSettingRow("Block Images", "Save mobile data on heavy pages", settings.blockImages) { v ->
              onUpdateSettings { it.copy(blockImages = v) }
            }
            ToggleSettingRow("Enable JavaScript", "Required by most modern websites", settings.javascriptEnabled) { v ->
              onUpdateSettings { it.copy(javascriptEnabled = v) }
            }
            ToggleSettingRow("Don't select URL on tap", "Avoid auto-selecting address bar text", settings.dontSelectUrlOnClick) { v ->
              onUpdateSettings { it.copy(dontSelectUrlOnClick = v) }
            }
            ToggleSettingRow("Floating download button", "Show detected media button at bottom-right", settings.showFloatingDownloadButton) { v ->
              onUpdateSettings { it.copy(showFloatingDownloadButton = v) }
            }
          }

          BrowserSettingsSection.DISPLAY -> {
            SettingSectionLabel("Browser Dark Mode", surfaceStyle)
            EnumChipRow(
              items = BrowserDarkMode.entries,
              selected = settings.darkMode,
              labelOf = { it.label },
              pillShape = pillShape,
              surfaceStyle = surfaceStyle,
              onSelect = { dm -> onUpdateSettings { it.copy(darkMode = dm) } },
            )
            ToggleSettingRow("Move address bar to bottom", "Easier one-handed browsing", settings.bottomAddressBar) { v ->
              onUpdateSettings { it.copy(bottomAddressBar = v) }
            }
            ToggleSettingRow("Full-screen Mode", "Hide system status bar while browsing", settings.fullscreenMode) { v ->
              onUpdateSettings { it.copy(fullscreenMode = v) }
            }
            ToggleSettingRow("Force enable zoom", "Allow pinch-zoom on locked sites", settings.forceZoom) { v ->
              onUpdateSettings { it.copy(forceZoom = v) }
            }
            ToggleSettingRow("Use wide viewport", "Recommended for responsive sites", settings.useWideViewport) { v ->
              onUpdateSettings { it.copy(useWideViewport = v) }
            }
            ToggleSettingRow("Load in overview mode", "Fit wide desktop pages to screen", settings.loadOverviewMode) { v ->
              onUpdateSettings { it.copy(loadOverviewMode = v) }
            }
            SettingDivider(surfaceStyle)
            Text(
              "Text size: ${settings.textSizePercent}%",
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.SemiBold,
            )
            AppSlider(
              value = settings.textSizePercent.toFloat(),
              onValueChange = { v -> onUpdateSettings { it.copy(textSizePercent = (v.toInt() / 5) * 5) } },
              valueRange = 75f..150f,
              steps = 14,
            )
          }

          BrowserSettingsSection.MEDIA -> {
            ToggleSettingRow("Capture audio/video", "Automatically detect playable streams", settings.captureMediaEnabled) { v ->
              onUpdateSettings { it.copy(captureMediaEnabled = v) }
            }
            ToggleSettingRow("Landscape in fullscreen video", "Auto-rotate when entering HTML5 fullscreen", settings.landscapeFullscreenVideo) { v ->
              onUpdateSettings { it.copy(landscapeFullscreenVideo = v) }
            }
            ToggleSettingRow("Use webpage title as filename", "Cleaner names for captured media downloads", settings.usePageTitleAsFilename) { v ->
              onUpdateSettings { it.copy(usePageTitleAsFilename = v) }
            }
            ToggleSettingRow("Open Downloads on start", "Close browser & show Downloads when queued", settings.openDownloadsOnStart) { v ->
              onUpdateSettings { it.copy(openDownloadsOnStart = v) }
            }
            SettingDivider(surfaceStyle)
            Text(
              "Custom Sniffer Extensions",
              style = MaterialTheme.typography.bodyMedium,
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
              style = MaterialTheme.typography.bodyMedium,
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

          BrowserSettingsSection.PRIVACY -> {
            ToggleSettingRow("Block Ads (uBO / EasyList)", "$blockedCount blocked • ${adStats.domainCount} domains", settings.adBlockEnabled) { v ->
              onUpdateSettings { it.copy(adBlockEnabled = v) }
            }
            if (currentHost.isNotBlank()) {
              ToggleSettingRow(
                "Pause AdBlock on $currentHost",
                if (hostAllowlisted) "AdBlocker disabled for this website" else "AdBlocker active on this website",
                hostAllowlisted,
              ) { _ -> onToggleHostAllowlist() }
            }
            ToggleSettingRow("Popup Blocker", "Stop popunders & spam redirects", settings.popupBlockEnabled) { v ->
              onUpdateSettings { it.copy(popupBlockEnabled = v) }
            }
            ToggleSettingRow("Cosmetic Filters", "Hide empty ad frames & overlays", settings.cosmeticBlockEnabled) { v ->
              onUpdateSettings { it.copy(cosmeticBlockEnabled = v) }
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
            ToggleSettingRow("Block 3rd-party cookies", "Prevent cross-site ad tracking cookies", settings.blockThirdPartyCookies) { v ->
              onUpdateSettings { it.copy(blockThirdPartyCookies = v) }
            }
            ToggleSettingRow("Request 'Do Not Track'", "Send DNT: 1 header with requests", settings.doNotTrack) { v ->
              onUpdateSettings { it.copy(doNotTrack = v) }
            }
            ToggleSettingRow("Request 'Save-Data'", "Ask servers for lighter responses", settings.saveDataHeader) { v ->
              onUpdateSettings { it.copy(saveDataHeader = v) }
            }
            ToggleSettingRow("Remove identifying headers", "Mask X-Requested-With header", settings.removeIdentifyingHeaders) { v ->
              onUpdateSettings { it.copy(removeIdentifyingHeaders = v) }
            }
            ToggleSettingRow("Prevent WebRTC leak", "Disable RTCPeerConnection APIs in pages", settings.preventWebRtcLeak) { v ->
              onUpdateSettings { it.copy(preventWebRtcLeak = v) }
            }
            ToggleSettingRow("Safe Browsing", "Warn about phishing & unsafe websites", settings.safeBrowsingEnabled) { v ->
              onUpdateSettings { it.copy(safeBrowsingEnabled = v) }
            }
            ToggleSettingRow("Save browsing history", "Disabled automatically in Incognito", settings.saveHistory) { v ->
              onUpdateSettings { it.copy(saveHistory = v) }
            }
            SettingDivider(surfaceStyle)
            SettingSectionLabel("Clear on Exit", surfaceStyle)
            ToggleSettingRow("Clear cache on exit", "Delete cached page assets on close", settings.clearCacheOnExit) { v ->
              onUpdateSettings { it.copy(clearCacheOnExit = v) }
            }
            ToggleSettingRow("Clear history on exit", "Erase browsing history when exiting", settings.clearHistoryOnExit) { v ->
              onUpdateSettings { it.copy(clearHistoryOnExit = v) }
            }
            ToggleSettingRow("Clear cookies on exit", "Sign out of sites when exiting", settings.clearCookiesOnExit) { v ->
              onUpdateSettings { it.copy(clearCookiesOnExit = v) }
            }
            ToggleSettingRow("Clear web storage on exit", "Clear localStorage & IndexedDB on close", settings.clearStorageOnExit) { v ->
              onUpdateSettings { it.copy(clearStorageOnExit = v) }
            }
            ToggleSettingRow(
              "Close all tabs on exit",
              if (settings.clearTabsOnExit) "Enabled (turns off Restore tabs on start)" else "Close open tabs when exiting the browser",
              settings.clearTabsOnExit,
            ) { v ->
              onUpdateSettings {
                if (v) it.copy(clearTabsOnExit = true, restoreTabsOnStart = false)
                else it.copy(clearTabsOnExit = false)
              }
            }
            SettingDivider(surfaceStyle)
            SettingSectionLabel("Clear Now", surfaceStyle)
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
                Text("All", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
              }
            }
          }

          BrowserSettingsSection.ADVANCED -> {
            ToggleSettingRow("Open new tabs in background", "Stay on current tab when opening links", settings.openNewTabsInBackground) { v ->
              onUpdateSettings { it.copy(openNewTabsInBackground = v) }
            }
            ToggleSettingRow("Make Incognito tab default", "Start new tabs in private mode", settings.defaultIncognito) { v ->
              onUpdateSettings { it.copy(defaultIncognito = v) }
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
            ToggleSettingRow("Pause JS timers in background", "Save battery when tab/browser is hidden", settings.pauseJsWhenBackgrounded) { v ->
              onUpdateSettings { it.copy(pauseJsWhenBackgrounded = v) }
            }
            ToggleSettingRow("Swipe address bar to switch tabs", "Slide left/right across URL bar", settings.swipeAddressBarToSwitchTabs) { v ->
              onUpdateSettings { it.copy(swipeAddressBarToSwitchTabs = v) }
            }
            ToggleSettingRow("Force enable text selection", "Allow copy/paste on locked pages", settings.forceEnableTextSelection) { v ->
              onUpdateSettings { it.copy(forceEnableTextSelection = v) }
            }
            ToggleSettingRow("Skip adblock in Cloudflare", "Avoid breaking captcha/challenge frames", settings.skipAdblockInCloudflare) { v ->
              onUpdateSettings { it.copy(skipAdblockInCloudflare = v) }
            }
            ToggleSettingRow("Enable WebView debugging", "Allow chrome://inspect debugging", settings.webViewDebugging) { v ->
              onUpdateSettings { it.copy(webViewDebugging = v) }
            }
            SettingDivider(surfaceStyle)
            SettingSectionLabel("Text Encoding", surfaceStyle)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf("UTF-8", "ISO-8859-1", "Windows-1252").forEach { enc ->
                val selected = settings.textEncoding == enc
                Surface(
                  onClick = { onUpdateSettings { it.copy(textEncoding = enc) } },
                  shape = pillShape,
                  color =
                    when {
                      selected -> retro?.primary ?: MaterialTheme.colorScheme.primary
                      retro != null -> retro.surfaceAlt
                      else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                  border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
                ) {
                  Text(
                    enc,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color =
                      when {
                        selected -> retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
                        retro != null -> retro.ink
                        else -> MaterialTheme.colorScheme.onSurface
                      },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                  )
                }
              }
            }
          }

          BrowserSettingsSection.PERMISSIONS -> {
            SettingSectionLabel("Normal Browser", surfaceStyle)
            PermissionChoiceRow("Camera", settings.cameraNormal, pillShape, surfaceStyle) { m ->
              onUpdateSettings { it.copy(cameraNormal = m) }
            }
            PermissionChoiceRow("Microphone", settings.micNormal, pillShape, surfaceStyle) { m ->
              onUpdateSettings { it.copy(micNormal = m) }
            }
            PermissionChoiceRow("Location", settings.locationNormal, pillShape, surfaceStyle) { m ->
              onUpdateSettings { it.copy(locationNormal = m) }
            }
            SettingDivider(surfaceStyle)
            SettingSectionLabel("Incognito Browser", surfaceStyle)
            PermissionChoiceRow("Camera", settings.cameraIncognito, pillShape, surfaceStyle) { m ->
              onUpdateSettings { it.copy(cameraIncognito = m) }
            }
            PermissionChoiceRow("Microphone", settings.micIncognito, pillShape, surfaceStyle) { m ->
              onUpdateSettings { it.copy(micIncognito = m) }
            }
            PermissionChoiceRow("Location", settings.locationIncognito, pillShape, surfaceStyle) { m ->
              onUpdateSettings { it.copy(locationIncognito = m) }
            }
            SettingDivider(surfaceStyle)
            SettingSectionLabel("Open External Apps", surfaceStyle)
            EnumChipRow(
              items = BrowserExternalAppMode.entries,
              selected = settings.externalAppsMode,
              labelOf = { it.label },
              pillShape = pillShape,
              surfaceStyle = surfaceStyle,
              onSelect = { m -> onUpdateSettings { it.copy(externalAppsMode = m) } },
            )
          }
        }
        }
      }
    }

    if (confirmClearAll) {
      AppAlertDialog(
        onDismissRequest = { confirmClearAll = false },
        title = { Text("Clear all browser data?") },
        text = { Text("This clears cache, history, cookies, and web storage. You may be signed out of websites.") },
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
    color = retro?.border?.copy(alpha = 0.35f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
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
            retro != null -> retro.surfaceAlt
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
private fun PermissionChoiceRow(
  label: String,
  mode: BrowserPermissionMode,
  pillShape: Shape,
  surfaceStyle: SurfaceInterfaceStyle,
  onSelect: (BrowserPermissionMode) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    BrowserPermissionMode.entries.forEach { opt ->
      val retro = surfaceStyle.retroPaletteOrNull()
      val selected = mode == opt
      Surface(
        onClick = { onSelect(opt) },
        shape = pillShape,
        color =
          when {
            selected -> retro?.primary ?: MaterialTheme.colorScheme.primary
            retro != null -> retro.surfaceAlt
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
          },
        border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
      ) {
        Text(
          opt.label,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
          color =
            when {
              selected -> retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
              retro != null -> retro.ink
              else -> MaterialTheme.colorScheme.onSurface
            },
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
