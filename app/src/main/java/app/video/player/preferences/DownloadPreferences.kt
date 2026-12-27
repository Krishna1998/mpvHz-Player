/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.preferences

import app.video.player.preferences.preference.PreferenceStore

class DownloadPreferences(
  preferenceStore: PreferenceStore,
) {
  /** Persisted SAF tree URI of the user-picked download folder; blank = app-private default. */
  val downloadLocationTreeUri = preferenceStore.getString("download_location_tree_uri", "")

  /** Resolved filesystem path of the picked folder, cached for display and fast reuse. */
  val downloadLocationPath = preferenceStore.getString("download_location_path", "")

  /** Child directory under [downloadLocationTreeUri], blank when the picked tree itself is the target. */
  val downloadLocationChildName = preferenceStore.getString("download_location_child_name", "")

  /** Optional Cobalt-compatible API base URL for social video extraction (empty = built-in resolver only). */
  val socialExtractorApiUrl = preferenceStore.getString("social_extractor_api_url", "")

  /** Parallel HTTP Range segments for direct video downloads (1–32, similar to 1DM). */
  val downloadPartsCount = preferenceStore.getInt("download_parts_count", 8)

  /** Max simultaneous active downloads (1–5, IDM/1DM-style multi-task queue). */
  val maxConcurrentDownloads = preferenceStore.getInt("max_concurrent_downloads", 2)

  /** Shared bandwidth cap in KB/s (0 = Unlimited). */
  val downloadSpeedLimitKbps = preferenceStore.getInt("download_speed_limit_kbps", 0)

  /** Hold queued direct downloads when not connected to Wi-Fi. */
  val downloadWifiOnly = preferenceStore.getBoolean("download_wifi_only", false)

  /** Automatically retry transient network drops/timeouts (up to 3 times with backoff). */
  val downloadAutoRetry = preferenceStore.getBoolean("download_auto_retry", true)

  /** Whether to use the optional companion Media Extractor Plugin APK when installed & verified. */
  val mediaExtractorPluginEnabled = preferenceStore.getBoolean("media_extractor_plugin_enabled", true)

  /** Built-in browser: universal ad/tracker/betting blocker toggle. */
  val browserAdBlockEnabled = preferenceStore.getBoolean("browser_adblock_enabled", true)

  /** Built-in browser: block popup windows and spam redirects. */
  val browserPopupBlockEnabled = preferenceStore.getBoolean("browser_popup_block_enabled", true)

  /** Built-in browser: inject lightweight CSS to hide ad banners/overlays. */
  val browserCosmeticBlockEnabled = preferenceStore.getBoolean("browser_cosmetic_block_enabled", true)

  /** Built-in browser: desktop user-agent mode. */
  val browserDesktopMode = preferenceStore.getBoolean("browser_desktop_mode", false)

  /** Built-in browser: newline/comma-separated custom blocked domains or URL keywords. */
  val browserCustomBlocklist = preferenceStore.getString("browser_custom_blocklist", "")

  /** Built-in browser: newline/comma-separated allowlisted hosts where ad-blocking is paused. */
  val browserAllowlist = preferenceStore.getString("browser_allowlist", "")

  /** Built-in browser: optional remote hosts/EasyList filter list URL. */
  val browserFilterListUrl = preferenceStore.getString("browser_filter_list_url", "")

  /** Built-in browser: enabled preset uBlock Origin / EasyList filter IDs (comma-separated). */
  val browserEnabledFilterPresets =
    preferenceStore.getString(
      "browser_enabled_filter_presets",
      "ubo_filters,ubo_privacy,ubo_badware,easylist,easyprivacy,adguard_sdns",
    )

  /** Built-in browser: epoch millis of the last successful uBlock/EasyList sync. */
  val browserFiltersLastSyncMs = preferenceStore.getLong("browser_filters_last_sync_ms", 0L)

  /** Built-in browser: last visited URL for session restoration across app restarts. */
  val browserLastUrl = preferenceStore.getString("browser_last_url", "")
}
