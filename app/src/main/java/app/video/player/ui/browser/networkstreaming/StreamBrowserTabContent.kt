/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.domain.download.MediaTrackKind
import app.video.player.domain.download.MediaUrlClassifier
import app.video.player.preferences.DownloadPreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.AppDropdownMenu
import app.video.player.presentation.components.AppDropdownMenuItem
import app.video.player.ui.components.AppToast
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroKeycapPress
import app.video.player.ui.theme.retroPaletteOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONTokener
import org.koin.compose.koinInject

private fun Context.findActivity(): Activity? {
  var c: Context? = this
  while (c is ContextWrapper) {
    if (c is Activity) return c
    c = c.baseContext
  }
  return null
}

private const val MAX_LIVE_WEBVIEWS = 5
private const val CREATE_WINDOW_TIMEOUT_MS = 4_500L

private fun isCloudflareChallenge(url: String, pageTitle: String = ""): Boolean {
  val lowerTitle = pageTitle.lowercase()
  return url.contains("challenges.cloudflare.com", true) ||
    url.contains("__cf_chl", true) ||
    lowerTitle.contains("just a moment") ||
    lowerTitle.contains("attention required")
}

@Composable
internal fun StreamBrowserDialog(
  initialUrl: String,
  refreshTargetTitle: String? = null,
  onDismiss: () -> Unit,
  onStreamUrl: (SniffedMediaUrl, List<SniffedMediaUrl>) -> Unit,
  onDownloadUrl: (SniffedMediaUrl) -> Unit,
  onYouTubeStream: ((String) -> Unit)? = null,
  onYouTubeDownload: ((String) -> Unit)? = null,
) {
  var exitHandler by remember { mutableStateOf<(() -> Unit)?>(null) }
  Dialog(
    onDismissRequest = { (exitHandler ?: onDismiss).invoke() },
    properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
  ) {
    val dialogView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(dialogView) {
      val win = (dialogView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
      @Suppress("DEPRECATION")
      win?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
      onDispose {}
    }
    StreamBrowserContent(
      initialUrl = initialUrl,
      refreshTargetTitle = refreshTargetTitle,
      onCloseDialog = onDismiss,
      onRegisterExit = { handler -> exitHandler = handler },
      onStreamUrl = onStreamUrl,
      onDownloadUrl = onDownloadUrl,
      onYouTubeStream = onYouTubeStream,
      onYouTubeDownload = onYouTubeDownload,
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun StreamBrowserContent(
  initialUrl: String,
  refreshTargetTitle: String? = null,
  onCloseDialog: () -> Unit,
  onRegisterExit: ((() -> Unit) -> Unit)? = null,
  onStreamUrl: (SniffedMediaUrl, List<SniffedMediaUrl>) -> Unit,
  onDownloadUrl: (SniffedMediaUrl) -> Unit,
  onYouTubeStream: ((String) -> Unit)? = null,
  onYouTubeDownload: ((String) -> Unit)? = null,
) {
  val context = LocalContext.current
  val activity = remember(context) { context.findActivity() }
  val scope = rememberCoroutineScope()
  val keyboardController = LocalSoftwareKeyboardController.current
  val focusManager = LocalFocusManager.current
  val downloadPreferences = koinInject<DownloadPreferences>()
  val okHttpClient = koinInject<OkHttpClient>()

  LaunchedEffect(context) {
    StreamBrowserStore.ensureInitialized(context)
    BrowserAdBlocker.ensureLoadedFromDisk(context)
    val now = System.currentTimeMillis()
    val lastSyncMs = downloadPreferences.browserFiltersLastSyncMs.get()
    val needsSync =
      BrowserAdBlocker.remoteRuleCount() == 0 ||
        (now - lastSyncMs) > BrowserAdBlocker.AUTO_SYNC_INTERVAL_MS
    val presets =
      downloadPreferences.browserEnabledFilterPresets.get()
        .split(',')
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .toSet()
        .ifEmpty {
          BrowserAdBlocker.DEFAULT_ENABLED_PRESET_IDS.split(',').toSet()
        }
    if (StreamBrowserStore.settings.value.adBlockEnabled && needsSync && presets.isNotEmpty()) {
      BrowserAdBlocker.syncFilterLists(
        context = context,
        enabledPresetIds = presets,
        customListUrl = downloadPreferences.browserFilterListUrl.get(),
        okHttpClient = okHttpClient,
      ).onSuccess {
        downloadPreferences.browserFiltersLastSyncMs.set(System.currentTimeMillis())
      }
    }
  }

  val customBlocklist by downloadPreferences.browserCustomBlocklist.collectAsState()
  val allowlist by downloadPreferences.browserAllowlist.collectAsState()
  val enabledPresetIdsRaw by downloadPreferences.browserEnabledFilterPresets.collectAsState()
  val customListUrl by downloadPreferences.browserFilterListUrl.collectAsState()

  LaunchedEffect(customBlocklist, allowlist) {
    BrowserAdBlocker.updateUserRules(customBlocklist, allowlist)
  }

  val tabs by StreamBrowserStore.tabs.collectAsState()
  val activeTabId by StreamBrowserStore.activeTabId.collectAsState()
  val history by StreamBrowserStore.history.collectAsState()
  val settings by StreamBrowserStore.settings.collectAsState()
  val adStats by BrowserAdBlocker.stats.collectAsState()

  LaunchedEffect(settings.customSnifferExtensions, settings.customSnifferMimeTypes) {
    MediaUrlClassifier.updateCustomTypes(settings.customSnifferExtensions, settings.customSnifferMimeTypes)
  }

  val activeTab =
    remember(tabs, activeTabId) {
      tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
    }
  val activeIsIncognito = activeTab?.isIncognito == true
  val latestSettings by rememberUpdatedState(settings)
  val latestActiveTabId by rememberUpdatedState(activeTab?.id.orEmpty())

  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val systemIsDark = rememberSurfaceIsDark()
  val latestSystemIsDark by rememberUpdatedState(systemIsDark)
  val retro = surfaceStyle.retroPaletteOrNull()
  val isMinimalOutline = surfaceStyle == SurfaceInterfaceStyle.MinimalOutline
  val cardPalette = rememberUnifiedMediaCardPalette()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val incognitoAccent = Color(0xFFA855F7)
  val accentColor = if (activeIsIncognito) incognitoAccent else (retro?.primary ?: MaterialTheme.colorScheme.primary)
  val inkColor = retro?.ink ?: cardPalette.titleColor
  val mutedColor = retro?.muted ?: cardPalette.subtitleColor
  val bgColor = retro?.background ?: MaterialTheme.colorScheme.background
  val chromeBg = retro?.surface ?: cardPalette.containerColor
  val pillShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  val cardShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(14.dp)
  val borderStroke: BorderStroke? =
    when {
      retro != null -> BorderStroke(1.5.dp, retro.border)
      isMinimalOutline -> BorderStroke(1.dp, (if (systemIsDark) Color.White else Color.Black).copy(alpha = 0.24f))
      else -> cardPalette.border
    }

  val defaultSystemUa = remember {
    runCatching { WebSettings.getDefaultUserAgent(context) }.getOrDefault(StreamBrowserSettings.ANDROID_MOBILE_UA)
  }

  // Per-tab WebView cache & navigation/sniff state (LRU capped to prevent OOM kills)
  val webViews = remember { mutableMapOf<String, WebView>() }
  val tabLastActiveMs = remember { mutableMapOf<String, Long>() }
  val lastPageBeforeHomeByTab = remember { mutableStateMapOf<String, String>() }
  val rawSniffedByTab = remember { mutableMapOf<String, MutableList<SmartMediaSniffer.RawCandidate>>() }
  val capturedNetworkMediaByTab = remember { mutableMapOf<String, MutableList<Triple<String, String, String>>>() }
  val dismissedSniffKeysByTab = remember { mutableMapOf<String, MutableSet<String>>() }
  val sniffedByTab = remember { mutableStateMapOf<String, List<SniffedMediaUrl>>() }
  val lastSniffPageKeyByTab = remember { mutableMapOf<String, String>() }
  val sniffGenByTab = remember { mutableMapOf<String, Int>() }
  val progressByTab = remember { mutableStateMapOf<String, Int>() }
  val canBackByTab = remember { mutableStateMapOf<String, Boolean>() }
  val canFwdByTab = remember { mutableStateMapOf<String, Boolean>() }
  var blockedCount by remember { mutableIntStateOf(0) }
  var progressStalledHidden by remember { mutableStateOf(false) }

  var addressField by remember { mutableStateOf(TextFieldValue("")) }
  var addressFocused by remember { mutableStateOf(false) }
  var showMenu by remember { mutableStateOf(false) }
  var showTabSwitcher by remember { mutableStateOf(false) }
  var showHistory by remember { mutableStateOf(false) }
  var showSniffed by remember { mutableStateOf(false) }
  var showSettings by remember { mutableStateOf(false) }
  var showHostsAndFilters by remember { mutableStateOf(false) }
  var longPressTarget by remember { mutableStateOf<BrowserLongPressTarget?>(null) }
  var pendingExternalAppUri by remember { mutableStateOf<String?>(null) }
  var customFullscreenView by remember { mutableStateOf<View?>(null) }
  var customFullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
  var refreshBannerTitle by remember { mutableStateOf(refreshTargetTitle) }
  var savedOrientation by remember { mutableStateOf<Int?>(null) }

  val activeSniffed = sniffedByTab[activeTab?.id].orEmpty()
  val activeProgress = progressByTab[activeTab?.id] ?: 100
  val isLoading =
    activeTab != null &&
      activeTab.url.isNotBlank() &&
      activeProgress in 1..99 &&
      !progressStalledHidden

  // Auto-hide stalled progress bars (Android WebView often freezes at 80-95% when blocked ads/trackers time out).
  LaunchedEffect(activeTab?.id, activeProgress) {
    if (activeProgress in 1..99) {
      progressStalledHidden = false
      kotlinx.coroutines.delay(4_500L)
      progressStalledHidden = true
    } else {
      progressStalledHidden = false
    }
  }
  val canGoBack = canBackByTab[activeTab?.id] == true
  val canGoForward = canFwdByTab[activeTab?.id] == true
  val canStepBack = canGoBack || activeTab?.url?.isNotBlank() == true
  val canStepForward =
    canGoForward || (activeTab?.url.isNullOrBlank() && !lastPageBeforeHomeByTab[activeTab?.id].isNullOrBlank())
  val activeHost = remember(activeTab?.url) { BrowserAdBlocker.extractHost(activeTab?.url.orEmpty()).orEmpty() }
  val hostAllowlisted = remember(activeHost, allowlist) {
    activeHost.isNotBlank() && BrowserAdBlocker.isHostAllowlisted(activeHost)
  }
  // Handle initialUrl passed from Streaming / Downloads "Page" refresh without duplicating tabs
  LaunchedEffect(initialUrl) {
    StreamBrowserStore.ensureInitialized(context)
    if (initialUrl.isNotBlank()) {
      val clean = StreamBrowserStore.normalizeInputUrl(initialUrl) ?: initialUrl
      val normalized = clean.trimEnd('/').lowercase()
      val existingMatch = StreamBrowserStore.tabs.value.firstOrNull {
        it.url.trimEnd('/').lowercase() == normalized
      }
      val cur = StreamBrowserStore.tabs.value.firstOrNull { it.id == StreamBrowserStore.activeTabId.value }
      when {
        existingMatch != null -> StreamBrowserStore.selectTab(existingMatch.id)
        cur != null && cur.url.isBlank() && !cur.isIncognito -> StreamBrowserStore.updateTab(cur.id, url = clean)
        else -> StreamBrowserStore.createTab(url = clean, incognito = false, switchTo = true)
      }
    }
  }

  // Sync address bar when tab or URL changes (not while typing)
  LaunchedEffect(activeTab?.id, activeTab?.url, addressFocused) {
    if (!addressFocused) {
      val next = activeTab?.url.orEmpty()
      addressField = TextFieldValue(next, TextRange(next.length))
    }
  }

  fun loadUrlClean(wv: WebView, url: String, s: StreamBrowserSettings) {
    wv.loadUrl(url)
  }

  fun shouldOverrideUserAgent(s: StreamBrowserSettings, host: String = ""): Boolean =
    s.isHostDesktop(host) || s.userAgentMode != BrowserUserAgentMode.ANDROID_MOBILE

  fun applyClearData(
    cache: Boolean,
    historyClear: Boolean,
    cookies: Boolean,
    storage: Boolean,
    closeTabs: Boolean = false,
    reloadActive: Boolean = false,
  ) {
    if (cache) {
      if (webViews.isNotEmpty()) {
        webViews.values.forEach { it.clearCache(true) }
      }
      scope.launch(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
          java.io.File(context.cacheDir, "WebView").deleteRecursively()
        }
      }
    }
    if (historyClear) {
      StreamBrowserStore.clearHistory()
      webViews.values.forEach { it.clearHistory() }
    }
    if (cookies) {
      val cm = CookieManager.getInstance()
      cm.removeAllCookies {
        runCatching { cm.flush() }
      }
    }
    if (storage) {
      runCatching { WebStorage.getInstance().deleteAllData() }
      runCatching { android.webkit.WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword() }
    }
    if (closeTabs) {
      webViews.values.forEach { wv ->
        (wv.parent as? ViewGroup)?.removeView(wv)
        runCatching {
          wv.stopLoading()
          wv.clearHistory()
          wv.destroy()
        }
      }
      webViews.clear()
      tabLastActiveMs.clear()
      lastPageBeforeHomeByTab.clear()
      rawSniffedByTab.clear()
      capturedNetworkMediaByTab.clear()
      dismissedSniffKeysByTab.clear()
      sniffedByTab.clear()
      lastSniffPageKeyByTab.clear()
      sniffGenByTab.clear()
      progressByTab.clear()
      canBackByTab.clear()
      canFwdByTab.clear()
      StreamBrowserStore.clearAllTabs()
    } else if (reloadActive && (cache || cookies || storage)) {
      activeTab?.let { webViews[it.id]?.reload() }
    }
  }

  fun exitBrowser() {
    val s = latestSettings
    if (s.clearCacheOnExit || s.clearHistoryOnExit || s.clearCookiesOnExit || s.clearStorageOnExit || s.clearTabsOnExit) {
      applyClearData(
        cache = s.clearCacheOnExit,
        historyClear = s.clearHistoryOnExit,
        cookies = s.clearCookiesOnExit,
        storage = s.clearStorageOnExit,
        closeTabs = s.clearTabsOnExit,
        reloadActive = false,
      )
    }
    onCloseDialog()
  }

  DisposableEffect(onRegisterExit) {
    onRegisterExit?.invoke(::exitBrowser)
    onDispose { onRegisterExit?.invoke { onCloseDialog() } }
  }

  fun resetSniffForTabIfNewPage(tabId: String, newUrl: String, force: Boolean = false): Boolean {
    val key = SmartMediaSniffer.pageNavigationKey(newUrl)
    if (!force && (key.isBlank() || key == lastSniffPageKeyByTab[tabId])) return false
    if (key.isNotBlank()) lastSniffPageKeyByTab[tabId] = key
    sniffGenByTab[tabId] = (sniffGenByTab[tabId] ?: 0) + 1
    rawSniffedByTab[tabId]?.clear()
    capturedNetworkMediaByTab.remove(tabId)
    dismissedSniffKeysByTab.remove(tabId)
    sniffedByTab[tabId] = emptyList()
    return true
  }

  fun rebuildSniffedForTab(tabId: String) {
    val raw = rawSniffedByTab[tabId]?.toList().orEmpty()
    sniffedByTab[tabId] = SmartMediaSniffer.buildCleanSniffedList(raw)
  }

  fun recordSniffedForTab(
    tabId: String,
    rawUrl: String,
    pageUrl: String,
    titleHint: String,
    fromNetwork: Boolean = false,
  ) {
    if (!latestSettings.captureMediaEnabled) return
    val currentKey = lastSniffPageKeyByTab[tabId]
    val urlKey = SmartMediaSniffer.pageNavigationKey(pageUrl)
    // Drop delayed interceptions belonging to a previous page after navigation.
    if (!currentKey.isNullOrBlank() && urlKey.isNotBlank() && urlKey != currentKey) return
    val genAtRecord = sniffGenByTab[tabId] ?: 0
    val cleanUrl = MediaUrlClassifier.stripByteRangeParams(rawUrl)
    if (!cleanUrl.startsWith("http", ignoreCase = true)) return
    if (MediaUrlClassifier.isTinyJunkMediaUrl(cleanUrl)) return
    val dedupeKey = MediaUrlClassifier.streamDedupeKey(cleanUrl)
    if (fromNetwork) {
      val netBucket = capturedNetworkMediaByTab.getOrPut(tabId) { mutableListOf() }
      if (netBucket.none { MediaUrlClassifier.streamDedupeKey(it.first) == dedupeKey }) {
        netBucket.add(Triple(cleanUrl, pageUrl, titleHint))
        if (netBucket.size > 80) netBucket.removeAt(0)
      }
    }
    if (dismissedSniffKeysByTab[tabId]?.contains(dedupeKey) == true) return
    val bucket = rawSniffedByTab.getOrPut(tabId) { mutableListOf() }
    if (bucket.any { MediaUrlClassifier.streamDedupeKey(it.url) == dedupeKey }) return
    val meta = MediaUrlClassifier.classify(cleanUrl)
    val ua = latestSettings.resolveUserAgent(defaultSystemUa)
    val headers =
      buildMap {
        put("User-Agent", ua)
        if (pageUrl.startsWith("http", true)) put("Referer", pageUrl)
        runCatching { CookieManager.getInstance().getCookie(cleanUrl) }
          .getOrNull()
          ?.takeIf { it.isNotBlank() }
          ?.let { put("Cookie", it) }
      }
    val kind =
      when (meta.kind) {
        MediaTrackKind.PROGRESSIVE -> SniffedTrackKind.PROGRESSIVE
        MediaTrackKind.VIDEO_ONLY -> SniffedTrackKind.VIDEO_ONLY
        MediaTrackKind.AUDIO_ONLY -> SniffedTrackKind.AUDIO_ONLY
      }
    val safeTitle =
      if (latestSettings.usePageTitleAsFilename && titleHint.isNotBlank()) titleHint.take(60)
      else Uri.parse(cleanUrl).lastPathSegment?.substringBeforeLast('.')?.take(60).orEmpty().ifBlank { "video" }
    val candidate =
      SmartMediaSniffer.RawCandidate(
        url = cleanUrl,
        pageUrl = pageUrl,
        titleHint = safeTitle,
        headers = headers,
        kind = kind,
        assetId = meta.assetId,
        groupKey = MediaUrlClassifier.mediaGroupKey(cleanUrl),
        isH264 = meta.isH264,
        qualityScore = meta.qualityScore,
        isManifest = meta.isManifest,
      )
    bucket.add(candidate)
    if (bucket.size > 60) {
      bucket.removeAt(0)
    }
    rebuildSniffedForTab(tabId)

    // Async HEAD / Range / HLS master playlist probe off the main thread to drop fake/tiny/HTML
    // responses, extract real byte sizes, and expand HLS quality variants.
    scope.launch {
      val probe =
        SmartMediaSniffer.probe(
          url = cleanUrl,
          headers = headers,
          isManifest = meta.isManifest,
          isAudio = kind == SniffedTrackKind.AUDIO_ONLY,
          baseClient = okHttpClient,
        )
      val list = rawSniffedByTab[tabId] ?: return@launch
      if ((sniffGenByTab[tabId] ?: 0) != genAtRecord) return@launch
      val idx = list.indexOfFirst { it.url == cleanUrl }
      if (idx >= 0) {
        list[idx] = list[idx].copy(probe = probe)
        rebuildSniffedForTab(tabId)
      }
    }
  }

  fun applyLiveSettings(wv: WebView, isIncognito: Boolean, s: StreamBrowserSettings) {
    val currentUrl = wv.url.orEmpty()
    val currentHost = StreamBrowserStore.normalizeHost(currentUrl)
    wv.settings.apply {
      javaScriptEnabled = s.javascriptEnabled
      if (shouldOverrideUserAgent(s, currentHost)) {
        val targetUa = s.resolveUserAgent(defaultSystemUa, currentHost)
        if (userAgentString != targetUa) userAgentString = targetUa
      } else {
        // Leave null so Android WebView preserves its native UA and Sec-CH-UA client hints.
        userAgentString = null
      }
      val isDesktop = s.isHostDesktop(currentHost)
      useWideViewPort = true
      loadWithOverviewMode = true
      setSupportZoom(true)
      builtInZoomControls = true
      displayZoomControls = false
      cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        safeBrowsingEnabled = true
      }
      @Suppress("DEPRECATION")
      saveFormData = !isIncognito
    }
    CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !isIncognito)
  }

  LaunchedEffect(settings, systemIsDark) {
    tabs.forEach { tab ->
      webViews[tab.id]?.let { applyLiveSettings(it, tab.isIncognito, settings) }
    }
  }

  fun createWebViewForTab(tab: BrowserTabState): WebView {
    val tabId = tab.id
    val isIncognito = tab.isIncognito
    val tabUrlRef = java.util.concurrent.atomic.AtomicReference(tab.url)
    val tabTitleRef = java.util.concurrent.atomic.AtomicReference(tab.title)
    val tabIsChallengeRef = java.util.concurrent.atomic.AtomicBoolean(false)
    return WebView(context).apply {
      layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
      this@apply.settings.apply {
        val s = latestSettings
        javaScriptEnabled = s.javascriptEnabled
        domStorageEnabled = !isIncognito
        mediaPlaybackRequiresUserGesture = true
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        setSupportMultipleWindows(true)
        javaScriptCanOpenWindowsAutomatically = false
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        val tabHost = StreamBrowserStore.normalizeHost(tab.url)
        val isDesktop = s.isHostDesktop(tabHost)
        useWideViewPort = true
        loadWithOverviewMode = true
        if (shouldOverrideUserAgent(s, tabHost)) {
          userAgentString = s.resolveUserAgent(defaultSystemUa, tabHost)
        }
        cacheMode = if (isIncognito) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          safeBrowsingEnabled = true
        }
        @Suppress("DEPRECATION")
        saveFormData = !isIncognito
      }
      CookieManager.getInstance().setAcceptCookie(true)
      CookieManager.getInstance().setAcceptThirdPartyCookies(this, !isIncognito)


      setOnLongClickListener { view ->
        val wv = view as? WebView ?: return@setOnLongClickListener false
        val hit = wv.hitTestResult
        val extra = hit.extra?.trim().orEmpty()
        when (hit.type) {
          WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
            if (extra.startsWith("http", true)) {
              longPressTarget = BrowserLongPressTarget(url = extra, isImage = false)
              true
            } else {
              false
            }
          }
          WebView.HitTestResult.IMAGE_TYPE,
          WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
            if (extra.startsWith("http", true)) {
              longPressTarget = BrowserLongPressTarget(url = extra, isImage = true)
              true
            } else {
              false
            }
          }
          else -> false
        }
      }

      webChromeClient =
        object : WebChromeClient() {
          override fun onProgressChanged(view: WebView?, newProgress: Int) {
            progressByTab[tabId] = newProgress
          }

          override fun onReceivedTitle(view: WebView?, title: String?) {
            if (!title.isNullOrBlank()) {
              tabTitleRef.set(title)
              tabIsChallengeRef.set(isCloudflareChallenge(tabUrlRef.get().orEmpty(), title))
              StreamBrowserStore.updateTab(tabId, title = title)
            }
          }

          override fun onPermissionRequest(request: PermissionRequest?) {
            val req = request ?: return
            val autoGrant = req.resources.filter { it == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID }
            if (autoGrant.isNotEmpty()) req.grant(autoGrant.toTypedArray()) else req.deny()
          }

          override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback?,
          ) {
            callback?.invoke(origin, false, false)
          }

          override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?,
          ): Boolean {
            val s = latestSettings
            val pageNow = tabUrlRef.get().orEmpty()
            // Always block unsolicited background popups / popunders.
            if (!isUserGesture && s.popupBlockEnabled) {
              blockedCount++
              return false
            }
            val hitTarget = view?.hitTestResult?.extra?.trim()
            if (!hitTarget.isNullOrBlank() && hitTarget.startsWith("http", true)) {
              if (s.popupBlockEnabled &&
                BrowserAdBlocker.shouldBlockNavigation(hitTarget, pageNow, popupBlockEnabled = true, adBlockEnabled = s.adBlockEnabled)
              ) {
                blockedCount++
                return false
              }
              StreamBrowserStore.createTab(url = hitTarget, incognito = isIncognito)
              return false
            }
            // For JS-driven or <a target="_blank"> clicks where hitTestResult.extra is empty,
            // capture the real destination URL via WebViewTransport and open it cleanly if safe.
            val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
            val captureView = WebView(context)
            var handled = false
            fun disposeCaptureView() {
              runCatching {
                captureView.stopLoading()
                captureView.webViewClient = WebViewClient()
                captureView.webChromeClient = null
                captureView.onPause()
                captureView.destroy()
              }
            }
            val timeoutRunnable = Runnable {
              if (!handled) {
                handled = true
                disposeCaptureView()
              }
            }
            captureView.webViewClient = object : WebViewClient() {
              private fun handleDest(dest: String) {
                if (handled) return
                handled = true
                captureView.removeCallbacks(timeoutRunnable)
                if (dest.startsWith("http", true)) {
                  val cur = latestSettings
                  if (cur.popupBlockEnabled &&
                    BrowserAdBlocker.shouldBlockNavigation(dest, pageNow, popupBlockEnabled = true, adBlockEnabled = cur.adBlockEnabled)
                  ) {
                    blockedCount++
                  } else {
                    StreamBrowserStore.createTab(url = dest, incognito = isIncognito)
                  }
                }
                captureView.post { disposeCaptureView() }
              }

              override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                handleDest(req?.url?.toString().orEmpty())
                return true
              }

              override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                handleDest(url.orEmpty())
              }
            }
            captureView.postDelayed(timeoutRunnable, CREATE_WINDOW_TIMEOUT_MS)
            transport.webView = captureView
            resultMsg.sendToTarget()
            return true
          }

          override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
            if (customFullscreenView != null) {
              callback?.onCustomViewHidden()
              return
            }
            if (latestSettings.landscapeFullscreenVideo && activity != null) {
              savedOrientation = activity.requestedOrientation
              activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
            customFullscreenView = view
            customFullscreenCallback = callback
          }

          override fun onHideCustomView() {
            customFullscreenView = null
            customFullscreenCallback?.onCustomViewHidden()
            customFullscreenCallback = null
            savedOrientation?.let { orig ->
              activity?.requestedOrientation = orig
              savedOrientation = null
            }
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
            if (!reqUrl.startsWith("http://", true) && !reqUrl.startsWith("https://", true)) {
              return when (latestSettings.externalAppsMode) {
                BrowserExternalAppMode.BLOCK -> true
                BrowserExternalAppMode.ALLOW -> {
                  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reqUrl))) }
                  true
                }
                BrowserExternalAppMode.ASK -> {
                  runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(reqUrl))
                    if (intent.resolveActivity(context.packageManager) != null) {
                      pendingExternalAppUri = reqUrl
                    }
                  }
                  true
                }
              }
            }
            val pageNow = view?.url.orEmpty()
            if (BrowserAdBlocker.shouldBlockNavigation(reqUrl, pageNow, latestSettings.popupBlockEnabled, latestSettings.adBlockEnabled)) {
              post { blockedCount++ }
              return true
            }
            return false
          }

          override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            val clean = url.orEmpty()
            val s = latestSettings
            if (tabId == latestActiveTabId) {
              progressStalledHidden = false
            }
            if (clean.startsWith("http", true)) {
              resetSniffForTabIfNewPage(tabId, clean)
              tabUrlRef.set(clean)
              val isCf = isCloudflareChallenge(clean)
              tabIsChallengeRef.set(isCf)
              StreamBrowserStore.updateTab(tabId, url = clean)
              if (tabId == latestActiveTabId && !addressFocused) {
                addressField = TextFieldValue(clean, TextRange(clean.length))
              }
              val skipCf = s.skipAdblockInCloudflare && isCf
              // Inject ad/popup blocker early on normal pages (full-page verification interstitials
              // are skipped by URL here and guarded by title/DOM in onPageFinished).
              if (!skipCf && s.adBlockEnabled && !BrowserAdBlocker.isHostAllowlisted(clean)) {
                val rawScript = BrowserAdBlocker.buildInjectionScript(clean, s.cosmeticBlockEnabled)
                val guarded =
                  if (s.skipAdblockInCloudflare) {
                    "(function(){try{var t=(document.title||'').toLowerCase();if(t.indexOf('just a moment')>=0||t.indexOf('attention required')>=0)return;}catch(e){}$rawScript})();"
                  } else {
                    rawScript
                  }
                view?.evaluateJavascript(guarded, null)
              }
            }
            canBackByTab[tabId] = view?.canGoBack() == true
            canFwdByTab[tabId] = view?.canGoForward() == true
          }

          override fun onPageFinished(view: WebView?, url: String?) {
            val page = url ?: view?.url.orEmpty()
            val pageTitle = view?.title.orEmpty()
            progressByTab[tabId] = 100
            if (tabId == latestActiveTabId) {
              progressStalledHidden = false
            }
            if (page.isNotBlank()) tabUrlRef.set(page)
            if (pageTitle.isNotBlank()) tabTitleRef.set(pageTitle)
            val s = latestSettings
            canBackByTab[tabId] = view?.canGoBack() == true
            canFwdByTab[tabId] = view?.canGoForward() == true
            if (page.startsWith("http", true)) {
              val isCf = isCloudflareChallenge(page, pageTitle) || tabIsChallengeRef.get()
              tabIsChallengeRef.set(isCf)
              if (!isIncognito) {
                runCatching { CookieManager.getInstance().flush() }
              }
              StreamBrowserStore.updateTab(tabId, url = page, title = pageTitle.ifBlank { null })
              StreamBrowserStore.recordHistory(pageTitle.ifBlank { page }, page, isIncognito)
              val skipCf = s.skipAdblockInCloudflare && isCf
              // Honor skipAdblockInCloudflare: leave verification pages completely unmodified.
              if (!skipCf) {
                if (s.adBlockEnabled && !BrowserAdBlocker.isHostAllowlisted(page)) {
                  val rawScript = BrowserAdBlocker.buildInjectionScript(page, s.cosmeticBlockEnabled)
                  val finalScript =
                    if (s.skipAdblockInCloudflare) {
                      "(function(){try{var t=(document.title||'').toLowerCase();if(t.indexOf('just a moment')>=0||t.indexOf('attention required')>=0||document.querySelector('#challenge-form,#cf-challenge-running,iframe[src*=\"challenges.cloudflare.com\"]'))return;}catch(e){}$rawScript})();"
                    } else {
                      rawScript
                    }
                  view?.evaluateJavascript(finalScript, null)
                }
                if (s.captureMediaEnabled) {
                  val scanGen = sniffGenByTab[tabId] ?: 0
                  view?.evaluateJavascript(UNIVERSAL_MEDIA_SCAN_JS) { result ->
                    if ((sniffGenByTab[tabId] ?: 0) != scanGen) return@evaluateJavascript
                    if (result.isNullOrBlank() || result == "null") return@evaluateJavascript
                    runCatching {
                      val decoded = JSONTokener(result).nextValue() as? String ?: return@runCatching
                      val obj = org.json.JSONObject(decoded)
                      val title = obj.optString("title").ifBlank { pageTitle }
                      val arr = obj.optJSONArray("urls") ?: JSONArray()
                      for (i in 0 until arr.length()) {
                        val found = arr.optString(i)
                        if (found.startsWith("http", true)) {
                          view.post {
                            if ((sniffGenByTab[tabId] ?: 0) == scanGen) {
                              recordSniffedForTab(tabId, found, page, title)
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

          override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
            super.doUpdateVisitedHistory(view, url, isReload)
            val clean = url.orEmpty()
            if (!clean.startsWith("http", true)) return
            val changed = resetSniffForTabIfNewPage(tabId, clean, force = isReload)
            if (changed) {
              tabUrlRef.set(clean)
              StreamBrowserStore.updateTab(tabId, url = clean)
              if (tabId == latestActiveTabId && !addressFocused) {
                addressField = TextFieldValue(clean, TextRange(clean.length))
              }
              canBackByTab[tabId] = view?.canGoBack() == true
              canFwdByTab[tabId] = view?.canGoForward() == true
              if (latestSettings.captureMediaEnabled && view != null) {
                val scanGen = sniffGenByTab[tabId] ?: 0
                view.postDelayed({
                  if ((sniffGenByTab[tabId] ?: 0) != scanGen) return@postDelayed
                  view.evaluateJavascript(UNIVERSAL_MEDIA_SCAN_JS) { result ->
                    if ((sniffGenByTab[tabId] ?: 0) != scanGen) return@evaluateJavascript
                    if (result.isNullOrBlank() || result == "null") return@evaluateJavascript
                    runCatching {
                      val decoded = JSONTokener(result).nextValue() as? String ?: return@runCatching
                      val obj = org.json.JSONObject(decoded)
                      val title = obj.optString("title").ifBlank { view.title.orEmpty() }
                      val arr = obj.optJSONArray("urls") ?: JSONArray()
                      for (i in 0 until arr.length()) {
                        val found = arr.optString(i)
                        if (found.startsWith("http", true)) {
                          view.post {
                            if ((sniffGenByTab[tabId] ?: 0) == scanGen) {
                              recordSniffedForTab(tabId, found, clean, title)
                            }
                          }
                        }
                      }
                    }
                  }
                }, 800L)
              }
            }
          }

          override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: android.webkit.WebResourceError?,
          ) {
            if (request?.isForMainFrame == true) {
              android.util.Log.w(
                "StreamBrowser",
                "mainFrame error code=${error?.errorCode} desc=${error?.description} url=${request.url}",
              )
            }
          }

          override fun onReceivedHttpError(
            view: WebView?,
            request: WebResourceRequest?,
            errorResponse: WebResourceResponse?,
          ) {
            if (request?.isForMainFrame == true && (errorResponse?.statusCode ?: 0) >= 400) {
              android.util.Log.w(
                "StreamBrowser",
                "mainFrame httpError status=${errorResponse?.statusCode} url=${request.url}",
              )
            }
          }

          override fun onReceivedSslError(
            view: WebView?,
            handler: android.webkit.SslErrorHandler?,
            error: android.net.http.SslError?,
          ) {
            handler?.cancel()
            val badHost = runCatching { Uri.parse(error?.url.orEmpty()).host }.getOrNull().orEmpty().ifBlank { "website" }
            android.util.Log.w("StreamBrowser", "SSL error code=${error?.primaryError} url=${error?.url}")
            post {
              AppToast.makeText(context, "Blocked unsafe SSL certificate for $badHost", AppToast.LENGTH_SHORT).show()
            }
          }

          override fun onRenderProcessGone(
            view: WebView?,
            detail: android.webkit.RenderProcessGoneDetail?,
          ): Boolean {
            val crashed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() == true else true
            android.util.Log.e("StreamBrowser", "WebView renderer gone (crashed=$crashed) tab=$tabId")
            post {
              webViews.remove(tabId)?.let { dead ->
                (dead.parent as? ViewGroup)?.removeView(dead)
                runCatching { dead.destroy() }
              }
              tabLastActiveMs.remove(tabId)
              if (tabId == latestActiveTabId) {
                AppToast.makeText(context, "Tab stopped due to memory pressure — tap reload", AppToast.LENGTH_SHORT).show()
              }
            }
            return true
          }

          override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?,
          ): WebResourceResponse? {
            // Runs on Chromium's ThreadPoolForeg background thread — never call WebView getters here!
            val reqUrl = request?.url?.toString().orEmpty()
            val isMainFrame = request?.isForMainFrame == true
            val pageNow = if (isMainFrame) reqUrl else tabUrlRef.get().orEmpty()
            val refHeader = request?.requestHeaders?.entries?.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
            val s = StreamBrowserStore.settings.value
            // Only skip adblock for actual Cloudflare challenge frames/requests or full-page
            // challenge interstitials — never let an embedded Turnstile widget disable AdBlock
            // for all ads/popups across an entire website.
            val isChallengeRequest =
              tabIsChallengeRef.get() ||
                isCloudflareChallenge(pageNow) ||
                isCloudflareChallenge(reqUrl) ||
                isCloudflareChallenge(refHeader)
            if (isMainFrame && isCloudflareChallenge(reqUrl)) {
              tabIsChallengeRef.set(true)
            }
            val skipCf = s.skipAdblockInCloudflare && isChallengeRequest
            if (!skipCf && BrowserAdBlocker.shouldBlockRequest(reqUrl, pageNow, s.adBlockEnabled)) {
              post { blockedCount++ }
              return BrowserAdBlocker.emptyBlockedResponse()
            }
            if (s.captureMediaEnabled && MediaUrlClassifier.isMediaAssetUrl(reqUrl)) {
              val bestPage = if (pageNow.startsWith("http", true)) pageNow else refHeader
              val titleNow = tabTitleRef.get().orEmpty()
              post { recordSniffedForTab(tabId, reqUrl, bestPage, titleNow, fromNetwork = true) }
            }
            return null
          }
        }

      setDownloadListener(
        DownloadListener { dlUrl, _, contentDisposition, mimeType, _ ->
          if (dlUrl.startsWith("http", true)) {
            val clean = MediaUrlClassifier.stripByteRangeParams(dlUrl)
            val ref = this.url.orEmpty()
            val ua = latestSettings.resolveUserAgent(defaultSystemUa)
            val headers =
              buildMap {
                put("User-Agent", ua)
                if (ref.startsWith("http", true)) put("Referer", ref)
                runCatching { CookieManager.getInstance().getCookie(clean) }
                  .getOrNull()
                  ?.takeIf { it.isNotBlank() }
                  ?.let { put("Cookie", it) }
              }
            val meta = MediaUrlClassifier.classify(clean)
            val guessedName =
              runCatching { android.webkit.URLUtil.guessFileName(clean, contentDisposition, mimeType) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() && !it.equals("downloadfile.bin", ignoreCase = true) }
            val dlTitle =
              when {
                latestSettings.usePageTitleAsFilename && meta.isManifest && !title.isNullOrBlank() ->
                  title.orEmpty().take(50)
                guessedName != null -> guessedName.substringBeforeLast('.').ifBlank { guessedName }.take(80)
                latestSettings.usePageTitleAsFilename && !title.isNullOrBlank() -> title.orEmpty().take(50)
                else -> "download"
              }
            val item =
              SniffedMediaUrl(
                url = clean,
                label = buildSniffedLabel(clean, dlTitle),
                pageUrl = ref,
                headers = headers,
                kind =
                  when (meta.kind) {
                    MediaTrackKind.PROGRESSIVE -> SniffedTrackKind.PROGRESSIVE
                    MediaTrackKind.VIDEO_ONLY -> SniffedTrackKind.VIDEO_ONLY
                    MediaTrackKind.AUDIO_ONLY -> SniffedTrackKind.AUDIO_ONLY
                  },
                assetId = meta.assetId,
                isH264 = meta.isH264,
                qualityScore = meta.qualityScore,
                downloadTitle = dlTitle,
                isManifest = meta.isManifest,
              )
            onDownloadUrl(item)
            if (latestSettings.openDownloadsOnStart) onCloseDialog()
          }
        },
      )

      if (tab.url.startsWith("http", true)) {
        loadUrlClean(this, tab.url, latestSettings)
      }
    }
  }

  fun navigateActive(raw: String) {
    val tab = activeTab ?: return
    val url = StreamBrowserStore.normalizeInputUrl(raw, isIncognito = tab.isIncognito) ?: return
    addressField = TextFieldValue(url, TextRange(url.length))
    addressFocused = false
    keyboardController?.hide()
    focusManager.clearFocus()
    rawSniffedByTab.remove(tab.id)
    capturedNetworkMediaByTab.remove(tab.id)
    dismissedSniffKeysByTab.remove(tab.id)
    sniffedByTab[tab.id] = emptyList()
    lastPageBeforeHomeByTab.remove(tab.id)
    StreamBrowserStore.updateTab(tab.id, url = url)
    val wv = webViews.getOrPut(tab.id) { createWebViewForTab(tab.copy(url = url)) }
    loadUrlClean(wv, url, latestSettings)
  }

  fun safeDestroyWebView(wv: WebView) {
    (wv.parent as? ViewGroup)?.removeView(wv)
    runCatching {
      wv.stopLoading()
      wv.webViewClient = WebViewClient()
      wv.webChromeClient = null
      wv.onPause()
      wv.destroy()
    }
  }

  fun evictOldWebViewsIfNeeded(keepTabId: String) {
    if (webViews.size <= MAX_LIVE_WEBVIEWS) return
    val toEvict =
      webViews.keys
        .filter { it != keepTabId }
        .sortedBy { tabLastActiveMs[it] ?: 0L }
        .take(webViews.size - MAX_LIVE_WEBVIEWS)
    toEvict.forEach { oldId ->
      webViews.remove(oldId)?.let(::safeDestroyWebView)
      tabLastActiveMs.remove(oldId)
    }
  }

  fun destroyTabWebView(tabId: String) {
    webViews.remove(tabId)?.let { wv ->
      runCatching { wv.clearHistory() }
      safeDestroyWebView(wv)
    }
    tabLastActiveMs.remove(tabId)
    lastPageBeforeHomeByTab.remove(tabId)
    rawSniffedByTab.remove(tabId)
    capturedNetworkMediaByTab.remove(tabId)
    dismissedSniffKeysByTab.remove(tabId)
    sniffedByTab.remove(tabId)
    lastSniffPageKeyByTab.remove(tabId)
    sniffGenByTab.remove(tabId)
    progressByTab.remove(tabId)
    canBackByTab.remove(tabId)
    canFwdByTab.remove(tabId)
  }

  fun navigateBackInBrowser(allowExit: Boolean) {
    val tab = activeTab
    val wv = tab?.let { webViews[it.id] }
    when {
      customFullscreenView != null -> {
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenView = null
        customFullscreenCallback = null
        savedOrientation?.let { orig ->
          activity?.requestedOrientation = orig
          savedOrientation = null
        }
      }
      showMenu -> showMenu = false
      showTabSwitcher -> showTabSwitcher = false
      addressFocused -> {
        addressFocused = false
        keyboardController?.hide()
        focusManager.clearFocus()
      }
      tab != null && wv != null && wv.canGoBack() -> {
        wv.goBack()
      }
      tab != null && tab.url.isNotBlank() -> {
        // Return to the browser's Speed Dial homepage while preserving a Forward shortcut back.
        lastPageBeforeHomeByTab[tab.id] = tab.url
        runCatching { wv?.stopLoading() }
        progressByTab[tab.id] = 100
        rawSniffedByTab.remove(tab.id)
        capturedNetworkMediaByTab.remove(tab.id)
        dismissedSniffKeysByTab.remove(tab.id)
        sniffedByTab[tab.id] = emptyList()
        canBackByTab[tab.id] = false
        canFwdByTab[tab.id] = true
        StreamBrowserStore.updateTab(tab.id, url = "", title = if (tab.isIncognito) "Incognito Tab" else "New Tab")
        addressField = TextFieldValue("")
      }
      allowExit -> exitBrowser()
    }
  }

  fun navigateForwardInBrowser() {
    val tab = activeTab ?: return
    val wv = webViews[tab.id]
    if (tab.url.isBlank()) {
      val saved = lastPageBeforeHomeByTab.remove(tab.id)
      if (!saved.isNullOrBlank()) {
        navigateActive(saved)
      }
    } else if (wv != null && wv.canGoForward()) {
      wv.goForward()
    }
  }

  DisposableEffect(Unit) {
    onDispose {
      savedOrientation?.let { orig ->
        activity?.requestedOrientation = orig
        savedOrientation = null
      }
      if (latestSettings.pauseJsWhenBackgrounded) {
        webViews.values.forEach { runCatching { it.onPause() } }
      }
      webViews.values.forEach(::safeDestroyWebView)
      webViews.clear()
      tabLastActiveMs.clear()
      lastPageBeforeHomeByTab.clear()
    }
  }

  BackHandler {
    navigateBackInBrowser(allowExit = true)
  }

  fun copyToClipboard(text: String, msg: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("url", text))
    AppToast.makeText(context, msg, AppToast.LENGTH_SHORT).show()
  }

  fun shareUrl(text: String) {
    val intent =
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
      }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share link")) }
  }

  fun toggleCurrentHostAllowlist() {
    if (activeHost.isBlank()) return
    val updated = BrowserAdBlocker.toggleAllowlistHost(allowlist, activeHost)
    downloadPreferences.browserAllowlist.set(updated)
    AppToast.makeText(
      context,
      if (hostAllowlisted) "AdBlock re-enabled on $activeHost" else "AdBlock paused on $activeHost",
      AppToast.LENGTH_SHORT,
    ).show()
    activeTab?.let { webViews[it.id]?.reload() }
  }

  val suggestions =
    remember(addressField.text, addressFocused, history) {
      if (!addressFocused) emptyList()
      else {
        val q = addressField.text.trim()
        if (q.isBlank()) {
          history.take(5).map { it.title to it.url }.distinctBy { it.second }
        } else {
          history.take(80)
            .filter { it.title.contains(q, true) || it.url.contains(q, true) }
            .map { it.title to it.url }
            .distinctBy { it.second }
            .take(5)
        }
      }
    }

  var swipeAccum by remember { mutableFloatStateOf(0f) }

  @Composable
  fun AddressChromeBar() {
    Surface(
      color = chromeBg,
      border = borderStroke,
      shape = RoundedCornerShape(0.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        if (isLoading) {
          LinearProgressIndicator(
            progress = { (activeProgress / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(if (retro != null) 4.dp else 2.5.dp),
            color = accentColor,
            trackColor = Color.Transparent,
            drawStopIndicator = {},
            gapSize = 0.dp,
          )
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .then(
                if (settings.swipeAddressBarToSwitchTabs && tabs.size > 1) {
                  Modifier.pointerInput(tabs.size) {
                    detectHorizontalDragGestures(
                      onDragStart = { swipeAccum = 0f },
                      onHorizontalDrag = { _, dragAmount -> swipeAccum += dragAmount },
                      onDragEnd = {
                        if (swipeAccum > 120f) StreamBrowserStore.cycleTab(-1)
                        else if (swipeAccum < -120f) StreamBrowserStore.cycleTab(1)
                        swipeAccum = 0f
                      },
                    )
                  }
                } else {
                  Modifier
                },
              )
              .padding(horizontal = 6.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          // In-browser Back (never exits browser — returns to Speed Dial homepage at start of tab)
          BrowserIconBtn(
            onClick = { if (canStepBack) navigateBackInBrowser(allowExit = false) },
            tint = if (canStepBack) inkColor else mutedColor.copy(alpha = 0.38f),
            shape = pillShape,
            desc = "Back",
          ) {
            Icon(Icons.RoundedFilled.ArrowBack, contentDescription = null, modifier = Modifier.size(20.dp))
          }

          // Dedicated In-browser Forward button
          BrowserIconBtn(
            onClick = { if (canStepForward) navigateForwardInBrowser() },
            tint = if (canStepForward) inkColor else mutedColor.copy(alpha = 0.38f),
            shape = pillShape,
            desc = "Forward",
          ) {
            Icon(Icons.RoundedFilled.ArrowForward, contentDescription = null, modifier = Modifier.size(20.dp))
          }

          // Address input box
          Row(
            modifier =
              Modifier
                .weight(1f)
                .height(46.dp)
                .clip(pillShape)
                .background(
                  if (activeIsIncognito) incognitoAccent.copy(alpha = 0.14f)
                  else (retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)),
                )
                .border(
                  width = if (retro != null) 1.5.dp else 1.dp,
                  color =
                    when {
                      addressFocused -> accentColor
                      activeIsIncognito -> incognitoAccent.copy(alpha = 0.65f)
                      retro != null -> retro.border
                      else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                    },
                  shape = pillShape,
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector =
                when {
                  activeIsIncognito -> Icons.RoundedFilled.VisibilityOff
                  activeTab?.url?.startsWith("https://", true) == true -> Icons.RoundedFilled.Lock
                  activeTab?.url?.startsWith("http://", true) == true -> Icons.RoundedFilled.LockOpen
                  else -> Icons.RoundedFilled.Search
                },
              contentDescription = null,
              tint =
                when {
                  activeIsIncognito -> incognitoAccent
                  activeTab?.url?.startsWith("https://", true) == true -> Color(0xFF22C55E)
                  else -> mutedColor
                },
              modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
              if (addressField.text.isBlank()) {
                Text(
                  text = if (activeIsIncognito) "Search privately…" else "Search or enter URL",
                  style = MaterialTheme.typography.bodyMedium,
                  color = mutedColor,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              BasicTextField(
                value = addressField,
                onValueChange = { addressField = it },
                singleLine = true,
                textStyle = TextStyle(color = inkColor, fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                cursorBrush = SolidColor(accentColor),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { navigateActive(addressField.text) }),
                modifier =
                  Modifier.fillMaxWidth().onFocusChanged { st ->
                    addressFocused = st.isFocused
                    if (st.isFocused && addressField.text.isNotEmpty()) {
                      addressField = addressField.copy(selection = TextRange(0, addressField.text.length))
                    }
                  },
              )
            }
            if (addressFocused && addressField.text.isNotEmpty()) {
              Icon(
                Icons.RoundedFilled.Close,
                contentDescription = "Clear",
                tint = mutedColor,
                modifier = Modifier.size(18.dp).clickable { addressField = TextFieldValue("") },
              )
            } else if (activeTab != null && activeTab.url.startsWith("http", true)) {
              Icon(
                imageVector = if (isLoading) Icons.RoundedFilled.Close else Icons.RoundedFilled.Refresh,
                contentDescription = if (isLoading) "Stop" else "Reload",
                tint = mutedColor,
                modifier =
                  Modifier.size(18.dp).clickable {
                    val wv = webViews[activeTab.id]
                    if (isLoading) wv?.stopLoading() else wv?.reload()
                  },
              )
            }
          }

          // Toolbar detected media badge (always visible unless user picks floating button mode)
          if (!settings.showFloatingDownloadButton) {
            val hasMedia = activeSniffed.isNotEmpty()
            val sniffInteraction = remember { MutableInteractionSource() }
            Surface(
              onClick = { showSniffed = true },
              shape = pillShape,
              color = if (hasMedia) accentColor else (retro?.surfaceAlt ?: cardPalette.containerColor),
              border = if (hasMedia) {
                if (retro != null) BorderStroke(1.5.dp, retro.border) else null
              } else {
                borderStroke
              },
              interactionSource = sniffInteraction,
              modifier =
                Modifier
                  .then(if (!hasMedia) Modifier.size(34.dp) else Modifier)
                  .then(if (retro != null) Modifier.retroKeycapPress(sniffInteraction, enabled = true, offset = 1.dp) else Modifier),
            ) {
              Row(
                modifier = if (hasMedia) Modifier.padding(horizontal = 7.dp, vertical = 6.dp) else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
              ) {
                Icon(
                  Icons.RoundedFilled.Download,
                  contentDescription = "Detected media",
                  tint = if (hasMedia) {
                    if (activeIsIncognito) Color.White else (retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary)
                  } else {
                    if (settings.captureMediaEnabled) inkColor else mutedColor
                  },
                  modifier = Modifier.size(if (hasMedia) 14.dp else 18.dp),
                )
                if (hasMedia) {
                  Text(
                    text = "${activeSniffed.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (activeIsIncognito) Color.White else (retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary),
                  )
                }
              }
            }
          }

          // Tab count button
          val tabInteraction = remember { MutableInteractionSource() }
          Box(
            modifier =
              Modifier
                .size(34.dp)
                .then(if (retro != null) Modifier.retroKeycapPress(tabInteraction, enabled = true, offset = 1.dp) else Modifier)
                .clip(if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(9.dp))
                .border(
                  width = if (retro != null) 1.5.dp else 1.4.dp,
                  color = if (activeIsIncognito) incognitoAccent else inkColor,
                  shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(9.dp),
                )
                .clickable(interactionSource = tabInteraction, indication = null) { showTabSwitcher = true },
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (tabs.size > 99) "∞" else "${tabs.size}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              color = if (activeIsIncognito) incognitoAccent else inkColor,
            )
          }

          // 1DM+-style Overflow Menu
          Box {
            BrowserIconBtn(onClick = { showMenu = true }, tint = inkColor, shape = pillShape, desc = "Menu") {
              Icon(Icons.RoundedFilled.MoreVert, contentDescription = null, modifier = Modifier.size(22.dp))
            }
            AppDropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
              // Top quick action icon bar (Home, Star, Reload, Settings — Back/Forward live on toolbar)
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  Icons.RoundedFilled.Home,
                  contentDescription = "Home (Speed Dial)",
                  tint = inkColor,
                  modifier = Modifier.size(20.dp).clickable {
                    showMenu = false
                    activeTab?.takeIf { it.url.isNotBlank() }?.let { tab ->
                      lastPageBeforeHomeByTab[tab.id] = tab.url
                      runCatching { webViews[tab.id]?.stopLoading() }
                      progressByTab[tab.id] = 100
                      rawSniffedByTab.remove(tab.id)
                      capturedNetworkMediaByTab.remove(tab.id)
                      dismissedSniffKeysByTab.remove(tab.id)
                      sniffedByTab[tab.id] = emptyList()
                      canBackByTab[tab.id] = false
                      canFwdByTab[tab.id] = true
                      StreamBrowserStore.updateTab(tab.id, url = "", title = if (tab.isIncognito) "Incognito Tab" else "New Tab")
                      addressField = TextFieldValue("")
                    }
                  },
                )
                Icon(
                  Icons.RoundedFilled.Refresh,
                  contentDescription = "Reload",
                  tint = inkColor,
                  modifier = Modifier.size(20.dp).clickable {
                    showMenu = false
                    activeTab?.let { webViews[it.id]?.reload() }
                  },
                )
                Icon(
                  Icons.RoundedFilled.Settings,
                  contentDescription = "Browser settings",
                  tint = accentColor,
                  modifier = Modifier.size(20.dp).clickable {
                    showMenu = false
                    showSettings = true
                  },
                )
              }
              HorizontalDivider()
              AppDropdownMenuItem(
                text = { Text("New Tab") },
                leadingIcon = { Icon(Icons.RoundedFilled.Add, null, modifier = Modifier.size(18.dp)) },
                onClick = { showMenu = false; StreamBrowserStore.createTab(incognito = false, switchTo = true) },
              )
              AppDropdownMenuItem(
                text = { Text("New Incognito Tab") },
                leadingIcon = { Icon(Icons.RoundedFilled.VisibilityOff, null, modifier = Modifier.size(18.dp)) },
                onClick = { showMenu = false; StreamBrowserStore.createTab(incognito = true, switchTo = true) },
              )
              if (activeTab != null) {
                AppDropdownMenuItem(
                  text = { Text("Clone Tab") },
                  leadingIcon = { Icon(Icons.RoundedFilled.ContentCopy, null, modifier = Modifier.size(18.dp)) },
                  onClick = { showMenu = false; StreamBrowserStore.cloneTab(activeTab.id) },
                )
              }
              AppDropdownMenuItem(
                text = { Text("Return to App") },
                leadingIcon = { Icon(Icons.RoundedFilled.Home, null, modifier = Modifier.size(18.dp)) },
                onClick = { showMenu = false; exitBrowser() },
              )
              HorizontalDivider()
              AppDropdownMenuItem(
                text = { Text(if (settings.adBlockEnabled) "Block Ads: ON ($blockedCount)" else "Block Ads: OFF") },
                leadingIcon = { Icon(Icons.RoundedFilled.Security, null, modifier = Modifier.size(18.dp)) },
                onClick = {
                  showMenu = false
                  StreamBrowserStore.updateSettings { it.copy(adBlockEnabled = !it.adBlockEnabled) }
                  activeTab?.let { webViews[it.id]?.reload() }
                },
              )
              if (activeHost.isNotBlank()) {
                AppDropdownMenuItem(
                  text = { Text(if (hostAllowlisted) "Enable AdBlock on site" else "Pause AdBlock on site") },
                  leadingIcon = { Icon(Icons.RoundedFilled.Check, null, modifier = Modifier.size(18.dp)) },
                  onClick = { showMenu = false; toggleCurrentHostAllowlist() },
                )
              }
              AppDropdownMenuItem(
                text = { Text("Manage AdBlock Hosts & Filters") },
                leadingIcon = { Icon(Icons.RoundedFilled.Language, null, modifier = Modifier.size(18.dp)) },
                onClick = { showMenu = false; showHostsAndFilters = true },
              )
              AppDropdownMenuItem(
                text = { Text(if (settings.captureMediaEnabled) "Capture Media: ON (${activeSniffed.size})" else "Capture Media: OFF") },
                leadingIcon = { Icon(Icons.RoundedFilled.Download, null, modifier = Modifier.size(18.dp)) },
                onClick = {
                  showMenu = false
                  if (settings.captureMediaEnabled) showSniffed = true
                  else StreamBrowserStore.updateSettings { it.copy(captureMediaEnabled = true) }
                },
              )
              AppDropdownMenuItem(
                text = { Text("History (${history.size})") },
                leadingIcon = { Icon(Icons.RoundedFilled.History, null, modifier = Modifier.size(18.dp)) },
                onClick = { showMenu = false; showHistory = true },
              )
              if (activeTab != null && activeTab.url.startsWith("http", true)) {
                AppDropdownMenuItem(
                  text = { Text("Copy URL") },
                  leadingIcon = { Icon(Icons.RoundedFilled.ContentCopy, null, modifier = Modifier.size(18.dp)) },
                  onClick = { showMenu = false; copyToClipboard(activeTab.url, "URL copied") },
                )
                AppDropdownMenuItem(
                  text = { Text("Share URL") },
                  leadingIcon = { Icon(Icons.RoundedFilled.Share, null, modifier = Modifier.size(18.dp)) },
                  onClick = { showMenu = false; shareUrl(activeTab.url) },
                )
                AppDropdownMenuItem(
                  text = { Text("Open in External Browser") },
                  leadingIcon = { Icon(Icons.RoundedFilled.Language, null, modifier = Modifier.size(18.dp)) },
                  onClick = {
                    showMenu = false
                    runCatching {
                      context.startActivity(
                        Intent.createChooser(
                          Intent(Intent.ACTION_VIEW, Uri.parse(activeTab.url)),
                          "Open in browser",
                        ),
                      )
                    }.onFailure {
                      AppToast.makeText(context, "No external browser found", AppToast.LENGTH_SHORT).show()
                    }
                  },
                )
              }
              AppDropdownMenuItem(
                text = {
                  val desk = settings.isHostDesktop(activeHost)
                  Text(if (activeHost.isNotBlank()) (if (desk) "Mobile Site • Site" else "Desktop Site • Site") else (if (desk) "Mobile Site" else "Desktop Site"))
                },
                leadingIcon = { Icon(Icons.RoundedFilled.Language, null, modifier = Modifier.size(18.dp)) },
                onClick = {
                  showMenu = false
                  if (activeHost.isNotBlank()) {
                    StreamBrowserStore.toggleDesktopHost(activeHost)
                  } else {
                    StreamBrowserStore.updateSettings {
                      val desk = it.persistentDesktopMode || it.userAgentMode == BrowserUserAgentMode.DESKTOP
                      it.copy(
                        persistentDesktopMode = false,
                        userAgentMode = if (desk) BrowserUserAgentMode.ANDROID_MOBILE else BrowserUserAgentMode.DESKTOP,
                      )
                    }
                  }
                  activeTab?.let { webViews[it.id]?.reload() }
                },
              )
              AppDropdownMenuItem(
                text = { Text("Browser Settings") },
                leadingIcon = { Icon(Icons.RoundedFilled.Settings, null, modifier = Modifier.size(18.dp)) },
                onClick = {
                  showMenu = false
                  showSettings = true
                },
              )
            }
          }
        }

        // Refresh-link helper banner
        AnimatedVisibility(visible = !refreshBannerTitle.isNullOrBlank()) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .background(accentColor.copy(alpha = 0.14f))
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "Play \"$refreshBannerTitle\" to capture a fresh link",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = inkColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Icon(Icons.RoundedFilled.Close, contentDescription = "Dismiss", tint = mutedColor, modifier = Modifier.size(16.dp).clickable { refreshBannerTitle = null })
          }
        }

        if (false) {
          LinearProgressIndicator(
            progress = { (activeProgress / 100f).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(if (retro != null) 4.dp else 2.5.dp),
            color = accentColor,
            trackColor = Color.Transparent,
            drawStopIndicator = {},
            gapSize = 0.dp,
          )
        }
      }
    }
  }

  Surface(
    color = bgColor,
    modifier =
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .navigationBarsPadding(),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(modifier = Modifier.fillMaxSize()) {
        AddressChromeBar()

        // Main Content Area — never wrapped in imePadding() so WebView never resizes/relayouts
        // on every frame of the keyboard open/close animation.
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val tab = activeTab
        if (tab == null || tab.url.isBlank()) {
          // Homepage / Speed Dial
          Column(
            modifier =
              Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            if (activeIsIncognito) {
              Surface(
                shape = cardShape,
                color = incognitoAccent.copy(alpha = 0.14f),
                border = BorderStroke(if (retro != null) 1.5.dp else 1.dp, incognitoAccent.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  Icon(Icons.RoundedFilled.VisibilityOff, contentDescription = null, tint = incognitoAccent, modifier = Modifier.size(22.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text("Incognito Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor)
                    Text(
                      "No history, form data, or tab restore saved. WebView shares process cookies across tabs.",
                      style = MaterialTheme.typography.labelSmall,
                      color = mutedColor,
                    )
                  }
                }
              }
            }

            // Quick Shield Bar
            Surface(
              onClick = {
                showSettings = true
              },
              shape = cardShape,
              color = chromeBg,
              border = borderStroke,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .then(
                    if (retro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(surfaceStyle, offset = 2.dp)
                    else Modifier,
                  ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(Icons.RoundedFilled.Security, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    if (settings.adBlockEnabled) "Ad & Popup Shield ON" else "Ad Shield OFF",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = inkColor,
                  )
                  Text(
                    "$blockedCount blocked • ${adStats.domainCount} domains",
                    style = MaterialTheme.typography.labelSmall,
                    color = mutedColor,
                  )
                }
                Text("Config", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = accentColor)
              }
            }

            if (history.isNotEmpty()) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor, modifier = Modifier.weight(1f))
                Text("See all", style = MaterialTheme.typography.labelMedium, color = accentColor, modifier = Modifier.clickable { showHistory = true }.padding(4.dp))
              }
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                history.take(5).forEach { entry ->
                  Surface(onClick = { navigateActive(entry.url) }, shape = cardShape, color = chromeBg, border = borderStroke) {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                      Icon(Icons.RoundedFilled.History, contentDescription = null, tint = mutedColor, modifier = Modifier.size(16.dp))
                      Column(modifier = Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(entry.url, style = MaterialTheme.typography.labelSmall, color = mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      }
                    }
                  }
                }
              }
            }
          }
        } else {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
              FrameLayout(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
              }
            },
            update = { container ->
              tabLastActiveMs[tab.id] = android.os.SystemClock.elapsedRealtime()
              val wv = webViews.getOrPut(tab.id) { createWebViewForTab(tab) }
              evictOldWebViewsIfNeeded(keepTabId = tab.id)
              if (container.childCount != 1 || container.getChildAt(0) !== wv) {
                (wv.parent as? ViewGroup)?.removeView(wv)
                container.removeAllViews()
                container.addView(wv)
                if (settings.pauseJsWhenBackgrounded) {
                  webViews.forEach { (id, other) -> if (id != tab.id) other.onPause() }
                  wv.onResume()
                }
              }
            },
          )
        }

        // Floating detected media download button (always visible when floating mode is enabled)
        if (settings.showFloatingDownloadButton) {
          val hasMedia = activeSniffed.isNotEmpty()
          Surface(
            onClick = { showSniffed = true },
            shape = pillShape,
            color = if (hasMedia) accentColor else (retro?.surfaceAlt ?: cardPalette.containerColor.copy(alpha = 0.92f)),
            border = if (hasMedia) {
              if (retro != null) BorderStroke(1.5.dp, retro.border) else null
            } else {
              borderStroke
            },
            shadowElevation = if (retro != null) 0.dp else 6.dp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = if (hasMedia) 14.dp else 12.dp, vertical = if (hasMedia) 10.dp else 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                Icons.RoundedFilled.Download,
                contentDescription = "Detected media",
                tint = if (hasMedia) {
                  if (activeIsIncognito) Color.White else (retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary)
                } else {
                  if (settings.captureMediaEnabled) inkColor else mutedColor
                },
                modifier = Modifier.size(18.dp),
              )
              if (hasMedia) {
                Text(
                  "${activeSniffed.size}",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.ExtraBold,
                  color = if (activeIsIncognito) Color.White else (retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary),
                )
              }
            }
          }
        }

        // Address bar autocomplete dropdown overlay (top mode)
        if (addressFocused && suggestions.isNotEmpty()) {
          Surface(
            shape = cardShape,
            color = retro?.surface ?: MaterialTheme.colorScheme.surfaceContainerHigh,
            border = borderStroke,
            shadowElevation = if (retro != null) 0.dp else 6.dp,
            modifier =
              Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 10.dp, vertical = 4.dp),
          ) {
            Column {
              suggestions.forEachIndexed { idx, (title, url) ->
                Row(
                  modifier = Modifier.fillMaxWidth().clickable { navigateActive(url) }.padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(Icons.RoundedFilled.Search, contentDescription = null, tint = mutedColor, modifier = Modifier.size(16.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(url, style = MaterialTheme.typography.labelSmall, color = mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  }
                }
                if (idx < suggestions.lastIndex) {
                  HorizontalDivider(color = retro?.border?.copy(alpha = 0.25f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
              }
            }
          }
        }
      }

        if (false) {
          Spacer(Modifier.height(60.dp))
        }
      }

      if (false) {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .align(Alignment.BottomCenter)
              .imePadding(),
        ) {
          if (addressFocused && suggestions.isNotEmpty()) {
            Surface(
              shape = cardShape,
              color = retro?.surface ?: MaterialTheme.colorScheme.surfaceContainerHigh,
              border = borderStroke,
              shadowElevation = if (retro != null) 0.dp else 6.dp,
              modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
              Column {
                suggestions.forEachIndexed { idx, (title, url) ->
                  Row(
                    modifier = Modifier.fillMaxWidth().clickable { navigateActive(url) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Icon(Icons.RoundedFilled.Search, contentDescription = null, tint = mutedColor, modifier = Modifier.size(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                      Text(title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = inkColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(url, style = MaterialTheme.typography.labelSmall, color = mutedColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                  }
                  if (idx < suggestions.lastIndex) {
                    HorizontalDivider(color = retro?.border?.copy(alpha = 0.25f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                  }
                }
              }
            }
          }
          AddressChromeBar()
        }
      }
    }
  }

  // Fullscreen HTML5 Video Container (hides system bars cleanly in immersive mode)
  customFullscreenView?.let { fsView ->
    Dialog(
      onDismissRequest = {
        customFullscreenCallback?.onCustomViewHidden()
        customFullscreenView = null
        customFullscreenCallback = null
        savedOrientation?.let { orig -> activity?.requestedOrientation = orig; savedOrientation = null }
      },
      properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
      val fsComposeView = androidx.compose.ui.platform.LocalView.current
      DisposableEffect(fsComposeView) {
        val win = (fsComposeView.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: activity?.window
        val ctrl = win?.let { androidx.core.view.WindowCompat.getInsetsController(it, fsComposeView) }
        ctrl?.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl?.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        onDispose {
          ctrl?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
      }
      AndroidView(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        factory = { (fsView.parent as? ViewGroup)?.removeView(fsView); fsView },
      )
    }
  }

  // External App Launch Confirmation Dialog (ASK mode)
  pendingExternalAppUri?.let { extUri ->
    AppAlertDialog(
      onDismissRequest = { pendingExternalAppUri = null },
      title = { Text("Open external app?") },
      text = {
        Text(
          text = "This website wants to open another app:\n$extUri",
          style = MaterialTheme.typography.bodySmall,
          maxLines = 4,
          overflow = TextOverflow.Ellipsis,
        )
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            pendingExternalAppUri = null
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(extUri))) }
          },
        ) {
          Text("Open")
        }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { pendingExternalAppUri = null }) {
          Text("Cancel")
        }
      },
    )
  }

  if (showTabSwitcher) {
    BrowserTabSwitcherDialog(
      tabs = tabs,
      activeTabId = activeTabId,
      surfaceStyle = surfaceStyle,
      isDark = systemIsDark,
      cardPalette = cardPalette,
      onSelectTab = { id -> StreamBrowserStore.selectTab(id); showTabSwitcher = false },
      onCloseTab = { id -> destroyTabWebView(id); StreamBrowserStore.closeTab(id) },
      onNewTab = { incognito -> StreamBrowserStore.createTab(incognito = incognito, switchTo = true); showTabSwitcher = false },
      onCloseAll = { incognitoOnly -> StreamBrowserStore.closeAllTabs(incognitoOnly).forEach(::destroyTabWebView) },
      onDismiss = { showTabSwitcher = false },
    )
  }

  if (showHistory) {
    BrowserHistoryDialog(
      history = history,
      surfaceStyle = surfaceStyle,
      cardPalette = cardPalette,
      onOpen = { url, newTab ->
        if (newTab) StreamBrowserStore.createTab(url = url, incognito = activeIsIncognito)
        else navigateActive(url)
      },
      onDelete = { id -> StreamBrowserStore.removeHistory(id) },
      onClearAll = { StreamBrowserStore.clearHistory() },
      onDismiss = { showHistory = false },
    )
  }

  longPressTarget?.let { target ->
    BrowserLongPressDialog(
      target = target,
      surfaceStyle = surfaceStyle,
      onOpenNewTab = { StreamBrowserStore.createTab(url = target.url, incognito = false) },
      onOpenIncognito = { StreamBrowserStore.createTab(url = target.url, incognito = true) },
      onCopy = { copyToClipboard(target.url, "Link copied") },
      onShare = { shareUrl(target.url) },
      onDownload = {
        val ua = settings.resolveUserAgent(defaultSystemUa)
        val headers =
          buildMap {
            put("User-Agent", ua)
            activeTab?.url?.takeIf { it.startsWith("http", true) }?.let { put("Referer", it) }
            runCatching { CookieManager.getInstance().getCookie(target.url) }
              .getOrNull()
              ?.takeIf { it.isNotBlank() }
              ?.let { put("Cookie", it) }
          }
        onDownloadUrl(
          SniffedMediaUrl(
            url = target.url,
            label = buildSniffedLabel(target.url, if (target.isImage) "image" else "download"),
            pageUrl = activeTab?.url.orEmpty(),
            headers = headers,
            downloadTitle = if (target.isImage) "image" else "download",
          ),
        )
        if (settings.openDownloadsOnStart) onCloseDialog()
      },
      onDismiss = { longPressTarget = null },
    )
  }

  if (showSniffed) {
    val activeYtUrl =
      activeTab?.url?.takeIf { url ->
        app.video.player.utils.media.HttpUtils.isYouTubeUrl(url) &&
          Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/embed/|/live/)[A-Za-z0-9_-]{11}""").containsMatchIn(url)
      }
    fun rescanMediaForTab(
      tabId: String,
      showFeedback: Boolean = false,
      clearDismissed: Boolean = false,
      replayNetworkCache: Boolean = false,
    ) {
      if (!latestSettings.captureMediaEnabled) {
        if (showFeedback) {
          AppToast.makeText(context, "Capture Media is OFF — enable it first", AppToast.LENGTH_SHORT).show()
        }
        return
      }
      val wv = webViews[tabId]
      val page = wv?.url.orEmpty().ifBlank { tabs.firstOrNull { it.id == tabId }?.url.orEmpty() }
      if (!page.startsWith("http", true)) {
        if (showFeedback) {
          AppToast.makeText(context, "Open a webpage to scan for media", AppToast.LENGTH_SHORT).show()
        }
        return
      }
      if (wv == null) {
        if (showFeedback) {
          AppToast.makeText(context, "Page not ready yet — wait or reload", AppToast.LENGTH_SHORT).show()
        }
        return
      }
      val before = sniffedByTab[tabId]?.size ?: 0
      if (clearDismissed) {
        dismissedSniffKeysByTab.remove(tabId)
      }
      if (replayNetworkCache) {
        // Retry URLs whose earlier probe failed transiently, then replay captured iframe/MSE network URLs.
        rawSniffedByTab[tabId]?.removeAll { it.probe?.isValid == false }
        val cached = capturedNetworkMediaByTab[tabId]?.toList().orEmpty()
        cached.forEach { (cachedUrl, cachedPage, cachedTitle) ->
          recordSniffedForTab(
            tabId = tabId,
            rawUrl = cachedUrl,
            pageUrl = cachedPage.ifBlank { page },
            titleHint = cachedTitle.ifBlank { wv.title.orEmpty() },
            fromNetwork = false,
          )
        }
      }
      val titleHint = wv.title.orEmpty()
      val scanGen = sniffGenByTab[tabId] ?: 0
      wv.evaluateJavascript(UNIVERSAL_MEDIA_SCAN_JS) { result ->
        if ((sniffGenByTab[tabId] ?: 0) != scanGen) return@evaluateJavascript
        val candidates = buildList {
          if (!result.isNullOrBlank() && result != "null") {
            runCatching {
              val decoded = JSONTokener(result).nextValue() as? String ?: return@runCatching
              val obj = org.json.JSONObject(decoded)
              val title = obj.optString("title").ifBlank { titleHint }
              val arr = obj.optJSONArray("urls") ?: JSONArray()
              for (i in 0 until arr.length()) {
                val found = arr.optString(i)
                if (found.startsWith("http", true)) add(found to title)
              }
            }
          }
        }
        wv.post {
          if ((sniffGenByTab[tabId] ?: 0) != scanGen) return@post
          candidates.forEach { (found, title) ->
            recordSniffedForTab(tabId, found, page, title, fromNetwork = false)
          }
          if (showFeedback) {
            val total = sniffedByTab[tabId]?.size ?: 0
            val added = (total - before).coerceAtLeast(0)
            val msg =
              when {
                added > 0 -> "Re-scanned: $added found ($total total)"
                total > 0 -> "Active video already listed ($total)"
                else -> "No active video found yet — press play on video"
              }
            AppToast.makeText(context, msg, AppToast.LENGTH_SHORT).show()
          }
        }
      }
    }

    BrowserSniffedMediaDialog(
      items = activeSniffed,
      surfaceStyle = surfaceStyle,
      cardPalette = cardPalette,
      youtubePageUrl = activeYtUrl,
      onYouTubeStream = onYouTubeStream,
      onYouTubeDownload = onYouTubeDownload,
      onStream = { chosen -> onStreamUrl(chosen, activeSniffed); onCloseDialog() },
      onDownload = { chosen ->
        onDownloadUrl(chosen)
        if (settings.openDownloadsOnStart) onCloseDialog()
      },
      onRemoveItem = { item ->
        activeTab?.let { tab ->
          val key = MediaUrlClassifier.streamDedupeKey(item.url)
          dismissedSniffKeysByTab.getOrPut(tab.id) { mutableSetOf() }.add(key)
          rawSniffedByTab[tab.id]?.removeAll { MediaUrlClassifier.streamDedupeKey(it.url) == key }
          rebuildSniffedForTab(tab.id)
        }
      },
      onClear = {
        activeTab?.let { tab ->
          sniffGenByTab[tab.id] = (sniffGenByTab[tab.id] ?: 0) + 1
          rawSniffedByTab.remove(tab.id)
          sniffedByTab[tab.id] = emptyList()
          // Automatically re-scan live DOM so currently playing video reappears without replaying cleared ads.
          rescanMediaForTab(tab.id, showFeedback = true, clearDismissed = false, replayNetworkCache = false)
        }
      },
      onRescan = {
        activeTab?.let { tab ->
          rescanMediaForTab(tab.id, showFeedback = true, clearDismissed = true, replayNetworkCache = true)
        }
      },
      onDismiss = { showSniffed = false },
    )
  }

  if (showSettings) {
    BrowserSettingsDialog(
      settings = settings,
      currentHost = activeHost,
      hostAllowlisted = hostAllowlisted,
      blockedCount = blockedCount,
      adStats = adStats,
      surfaceStyle = surfaceStyle,
      onUpdateSettings = { transform -> StreamBrowserStore.updateSettings(transform) },
      onToggleHostAllowlist = ::toggleCurrentHostAllowlist,
      onOpenHostsAndFilters = { showHostsAndFilters = true },
      onSyncFilters = {
        scope.launch {
          val presets = enabledPresetIdsRaw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
          val res = BrowserAdBlocker.syncFilterLists(context, presets, customListUrl, okHttpClient)
          res.fold(
            onSuccess = {
              downloadPreferences.browserFiltersLastSyncMs.set(System.currentTimeMillis())
              AppToast.makeText(context, "Filters synced: ${it.domainCount} domains", AppToast.LENGTH_SHORT).show()
            },
            onFailure = { AppToast.makeText(context, it.message ?: "Filter sync failed", AppToast.LENGTH_SHORT).show() },
          )
        }
      },
      onClearCache = {
        applyClearData(cache = true, historyClear = false, cookies = false, storage = false, reloadActive = true)
        AppToast.makeText(context, "Cache cleared", AppToast.LENGTH_SHORT).show()
      },
      onClearHistory = {
        applyClearData(cache = false, historyClear = true, cookies = false, storage = false)
        AppToast.makeText(context, "History cleared", AppToast.LENGTH_SHORT).show()
      },
      onClearCookies = {
        applyClearData(cache = false, historyClear = false, cookies = true, storage = false, reloadActive = true)
        AppToast.makeText(context, "Cookies cleared", AppToast.LENGTH_SHORT).show()
      },
      onClearStorage = {
        applyClearData(cache = false, historyClear = false, cookies = false, storage = true, reloadActive = true)
        AppToast.makeText(context, "Web storage cleared", AppToast.LENGTH_SHORT).show()
      },
      onClearAll = {
        applyClearData(cache = true, historyClear = true, cookies = true, storage = true, reloadActive = true)
        AppToast.makeText(context, "All browser data cleared", AppToast.LENGTH_SHORT).show()
      },
      onDismiss = { showSettings = false },
    )
  }

  if (showHostsAndFilters) {
    BrowserHostsAndFiltersDialog(
      surfaceStyle = surfaceStyle,
      onDismiss = { showHostsAndFilters = false },
    )
  }
}

@Composable
private fun BrowserIconBtn(
  onClick: () -> Unit,
  tint: Color,
  shape: Shape,
  desc: String,
  content: @Composable () -> Unit,
) {
  Box(
    modifier = Modifier.size(38.dp).clip(shape).clickable(onClickLabel = desc, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    CompositionLocalProvider(LocalContentColor provides tint) {
      content()
    }
  }
}
