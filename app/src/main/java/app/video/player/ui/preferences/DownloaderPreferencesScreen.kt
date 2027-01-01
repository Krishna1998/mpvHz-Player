/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.preferences

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import app.video.player.ui.icons.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import app.video.player.ui.components.AppSlider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.domain.download.AppDownloadManager
import app.video.player.domain.download.AppDownloadStatus
import app.video.player.domain.download.DownloadLocations
import app.video.player.domain.plugin.MediaExtractorPluginClient
import app.video.player.domain.plugin.MediaExtractorPluginContract
import app.video.player.domain.plugin.PluginStatus
import app.video.player.preferences.DownloadPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.presentation.components.AppAlertDialog as AlertDialog
import app.video.player.presentation.components.AppDialogTextButton as TextButton
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.components.AppToast as Toast
import app.video.player.ui.downloads.DownloadsScreen
import app.video.player.ui.icons.Icons
import app.video.player.ui.preferences.components.AppPreference as Preference
import app.video.player.ui.preferences.components.SwitchPreference
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.navigateTo
import app.video.player.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.util.Locale

private val DOWNLOAD_PART_PRESETS = listOf(1, 4, 8, 16, 32)
private val CONCURRENT_DOWNLOAD_PRESETS = listOf(1, 2, 3, 4, 5)
private val SPEED_LIMIT_PRESETS =
  listOf(
    0 to "Off",
    512 to "512 KB/s",
    1024 to "1 MB/s",
    2048 to "2 MB/s",
    5120 to "5 MB/s",
    10240 to "10 MB/s",
  )

private fun formatDownloadBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
    mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
    kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
    else -> "$bytes B"
  }
}

@Serializable
object DownloaderPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val downloadPreferences = koinInject<DownloadPreferences>()
    val downloadLocations = koinInject<DownloadLocations>()
    val downloadManager = koinInject<AppDownloadManager>()
    val pluginClient = koinInject<MediaExtractorPluginClient>()
    val scope = rememberCoroutineScope()

    val downloads by downloadManager.downloads.collectAsState()
    val activeDownloadsCount =
      remember(downloads) {
        downloads.count {
          it.status == AppDownloadStatus.RUNNING ||
            it.status == AppDownloadStatus.QUEUED ||
            it.status == AppDownloadStatus.PAUSED
        }
      }
    val savedDownloadsBytes =
      remember(downloads) {
        downloads.filter { it.status == AppDownloadStatus.SUCCESS }.sumOf { it.entity.totalBytes }
      }
    val clearableDownloads =
      remember(downloads) {
        downloads.filter {
          it.status == AppDownloadStatus.SUCCESS || it.status == AppDownloadStatus.CANCELLED
        }
      }

    val downloadLocationPath by downloadPreferences.downloadLocationPath.collectAsState()
    val downloadPartsCount by downloadPreferences.downloadPartsCount.collectAsState()
    val maxConcurrentDownloads by downloadPreferences.maxConcurrentDownloads.collectAsState()
    val downloadSpeedLimitKbps by downloadPreferences.downloadSpeedLimitKbps.collectAsState()
    val downloadWifiOnly by downloadPreferences.downloadWifiOnly.collectAsState()
    val downloadAutoRetry by downloadPreferences.downloadAutoRetry.collectAsState()
    val socialExtractorApiUrl by downloadPreferences.socialExtractorApiUrl.collectAsState()
    val pluginEnabled by downloadPreferences.mediaExtractorPluginEnabled.collectAsState()
    val pluginStatus by pluginClient.status.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var isUpdatingPlugin by remember { mutableStateOf(false) }

    var isFirstResume by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
      // Wait for screen enter transition to settle before refreshing plugin status.
      kotlinx.coroutines.delay(260)
      pluginClient.refreshStatus()
    }
    DisposableEffect(lifecycleOwner) {
      val observer =
        LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_RESUME) {
            if (isFirstResume) {
              isFirstResume = false
            } else {
              scope.launch { pluginClient.refreshStatus() }
            }
          }
        }
      lifecycleOwner.lifecycle.addObserver(observer)
      onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showExtractorApiDialog by remember { mutableStateOf(false) }
    var extractorApiDraft by remember { mutableStateOf("") }

    val folderPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
          )
        }
        val resolved = downloadLocations.setLocationFromTree(uri)
        if (resolved == null) {
          Toast.makeText(context, R.string.downloads_location_invalid, Toast.LENGTH_LONG).show()
        } else {
          Toast.makeText(context, "Download folder updated", Toast.LENGTH_SHORT).show()
        }
      }

    val effectivePath =
      downloadLocationPath.takeIf { it.isNotBlank() }
        ?: downloadLocations.defaultRoot().absolutePath

    SettingsScaffold(
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_downloader_title),
          onBack = { backStack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (settingsListState, settingsHighlight) =
          rememberSettingsSearchList(DownloaderPreferencesScreen, MaterialTheme.colorScheme.primary)
        LazyColumn(
          state = settingsListState,
          contentPadding = PaddingValues(bottom = LocalNavigationBarHeight.current + 16.dp),
          modifier =
            Modifier
              .fillMaxSize()
              .padding(padding)
              .then(settingsHighlight),
        ) {
          // 1. Storage & Location
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.First,
              title = "Storage & Location",
            )
          }
          item {
            PreferenceCard {
              ExpressivePreferenceItem {
                Preference(
                  modifier = Modifier.settingsSearchTarget(R.string.downloads_location),
                  title = { Text(stringResource(R.string.downloads_location)) },
                  summary = {
                    Text(
                      text =
                        if (downloadLocationPath.isNotBlank()) {
                          downloadLocationPath
                        } else {
                          stringResource(R.string.downloads_location_default)
                        },
                      color = MaterialTheme.colorScheme.outline,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  icon = {
                    Icon(
                      Icons.RoundedFilled.Folder,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  onClick = { folderPicker.launch(null) },
                )
              }

              PreferenceDivider()

              ExpressivePreferenceItem {
                Preference(
                  title = { Text("Online Streaming links folder") },
                  summary = {
                    Text(
                      text = "$effectivePath/Links",
                      color = MaterialTheme.colorScheme.outline,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  icon = {
                    Icon(
                      Icons.RoundedFilled.Download,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  onClick = { folderPicker.launch(null) },
                )
              }

              if (downloadLocationPath.isNotBlank()) {
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text(stringResource(R.string.downloads_location_reset)) },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Clear,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                    },
                    onClick = {
                      downloadLocations.clearCustomLocation()
                      Toast.makeText(context, "Reset to default app storage", Toast.LENGTH_SHORT).show()
                    },
                  )
                }
              }
            }
          }

          // 2. Download Engine
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = "Download Engine",
            )
          }
          item {
            PreferenceCard {
              ExpressivePreferenceItem {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 16.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "Simultaneous downloads",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "$maxConcurrentDownloads",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(
                    text = "Run multiple queued downloads at the same time (IDM/1DM style). When one finishes, the next queued task starts automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  AppSlider(
                    value = maxConcurrentDownloads.toFloat(),
                    onValueChange = { value ->
                      val next = value.toInt().coerceIn(1, 5)
                      downloadPreferences.maxConcurrentDownloads.set(next)
                      downloadManager.notifyQueueChanged()
                    },
                    valueRange = 1f..5f,
                    steps = 3,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CONCURRENT_DOWNLOAD_PRESETS) { preset ->
                      FilterChip(
                        selected = maxConcurrentDownloads == preset,
                        onClick = {
                          downloadPreferences.maxConcurrentDownloads.set(preset)
                          downloadManager.notifyQueueChanged()
                        },
                        label = { Text("$preset") },
                      )
                    }
                  }
                }
              }

              PreferenceDivider()

              ExpressivePreferenceItem {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .settingsSearchTarget(R.string.pref_download_parts_title)
                      .padding(horizontal = 16.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "Number of parts",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text = "$downloadPartsCount",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(
                    text = "Parallel HTTP Range connections for faster downloads (auto-falls back to 1 part when a server doesn't support resuming).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  AppSlider(
                    value = downloadPartsCount.toFloat(),
                    onValueChange = { value ->
                      downloadPreferences.downloadPartsCount.set(value.toInt().coerceIn(1, 32))
                    },
                    valueRange = 1f..32f,
                    steps = 30,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DOWNLOAD_PART_PRESETS) { preset ->
                      FilterChip(
                        selected = downloadPartsCount == preset,
                        onClick = { downloadPreferences.downloadPartsCount.set(preset) },
                        label = { Text("$preset") },
                      )
                    }
                  }
                }
              }

              PreferenceDivider()

              ExpressivePreferenceItem {
                Column(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(horizontal = 16.dp, vertical = 14.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = "Speed limit",
                      style = MaterialTheme.typography.titleSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                      text =
                        SPEED_LIMIT_PRESETS.firstOrNull { it.first == downloadSpeedLimitKbps }?.second
                          ?: "${downloadSpeedLimitKbps} KB/s",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                  Text(
                    text = "Limit total download bandwidth so browsing and streaming stay smooth.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SPEED_LIMIT_PRESETS, key = { it.first }) { (kbps, label) ->
                      FilterChip(
                        selected = downloadSpeedLimitKbps == kbps,
                        onClick = { downloadPreferences.downloadSpeedLimitKbps.set(kbps) },
                        label = { Text(label) },
                      )
                    }
                  }
                }
              }

              PreferenceDivider()

              SwitchPreference(
                value = downloadWifiOnly,
                onValueChange = { enabled ->
                  downloadPreferences.downloadWifiOnly.set(enabled)
                  if (!enabled) {
                    downloadManager.notifyQueueChanged()
                    app.video.player.domain.download.DirectDownloadService.start(context)
                  }
                },
                title = { Text("Wi-Fi only downloads") },
                summary = {
                  Text(
                    text = "Pause queued direct downloads on mobile data and resume when back on Wi-Fi",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )

              PreferenceDivider()

              SwitchPreference(
                value = downloadAutoRetry,
                onValueChange = { enabled -> downloadPreferences.downloadAutoRetry.set(enabled) },
                title = { Text("Auto-retry on network drops") },
                summary = {
                  Text(
                    text = "Automatically retry temporary timeouts or disconnects up to 3 times",
                    color = MaterialTheme.colorScheme.outline,
                  )
                },
              )
            }
          }

          // 3. Social Video Extractor (Cobalt API)
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = "Online Streaming & Social Links",
            )
          }
          item {
            PreferenceCard {
              ExpressivePreferenceItem {
                Preference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_social_extractor_api_title),
                  title = { Text("Social video extractor API (Optional)") },
                  summary = {
                    Text(
                      text =
                        if (socialExtractorApiUrl.isNotBlank()) {
                          socialExtractorApiUrl
                        } else {
                          "Optional Cobalt-compatible API URL for Instagram, Facebook, Pinterest, X & more (blank = built-in resolver)"
                        },
                      color = MaterialTheme.colorScheme.outline,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  },
                  icon = {
                    Icon(
                      Icons.RoundedFilled.Language,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  onClick = {
                    extractorApiDraft = socialExtractorApiUrl
                    showExtractorApiDialog = true
                  },
                )
              }

              PreferenceDivider()

              ExpressivePreferenceItem {
                Preference(
                  title = { Text("Built-in browser & auto-mix") },
                  summary = {
                    Text(
                      text = "Use the globe icon in Online Streaming for login-protected sites. Instagram/Facebook video + audio DASH tracks auto-combine into a single video file.",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                  icon = {
                    Icon(
                      Icons.RoundedFilled.Info,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  onClick = {},
                )
              }
            }
          }

          // 3b. Optional Companion Media Extractor Plugin (yt-dlp + FFmpeg)
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = "Media Extractor Plugin (Optional)",
            )
          }
          item {
            PreferenceCard {
              ExpressivePreferenceItem {
                val (statusTitle, statusSummary) =
                  when (val s = pluginStatus) {
                    is PluginStatus.Installed -> {
                      val ff = if (s.hasFfmpeg) " • FFmpeg" else ""
                      val stateLabel = if (pluginEnabled) "Active" else "Paused"
                      val verText =
                        if (s.pluginVersion.equals("installed", ignoreCase = true)) ""
                        else " (v${s.pluginVersion})"
                      "$stateLabel$verText" to
                        "yt-dlp: ${s.ytdlpVersion}$ff • Signature verified"
                    }
                    is PluginStatus.Unresponsive ->
                      "Plugin not responding" to
                        "${s.reason} — tap to retry"
                    is PluginStatus.SignatureMismatch ->
                      "Signature mismatch" to
                        "Plugin ${s.packageName} is signed with a different key and was blocked for security."
                    PluginStatus.NotInstalled ->
                      "Not installed (+0 MB main app)" to
                        "Install the optional HorizonPlayer Media Plugin APK for yt-dlp + FFmpeg (1000+ sites & universal MP4 merging)."
                  }
                Preference(
                  title = { Text(statusTitle) },
                  summary = {
                    Text(
                      text = statusSummary,
                      color =
                        if (pluginStatus is PluginStatus.SignatureMismatch || pluginStatus is PluginStatus.Unresponsive) {
                          MaterialTheme.colorScheme.error
                        } else {
                          MaterialTheme.colorScheme.outline
                        },
                    )
                  },
                  icon = {
                    Icon(
                      Icons.RoundedFilled.Download,
                      contentDescription = null,
                      tint =
                        when {
                          pluginStatus is PluginStatus.Installed && pluginEnabled -> MaterialTheme.colorScheme.primary
                          pluginStatus is PluginStatus.SignatureMismatch || pluginStatus is PluginStatus.Unresponsive ->
                            MaterialTheme.colorScheme.error
                          else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                  },
                  onClick = {
                    when (pluginStatus) {
                      PluginStatus.NotInstalled -> {
                        runCatching {
                          context.startActivity(
                            Intent(
                              Intent.ACTION_VIEW,
                              Uri.parse(MediaExtractorPluginContract.PLUGIN_RELEASES_URL),
                            ),
                          )
                        }.onFailure {
                          Toast.makeText(context, "Could not open releases page", Toast.LENGTH_SHORT).show()
                        }
                      }
                      else -> {
                        scope.launch {
                          pluginClient.refreshStatus()
                          Toast.makeText(context, "Plugin status refreshed", Toast.LENGTH_SHORT).show()
                        }
                      }
                    }
                  },
                )
              }

              if (pluginStatus is PluginStatus.NotInstalled) {
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text("Install Media Plugin") },
                    summary = {
                      Text(
                        text = "Opens GitHub Releases to download & install the companion APK",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.FileDownload,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    },
                    onClick = {
                      runCatching {
                        context.startActivity(
                          Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse(MediaExtractorPluginContract.PLUGIN_RELEASES_URL),
                          ),
                        )
                      }.onFailure {
                        Toast.makeText(context, "Could not open releases page", Toast.LENGTH_SHORT).show()
                      }
                    },
                  )
                }
              }

              if (pluginStatus is PluginStatus.Unresponsive) {
                val unresponsivePkg = (pluginStatus as PluginStatus.Unresponsive).packageName
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text("Fix timeout: Open Plugin App Info") },
                    summary = {
                      Text(
                        text = "Tip: On Xiaomi/MIUI/HyperOS, Oppo, Vivo, or Samsung, set Battery to No restrictions and turn ON Autostart for HorizonPlayer Media Plugin, then tap status above to retry.",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    },
                    onClick = {
                      runCatching {
                        context.startActivity(
                          Intent(
                            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$unresponsivePkg"),
                          ),
                        )
                      }.onFailure {
                        Toast.makeText(context, "Could not open app settings", Toast.LENGTH_SHORT).show()
                      }
                    },
                  )
                }
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text("Uninstall Media Plugin") },
                    summary = {
                      Text(
                        text = "Removes $unresponsivePkg if you want to reinstall a fresh copy",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                    },
                    onClick = {
                      runCatching {
                        context.startActivity(
                          Intent(Intent.ACTION_DELETE, Uri.parse("package:$unresponsivePkg")),
                        )
                      }.onFailure {
                        Toast.makeText(context, "Could not launch uninstall prompt", Toast.LENGTH_SHORT).show()
                      }
                    },
                  )
                }
              }

              if (pluginStatus is PluginStatus.Installed) {
                val installedPkg = (pluginStatus as PluginStatus.Installed).packageName
                PreferenceDivider()
                SwitchPreference(
                  value = pluginEnabled,
                  onValueChange = { enabled ->
                    downloadPreferences.mediaExtractorPluginEnabled.set(enabled)
                    Toast.makeText(
                      context,
                      if (enabled) "Media Plugin enabled" else "Media Plugin paused (using built-in resolver)",
                      Toast.LENGTH_SHORT,
                    ).show()
                  },
                  title = { Text("Use plugin for social downloads") },
                  summary = {
                    Text(
                      text = "Disable anytime without uninstalling to fall back to the built-in lightweight resolver",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                )
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text(if (isUpdatingPlugin) "Updating yt-dlp..." else "Update yt-dlp engine") },
                    summary = {
                      Text(
                        text =
                          if (isUpdatingPlugin) {
                            "Checking for updates — please wait (first run may take up to 1–2 min)"
                          } else {
                            "Checks for latest yt-dlp extractor updates. If it times out, enable Autostart & set Battery to No restrictions for the plugin."
                          },
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Refresh,
                        contentDescription = null,
                        tint =
                          if (isUpdatingPlugin) MaterialTheme.colorScheme.onSurfaceVariant
                          else MaterialTheme.colorScheme.primary,
                      )
                    },
                    enabled = !isUpdatingPlugin,
                    onClick = {
                      if (isUpdatingPlugin) return@Preference
                      isUpdatingPlugin = true
                      scope.launch {
                        pluginClient.updateEngine().onSuccess { ver ->
                          Toast.makeText(context, "yt-dlp updated: $ver", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                          Toast.makeText(context, err.message ?: "Update failed", Toast.LENGTH_LONG).show()
                        }
                        isUpdatingPlugin = false
                      }
                    },
                  )
                }
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text("Uninstall Media Plugin") },
                    summary = {
                      Text(
                        text = "Removes $installedPkg and frees its storage completely",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                    },
                    onClick = {
                      runCatching {
                        context.startActivity(
                          Intent(Intent.ACTION_DELETE, Uri.parse("package:$installedPkg")),
                        )
                      }.onFailure {
                        Toast.makeText(context, "Could not launch uninstall prompt", Toast.LENGTH_SHORT).show()
                      }
                    },
                  )
                }
              }

              if (pluginStatus is PluginStatus.SignatureMismatch) {
                val mismatchPkg = (pluginStatus as PluginStatus.SignatureMismatch).packageName
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text("Uninstall mismatched plugin") },
                    summary = {
                      Text(
                        text = "Remove $mismatchPkg and install the matching signed plugin APK",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                      )
                    },
                    onClick = {
                      runCatching {
                        context.startActivity(
                          Intent(Intent.ACTION_DELETE, Uri.parse("package:$mismatchPkg")),
                        )
                      }.onFailure {
                        Toast.makeText(context, "Could not launch uninstall prompt", Toast.LENGTH_SHORT).show()
                      }
                    },
                  )
                }
              }
            }
          }

          // 4. Downloads Manager Shortcut
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Last,
              title = "Downloads Manager",
            )
          }
          item {
            PreferenceCard {
              ExpressivePreferenceItem {
                Preference(
                  title = { Text("$activeDownloadsCount active • ${formatDownloadBytes(savedDownloadsBytes)} saved") },
                  summary = {
                    Text(
                      text = "Parallel downloader: $downloadPartsCount parts — open active queue, completed files & controls",
                      color = MaterialTheme.colorScheme.outline,
                    )
                  },
                  icon = {
                    Icon(
                      Icons.RoundedFilled.FileDownload,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                    )
                  },
                  onClick = { backStack.navigateTo(DownloadsScreen) },
                )
              }

              if (clearableDownloads.isNotEmpty()) {
                PreferenceDivider()
                ExpressivePreferenceItem {
                  Preference(
                    title = { Text("Clear done (${clearableDownloads.size})") },
                    summary = {
                      Text(
                        text = "Removes completed and cancelled items from the list without deleting files from storage",
                        color = MaterialTheme.colorScheme.outline,
                      )
                    },
                    icon = {
                      Icon(
                        Icons.RoundedFilled.Clear,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                      )
                    },
                    onClick = {
                      clearableDownloads.forEach { downloadManager.remove(it, deleteFile = false) }
                      Toast.makeText(context, "Cleared ${clearableDownloads.size} item(s)", Toast.LENGTH_SHORT).show()
                    },
                  )
                }
              }
            }
          }
        }
      }
    }

    if (showExtractorApiDialog) {
      AlertDialog(
        onDismissRequest = { showExtractorApiDialog = false },
        title = { Text("Video extractor API") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              "Paste a Cobalt-compatible API endpoint URL (e.g. https://your-instance.example). Leave empty to use the built-in public link resolver.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
              value = extractorApiDraft,
              onValueChange = { extractorApiDraft = it },
              singleLine = true,
              placeholder = { Text("https://api.example.com") },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        },
        confirmButton = {
          TextButton(
            onClick = {
              downloadPreferences.socialExtractorApiUrl.set(extractorApiDraft.trim())
              showExtractorApiDialog = false
            },
          ) {
            Text("Save")
          }
        },
        dismissButton = {
          Row {
            if (socialExtractorApiUrl.isNotBlank()) {
              TextButton(
                onClick = {
                  downloadPreferences.socialExtractorApiUrl.set("")
                  extractorApiDraft = ""
                  showExtractorApiDialog = false
                },
              ) {
                Text(stringResource(R.string.generic_clear))
              }
            }
            TextButton(onClick = { showExtractorApiDialog = false }) {
              Text(stringResource(R.string.generic_cancel))
            }
          }
        },
      )
    }
  }
}
