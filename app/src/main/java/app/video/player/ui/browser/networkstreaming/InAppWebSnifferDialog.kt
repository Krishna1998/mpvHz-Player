/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Bundle
import android.os.Message
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import app.video.player.domain.download.MediaTrackKind
import app.video.player.domain.download.MediaUrlClassifier
import app.video.player.preferences.DownloadPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONTokener
import org.koin.compose.koinInject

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
  val masterUrl: String? = null,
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
 * Process-local lightweight browser session cache. Stores `WebView.saveState(Bundle)`, last page,
 * title, captured streams, and blocked counter so minimizing/closing the browser preserves the
 * exact page and back/forward history without keeping a leaked Activity or background WebView alive.
 */
private object SnifferBrowserSession {
  var webViewState: Bundle? = null
  var lastPageUrl: String = ""
  var lastPageTitle: String = ""
  var savedRawAssets: List<RawSniffedAsset> = emptyList()
  var savedDetectedUrls: List<SniffedMediaUrl> = emptyList()
  var savedExpandedMasters: Set<String> = emptySet()
  var blockedCount: Int = 0

  fun clear() {
    webViewState = null
    lastPageUrl = ""
    lastPageTitle = ""
    savedRawAssets = emptyList()
    savedDetectedUrls = emptyList()
    savedExpandedMasters = emptySet()
    blockedCount = 0
  }
}

private val TRACKING_QUERY_PARAMS =
  setOf("utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "igshid", "ref")

private val GENERIC_MEDIA_PATHS =
  setOf("/videoplayback", "/watch", "/stream", "/media", "/index", "/manifest")

private fun canonicalPageKey(pageUrl: String): String {
  val parsed = runCatching { Uri.parse(pageUrl.trim()) }.getOrNull() ?: return pageUrl.trim().lowercase()
  val host = parsed.host?.lowercase()?.removePrefix("www.").orEmpty()
  val path = parsed.path.orEmpty().trimEnd('/').lowercase()
  val keptParams =
    parsed.queryParameterNames
      .filter { it.lowercase() !in TRACKING_QUERY_PARAMS }
      .sorted()
      .mapNotNull { key -> parsed.getQueryParameter(key)?.let { "${key.lowercase()}=$it" } }
  return if (keptParams.isEmpty()) "$host$path" else "$host$path?${keptParams.joinToString("&")}"
}

private fun canonicalMediaKey(rawUrl: String): String {
  val parsed = runCatching { Uri.parse(rawUrl.trim()) }.getOrNull() ?: return rawUrl.trim().lowercase()
  val host = parsed.host?.lowercase().orEmpty()
  val path = parsed.path.orEmpty().trimEnd('/').lowercase()
  val isGeneric = GENERIC_MEDIA_PATHS.any { path == it || path.endsWith(it) }
  if (!isGeneric) return "$host$path"
  val idParams =
    listOf("id", "itag", "v", "viewkey", "docid")
      .mapNotNull { key -> parsed.getQueryParameter(key)?.let { "$key=$it" } }
  return if (idParams.isEmpty()) "$host$path" else "$host$path?${idParams.joinToString("&")}"
}

private val QUICK_BOOKMARKS =
  listOf(
    "DuckDuckGo" to "https://duckduckgo.com/",
    "Instagram" to "https://www.instagram.com/",
    "Facebook" to "https://www.facebook.com/",
    "Pinterest" to "https://www.pinterest.com/",
    "Reddit" to "https://www.reddit.com/",
    "X" to "https://x.com/",
  )

/**
 * Lightweight built-in Android WebView browser with persistent session restore, universal + custom
 * ad/betting/popup blocking, desktop mode toggle, and automatic audio/video stream sniffing.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppWebSnifferDialog(
  initialUrl: String,
  refreshTargetTitle: String? = null,
  onDismiss: () -> Unit,
  onStreamUrl: (SniffedMediaUrl, List<SniffedMediaUrl>) -> Unit,
  onDownloadUrl: (SniffedMediaUrl) -> Unit,
) {
  val context = LocalContext.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val coroutineScope = rememberCoroutineScope()
  val downloadPreferences = koinInject<DownloadPreferences>()
  val okHttpClient = koinInject<OkHttpClient>()

  val adBlockEnabled by downloadPreferences.browserAdBlockEnabled.collectAsState()
  val popupBlockEnabled by downloadPreferences.browserPopupBlockEnabled.collectAsState()
  val cosmeticBlockEnabled by downloadPreferences.browserCosmeticBlockEnabled.collectAsState()
  val desktopMode by downloadPreferences.browserDesktopMode.collectAsState()
  val customBlocklist by downloadPreferences.browserCustomBlocklist.collectAsState()
  val allowlist by downloadPreferences.browserAllowlist.collectAsState()
  val filterListUrl by downloadPreferences.browserFilterListUrl.collectAsState()
  val enabledPresetsRaw by downloadPreferences.browserEnabledFilterPresets.collectAsState()
  val lastSyncMs by downloadPreferences.browserFiltersLastSyncMs.collectAsState()
  val adBlockStats by BrowserAdBlocker.stats.collectAsState()

  val enabledPresets =
    remember(enabledPresetsRaw) {
      enabledPresetsRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

  val latestAdBlockEnabled by rememberUpdatedState(adBlockEnabled)
  val latestPopupBlockEnabled by rememberUpdatedState(popupBlockEnabled)
  val latestCosmeticBlockEnabled by rememberUpdatedState(cosmeticBlockEnabled)

  LaunchedEffect(customBlocklist, allowlist) {
    BrowserAdBlocker.updateUserRules(customBlocklist, allowlist)
  }

  // Load cached uBlock Origin / EasyList rules from disk and auto-sync in background on first run
  // or when the cache is older than 3 days.
  LaunchedEffect(Unit) {
    BrowserAdBlocker.ensureLoadedFromDisk(context)
    val now = System.currentTimeMillis()
    val needsSync =
      BrowserAdBlocker.remoteRuleCount() == 0 ||
        (now - lastSyncMs) > BrowserAdBlocker.AUTO_SYNC_INTERVAL_MS
    if (adBlockEnabled && needsSync && enabledPresets.isNotEmpty()) {
      BrowserAdBlocker.syncFilterLists(
        context = context,
        enabledPresetIds = enabledPresets,
        customListUrl = filterListUrl,
        okHttpClient = okHttpClient,
      ).onSuccess {
        downloadPreferences.browserFiltersLastSyncMs.set(System.currentTimeMillis())
      }
    }
  }

  val explicitUrl =
    remember(initialUrl) {
      val trimmed = initialUrl.trim()
      when {
        trimmed.isBlank() -> ""
        trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
        trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
        else -> "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
      }
    }

  val restoredUrl =
    remember {
      SnifferBrowserSession.lastPageUrl.takeIf { it.isNotBlank() }
        ?: downloadPreferences.browserLastUrl.get().takeIf { it.startsWith("http", true) }
        ?: ""
    }

  val startUrl =
    remember {
      when {
        explicitUrl.isNotBlank() -> explicitUrl
        restoredUrl.isNotBlank() -> restoredUrl
        else -> "https://duckduckgo.com/"
      }
    }

  var addressBar by remember { mutableStateOf(startUrl) }
  var currentPageUrl by remember { mutableStateOf(startUrl) }
  val activePageUrlRef = remember { java.util.concurrent.atomic.AtomicReference(startUrl) }
  val lastSniffPageKeyRef = remember { java.util.concurrent.atomic.AtomicReference(SmartMediaSniffer.pageNavigationKey(startUrl)) }
  val sniffGenRef = remember { java.util.concurrent.atomic.AtomicInteger(0) }
  var pageTitle by remember { mutableStateOf(SnifferBrowserSession.lastPageTitle) }
  var loadProgress by remember { mutableIntStateOf(0) }
  var canGoBack by remember { mutableStateOf(false) }
  var canGoForward by remember { mutableStateOf(false) }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var blockedCount by remember { mutableIntStateOf(SnifferBrowserSession.blockedCount) }
  var showMenu by remember { mutableStateOf(false) }
  var showAdBlockDialog by remember { mutableStateOf(false) }
  var showBookmarksBar by remember { mutableStateOf(false) }
  var showDetectedPanel by remember { mutableStateOf(true) }
  var selectedMediaUrl by remember { mutableStateOf<String?>(null) }
  var pendingDownloadItem by remember { mutableStateOf<SniffedMediaUrl?>(null) }
  var pendingStreamItem by remember { mutableStateOf<SniffedMediaUrl?>(null) }
  var pendingFileName by remember { mutableStateOf("") }

  val rawAssets = remember { SnifferBrowserSession.savedRawAssets.toMutableList() }
  val detectedUrls = remember { mutableStateListOf<SniffedMediaUrl>().apply { addAll(SnifferBrowserSession.savedDetectedUrls) } }
  var lastDetectedUrls by remember { mutableStateOf(SnifferBrowserSession.savedDetectedUrls) }
  val seenUrls = remember { HashSet<String>().apply { rawAssets.forEach { add(it.url) } } }
  val expandedMasters = remember { HashSet<String>(SnifferBrowserSession.savedExpandedMasters) }
  val probingMasters = remember { HashSet<String>() }

  val activeUserAgent = if (desktopMode) SNIFFER_DESKTOP_UA else SNIFFER_MOBILE_UA
  val currentSiteAllowlisted = BrowserAdBlocker.isHostAllowlisted(currentPageUrl)
  val isHttps = currentPageUrl.startsWith("https://", ignoreCase = true)

  fun persistSession(view: WebView? = webViewRef) {
    if (view != null) {
      val bundle = Bundle()
      runCatching { view.saveState(bundle) }
      if (!bundle.isEmpty) {
        SnifferBrowserSession.webViewState = bundle
      }
    }
    SnifferBrowserSession.lastPageUrl = currentPageUrl
    SnifferBrowserSession.lastPageTitle = pageTitle
    SnifferBrowserSession.savedRawAssets = rawAssets.toList()
    SnifferBrowserSession.savedDetectedUrls = detectedUrls.toList()
    SnifferBrowserSession.savedExpandedMasters = expandedMasters.toSet()
    SnifferBrowserSession.blockedCount = blockedCount
    if (currentPageUrl.startsWith("http", ignoreCase = true)) {
      downloadPreferences.browserLastUrl.set(currentPageUrl)
    }
  }

  fun rebuildDetectedList() {
    val usableAssets = rawAssets.filterNot { MediaUrlClassifier.isTinyJunkMediaUrl(it.url) }
    val audioAssets = usableAssets.filter { it.kind == SniffedTrackKind.AUDIO_ONLY }
    val videoOnlyAssets = usableAssets.filter { it.kind == SniffedTrackKind.VIDEO_ONLY }
    val progressiveAssets = usableAssets.filter { it.kind == SniffedTrackKind.PROGRESSIVE }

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

    fun cleanSiteTitle(raw: String): String =
      raw
        .replace(Regex("""\s+"""), " ")
        .trim()
        .replace(Regex("""\s*[-|–—]\s*(?:YouTube|Instagram|Facebook|Reddit|Pinterest|X|Twitter|Pornhub(?:\.com|\.org)?|XVideos(?:\.com)?|XHamster(?:\.com)?|Vimeo|Dailymotion|TikTok)\s*$""", RegexOption.IGNORE_CASE), "")
        .trim()

    fun isJunkTitle(text: String): Boolean {
      val t = text.trim().lowercase()
      if (t.isBlank()) return true
      return Regex("""^(?:\d{3,4}p|4k|2k|hd|sd|video|audio|download|stream|index|master|playlist)$""").matches(t)
    }

    fun buildCleanTitle(asset: RawSniffedAsset): String {
      val cleaned = cleanSiteTitle(asset.pageTitle).ifBlank { cleanSiteTitle(pageTitle) }
      val base =
        if (!isJunkTitle(cleaned)) {
          cleaned.take(64)
        } else {
          val host = Uri.parse(asset.url).host.orEmpty().removePrefix("www.").substringBefore('.')
          if (host.isNotBlank()) "${host}_video" else "video"
        }
      val res = asset.resolutionLabel.orEmpty()
      return if (res.isNotBlank() && !base.contains(res, ignoreCase = true)) {
        "${base}_$res"
      } else {
        base
      }
    }

    val directProgressive =
      progressiveAssets.filterNot { it.isManifest }.sortedWith(
        compareByDescending<RawSniffedAsset> { it.qualityScore }
          .thenByDescending { it.isH264 },
      )
    val manifestProgressive =
      progressiveAssets.filter { it.isManifest }.sortedByDescending { it.qualityScore }

    val sortedVideos =
      videoOnlyAssets.sortedWith(
        compareByDescending<RawSniffedAsset> { findBestAudio(it) != null }
          .thenByDescending { it.qualityScore }
          .thenByDescending { it.isH264 },
      )
    val pairedVideos = sortedVideos.filter { findBestAudio(it) != null }
    val unpairedVideos = sortedVideos.filter { findBestAudio(it) == null }

    val playableItems = ArrayList<SniffedMediaUrl>()
    directProgressive.forEach { asset ->
      val resText = asset.resolutionLabel?.let { " · $it" }.orEmpty()
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(22) ?: Uri.parse(asset.url).host.orEmpty()
      playableItems +=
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

    fun appendVideoOnly(asset: RawSniffedAsset, target: MutableList<SniffedMediaUrl>) {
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
      target +=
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

    pairedVideos.forEach { appendVideoOnly(it, playableItems) }

    manifestProgressive.forEach { asset ->
      // Skip raw master playlist entry once its concrete 1080p/720p/480p/360p/240p variants are expanded.
      if (asset.url in expandedMasters) return@forEach
      val manifestTag = if (asset.url.contains(".mpd", ignoreCase = true)) "DASH (V+A)" else "HLS (V+A)"
      val resText = asset.resolutionLabel?.let { " · $it" }.orEmpty()
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(22) ?: Uri.parse(asset.url).host.orEmpty()
      playableItems +=
        SniffedMediaUrl(
          url = asset.url,
          label = "$manifestTag$resText · $base",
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

    // Sort ALL playable V+A entries strictly by real resolution descending (1080p HLS beats 240p preview MP4!),
    // preferring direct MP4 over HLS, H.264 over other codecs, and newest token on exact ties.
    // Then strictly deduplicate so only ONE entry per resolution (e.g. a single 1080p link) appears per video.
    val recencyByUrl = HashMap<String, Int>(rawAssets.size)
    rawAssets.forEachIndexed { index, asset -> recencyByUrl[asset.url] = index }

    fun scopeKeyFor(item: SniffedMediaUrl): String =
      when {
        !item.assetId.isNullOrBlank() -> "aid:${item.assetId}"
        item.pageUrl.startsWith("http", ignoreCase = true) -> "page:${canonicalPageKey(item.pageUrl)}"
        else -> "host:${runCatching { Uri.parse(item.url).host?.lowercase() }.getOrNull().orEmpty()}"
      }

    val seenPlayableKeys = HashSet<String>()
    val seenPlayableResolutions = HashSet<String>()
    val combined = ArrayList<SniffedMediaUrl>()
    playableItems
      .sortedWith(
        compareByDescending<SniffedMediaUrl> { it.qualityScore }
          .thenBy { it.isManifest }
          .thenByDescending { it.isH264 }
          .thenByDescending { recencyByUrl[it.url] ?: -1 },
      ).forEach { item ->
        val scope = scopeKeyFor(item)
        val key =
          if (item.qualityScore > 0) {
            "$scope|playable|q:${item.qualityScore}"
          } else {
            "$scope|playable|u:${canonicalMediaKey(item.url)}"
          }
        if (seenPlayableKeys.add(key)) {
          if (item.qualityScore > 0) {
            seenPlayableResolutions.add("$scope|q:${item.qualityScore}")
          }
          combined += item
        }
      }

    // Unpaired Video-only streams are intentionally omitted so the list only shows
    // complete Video+Audio streams or Audio-only options.

    val seenAudioKeys = HashSet<String>()
    audioAssets.asReversed().forEach { asset ->
      val base = asset.pageTitle.takeIf { it.isNotBlank() }?.take(22) ?: Uri.parse(asset.url).host.orEmpty()
      val candidate =
        SniffedMediaUrl(
          url = asset.url,
          label = "Audio Only · $base",
          pageUrl = asset.pageUrl,
          headers = asset.headers,
          kind = SniffedTrackKind.AUDIO_ONLY,
          assetId = asset.assetId,
          qualityScore = asset.qualityScore,
          downloadTitle = buildCleanTitle(asset) + "_audio",
        )
      val scope = scopeKeyFor(candidate)
      val key =
        if (asset.qualityScore > 0) {
          "$scope|audio|q:${asset.qualityScore}"
        } else {
          "$scope|audio|u:${canonicalMediaKey(asset.url)}"
        }
      if (seenAudioKeys.add(key)) {
        combined += candidate
      }
    }

    detectedUrls.clear()
    detectedUrls.addAll(combined.take(16))
    SnifferBrowserSession.savedRawAssets = rawAssets.toList()
    SnifferBrowserSession.savedDetectedUrls = detectedUrls.toList()
    SnifferBrowserSession.savedExpandedMasters = expandedMasters.toSet()
    if (detectedUrls.isNotEmpty()) {
      lastDetectedUrls = detectedUrls.toList()
      if (selectedMediaUrl == null || detectedUrls.none { it.url == selectedMediaUrl }) {
        selectedMediaUrl = detectedUrls.first().url
      }
      showDetectedPanel = true
    } else {
      lastDetectedUrls = emptyList()
    }
  }

  fun recordSniffed(
    candidateUrl: String,
    pageUrl: String,
    httpReferer: String? = null,
    origin: String? = null,
  ) {
    val raw = candidateUrl.trim()
    if (!MediaUrlClassifier.isMediaAssetUrl(raw)) return
    val currentKey = lastSniffPageKeyRef.get()
    val urlKey = SmartMediaSniffer.pageNavigationKey(pageUrl)
    // Ignore stale interceptions belonging to a previous page after navigation.
    if (currentKey.isNotBlank() && urlKey.isNotBlank() && urlKey != currentKey) return
    val genAtRecord = sniffGenRef.get()
    val clean = MediaUrlClassifier.stripByteRangeParams(raw)
    synchronized(seenUrls) {
      if (!seenUrls.add(clean)) return
    }
    val effectiveReferer =
      httpReferer?.takeIf { it.startsWith("http", ignoreCase = true) }
        ?: pageUrl.takeIf { it.startsWith("http", ignoreCase = true) }
    val headers =
      buildMap {
        put("User-Agent", activeUserAgent)
        if (!effectiveReferer.isNullOrBlank()) put("Referer", effectiveReferer)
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
    val canonicalKey = canonicalMediaKey(clean)
    val existingCanonicalIdx = rawAssets.indexOfFirst { canonicalMediaKey(it.url) == canonicalKey && it.kind == kind && it.qualityScore == meta.qualityScore }
    if (existingCanonicalIdx >= 0) {
      val old = rawAssets.removeAt(existingCanonicalIdx)
      synchronized(seenUrls) { seenUrls.remove(old.url) }
    }
    rawAssets.add(
      RawSniffedAsset(
        url = clean,
        pageUrl = pageUrl,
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

    // Expand HLS master playlists (.m3u8) into real 1080p/720p/480p/360p/240p options asynchronously!
    if (meta.isManifest && clean.contains(".m3u8", ignoreCase = true) && clean !in expandedMasters && synchronized(probingMasters) { probingMasters.add(clean) }) {
      val capturedTitle = pageTitle
      coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val variants =
          runCatching {
            val reqBuilder = okhttp3.Request.Builder().url(clean).get()
            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val body = resp.body.string().take(131_072)
              MediaUrlClassifier.parseHlsMasterVariants(body, resp.request.url.toString())
            }
          }.getOrDefault(emptyList())
        if (variants.isNotEmpty()) {
          kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
            if (sniffGenRef.get() != genAtRecord) return@withContext
            expandedMasters.add(clean)
            variants.forEach { v ->
              if (synchronized(seenUrls) { seenUrls.add(v.url) }) {
                rawAssets.add(
                  RawSniffedAsset(
                    url = v.url,
                    pageUrl = pageUrl,
                    headers = headers,
                    pageTitle = capturedTitle.ifBlank { pageTitle },
                    kind = SniffedTrackKind.PROGRESSIVE,
                    assetId = meta.assetId,
                    vencodeTag = null,
                    isH264 = true,
                    qualityScore = v.height,
                    resolutionLabel = v.resolutionLabel,
                    isManifest = true,
                    groupKey = meta.groupKey,
                  ),
                )
              }
            }
            rebuildDetectedList()
          }
        }
      }
    }
  }

  fun clearDetectedMedia() {
    sniffGenRef.incrementAndGet()
    rawAssets.clear()
    detectedUrls.clear()
    lastDetectedUrls = emptyList()
    expandedMasters.clear()
    probingMasters.clear()
    selectedMediaUrl = null
    SnifferBrowserSession.savedRawAssets = emptyList()
    SnifferBrowserSession.savedDetectedUrls = emptyList()
    SnifferBrowserSession.savedExpandedMasters = emptySet()
    synchronized(seenUrls) { seenUrls.clear() }
  }

  fun resetSniffIfNewPage(newUrl: String, force: Boolean = false): Boolean {
    val key = SmartMediaSniffer.pageNavigationKey(newUrl)
    if (!force && (key.isBlank() || key == lastSniffPageKeyRef.get())) return false
    if (key.isNotBlank()) lastSniffPageKeyRef.set(key)
    clearDetectedMedia()
    return true
  }

  fun runUniversalPageScan(view: WebView?, page: String) {
    if (view == null) return
    val scanGen = sniffGenRef.get()
    view.evaluateJavascript(UNIVERSAL_MEDIA_SCAN_JS) { result ->
      if (sniffGenRef.get() != scanGen) return@evaluateJavascript
      if (result.isNullOrBlank() || result == "null") return@evaluateJavascript
      runCatching {
        val decoded = JSONTokener(result).nextValue() as? String ?: return@runCatching
        val obj = org.json.JSONObject(decoded)
        val bestTitle = obj.optString("title").trim()
        if (bestTitle.isNotBlank()) {
          view.post {
            if (sniffGenRef.get() != scanGen) return@post
            if (pageTitle.isBlank() || bestTitle.length > pageTitle.length) {
              pageTitle = bestTitle
              SnifferBrowserSession.lastPageTitle = bestTitle
              for (idx in rawAssets.indices) {
                if (rawAssets[idx].pageTitle.isBlank() || rawAssets[idx].pageTitle.length < bestTitle.length) {
                  rawAssets[idx] = rawAssets[idx].copy(pageTitle = bestTitle)
                }
              }
              if (rawAssets.isNotEmpty()) rebuildDetectedList()
            }
          }
        }
        val arr = obj.optJSONArray("urls") ?: JSONArray()
        for (i in 0 until arr.length()) {
          val found = arr.optString(i)
          if (found.startsWith("http", ignoreCase = true)) {
            view.post {
              if (sniffGenRef.get() == scanGen) {
                recordSniffed(found, page)
              }
            }
          }
        }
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
    currentPageUrl = url
    activePageUrlRef.set(url)
    showBookmarksBar = false
    keyboardController?.hide()
    webViewRef?.loadUrl(url)
  }

  fun updateNavFlags(view: WebView?) {
    canGoBack = view?.canGoBack() == true
    canGoForward = view?.canGoForward() == true
  }

  fun minimizeAndSave() {
    keyboardController?.hide()
    persistSession(webViewRef)
    onDismiss()
  }

  // Immediately collapse any restored duplicates when the browser reopens.
  LaunchedEffect(Unit) {
    if (rawAssets.isNotEmpty()) {
      rebuildDetectedList()
    }
  }

  // Run one delayed follow-up scan after page change instead of polling the full DOM endlessly.
  LaunchedEffect(webViewRef, currentPageUrl) {
    val wv = webViewRef ?: return@LaunchedEffect
    val page = currentPageUrl
    if (!page.startsWith("http", ignoreCase = true)) return@LaunchedEffect
    delay(1_800L)
    runUniversalPageScan(wv, page)
  }

  LaunchedEffect(desktopMode, webViewRef) {
    val wv = webViewRef ?: return@LaunchedEffect
    if (wv.settings.userAgentString != activeUserAgent) {
      wv.settings.userAgentString = activeUserAgent
      wv.settings.useWideViewPort = desktopMode
      wv.settings.loadWithOverviewMode = desktopMode
      wv.reload()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      persistSession(webViewRef)
      webViewRef?.apply {
        onPause()
        stopLoading()
        removeAllViews()
        destroy()
      }
      webViewRef = null
    }
  }

  Dialog(
    onDismissRequest = { minimizeAndSave() },
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize(),
      color = MaterialTheme.colorScheme.background,
    ) {
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
      ) {
        // Sleek Lightweight Top Address Bar (always pinned above WebView layer)
        Surface(
          color = Color(0xFF14171D),
          border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
          modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).zIndex(2f),
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            if (!refreshTargetTitle.isNullOrBlank()) {
              Text(
                text = "Refresh link: $refreshTargetTitle — play video to capture fresh address",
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
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              // Ad-Block Shield Pill (shows live blocked counter)
              Surface(
                onClick = { showAdBlockDialog = true },
                shape = CircleShape,
                color =
                  when {
                    !adBlockEnabled || currentSiteAllowlisted -> MaterialTheme.colorScheme.surfaceVariant
                    else -> Color(0xFF0E3A2A)
                  },
                border =
                  BorderStroke(
                    0.75.dp,
                    if (!adBlockEnabled || currentSiteAllowlisted) {
                      MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    } else {
                      Color(0xFF34D399).copy(alpha = 0.55f)
                    },
                  ),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(
                    Icons.RoundedFilled.Block,
                    contentDescription = "Ad blocker settings",
                    tint = if (!adBlockEnabled || currentSiteAllowlisted) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF34D399),
                    modifier = Modifier.size(15.dp),
                  )
                  val blockedText =
                    when {
                      !adBlockEnabled || currentSiteAllowlisted -> "OFF"
                      adBlockStats.isSyncing -> "•••"
                      blockedCount > 999 -> "${blockedCount / 1000}k+"
                      else -> "$blockedCount"
                    }
                  Text(
                    text = blockedText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (!adBlockEnabled || currentSiteAllowlisted) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF34D399),
                  )
                }
              }

              // Compact Lightweight Pill Address Bar (prevents OutlinedTextField height/cursor glitches)
              Surface(
                modifier = Modifier.weight(1f).height(40.dp),
                shape = CircleShape,
                color = Color(0xFF20252E),
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
              ) {
                Row(
                  modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    if (isHttps) Icons.RoundedFilled.Lock else Icons.RoundedFilled.LockOpen,
                    contentDescription = null,
                    tint = if (isHttps) Color(0xFF34D399) else Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.size(15.dp),
                  )
                  Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                  ) {
                    if (addressBar.isEmpty()) {
                      Text(
                        text = "Search or paste URL",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    BasicTextField(
                      value = addressBar,
                      onValueChange = { addressBar = it },
                      singleLine = true,
                      textStyle =
                        MaterialTheme.typography.bodySmall.copy(
                          color = Color.White,
                        ),
                      cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                      keyboardActions = KeyboardActions(onGo = { navigate(addressBar) }),
                      modifier = Modifier.fillMaxWidth(),
                    )
                  }
                  if (addressBar.isNotBlank()) {
                    Icon(
                      Icons.RoundedFilled.Close,
                      contentDescription = "Clear URL",
                      tint = Color.White.copy(alpha = 0.7f),
                      modifier =
                        Modifier
                          .size(16.dp)
                          .clip(CircleShape)
                          .clickable { addressBar = "" },
                    )
                  }
                }
              }

              // Overflow Menu
              Box {
                AppTooltipIconButton(
                  tooltipTitle = "Browser menu",
                  tooltipDescription = "Bookmarks, desktop mode, ad-block & reset",
                  onClick = { showMenu = true },
                ) {
                  Icon(Icons.RoundedFilled.MoreVert, contentDescription = "Menu", tint = Color.White, modifier = Modifier.size(20.dp))
                }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                  DropdownMenuItem(
                    text = { Text("Ad & betting blocker") },
                    leadingIcon = { Icon(Icons.RoundedFilled.Block, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                      showMenu = false
                      showAdBlockDialog = true
                    },
                  )
                  DropdownMenuItem(
                    text = { Text(if (currentSiteAllowlisted) "Enable ad-block on site" else "Pause ad-block on site") },
                    onClick = {
                      showMenu = false
                      val updated = BrowserAdBlocker.toggleAllowlistHost(allowlist, currentPageUrl)
                      downloadPreferences.browserAllowlist.set(updated)
                      BrowserAdBlocker.updateUserRules(customBlocklist, updated)
                      webViewRef?.reload()
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Quick bookmarks") },
                    leadingIcon = { Icon(Icons.RoundedFilled.Home, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                      showMenu = false
                      showBookmarksBar = !showBookmarksBar
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Desktop site") },
                    trailingIcon = {
                      if (desktopMode) Icon(Icons.RoundedFilled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                      showMenu = false
                      downloadPreferences.browserDesktopMode.set(!desktopMode)
                    },
                  )
                  DropdownMenuItem(
                    text = { Text("Scan page for videos") },
                    leadingIcon = { Icon(Icons.RoundedFilled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                      showMenu = false
                      clearDetectedMedia()
                      runUniversalPageScan(webViewRef, currentPageUrl)
                      showDetectedPanel = true
                    },
                  )
                  HorizontalDivider()
                  DropdownMenuItem(
                    text = { Text("New session (reset history)") },
                    leadingIcon = { Icon(Icons.RoundedFilled.Delete, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = {
                      showMenu = false
                      SnifferBrowserSession.clear()
                      clearDetectedMedia()
                      blockedCount = 0
                      downloadPreferences.browserLastUrl.set("")
                      webViewRef?.clearHistory()
                      webViewRef?.clearCache(false)
                      navigate("https://duckduckgo.com/")
                    },
                  )
                }
              }
            }

            // Optional Quick Bookmarks Strip
            AnimatedVisibility(visible = showBookmarksBar) {
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                QUICK_BOOKMARKS.forEach { (name, url) ->
                  Surface(
                    onClick = { navigate(url) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                  ) {
                    Text(
                      text = name,
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Medium,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                  }
                }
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

        // WebView + Detected Media Overlay (clipped so WebView can never draw over top/bottom bars)
        Box(modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds().zIndex(0f)) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.WHITE)
                settings.apply {
                  javaScriptEnabled = true
                  domStorageEnabled = true
                  cacheMode = WebSettings.LOAD_DEFAULT
                  mediaPlaybackRequiresUserGesture = true
                  mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                  setSupportMultipleWindows(true)
                  javaScriptCanOpenWindowsAutomatically = false
                  useWideViewPort = desktopMode
                  loadWithOverviewMode = desktopMode
                  builtInZoomControls = true
                  displayZoomControls = false
                  userAgentString = activeUserAgent
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                onResume()
                webChromeClient =
                  object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                      loadProgress = newProgress
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                      if (!title.isNullOrBlank()) {
                        pageTitle = title
                        SnifferBrowserSession.lastPageTitle = title
                      }
                    }

                    override fun onCreateWindow(
                      view: WebView?,
                      isDialog: Boolean,
                      isUserGesture: Boolean,
                      resultMsg: Message?,
                    ): Boolean {
                      if (popupBlockEnabled) {
                        blockedCount++
                        return false
                      }
                      val hit = view?.hitTestResult
                      val target = hit?.extra
                      if (!target.isNullOrBlank() && target.startsWith("http", true)) {
                        view.loadUrl(target)
                      }
                      return false
                    }
                  }
                webViewClient =
                  object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): Boolean {
                      val reqUrl = request?.url?.toString().orEmpty()
                      if (reqUrl.isBlank()) return true
                      val pageNow = activePageUrlRef.get().orEmpty()
                      if (BrowserAdBlocker.shouldBlockNavigation(reqUrl, pageNow, latestPopupBlockEnabled, latestAdBlockEnabled)) {
                        post { blockedCount++ }
                        return true
                      }
                      return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                      if (!url.isNullOrBlank()) {
                        if (url.startsWith("http", ignoreCase = true)) {
                          resetSniffIfNewPage(url)
                        }
                        activePageUrlRef.set(url)
                        currentPageUrl = url
                        addressBar = url
                        SnifferBrowserSession.lastPageUrl = url
                        // Early uBO-style shield injection BEFORE ad/popunder scripts finish running.
                        if (latestAdBlockEnabled &&
                          url.startsWith("http", ignoreCase = true) &&
                          !BrowserAdBlocker.isHostAllowlisted(url)
                        ) {
                          view?.evaluateJavascript(
                            BrowserAdBlocker.buildInjectionScript(url, latestCosmeticBlockEnabled),
                            null,
                          )
                        }
                      }
                      updateNavFlags(view)
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                      val page = url ?: activePageUrlRef.get().orEmpty()
                      if (page.isNotBlank()) activePageUrlRef.set(page)
                      updateNavFlags(view)
                      persistSession(view)
                      if (page.startsWith("http://", true) || page.startsWith("https://", true)) {
                        if (latestAdBlockEnabled && !BrowserAdBlocker.isHostAllowlisted(page)) {
                          view?.evaluateJavascript(
                            BrowserAdBlocker.buildInjectionScript(page, latestCosmeticBlockEnabled),
                            null,
                          )
                        }
                        runUniversalPageScan(view, page)
                      }
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                      super.doUpdateVisitedHistory(view, url, isReload)
                      val clean = url.orEmpty()
                      if (!clean.startsWith("http", ignoreCase = true)) return
                      val changed = resetSniffIfNewPage(clean, force = isReload)
                      if (changed) {
                        activePageUrlRef.set(clean)
                        currentPageUrl = clean
                        addressBar = clean
                        SnifferBrowserSession.lastPageUrl = clean
                        updateNavFlags(view)
                        if (view != null) {
                          val scanGen = sniffGenRef.get()
                          view.postDelayed({
                            if (sniffGenRef.get() == scanGen) {
                              runUniversalPageScan(view, clean)
                            }
                          }, 800L)
                        }
                      }
                    }

                    override fun shouldInterceptRequest(
                      view: WebView?,
                      request: WebResourceRequest?,
                    ): WebResourceResponse? {
                      val reqUrl = request?.url?.toString().orEmpty()
                      val pageNow = activePageUrlRef.get().orEmpty()
                      if (BrowserAdBlocker.shouldBlockRequest(reqUrl, pageNow, latestAdBlockEnabled)) {
                        post { blockedCount++ }
                        return BrowserAdBlocker.emptyBlockedResponse()
                      }
                      if (MediaUrlClassifier.isMediaAssetUrl(reqUrl)) {
                        val reqHeaders = request?.requestHeaders
                        val headerRef =
                          reqHeaders?.entries?.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                        val origin =
                          reqHeaders?.entries?.firstOrNull { it.key.equals("Origin", ignoreCase = true) }?.value
                        // Always keep the full active page URL (path + query params) as pageUrl so
                        // "Page" refresh opens the exact video page instead of a strict-origin homepage.
                        val bestPageUrl =
                          when {
                            pageNow.startsWith("http", ignoreCase = true) -> pageNow
                            !headerRef.isNullOrBlank() && headerRef.startsWith("http", ignoreCase = true) -> headerRef
                            else -> ""
                          }
                        post { recordSniffed(reqUrl, bestPageUrl, headerRef, origin) }
                      }
                      return super.shouldInterceptRequest(view, request)
                    }
                  }
                setDownloadListener(
                  DownloadListener { url, _, _, _, _ ->
                    if (url.startsWith("http", ignoreCase = true)) {
                      val cleanUrl = MediaUrlClassifier.stripByteRangeParams(url)
                      val ref = activePageUrlRef.get().orEmpty().ifBlank { currentPageUrl }
                      val headers =
                        buildMap {
                          put("User-Agent", activeUserAgent)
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
                      persistSession(this)
                      onDownloadUrl(item)
                    }
                  },
                )
                webViewRef = this

                // Restore previous page + history stack instantaneously when returning to the browser.
                val savedState = SnifferBrowserSession.webViewState
                val restored =
                  if (savedState != null) {
                    runCatching { restoreState(savedState) != null }.getOrDefault(false)
                  } else {
                    false
                  }
                val restoredUrl = this.url.orEmpty()
                if (restored && restoredUrl.startsWith("http", ignoreCase = true)) {
                  if (explicitUrl.isNotBlank() && !explicitUrl.equals(restoredUrl, ignoreCase = true)) {
                    activePageUrlRef.set(explicitUrl)
                    currentPageUrl = explicitUrl
                    addressBar = explicitUrl
                    SnifferBrowserSession.lastPageUrl = explicitUrl
                    loadUrl(explicitUrl)
                  } else {
                    activePageUrlRef.set(restoredUrl)
                    currentPageUrl = restoredUrl
                    addressBar = restoredUrl
                  }
                  updateNavFlags(this)
                } else {
                  activePageUrlRef.set(startUrl)
                  loadUrl(startUrl)
                }
              }
            },
          )

          // Manual re-scan chip when no media is currently shown (or panel minimized)
          androidx.compose.animation.AnimatedVisibility(
            visible = (detectedUrls.isEmpty() || !showDetectedPanel) && currentPageUrl.startsWith("http", ignoreCase = true),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
          ) {
            Surface(
              onClick = {
                if (detectedUrls.isNotEmpty()) {
                  showDetectedPanel = true
                } else {
                  clearDetectedMedia()
                  runUniversalPageScan(webViewRef, currentPageUrl)
                }
              },
              color = Color(0xFF10141A).copy(alpha = 0.90f),
              border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.2f)),
              shape = CircleShape,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  if (detectedUrls.isNotEmpty()) Icons.RoundedFilled.VideoLibrary else Icons.RoundedFilled.Refresh,
                  contentDescription = "Scan video",
                  tint = if (detectedUrls.isNotEmpty()) Color(0xFF34D399) else Color.White,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = if (detectedUrls.isNotEmpty()) "Videos (${detectedUrls.size})" else "Scan video",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = Color.White,
                )
              }
            }
          }

          // Caught Video Streams Bar (crash-proof exit snapshot)
          androidx.compose.animation.AnimatedVisibility(
            visible = detectedUrls.isNotEmpty() && showDetectedPanel,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
          ) {
            val displayUrls = if (detectedUrls.isNotEmpty()) detectedUrls.toList() else lastDetectedUrls
            val top =
              displayUrls.firstOrNull { it.url == selectedMediaUrl }
                ?: displayUrls.firstOrNull()
            if (top != null) {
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
                      text = "Detected videos (${displayUrls.size})",
                      style = MaterialTheme.typography.labelLarge,
                      fontWeight = FontWeight.Bold,
                      color = Color.White,
                    )
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Row(
                        modifier =
                          Modifier
                            .clip(CircleShape)
                            .clickable {
                              clearDetectedMedia()
                              runUniversalPageScan(webViewRef, currentPageUrl)
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Icon(
                          Icons.RoundedFilled.Refresh,
                          contentDescription = "Refresh detected videos",
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(14.dp),
                        )
                        Text(
                          text = "Refresh",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.primary,
                          fontWeight = FontWeight.SemiBold,
                        )
                      }
                      Text(
                        text = "Hide",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier =
                          Modifier
                            .clip(CircleShape)
                            .clickable { showDetectedPanel = false }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                      )
                      Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.78f),
                        modifier =
                          Modifier
                            .clip(CircleShape)
                            .clickable { clearDetectedMedia() }
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                      )
                    }
                  }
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
                    text = "${top.label}  ·  ${statusHint.first}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusHint.second,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Button(
                      onClick = {
                        if (detectedUrls.isNotEmpty()) {
                          if (!refreshTargetTitle.isNullOrBlank()) {
                            persistSession(webViewRef)
                            onDownloadUrl(top)
                          } else {
                            pendingDownloadItem = top
                            pendingFileName = top.downloadTitle
                          }
                        }
                      },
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
                        onClick = {
                          if (detectedUrls.isNotEmpty()) {
                            pendingStreamItem = top
                          }
                        },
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
                    itemsIndexed(displayUrls, key = { index, it -> "${index}_${it.url}" }) { _, item ->
                      val isSelected = item.url == top.url
                      Surface(
                        onClick = { selectedMediaUrl = item.url },
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f),
                        border =
                          BorderStroke(
                            if (isSelected) 1.dp else 0.5.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.22f),
                          ),
                      ) {
                        Text(
                          text = item.label,
                          style = MaterialTheme.typography.labelSmall,
                          fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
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

        // Thumb-friendly Lightweight Bottom Browser Bar (Arc / Via inspired)
        Surface(
          color = Color(0xFF14171D),
          border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
          modifier = Modifier.fillMaxWidth().zIndex(2f),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround,
          ) {
            AppTooltipIconButton(
              tooltipTitle = "Back",
              tooltipDescription = "Go back",
              onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
            ) {
              Icon(
                Icons.RoundedFilled.KeyboardArrowLeft,
                contentDescription = "Back",
                tint = if (canGoBack) Color.White else Color.White.copy(alpha = 0.30f),
                modifier = Modifier.size(24.dp),
              )
            }
            AppTooltipIconButton(
              tooltipTitle = "Forward",
              tooltipDescription = "Go forward",
              onClick = { if (webViewRef?.canGoForward() == true) webViewRef?.goForward() },
            ) {
              Icon(
                Icons.RoundedFilled.KeyboardArrowRight,
                contentDescription = "Forward",
                tint = if (canGoForward) Color.White else Color.White.copy(alpha = 0.30f),
                modifier = Modifier.size(24.dp),
              )
            }
            AppTooltipIconButton(
              tooltipTitle = if (loadProgress in 1..99) "Stop" else "Reload",
              tooltipDescription = if (loadProgress in 1..99) "Stop loading" else "Reload page",
              onClick = {
                if (loadProgress in 1..99) {
                  webViewRef?.stopLoading()
                  loadProgress = 0
                } else {
                  webViewRef?.reload()
                }
              },
            ) {
              Icon(
                if (loadProgress in 1..99) Icons.RoundedFilled.Close else Icons.RoundedFilled.Refresh,
                contentDescription = "Reload",
                tint = Color.White,
                modifier = Modifier.size(21.dp),
              )
            }
            AppTooltipIconButton(
              tooltipTitle = "Bookmarks",
              tooltipDescription = "Quick shortcuts",
              onClick = { showBookmarksBar = !showBookmarksBar },
            ) {
              Icon(
                Icons.RoundedFilled.Home,
                contentDescription = "Bookmarks",
                tint = if (showBookmarksBar) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier.size(21.dp),
              )
            }
            AppTooltipIconButton(
              tooltipTitle = "Minimize browser",
              tooltipDescription = "Saves your page & history for next time",
              onClick = { minimizeAndSave() },
            ) {
              Icon(
                Icons.RoundedFilled.KeyboardArrowDown,
                contentDescription = "Minimize",
                tint = Color.White,
                modifier = Modifier.size(24.dp),
              )
            }
          }
        }
      }
    }
  }

  pendingDownloadItem?.let { initialPicked ->
    var picked by remember(initialPicked.url) { mutableStateOf(initialPicked) }
    val allChoices = if (detectedUrls.isNotEmpty()) detectedUrls.toList() else lastDetectedUrls
    AlertDialog(
      onDismissRequest = { pendingDownloadItem = null },
      title = { Text("Download video", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = pendingFileName,
            onValueChange = { pendingFileName = it },
            label = { Text("File name") },
            singleLine = true,
            trailingIcon = {
              if (pendingFileName.isNotBlank()) {
                Icon(
                  Icons.RoundedFilled.Close,
                  contentDescription = "Clear name",
                  modifier =
                    Modifier
                      .size(16.dp)
                      .clip(CircleShape)
                      .clickable { pendingFileName = "" },
                )
              }
            },
            modifier = Modifier.fillMaxWidth(),
          )
          if (allChoices.size > 1) {
            Text(
              text = "Choose quality / stream",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontWeight = FontWeight.SemiBold,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              allChoices.forEach { option ->
                val isSelected = option.url == picked.url
                Surface(
                  onClick = {
                    val oldDefault = picked.downloadTitle
                    picked = option
                    selectedMediaUrl = option.url
                    if (pendingFileName.isBlank() || pendingFileName == oldDefault) {
                      pendingFileName = option.downloadTitle
                    }
                  },
                  shape = RoundedCornerShape(10.dp),
                  color =
                    if (isSelected) {
                      MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                    } else {
                      MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    },
                  border =
                    BorderStroke(
                      if (isSelected) 1.dp else 0.5.dp,
                      if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    ),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = option.label,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                      Icon(
                        Icons.RoundedFilled.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            val finalTitle = pendingFileName.trim().ifBlank { picked.downloadTitle }
            val chosen = picked.copy(downloadTitle = finalTitle)
            pendingDownloadItem = null
            persistSession(webViewRef)
            onDownloadUrl(chosen)
          },
        ) {
          Text("Download")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDownloadItem = null }) {
          Text("Cancel")
        }
      },
    )
  }

  // Always let the user confirm/pick quality before starting playback from the browser.
  pendingStreamItem?.let { initialPicked ->
    var picked by remember(initialPicked.url) { mutableStateOf(initialPicked) }
    val allChoices = if (detectedUrls.isNotEmpty()) detectedUrls.toList() else lastDetectedUrls
    AlertDialog(
      onDismissRequest = { pendingStreamItem = null },
      title = { Text("Choose stream quality", fontWeight = FontWeight.Bold) },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          allChoices.forEach { option ->
            val isSelected = option.url == picked.url
            val audioTag =
              when {
                option.kind == SniffedTrackKind.PROGRESSIVE -> "V+A"
                option.kind == SniffedTrackKind.VIDEO_ONLY && option.pairedAudioUrl != null -> "V+A"
                option.kind == SniffedTrackKind.VIDEO_ONLY -> "Video"
                else -> "Audio"
              }
            Surface(
              onClick = {
                picked = option
                selectedMediaUrl = option.url
              },
              shape = RoundedCornerShape(12.dp),
              color =
                if (isSelected) {
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                  MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                },
              border =
                BorderStroke(
                  if (isSelected) 1.dp else 0.5.dp,
                  if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = audioTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (audioTag == "V+A") Color(0xFF34D399) else Color(0xFFFBBF24),
                  )
                }
                if (isSelected) {
                  Icon(
                    Icons.RoundedFilled.Check,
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
      confirmButton = {
        Button(
          onClick = {
            val chosen = picked
            pendingStreamItem = null
            persistSession(webViewRef)
            onStreamUrl(chosen, allChoices)
          },
        ) {
          Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Stream")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingStreamItem = null }) { Text("Cancel") }
      },
    )
  }

  if (showAdBlockDialog) {
    var draftCustom by remember(customBlocklist) { mutableStateOf(customBlocklist) }
    var draftFilterUrl by remember(filterListUrl) { mutableStateOf(filterListUrl) }
    var draftPresets by remember(enabledPresetsRaw) { mutableStateOf(enabledPresets) }
    var syncStatus by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = { showAdBlockDialog = false },
      title = {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(Icons.RoundedFilled.Block, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
          Text("uBlock Shield", fontWeight = FontWeight.Bold)
        }
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0E3A2A).copy(alpha = 0.55f),
            border = BorderStroke(0.75.dp, Color(0xFF34D399).copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "Blocked this session: $blockedCount",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF34D399),
              )
              Text(
                text =
                  "${adBlockStats.domainCount} domains · ${adBlockStats.pathRuleCount} path rules · " +
                    "${adBlockStats.cosmeticCount} cosmetic · ${adBlockStats.exceptionCount} unbreak · " +
                    "${adBlockStats.customCount} custom",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f),
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("uBlock Origin engine", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
              Text("Ads, trackers, betting & click-traps", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
              checked = adBlockEnabled,
              onCheckedChange = { downloadPreferences.browserAdBlockEnabled.set(it) },
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Block popups & redirects", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
              Text("Stops betting tabs & app hijacks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
              checked = popupBlockEnabled,
              onCheckedChange = { downloadPreferences.browserPopupBlockEnabled.set(it) },
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Cosmetic filtering (CSS)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
              Text("Hides inline banners & overlays", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(
              checked = cosmeticBlockEnabled,
              onCheckedChange = { downloadPreferences.browserCosmeticBlockEnabled.set(it) },
            )
          }
          if (currentPageUrl.startsWith("http", true)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text(
                text = "Pause on ${BrowserAdBlocker.extractHost(currentPageUrl).orEmpty().removePrefix("www.")}",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Switch(
                checked = currentSiteAllowlisted,
                onCheckedChange = {
                  val updated = BrowserAdBlocker.toggleAllowlistHost(allowlist, currentPageUrl)
                  downloadPreferences.browserAllowlist.set(updated)
                  BrowserAdBlocker.updateUserRules(draftCustom, updated)
                },
              )
            }
          }
          HorizontalDivider()
          Text(
            text = "Filter lists (uBlock Origin / EasyList)",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
          )
          BrowserAdBlocker.PRESETS.forEach { preset ->
            val checked = preset.id in draftPresets
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(preset.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text(preset.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
              Switch(
                checked = checked,
                onCheckedChange = { on ->
                  draftPresets = if (on) draftPresets + preset.id else draftPresets - preset.id
                  downloadPreferences.browserEnabledFilterPresets.set(draftPresets.joinToString(","))
                },
              )
            }
          }
          HorizontalDivider()
          OutlinedTextField(
            value = draftCustom,
            onValueChange = { draftCustom = it },
            label = { Text("Custom blocked domains / keywords") },
            placeholder = { Text("example-ads.com\nbetting-site.in\ncasino") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = draftFilterUrl,
            onValueChange = { draftFilterUrl = it },
            label = { Text("Extra custom filter URL (hosts / ABP)") },
            placeholder = { Text("https://.../filters.txt") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            FilledTonalButton(
              enabled = !adBlockStats.isSyncing,
              onClick = {
                syncStatus = "Downloading uBlock Origin & EasyList filters..."
                coroutineScope.launch {
                  downloadPreferences.browserEnabledFilterPresets.set(draftPresets.joinToString(","))
                  downloadPreferences.browserFilterListUrl.set(draftFilterUrl.trim())
                  BrowserAdBlocker.syncFilterLists(
                    context = context,
                    enabledPresetIds = draftPresets,
                    customListUrl = draftFilterUrl.trim(),
                    okHttpClient = okHttpClient,
                  ).onSuccess { st ->
                    downloadPreferences.browserFiltersLastSyncMs.set(System.currentTimeMillis())
                    syncStatus = "Active: ${st.domainCount} domains, ${st.cosmeticCount} cosmetic rules"
                  }.onFailure { err ->
                    syncStatus = "Failed: ${err.message ?: "error"}"
                  }
                }
              },
            ) {
              Text(if (adBlockStats.isSyncing) "Updating..." else "Update filters now")
            }
            if (BrowserAdBlocker.remoteRuleCount() > 0) {
              TextButton(
                onClick = {
                  BrowserAdBlocker.clearRemoteCache(context)
                  downloadPreferences.browserFiltersLastSyncMs.set(0L)
                  syncStatus = "Filter cache cleared"
                },
              ) {
                Text("Clear")
              }
            }
          }
          (syncStatus ?: adBlockStats.lastError)?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            downloadPreferences.browserCustomBlocklist.set(draftCustom)
            downloadPreferences.browserFilterListUrl.set(draftFilterUrl.trim())
            downloadPreferences.browserEnabledFilterPresets.set(draftPresets.joinToString(","))
            BrowserAdBlocker.updateUserRules(draftCustom, allowlist)
            showAdBlockDialog = false
            Toast.makeText(context, "uBlock Shield rules saved", Toast.LENGTH_SHORT).show()
            webViewRef?.reload()
          },
        ) {
          Text("Save & Reload")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAdBlockDialog = false }) { Text("Close") }
      },
    )
  }
}

private const val SNIFFER_MOBILE_UA =
  "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

private const val SNIFFER_DESKTOP_UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

internal const val UNIVERSAL_MEDIA_SCAN_JS = """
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
    function scanDoc(doc, win) {
      if (!doc) return;
      var mediaEls = doc.querySelectorAll('video, audio, source');
      var hasMediaEls = mediaEls.length > 0;
      for (var i = 0; i < mediaEls.length; i++) {
        push(mediaEls[i].currentSrc || mediaEls[i].src || mediaEls[i].getAttribute('data-src'));
      }
      var metas = doc.querySelectorAll('meta[property="og:video"], meta[property="og:video:secure_url"], meta[name="twitter:player:stream"]');
      for (var j = 0; j < metas.length; j++) {
        push(metas[j].content);
      }
      if (hasMediaEls || metas.length > 0) {
        var html = doc.documentElement ? doc.documentElement.innerHTML : '';
        if (html.length > 260000) html = html.slice(0, 260000);
        var patterns = [
          /"(?:videoUrl|video_url|browser_native_hd_url|browser_native_sd_url|playable_url_quality_hd|playable_url|hd_src(?:_no_ratelimit)?|sd_src(?:_no_ratelimit)?|fallback_url|hls_url|dash_url|manifest_url|audio_url|contentUrl|mediaUrl)"\s*:\s*"(https?:[^"]+)"/gi
        ];
        for (var p = 0; p < patterns.length && out.length < 36; p++) {
          var m;
          while ((m = patterns[p].exec(html)) !== null && out.length < 36) { push(m[1]); }
        }
      }
      if (win && win.performance && typeof win.performance.getEntriesByType === 'function') {
        var entries = win.performance.getEntriesByType('resource');
        for (var k = Math.max(0, entries.length - 500); k < entries.length; k++) {
          push(entries[k].name);
        }
      }
    }
    scanDoc(document, window);
    var iframes = document.querySelectorAll('iframe');
    for (var f = 0; f < iframes.length && f < 8; f++) {
      try {
        var iwin = iframes[f].contentWindow;
        var idoc = iframes[f].contentDocument || (iwin && iwin.document);
        if (idoc) scanDoc(idoc, iwin);
      } catch (ie) {}
    }
    var ogTitle = (document.querySelector('meta[property="og:title"]') || {}).content || '';
    var h1El = document.querySelector('h1');
    var h1Text = h1El ? (h1El.innerText || h1El.textContent || '') : '';
    var bestTitle = (ogTitle || h1Text || document.title || '').replace(/\s+/g, ' ').trim();
    return JSON.stringify({ title: bestTitle.slice(0, 120), urls: out.slice(0, 48) });
  } catch (e) {
    return JSON.stringify({ title: '', urls: [] });
  }
})();
"""

internal fun buildSniffedLabel(url: String, pageTitle: String): String {
  val rich = MediaUrlClassifier.describeStream(url)
  if (!rich.isNullOrBlank()) return rich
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
