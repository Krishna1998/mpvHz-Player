/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.annotation.SuppressLint
import android.net.Uri
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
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
      audioAssets.lastOrNull { it.pageUrl == video.pageUrl }?.let { return it }
      return audioAssets.lastOrNull()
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

    val sortedVideos =
      videoOnlyAssets.sortedWith(
        compareByDescending<RawSniffedAsset> { findBestAudio(it) != null }
          .thenByDescending { it.isH264 }
          .thenByDescending { it.qualityScore },
      )

    val combined = ArrayList<SniffedMediaUrl>()
    progressiveAssets.forEach { asset ->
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
        )
    }

    sortedVideos.forEach { asset ->
      val pairedAudio = findBestAudio(asset)
      val alternates =
        sortedVideos
          .filter { other ->
            other.url != asset.url &&
              (
                (!asset.assetId.isNullOrBlank() && other.assetId == asset.assetId) ||
                  other.pageUrl == asset.pageUrl
              )
          }.map { it.url }
      val resText = asset.resolutionLabel?.let { " · $it" }.orEmpty()
      val codecText =
        when {
          asset.isH264 -> " H.264"
          asset.vencodeTag?.contains("vp9", true) == true -> " VP9"
          asset.vencodeTag?.contains("av1", true) == true -> " AV1"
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

  fun recordSniffed(candidateUrl: String, referer: String) {
    val raw = candidateUrl.trim()
    if (!looksLikeVideoAsset(raw)) return
    // Strip CDN byte-range fragment params (e.g. Instagram/Facebook bytestart/byteend) so mpv
    // and the downloader receive the full MP4 with its ftyp/moov/tfhd header instead of a mid-file chunk.
    val clean = stripByteRangeParams(raw)
    synchronized(seenUrls) {
      if (!seenUrls.add(clean)) return
    }
    val headers =
      buildMap {
        put("User-Agent", SNIFFER_USER_AGENT)
        if (referer.startsWith("http", ignoreCase = true)) put("Referer", referer)
        runCatching { CookieManager.getInstance().getCookie(clean) }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
          ?.let { put("Cookie", it) }
      }
    val meta = parseSniffedAssetMetadata(clean)
    rawAssets.add(
      RawSniffedAsset(
        url = clean,
        pageUrl = referer,
        headers = headers,
        pageTitle = pageTitle,
        kind = meta.kind,
        assetId = meta.assetId,
        vencodeTag = meta.vencodeTag,
        isH264 = meta.isH264,
        qualityScore = meta.qualityScore,
        resolutionLabel = meta.resolutionLabel,
      ),
    )
    if (rawAssets.size > 30) {
      val removed = rawAssets.removeAt(0)
      synchronized(seenUrls) { seenUrls.remove(removed.url) }
    }
    rebuildDetectedList()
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
                      val lower = page.lowercase()
                      if (lower.contains("instagram.com") || lower.contains("facebook.com") || lower.contains("fb.watch")) {
                        view?.evaluateJavascript(PROGRESSIVE_SCAN_JS) { result ->
                          if (result.isNullOrBlank() || result == "null") return@evaluateJavascript
                          runCatching {
                            val decoded = JSONTokener(result).nextValue() as? String ?: return@runCatching
                            val arr = JSONArray(decoded)
                            for (i in 0 until arr.length()) {
                              val found = arr.optString(i)
                              if (found.startsWith("http", ignoreCase = true)) {
                                post { recordSniffed(found, page) }
                              }
                            }
                          }
                        }
                      }
                    }

                    override fun shouldInterceptRequest(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): WebResourceResponse? {
                      val reqUrl = request?.url?.toString().orEmpty()
                      if (looksLikeVideoAsset(reqUrl)) {
                        val ref = request?.requestHeaders?.get("Referer") ?: currentPageUrl
                        post { recordSniffed(reqUrl, ref) }
                      }
                      return super.shouldInterceptRequest(view, request)
                    }
                  }
                setDownloadListener(
                  DownloadListener { url, _, _, _, _ ->
                    if (url.startsWith("http", ignoreCase = true)) {
                      val cleanUrl = stripByteRangeParams(url)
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
                      val meta = parseSniffedAssetMetadata(cleanUrl)
                      val item =
                        SniffedMediaUrl(
                          url = cleanUrl,
                          label = buildSniffedLabel(cleanUrl, pageTitle),
                          pageUrl = ref,
                          headers = headers,
                          kind = meta.kind,
                          assetId = meta.assetId,
                          isH264 = meta.isH264,
                          qualityScore = meta.qualityScore,
                          downloadTitle = pageTitle.take(40).ifBlank { "video" },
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
                    top.kind == SniffedTrackKind.PROGRESSIVE -> "Video + Audio ready (combined MP4)" to Color(0xFF34D399)
                    top.kind == SniffedTrackKind.VIDEO_ONLY && top.pairedAudioUrl != null ->
                      "Video + Audio paired — will auto-mix to MP4" to Color(0xFF34D399)
                    top.kind == SniffedTrackKind.VIDEO_ONLY ->
                      "Only video captured so far — play reel 1s for audio" to Color(0xFFFBBF24)
                    else -> "Only audio captured so far — play reel for video" to Color(0xFFFBBF24)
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

private const val PROGRESSIVE_SCAN_JS = """
(function() {
  try {
    var out = [];
    var seen = {};
    function push(u) {
      if (!u || typeof u !== 'string') return;
      u = u.replace(/\\\//g, '/').replace(/\\u0026/g, '&').replace(/\\u0025/g, '%').replace(/\\u003d/gi, '=').replace(/\\u003f/gi, '?').replace(/&amp;/g, '&');
      if (u.indexOf('http') !== 0) return;
      if (u.indexOf('.mp4') === -1 && u.indexOf('video_') === -1) return;
      if (seen[u]) return;
      seen[u] = true;
      out.push(u);
    }
    var html = document.documentElement ? document.documentElement.innerHTML : '';
    var patterns = [
      /"video_url"\s*:\s*"(https?:[^"]+)"/gi,
      /"browser_native_hd_url"\s*:\s*"(https?:[^"]+)"/gi,
      /"browser_native_sd_url"\s*:\s*"(https?:[^"]+)"/gi,
      /"playable_url_quality_hd"\s*:\s*"(https?:[^"]+)"/gi,
      /"playable_url"\s*:\s*"(https?:[^"]+)"/gi,
      /"hd_src(?:_no_ratelimit)?"\s*:\s*"(https?:[^"]+)"/gi,
      /"sd_src(?:_no_ratelimit)?"\s*:\s*"(https?:[^"]+)"/gi
    ];
    for (var p = 0; p < patterns.length; p++) {
      var m;
      while ((m = patterns[p].exec(html)) !== null) { push(m[1]); }
    }
    var vids = document.querySelectorAll('video, source');
    for (var i = 0; i < vids.length; i++) {
      push(vids[i].currentSrc || vids[i].src);
    }
    return JSON.stringify(out.slice(0, 12));
  } catch (e) {
    return '[]';
  }
})();
"""

private data class SniffedAssetMeta(
  val kind: SniffedTrackKind,
  val assetId: String?,
  val vencodeTag: String?,
  val isH264: Boolean,
  val qualityScore: Int,
  val resolutionLabel: String?,
)

private fun parseSniffedAssetMetadata(url: String): SniffedAssetMeta {
  val lower = url.lowercase()
  var vencodeTag: String? = null
  var assetId: String? = null
  runCatching {
    val efg = Uri.parse(url).getQueryParameter("efg")
    if (!efg.isNullOrBlank()) {
      val padded =
        when (efg.length % 4) {
          2 -> "$efg=="
          3 -> "$efg="
          else -> efg
        }
      val decoded =
        runCatching { Base64.decode(padded, Base64.URL_SAFE or Base64.NO_WRAP) }
          .getOrElse { Base64.decode(padded, Base64.DEFAULT) }
          .toString(Charsets.UTF_8)
      val json = JSONObject(decoded)
      vencodeTag = json.optString("vencode_tag").takeIf { it.isNotBlank() }
      assetId = json.opt("xpv_asset_id")?.toString()?.takeIf { it.isNotBlank() && it != "null" }
    }
  }
  val tagLower = vencodeTag?.lowercase().orEmpty()
  val isMetaDashCdn = lower.contains("cdninstagram.com") || lower.contains("fbcdn.net")
  val isAudio =
    tagLower.contains("audio") ||
      tagLower.contains("heaac") ||
      tagLower.contains("aac") ||
      tagLower.contains("opus") ||
      isLikelyDashAudioUrl(url)
  val isProgressive =
    tagLower.contains("progressive") ||
      (!isAudio && !isMetaDashCdn && !tagLower.contains("dash_")) ||
      (!isAudio && isMetaDashCdn && tagLower.isBlank() && lower.contains("_n.mp4") && !lower.contains("dash"))
  val kind =
    when {
      isAudio -> SniffedTrackKind.AUDIO_ONLY
      isProgressive -> SniffedTrackKind.PROGRESSIVE
      else -> SniffedTrackKind.VIDEO_ONLY
    }
  val isH264 =
    tagLower.contains("h264") ||
      tagLower.contains("avc") ||
      tagLower.contains("baseline") ||
      tagLower.contains("main") ||
      tagLower.contains("high") ||
      tagLower.contains("progressive") ||
      (!tagLower.contains("vp9") && !tagLower.contains("av1") && !tagLower.contains("vp8"))
  val resMatch = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE).find(tagLower)
    ?: Regex("""\.(1080|720|540|480|360)\.""").find(tagLower)
  val qualityScore = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
    ?: when {
      tagLower.contains("hd") -> 720
      tagLower.contains("sd") -> 480
      else -> 0
    }
  val resolutionLabel = if (qualityScore > 0) "${qualityScore}p" else null
  return SniffedAssetMeta(
    kind = kind,
    assetId = assetId,
    vencodeTag = vencodeTag,
    isH264 = isH264,
    qualityScore = qualityScore,
    resolutionLabel = resolutionLabel,
  )
}

private fun looksLikeVideoAsset(url: String): Boolean {
  val lower = url.lowercase()
  if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
  if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
    lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".css") ||
    lower.endsWith(".js") || lower.endsWith(".svg") || lower.endsWith(".woff2")
  ) {
    return false
  }
  val path = lower.substringBefore('?')
  return path.endsWith(".mp4") || path.endsWith(".mkv") || path.endsWith(".webm") ||
    path.endsWith(".mov") || path.endsWith(".m3u8") || path.endsWith(".mpd") ||
    lower.contains("v1.pinimg.com/videos/") ||
    (lower.contains("cdninstagram.com") && lower.contains(".mp4")) ||
    (lower.contains("fbcdn.net") && lower.contains(".mp4")) ||
    (lower.contains("twimg.com") && lower.contains(".mp4"))
}

private fun stripByteRangeParams(rawUrl: String): String {
  if (!rawUrl.contains("bytestart=", ignoreCase = true) &&
    !rawUrl.contains("byteend=", ignoreCase = true) &&
    !rawUrl.contains("range=", ignoreCase = true)
  ) {
    return rawUrl
  }
  return runCatching {
    val uri = Uri.parse(rawUrl)
    val builder = uri.buildUpon().clearQuery()
    for (key in uri.queryParameterNames) {
      val k = key.lowercase()
      if (k == "bytestart" || k == "byteend" || k == "range") continue
      for (value in uri.getQueryParameters(key)) {
        builder.appendQueryParameter(key, value)
      }
    }
    builder.build().toString()
  }.getOrDefault(rawUrl)
}

private fun isLikelyDashAudioUrl(url: String): Boolean {
  val lower = url.lowercase()
  return lower.contains("mime=audio") ||
    lower.contains("dash_ln_heaac") ||
    lower.contains("dash_heaac") ||
    lower.contains("dash_audio") ||
    lower.contains("audio_only") ||
    lower.contains(".m4a")
}

private fun buildSniffedLabel(url: String, pageTitle: String): String {
  val ext =
    when {
      isLikelyDashAudioUrl(url) -> "Audio"
      url.contains(".m3u8", true) -> "HLS"
      url.contains(".mpd", true) -> "DASH"
      url.contains(".webm", true) -> "WEBM"
      url.contains(".mkv", true) -> "MKV"
      else -> "MP4"
    }
  val base = pageTitle.takeIf { it.isNotBlank() }?.take(24) ?: Uri.parse(url).host.orEmpty()
  return "$ext · $base"
}
