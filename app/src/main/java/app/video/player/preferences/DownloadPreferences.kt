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

  /** Whether to use the optional companion Media Extractor Plugin APK when installed & verified. */
  val mediaExtractorPluginEnabled = preferenceStore.getBoolean("media_extractor_plugin_enabled", true)
}
