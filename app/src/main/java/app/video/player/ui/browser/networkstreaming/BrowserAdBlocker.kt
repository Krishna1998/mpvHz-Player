/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Lightweight, zero-bloat ad, tracker, betting-banner, and popup blocker for the built-in browser.
 *
 * Uses O(1) host-suffix lookups on a compact universal built-in list, optional user custom
 * domains/keywords, optional cached remote hosts/ABP filter list (`||domain^` or `0.0.0.0 domain`),
 * and per-site allowlisting without ever touching legitimate video streams on the active site.
 */
object BrowserAdBlocker {
  private const val REMOTE_CACHE_FILE = "browser_adblock_remote_hosts.txt"
  private const val MAX_REMOTE_DOMAINS = 40_000

  private val builtInBlockedDomains: Set<String> =
    hashSetOf(
      // Major ad & tracker networks
      "doubleclick.net",
      "googlesyndication.com",
      "googleadservices.com",
      "googletagservices.com",
      "adservice.google.com",
      "adservice.google.co.in",
      "pagead2.googlesyndication.com",
      "tpc.googlesyndication.com",
      "taboola.com",
      "outbrain.com",
      "mgid.com",
      "criteo.com",
      "criteo.net",
      "pubmatic.com",
      "openx.net",
      "rubiconproject.com",
      "adnxs.com",
      "amazon-adsystem.com",
      "moatads.com",
      "scorecardresearch.com",
      "quantserve.com",
      "advertising.com",
      "adform.net",
      "casalemedia.com",
      "smartadserver.com",
      "yieldmo.com",
      "sharethrough.com",
      "bidswitch.net",
      "adsrvr.org",
      "mathtag.com",
      "media.net",
      "revcontent.com",
      "zergnet.com",
      "zemanta.com",
      "teads.tv",
      "adroll.com",
      "adsymptotic.com",
      "clicktale.net",
      "hotjar.com",
      "fullstory.com",
      "clarity.ms",
      "analytics.tiktok.com",
      "ads.tiktok.com",
      "ads.twitter.com",
      "ads-api.twitter.com",
      "an.facebook.com",
      "pixel.facebook.com",
      "app-measurement.com",
      "onesignal.com",
      "pushwoosh.com",
      "izooto.com",
      // Popups, popunders, push-spam & streaming ad networks
      "popads.net",
      "popcash.net",
      "propellerads.com",
      "propu.sh",
      "monetag.com",
      "adsterra.com",
      "highperformanceformat.com",
      "highcpmrevenuegate.com",
      "effectivegatecpm.com",
      "profitablegatecpm.com",
      "profitableratecpm.com",
      "topcreativeformat.com",
      "alwingulla.com",
      "hilltopads.com",
      "hilltopads.net",
      "clickadu.com",
      "onclickalgo.com",
      "onclickmax.com",
      "onclickperformance.com",
      "acscdn.com",
      "acint.net",
      "adcash.com",
      "exoclick.com",
      "exosrv.com",
      "exdynsrv.com",
      "realsrv.com",
      "syndication.realsrv.com",
      "magsrv.com",
      "pemsrv.com",
      "twinrdsrv.com",
      "tsyndicate.com",
      "tsyndicate.net",
      "adspyglass.com",
      "trafficjunky.com",
      "trafficjunky.net",
      "juicyads.com",
      "plugrush.com",
      "ero-advertising.com",
      "adnium.com",
      "a-ads.com",
      "bitmedia.io",
      "coinzilla.com",
      "mellowads.com",
      "yadro.ru",
      "adskeeper.com",
      "adskeeper.co.uk",
      "adtng.com",
      "tapnative.com",
      "pushground.com",
      "evadav.com",
      "richads.com",
      "galaksion.com",
      "vlitag.com",
      "kadam.net",
      "bidvertiser.com",
      "infolinks.com",
      "cpmstar.com",
      "yllix.com",
      "shorte.st",
      "adf.ly",
      "ouo.io",
      "linkvertise.com",
      "bc.vc",
      "sh.st",
      "shrinkme.io",
      "admaven.com",
      "dolohen.com",
      "o333o.com",
      "boudja.com",
      "wpush.org",
      "pushengage.com",
      "notifyai.io",
      "stripchat.com",
      "bongacams.com",
      "chaturbate.com",
      "livejasmin.com",
      "cam4.com",
      "camsoda.com",
      "flirt4free.com",
      "myfreecams.com",
      "jerkmate.com",
      // Betting / gambling / casino redirect & banner domains
      "1xbet.com",
      "1xbet.in",
      "1x-bet.com",
      "1xbets.com",
      "melbet.com",
      "melbet.in",
      "mostbet.com",
      "mostbet.in",
      "parimatch.com",
      "parimatch.in",
      "betwinner.com",
      "betway.com",
      "betway.in",
      "bet365.com",
      "stake.com",
      "stake.bet",
      "dafabet.com",
      "linebet.com",
      "megapari.com",
      "bc.game",
      "4rabet.com",
      "pin-up.bet",
      "pin-up.world",
      "22bet.com",
      "22bet.in",
      "baji.live",
      "bj88.com",
      "fairplay.club",
      "fairplay24.in",
      "lotus365.com",
      "skyexchange.com",
      "rajabets.com",
      "fun88.com",
      "10cric.com",
      "betbarter.com",
      "bluechip.io",
      "indibet.com",
      "cricbaba.com",
      "daman.games",
      "tiranga.games",
    )

  private val builtInAdKeywords =
    listOf(
      "popunder",
      "pop-under",
      "adserver",
      "adservice",
      "adsense",
      "adsbygoogle",
      "doubleclick",
      "exoclick",
      "trafficjunky",
      "juicyads",
      "adsterra",
      "propellerads",
      "1xbet",
      "melbet",
      "mostbet",
      "parimatch",
      "betwinner",
      "betway",
      "bet365",
      "dafabet",
      "linebet",
      "megapari",
      "4rabet",
      "fairplay24",
      "lotus365",
      "/pagead/",
      "/vast.xml",
      "/vmap.xml",
      "preroll_ad",
    )

  private val remoteDomainsRef = AtomicReference<Set<String>>(emptySet())
  private val customDomainsRef = AtomicReference<Set<String>>(emptySet())
  private val customKeywordsRef = AtomicReference<List<String>>(emptyList())
  private val allowlistRef = AtomicReference<Set<String>>(emptySet())

  @Volatile private var remoteLoaded = false

  fun builtInRuleCount(): Int = builtInBlockedDomains.size + builtInAdKeywords.size

  fun remoteRuleCount(): Int = remoteDomainsRef.get().size

  fun customRuleCount(): Int = customDomainsRef.get().size + customKeywordsRef.get().size

  fun updateUserRules(
    customBlocklistRaw: String,
    allowlistRaw: String,
  ) {
    val domains = HashSet<String>()
    val keywords = ArrayList<String>()
    customBlocklistRaw
      .split('\n', ',', ';')
      .map { it.trim().lowercase() }
      .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("!") }
      .forEach { raw ->
        val cleaned =
          raw
            .removePrefix("||")
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .substringBefore('^')
            .substringBefore('$')
            .substringBefore('/')
            .trim()
        if (cleaned.isBlank()) return@forEach
        if (cleaned.contains('.') && !cleaned.contains(' ') && !cleaned.contains('*')) {
          domains += cleaned
        } else if (raw.length >= 3) {
          keywords += raw.removePrefix("*").removeSuffix("*")
        }
      }
    customDomainsRef.set(domains)
    customKeywordsRef.set(keywords.distinct())

    val allowed =
      allowlistRaw
        .split('\n', ',', ';')
        .map {
          it.trim().lowercase()
            .removePrefix("http://")
            .removePrefix("https://")
            .removePrefix("www.")
            .substringBefore('/')
        }
        .filter { it.isNotBlank() }
        .toHashSet()
    allowlistRef.set(allowed)
  }

  fun ensureRemoteCacheLoaded(context: Context) {
    if (remoteLoaded) return
    remoteLoaded = true
    runCatching {
      val file = File(context.filesDir, REMOTE_CACHE_FILE)
      if (!file.isFile) return
      val parsed = parseFilterText(file.readText(Charsets.UTF_8))
      remoteDomainsRef.set(parsed)
    }
  }

  suspend fun syncRemoteFilterList(
    context: Context,
    url: String,
    okHttpClient: OkHttpClient,
  ): Result<Int> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = url.trim()
        require(trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
          "Enter a valid HTTP/HTTPS filter list URL"
        }
        val req =
          Request.Builder()
            .url(trimmed)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            .get()
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) error("HTTP ${resp.code}")
          val body = resp.body.string()
          val domains = parseFilterText(body)
          if (domains.isEmpty()) error("No valid domain rules found in list")
          val cacheFile = File(context.filesDir, REMOTE_CACHE_FILE)
          cacheFile.writeText(domains.joinToString("\n"), Charsets.UTF_8)
          remoteDomainsRef.set(domains)
          remoteLoaded = true
          domains.size
        }
      }
    }

  fun clearRemoteCache(context: Context) {
    runCatching { File(context.filesDir, REMOTE_CACHE_FILE).delete() }
    remoteDomainsRef.set(emptySet())
  }

  fun isHostAllowlisted(hostOrUrl: String): Boolean {
    val allowed = allowlistRef.get()
    if (allowed.isEmpty()) return false
    val host = extractHost(hostOrUrl) ?: return false
    return matchesDomainSet(host, allowed)
  }

  fun toggleAllowlistHost(currentRaw: String, hostOrUrl: String): String {
    val host = extractHost(hostOrUrl)?.removePrefix("www.") ?: return currentRaw
    val items =
      currentRaw
        .split('\n', ',', ';')
        .map { it.trim().lowercase().removePrefix("www.") }
        .filter { it.isNotBlank() }
        .toMutableSet()
    if (!items.add(host)) {
      items.remove(host)
    }
    return items.sorted().joinToString("\n")
  }

  fun shouldBlockRequest(
    requestUrl: String,
    pageUrl: String,
    enabled: Boolean,
  ): Boolean {
    if (!enabled) return false
    val lower = requestUrl.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
    if (isHostAllowlisted(pageUrl)) return false

    val reqHost = extractHost(requestUrl) ?: return false
    val pageHost = extractHost(pageUrl)
    val isSameSite = pageHost != null && (reqHost == pageHost || reqHost.endsWith(".$pageHost") || pageHost.endsWith(".$reqHost"))

    // 1. User custom rules always take priority (even on the current site if explicitly entered).
    if (matchesDomainSet(reqHost, customDomainsRef.get())) return true
    if (customKeywordsRef.get().any { kw -> kw.isNotBlank() && lower.contains(kw) }) return true

    // 2. Third-party ad, tracker, betting, popup & remote filter-list domains.
    if (!isSameSite) {
      if (matchesDomainSet(reqHost, builtInBlockedDomains)) return true
      if (matchesDomainSet(reqHost, remoteDomainsRef.get())) return true
    }

    // 3. Explicit ad/betting/popup paths or keywords (skip direct video media segments so streams never break).
    val pathLower = lower.substringBefore('?')
    if (pathLower.endsWith(".mp4") || pathLower.endsWith(".m4v") || pathLower.endsWith(".webm") ||
      pathLower.endsWith(".mkv") || pathLower.endsWith(".m3u8") || pathLower.endsWith(".mpd") ||
      pathLower.endsWith(".m4a") || pathLower.endsWith(".ts") || pathLower.endsWith(".m4s")
    ) {
      return false
    }
    if (!isSameSite && builtInAdKeywords.any { lower.contains(it) }) return true
    return isSameSite &&
      (pathLower.contains("/popunder") || pathLower.contains("/adserver") || pathLower.contains("/pagead/"))
  }

  fun shouldBlockNavigation(
    targetUrl: String,
    currentPageUrl: String,
    popupBlockEnabled: Boolean,
    adBlockEnabled: Boolean,
  ): Boolean {
    val lower = targetUrl.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
      // Block app-store / intent / betting-app deep-link hijacks.
      return popupBlockEnabled
    }
    if (!adBlockEnabled || isHostAllowlisted(currentPageUrl)) return false
    val targetHost = extractHost(targetUrl) ?: return false
    val pageHost = extractHost(currentPageUrl)
    val isSameSite = pageHost != null && (targetHost == pageHost || targetHost.endsWith(".$pageHost"))
    if (isSameSite) return false
    if (matchesDomainSet(targetHost, customDomainsRef.get())) return true
    if (popupBlockEnabled && (matchesDomainSet(targetHost, builtInBlockedDomains) || matchesDomainSet(targetHost, remoteDomainsRef.get()))) {
      return true
    }
    return false
  }

  fun emptyBlockedResponse(): WebResourceResponse =
    WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

  fun extractHost(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) return null
    val parsed =
      if (trimmed.contains("://")) {
        runCatching { Uri.parse(trimmed).host }.getOrNull()
      } else {
        trimmed.substringBefore('/').substringBefore('?').substringBefore(':')
      }
    return parsed?.lowercase()?.takeIf { it.isNotBlank() }
  }

  private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
    if (set.isEmpty()) return false
    var cursor = host.removePrefix("www.")
    while (true) {
      if (cursor in set) return true
      val dot = cursor.indexOf('.')
      if (dot < 0 || dot >= cursor.length - 1) return false
      cursor = cursor.substring(dot + 1)
    }
  }

  private fun parseFilterText(raw: String): Set<String> {
    val out = HashSet<String>()
    raw.lineSequence().forEach { line ->
      if (out.size >= MAX_REMOTE_DOMAINS) return@forEach
      val trimmed = line.trim().lowercase()
      if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!") || trimmed.startsWith("[")) {
        return@forEach
      }
      val candidate =
        when {
          trimmed.startsWith("0.0.0.0 ") || trimmed.startsWith("127.0.0.1 ") ->
            trimmed.substringAfter(' ').substringBefore('#').trim().substringBefore(' ')
          trimmed.startsWith("||") ->
            trimmed.removePrefix("||").substringBefore('^').substringBefore('$').substringBefore('/')
          else ->
            trimmed.substringBefore('#').trim().substringBefore('/')
        }.removePrefix("www.")
      if (candidate.contains('.') && !candidate.contains(' ') && !candidate.contains('*') && candidate.length in 4..120) {
        out += candidate
      }
    }
    return out
  }

  const val COSMETIC_AD_HIDE_JS: String = """
(function() {
  try {
    var id = 'hp-adblock-style';
    if (!document.getElementById(id)) {
      var st = document.createElement('style');
      st.id = id;
      st.textContent = [
        'ins.adsbygoogle, [id^="google_ads"], [id*="div-gpt-ad"],',
        '[class*="ad-banner"], [class*="ad_banner"], [class*="ad-container"], [class*="ad-slot"],',
        '[class*="ad-box"], [class*="popunder"], [class*="bet-banner"], [class*="casino-banner"],',
        '[id*="taboola"], [id*="outbrain"], [class*="taboola"], [class*="outbrain"],',
        'iframe[src*="doubleclick"], iframe[src*="googlesyndication"], iframe[src*="exoclick"],',
        'iframe[src*="trafficjunky"], iframe[src*="adsterra"], iframe[src*="realsrv"], iframe[src*="magsrv"],',
        'a[href*="1xbet"], a[href*="melbet"], a[href*="mostbet"], a[href*="parimatch"],',
        'a[href*="betwinner"], a[href*="betway"], a[href*="dafabet"], a[href*="4rabet"],',
        'a[href*="stake.com"], a[href*="lotus365"], a[href*="fairplay"]',
        '{ display: none !important; visibility: hidden !important; pointer-events: none !important; height: 0 !important; max-height: 0 !important; }'
      ].join(' ');
      (document.head || document.documentElement).appendChild(st);
    }
    window.open = function() { return null; };
  } catch (e) {}
})();
"""
}
