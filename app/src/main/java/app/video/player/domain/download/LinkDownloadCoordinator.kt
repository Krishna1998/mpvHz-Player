/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.domain.download

import android.net.Uri
import app.video.player.BuildConfig
import app.video.player.ui.player.ytdlp.YtdlpManager
import app.video.player.utils.media.HttpUtils

/**
 * Routes a link download to the right engine: plain HTTP(S) files go through the
 * queue-based engine, while HLS/DASH manifests and extractor sites (YouTube, ...)
 * go through the bundled yt-dlp runtime which muxes segments into a single file.
 */
class LinkDownloadCoordinator(
  private val downloadManager: AppDownloadManager,
  private val ytdlpEngine: YtdlpDownloadEngine,
) {
  enum class Route { DIRECT, YTDLP, UNSUPPORTED }

  fun routeFor(
    url: String,
    forceDirect: Boolean = false,
  ): Route {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return Route.UNSUPPORTED
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return Route.UNSUPPORTED
    val path = uri.path?.lowercase().orEmpty()
    return when {
      !BuildConfig.ENABLE_YTDLP ->
        if (path.endsWith(".m3u8") || path.endsWith(".mpd")) {
          Route.UNSUPPORTED
        } else if (forceDirect || HttpUtils.isDirectMediaUrl(uri)) {
          Route.DIRECT
        } else {
          Route.UNSUPPORTED
        }
      // Manifests play directly in mpv but need yt-dlp to be downloaded as one file.
      path.endsWith(".m3u8") || path.endsWith(".mpd") -> Route.YTDLP
      YtdlpManager.requiresYtdlp(url) -> Route.YTDLP
      else -> Route.DIRECT
    }
  }

  /** Queues the link; returns the chosen route or UNSUPPORTED when nothing was queued. */
  fun enqueue(
    url: String,
    title: String?,
    forceDirect: Boolean = false,
    sourceUrl: String? = null,
  ): Route {
    val route = routeFor(url, forceDirect = forceDirect)
    val directory = downloadManager.locations.linksDir()
    val fileName = resolveFileName(url, title)
    val displayTitle = title?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')

    when (route) {
      Route.DIRECT -> {
        downloadManager.enqueueVideo(
          url = url,
          directory = directory,
          fileName = fileName,
          meta =
            DownloadMetadata(
              source = DownloadSources.LINK,
              title = displayTitle,
              sourceUrl = sourceUrl ?: url,
            ),
        )
      }
      Route.YTDLP -> {
        val isYouTube = runCatching { HttpUtils.isYouTubeUrl(Uri.parse(url)) }.getOrDefault(false)
        ytdlpEngine.enqueue(
          url = url,
          title = displayTitle,
          directory = directory,
          formatSelector = YOUTUBE_DOWNLOAD_FORMAT.takeIf { isYouTube },
          mergeSeparateStreams = isYouTube,
        )
      }
      Route.UNSUPPORTED -> {}
    }
    return route
  }

  companion object {
    private const val YOUTUBE_DOWNLOAD_FORMAT =
      "bestvideo[vcodec^=avc1]/bestvideo,bestaudio[ext=m4a]/bestaudio"
    private val KNOWN_MEDIA_EXTENSIONS =
      setOf(
        "mp4",
        "mkv",
        "webm",
        "mov",
        "avi",
        "m4v",
        "flv",
        "wmv",
        "ts",
        "m2ts",
        "3gp",
        "m4a",
        "mp3",
        "flac",
        "aac",
        "ogg",
        "opus",
        "wav",
      )
    private val MEDIA_EXTENSION_REGEX = Regex("""\.[a-z0-9]{2,5}$""", RegexOption.IGNORE_CASE)

    fun resolveFileName(
      url: String,
      title: String?,
    ): String {
      val cleanTitle =
        title
          ?.trim()
          ?.takeIf { it.isNotBlank() }
          ?.let(DownloadLocations::sanitizeName)
      if (!cleanTitle.isNullOrBlank()) {
        val ext = cleanTitle.substringAfterLast('.', "").lowercase()
        if (ext in KNOWN_MEDIA_EXTENSIONS) return cleanTitle
        val urlExt =
          runCatching { Uri.parse(url).lastPathSegment }
            .getOrNull()
            ?.substringAfterLast('.', "")
            ?.lowercase()
            ?.takeIf { it in KNOWN_MEDIA_EXTENSIONS }
        return "$cleanTitle.${urlExt ?: "mp4"}"
      }
      return fileNameFromUrl(url)
    }

    fun fileNameFromUrl(url: String): String {
      val lastSegment =
        runCatching { Uri.parse(url).lastPathSegment }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
          ?: "download"
      val sanitized = DownloadLocations.sanitizeName(Uri.decode(lastSegment))
      return if (MEDIA_EXTENSION_REGEX.containsMatchIn(sanitized)) sanitized else "$sanitized.mp4"
    }
  }
}
