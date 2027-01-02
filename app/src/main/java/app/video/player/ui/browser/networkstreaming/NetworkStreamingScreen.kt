/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.networkstreaming

import app.video.player.presentation.components.AppDropdownMenu
import app.video.player.presentation.components.AppDropdownMenuItem
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground

import android.content.Context
import android.content.Intent
import android.net.Uri
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import androidx.compose.animation.AnimatedVisibility
import app.video.player.ui.browser.components.mediaItemMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import app.video.player.presentation.components.AppTextField as OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.video.player.R
import app.video.player.database.entities.NetworkStreamEntryEntity
import app.video.player.database.repository.NetworkStreamEntryRepository
import app.video.player.domain.network.ConnectionStatus
import app.video.player.domain.network.NetworkConnection
import app.video.player.preferences.BrowserPreferences
import app.video.player.preferences.YtdlPreferences
import app.video.player.preferences.NetworkBookmarkPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.repository.wyzie.WyzieSearchRepository
import app.video.player.utils.media.MediaInfoParser
import app.video.player.ui.browser.cards.NetworkConnectionCard
import app.video.player.ui.browser.components.BrowserTopBar
import app.video.player.ui.browser.components.LocalBrowserTopBarContentPadding
import app.video.player.ui.browser.components.ProvideBrowserTopBarBackdrop
import app.video.player.ui.browser.components.withoutTop
import app.video.player.ui.browser.dialogs.AddConnectionSheet
import app.video.player.ui.browser.dialogs.EditConnectionSheet
import app.video.player.ui.browser.dialogs.RenameDialog
import app.video.player.ui.components.InlineSearchBar
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.PlaybackIdentity
import app.video.player.ui.player.PlaybackItem
import app.video.player.ui.player.PlayerActivity
import app.video.player.ui.player.PreparedPlaybackLaunchStore
import app.video.player.ui.player.ytdlp.YtdlpInstallPromptDialog
import app.video.player.ui.player.ytdlp.YtdlpInstallProgressDialog
import app.video.player.ui.player.ytdlp.YtdlpManager
import app.video.player.ui.preferences.PreferencesScreen
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.navigateTo
import app.video.player.ui.utils.popSafely
import app.video.player.utils.media.SharedUrlExtractor
import app.video.player.utils.media.MediaUtils
import app.video.player.utils.media.HttpUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject


@Serializable
object NetworkStreamingScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    Content(null)
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  fun Content(providedViewModel: NetworkStreamingViewModel? = null) {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val viewModel: NetworkStreamingViewModel =
      providedViewModel ?: viewModel(factory = NetworkStreamingViewModel.factory(context.applicationContext as android.app.Application))
    val ytdlPreferences = koinInject<YtdlPreferences>()
    val bookmarkPreferences = koinInject<NetworkBookmarkPreferences>()
    val downloadPreferences = koinInject<app.video.player.preferences.DownloadPreferences>()
    val linkDownloadCoordinator = koinInject<app.video.player.domain.download.LinkDownloadCoordinator>()
    val appDownloadManager = koinInject<app.video.player.domain.download.AppDownloadManager>()
    val socialLinkResolver = koinInject<app.video.player.domain.download.SocialMediaLinkResolver>()
    val pluginClient = koinInject<app.video.player.domain.plugin.MediaExtractorPluginClient>()
    val youTubeRepository = koinInject<app.video.player.data.youtube.YouTubeRepository>()
    val youTubeDownloadHelper = koinInject<app.video.player.data.youtube.YouTubeDownloadHelper>()
    val downloadsList by appDownloadManager.downloads.collectAsState()
    val downloadPartsCount by downloadPreferences.downloadPartsCount.collectAsState()
    val activeDownloadsCount =
      remember(downloadsList) {
        downloadsList.count {
          it.status == app.video.player.domain.download.AppDownloadStatus.RUNNING ||
            it.status == app.video.player.domain.download.AppDownloadStatus.QUEUED
        }
      }
    val subPagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = 0, pageCount = { 2 })
    val subCatAutoHide = app.video.player.ui.browser.components.rememberSubCategoryAutoHideState()
    val connections by viewModel.connections.collectAsState()
    val folderBookmarks by bookmarkPreferences.bookmarks.collectAsState()
    val connectionStatuses by viewModel.connectionStatuses.collectAsState()
    val recentLinks by viewModel.recentLinks.collectAsState()
    var renamingEntry by remember { mutableStateOf<NetworkStreamEntryEntity?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var editingConnection by remember { mutableStateOf<NetworkConnection?>(null) }
    val coroutineScope = rememberCoroutineScope()
    val navigationHaptics = app.video.player.ui.utils.rememberAppHaptics()

    // yt-dlp install gate for the "paste link -> Play" flow: instead of silently installing
    // yt-dlp in the background while the player buffers on first use, we ask up front.
    var pendingYtdlpUrl by remember { mutableStateOf<String?>(null) }
    var showYtdlpInstallPrompt by remember { mutableStateOf(false) }
    var showYtdlpInstallProgress by remember { mutableStateOf(false) }
    var ytdlpInstallLastLog by remember { mutableStateOf("") }
    var ytdlpInstallError by remember { mutableStateOf<String?>(null) }
    var ytdlpInstallJob by remember { mutableStateOf<Job?>(null) }
    var linkPlaybackJob by remember { mutableStateOf<Job?>(null) }
    var linkDownloadJob by remember { mutableStateOf<Job?>(null) }
    var showPartsDialog by remember { mutableStateOf(false) }
    var showWebSniffer by remember { mutableStateOf(false) }
    var webSnifferInitialUrl by remember { mutableStateOf("") }
    var webSnifferRefreshTarget by remember { mutableStateOf<app.video.player.domain.download.AppDownload?>(null) }

    fun openBrowserTab(
      url: String = "",
      refreshTarget: app.video.player.domain.download.AppDownload? = null,
    ) {
      webSnifferRefreshTarget = refreshTarget
      webSnifferInitialUrl = url
      showWebSniffer = true
    }

    data class StreamQualityChoice(
      val label: String,
      val streamUrl: String,
      val audioUrl: String? = null,
      val headers: Map<String, String> = emptyMap(),
      val height: Int = 0,
      val isAudioOnly: Boolean = false,
      val isHls: Boolean = false,
    )
    var streamPickerTitle by remember { mutableStateOf("") }
    var streamPickerSourceUrl by remember { mutableStateOf("") }
    var streamPickerChoices by remember { mutableStateOf<List<StreamQualityChoice>>(emptyList()) }
    var streamPickerOnClear by remember { mutableStateOf<(() -> Unit)?>(null) }
    var streamPickerIsDownload by remember { mutableStateOf(false) }
    var streamPickerFileName by remember { mutableStateOf("") }

    // YouTube Download Quality Picker state
    var ytPickerVideo by remember { mutableStateOf<app.video.player.data.youtube.YouTubeVideoItem?>(null) }
    var ytPickerQualities by remember { mutableStateOf<List<app.video.player.data.youtube.YouTubeQualityOption>>(emptyList()) }
    var ytPickerCaptions by remember { mutableStateOf<List<app.video.player.data.youtube.YouTubeCaptionTrack>>(emptyList()) }
    var ytPickerLoading by remember { mutableStateOf(false) }
    var ytPickerError by remember { mutableStateOf<String?>(null) }
    var ytPickerSourceUrl by remember { mutableStateOf("") }
    var ytPickerOnClear by remember { mutableStateOf<(() -> Unit)?>(null) }
    var ytPickerJob by remember { mutableStateOf<Job?>(null) }

    fun closeYouTubePicker() {
      ytPickerJob?.cancel()
      ytPickerJob = null
      ytPickerVideo = null
      ytPickerQualities = emptyList()
      ytPickerCaptions = emptyList()
      ytPickerLoading = false
      ytPickerError = null
      ytPickerSourceUrl = ""
      ytPickerOnClear = null
    }

    fun openYouTubeQualityPicker(
      ytId: String,
      sourceUrl: String,
      onSuccessClear: () -> Unit = {},
    ) {
      ytPickerJob?.cancel()
      ytPickerSourceUrl = sourceUrl
      ytPickerOnClear = onSuccessClear
      ytPickerVideo =
        app.video.player.data.youtube.YouTubeVideoItem(
          videoId = ytId,
          title = "Loading YouTube video…",
          channelName = "",
        )
      ytPickerQualities = emptyList()
      ytPickerCaptions = emptyList()
      ytPickerLoading = true
      ytPickerError = null
      ytPickerJob =
        coroutineScope.launch {
          var result = youTubeRepository.resolveStream(ytId, includeMetadata = false, requireDirectStreams = true)
          var resolved = result.getOrNull()
          // Option A: if only HLS (or empty) came back, force a fresh retry once for direct streams.
          if (resolved != null && resolved.qualities.none { !it.isHls }) {
            val retryResult =
              youTubeRepository.resolveStream(
                ytId,
                forceRefresh = true,
                includeMetadata = false,
                requireDirectStreams = true,
              )
            if (retryResult.isSuccess) {
              result = retryResult
              resolved = retryResult.getOrNull()
            }
          }
          result
            .onSuccess { stream ->
              val direct = stream.qualities.filterNot { it.isHls }
              // Option B: fall back to HLS qualities when direct MP4/adaptive formats are unavailable.
              val downloadable = direct.ifEmpty { stream.qualities }
              ytPickerVideo = stream.video
              ytPickerQualities = downloadable
              ytPickerCaptions = stream.captions
              ytPickerLoading = false
              ytPickerError =
                if (downloadable.isEmpty()) {
                  "No downloadable streams found for this video. Try Retry or open in the WebView browser."
                } else {
                  null
                }
            }.onFailure { err ->
              ytPickerLoading = false
              ytPickerError = err.message ?: "Unable to load quality options"
            }
        }
    }

    fun showToast(message: String) {
      app.video.player.ui.components.AppToast
        .makeText(context, message, app.video.player.ui.components.AppToast.LENGTH_SHORT)
        .show()
    }

    fun extractYouTubeVideoId(raw: String): String? =
      Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})""")
        .find(raw.trim())
        ?.groupValues
        ?.getOrNull(1)

    fun playStreamWithOptionalAudio(
      videoUrl: String,
      audioUrl: String?,
      title: String?,
      headers: Map<String, String>?,
      launchSource: String,
      qualities: List<app.video.player.data.youtube.YouTubeQualityOption> = emptyList(),
      selectedQualityLabel: String? = null,
      isAudioOnly: Boolean = false,
    ) {
      val trimmedAudio = audioUrl?.trim()?.takeIf { it.isNotEmpty() && it != videoUrl }
      val hasMultipleQualities = qualities.count { !it.isAudioOnly } > 1
      if (trimmedAudio == null && !hasMultipleQualities && !isAudioOnly) {
        MediaUtils.playFile(
          source = videoUrl,
          context = context,
          launchSource = launchSource,
          title = title,
          headers = headers?.takeIf { it.isNotEmpty() },
        )
        return
      }
      val item =
        PlaybackItem(
          stableId = PlaybackIdentity.forUri(videoUrl),
          originalUri = videoUrl,
          playableUri = videoUrl,
          title = title?.takeIf { it.isNotBlank() },
          mimeType = if (isAudioOnly) "audio/*" else "video/*",
          headers = headers.orEmpty(),
          externalAudioUrl = trimmedAudio,
          youtubeQualities = qualities,
          selectedYoutubeQualityLabel = selectedQualityLabel,
          preferAudioMode = isAudioOnly,
        )
      val token = PreparedPlaybackLaunchStore.stage(items = listOf(item), currentIndex = 0, isExplicitQueue = true)
      val uri = Uri.parse(videoUrl)
      val intent =
        Intent(Intent.ACTION_VIEW, uri).apply {
          setClass(context, PlayerActivity::class.java)
          putExtra("internal_launch", true)
          putExtra("launch_source", launchSource)
          putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_QUEUE, true)
          putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_TOKEN, token)
          putExtra("playlist_index", 0)
          putExtra("is_audio", isAudioOnly)
          title?.takeIf { it.isNotBlank() }?.let { putExtra("title", it) }
          setDataAndType(uri, if (isAudioOnly) "audio/*" else "video/*")
          if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }
      context.startActivity(intent)
    }

    fun proceedToPlay(url: String, onSuccessClear: () -> Unit = {}) {
      if (linkPlaybackJob?.isActive == true || linkDownloadJob?.isActive == true) return
      linkPlaybackJob =
        coroutineScope.launch {
          try {
            val trimmedUrl = url.trim()
            val ytId = if (HttpUtils.isYouTubeUrl(trimmedUrl)) extractYouTubeVideoId(trimmedUrl) else null
            if (!ytId.isNullOrBlank()) {
              youTubeRepository.resolveStream(ytId, includeMetadata = false, requireDirectStreams = false)
                .onSuccess { res ->
                  val choices =
                    res.qualities
                      .filter { it.videoUrl.isNotBlank() }
                      .sortedWith(
                        compareBy<app.video.player.data.youtube.YouTubeQualityOption> { it.isAudioOnly }
                          .thenByDescending { it.height },
                      )
                      .distinctBy { if (it.isAudioOnly) "audio" else "${it.height}p" }
                      .map { q ->
                        val hdrs =
                          buildMap<String, String> {
                            q.userAgent?.takeIf { it.isNotBlank() }?.let { put("User-Agent", it) }
                          }
                        StreamQualityChoice(
                          label = if (q.isAudioOnly) "Audio only · ${q.label}" else q.label,
                          streamUrl = q.videoUrl,
                          audioUrl = q.audioUrl?.takeIf { it.isNotBlank() },
                          headers = hdrs,
                          height = q.height,
                          isAudioOnly = q.isAudioOnly,
                          isHls = q.isHls,
                        )
                      }
                  if (choices.size > 1) {
                    streamPickerIsDownload = false
                    streamPickerTitle = res.video.title
                    streamPickerSourceUrl = trimmedUrl
                    streamPickerChoices = choices
                    streamPickerOnClear = onSuccessClear
                  } else if (choices.size == 1) {
                    val only = choices.first()
                    viewModel.recordSubmittedLink(trimmedUrl, res.video.title)
                    playStreamWithOptionalAudio(
                      videoUrl = only.streamUrl,
                      audioUrl = only.audioUrl,
                      title = res.video.title,
                      headers = only.headers.takeIf { it.isNotEmpty() },
                      launchSource = "network_stream",
                    )
                    onSuccessClear()
                  } else {
                    showToast("No playable YouTube stream found")
                  }
                }.onFailure { err ->
                  showToast(err.message ?: "Unable to resolve YouTube stream")
                }
              return@launch
            }

            if (socialLinkResolver.isSocialLink(trimmedUrl)) {
              socialLinkResolver.resolve(trimmedUrl).onSuccess { social ->
                if (social.qualities.size > 1) {
                  streamPickerIsDownload = false
                  streamPickerTitle = social.title
                  streamPickerSourceUrl = trimmedUrl
                  streamPickerChoices =
                    social.qualities.map { q ->
                      StreamQualityChoice(
                        label = q.label,
                        streamUrl = q.streamUrl,
                        audioUrl = q.audioUrl,
                        headers = social.headers,
                        height = q.height,
                        isAudioOnly = q.isAudioOnly,
                        isHls = q.ext.equals("m3u8", ignoreCase = true) || q.streamUrl.contains(".m3u8", ignoreCase = true),
                      )
                    }
                  streamPickerOnClear = onSuccessClear
                } else {
                  viewModel.recordSubmittedLink(trimmedUrl, social.title)
                  playStreamWithOptionalAudio(
                    videoUrl = social.streamUrl,
                    audioUrl = social.audioUrl,
                    title = social.title,
                    headers = social.headers.takeIf { it.isNotEmpty() },
                    launchSource = "network_stream",
                  )
                  onSuccessClear()
                }
              }.onFailure {
                val platform = socialLinkResolver.detectPlatform(trimmedUrl) ?: "video"
                showToast("Opening $platform in browser — play video to stream")
                openBrowserTab(url = trimmedUrl)
              }
              return@launch
            }

            val resolved = HttpUtils.resolveDirectStreamUrl(trimmedUrl)
            val playableSource = resolved.streamUrl
            val resolvedTitle = resolved.title

            val extractedPlaylist =
              if (YtdlpManager.isPotentialPlaylistUrl(playableSource)) {
                YtdlpManager.extractPlaylist(context, playableSource, ytdlPreferences).getOrNull()
              } else {
                null
              }
            if (extractedPlaylist != null) {
              viewModel.recordSubmittedLink(playableSource, resolvedTitle)
              YtdlpManager.playPlaylist(context, extractedPlaylist, "network_stream")
              onSuccessClear()
              return@launch
            }

            val pathLower = runCatching { Uri.parse(playableSource).path?.lowercase().orEmpty() }.getOrDefault("")
            val isManifest = pathLower.endsWith(".m3u8") || pathLower.endsWith(".mpd")
            val hasDirectExt =
              pathLower.endsWith(".mp4") || pathLower.endsWith(".m4v") || pathLower.endsWith(".mkv") ||
                pathLower.endsWith(".webm") || pathLower.endsWith(".mov") || pathLower.endsWith(".avi") ||
                pathLower.endsWith(".m4a") || pathLower.endsWith(".aac") || pathLower.endsWith(".opus") ||
                pathLower.endsWith(".ogg") || pathLower.endsWith(".mp3") || pathLower.endsWith(".flac")
            val looksDirect =
              isManifest || resolved.isConfirmedDirect || hasDirectExt || playableSource != trimmedUrl

            if (!looksDirect && (trimmedUrl.startsWith("http://", ignoreCase = true) || trimmedUrl.startsWith("https://", ignoreCase = true))) {
              // Fall back to the universal resolver (Cobalt API / yt-dlp plugin / OpenGraph+DASH)
              // so HTML video pages never get handed directly to mpv as "unrecognized file format".
              socialLinkResolver.resolve(trimmedUrl).onSuccess { social ->
                if (social.qualities.size > 1) {
                  streamPickerIsDownload = false
                  streamPickerTitle = social.title
                  streamPickerSourceUrl = trimmedUrl
                  streamPickerChoices =
                    social.qualities.map { q ->
                      StreamQualityChoice(
                        label = q.label,
                        streamUrl = q.streamUrl,
                        audioUrl = q.audioUrl,
                        headers = social.headers,
                        height = q.height,
                        isAudioOnly = q.isAudioOnly,
                        isHls = q.ext.equals("m3u8", ignoreCase = true) || q.streamUrl.contains(".m3u8", ignoreCase = true),
                      )
                    }
                  streamPickerOnClear = onSuccessClear
                } else {
                  viewModel.recordSubmittedLink(trimmedUrl, social.title)
                  playStreamWithOptionalAudio(
                    videoUrl = social.streamUrl,
                    audioUrl = social.audioUrl,
                    title = social.title,
                    headers = social.headers.takeIf { it.isNotEmpty() },
                    launchSource = "network_stream",
                  )
                  onSuccessClear()
                }
              }.onFailure {
                showToast("Opening in browser — play video to stream")
                openBrowserTab(url = trimmedUrl)
              }
              return@launch
            }

            viewModel.recordSubmittedLink(playableSource, resolvedTitle)
            val streamHeaders =
              if (playableSource != trimmedUrl &&
                (playableSource.startsWith("http://", ignoreCase = true) ||
                  playableSource.startsWith("https://", ignoreCase = true))
              ) {
                buildMap<String, String> {
                  put(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36",
                  )
                  if (trimmedUrl.startsWith("http", ignoreCase = true)) put("Referer", trimmedUrl)
                }
              } else {
                null
              }
            MediaUtils.playFile(
              playableSource,
              context,
              "network_stream",
              title = resolvedTitle,
              headers = streamHeaders,
            )
            onSuccessClear()
          } finally {
            linkPlaybackJob = null
          }
        }
    }

    fun isPluginReady(): Boolean {
      val installedPluginPkg = pluginClient.findInstalledPackage() ?: return false
      return downloadPreferences.mediaExtractorPluginEnabled.get() &&
        pluginClient.status.value !is app.video.player.domain.plugin.PluginStatus.Unresponsive &&
        pluginClient.isSignatureTrusted(installedPluginPkg)
    }

    fun downloadLink(url: String, onSuccessClear: () -> Unit = {}) {
      if (linkDownloadJob?.isActive == true || linkPlaybackJob?.isActive == true) return
      val trimmedUrl = url.trim()
      if (!trimmedUrl.startsWith("http://", ignoreCase = true) && !trimmedUrl.startsWith("https://", ignoreCase = true)) {
        showToast("Enter a valid HTTP/HTTPS video link to download")
        return
      }
      linkDownloadJob =
        coroutineScope.launch {
          try {
            val ytId = if (HttpUtils.isYouTubeUrl(trimmedUrl)) extractYouTubeVideoId(trimmedUrl) else null
            if (!ytId.isNullOrBlank()) {
              openYouTubeQualityPicker(ytId, trimmedUrl, onSuccessClear)
              return@launch
            }

            val label = socialLinkResolver.detectPlatform(trimmedUrl) ?: "video"

            suspend fun enqueueResolved(
              social: app.video.player.domain.download.ResolvedSocialMedia,
              allowPluginForManifest: Boolean,
            ): Boolean {
              if (app.video.player.domain.download.MediaUrlClassifier.isManifestUrl(social.streamUrl)) {
                val isHls = app.video.player.domain.download.AppDownloadManager.isHlsUrl(social.streamUrl)
                val isDash = app.video.player.domain.download.AppDownloadManager.isDashUrl(social.streamUrl)
                if (isHls || isDash) {
                  val meta =
                    app.video.player.domain.download.DownloadMetadata(
                      source = app.video.player.domain.download.DownloadSources.LINK,
                      title = social.title.ifBlank { "$label video" },
                      sourceUrl = trimmedUrl,
                    )
                  appDownloadManager.enqueueVideo(
                    url = social.streamUrl,
                    directory = appDownloadManager.locations.linksDir(),
                    fileName = social.suggestedFileName,
                    meta = meta,
                    headers = social.headers,
                  )
                  showToast(
                    if (isHls) "Downloading $label stream (built-in HLS engine)…"
                    else "Downloading $label stream (built-in DASH engine)…",
                  )
                  viewModel.recordSubmittedLink(trimmedUrl, social.title)
                  onSuccessClear()
                  coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                  return true
                }
                if (allowPluginForManifest && isPluginReady()) {
                  showToast("Downloading $label stream via Media Plugin (yt-dlp + FFmpeg)...")
                  appDownloadManager.enqueuePluginDownload(
                    url = trimmedUrl,
                    directory = appDownloadManager.locations.linksDir(),
                    title = social.title.ifBlank { "$label video" },
                    pluginClient = pluginClient,
                    sourceUrl = trimmedUrl,
                    onFallback = { reason ->
                      android.util.Log.e("NetworkStreaming", "Plugin manifest fallback for $label: $reason")
                      showToast("Opening $label in browser — play video to stream/download")
                      openBrowserTab(url = trimmedUrl)
                    },
                  )
                  viewModel.recordSubmittedLink(trimmedUrl, social.title)
                  onSuccessClear()
                  coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                  return true
                }
                return false
              }
              val meta =
                app.video.player.domain.download.DownloadMetadata(
                  source = app.video.player.domain.download.DownloadSources.LINK,
                  title = social.title,
                  sourceUrl = trimmedUrl,
                )
              if (!social.audioUrl.isNullOrBlank()) {
                appDownloadManager.enqueueMuxedVideoAndAudio(
                  videoUrl = social.streamUrl,
                  audioUrl = social.audioUrl,
                  directory = appDownloadManager.locations.linksDir(),
                  fileName = social.suggestedFileName,
                  meta = meta,
                  headers = social.headers,
                  alternateVideoUrls = social.alternateVideoUrls,
                )
                showToast("Downloading & mixing ${social.title} (video + audio)")
              } else {
                appDownloadManager.enqueueVideo(
                  url = social.streamUrl,
                  directory = appDownloadManager.locations.linksDir(),
                  fileName = social.suggestedFileName,
                  meta = meta,
                  headers = social.headers,
                )
                showToast("Downloading ${social.title}")
              }
              viewModel.recordSubmittedLink(trimmedUrl, social.title)
              onSuccessClear()
              return true
            }

            suspend fun runBuiltInDownload(allowManifestPluginRetry: Boolean = false) {
              showToast("Extracting $label...")
              socialLinkResolver.resolve(trimmedUrl).onSuccess { social ->
                if (!enqueueResolved(social, allowPluginForManifest = allowManifestPluginRetry)) {
                  showToast("HLS/DASH stream — install Media Plugin or open in browser to stream")
                  openBrowserTab(url = trimmedUrl)
                }
              }.onFailure {
                showToast("Opening $label in browser — play video to download")
                openBrowserTab(url = trimmedUrl)
              }
            }

            // For non-social links, fast-path plain direct media files (.mp4/.mkv/.webm/etc.) straight
            // to the multi-part HTTP downloader; send everything else through yt-dlp + FFmpeg universally.
            if (!socialLinkResolver.isSocialLink(trimmedUrl)) {
              val resolved = HttpUtils.resolveDirectStreamUrl(trimmedUrl)
              val directUrl = resolved.streamUrl
              val pathLower = runCatching { Uri.parse(directUrl).path?.lowercase().orEmpty() }.getOrDefault("")
              val isManifest = app.video.player.domain.download.MediaUrlClassifier.isManifestUrl(directUrl)
              val hasDirectExt =
                pathLower.endsWith(".mp4") || pathLower.endsWith(".m4v") || pathLower.endsWith(".mkv") ||
                  pathLower.endsWith(".webm") || pathLower.endsWith(".mov") || pathLower.endsWith(".avi") ||
                  pathLower.endsWith(".m4a") || pathLower.endsWith(".aac") || pathLower.endsWith(".opus") ||
                  pathLower.endsWith(".ogg") || pathLower.endsWith(".mp3") || pathLower.endsWith(".flac")
              val isSupportedManifest =
                app.video.player.domain.download.AppDownloadManager.isHlsUrl(directUrl) ||
                  app.video.player.domain.download.AppDownloadManager.isDashUrl(directUrl)
              val looksDirect =
                isSupportedManifest || (!isManifest && (resolved.isConfirmedDirect || hasDirectExt || directUrl != trimmedUrl))
              if (looksDirect) {
                val route =
                  linkDownloadCoordinator.enqueue(
                    url = directUrl,
                    title = resolved.title,
                    forceDirect = resolved.isConfirmedDirect || directUrl != trimmedUrl,
                    sourceUrl = trimmedUrl,
                  )
                if (route == app.video.player.domain.download.LinkDownloadCoordinator.Route.UNSUPPORTED) {
                  showToast(context.getString(R.string.downloads_link_unsupported))
                } else {
                  viewModel.recordSubmittedLink(trimmedUrl, resolved.title)
                  showToast(context.getString(R.string.downloads_started))
                  onSuccessClear()
                }
                return@launch
              }
            }

            // Try built-in social resolver first, then invisible background WebView sniffer
            // so pasted webpage links download directly via our built-in HTTP/HLS/DASH engines
            // with zero yt-dlp or external plugin dependency.
            showToast("Finding video stream for $label...")
            val resolved = socialLinkResolver.resolve(trimmedUrl).getOrNull()
            if (resolved != null && resolved.qualities.size > 1) {
              streamPickerIsDownload = true
              streamPickerTitle = resolved.title.ifBlank { "$label video" }
              streamPickerFileName = resolved.title.ifBlank { "$label video" }
              streamPickerSourceUrl = trimmedUrl
              streamPickerChoices =
                resolved.qualities.map { q ->
                  StreamQualityChoice(
                    label = q.label,
                    streamUrl = q.streamUrl,
                    audioUrl = q.audioUrl,
                    headers = resolved.headers,
                    height = q.height,
                    isAudioOnly = q.isAudioOnly,
                    isHls = q.ext.equals("m3u8", ignoreCase = true) || q.streamUrl.contains(".m3u8", ignoreCase = true),
                  )
                }
              streamPickerOnClear = onSuccessClear
              return@launch
            }
            if (resolved != null && enqueueResolved(resolved, allowPluginForManifest = false)) {
              return@launch
            }

            showToast("Scanning webpage in background…")
            val sniffedBg = app.video.player.domain.download.HeadlessWebSniffer.resolve(context, trimmedUrl)
            if (sniffedBg != null) {
              val dlTitle = sniffedBg.title.ifBlank { resolved?.title?.ifBlank { "$label video" } ?: "$label video" }
              val meta =
                app.video.player.domain.download.DownloadMetadata(
                  source = app.video.player.domain.download.DownloadSources.LINK,
                  title = dlTitle,
                  sourceUrl = trimmedUrl,
                  isAudio = sniffedBg.isAudioOnly,
                )
              appDownloadManager.enqueueVideo(
                url = sniffedBg.url,
                directory = appDownloadManager.locations.linksDir(),
                fileName = app.video.player.domain.download.SocialMediaLinkResolver.buildSafeFileName(dlTitle, sniffedBg.url),
                meta = meta,
                headers = sniffedBg.headers,
              )
              val engineLabel =
                when {
                  app.video.player.domain.download.AppDownloadManager.isHlsUrl(sniffedBg.url) -> "HLS"
                  app.video.player.domain.download.AppDownloadManager.isDashUrl(sniffedBg.url) -> "DASH"
                  else -> "direct"
                }
              showToast("Stream found — downloading ($engineLabel engine)…")
              viewModel.recordSubmittedLink(trimmedUrl, dlTitle)
              onSuccessClear()
              coroutineScope.launch { subPagerState.animateScrollToPage(1) }
            } else {
              showToast("Tap Play in browser to capture video")
              openBrowserTab(url = trimmedUrl)
            }
          } finally {
            linkDownloadJob = null
          }
        }
    }

    fun autoRefreshDownload(download: app.video.player.domain.download.AppDownload) {
      val src = download.entity.sourceUrl?.takeIf { it.isNotBlank() } ?: download.entity.url
      val isPlugin = app.video.player.domain.download.AppDownloadManager.isPluginDownload(download.entity)
      val isDirectMedia = app.video.player.domain.download.AppDownloadManager.isLikelyDirectMediaUrl(src)
      val isManifest =
        src.substringBefore('?').substringBefore('#').lowercase().let { it.endsWith(".m3u8") || it.endsWith(".mpd") }

      // For built-in HLS/DASH downloads, try refreshing via HeadlessWebSniffer if we have a
      // webpage source URL; otherwise retry the manifest directly in the built-in engine.
      if (isManifest && !isPlugin) {
        val srcIsPage =
          src != download.entity.url &&
            !app.video.player.domain.download.AppDownloadManager.isHlsUrl(src) &&
            !app.video.player.domain.download.AppDownloadManager.isDashUrl(src)
        if (!srcIsPage) {
          showToast("Retrying manifest in built-in engine…")
          appDownloadManager.retry(download.entity.id)
          return
        }
        showToast("Refreshing stream in background…")
        coroutineScope.launch {
          val fresh = app.video.player.domain.download.HeadlessWebSniffer.resolve(context, src)
          if (fresh != null) {
            appDownloadManager.replaceUrlAndResume(download.entity.id, fresh.url, fresh.headers, newSourceUrl = src)
            showToast("Link refreshed — resuming!")
          } else {
            showToast("Could not auto-refresh; tap Page and press Play")
          }
        }
        return
      }

      // Never strip a plugin row's marker or feed a webpage URL directly into OkHttp.
      if (isPlugin) {
        showToast("Refreshing via Media Plugin (yt-dlp)...")
        appDownloadManager.retry(download.entity.id)
        return
      }

      showToast("Refreshing download link...")
      coroutineScope.launch {
        val ytId = if (HttpUtils.isYouTubeUrl(src)) extractYouTubeVideoId(src) else null
        if (!ytId.isNullOrBlank()) {
          youTubeRepository.resolveStream(ytId, includeMetadata = false, requireDirectStreams = true)
            .onSuccess { res ->
              val picked = res.qualities.filterNot { it.isHls }.firstOrNull { !it.isAudioOnly } ?: res.qualities.firstOrNull()
              if (picked != null && picked.videoUrl.isNotBlank()) {
                val headers = picked.userAgent?.takeIf { it.isNotBlank() }?.let { mapOf("User-Agent" to it) } ?: emptyMap()
                appDownloadManager.replaceUrlAndResume(download.entity.id, picked.videoUrl, headers)
                showToast("Link refreshed — resuming!")
              } else {
                showToast("No fresh link found; try Paste link or Page")
              }
            }.onFailure { showToast("Refresh failed — try Paste link or Page") }
          return@launch
        }
        if (socialLinkResolver.isSocialLink(src)) {
          socialLinkResolver.resolve(src).onSuccess { social ->
            appDownloadManager.replaceUrlAndResume(download.entity.id, social.streamUrl, social.headers)
            showToast("Link refreshed — resuming!")
          }.onFailure { showToast("Refresh failed — try Paste link or Page") }
          return@launch
        }
        val resolved = HttpUtils.resolveDirectStreamUrl(src)
        val resolvedIsMedia =
          app.video.player.domain.download.AppDownloadManager.isLikelyDirectMediaUrl(resolved.streamUrl)
        if (!isDirectMedia && !resolvedIsMedia) {
          if (pluginClient.findInstalledPackage() != null) {
            appDownloadManager.enqueuePluginDownload(
              url = src,
              directory = java.io.File(download.entity.dirPath),
              title = download.entity.title.ifBlank { download.entity.fileName.substringBeforeLast('.') },
              pluginClient = pluginClient,
              sourceUrl = src,
              existingRowId = download.entity.id,
              keepRowOnFailure = true,
              onFallback = { reason -> showToast("Refresh failed: $reason — tap Page") },
            )
            showToast("Refreshing via Media Plugin (yt-dlp)...")
          } else {
            showToast("Webpage URL needs browser — tap Page to re-grab link")
          }
          return@launch
        }
        appDownloadManager.replaceUrlAndResume(download.entity.id, resolved.streamUrl)
        showToast("Retrying download...")
      }
    }

    fun playLinkGatingYtdlp(url: String, onSuccessClear: () -> Unit = {}) {
      if (YtdlpManager.requiresYtdlp(url) && !YtdlpManager.isInstalled(context)) {
        pendingYtdlpUrl = url
        showYtdlpInstallPrompt = true
      } else {
        proceedToPlay(url, onSuccessClear)
      }
    }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
      if (isSearching) focusRequester.requestFocus()
    }
    LaunchedEffect(subPagerState.currentPage, isSearching) {
      subCatAutoHide.show()
    }

    val filteredConnections =
      remember(connections, searchQuery) {
        if (searchQuery.isBlank()) {
          connections
        } else {
          connections.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
              it.host.contains(searchQuery, ignoreCase = true) ||
              it.protocol.displayName.contains(searchQuery, ignoreCase = true)
          }
        }
      }

    val filteredRecentLinks =
      remember(recentLinks, searchQuery) {
        recentLinks.filter { entry ->
          searchQuery.isBlank() ||
            entry.fileName.contains(searchQuery, ignoreCase = true) ||
            entry.canonicalSourceUri.contains(searchQuery, ignoreCase = true)
        }
      }

    val resolvedFolderBookmarks =
      remember(folderBookmarks, connections) {
        resolveNetworkFolderBookmarks(folderBookmarks, connections)
      }

    val filteredFolderBookmarks =
      remember(resolvedFolderBookmarks, searchQuery) {
        if (searchQuery.isBlank()) {
          resolvedFolderBookmarks
        } else {
          resolvedFolderBookmarks.filter { item ->
            item.bookmark.folderName.contains(searchQuery, ignoreCase = true) ||
              item.connection.name.contains(searchQuery, ignoreCase = true) ||
              item.bookmark.path.contains(searchQuery, ignoreCase = true)
          }
        }
      }

    BackHandler(enabled = isSearching) {
      isSearching = false
      searchQuery = ""
    }

    val headerContainerColor = Color.Transparent

    ProvideBrowserTopBarBackdrop { topBarSourceModifier ->
    Scaffold(
      containerColor = app.video.player.ui.theme.wallpaperAwareBackgroundColor(),
      modifier = Modifier.fillMaxSize(),
      topBar = {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(headerContainerColor),
        ) {
          if (isSearching) {
            InlineSearchBar(
              query = searchQuery,
              onQueryChange = { searchQuery = it },
              onSearch = { },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 8.dp),
              inputFieldModifier = Modifier.focusRequester(focusRequester),
              placeholder = {
                Text(stringResource(R.string.settings_search_title))
              },
              leadingIcon = {
                Icon(
                  imageVector = Icons.RoundedFilled.Search,
                  contentDescription = stringResource(R.string.settings_search_title),
                )
              },
              trailingIcon = {
                AppTooltipIconButton(
                  tooltipTitle = stringResource(R.string.generic_cancel),
                  tooltipDescription = "Close network search",
                  onClick = {
                    isSearching = false
                    searchQuery = ""
                  },
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Close,
                    contentDescription = stringResource(R.string.generic_cancel),
                  )
                }
              },
              shape = MaterialTheme.shapes.extraLarge,
              tonalElevation = 6.dp,
            )
          } else {
            Box {
              BrowserTopBar(
                title = stringResource(R.string.ui_online_streaming),
                isInSelectionMode = false,
                selectedCount = 0,
                totalCount = connections.size + recentLinks.size + resolvedFolderBookmarks.size,
                onBackClick =
                  if (app.video.player.ui.browser.LocalIsMainTabPage.current) {
                    null
                  } else {
                    { backstack.popSafely() }
                  },
                onCancelSelection = { },
                onSortClick = null,
                onSearchClick = null,
                onSettingsClick = {
                  backstack.navigateTo(app.video.player.ui.preferences.DownloaderPreferencesScreen)
                },
                onDeleteClick = null,
                onRenameClick = null,
                isSingleSelection = false,
                onInfoClick = null,
                onShareClick = null,
                onPlayClick = null,
                onSelectAll = null,
                onInvertSelection = null,
                onDeselectAll = null,
                additionalActions = {
                  AppTooltipIconButton(
                    tooltipTitle = "Horizon Browser",
                    tooltipDescription = "Open full browser with tabs & media sniffer",
                    onClick = {
                      openBrowserTab()
                    },
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Language,
                      contentDescription = "Open Horizon Browser",
                      modifier = Modifier.size(21.dp),
                    )
                  }
                  app.video.player.ui.browser.components.TopBarIslandDivider()
                },
                subCategoryVisible = subCatAutoHide.visible,
                subCategoryDropdownOptions = listOf(
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = "Streaming",
                    icon = Icons.RoundedFilled.Link,
                    selected = subPagerState.currentPage == 0,
                    onClick = {
                      coroutineScope.launch {
                        subPagerState.animateScrollToPage(
                          page = 0,
                          animationSpec =
                            androidx.compose.animation.core.tween(
                              durationMillis = 340,
                              easing = androidx.compose.animation.core.FastOutSlowInEasing,
                            ),
                        )
                      }
                    },
                  ),
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = if (activeDownloadsCount > 0) "Downloads ($activeDownloadsCount)" else "Downloads",
                    icon = Icons.RoundedFilled.Download,
                    selected = subPagerState.currentPage == 1,
                    onClick = {
                      coroutineScope.launch {
                        subPagerState.animateScrollToPage(
                          page = 1,
                          animationSpec =
                            androidx.compose.animation.core.tween(
                              durationMillis = 340,
                              easing = androidx.compose.animation.core.FastOutSlowInEasing,
                            ),
                        )
                      }
                    },
                  ),
                ),
              )
            }
          }

        }
      },
      floatingActionButton = {},
    ) { padding ->
      androidx.compose.runtime.CompositionLocalProvider(
        LocalBrowserTopBarContentPadding provides padding.calculateTopPadding(),
      ) {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .then(topBarSourceModifier)
            .padding(padding.withoutTop())
            .nestedScroll(subCatAutoHide.nestedScrollConnection),
      ) {
        app.video.player.ui.utils.NavigationPager(
          state = subPagerState,
          allowNestedSwipes = false,
          userScrollEnabled = false,
          modifier = Modifier.fillMaxSize(),
        ) { page ->
          if (page == 0) {
            LocalNetworkContent(
              connections = filteredConnections,
              bookmarks = filteredFolderBookmarks,
              connectionStatuses = connectionStatuses,
              recentLinks = filteredRecentLinks,
              isPreparingLink =
                showYtdlpInstallPrompt ||
                  showYtdlpInstallProgress ||
                  linkPlaybackJob?.isActive == true,
              isDownloadingLink = linkDownloadJob?.isActive == true,
              downloadPartsCount = downloadPartsCount,
              onOpenPartsDialog = { showPartsDialog = true },
              onPlayLink = { url, onClear ->
                playLinkGatingYtdlp(url.trim(), onClear)
              },
              onDownloadLink = { url, onClear ->
                downloadLink(url.trim(), onClear)
              },
              onPlayRecent = { entry ->
                viewModel.recordExistingLinkPlayed(entry.stableKey)
                MediaUtils.playFile(
                  source = entry.canonicalSourceUri,
                  context = context,
                  launchSource = "network_recent",
                  title = entry.fileName,
                )
              },
              onRenameRecent = { entry -> renamingEntry = entry },
              onDeleteRecent = viewModel::deleteStreamEntry,
              onConnect = { viewModel.connect(it) },
              onDisconnect = { viewModel.disconnect(it) },
              onEdit = { editingConnection = it },
              onDelete = { viewModel.deleteConnection(it) },
              onBrowse = { conn, status ->
                if (status?.isConnected == true) {
                  backstack.navigateTo(
                    NetworkBrowserScreen(
                      connectionId = conn.id,
                      connectionName = conn.name,
                      currentPath = "/",
                    ),
                  )
                }
              },
              onAutoConnectChange = { conn, autoConnect ->
                viewModel.updateConnection(conn.copy(autoConnect = autoConnect))
              },
              onOpenBookmark = { item ->
                backstack.navigateTo(
                  NetworkBrowserScreen(
                    connectionId = item.connection.id,
                    connectionName = item.connection.name,
                    currentPath = item.bookmark.path,
                  ),
                )
              },
              onManageBookmarks = { backstack.navigateTo(NetworkBookmarksScreen) },
            )
          } else {
            StreamDownloadsContent(
              onAutoRefreshLink = ::autoRefreshDownload,
              onOpenPageToRefresh = { download ->
                openBrowserTab(
                  url = download.entity.sourceUrl ?: download.entity.url,
                  refreshTarget = download,
                )
              },
              onManualReplaceLink = { download, freshUrl ->
                appDownloadManager.replaceUrlAndResume(download.entity.id, freshUrl)
                showToast("Updated link — resuming!")
              },
            )
          }
        }
      }

      if (streamPickerChoices.isNotEmpty()) {
        app.video.player.presentation.components.AppAlertDialog(
          onDismissRequest = { streamPickerChoices = emptyList() },
          title = {
            Text(
              text = if (streamPickerIsDownload) "Choose download quality" else "Choose stream quality",
              fontWeight = FontWeight.Bold,
            )
          },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              if (streamPickerIsDownload) {
                OutlinedTextField(
                  value = streamPickerFileName,
                  onValueChange = { streamPickerFileName = it },
                  label = { Text("File name") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              } else if (streamPickerTitle.isNotBlank()) {
                Text(
                  text = streamPickerTitle,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              val uniqueChoices =
                remember(streamPickerChoices) {
                  streamPickerChoices.distinctBy { "${it.isAudioOnly}|${it.height}|${it.streamUrl}" }
                }
              LazyColumn(
                modifier = Modifier.fillMaxWidth().height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                itemsIndexed(uniqueChoices, key = { index, it -> "${index}_${it.label}_${it.streamUrl}" }) { _, choice ->
                  Surface(
                    onClick = {
                      val src = streamPickerSourceUrl
                      val title = if (streamPickerIsDownload) streamPickerFileName.trim().ifBlank { streamPickerTitle } else streamPickerTitle
                      val isDl = streamPickerIsDownload
                      val clearCb = streamPickerOnClear
                      val allChoices = streamPickerChoices
                      streamPickerChoices = emptyList()
                      streamPickerOnClear = null
                      viewModel.recordSubmittedLink(src, title)
                      if (isDl) {
                        val fmtSel =
                          when {
                            choice.isAudioOnly -> "bestaudio[ext=m4a]/bestaudio/b"
                            choice.height > 0 -> "bv*[height<=${choice.height}][ext=mp4]+ba[ext=m4a]/bv*[height<=${choice.height}]+ba/b[height<=${choice.height}]/bv*+ba/b"
                            else -> "bv*[ext=mp4]+ba[ext=m4a]/bv*+ba/b"
                          }
                        // Always pass the real video page URL (not raw CDN sub-playlist index-v1-a1.m3u8)
                        // so yt-dlp uses its native site extractor and avoids HTTP 412 / generic fallback.
                        val pageIsReal =
                          src.startsWith("http", ignoreCase = true) &&
                            !src.substringBefore('?').substringBefore('#').lowercase().let { it.endsWith(".m3u8") || it.endsWith(".mpd") }
                        val targetUrl = if (pageIsReal) src else choice.streamUrl
                        val effectiveHeaders =
                          buildMap<String, String> {
                            putAll(choice.headers)
                            if (entries.none { it.key.equals("Referer", ignoreCase = true) } && pageIsReal) {
                              put("Referer", src)
                            }
                          }
                        if (isPluginReady()) {
                          appDownloadManager.enqueuePluginDownload(
                            url = targetUrl,
                            directory = appDownloadManager.locations.linksDir(),
                            title = title,
                            pluginClient = pluginClient,
                            sourceUrl = src.ifBlank { targetUrl },
                            formatSelector = fmtSel,
                            headers = effectiveHeaders,
                            keepRowOnFailure = true,
                            onFallback = { reason ->
                              android.util.Log.e("NetworkStreaming", "Plugin quality download failed: $reason")
                              showToast("Download failed ($reason)")
                            },
                          )
                          showToast("Downloading $title (${choice.label})...")
                          coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                        } else if (!choice.audioUrl.isNullOrBlank()) {
                          appDownloadManager.enqueueMuxedVideoAndAudio(
                            videoUrl = choice.streamUrl,
                            audioUrl = choice.audioUrl,
                            directory = appDownloadManager.locations.linksDir(),
                            fileName = app.video.player.domain.download.SocialMediaLinkResolver.buildSafeFileName(title, choice.streamUrl),
                            meta =
                              app.video.player.domain.download.DownloadMetadata(
                                source = app.video.player.domain.download.DownloadSources.LINK,
                                title = title,
                                sourceUrl = src,
                              ),
                            headers = choice.headers,
                          )
                          showToast("Downloading & mixing $title (${choice.label})...")
                          coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                        } else {
                          appDownloadManager.enqueueVideo(
                            url = choice.streamUrl,
                            directory = appDownloadManager.locations.linksDir(),
                            fileName = app.video.player.domain.download.SocialMediaLinkResolver.buildSafeFileName(title, choice.streamUrl),
                            meta =
                              app.video.player.domain.download.DownloadMetadata(
                                source = app.video.player.domain.download.DownloadSources.LINK,
                                title = title,
                                sourceUrl = src,
                              ),
                            headers = choice.headers,
                          )
                          showToast("Downloading $title (${choice.label})...")
                          coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                        }
                      } else {
                        val playerQualities =
                          allChoices.map { c ->
                            app.video.player.data.youtube.YouTubeQualityOption(
                              label = c.label,
                              height = c.height,
                              videoUrl = c.streamUrl,
                              audioUrl = c.audioUrl,
                              isAudioOnly = c.isAudioOnly,
                              isHls = c.isHls,
                            )
                          }
                        playStreamWithOptionalAudio(
                          videoUrl = choice.streamUrl,
                          audioUrl = choice.audioUrl,
                          title = title,
                          headers = choice.headers.takeIf { it.isNotEmpty() },
                          launchSource = "network_stream",
                          qualities = playerQualities,
                          selectedQualityLabel = choice.label,
                          isAudioOnly = choice.isAudioOnly,
                        )
                      }
                      clearCb?.invoke()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = choice.label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Icon(
                        if (streamPickerIsDownload) Icons.RoundedFilled.Download else Icons.RoundedFilled.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }
          },
          confirmButton = {},
          dismissButton = {
            app.video.player.presentation.components.AppDialogTextButton(
              onClick = { streamPickerChoices = emptyList() },
            ) {
              Text("Cancel")
            }
          },
        )
      }

      ytPickerVideo?.let { pickerVideo ->
        app.video.player.ui.browser.youtube.YouTubeDownloadQualityDialog(
          video = pickerVideo,
          qualities = ytPickerQualities,
          isLoading = ytPickerLoading,
          errorMessage = ytPickerError,
          onSelectQuality = { option ->
            youTubeDownloadHelper.enqueueDownload(pickerVideo, option, ytPickerCaptions)
            viewModel.recordSubmittedLink(ytPickerSourceUrl, pickerVideo.title)
            ytPickerOnClear?.invoke()
            closeYouTubePicker()
            coroutineScope.launch {
              subPagerState.animateScrollToPage(1)
            }
          },
          onRetry = {
            openYouTubeQualityPicker(pickerVideo.videoId, ytPickerSourceUrl, ytPickerOnClear ?: {})
          },
          onDismiss = { closeYouTubePicker() },
        )
      }

      if (showPartsDialog) {
        app.video.player.presentation.components.AppAlertDialog(
          onDismissRequest = { showPartsDialog = false },
          title = { Text("Number of parts: $downloadPartsCount") },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "Splits direct downloads into parallel HTTP Range connections for faster speed (1–32). Auto-falls back to 1 part when the server doesn't support ranges.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              app.video.player.ui.components.AppSlider(
                value = downloadPartsCount.toFloat(),
                onValueChange = { value ->
                  downloadPreferences.downloadPartsCount.set(value.toInt().coerceIn(1, 32))
                },
                valueRange = 1f..32f,
                steps = 30,
              )
            }
          },
          confirmButton = {
            app.video.player.presentation.components.AppDialogTextButton(onClick = { showPartsDialog = false }) {
              Text("Done")
            }
          },
        )
      }

      if (showWebSniffer) {
        val target = webSnifferRefreshTarget
        StreamBrowserDialog(
          initialUrl = webSnifferInitialUrl,
          refreshTargetTitle = target?.let { it.entity.title.ifBlank { it.entity.fileName } },
          onDismiss = {
            showWebSniffer = false
            webSnifferRefreshTarget = null
          },
          onYouTubeStream = { ytUrl ->
            showWebSniffer = false
            webSnifferRefreshTarget = null
            proceedToPlay(ytUrl)
          },
          onYouTubeDownload = { ytUrl ->
            val ytId = extractYouTubeVideoId(ytUrl)
            if (!ytId.isNullOrBlank()) {
              showWebSniffer = false
              webSnifferRefreshTarget = null
              openYouTubeQualityPicker(ytId, ytUrl, {})
            }
          },
          onStreamUrl = { sniffed, allChoices ->
            showWebSniffer = false
            webSnifferRefreshTarget = null
            val seenLabels = HashSet<String>()
            val playerQualities =
              allChoices
                .filter { it.kind != SniffedTrackKind.AUDIO_ONLY }
                .map { opt ->
                  val resPart = if (opt.qualityScore > 0) "${opt.qualityScore}p" else opt.label.substringBefore(" · ").trim()
                  val extPart =
                    when {
                      opt.url.contains(".m3u8", true) -> "HLS"
                      opt.url.contains(".mpd", true) -> "DASH"
                      opt.url.contains(".webm", true) -> "WEBM"
                      else -> "MP4"
                    }
                  val audioPart = if (opt.kind == SniffedTrackKind.PROGRESSIVE || opt.pairedAudioUrl != null) " (V+A)" else ""
                  var uniqueLabel = "$resPart · $extPart$audioPart"
                  var suffix = 2
                  while (!seenLabels.add(uniqueLabel)) {
                    uniqueLabel = "$resPart · $extPart$audioPart #$suffix"
                    suffix++
                  }
                  opt to app.video.player.data.youtube.YouTubeQualityOption(
                    label = uniqueLabel,
                    height = opt.qualityScore,
                    videoUrl = opt.url,
                    audioUrl = opt.pairedAudioUrl,
                    isAudioOnly = false,
                    isHls = opt.url.contains(".m3u8", true),
                  )
                }
            val selectedLabel = playerQualities.firstOrNull { it.first.url == sniffed.url }?.second?.label
            playStreamWithOptionalAudio(
              videoUrl = sniffed.url,
              audioUrl = sniffed.pairedAudioUrl,
              title = sniffed.downloadTitle.ifBlank { sniffed.label },
              headers = sniffed.headers.takeIf { it.isNotEmpty() },
              launchSource = "web_sniffer",
              qualities = playerQualities.map { it.second },
              selectedQualityLabel = selectedLabel,
              isAudioOnly = sniffed.kind == SniffedTrackKind.AUDIO_ONLY,
            )
          },
          onDownloadUrl = { sniffed ->
            val closeAndShowDownloads = target != null || StreamBrowserStore.settings.value.openDownloadsOnStart
            if (closeAndShowDownloads) {
              showWebSniffer = false
            }
            if (target != null) {
              appDownloadManager.replaceUrlAndResume(
                id = target.entity.id,
                newUrl = sniffed.url,
                newHeaders = sniffed.headers,
                newSourceUrl = sniffed.pageUrl,
              )
              showToast("Fresh link captured — resuming!")
              webSnifferRefreshTarget = null
              coroutineScope.launch { subPagerState.animateScrollToPage(1) }
            } else if (sniffed.isManifest) {
              // Always prefer the real master HLS/DASH manifest (contains BOTH video + audio tracks)
              // instead of a video-only variant URL or a multi-video feed/search page URL.
              val targetUrl = sniffed.masterUrl?.takeIf { it.startsWith("http", true) }
              if (targetUrl == null && !sniffed.pairedAudioUrl.isNullOrBlank()) {
                showToast("Split HLS tracks without master playlist — tap Stream to play with audio")
              } else {
                val downloadUrl = targetUrl ?: sniffed.url
                val isHls = app.video.player.domain.download.AppDownloadManager.isHlsUrl(downloadUrl)
                val isDash = app.video.player.domain.download.AppDownloadManager.isDashUrl(downloadUrl)
                if (isHls || isDash) {
                  val cleanTitle = sniffed.downloadTitle.ifBlank { sniffed.label }
                  val manifestHeaders =
                    if (sniffed.qualityScore > 0 && sniffed.kind != SniffedTrackKind.AUDIO_ONLY) {
                      sniffed.headers + (app.video.player.domain.download.AppDownloadManager.HEADER_HLS_HEIGHT to sniffed.qualityScore.toString())
                    } else {
                      sniffed.headers
                    }
                  appDownloadManager.enqueueVideo(
                    url = downloadUrl,
                    directory = appDownloadManager.locations.linksDir(),
                    fileName = app.video.player.domain.download.SocialMediaLinkResolver.buildSafeFileName(cleanTitle, downloadUrl),
                    meta =
                      app.video.player.domain.download.DownloadMetadata(
                        source = app.video.player.domain.download.DownloadSources.LINK,
                        title = cleanTitle,
                        sourceUrl = sniffed.pageUrl.ifBlank { downloadUrl },
                        isAudio = sniffed.kind == SniffedTrackKind.AUDIO_ONLY,
                      ),
                    headers = manifestHeaders,
                  )
                  val engineLabel = if (isHls) "HLS" else "DASH"
                  showToast(
                    if (sniffed.kind == SniffedTrackKind.AUDIO_ONLY) {
                      "Downloading $engineLabel audio (built-in engine)…"
                    } else {
                      "Downloading $engineLabel video (built-in engine)…"
                    },
                  )
                  if (closeAndShowDownloads) {
                    coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                  }
                } else if (isPluginReady()) {
                  val cleanTitle = sniffed.downloadTitle.ifBlank { sniffed.label }
                  val fmtSel =
                    if (sniffed.kind == SniffedTrackKind.AUDIO_ONLY) {
                      "ba/b"
                    } else if (sniffed.qualityScore > 0) {
                      "bv*[height<=${sniffed.qualityScore}][ext=mp4]+ba[ext=m4a]/bv*[height<=${sniffed.qualityScore}]+ba/b[height<=${sniffed.qualityScore}]/bv*+ba/b"
                    } else {
                      "bv*[ext=mp4]+ba[ext=m4a]/bv*+ba/b"
                    }
                  appDownloadManager.enqueuePluginDownload(
                    url = downloadUrl,
                    directory = appDownloadManager.locations.linksDir(),
                    title = cleanTitle,
                    pluginClient = pluginClient,
                    sourceUrl = sniffed.pageUrl.ifBlank { downloadUrl },
                    formatSelector = fmtSel,
                    headers = sniffed.headers,
                    keepRowOnFailure = true,
                    onFallback = { reason ->
                      android.util.Log.e("NetworkStreaming", "Plugin manifest download failed: $reason")
                      showToast("DASH download failed — tap Stream to play with audio")
                    },
                  )
                  showToast("Downloading DASH stream via Media Plugin…")
                  if (closeAndShowDownloads) {
                    coroutineScope.launch { subPagerState.animateScrollToPage(1) }
                  }
                } else {
                  showToast("DASH (.mpd) playlist — tap Stream to play with audio, or install Media Plugin")
                }
              }
            } else if (!sniffed.pairedAudioUrl.isNullOrBlank()) {
              val cleanTitle = sniffed.downloadTitle.ifBlank { sniffed.label }
              appDownloadManager.enqueueMuxedVideoAndAudio(
                videoUrl = sniffed.url,
                audioUrl = sniffed.pairedAudioUrl,
                directory = appDownloadManager.locations.linksDir(),
                fileName = app.video.player.domain.download.SocialMediaLinkResolver.buildSafeFileName(cleanTitle, sniffed.url),
                meta =
                  app.video.player.domain.download.DownloadMetadata(
                    source = app.video.player.domain.download.DownloadSources.LINK,
                    title = cleanTitle,
                    sourceUrl = sniffed.pageUrl,
                  ),
                headers = sniffed.headers,
                alternateVideoUrls = sniffed.alternateVideoUrls,
              )
              showToast("Downloading video + audio — auto-mixing to MP4!")
              if (closeAndShowDownloads) {
                coroutineScope.launch { subPagerState.animateScrollToPage(1) }
              }
            } else {
              val cleanTitle = sniffed.downloadTitle.ifBlank { sniffed.label }
              appDownloadManager.enqueueVideo(
                url = sniffed.url,
                directory = appDownloadManager.locations.linksDir(),
                fileName = app.video.player.domain.download.SocialMediaLinkResolver.buildSafeFileName(cleanTitle, sniffed.url),
                meta =
                  app.video.player.domain.download.DownloadMetadata(
                    source = app.video.player.domain.download.DownloadSources.LINK,
                    title = cleanTitle,
                    sourceUrl = sniffed.pageUrl,
                  ),
                headers = sniffed.headers,
              )
              showToast("Download started!")
              if (closeAndShowDownloads) {
                coroutineScope.launch { subPagerState.animateScrollToPage(1) }
              }
            }
          },
        )
      }

      AddConnectionSheet(
        isOpen = showAddSheet,
        savedConnections = connections,
        onDismiss = { showAddSheet = false },
        onSave = { connection ->
          viewModel.addConnection(connection)
          showAddSheet = false
        },
      )

      YtdlpInstallPromptDialog(
        isOpen = showYtdlpInstallPrompt,
        onInstall = {
          showYtdlpInstallPrompt = false
          ytdlpInstallError = null
          ytdlpInstallLastLog = ""
          showYtdlpInstallProgress = true
          ytdlpInstallJob =
            coroutineScope.launch {
              val success =
                YtdlpManager.runInstall(context) { log ->
                  // runInstall logs from an IO dispatcher; hop back to Main before touching state.
                  coroutineScope.launch(Dispatchers.Main) {
                    ytdlpInstallLastLog = log
                  }
                }
              if (success) {
                showYtdlpInstallProgress = false
                pendingYtdlpUrl?.let { proceedToPlay(it) }
                pendingYtdlpUrl = null
              } else {
                // Leave the progress dialog open so the error is visible; Cancel dismisses it.
                ytdlpInstallError = context.getString(R.string.ytdlp_install_failed)
              }
            }
        },
        onConfigure = {
          showYtdlpInstallPrompt = false
          pendingYtdlpUrl = null
          backstack.navigateTo(app.video.player.ui.preferences.DownloaderPreferencesScreen)
        },
        onDismiss = {
          showYtdlpInstallPrompt = false
          pendingYtdlpUrl = null
        },
      )

      YtdlpInstallProgressDialog(
        isOpen = showYtdlpInstallProgress,
        lastLogLine = ytdlpInstallLastLog,
        error = ytdlpInstallError,
        onCancel = {
          ytdlpInstallJob?.cancel()
          ytdlpInstallJob = null
          showYtdlpInstallProgress = false
          pendingYtdlpUrl = null
        },
      )

      editingConnection?.let { connection ->
        EditConnectionSheet(
          connection = connection,
          savedConnections = connections,
          isOpen = true,
          onDismiss = { editingConnection = null },
          onSave = { updatedConnection, clearPassword ->
            viewModel.updateConnection(updatedConnection, clearPassword)
            editingConnection = null
          },
        )
      }

      renamingEntry?.let { entry ->
        RenameDialog(
          isOpen = true,
          onDismiss = { renamingEntry = null },
          onConfirm = { newName ->
            viewModel.renameStreamEntry(entry.stableKey, newName)
            renamingEntry = null
          },
          currentName = entry.fileName,
          itemType = "stream",
        )
      }
      }
    }
    }
  }
}

@Composable
private fun LocalNetworkContent(
  connections: List<NetworkConnection>,
  bookmarks: List<ResolvedNetworkFolderBookmark>,
  connectionStatuses: Map<Long, ConnectionStatus>,
  recentLinks: List<NetworkStreamEntryEntity>,
  isPreparingLink: Boolean,
  isDownloadingLink: Boolean,
  downloadPartsCount: Int,
  onOpenPartsDialog: () -> Unit,
  onPlayLink: (String, () -> Unit) -> Unit,
  onDownloadLink: (String, () -> Unit) -> Unit,
  onPlayRecent: (NetworkStreamEntryEntity) -> Unit,
  onRenameRecent: (NetworkStreamEntryEntity) -> Unit,
  onDeleteRecent: (String) -> Unit,
  onConnect: (NetworkConnection) -> Unit,
  onDisconnect: (NetworkConnection) -> Unit,
  onEdit: (NetworkConnection) -> Unit,
  onDelete: (NetworkConnection) -> Unit,
  onBrowse: (NetworkConnection, ConnectionStatus?) -> Unit,
  onAutoConnectChange: (NetworkConnection, Boolean) -> Unit,
  onOpenBookmark: (ResolvedNetworkFolderBookmark) -> Unit,
  onManageBookmarks: () -> Unit,
) {
  val navBarHeight = app.video.player.ui.browser.LocalNavigationBarHeight.current
  val bottomOverlayClearance = maxOf(navBarHeight, app.video.player.ui.browser.NavigationBarState.miniPlayerClearance)
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, top = topBarPadding + 12.dp, end = 16.dp, bottom = bottomOverlayClearance + 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // 1. Stream Link Section (URL input & recent streams)
    item {
      StreamLinkSection(
        recentLinks = recentLinks,
        isPreparing = isPreparingLink,
        isDownloading = isDownloadingLink,
        downloadPartsCount = downloadPartsCount,
        onOpenPartsDialog = onOpenPartsDialog,
        onPlayLink = onPlayLink,
        onDownloadLink = onDownloadLink,
        onPlayRecent = onPlayRecent,
        onRenameRecent = onRenameRecent,
        onDeleteRecent = onDeleteRecent,
      )
    }

    if (bookmarks.isNotEmpty()) {
      item {
        NetworkBookmarkSection(
          bookmarks = bookmarks,
          onOpen = onOpenBookmark,
          onManage = onManageBookmarks,
        )
      }
    }

    // 2. Saved Network Connections Section
    if (connections.isNotEmpty()) {
      items(connections, key = { it.id }) { connection ->
        val status = connectionStatuses[connection.id]
        NetworkConnectionCard(
          connection = connection,
          onConnect = { onConnect(it) },
          onDisconnect = { onDisconnect(it) },
          onEdit = { onEdit(it) },
          onDelete = { onDelete(it) },
          onBrowse = { onBrowse(it, status) },
          onAutoConnectChange = { conn, autoConnect -> onAutoConnectChange(conn, autoConnect) },
          isConnected = status?.isConnected ?: false,
          isConnecting = status?.isConnecting ?: false,
          error = status?.error,
          modifier = mediaItemMotion().padding(bottom = 0.dp),
        )
      }
    }
  }
}

@Composable
private fun EmptyStateCard(
  icon: AppIcon,
  title: String,
  subtitle: String,
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    colors =
      CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
      ),
    shape = RoundedCornerShape(20.dp),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(28.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(52.dp),
        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
      )
      Spacer(modifier = Modifier.height(16.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(8.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun StreamLinkSection(
  recentLinks: List<NetworkStreamEntryEntity>,
  isPreparing: Boolean,
  isDownloading: Boolean,
  downloadPartsCount: Int,
  onOpenPartsDialog: () -> Unit,
  onPlayLink: (String, () -> Unit) -> Unit,
  onDownloadLink: (String, () -> Unit) -> Unit,
  onPlayRecent: (NetworkStreamEntryEntity) -> Unit,
  onRenameRecent: (NetworkStreamEntryEntity) -> Unit,
  onDeleteRecent: (String) -> Unit,
) {
  val context = LocalContext.current
  val browserPreferences = koinInject<BrowserPreferences>()
  val isHintDismissed by browserPreferences.networkStreamHintDismissed.collectAsState()
  val keyboardController = LocalSoftwareKeyboardController.current
  val playStreamContentDescription = stringResource(R.string.ui_play_stream)
  val isBusy = isPreparing || isDownloading
  var linkUrl by rememberSaveable { mutableStateOf("") }

  fun pasteFromClipboard() {
    val clipboardManager =
      context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
    val clipData = clipboardManager?.primaryClip
    if (clipData != null && clipData.itemCount > 0) {
      val text =
        clipData
          .getItemAt(0)
          .text
          ?.toString()
          ?.trim()
          .orEmpty()
      if (text.isNotBlank()) {
        linkUrl = SharedUrlExtractor.normalizeInput(text)
      }
    }
  }

  fun playCurrentLink() {
    val sanitizedUrl = SharedUrlExtractor.normalizeInput(linkUrl)
    if (sanitizedUrl.isBlank()) return

    keyboardController?.hide()
    onPlayLink(sanitizedUrl) { linkUrl = "" }
  }

  fun downloadCurrentLink() {
    val sanitizedUrl = SharedUrlExtractor.normalizeInput(linkUrl)
    if (sanitizedUrl.isBlank()) return

    keyboardController?.hide()
    onDownloadLink(sanitizedUrl) { linkUrl = "" }
  }

  val linkCardPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette()
  val streamUiStyle = rememberSurfaceInterfaceStyle()
  val streamRetro = streamUiStyle.retroPaletteOrNull()
  val streamSig = streamUiStyle.signaturePaletteOrNull()
  val streamCardRadius = streamSig?.cardCornerRadius ?: 16.dp
  val streamControlRadius = streamSig?.controlCornerRadius ?: 12.dp
  val streamCardShape = if (streamRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(streamCardRadius)
  val streamInputShape = if (streamRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(streamSig?.controlCornerRadius ?: 14.dp)
  val streamBtnShape = if (streamRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(streamControlRadius)
  val streamBtnBorder = streamRetro?.let { BorderStroke(1.5.dp, it.border) }
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Stream / Download URL Input Box
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .then(
          if (streamRetro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(streamUiStyle, offset = 2.dp)
          else Modifier,
        ),
      colors = CardDefaults.cardColors(containerColor = streamRetro?.surfaceAlt ?: linkCardPalette.containerColor),
      border = streamRetro?.let { BorderStroke(2.dp, it.border) } ?: linkCardPalette.border,
      shape = streamCardShape,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = linkUrl,
          onValueChange = { linkUrl = it },
          enabled = !isBusy,
          modifier = Modifier.fillMaxWidth(),
          placeholder = {
            Text(
              text = "Paste YouTube, Instagram, FB, Pinterest or video URL",
              color = (streamRetro?.muted ?: linkCardPalette.subtitleColor).copy(alpha = 0.72f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          },
          leadingIcon = {
            Icon(
              imageVector = Icons.RoundedFilled.Link,
              contentDescription = null,
              tint = streamRetro?.ink ?: linkCardPalette.subtitleColor,
              modifier = Modifier.size(20.dp),
            )
          },
          trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.ui_paste_stream_url),
                tooltipDescription = "Paste stream or social video URL from clipboard",
                onClick = { pasteFromClipboard() },
                enabled = !isBusy,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.ContentPaste,
                  contentDescription = stringResource(R.string.ui_paste_stream_url),
                  modifier = Modifier.size(18.dp),
                )
              }
              if (linkUrl.isNotBlank()) {
                AppTooltipIconButton(
                  tooltipTitle = stringResource(R.string.ui_clear_stream_url),
                  tooltipDescription = "Clear stream URL field",
                  onClick = { linkUrl = "" },
                  enabled = !isBusy,
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Close,
                    contentDescription = stringResource(R.string.ui_clear_stream_url),
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          },
          singleLine = true,
          shape = streamInputShape,
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedTextColor = streamRetro?.ink ?: linkCardPalette.titleColor,
              unfocusedTextColor = streamRetro?.ink ?: linkCardPalette.titleColor,
              focusedBorderColor = streamRetro?.primary ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
              unfocusedBorderColor = streamRetro?.border ?: linkCardPalette.subtitleColor.copy(alpha = 0.25f),
              focusedContainerColor = streamRetro?.surface ?: Color.Transparent,
              unfocusedContainerColor = streamRetro?.surface ?: Color.Transparent,
            ),
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
          keyboardActions = KeyboardActions(onGo = { playCurrentLink() }),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { playCurrentLink() },
            enabled = linkUrl.isNotBlank() && !isBusy,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            shape = streamBtnShape,
            border = streamBtnBorder,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = streamRetro?.primary ?: MaterialTheme.colorScheme.primary,
                contentColor = streamRetro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
              ),
            modifier = Modifier.weight(1f).semantics { contentDescription = playStreamContentDescription },
          ) {
            if (isPreparing) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = streamRetro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary)
            } else {
              Icon(imageVector = Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = "Stream", fontWeight = FontWeight.Bold, maxLines = 1)
          }
          androidx.compose.material3.FilledTonalButton(
            onClick = { downloadCurrentLink() },
            enabled = linkUrl.isNotBlank() && !isBusy,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            shape = streamBtnShape,
            border = streamBtnBorder,
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = streamRetro?.surfaceHighest ?: MaterialTheme.colorScheme.secondaryContainer,
                contentColor = streamRetro?.ink ?: MaterialTheme.colorScheme.onSecondaryContainer,
              ),
            modifier = Modifier.weight(1f),
          ) {
            if (isDownloading) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = streamRetro?.ink ?: MaterialTheme.colorScheme.onSecondaryContainer)
            } else {
              Icon(imageVector = Icons.RoundedFilled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.size(6.dp))
            Text(text = "Download", fontWeight = FontWeight.Bold, maxLines = 1)
          }
        }
      }
    }

    // Hidable / Dismissible Smart Hint Card for Telegram Bots & Web Streams
    AnimatedVisibility(
      visible = !isHintDismissed,
      enter = fadeIn() + expandVertically(),
      exit = fadeOut() + shrinkVertically(),
    ) {
      val streamStyle = rememberSurfaceInterfaceStyle()
      val streamIsDark = rememberSurfaceIsDark()
      val streamBorderScale = rememberSurfaceBorderScale()
      val hintBg = streamStyle.styledSolidBackground(streamIsDark, MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f))
      val hintBorder = streamStyle.styledBorderStroke(streamIsDark, streamBorderScale)
        ?: if (streamStyle == app.video.player.preferences.SurfaceInterfaceStyle.MaterialExpressive) {
          null
        } else {
          BorderStroke(
            1.dp,
            Brush.linearGradient(
              colors = listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f),
                Color.Transparent,
              ),
            ),
          )
        }
      Surface(
        modifier = Modifier
          .fillMaxWidth()
          .then(
            if (streamRetro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(streamUiStyle, offset = 2.dp)
            else Modifier,
          ),
        shape = streamCardShape,
        color = streamRetro?.surfaceAlt ?: hintBg,
        tonalElevation = if (streamRetro != null) 0.dp else 2.dp,
        border = streamRetro?.let { BorderStroke(2.dp, it.border) } ?: hintBorder,
      ) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          // Header with Icon, Title, and Dismiss 'X' Button
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                modifier = Modifier.size(30.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = "💡",
                    fontSize = 15.sp,
                  )
                }
              }
              Text(
                text = stringResource(R.string.ui_network_stream_hint_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }

            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier
                .size(28.dp)
                .clickable {
                  browserPreferences.networkStreamHintDismissed.set(true)
                },
            ) {
              Box(contentAlignment = Alignment.Center) {
                Icon(
                  imageVector = Icons.RoundedFilled.Close,
                  contentDescription = stringResource(R.string.bento_action_hide),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }

          // Section 1: Telegram Bots
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = stringResource(R.string.ui_network_stream_hint_tg_title),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = stringResource(R.string.ui_network_stream_hint_tg_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              lineHeight = 17.sp,
            )
          }

          // Section 2: Browser Extraction
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
              text = stringResource(R.string.ui_network_stream_hint_browser_title),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.tertiary,
            )
            Text(
              text = stringResource(R.string.ui_network_stream_hint_browser_desc),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              lineHeight = 17.sp,
            )
          }
        }
      }
    }

    // 2. Recent Stream Links (Top 10, deduplicated by title + domain)
    val topRecent = remember(recentLinks) {
      val seen = HashSet<String>()
      recentLinks.filter { entry ->
        val parsedTitle = MediaInfoParser.parseStreamTitle(entry.canonicalSourceUri, entry.fileName)
          .lowercase(java.util.Locale.US)
          .trim()
        val host = extractShortDomain(entry.canonicalSourceUri).lowercase(java.util.Locale.US)
        val key = if (parsedTitle.isNotBlank()) "$host|$parsedTitle" else entry.canonicalSourceUri.trim()
        seen.add(key)
      }.take(10)
    }
    if (topRecent.isNotEmpty()) {
      val recentItemShape = if (streamRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(streamSig?.cardCornerRadius ?: 12.dp)
      val recentThumbShape = if (streamRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(8.dp)
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Link,
            contentDescription = null,
            tint = streamRetro?.ink ?: MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(14.dp),
          )
          Text(
            text = stringResource(R.string.ui_recent_streams),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = streamRetro?.ink ?: MaterialTheme.colorScheme.primary,
          )
        }

        topRecent.forEach { entry ->
          val posterOrBackdrop = entry.posterUrl ?: entry.backdropUrl
          val shortDomain = remember(entry.canonicalSourceUri) {
            extractShortDomain(entry.canonicalSourceUri)
          }
          var menuExpanded by remember(entry.stableKey) { mutableStateOf(false) }
          Surface(
            modifier =
              Modifier
                .fillMaxWidth()
                .then(
                  if (streamRetro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(streamUiStyle, offset = 2.dp)
                  else Modifier,
                )
                .clickable { onPlayRecent(entry) },
            shape = recentItemShape,
            color = streamRetro?.surfaceAlt ?: linkCardPalette.containerColor,
            border = streamRetro?.let { BorderStroke(1.5.dp, it.border) } ?: linkCardPalette.border,
          ) {
            Row(
              modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (!posterOrBackdrop.isNullOrBlank()) {
                Box(
                  modifier =
                    Modifier
                      .size(width = 56.dp, height = 36.dp)
                      .clip(recentThumbShape)
                      .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                  contentAlignment = Alignment.Center,
                ) {
                  app.video.player.presentation.components.RemoteImage(
                    url = posterOrBackdrop,
                    contentDescription = entry.fileName,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                  )
                }
              } else {
                Box(
                  modifier =
                    Modifier
                      .size(width = 36.dp, height = 36.dp)
                      .clip(recentThumbShape)
                      .background(streamRetro?.surfaceHighest ?: MaterialTheme.colorScheme.surfaceContainerHigh),
                  contentAlignment = Alignment.Center,
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Link,
                    contentDescription = null,
                    tint = streamRetro?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                val displayTitle =
                  remember(entry.fileName, entry.canonicalSourceUri) {
                    MediaInfoParser.parseStreamTitle(entry.canonicalSourceUri, entry.fileName)
                  }
                Text(
                  text = displayTitle,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Medium,
                  color = streamRetro?.ink ?: linkCardPalette.titleColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (shortDomain.isNotBlank()) {
                  Text(
                    text = shortDomain,
                    style = MaterialTheme.typography.bodySmall,
                    color = (streamRetro?.muted ?: linkCardPalette.subtitleColor).copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
              Box {
                AppTooltipIconButton(
                  tooltipTitle = "More options",
                  tooltipDescription = "Fill URL, rename, or delete entry",
                  onClick = { menuExpanded = true },
                  modifier = Modifier.size(34.dp),
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.MoreVert,
                    contentDescription = "More options",
                    tint = streamRetro?.ink ?: linkCardPalette.subtitleColor,
                    modifier = Modifier.size(20.dp),
                  )
                }
                AppDropdownMenu(
                  expanded = menuExpanded,
                  onDismissRequest = { menuExpanded = false },
                ) {
                  AppDropdownMenuItem(
                    text = { Text("Fill URL") },
                    onClick = {
                      menuExpanded = false
                      linkUrl = entry.canonicalSourceUri
                    },
                  )
                  AppDropdownMenuItem(
                    text = { Text(stringResource(R.string.rename)) },
                    onClick = {
                      menuExpanded = false
                      onRenameRecent(entry)
                    },
                  )
                  AppDropdownMenuItem(
                    text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                    onClick = {
                      menuExpanded = false
                      onDeleteRecent(entry.stableKey)
                    },
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

private fun extractShortDomain(rawUrl: String): String {
  val host = runCatching { Uri.parse(rawUrl).host }.getOrNull().orEmpty().trim()
  val cleaned = host.removePrefix("www.")
  if (cleaned.isNotBlank()) return cleaned
  return rawUrl.substringAfter("://", rawUrl).substringBefore('/').substringBefore('?').removePrefix("www.")
}
