/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.plugin

/**
 * Shared Messenger/Bundle IPC contract between HorizonPlayer and the optional
 * companion Media Extractor Plugin APK (`video.music.player.mediaplugin`).
 *
 * Keeping the runtime in a separate companion APK adds +0 MB to HorizonPlayer
 * and complies with Android 10–16 W^X native binary execution policies.
 */
object MediaExtractorPluginContract {
  const val PLUGIN_PACKAGE = "video.music.player.mediaplugin"
  const val PLUGIN_PACKAGE_DEBUG = "video.music.player.mediaplugin.debug"
  const val PLUGIN_SERVICE_ACTION = "video.music.player.action.MEDIA_EXTRACTOR_PLUGIN"
  const val PLUGIN_RELEASES_URL = "https://github.com/Krishna1998/mpvHz-Player/releases"

  const val MSG_GET_INFO = 1
  const val MSG_INFO_RESULT = 2

  const val MSG_RESOLVE_URL = 10
  const val MSG_RESOLVE_RESULT = 11

  const val MSG_DOWNLOAD = 20
  const val MSG_DOWNLOAD_PROGRESS = 21
  const val MSG_DOWNLOAD_DONE = 22
  const val MSG_CANCEL_DOWNLOAD = 23

  const val MSG_UPDATE_ENGINE = 30
  const val MSG_UPDATE_RESULT = 31

  const val KEY_REQUEST_ID = "request_id"
  const val KEY_URL = "url"
  const val KEY_COOKIES_TXT = "cookies_txt"
  const val KEY_OUTPUT_DIR = "output_dir"
  const val KEY_FILE_NAME = "file_name"
  const val KEY_FORMAT_SELECTOR = "format_selector"
  const val KEY_REFERER = "referer"
  const val KEY_USER_AGENT = "user_agent"
  const val KEY_CONCURRENT_FRAGMENTS = "concurrent_fragments"
  const val KEY_RATE_LIMIT_KBPS = "rate_limit_kbps"

  const val KEY_OK = "ok"
  const val KEY_ERROR = "error"
  const val KEY_PLUGIN_VERSION = "plugin_version"
  const val KEY_YTDLP_VERSION = "ytdlp_version"
  const val KEY_HAS_FFMPEG = "has_ffmpeg"
  const val KEY_TITLE = "title"
  const val KEY_STREAM_URL = "stream_url"
  const val KEY_AUDIO_URL = "audio_url"
  const val KEY_QUALITIES_JSON = "qualities_json"
  const val KEY_EXT = "ext"
  const val KEY_HEADERS_JSON = "headers_json"
  const val KEY_OUTPUT_PATH = "output_path"
  const val KEY_OUTPUT_PFD = "output_pfd"
  const val KEY_PROGRESS = "progress"
  const val KEY_STATUS_LINE = "status_line"
}

sealed class PluginStatus {
  data object NotInstalled : PluginStatus()

  data class SignatureMismatch(
    val packageName: String,
  ) : PluginStatus()

  data class Unresponsive(
    val packageName: String,
    val reason: String,
  ) : PluginStatus()

  data class Installed(
    val packageName: String,
    val pluginVersion: String,
    val ytdlpVersion: String,
    val hasFfmpeg: Boolean,
  ) : PluginStatus()
}

data class PluginQualityOption(
  val label: String,
  val streamUrl: String,
  val audioUrl: String? = null,
  val height: Int = 0,
  val ext: String = "mp4",
  val isAudioOnly: Boolean = false,
)

data class PluginResolvedMedia(
  val streamUrl: String,
  val title: String,
  val ext: String,
  val headers: Map<String, String> = emptyMap(),
  val audioUrl: String? = null,
  val qualities: List<PluginQualityOption> = emptyList(),
)
