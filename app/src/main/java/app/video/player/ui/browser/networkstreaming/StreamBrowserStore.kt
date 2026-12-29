/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

enum class BrowserUserAgentMode(val label: String) {
  ANDROID_MOBILE("Android"),
  DESKTOP("Desktop"),
  IPHONE("iPhone"),
  CUSTOM("Custom"),
}

enum class BrowserSearchEngine(val label: String, val queryUrlPrefix: String) {
  DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q="),
  GOOGLE("Google", "https://www.google.com/search?q="),
  BRAVE("Brave", "https://search.brave.com/search?q="),
  BING("Bing", "https://www.bing.com/search?q="),
}

enum class BrowserDarkMode(val label: String) {
  OFF("Off"),
  THEME("Follow Theme"),
  ON("Always On"),
}

enum class BrowserPermissionMode(val label: String) {
  ASK("Always Ask"),
  BLOCK("Block"),
}

enum class BrowserExternalAppMode(val label: String) {
  ASK("Always Ask"),
  ALLOW("Allow"),
  BLOCK("Block"),
}

data class BrowserTabState(
  val id: String = UUID.randomUUID().toString(),
  val url: String = "",
  val title: String = "New Tab",
  val isIncognito: Boolean = false,
  val lastVisitedAt: Long = System.currentTimeMillis(),
) {
  val domain: String
    get() =
      runCatching {
        Uri.parse(url).host?.removePrefix("www.").orEmpty()
      }.getOrDefault("")
}

data class BrowserBookmark(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val url: String,
  val createdAt: Long = System.currentTimeMillis(),
)

data class BrowserHistoryEntry(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val url: String,
  val visitedAt: Long = System.currentTimeMillis(),
)

data class SpeedDialShortcut(
  val id: String = UUID.randomUUID().toString(),
  val title: String,
  val url: String,
)

data class StreamBrowserSettings(
  // General
  val userAgentMode: BrowserUserAgentMode = BrowserUserAgentMode.ANDROID_MOBILE,
  val customUserAgent: String = "",
  val persistentDesktopMode: Boolean = false,
  val searchEngineNormal: BrowserSearchEngine = BrowserSearchEngine.DUCKDUCKGO,
  val searchEngineIncognito: BrowserSearchEngine = BrowserSearchEngine.DUCKDUCKGO,
  val homepageUrl: String = "",
  val simpleHomepage: Boolean = false,
  val blockImages: Boolean = false,
  val javascriptEnabled: Boolean = true,
  val dontSelectUrlOnClick: Boolean = false,
  val showFloatingDownloadButton: Boolean = false,
  // Display
  val darkMode: BrowserDarkMode = BrowserDarkMode.OFF,
  val forceZoom: Boolean = false,
  val fullscreenMode: Boolean = false,
  val useWideViewport: Boolean = true,
  val loadOverviewMode: Boolean = true,
  val textSizePercent: Int = 100,
  val bottomAddressBar: Boolean = false,
  // Media
  val captureMediaEnabled: Boolean = true,
  val landscapeFullscreenVideo: Boolean = true,
  val usePageTitleAsFilename: Boolean = true,
  val openDownloadsOnStart: Boolean = true,
  val customSnifferExtensions: String = "",
  val customSnifferMimeTypes: String = "",
  // Per-site overrides (explicit ON and OFF sets so per-site toggles always beat global settings)
  val desktopModeHosts: Set<String> = emptySet(),
  val desktopModeOffHosts: Set<String> = emptySet(),
  val darkModeHosts: Set<String> = emptySet(),
  val darkModeOffHosts: Set<String> = emptySet(),
  val hiddenSelectorsByHost: Map<String, List<String>> = emptyMap(),
  // Privacy & AdBlock
  val adBlockEnabled: Boolean = true,
  val popupBlockEnabled: Boolean = true,
  val cosmeticBlockEnabled: Boolean = true,
  val blockThirdPartyCookies: Boolean = false,
  val doNotTrack: Boolean = false,
  val saveDataHeader: Boolean = false,
  val preventWebRtcLeak: Boolean = false,
  val removeIdentifyingHeaders: Boolean = false,
  val safeBrowsingEnabled: Boolean = true,
  val saveHistory: Boolean = true,
  val clearCacheOnExit: Boolean = false,
  val clearHistoryOnExit: Boolean = false,
  val clearCookiesOnExit: Boolean = false,
  val clearStorageOnExit: Boolean = false,
  val clearTabsOnExit: Boolean = false,
  // Advanced
  val openNewTabsInBackground: Boolean = false,
  val defaultIncognito: Boolean = false,
  val restoreTabsOnStart: Boolean = true,
  val pauseJsWhenBackgrounded: Boolean = true,
  val swipeAddressBarToSwitchTabs: Boolean = true,
  val forceEnableTextSelection: Boolean = false,
  val skipAdblockInCloudflare: Boolean = true,
  val textEncoding: String = "UTF-8",
  val webViewDebugging: Boolean = false,
  // Website Permissions
  val cameraNormal: BrowserPermissionMode = BrowserPermissionMode.ASK,
  val micNormal: BrowserPermissionMode = BrowserPermissionMode.ASK,
  val locationNormal: BrowserPermissionMode = BrowserPermissionMode.ASK,
  val cameraIncognito: BrowserPermissionMode = BrowserPermissionMode.BLOCK,
  val micIncognito: BrowserPermissionMode = BrowserPermissionMode.BLOCK,
  val locationIncognito: BrowserPermissionMode = BrowserPermissionMode.BLOCK,
  val externalAppsMode: BrowserExternalAppMode = BrowserExternalAppMode.ASK,
) {
  fun isHostDesktop(host: String): Boolean {
    val clean = host.trim().lowercase().removePrefix("www.")
    if (clean.isNotBlank()) {
      if (clean in desktopModeOffHosts) return false
      if (clean in desktopModeHosts) return true
    }
    return persistentDesktopMode || userAgentMode == BrowserUserAgentMode.DESKTOP
  }

  fun isDarkModeForHost(host: String, systemIsDark: Boolean): Boolean {
    val clean = host.trim().lowercase().removePrefix("www.")
    if (clean.isNotBlank()) {
      if (clean in darkModeOffHosts) return false
      if (clean in darkModeHosts) return true
    }
    return isDarkModeActive(systemIsDark)
  }

  fun resolveUserAgent(defaultSystemUa: String, host: String = ""): String =
    when {
      isHostDesktop(host) -> DESKTOP_CHROME_UA
      userAgentMode == BrowserUserAgentMode.IPHONE -> IPHONE_SAFARI_UA
      userAgentMode == BrowserUserAgentMode.CUSTOM -> customUserAgent.trim().ifBlank { defaultSystemUa.ifBlank { ANDROID_MOBILE_UA } }
      else -> defaultSystemUa.ifBlank { ANDROID_MOBILE_UA }
    }

  fun isDarkModeActive(systemIsDark: Boolean): Boolean =
    when (darkMode) {
      BrowserDarkMode.OFF -> false
      BrowserDarkMode.ON -> true
      BrowserDarkMode.THEME -> systemIsDark
    }

  companion object {
    const val ANDROID_MOBILE_UA =
      "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    const val DESKTOP_CHROME_UA =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    const val IPHONE_SAFARI_UA =
      "Mozilla/5.0 (iPhone; CPU iPhone OS 17_6 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.6 Mobile/15E148 Safari/604.1"
  }
}

/**
 * Persistent store for the built-in full-featured Stream Browser (tabs, bookmarks, history,
 * speed dials, and categorized 1DM+-style browser settings).
 *
 * Incognito tabs are strictly in memory: never persisted across restarts and never logged to history.
 */
object StreamBrowserStore {
  private const val PREFS_NAME = "stream_browser_store"
  private const val KEY_TABS = "tabs_json"
  private const val KEY_ACTIVE_TAB_ID = "active_tab_id"
  private const val KEY_BOOKMARKS = "bookmarks_json"
  private const val KEY_HISTORY = "history_json"
  private const val KEY_SPEED_DIALS = "speed_dials_json"
  private const val KEY_SETTINGS = "settings_json"
  private const val KEY_SETTINGS_SCHEMA_VERSION = "settings_schema_version"
  private const val CURRENT_SETTINGS_SCHEMA_VERSION = 2
  private const val MAX_HISTORY = 500
  private const val MAX_TABS = 24

  private val defaultSpeedDials =
    listOf(
      SpeedDialShortcut("sd_ddg", "DuckDuckGo", "https://duckduckgo.com/"),
      SpeedDialShortcut("sd_google", "Google", "https://www.google.com/"),
      SpeedDialShortcut("sd_ig", "Instagram", "https://www.instagram.com/"),
      SpeedDialShortcut("sd_fb", "Facebook", "https://www.facebook.com/"),
      SpeedDialShortcut("sd_pin", "Pinterest", "https://www.pinterest.com/"),
      SpeedDialShortcut("sd_reddit", "Reddit", "https://www.reddit.com/"),
      SpeedDialShortcut("sd_x", "X", "https://x.com/"),
      SpeedDialShortcut("sd_wiki", "Wikipedia", "https://www.wikipedia.org/"),
    )

  @Volatile
  private var prefs: SharedPreferences? = null

  @Volatile
  private var initialized = false

  private val _tabs = MutableStateFlow<List<BrowserTabState>>(emptyList())
  val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

  private val _activeTabId = MutableStateFlow("")
  val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

  private val _bookmarks = MutableStateFlow<List<BrowserBookmark>>(emptyList())
  val bookmarks: StateFlow<List<BrowserBookmark>> = _bookmarks.asStateFlow()

  private val _history = MutableStateFlow<List<BrowserHistoryEntry>>(emptyList())
  val history: StateFlow<List<BrowserHistoryEntry>> = _history.asStateFlow()

  private val _speedDials = MutableStateFlow(defaultSpeedDials)
  val speedDials: StateFlow<List<SpeedDialShortcut>> = _speedDials.asStateFlow()

  private val _settings = MutableStateFlow(StreamBrowserSettings())
  val settings: StateFlow<StreamBrowserSettings> = _settings.asStateFlow()

  fun ensureInitialized(context: Context) {
    if (initialized) return
    synchronized(this) {
      if (initialized) return
      val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs = sp

      val rawSettings = sp.getString(KEY_SETTINGS, null)
      val savedSchema = sp.getInt(KEY_SETTINGS_SCHEMA_VERSION, 1)
      val decodedSettings = decodeSettings(rawSettings)
      val loadedSettings =
        if (!rawSettings.isNullOrBlank() && savedSchema < CURRENT_SETTINGS_SCHEMA_VERSION) {
          // One-time migration away from intrusive v1 defaults that could break normal WebView pages.
          val migrated =
            decodedSettings.copy(
              darkMode = BrowserDarkMode.OFF,
              forceZoom = false,
              forceEnableTextSelection = false,
              doNotTrack = false,
              removeIdentifyingHeaders = false,
            )
          persistSettings(migrated)
          sp.edit().putInt(KEY_SETTINGS_SCHEMA_VERSION, CURRENT_SETTINGS_SCHEMA_VERSION).apply()
          migrated
        } else {
          if (savedSchema < CURRENT_SETTINGS_SCHEMA_VERSION) {
            sp.edit().putInt(KEY_SETTINGS_SCHEMA_VERSION, CURRENT_SETTINGS_SCHEMA_VERSION).apply()
          }
          decodedSettings
        }
      _settings.value = loadedSettings

      val loadedTabs =
        if (loadedSettings.restoreTabsOnStart && !loadedSettings.clearTabsOnExit) {
          decodeTabs(sp.getString(KEY_TABS, null))
        } else {
          emptyList()
        }.ifEmpty {
          listOf(
            BrowserTabState(
              id = "tab_home",
              url = loadedSettings.homepageUrl,
              title = if (loadedSettings.defaultIncognito) "Incognito Tab" else "New Tab",
              isIncognito = loadedSettings.defaultIncognito,
            ),
          )
        }
      val savedActive = sp.getString(KEY_ACTIVE_TAB_ID, null).orEmpty()
      val activeId = loadedTabs.firstOrNull { it.id == savedActive }?.id ?: loadedTabs.first().id

      _tabs.value = loadedTabs
      _activeTabId.value = activeId
      _bookmarks.value = decodeBookmarks(sp.getString(KEY_BOOKMARKS, null))
      _history.value = decodeHistory(sp.getString(KEY_HISTORY, null))
      val loadedDials = sp.getString(KEY_SPEED_DIALS, null)
      _speedDials.value = if (loadedDials != null) decodeSpeedDials(loadedDials) else defaultSpeedDials
      initialized = true
    }
  }

  fun createTab(
    url: String = "",
    title: String = "",
    incognito: Boolean = _settings.value.defaultIncognito,
    switchTo: Boolean = !_settings.value.openNewTabsInBackground,
  ): BrowserTabState {
    val cleanUrl = url.trim().ifBlank { _settings.value.homepageUrl.trim() }
    val tab =
      BrowserTabState(
        id = UUID.randomUUID().toString(),
        url = cleanUrl,
        title = title.ifBlank { if (incognito) "Incognito Tab" else if (cleanUrl.isBlank()) "New Tab" else cleanUrl },
        isIncognito = incognito,
        lastVisitedAt = System.currentTimeMillis(),
      )
    _tabs.update { current ->
      val next = if (current.size >= MAX_TABS) current.drop(1) + tab else current + tab
      persistTabs(next, if (switchTo) tab.id else _activeTabId.value)
      next
    }
    if (switchTo) {
      _activeTabId.value = tab.id
    }
    return tab
  }

  fun cloneTab(id: String): BrowserTabState? {
    val src = _tabs.value.firstOrNull { it.id == id } ?: return null
    return createTab(url = src.url, title = src.title, incognito = src.isIncognito, switchTo = true)
  }

  fun selectTab(id: String) {
    if (_tabs.value.any { it.id == id }) {
      _activeTabId.value = id
      persistTabs(_tabs.value, id)
    }
  }

  fun cycleTab(delta: Int) {
    val current = _tabs.value
    if (current.size <= 1) return
    val idx = current.indexOfFirst { it.id == _activeTabId.value }.coerceAtLeast(0)
    val nextIdx = (idx + delta + current.size) % current.size
    selectTab(current[nextIdx].id)
  }

  fun updateTab(
    id: String,
    url: String? = null,
    title: String? = null,
  ) {
    var changed = false
    _tabs.update { current ->
      val updated =
        current.map { tab ->
          if (tab.id != id) {
            tab
          } else {
            val nextUrl = url ?: tab.url
            val nextTitle = title?.takeIf { it.isNotBlank() } ?: tab.title
            if (nextUrl != tab.url || nextTitle != tab.title) {
              changed = true
              tab.copy(url = nextUrl, title = nextTitle, lastVisitedAt = System.currentTimeMillis())
            } else {
              tab
            }
          }
        }
      if (changed) persistTabs(updated, _activeTabId.value)
      updated
    }
  }

  fun closeTab(id: String): String? {
    val current = _tabs.value
    val idx = current.indexOfFirst { it.id == id }
    if (idx < 0) return null
    val remaining = current.toMutableList().apply { removeAt(idx) }
    val finalTabs =
      remaining.ifEmpty {
        listOf(
          BrowserTabState(
            id = UUID.randomUUID().toString(),
            url = _settings.value.homepageUrl,
            title = if (_settings.value.defaultIncognito) "Incognito Tab" else "New Tab",
            isIncognito = _settings.value.defaultIncognito,
          ),
        )
      }
    val nextActive =
      if (_activeTabId.value == id) {
        finalTabs[(idx - 1).coerceIn(0, finalTabs.lastIndex)].id
      } else {
        _activeTabId.value
      }
    _tabs.value = finalTabs
    _activeTabId.value = nextActive
    persistTabs(finalTabs, nextActive)
    return id
  }

  fun closeAllTabs(incognitoOnly: Boolean = false): List<String> {
    val current = _tabs.value
    val toClose = if (incognitoOnly) current.filter { it.isIncognito } else current
    val kept =
      if (incognitoOnly) {
        current.filterNot { it.isIncognito }.ifEmpty {
          listOf(BrowserTabState(id = UUID.randomUUID().toString(), url = _settings.value.homepageUrl, title = "New Tab"))
        }
      } else {
        listOf(BrowserTabState(id = UUID.randomUUID().toString(), url = _settings.value.homepageUrl, title = "New Tab"))
      }
    val nextActive =
      if (kept.any { it.id == _activeTabId.value }) _activeTabId.value else kept.first().id
    _tabs.value = kept
    _activeTabId.value = nextActive
    persistTabs(kept, nextActive)
    return toClose.map { it.id }
  }

  fun isBookmarked(url: String): Boolean {
    val key = normalizeUrlKey(url)
    if (key.isBlank()) return false
    return _bookmarks.value.any { normalizeUrlKey(it.url) == key }
  }

  fun toggleBookmark(title: String, url: String): Boolean {
    val cleanUrl = url.trim()
    if (!cleanUrl.startsWith("http", ignoreCase = true)) return false
    val key = normalizeUrlKey(cleanUrl)
    val existing = _bookmarks.value.firstOrNull { normalizeUrlKey(it.url) == key }
    return if (existing != null) {
      removeBookmark(existing.id)
      false
    } else {
      addBookmark(title.ifBlank { cleanUrl }, cleanUrl)
      true
    }
  }

  fun bookmarkAllTabs(): Int {
    var added = 0
    _tabs.value.filter { !it.isIncognito && it.url.startsWith("http", true) }.forEach { tab ->
      if (!isBookmarked(tab.url)) {
        addBookmark(tab.title.ifBlank { tab.url }, tab.url)
        added++
      }
    }
    return added
  }

  fun addBookmark(title: String, url: String) {
    val cleanUrl = normalizeInputUrl(url, isIncognito = false) ?: return
    val cleanTitle = title.trim().ifBlank { cleanUrl }
    val key = normalizeUrlKey(cleanUrl)
    _bookmarks.update { current ->
      val filtered = current.filterNot { normalizeUrlKey(it.url) == key }
      val next = listOf(BrowserBookmark(title = cleanTitle, url = cleanUrl)) + filtered
      persistBookmarks(next)
      next
    }
  }

  fun updateBookmark(id: String, title: String, url: String) {
    val cleanUrl = normalizeInputUrl(url, isIncognito = false) ?: return
    val cleanTitle = title.trim().ifBlank { cleanUrl }
    _bookmarks.update { current ->
      val next = current.map { if (it.id == id) it.copy(title = cleanTitle, url = cleanUrl) else it }
      persistBookmarks(next)
      next
    }
  }

  fun removeBookmark(id: String) {
    _bookmarks.update { current ->
      val next = current.filterNot { it.id == id }
      persistBookmarks(next)
      next
    }
  }

  fun recordHistory(title: String, url: String, isIncognito: Boolean) {
    if (isIncognito || !_settings.value.saveHistory) return
    val cleanUrl = url.trim()
    if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
    val cleanTitle = title.trim().ifBlank { cleanUrl }
    _history.update { current ->
      val head = current.firstOrNull()
      val next =
        if (head != null && head.url == cleanUrl) {
          listOf(head.copy(title = cleanTitle, visitedAt = System.currentTimeMillis())) + current.drop(1)
        } else {
          (listOf(BrowserHistoryEntry(title = cleanTitle, url = cleanUrl)) + current).take(MAX_HISTORY)
        }
      persistHistory(next)
      next
    }
  }

  fun removeHistory(id: String) {
    _history.update { current ->
      val next = current.filterNot { it.id == id }
      persistHistory(next)
      next
    }
  }

  fun clearHistory() {
    _history.value = emptyList()
    persistHistory(emptyList())
  }

  fun clearAllTabs() {
    val fresh =
      BrowserTabState(
        id = UUID.randomUUID().toString(),
        url = _settings.value.homepageUrl,
        title = if (_settings.value.defaultIncognito) "Incognito Tab" else "New Tab",
        isIncognito = _settings.value.defaultIncognito,
      )
    val next = listOf(fresh)
    _tabs.value = next
    _activeTabId.value = fresh.id
    persistTabs(next, fresh.id)
  }

  fun addSpeedDial(title: String, url: String) {
    val cleanUrl = normalizeInputUrl(url, isIncognito = false) ?: return
    val cleanTitle = title.trim().ifBlank {
      runCatching { Uri.parse(cleanUrl).host?.removePrefix("www.") }.getOrNull().orEmpty().ifBlank { cleanUrl }
    }
    _speedDials.update { current ->
      val next = current + SpeedDialShortcut(title = cleanTitle, url = cleanUrl)
      persistSpeedDials(next)
      next
    }
  }

  fun updateSpeedDial(id: String, title: String, url: String) {
    val cleanUrl = normalizeInputUrl(url, isIncognito = false) ?: return
    val cleanTitle = title.trim().ifBlank { cleanUrl }
    _speedDials.update { current ->
      val next = current.map { if (it.id == id) it.copy(title = cleanTitle, url = cleanUrl) else it }
      persistSpeedDials(next)
      next
    }
  }

  fun removeSpeedDial(id: String) {
    _speedDials.update { current ->
      val next = current.filterNot { it.id == id }
      persistSpeedDials(next)
      next
    }
  }

  fun resetSpeedDials() {
    _speedDials.value = defaultSpeedDials
    persistSpeedDials(defaultSpeedDials)
  }

  fun updateSettings(transform: (StreamBrowserSettings) -> StreamBrowserSettings) {
    _settings.update { current ->
      val next = transform(current)
      persistSettings(next)
      next
    }
  }

  fun normalizeInputUrl(raw: String, isIncognito: Boolean = false): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val engine = if (isIncognito) _settings.value.searchEngineIncognito else _settings.value.searchEngineNormal
    return when {
      trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
      trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
      else -> "${engine.queryUrlPrefix}${Uri.encode(trimmed)}"
    }
  }

  fun normalizeHost(rawHostOrUrl: String): String =
    runCatching {
      val trimmed = rawHostOrUrl.trim()
      val host = if (trimmed.contains("://")) Uri.parse(trimmed).host.orEmpty() else trimmed
      host.lowercase().removePrefix("www.")
    }.getOrDefault("")

  fun toggleDesktopHost(rawHostOrUrl: String): Boolean {
    val host = normalizeHost(rawHostOrUrl)
    if (host.isBlank()) return false
    var nowOn = false
    updateSettings { cur ->
      val currentlyOn = cur.isHostDesktop(host)
      nowOn = !currentlyOn
      val nextOn = cur.desktopModeHosts.toMutableSet()
      val nextOff = cur.desktopModeOffHosts.toMutableSet()
      if (nowOn) {
        nextOff.remove(host)
        nextOn.add(host)
      } else {
        nextOn.remove(host)
        nextOff.add(host)
      }
      cur.copy(desktopModeHosts = nextOn, desktopModeOffHosts = nextOff)
    }
    return nowOn
  }

  fun toggleDarkHost(rawHostOrUrl: String, systemIsDark: Boolean): Boolean {
    val host = normalizeHost(rawHostOrUrl)
    if (host.isBlank()) return false
    var nowOn = false
    updateSettings { cur ->
      val currentlyOn = cur.isDarkModeForHost(host, systemIsDark)
      nowOn = !currentlyOn
      val nextOn = cur.darkModeHosts.toMutableSet()
      val nextOff = cur.darkModeOffHosts.toMutableSet()
      if (nowOn) {
        nextOff.remove(host)
        nextOn.add(host)
      } else {
        nextOn.remove(host)
        nextOff.add(host)
      }
      cur.copy(darkModeHosts = nextOn, darkModeOffHosts = nextOff)
    }
    return nowOn
  }

  fun addHiddenSelector(rawHostOrUrl: String, selector: String) {
    val host = normalizeHost(rawHostOrUrl)
    val cleanSel = selector.trim()
    if (host.isBlank() || cleanSel.isBlank() || cleanSel.length > 200) return
    updateSettings { cur ->
      val existing = cur.hiddenSelectorsByHost[host].orEmpty()
      if (cleanSel in existing) return@updateSettings cur
      val nextMap = cur.hiddenSelectorsByHost.toMutableMap()
      nextMap[host] = (existing + cleanSel).takeLast(50)
      cur.copy(hiddenSelectorsByHost = nextMap)
    }
  }

  fun clearHiddenSelectors(rawHostOrUrl: String) {
    val host = normalizeHost(rawHostOrUrl)
    if (host.isBlank()) return
    updateSettings { cur ->
      if (host !in cur.hiddenSelectorsByHost) return@updateSettings cur
      val nextMap = cur.hiddenSelectorsByHost.toMutableMap()
      nextMap.remove(host)
      cur.copy(hiddenSelectorsByHost = nextMap)
    }
  }

  fun hiddenSelectorsFor(rawHostOrUrl: String): List<String> {
    val host = normalizeHost(rawHostOrUrl)
    if (host.isBlank()) return emptyList()
    return _settings.value.hiddenSelectorsByHost[host].orEmpty()
  }

  private fun normalizeUrlKey(url: String): String = url.trim().trimEnd('/').lowercase()

  private fun persistTabs(tabs: List<BrowserTabState>, activeId: String) {
    val sp = prefs ?: return
    val normalTabs = tabs.filterNot { it.isIncognito }
    val arr = JSONArray()
    normalTabs.forEach { tab ->
      arr.put(
        JSONObject()
          .put("id", tab.id)
          .put("url", tab.url)
          .put("title", tab.title)
          .put("lastVisitedAt", tab.lastVisitedAt),
      )
    }
    val persistedActive = normalTabs.firstOrNull { it.id == activeId }?.id ?: normalTabs.firstOrNull()?.id.orEmpty()
    sp.edit()
      .putString(KEY_TABS, arr.toString())
      .putString(KEY_ACTIVE_TAB_ID, persistedActive)
      .apply()
  }

  private fun persistBookmarks(items: List<BrowserBookmark>) {
    val sp = prefs ?: return
    val arr = JSONArray()
    items.forEach { b ->
      arr.put(JSONObject().put("id", b.id).put("title", b.title).put("url", b.url).put("createdAt", b.createdAt))
    }
    sp.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
  }

  private fun persistHistory(items: List<BrowserHistoryEntry>) {
    val sp = prefs ?: return
    val arr = JSONArray()
    items.forEach { h ->
      arr.put(JSONObject().put("id", h.id).put("title", h.title).put("url", h.url).put("visitedAt", h.visitedAt))
    }
    sp.edit().putString(KEY_HISTORY, arr.toString()).apply()
  }

  private fun persistSpeedDials(items: List<SpeedDialShortcut>) {
    val sp = prefs ?: return
    val arr = JSONArray()
    items.forEach { s -> arr.put(JSONObject().put("id", s.id).put("title", s.title).put("url", s.url)) }
    sp.edit().putString(KEY_SPEED_DIALS, arr.toString()).apply()
  }

  private fun persistSettings(s: StreamBrowserSettings) {
    val sp = prefs ?: return
    val obj =
      JSONObject()
        .put("userAgentMode", s.userAgentMode.name)
        .put("customUserAgent", s.customUserAgent)
        .put("persistentDesktopMode", s.persistentDesktopMode)
        .put("searchEngineNormal", s.searchEngineNormal.name)
        .put("searchEngineIncognito", s.searchEngineIncognito.name)
        .put("homepageUrl", s.homepageUrl)
        .put("simpleHomepage", s.simpleHomepage)
        .put("blockImages", s.blockImages)
        .put("javascriptEnabled", s.javascriptEnabled)
        .put("dontSelectUrlOnClick", s.dontSelectUrlOnClick)
        .put("showFloatingDownloadButton", s.showFloatingDownloadButton)
        .put("darkMode", s.darkMode.name)
        .put("forceZoom", s.forceZoom)
        .put("fullscreenMode", s.fullscreenMode)
        .put("useWideViewport", s.useWideViewport)
        .put("loadOverviewMode", s.loadOverviewMode)
        .put("textSizePercent", s.textSizePercent)
        .put("bottomAddressBar", s.bottomAddressBar)
        .put("captureMediaEnabled", s.captureMediaEnabled)
        .put("landscapeFullscreenVideo", s.landscapeFullscreenVideo)
        .put("usePageTitleAsFilename", s.usePageTitleAsFilename)
        .put("openDownloadsOnStart", s.openDownloadsOnStart)
        .put("customSnifferExtensions", s.customSnifferExtensions)
        .put("customSnifferMimeTypes", s.customSnifferMimeTypes)
        .put("desktopModeHosts", JSONArray(s.desktopModeHosts.sorted()))
        .put("desktopModeOffHosts", JSONArray(s.desktopModeOffHosts.sorted()))
        .put("darkModeHosts", JSONArray(s.darkModeHosts.sorted()))
        .put("darkModeOffHosts", JSONArray(s.darkModeOffHosts.sorted()))
        .put(
          "hiddenSelectorsByHost",
          JSONObject().apply {
            s.hiddenSelectorsByHost.forEach { (host, sels) ->
              put(host, JSONArray(sels))
            }
          },
        )
        .put("adBlockEnabled", s.adBlockEnabled)
        .put("popupBlockEnabled", s.popupBlockEnabled)
        .put("cosmeticBlockEnabled", s.cosmeticBlockEnabled)
        .put("blockThirdPartyCookies", s.blockThirdPartyCookies)
        .put("doNotTrack", s.doNotTrack)
        .put("saveDataHeader", s.saveDataHeader)
        .put("preventWebRtcLeak", s.preventWebRtcLeak)
        .put("removeIdentifyingHeaders", s.removeIdentifyingHeaders)
        .put("safeBrowsingEnabled", s.safeBrowsingEnabled)
        .put("saveHistory", s.saveHistory)
        .put("clearCacheOnExit", s.clearCacheOnExit)
        .put("clearHistoryOnExit", s.clearHistoryOnExit)
        .put("clearCookiesOnExit", s.clearCookiesOnExit)
        .put("clearStorageOnExit", s.clearStorageOnExit)
        .put("clearTabsOnExit", s.clearTabsOnExit)
        .put("openNewTabsInBackground", s.openNewTabsInBackground)
        .put("defaultIncognito", s.defaultIncognito)
        .put("restoreTabsOnStart", s.restoreTabsOnStart)
        .put("pauseJsWhenBackgrounded", s.pauseJsWhenBackgrounded)
        .put("swipeAddressBarToSwitchTabs", s.swipeAddressBarToSwitchTabs)
        .put("forceEnableTextSelection", s.forceEnableTextSelection)
        .put("skipAdblockInCloudflare", s.skipAdblockInCloudflare)
        .put("textEncoding", s.textEncoding)
        .put("webViewDebugging", s.webViewDebugging)
        .put("cameraNormal", s.cameraNormal.name)
        .put("micNormal", s.micNormal.name)
        .put("locationNormal", s.locationNormal.name)
        .put("cameraIncognito", s.cameraIncognito.name)
        .put("micIncognito", s.micIncognito.name)
        .put("locationIncognito", s.locationIncognito.name)
        .put("externalAppsMode", s.externalAppsMode.name)
    sp.edit().putString(KEY_SETTINGS, obj.toString()).apply()
  }

  private fun decodeTabs(raw: String?): List<BrowserTabState> =
    runCatching {
      if (raw.isNullOrBlank()) return emptyList()
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val id = o.optString("id").ifBlank { continue }
          add(
            BrowserTabState(
              id = id,
              url = o.optString("url"),
              title = o.optString("title").ifBlank { "New Tab" },
              isIncognito = false,
              lastVisitedAt = o.optLong("lastVisitedAt", System.currentTimeMillis()),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())

  private fun decodeBookmarks(raw: String?): List<BrowserBookmark> =
    runCatching {
      if (raw.isNullOrBlank()) return emptyList()
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val url = o.optString("url").ifBlank { continue }
          add(
            BrowserBookmark(
              id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
              title = o.optString("title").ifBlank { url },
              url = url,
              createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())

  private fun decodeHistory(raw: String?): List<BrowserHistoryEntry> =
    runCatching {
      if (raw.isNullOrBlank()) return emptyList()
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val url = o.optString("url").ifBlank { continue }
          add(
            BrowserHistoryEntry(
              id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
              title = o.optString("title").ifBlank { url },
              url = url,
              visitedAt = o.optLong("visitedAt", System.currentTimeMillis()),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())

  private fun decodeSpeedDials(raw: String): List<SpeedDialShortcut> =
    runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val url = o.optString("url").ifBlank { continue }
          add(SpeedDialShortcut(o.optString("id").ifBlank { UUID.randomUUID().toString() }, o.optString("title").ifBlank { url }, url))
        }
      }
    }.getOrDefault(defaultSpeedDials)

  private inline fun <reified T : Enum<T>> JSONObject.optEnum(key: String, default: T): T =
    runCatching { enumValueOf<T>(optString(key)) }.getOrDefault(default)

  private fun decodeSettings(raw: String?): StreamBrowserSettings =
    runCatching {
      if (raw.isNullOrBlank()) return StreamBrowserSettings()
      val o = JSONObject(raw)
      val legacyDark = if (o.has("darkModeWeb")) {
        if (o.optBoolean("darkModeWeb", false)) BrowserDarkMode.ON else BrowserDarkMode.OFF
      } else {
        BrowserDarkMode.OFF
      }
      StreamBrowserSettings(
        userAgentMode = o.optEnum("userAgentMode", BrowserUserAgentMode.ANDROID_MOBILE),
        customUserAgent = o.optString("customUserAgent"),
        persistentDesktopMode = o.optBoolean("persistentDesktopMode", false),
        searchEngineNormal = o.optEnum("searchEngineNormal", BrowserSearchEngine.DUCKDUCKGO),
        searchEngineIncognito = o.optEnum("searchEngineIncognito", BrowserSearchEngine.DUCKDUCKGO),
        homepageUrl = o.optString("homepageUrl"),
        simpleHomepage = o.optBoolean("simpleHomepage", false),
        blockImages = o.optBoolean("blockImages", false),
        javascriptEnabled = o.optBoolean("javascriptEnabled", true),
        dontSelectUrlOnClick = o.optBoolean("dontSelectUrlOnClick", false),
        showFloatingDownloadButton = o.optBoolean("showFloatingDownloadButton", false),
        darkMode = if (o.has("darkMode")) o.optEnum("darkMode", BrowserDarkMode.OFF) else legacyDark,
        forceZoom = o.optBoolean("forceZoom", false),
        fullscreenMode = o.optBoolean("fullscreenMode", false),
        useWideViewport = o.optBoolean("useWideViewport", true),
        loadOverviewMode = o.optBoolean("loadOverviewMode", true),
        textSizePercent = o.optInt("textSizePercent", 100).coerceIn(75, 150),
        bottomAddressBar = o.optBoolean("bottomAddressBar", false),
        captureMediaEnabled = o.optBoolean("captureMediaEnabled", true),
        landscapeFullscreenVideo = o.optBoolean("landscapeFullscreenVideo", true),
        usePageTitleAsFilename = o.optBoolean("usePageTitleAsFilename", true),
        openDownloadsOnStart = o.optBoolean("openDownloadsOnStart", true),
        customSnifferExtensions = o.optString("customSnifferExtensions"),
        customSnifferMimeTypes = o.optString("customSnifferMimeTypes"),
        desktopModeHosts =
          o.optJSONArray("desktopModeHosts")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().lowercase().removePrefix("www.").takeIf { h -> h.isNotBlank() } }.toSet()
          } ?: emptySet(),
        desktopModeOffHosts =
          o.optJSONArray("desktopModeOffHosts")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().lowercase().removePrefix("www.").takeIf { h -> h.isNotBlank() } }.toSet()
          } ?: emptySet(),
        darkModeHosts =
          o.optJSONArray("darkModeHosts")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().lowercase().removePrefix("www.").takeIf { h -> h.isNotBlank() } }.toSet()
          } ?: emptySet(),
        darkModeOffHosts =
          o.optJSONArray("darkModeOffHosts")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().lowercase().removePrefix("www.").takeIf { h -> h.isNotBlank() } }.toSet()
          } ?: emptySet(),
        hiddenSelectorsByHost =
          o.optJSONObject("hiddenSelectorsByHost")?.let { mapObj ->
            buildMap {
              val keys = mapObj.keys()
              while (keys.hasNext()) {
                val host = keys.next()
                val arr = mapObj.optJSONArray(host) ?: continue
                val sels = (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
                if (sels.isNotEmpty()) put(host, sels)
              }
            }
          } ?: emptyMap(),
        adBlockEnabled = o.optBoolean("adBlockEnabled", true),
        popupBlockEnabled = o.optBoolean("popupBlockEnabled", true),
        cosmeticBlockEnabled = o.optBoolean("cosmeticBlockEnabled", true),
        blockThirdPartyCookies = o.optBoolean("blockThirdPartyCookies", false),
        doNotTrack = o.optBoolean("doNotTrack", false),
        saveDataHeader = o.optBoolean("saveDataHeader", false),
        preventWebRtcLeak = o.optBoolean("preventWebRtcLeak", false),
        removeIdentifyingHeaders = o.optBoolean("removeIdentifyingHeaders", false),
        safeBrowsingEnabled = o.optBoolean("safeBrowsingEnabled", true),
        saveHistory = o.optBoolean("saveHistory", true),
        clearCacheOnExit = o.optBoolean("clearCacheOnExit", false),
        clearHistoryOnExit = o.optBoolean("clearHistoryOnExit", false),
        clearCookiesOnExit = o.optBoolean("clearCookiesOnExit", false),
        clearStorageOnExit = o.optBoolean("clearStorageOnExit", false),
        clearTabsOnExit = o.optBoolean("clearTabsOnExit", false),
        openNewTabsInBackground = o.optBoolean("openNewTabsInBackground", false),
        defaultIncognito = o.optBoolean("defaultIncognito", false),
        restoreTabsOnStart = o.optBoolean("restoreTabsOnStart", true),
        pauseJsWhenBackgrounded = o.optBoolean("pauseJsWhenBackgrounded", true),
        swipeAddressBarToSwitchTabs = o.optBoolean("swipeAddressBarToSwitchTabs", true),
        forceEnableTextSelection = o.optBoolean("forceEnableTextSelection", false),
        skipAdblockInCloudflare = o.optBoolean("skipAdblockInCloudflare", true),
        textEncoding = o.optString("textEncoding", "UTF-8").ifBlank { "UTF-8" },
        webViewDebugging = o.optBoolean("webViewDebugging", false),
        cameraNormal = o.optEnum("cameraNormal", BrowserPermissionMode.ASK),
        micNormal = o.optEnum("micNormal", BrowserPermissionMode.ASK),
        locationNormal = o.optEnum("locationNormal", BrowserPermissionMode.ASK),
        cameraIncognito = o.optEnum("cameraIncognito", BrowserPermissionMode.BLOCK),
        micIncognito = o.optEnum("micIncognito", BrowserPermissionMode.BLOCK),
        locationIncognito = o.optEnum("locationIncognito", BrowserPermissionMode.BLOCK),
        externalAppsMode = o.optEnum("externalAppsMode", BrowserExternalAppMode.ASK),
      )
    }.getOrDefault(StreamBrowserSettings())
}
