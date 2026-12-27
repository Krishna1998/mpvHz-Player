/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import app.video.player.domain.download.MediaTrackKind
import app.video.player.domain.download.MediaUrlClassifier
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONTokener
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons

enum class SniffedTrackKind {
  PROGRESSIVE,
  VIDEO_ONLY,
  AUDIO_ONLY,
}

data class SniffedMediaUrl(
  val url: String,
  val label: String,
  val pageUrl: String,
  val headers: Map<String, String>,
  val kind: SniffedTrackKind = SniffedTrackKind.PROGRESSIVE,
  val pairedAudioUrl: String? = null,
  val alternateVideoUrls: List<String> = emptyList(),
  val assetId: String? = null,
  val isH264: Boolean = false,
  val qualityScore: Int = 0,
  val downloadTitle: String = label,
  val isManifest: Boolean = false,
)

private data class RawSniffedAsset(
  val url: String,
  val pageUrl: String,
  val headers: Map<String, String>,
  val pageTitle: String,
  val kind: SniffedTrackKind,
  val assetId: String?,
  val vencodeTag: String?,
  val isH264: Boolean,
  val qualityScore: Int,
  val resolutionLabel: String?,
  val isManifest: Boolean,
  val groupKey: String?,
)

/**
 * Lightweight built-in Android WebView browser (+0 MB APK size) that lets the user open any
 * webpage directly, interact with it visibly (including logins/pages), and catch direct
 * `.mp4` / `.mkv` / `.webm` / `.m3u8` / `.mpd` stream URLs for streaming, downloading, or
 * refreshing an expired download address — just like 1DM's browser.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppWebSnifferDialog(
  initialUrl: String,
  refreshTargetTitle: String? = null,
  onDismiss: () -> Unit,
  onStreamUrl: (SniffedMediaUrl) -> Unit,
  onDownloadUrl: (SniffedMediaUrl) -> Unit,
) {
  val startUrl =
    initialUrl.trim().let { raw ->
      when {
        raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true) -> raw
        raw.isBlank() -> "https://www.pinterest.com/"
        else -> "https://$raw"
      }
    }

  var addressBar by remember { mutableStateOf(startUrl) }
  var currentPageUrl by remember { mutableStateOf(startUrl) }
  var pageTitle by remember { mutableStateOf("") }
  var loadProgress by remember { mutableIntStateOf(0) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  val rawAssets = remember { mutableListOf<RawSniffedAsset>() }
  val detectedUrls = remember { mutableStateListOf<SniffedMediaUrl>() }
  val seenUrls = remember { HashSet<String>() }

  fun rebuildDetectedList() {
    val audioAssets = rawAssets.filter { it.kind == SniffedTrackKind.AUDIO_ONLY }
    val videoOnlyAssets = rawAssets.filter { it.kind == SniffedTrackKind.VIDEO_ONLY }
    val progressiveAssets = rawAssets.filter { it.kind == SniffedTrackKind.PROGRESSIVE }

    fun findBestAudio(video: RawSniffedAsset): RawSniffedAsset? {
      if (!video.assetId.isNullOrBlank()) {
        audioAssets.lastOrNull { it.assetId == video.assetId }?.let { return it }
      }
      if (!video.groupKey.isNullOrBlank()) {
        audioAssets.lastOrNull { it.groupKey == video.groupKey }?.let { return it }
      }
      audioAssets.lastOrNull { it.pageUrl == video.pageUrl }?.let { return it }
      val videoHost = runCatching { Uri.parse(video.url).host?.lowercase() }.getOrNull()
      if (!videoHost.isNullOrBlank()) {
        audioAssets.lastOrNull { runCatching { Uri.parse(it.url).host?.lowercase() }.getOrNull() == videoHost }?.let {
          return it
        }
      }
      return null
    }

    fun buildCleanTitle(asset: RawSniffedAsset): String {
      val base =
        asset.pageTitle
          .replace(Regex("""\s+"""), " ")
          .trim()
          .take(40)
          .ifBlank { Uri.parse(asset.url).host.orEmpty().removePrefix("www.") }
      val res = asset.resolutionLabel?.let { "_$it" }.orEmpty()
      return "${base}$res".ifBlank { "video" }
    }

    val directProgressive =
      progressiveAssets.filterNot { it.isManifest }.sortedWith(
        compareByDescending<RawSniffedAsset> { it.isH264 }.thenByDescending { it.qualityScore },
      )
    val manifestProgressive = progressiveAssets.filter { it.isManifest }

    val sortedVideos =
      videoOnlyAssets.sortedWith(
        compareByDescending<RawSniffedAsset> { findBestAudio(it) != null }
          .thenByDescending { it.isH264 }
          .thenByDescending { it.qualityScore },
      )
    val pairedVideos = sortedVideos.filter { findBestAudio(it) != null }
    val unpairedVideos = sortedVideos.filter { findBestAudio(it) == null }

    val combined = ArrayList<SniffedMediaUrl>()
    directProgressive.forEach { asset ->
      val resText = asset.resolutionLabel?.let { " · $it" }.orEmpty()
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(22) ?: Uri.parse(asset.url).host.orEmpty()
      combined +=
        SniffedMediaUrl(
          url = asset.url,
          label = "Full MP4$resText · $base",
          pageUrl = asset.pageUrl,
          headers = asset.headers,
          kind = SniffedTrackKind.PROGRESSIVE,
          assetId = asset.assetId,
          isH264 = asset.isH264,
          qualityScore = asset.qualityScore,
          downloadTitle = buildCleanTitle(asset),
          isManifest = false,
        )
    }

    fun appendVideoOnly(asset: RawSniffedAsset) {
      val pairedAudio = findBestAudio(asset)
      val alternates =
        sortedVideos
          .filter { other ->
            other.url != asset.url &&
              (
                (!asset.assetId.isNullOrBlank() && other.assetId == asset.assetId) ||
                  (!asset.groupKey.isNullOrBlank() && other.groupKey == asset.groupKey) ||
                  other.pageUrl == asset.pageUrl
              )
          }.map { it.url }
      val resText = asset.resolutionLabel?.let { " · $it" }.orEmpty()
      val codecText =
        when {
          asset.isH264 -> " H.264"
          asset.vencodeTag?.contains("vp9", true) == true || asset.url.contains("vp9", true) -> " VP9"
          asset.vencodeTag?.contains("av1", true) == true || asset.url.contains("av01", true) -> " AV1"
          else -> ""
        }
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(20) ?: Uri.parse(asset.url).host.orEmpty()
      val prefix = if (pairedAudio != null) "MP4 (V+A)" else "Video Only"
      combined +=
        SniffedMediaUrl(
          url = asset.url,
          label = "$prefix$resText$codecText · $base",
          pageUrl = asset.pageUrl,
          headers = asset.headers,
          kind = SniffedTrackKind.VIDEO_ONLY,
          pairedAudioUrl = pairedAudio?.url,
          alternateVideoUrls = alternates,
          assetId = asset.assetId,
          isH264 = asset.isH264,
          qualityScore = asset.qualityScore,
          downloadTitle = buildCleanTitle(asset),
        )
    }

    pairedVideos.forEach(::appendVideoOnly)

    manifestProgressive.forEach { asset ->
      val manifestTag = if (asset.url.contains(".mpd", ignoreCase = true)) "DASH (V+A)" else "HLS (V+A)"
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(22) ?: Uri.parse(asset.url).host.orEmpty()
      combined +=
        SniffedMediaUrl(
          url = asset.url,
          label = "$manifestTag · $base",
          pageUrl = asset.pageUrl,
          headers = asset.headers,
          kind = SniffedTrackKind.PROGRESSIVE,
          assetId = asset.assetId,
          isH264 = asset.isH264,
          qualityScore = asset.qualityScore,
          downloadTitle = buildCleanTitle(asset),
          isManifest = true,
        )
    }

    unpairedVideos.forEach(::appendVideoOnly)

    audioAssets.asReversed().forEach { asset ->
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(22) ?: Uri.parse(asset.url).host.orEmpty()
      combined +=
        SniffedMediaUrl(
          url = asset.url,
          label = "Audio Only · $base",
          pageUrl = asset.pageUrl,
          headers = asset.headers,
          kind = SniffedTrackKind.AUDIO_ONLY,
          assetId = asset.assetId,
          downloadTitle = buildCleanTitle(asset) + "_audio",
        )
    }

    detectedUrls.clear()
    detectedUrls.addAll(combined.take(12))
  }

  fun recordSniffed(
    candidateUrl: String,
    referer: String,
    origin: String? = null,
  ) {
    val raw = candidateUrl.trim()
    if (!MediaUrlClassifier.isMediaAssetUrl(raw)) return
    // Strip CDN byte-range fragment params (e.g. bytestart/byteend/range) so mpv and the
    // downloader receive the full media file with its container header instead of a chunk.
    val clean = MediaUrlClassifier.stripByteRangeParams(raw)
    synchronized(seenUrls) {
      if (!seenUrls.add(clean)) return
    }
    val headers =
      buildMap {
        put("User-Agent", SNIFFER_USER_AGENT)
        if (referer.startsWith("http", ignoreCase = true)) put("Referer", referer)
        if (!origin.isNullOrBlank() && origin.startsWith("http", ignoreCase = true)) put("Origin", origin)
        runCatching { CookieManager.getInstance().getCookie(clean) }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
          ?.let { put("Cookie", it) }
      }
    val meta = MediaUrlClassifier.classify(clean)
    val kind =
      when (meta.kind) {
        MediaTrackKind.PROGRESSIVE -> SniffedTrackKind.PROGRESSIVE
        MediaTrackKind.VIDEO_ONLY -> SniffedTrackKind.VIDEO_ONLY
        MediaTrackKind.AUDIO_ONLY -> SniffedTrackKind.AUDIO_ONLY
      }
    rawAssets.add(
      RawSniffedAsset(
        url = clean,
        pageUrl = referer,
        headers = headers,
        pageTitle = pageTitle,
        kind = kind,
        assetId = meta.assetId,
        vencodeTag = meta.vencodeTag,
        isH264 = meta.isH264,
        qualityScore = meta.qualityScore,
        resolutionLabel = meta.resolutionLabel,
        isManifest = meta.isManifest,
        groupKey = meta.groupKey,
      ),
    )
    if (rawAssets.size > 48) {
      val removed = rawAssets.removeAt(0)
      synchronized(seenUrls) { seenUrls.remove(removed.url) }
    }
    rebuildDetectedList()
  }

  fun runUniversalPageScan(view: WebView?, page: String) {
    if (view == null) return
    view.evaluateJavascript(UNIVERSAL_MEDIA_SCAN_JS) { result ->
      if (result.isNullOrBlank() || result == "null") return@evaluateJavascript
      runCatching {
        val decoded = JSONTokener(result).nextValue() as? String ?: return@runCatching
        val arr = JSONArray(decoded)
        for (i in 0 until arr.length()) {
          val found = arr.optString(i)
          if (found.startsWith("http", ignoreCase = true)) {
            view.post { recordSniffed(found, page) }
          }
        }
      }
    }
  }

  LaunchedEffect(webViewRef, currentPageUrl) {
    while (true) {
      delay(2_500L)
      val wv = webViewRef ?: continue
      val page = currentPageUrl
      if (page.startsWith("http", ignoreCase = true)) {
        runUniversalPageScan(wv, page)
      }
    }
  }

  fun navigate(raw: String) {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return
    val url =
      when {
        trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
        trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
        else -> "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
      }
    addressBar = url
    webViewRef?.loadUrl(url)
  }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef?.apply {
        stopLoading()
        destroy()
      }
      webViewRef = null
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        // Compact Browser Toolbar
        Surface(
          color = MaterialTheme.colorScheme.surfaceContainer,
          tonalElevation = 2.dp,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            if (!refreshTargetTitle.isNullOrBlank()) {
              Text(
                text = "Refresh link: $refreshTargetTitle — play or tap download on the page",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              AppTooltipIconButton(
                tooltipTitle = "Close browser",
                tooltipDescription = "Return to Online Streaming",
                onClick = onDismiss,
              ) {
                Icon(Icons.RoundedFilled.Close, contentDescription = "Close", modifier = Modifier.size(20.dp))
              }
              OutlinedTextField(
                value = addressBar,
                onValueChange = { addressBar = it },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Enter URL or search") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigate(addressBar) }),
              )
              AppTooltipIconButton(
                tooltipTitle = "Back",
                tooltipDescription = "Go back one page",
                onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
              ) {
                Icon(Icons.RoundedFilled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
              }
              AppTooltipIconButton(
                tooltipTitle = "Reload",
                tooltipDescription = "Reload page",
                onClick = { webViewRef?.reload() },
              ) {
                Icon(Icons.RoundedFilled.Refresh, contentDescription = "Reload", modifier = Modifier.size(20.dp))
              }
            }
            if (loadProgress in 1..99) {
              LinearProgressIndicator(
                progress = { loadProgress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
              )
            }
          }
        }

        // WebView + Detected Media Overlay
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              WebView(ctx).apply {
                settings.apply {
                  javaScriptEnabled = true
                  domStorageEnabled = true
                  mediaPlaybackRequiresUserGesture = true
                  mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                  userAgentString = SNIFFER_USER_AGENT
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webChromeClient =
                  object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                      loadProgress = newProgress
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                      if (!title.isNullOrBlank()) pageTitle = title
                    }
                  }
                webViewClient =
                  object : WebViewClient() {
                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                      if (!url.isNullOrBlank()) {
                        currentPageUrl = url
                        addressBar = url
                      }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                      val page = url ?: currentPageUrl
                      if (page.startsWith("http://", ignoreCase = true) || page.startsWith("https://", ignoreCase = true)) {
                        runUniversalPageScan(view, page)
                      }
                    }

                    override fun shouldInterceptRequest(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): WebResourceResponse? {
                      val reqUrl = request?.url?.toString().orEmpty()
                      if (MediaUrlClassifier.isMediaAssetUrl(reqUrl)) {
                        val reqHeaders = request?.requestHeaders
                        val ref =
                          reqHeaders?.entries?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                            ?: currentPageUrl
                        val origin =
                          reqHeaders?.entries?.firstOrNull { it.key.equals("Origin", ignoreCase = true) }?.value
                        post { recordSniffed(reqUrl, ref, origin) }
                      }
                      return super.shouldInterceptRequest(view, request)
                    }
                  }
                setDownloadListener(
                  DownloadListener { url, _, _, _, _ ->
                    if (url.startsWith("http", ignoreCase = true)) {
                      val cleanUrl = MediaUrlClassifier.stripByteRangeParams(url)
                      val ref = currentPageUrl
                      val headers =
                        buildMap {
                          put("User-Agent", SNIFFER_USER_AGENT)
                          if (ref.startsWith("http", true)) put("Referer", ref)
                          runCatching { CookieManager.getInstance().getCookie(cleanUrl) }
                            .getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?.let { put("Cookie", it) }
                        }
                      val meta = MediaUrlClassifier.classify(cleanUrl)
                      val kind =
                        when (meta.kind) {
                          MediaTrackKind.PROGRESSIVE -> SniffedTrackKind.PROGRESSIVE
                          MediaTrackKind.VIDEO_ONLY -> SniffedTrackKind.VIDEO_ONLY
                          MediaTrackKind.AUDIO_ONLY -> SniffedTrackKind.AUDIO_ONLY
                        }
                      val item =
                        SniffedMediaUrl(
                          url = cleanUrl,
                          label = buildSniffedLabel(cleanUrl, pageTitle),
                          pageUrl = ref,
                          headers = headers,
                          kind = kind,
                          assetId = meta.assetId,
                          isH264 = meta.isH264,
                          qualityScore = meta.qualityScore,
                          downloadTitle = pageTitle.take(40).ifBlank { "video" },
                          isManifest = meta.isManifest,
                        )
                      onDownloadUrl(item)
                    }
                  },
                )
                webViewRef = this
                loadUrl(startUrl)
              }
            },
          )

          // Caught Video Streams Bar
          androidx.compose.animation.AnimatedVisibility(
            visible = detectedUrls.isNotEmpty(),
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
          ) {
            Surface(
              color = Color(0xFF10141A).copy(alpha = 0.94f),
              border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
              shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Detected videos (${detectedUrls.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                  )
                  Text(
                    text = "Clear",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier =
                      Modifier
                        .clickable {
                          rawAssets.clear()
                          detectedUrls.clear()
                          synchronized(seenUrls) { seenUrls.clear() }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
                val top = detectedUrls.first()
                val statusHint =
                  when {
                    top.kind == SniffedTrackKind.PROGRESSIVE && top.isManifest ->
                      "HLS/DASH stream ready (video + audio for Stream)" to Color(0xFF34D399)
                    top.kind == SniffedTrackKind.PROGRESSIVE -> "Video + Audio ready (combined MP4)" to Color(0xFF34D399)
                    top.kind == SniffedTrackKind.VIDEO_ONLY && top.pairedAudioUrl != null ->
                      "Video + Audio paired — Stream & Download both have sound" to Color(0xFF34D399)
                    top.kind == SniffedTrackKind.VIDEO_ONLY ->
                      "Only video captured so far — play video 1s for audio" to Color(0xFFFBBF24)
                    else -> "Only audio captured so far — play video to capture picture" to Color(0xFFFBBF24)
                  }
                Text(
                  text = statusHint.first,
                  style = MaterialTheme.typography.labelSmall,
                  color = statusHint.second,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Button(
                    onClick = { onDownloadUrl(top) },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(Icons.RoundedFilled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                      text = if (!refreshTargetTitle.isNullOrBlank()) "Use to refresh" else "Download",
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                    )
                  }
                  if (refreshTargetTitle.isNullOrBlank()) {
                    FilledTonalButton(
                      onClick = { onStreamUrl(top) },
                      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                      shape = CircleShape,
                      modifier = Modifier.weight(1f),
                    ) {
                      Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Stream", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                  }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                  items(detectedUrls, key = { it.url }) { item ->
                    Surface(
                      onClick = { onDownloadUrl(item) },
                      shape = CircleShape,
                      color = Color.White.copy(alpha = 0.12f),
                      border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.22f)),
                    ) {
                      Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
  }
}

private const val SNIFFER_USER_AGENT =
  "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private const val UNIVERSAL_MEDIA_SCAN_JS = """
(function() {
  try {
    var out = [];
    var seen = {};
    function unescapeUrl(u) {
      return u
        .replace(/\\\//g, '/')
        .replace(/\\u0026/g, '&')
        .replace(/\\u0025/g, '%')
        .replace(/\\u003d/gi, '=')
        .replace(/\\u003f/gi, '?')
        .replace(/&amp;/g, '&');
    }
    function looksMedia(u) {
      var l = u.toLowerCase();
      if (l.indexOf('http') !== 0) return false;
      if (/\.(?:jpg|jpeg|png|webp|gif|svg|css|js|woff2?|ttf|vtt|srt|ts|m4s)(?:[?#]|$)/.test(l)) return false;
      return /\.(?:mp4|m4v|mkv|webm|mov|m4a|aac|opus|ogg|weba|mp3|m3u8|mpd)(?:[?#]|$)/.test(l) ||
        l.indexOf('mime=video') !== -1 || l.indexOf('mime=audio') !== -1 ||
        l.indexOf('mime_type=video') !== -1 || l.indexOf('mime_type=audio') !== -1 ||
        l.indexOf('videoplayback') !== -1 || l.indexOf('dash_') !== -1 ||
        l.indexOf('v.redd.it/') !== -1 || l.indexOf('video_') !== -1;
    }
    function push(u) {
      if (!u || typeof u !== 'string') return;
      u = unescapeUrl(u.trim());
      if (!looksMedia(u)) return;
      if (seen[u]) return;
      seen[u] = true;
      out.push(u);
    }
    var mediaEls = document.querySelectorAll('video, audio, source');
    for (var i = 0; i < mediaEls.length; i++) {
      push(mediaEls[i].currentSrc || mediaEls[i].src);
    }
    var metas = document.querySelectorAll('meta[property="og:video"], meta[property="og:video:secure_url"], meta[name="twitter:player:stream"]');
    for (var j = 0; j < metas.length; j++) {
      push(metas[j].content);
    }
    if (window.performance && typeof performance.getEntriesByType === 'function') {
      var entries = performance.getEntriesByType('resource');
      for (var k = Math.max(0, entries.length - 120); k < entries.length; k++) {
        push(entries[k].name);
      }
    }
    var html = document.documentElement ? document.documentElement.innerHTML : '';
    var patterns = [
      /"(?:video_url|browser_native_hd_url|browser_native_sd_url|playable_url_quality_hd|playable_url|hd_src(?:_no_ratelimit)?|sd_src(?:_no_ratelimit)?|fallback_url|hls_url|dash_url|manifest_url|audio_url|contentUrl)"\s*:\s*"(https?:[^"]+)"/gi
    ];
    for (var p = 0; p < patterns.length; p++) {
      var m;
      while ((m = patterns[p].exec(html)) !== null) { push(m[1]); }
    }
    return JSON.stringify(out.slice(0, 24));
  } catch (e) {
    return '[]';
  }
})();
"""

private fun buildSniffedLabel(url: String, pageTitle: String): String {
  val ext =
    when {
      MediaUrlClassifier.isAudioOnlyUrl(url) -> "Audio"
      url.contains(".m3u8", true) -> "HLS"
      url.contains(".mpd", true) -> "DASH"
      url.contains(".webm", true) -> "WEBM"
      url.contains(".mkv", true) -> "MKV"
      else -> "MP4"
    }
  val base = pageTitle.takeIf { it.isNotBlank() }?.take(24) ?: Uri.parse(url).host.orEmpty()
  return "$ext · $base"
}
