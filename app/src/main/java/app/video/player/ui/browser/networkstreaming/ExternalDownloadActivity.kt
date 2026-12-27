/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import app.video.player.domain.download.AppDownloadManager
import app.video.player.domain.download.DownloadMetadata
import app.video.player.domain.download.DownloadSources
import app.video.player.domain.download.MediaUrlClassifier
import app.video.player.domain.download.SocialMediaLinkResolver
import app.video.player.domain.plugin.MediaExtractorPluginClient
import app.video.player.domain.plugin.PluginStatus
import app.video.player.preferences.DownloadPreferences
import app.video.player.utils.media.HttpUtils
import app.video.player.utils.media.SharedUrlExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * Lightweight headless receiver registered for external browser "Download with…" pickers
 * (`ACTION_VIEW` for HTTP/HTTPS download MIME types) and Android Share sheets
 * (`ACTION_SEND` `text/plain`). Immediately hands the link to HorizonPlayer's parallel
 * downloader or companion yt-dlp plugin without interrupting the user's browser session.
 */
class ExternalDownloadActivity : Activity() {
  private val appDownloadManager: AppDownloadManager by inject()
  private val socialLinkResolver: SocialMediaLinkResolver by inject()
  private val pluginClient: MediaExtractorPluginClient by inject()
  private val downloadPreferences: DownloadPreferences by inject()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    val extractedUrl = extractUrlFromIntent(intent)
    if (extractedUrl.isNullOrBlank()) {
      Toast.makeText(this, "No downloadable link found", Toast.LENGTH_SHORT).show()
      finish()
      return
    }
    val explicitTitle =
      intent?.getStringExtra(Intent.EXTRA_TITLE)
        ?: intent?.getStringExtra(Intent.EXTRA_SUBJECT)
        ?: intent?.getStringExtra("title")
        ?: intent?.getStringExtra("filename")
    val headers = extractHeadersFromIntent(intent)
    val appCtx = applicationContext

    Toast.makeText(appCtx, "Queued in HorizonPlayer Downloader", Toast.LENGTH_SHORT).show()

    backgroundScope.launch {
      dispatchDownload(
        url = extractedUrl,
        explicitTitle = explicitTitle,
        headers = headers,
        appCtx = appCtx,
      )
    }
    finish()
  }

  private suspend fun dispatchDownload(
    url: String,
    explicitTitle: String?,
    headers: Map<String, String>,
    appCtx: android.content.Context,
  ) {
    val trimmed = url.trim()
    val label = socialLinkResolver.detectPlatform(trimmed) ?: "video"
    val directory = appDownloadManager.locations.linksDir()

    val installedPkg = pluginClient.findInstalledPackage()
    val pluginReady =
      downloadPreferences.mediaExtractorPluginEnabled.get() &&
        installedPkg != null &&
        pluginClient.status.value !is PluginStatus.Unresponsive &&
        pluginClient.isSignatureTrusted(installedPkg)

    suspend fun runResolverFallback() {
      socialLinkResolver.resolve(trimmed).onSuccess { social ->
        val title = explicitTitle?.takeIf { it.isNotBlank() } ?: social.title
        val meta =
          DownloadMetadata(
            source = DownloadSources.LINK,
            title = title,
            sourceUrl = trimmed,
          )
        val mergedHeaders = social.headers + headers
        if (!social.audioUrl.isNullOrBlank() && !MediaUrlClassifier.isManifestUrl(social.streamUrl)) {
          appDownloadManager.enqueueMuxedVideoAndAudio(
            videoUrl = social.streamUrl,
            audioUrl = social.audioUrl,
            directory = directory,
            fileName = social.suggestedFileName,
            meta = meta,
            headers = mergedHeaders,
            alternateVideoUrls = social.alternateVideoUrls,
          )
        } else if (!MediaUrlClassifier.isManifestUrl(social.streamUrl)) {
          appDownloadManager.enqueueVideo(
            url = social.streamUrl,
            directory = directory,
            fileName = social.suggestedFileName,
            meta = meta,
            headers = mergedHeaders,
          )
        } else {
          showToastMain(appCtx, "Open link inside HorizonPlayer to stream HLS/DASH")
        }
      }.onFailure { err ->
        Log.e(TAG, "External download resolve failed for $trimmed", err)
        showToastMain(appCtx, err.message ?: "Could not extract downloadable file")
      }
    }

    // Fast-path plain direct files (MP4/MKV/WEBM/ZIP/APK/etc.) straight into the multi-part HTTP queue.
    if (!socialLinkResolver.isSocialLink(trimmed) && !MediaUrlClassifier.isManifestUrl(trimmed)) {
      val resolved = runCatching { HttpUtils.resolveDirectStreamUrl(trimmed) }.getOrNull()
      val candidateUrl = resolved?.streamUrl ?: trimmed
      val pathLower = runCatching { Uri.parse(candidateUrl).path?.lowercase().orEmpty() }.getOrDefault("")
      val isManifest = MediaUrlClassifier.isManifestUrl(candidateUrl)
      val hasDirectExt = DIRECT_DOWNLOAD_EXTENSIONS.any { pathLower.endsWith(it) }
      val isDirect = !isManifest && (resolved?.isConfirmedDirect == true || hasDirectExt || candidateUrl != trimmed)
      if (isDirect) {
        val rawTitle = explicitTitle?.takeIf { it.isNotBlank() } ?: resolved?.title ?: Uri.parse(candidateUrl).lastPathSegment
        val urlExt = pathLower.substringAfterLast('.', "").takeIf { ".$it" in DIRECT_DOWNLOAD_EXTENSIONS }
        val baseFileName =
          SocialMediaLinkResolver.buildSafeFileName(rawTitle ?: "download", candidateUrl)
        val fileName =
          if (!urlExt.isNullOrBlank() && !baseFileName.endsWith(".$urlExt", ignoreCase = true)) {
            "${baseFileName.substringBeforeLast('.')}.$urlExt"
          } else {
            baseFileName
          }
        val cleanTitle = rawTitle?.substringBeforeLast('.')?.takeIf { it.isNotBlank() } ?: fileName.substringBeforeLast('.')
        appDownloadManager.enqueueVideo(
          url = candidateUrl,
          directory = directory,
          fileName = fileName,
          meta =
            DownloadMetadata(
              source = DownloadSources.LINK,
              title = cleanTitle,
              sourceUrl = trimmed,
            ),
          headers = headers,
        )
        return
      }
    }

    // Universal yt-dlp + FFmpeg path for webpages, HLS/DASH manifests & social platforms.
    if (pluginReady) {
      appDownloadManager.enqueuePluginDownload(
        url = trimmed,
        directory = directory,
        title = explicitTitle?.takeIf { it.isNotBlank() } ?: "$label video",
        pluginClient = pluginClient,
        sourceUrl = trimmed,
        onFallback = { reason ->
          Log.e(TAG, "External plugin download fallback for $trimmed: $reason")
          backgroundScope.launch { runResolverFallback() }
        },
      )
    } else {
      runResolverFallback()
    }
  }

  private fun extractUrlFromIntent(src: Intent?): String? {
    if (src == null) return null
    val dataUrl = src.data?.toString()?.trim()?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    if (dataUrl != null) return dataUrl
    val shared = src.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
    return SharedUrlExtractor.firstWebUrl(shared)
      ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
  }

  private fun extractHeadersFromIntent(src: Intent?): Map<String, String> {
    if (src == null) return emptyMap()
    return buildMap {
      src.getStringExtra("referer")?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
      src.getStringExtra("Referer")?.takeIf { it.isNotBlank() }?.let { put("Referer", it) }
      src.getStringExtra("android.intent.extra.REFERRER_NAME")?.takeIf { it.startsWith("http", true) }?.let {
        putIfAbsent("Referer", it)
      }
      src.getStringExtra("user_agent")?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
      src.getStringExtra("User-Agent")?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
      src.getStringExtra("cookie")?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
      src.getStringExtra("Cookie")?.takeIf { it.isNotBlank() }?.let { put("Cookie", it) }
      @Suppress("DEPRECATION")
      val headersBundle = src.getBundleExtra("headers") ?: src.getBundleExtra("extra_headers")
      headersBundle?.keySet()?.forEach { key ->
        headersBundle.getString(key)?.takeIf { it.isNotBlank() }?.let { put(key, it) }
      }
    }
  }

  private fun showToastMain(ctx: android.content.Context, msg: String) {
    android.os.Handler(android.os.Looper.getMainLooper()).post {
      Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }
  }

  companion object {
    private const val TAG = "ExternalDownload"
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val DIRECT_DOWNLOAD_EXTENSIONS =
      setOf(
        ".mp4", ".m4v", ".mkv", ".webm", ".mov", ".avi", ".flv", ".wmv", ".3gp", ".ts", ".m2ts",
        ".m4a", ".mp3", ".aac", ".opus", ".ogg", ".oga", ".flac", ".wav", ".amr",
        ".zip", ".rar", ".7z", ".tar", ".gz", ".tgz",
        ".apk", ".xapk", ".apkm",
        ".pdf", ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".txt", ".csv", ".json", ".xml", ".epub",
        ".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg", ".heic",
        ".iso", ".bin",
      )
  }
}
