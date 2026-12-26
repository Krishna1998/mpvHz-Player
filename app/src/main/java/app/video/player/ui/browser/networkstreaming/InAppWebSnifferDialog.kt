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

data class SniffedMediaUrl(
  val url: String,
  val label: String,
  val pageUrl: String,
  val headers: Map<String, String>,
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
  val detectedUrls = remember { mutableStateListOf<SniffedMediaUrl>() }
  val seenUrls = remember { HashSet<String>() }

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
    val label = buildSniffedLabel(clean, pageTitle)
    // Prefer full/video tracks at the top so the primary Download/Stream buttons target video first.
    val isAudioTrack = isLikelyDashAudioUrl(clean)
    val entry = SniffedMediaUrl(url = clean, label = label, pageUrl = referer, headers = headers)
    if (isAudioTrack) {
      detectedUrls.add(entry)
    } else {
      detectedUrls.add(0, entry)
    }
    if (detectedUrls.size > 12) detectedUrls.removeAt(detectedUrls.lastIndex)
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
                      val item = SniffedMediaUrl(cleanUrl, buildSniffedLabel(cleanUrl, pageTitle), ref, headers)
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
                          detectedUrls.clear()
                          synchronized(seenUrls) { seenUrls.clear() }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                  )
                }
                val top = detectedUrls.first()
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
