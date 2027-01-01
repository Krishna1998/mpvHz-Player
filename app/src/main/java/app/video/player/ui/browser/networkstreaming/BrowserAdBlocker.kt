/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class FilterPreset(
  val id: String,
  val name: String,
  val description: String,
  val url: String,
  val fallbackUrl: String? = null,
)

data class AdBlockerStats(
  val domainCount: Int = 0,
  val pathRuleCount: Int = 0,
  val exceptionCount: Int = 0,
  val cosmeticCount: Int = 0,
  val customCount: Int = 0,
  val isSyncing: Boolean = false,
  val lastError: String? = null,
)

/**
 * Lightweight, uBlock Origin-compatible ad, tracker, betting, popup, and cosmetic filter engine
 * for the built-in browser.
 *
 * Supports:
 * - Official uBlock Origin (`uAssets`), EasyList, EasyPrivacy, and AdGuard DNS filter lists
 *   (auto-synced in background & cached locally on disk for instant zero-latency blocking).
 * - ABP / uBO syntax: `||domain^`, `||domain/path`, `$third-party`, `@@||exception^`,
 *   hosts files (`0.0.0.0 domain`), global `##selector`, and site-specific `site.com##selector`.
 * - Early runtime scriptlets: anti-`window.open`, invisible clickjack-overlay killer,
 *   cross-domain ad-link hijack killer, and live `MutationObserver` cleanup.
 * - Never blocks direct video/audio media streams (`.mp4`, `.m3u8`, `.mpd`, `.webm`, etc.).
 */
object BrowserAdBlocker {
  private const val CACHE_FILE_NAME = "ubo_compiled_filters.json"
  private const val MAX_DOMAINS = 250_000
  private const val MAX_PATH_RULES = 4_000
  private const val MAX_COSMETIC_GLOBAL = 2_000
  private const val MAX_COSMETIC_DOMAIN_ENTRIES = 2_000
  const val AUTO_SYNC_INTERVAL_MS = 3L * 24L * 3600L * 1000L
  const val DEFAULT_ENABLED_PRESET_IDS =
    "ubo_filters,ubo_privacy,ubo_badware,easylist,easyprivacy,adguard_sdns,adguard_mobile,adguard_popups,easylist_cookie,fanboy_annoyance"

  val PRESETS: List<FilterPreset> =
    listOf(
      FilterPreset(
        id = "ubo_filters",
        name = "uBlock Origin Filters",
        description = "Core uBO ads, popups & anti-defuser rules",
        url = "https://ublockorigin.github.io/uAssets/filters/filters.min.txt",
        fallbackUrl = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
      ),
      FilterPreset(
        id = "ubo_privacy",
        name = "uBlock Origin Privacy",
        description = "Trackers, beacons & telemetry",
        url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/privacy.txt",
      ),
      FilterPreset(
        id = "ubo_badware",
        name = "uBlock Origin Badware",
        description = "Malvertising, scams & redirect traps",
        url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/badware.txt",
      ),
      FilterPreset(
        id = "ubo_quick_fixes",
        name = "uBlock Filters – Quick Fixes",
        description = "Rapid anti-breakage & site ad fixes",
        url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/quick-fixes.txt",
      ),
      FilterPreset(
        id = "ubo_unbreak",
        name = "uBlock Filters – Unbreak",
        description = "Prevents false positives on popular sites",
        url = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/unbreak.txt",
      ),
      FilterPreset(
        id = "easylist",
        name = "EasyList",
        description = "Universal web & video ad blocking",
        url = "https://easylist.to/easylist/easylist.txt",
      ),
      FilterPreset(
        id = "easyprivacy",
        name = "EasyPrivacy",
        description = "Cross-site tracking protection",
        url = "https://easylist.to/easylist/easyprivacy.txt",
      ),
      FilterPreset(
        id = "easylist_cookie",
        name = "EasyList Cookie List",
        description = "Hides GDPR & cookie consent banners",
        url = "https://secure.fanboy.co.nz/fanboy-cookiemonster.txt",
      ),
      FilterPreset(
        id = "fanboy_annoyance",
        name = "Fanboy's Annoyance List",
        description = "Cookie notices, social widgets & popups",
        url = "https://secure.fanboy.co.nz/fanboy-annoyance.txt",
      ),
      FilterPreset(
        id = "fanboy_indian",
        name = "Fanboy's Indian Filter",
        description = "Regional ads for Indian news & streaming sites",
        url = "https://easylist-downloads.adblockplus.org/indianlist.txt",
      ),
      FilterPreset(
        id = "adguard_sdns",
        name = "AdGuard DNS Filter",
        description = "Clean mobile, popup & in-app ad domains",
        url = "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt",
      ),
      FilterPreset(
        id = "adguard_base",
        name = "AdGuard Base Filter",
        description = "General web ads & banner blocking",
        url = "https://adguardteam.github.io/AdguardFilters/BaseFilter/sections/adservers.txt",
      ),
      FilterPreset(
        id = "adguard_mobile",
        name = "AdGuard Mobile Ads Filter",
        description = "Mobile web ads & sticky bottom banners",
        url = "https://adguardteam.github.io/AdguardFilters/MobileFilter/sections/adservers.txt",
      ),
      FilterPreset(
        id = "adguard_tracking",
        name = "AdGuard Tracking Protection",
        description = "Analytics scripts & tracking pixels",
        url = "https://adguardteam.github.io/AdguardFilters/SpywareFilter/sections/tracking_servers.txt",
      ),
      FilterPreset(
        id = "adguard_popups",
        name = "AdGuard Popup Overlays",
        description = "Intrusive modal popups & push prompts",
        url = "https://adguardteam.github.io/AdguardFilters/AnnoyancesFilter/Popups/sections/popups_general.txt",
      ),
      FilterPreset(
        id = "peter_lowe",
        name = "Peter Lowe's Ad & Tracking List",
        description = "Lightweight classic hosts blocklist",
        url = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
      ),
      FilterPreset(
        id = "hagezi_pro",
        name = "HaGeZi Pro Blocklist",
        description = "Strong multi-source ad, tracker & scam domains",
        url = "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/domains/pro.txt",
      ),
      FilterPreset(
        id = "oisd_small",
        name = "OISD Small Blocklist",
        description = "Curated low-breakage domain list",
        url = "https://small.oisd.nl/domainswild",
      ),
      FilterPreset(
        id = "dandelion_malware",
        name = "Dandelion Sprout's Anti-Malware",
        description = "Malware, phishing & scam protection",
        url = "https://raw.githubusercontent.com/DandelionSprout/adfilt/master/Dandelion%20Sprout's%20Anti-Malware%20List.txt",
      ),
    )

  private val builtInBlockedDomains: Set<String> =
    hashSetOf(
      // Major ad & tracker networks
      "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com",
      "adservice.google.com", "adservice.google.co.in", "pagead2.googlesyndication.com",
      "tpc.googlesyndication.com", "taboola.com", "outbrain.com", "mgid.com", "criteo.com",
      "criteo.net", "pubmatic.com", "openx.net", "rubiconproject.com", "adnxs.com",
      "amazon-adsystem.com", "moatads.com", "scorecardresearch.com", "quantserve.com",
      "advertising.com", "adform.net", "casalemedia.com", "smartadserver.com", "yieldmo.com",
      "sharethrough.com", "bidswitch.net", "adsrvr.org", "mathtag.com", "media.net",
      "revcontent.com", "zergnet.com", "zemanta.com", "teads.tv", "adroll.com", "adsymptotic.com",
      "clicktale.net", "hotjar.com", "fullstory.com", "clarity.ms", "analytics.tiktok.com",
      "ads.tiktok.com", "ads.twitter.com", "ads-api.twitter.com", "an.facebook.com",
      "pixel.facebook.com", "app-measurement.com", "onesignal.com", "pushwoosh.com", "izooto.com",
      // Popups, popunders, push-spam, adult/streaming ad networks
      "popads.net", "popcash.net", "propellerads.com", "propu.sh", "monetag.com", "adsterra.com",
      "highperformanceformat.com", "highcpmrevenuegate.com", "effectivegatecpm.com",
      "profitablegatecpm.com", "profitableratecpm.com", "topcreativeformat.com", "alwingulla.com",
      "hilltopads.com", "hilltopads.net", "clickadu.com", "onclickalgo.com", "onclickmax.com",
      "onclickperformance.com", "acscdn.com", "acint.net", "adcash.com", "exoclick.com",
      "exosrv.com", "exdynsrv.com", "realsrv.com", "syndication.realsrv.com", "magsrv.com",
      "pemsrv.com", "twinrdsrv.com", "tsyndicate.com", "tsyndicate.net", "adspyglass.com",
      "trafficjunky.com", "trafficjunky.net", "juicyads.com", "plugrush.com", "ero-advertising.com",
      "adnium.com", "a-ads.com", "bitmedia.io", "coinzilla.com", "mellowads.com", "yadro.ru",
      "adskeeper.com", "adskeeper.co.uk", "adtng.com", "tapnative.com", "pushground.com",
      "evadav.com", "richads.com", "galaksion.com", "vlitag.com", "kadam.net", "bidvertiser.com",
      "infolinks.com", "cpmstar.com", "yllix.com", "shorte.st", "adf.ly", "ouo.io",
      "linkvertise.com", "bc.vc", "sh.st", "shrinkme.io", "admaven.com", "dolohen.com",
      "o333o.com", "boudja.com", "wpush.org", "pushengage.com", "notifyai.io", "stripchat.com",
      "bongacams.com", "chaturbate.com", "livejasmin.com", "cam4.com", "camsoda.com",
      "flirt4free.com", "myfreecams.com", "jerkmate.com", "traffichaus.com", "trafficstars.com",
      "trafficfactory.biz", "ads.trafficjunky.net", "a.magsrv.com", "s.magsrv.com", "a.pemsrv.com",
      "a.realsrv.com", "a.adtng.com", "cdn.tsyndicate.com", "creative.stripchat.com",
      "go.stripchat.com", "go.chaturbate.com", "go.bongacams.com", "go.xlirdr.com", "go.xlviiirdr.com",
      "go.bngprm.com", "syndication.exosrv.com", "syndication.exdynsrv.com", "ads.exoclick.com",
      "static.trafficjunky.com", "media.trafficjunky.com", "adxadserv.com", "adxcore.com",
      "clksite.com", "clkmon.com", "clkpwr.com", "pushub.net", "notix.io", "pushame.com",
      "richpush.co", "megapush.com", "rollerads.com", "bidmag.com", "clickaine.com",
      "traffork.com", "trafficforce.com", "trafficshop.com", "tubecorporate.com",
      "adserver.juicyads.com", "poweredby.jads.co", "jads.co", "wpadmngr.com", "zeydoo.com",
      // Betting / gambling / casino redirects & banners
      "1xbet.com", "1xbet.in", "1x-bet.com", "1xbets.com", "melbet.com", "melbet.in",
      "mostbet.com", "mostbet.in", "parimatch.com", "parimatch.in", "betwinner.com",
      "betway.com", "betway.in", "bet365.com", "stake.com", "stake.bet", "dafabet.com",
      "linebet.com", "megapari.com", "bc.game", "4rabet.com", "pin-up.bet", "pin-up.world",
      "22bet.com", "22bet.in", "baji.live", "bj88.com", "fairplay.club", "fairplay24.in",
      "lotus365.com", "skyexchange.com", "rajabets.com", "fun88.com", "10cric.com",
      "betbarter.com", "bluechip.io", "indibet.com", "cricbaba.com", "daman.games",
      "tiranga.games", "1win.com", "1win.pro", "1win.direct", "roobet.com", "duelbits.com",
      "rollbit.com", "gamdom.com", "rainbet.com", "jeetwin.com", "khelraja.com", "bigboost.com",
      "jungliwin.com", "crickex.com", "six6s.com", "marvelbet.com", "nagad88.com",
    )

  private val builtInAdKeywords =
    listOf(
      "popunder", "pop-under", "adserver", "adservice", "adsense", "adsbygoogle",
      "doubleclick", "exoclick", "trafficjunky", "juicyads", "adsterra", "propellerads",
      "trafficstars", "trafficfactory", "tsyndicate", "magsrv", "pemsrv", "realsrv",
      "stripchat", "bongacams", "chaturbate", "livejasmin", "jerkmate",
      "1xbet", "melbet", "mostbet", "parimatch", "betwinner", "betway", "bet365",
      "dafabet", "linebet", "megapari", "4rabet", "fairplay24", "lotus365", "1win",
      "/pagead/", "/vast.xml", "/vmap.xml", "/preroll", "preroll_ad", "/ad_iframe",
      "/adsystem/", "/banners/", "/pop.js", "/popunder.js", "/ads.js", "/adblock-detect",
    )

  private val sameSiteAdPathHints =
    listOf(
      "/popunder", "/pop-under", "/adserver", "/pagead/", "/vast.xml", "/vmap.xml",
      "/preroll_ad", "/ad_banner", "/ads/banner", "/sponsored/", "/interstitial_ad",
    )

  private data class PathRule(
    val domain: String,
    val pathSubstring: String,
    val thirdPartyOnly: Boolean,
  )

  private data class CompiledFilters(
    val blockedDomains: Set<String> = emptySet(),
    val thirdPartyOnlyDomains: Set<String> = emptySet(),
    val exceptionDomains: Set<String> = emptySet(),
    val pathRulesByDomain: Map<String, List<PathRule>> = emptyMap(),
    val globalCosmeticSelectors: List<String> = emptyList(),
    val domainCosmeticSelectors: Map<String, List<String>> = emptyMap(),
  )

  private val compiledRef = AtomicReference(CompiledFilters())
  private val customDomainsRef = AtomicReference<Set<String>>(emptySet())
  private val customKeywordsRef = AtomicReference<List<String>>(emptyList())
  private val allowlistRef = AtomicReference<Set<String>>(emptySet())
  private val cacheLoaded = AtomicBoolean(false)
  private val syncInFlight = AtomicBoolean(false)

  private val _stats = MutableStateFlow(AdBlockerStats(domainCount = builtInBlockedDomains.size))
  val stats: StateFlow<AdBlockerStats> = _stats.asStateFlow()

  private fun publishStats(isSyncing: Boolean = _stats.value.isSyncing, lastError: String? = null) {
    val c = compiledRef.get()
    val customCount = customDomainsRef.get().size + customKeywordsRef.get().size
    val totalDomains = builtInBlockedDomains.size + c.blockedDomains.size + c.thirdPartyOnlyDomains.size
    val pathCount = c.pathRulesByDomain.values.sumOf { it.size }
    val cosmeticCount = c.globalCosmeticSelectors.size + c.domainCosmeticSelectors.values.sumOf { it.size }
    _stats.value =
      AdBlockerStats(
        domainCount = totalDomains,
        pathRuleCount = pathCount,
        exceptionCount = c.exceptionDomains.size,
        cosmeticCount = cosmeticCount,
        customCount = customCount,
        isSyncing = isSyncing,
        lastError = lastError,
      )
  }

  fun builtInRuleCount(): Int = builtInBlockedDomains.size + builtInAdKeywords.size

  fun remoteRuleCount(): Int {
    val c = compiledRef.get()
    return c.blockedDomains.size + c.thirdPartyOnlyDomains.size + c.pathRulesByDomain.values.sumOf { it.size }
  }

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
    publishStats(lastError = _stats.value.lastError)
  }

  suspend fun ensureLoadedFromDisk(context: Context) {
    if (cacheLoaded.get()) return
    withContext(Dispatchers.IO) {
      if (cacheLoaded.getAndSet(true)) return@withContext
      runCatching {
        val file = File(context.filesDir, CACHE_FILE_NAME)
        if (!file.isFile) return@withContext
        val root = JSONObject(file.readText(Charsets.UTF_8))
        val blocked = readStringSet(root.optJSONArray("blocked"))
        val thirdParty = readStringSet(root.optJSONArray("thirdParty"))
        val exceptions = readStringSet(root.optJSONArray("exceptions"))
        val globalCosmetic = readStringList(root.optJSONArray("cosmeticGlobal"))
        val domainCosmetic = HashMap<String, List<String>>()
        root.optJSONObject("cosmeticDomain")?.let { obj ->
          val keys = obj.keys()
          while (keys.hasNext()) {
            val k = keys.next()
            domainCosmetic[k] = readStringList(obj.optJSONArray(k))
          }
        }
        val pathRules = HashMap<String, MutableList<PathRule>>()
        root.optJSONArray("pathRules")?.let { arr ->
          for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optString("d").ifBlank { continue }
            val p = o.optString("p").ifBlank { continue }
            val tp = o.optBoolean("tp", false)
            pathRules.getOrPut(d) { ArrayList(2) }.add(PathRule(d, p, tp))
          }
        }
        compiledRef.set(
          CompiledFilters(
            blockedDomains = blocked,
            thirdPartyOnlyDomains = thirdParty,
            exceptionDomains = exceptions,
            pathRulesByDomain = pathRules,
            globalCosmeticSelectors = globalCosmetic,
            domainCosmeticSelectors = domainCosmetic,
          ),
        )
        publishStats(lastError = null)
      }
    }
  }

  /**
   * Downloads and compiles all enabled uBlock Origin / EasyList / EasyPrivacy / AdGuard DNS
   * presets plus an optional custom filter list URL in parallel.
   */
  suspend fun syncFilterLists(
    context: Context,
    enabledPresetIds: Set<String>,
    customListUrl: String,
    okHttpClient: OkHttpClient,
  ): Result<AdBlockerStats> =
    withContext(Dispatchers.IO) {
      if (!syncInFlight.compareAndSet(false, true)) {
        return@withContext Result.success(_stats.value)
      }
      publishStats(isSyncing = true, lastError = null)
      try {
        val client =
          okHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val targets = ArrayList<Pair<String, String?>>()
        PRESETS.filter { it.id in enabledPresetIds }.forEach { preset ->
          targets += preset.url to preset.fallbackUrl
        }
        customListUrl
          .split('\n', ',', ';')
          .map { it.trim() }
          .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
          .distinct()
          .forEach { customUrl ->
            targets += customUrl to null
          }
        if (targets.isEmpty()) {
          clearRemoteCache(context)
          return@withContext Result.success(_stats.value)
        }

        val fetchedTexts =
          coroutineScope {
            targets.map { (primary, fallback) ->
              async {
                fetchText(client, primary) ?: fallback?.let { fetchText(client, it) }
              }
            }.awaitAll().filterNotNull()
          }

        if (fetchedTexts.isEmpty()) {
          val msg = "Could not download filter lists — check internet"
          publishStats(isSyncing = false, lastError = msg)
          return@withContext Result.failure(IllegalStateException(msg))
        }

        val compiled = compileAllLists(fetchedTexts)
        compiledRef.set(compiled)
        saveCompiledToDisk(context, compiled)
        cacheLoaded.set(true)
        publishStats(isSyncing = false, lastError = null)
        Result.success(_stats.value)
      } catch (err: Throwable) {
        val msg = err.message ?: "Filter sync failed"
        publishStats(isSyncing = false, lastError = msg)
        Result.failure(err)
      } finally {
        syncInFlight.set(false)
      }
    }

  private fun fetchText(client: OkHttpClient, url: String): String? =
    runCatching {
      val req =
        Request.Builder()
          .url(url)
          .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
          .get()
          .build()
      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        resp.body.string().takeIf { it.length > 64 }
      }
    }.getOrNull()

  private fun compileAllLists(texts: List<String>): CompiledFilters {
    val blocked = HashSet<String>(32_768)
    val thirdParty = HashSet<String>(16_384)
    val exceptions = HashSet<String>(4_096)
    val pathRules = HashMap<String, MutableList<PathRule>>(512)
    val cosmeticGlobal = LinkedHashSet<String>()
    val cosmeticDomain = HashMap<String, LinkedHashSet<String>>(512)
    var totalPathRules = 0

    for (raw in texts) {
      raw.lineSequence().forEach { origLine ->
        val line = origLine.trim()
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return@forEach
        // Skip pure hosts comments
        if (line.startsWith("#") && !line.startsWith("##")) return@forEach

        // 1. Global / domain-specific cosmetic hiding rules (`##.ad-box`, `site.com##.banner`).
        // Skip extended uBO procedural rules (`:has(`, `:has-text(`, `##+js(`) not valid in CSS.
        val hashIdx = line.indexOf("##")
        if (hashIdx >= 0 && !line.contains("#@#") && !line.contains("##+js") && !line.contains("#?#")) {
          val selector = line.substring(hashIdx + 2).trim()
          if (selector.length in 3..140 &&
            !selector.contains(":has(") &&
            !selector.contains(":has-text") &&
            !selector.contains(":xpath") &&
            !selector.contains(":upward") &&
            !selector.contains(":remove") &&
            !selector.contains(":matches-path") &&
            !selector.contains("style(")
          ) {
            if (hashIdx == 0) {
              if (cosmeticGlobal.size < MAX_COSMETIC_GLOBAL) {
                cosmeticGlobal += selector
              }
            } else {
              val domainList = line.substring(0, hashIdx)
              if (!domainList.contains('~') && cosmeticDomain.size < MAX_COSMETIC_DOMAIN_ENTRIES) {
                domainList.split(',').forEach { rawDom ->
                  val dom = rawDom.trim().lowercase().removePrefix("www.")
                  if (dom.contains('.') && !dom.contains(' ')) {
                    val bucket = cosmeticDomain.getOrPut(dom) { LinkedHashSet(4) }
                    if (bucket.size < 16) bucket += selector
                  }
                }
              }
            }
          }
          return@forEach
        }

        // 2. Hosts-file rules (`0.0.0.0 ads.example.com` or `127.0.0.1 ads.example.com`).
        if (line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ")) {
          val host = line.substringAfter(' ').substringBefore('#').trim().substringBefore(' ').lowercase().removePrefix("www.")
          if (isValidDomain(host) && blocked.size + thirdParty.size < MAX_DOMAINS) {
            blocked += host
          }
          return@forEach
        }

        // 3. Exception / unbreak rules (`@@||domain.com^`).
        if (line.startsWith("@@||")) {
          val body = line.removePrefix("@@||").substringBefore('$').substringBefore('^').substringBefore('/').lowercase().removePrefix("www.")
          if (isValidDomain(body)) {
            exceptions += body
          }
          return@forEach
        }

        // 4. ABP / uBlock Origin network rules (`||domain.com^$third-party` or `||domain.com/ads/`).
        if (line.startsWith("||")) {
          val withoutPrefix = line.removePrefix("||")
          val dollarIdx = withoutPrefix.indexOf('$')
          val pattern = if (dollarIdx >= 0) withoutPrefix.substring(0, dollarIdx) else withoutPrefix
          val options = if (dollarIdx >= 0) withoutPrefix.substring(dollarIdx + 1).lowercase() else ""
          // Ignore complex regex or site-scoped negation options we don't emulate fully.
          if (options.contains("domain=") || options.contains("redirect=") || options.contains("csp=") || options.contains("badfilter")) {
            return@forEach
          }
          val isThirdPartyOnly = options.contains("third-party") || options.contains("3p")
          val cleanPattern = pattern.trim().lowercase()
          val caretIdx = cleanPattern.indexOf('^')
          val slashIdx = cleanPattern.indexOf('/')
          val domainEnd =
            listOf(caretIdx, slashIdx)
              .filter { it >= 0 }
              .minOrNull() ?: cleanPattern.length
          val domain = cleanPattern.substring(0, domainEnd).removePrefix("www.")
          if (!isValidDomain(domain)) return@forEach

          val hasPath = slashIdx >= 0 && slashIdx < cleanPattern.length - 1
          if (!hasPath) {
            if (blocked.size + thirdParty.size < MAX_DOMAINS) {
              if (isThirdPartyOnly) thirdParty += domain else blocked += domain
            }
          } else if (totalPathRules < MAX_PATH_RULES) {
            val rawPath = cleanPattern.substring(slashIdx).substringBefore('^').trimEnd('*')
            if (rawPath.length in 3..80 && !rawPath.contains('*')) {
              pathRules.getOrPut(domain) { ArrayList(2) }.add(PathRule(domain, rawPath, isThirdPartyOnly))
              totalPathRules++
            }
          }
        }
      }
    }

    return CompiledFilters(
      blockedDomains = blocked,
      thirdPartyOnlyDomains = thirdParty,
      exceptionDomains = exceptions,
      pathRulesByDomain = pathRules,
      globalCosmeticSelectors = cosmeticGlobal.toList(),
      domainCosmeticSelectors = cosmeticDomain.mapValues { it.value.toList() },
    )
  }

  private fun saveCompiledToDisk(context: Context, c: CompiledFilters) {
    runCatching {
      val root = JSONObject()
      root.put("blocked", JSONArray(c.blockedDomains))
      root.put("thirdParty", JSONArray(c.thirdPartyOnlyDomains))
      root.put("exceptions", JSONArray(c.exceptionDomains))
      root.put("cosmeticGlobal", JSONArray(c.globalCosmeticSelectors))
      val domObj = JSONObject()
      c.domainCosmeticSelectors.forEach { (k, v) -> domObj.put(k, JSONArray(v)) }
      root.put("cosmeticDomain", domObj)
      val pathArr = JSONArray()
      c.pathRulesByDomain.values.flatten().forEach { r ->
        pathArr.put(
          JSONObject().apply {
            put("d", r.domain)
            put("p", r.pathSubstring)
            put("tp", r.thirdPartyOnly)
          },
        )
      }
      root.put("pathRules", pathArr)
      File(context.filesDir, CACHE_FILE_NAME).writeText(root.toString(), Charsets.UTF_8)
    }
  }

  private fun readStringSet(arr: JSONArray?): Set<String> {
    if (arr == null) return emptySet()
    val set = HashSet<String>(arr.length() + 16)
    for (i in 0 until arr.length()) {
      arr.optString(i).takeIf { it.isNotBlank() }?.let { set += it }
    }
    return set
  }

  private fun readStringList(arr: JSONArray?): List<String> {
    if (arr == null) return emptyList()
    val list = ArrayList<String>(arr.length())
    for (i in 0 until arr.length()) {
      arr.optString(i).takeIf { it.isNotBlank() }?.let { list += it }
    }
    return list
  }

  private fun isValidDomain(raw: String): Boolean {
    if (raw.length !in 4..120) return false
    if (!raw.contains('.') || raw.contains(' ') || raw.contains('*') || raw.contains(':')) return false
    if (raw.startsWith('.') || raw.endsWith('.')) return false
    return raw != "localhost" && raw != "0.0.0.0" && raw != "127.0.0.1"
  }

  fun clearRemoteCache(context: Context) {
    runCatching { File(context.filesDir, CACHE_FILE_NAME).delete() }
    compiledRef.set(CompiledFilters())
    publishStats(isSyncing = false, lastError = null)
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

    // 1. User custom rules always take highest priority.
    if (matchesDomainSet(reqHost, customDomainsRef.get())) return true
    if (customKeywordsRef.get().any { kw -> kw.isNotBlank() && lower.contains(kw) }) return true

    // Never block actual video/audio media streams so playback & sniffing stay 100% intact.
    val pathLower = lower.substringBefore('?')
    if (isProtectedMediaPath(pathLower)) return false

    val c = compiledRef.get()

    // 2. Respect uBO/EasyList exception (`@@||...`) rules to avoid breaking legitimate sites.
    if (!isSameSite && matchesDomainSet(reqHost, c.exceptionDomains)) return false

    // 3. Built-in + uBO/EasyList/AdGuard domain rules.
    if (!isSameSite) {
      if (matchesDomainSet(reqHost, builtInBlockedDomains)) return true
      if (matchesDomainSet(reqHost, c.blockedDomains)) return true
      if (matchesDomainSet(reqHost, c.thirdPartyOnlyDomains)) return true
    } else if (matchesDomainSet(reqHost, c.blockedDomains)) {
      // Only block exact same-site subdomain hits when it's explicitly an ad/tracker subdomain.
      if (reqHost != pageHost && AD_SUBDOMAIN_PREFIX_REGEX.containsMatchIn(reqHost)) {
        return true
      }
    }

    // 4. uBO/EasyList path-scoped rules (`||domain.com/ads/`).
    if (c.pathRulesByDomain.isNotEmpty()) {
      var cursor = reqHost.removePrefix("www.")
      while (true) {
        c.pathRulesByDomain[cursor]?.forEach { rule ->
          if ((!rule.thirdPartyOnly || !isSameSite) && pathLower.contains(rule.pathSubstring)) {
            return true
          }
        }
        val dot = cursor.indexOf('.')
        if (dot < 0 || dot >= cursor.length - 1) break
        cursor = cursor.substring(dot + 1)
      }
    }

    // 5. Fallback heuristic keywords for brand-new rotating ad/betting/popup domains.
    if (!isSameSite && builtInAdKeywords.any { lower.contains(it) }) return true
    return isSameSite && sameSiteAdPathHints.any { pathLower.contains(it) }
  }

  fun shouldBlockNavigation(
    targetUrl: String,
    currentPageUrl: String,
    popupBlockEnabled: Boolean,
    adBlockEnabled: Boolean,
  ): Boolean {
    val lower = targetUrl.lowercase()
    if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
      return popupBlockEnabled
    }
    if (!adBlockEnabled || isHostAllowlisted(currentPageUrl)) return false
    val targetHost = extractHost(targetUrl) ?: return false
    val pageHost = extractHost(currentPageUrl)
    val isSameSite = pageHost != null && (targetHost == pageHost || targetHost.endsWith(".$pageHost") || pageHost.endsWith(".$targetHost"))
    if (isSameSite) return false
    if (matchesDomainSet(targetHost, customDomainsRef.get())) return true
    val c = compiledRef.get()
    if (popupBlockEnabled) {
      if (matchesDomainSet(targetHost, builtInBlockedDomains)) return true
      if (matchesDomainSet(targetHost, c.blockedDomains)) return true
      if (matchesDomainSet(targetHost, c.thirdPartyOnlyDomains)) return true
    }
    return false
  }

  private fun isProtectedMediaPath(pathLower: String): Boolean =
    pathLower.endsWith(".mp4") || pathLower.endsWith(".m4v") || pathLower.endsWith(".webm") ||
      pathLower.endsWith(".mkv") || pathLower.endsWith(".mov") || pathLower.endsWith(".m3u8") ||
      pathLower.endsWith(".mpd") || pathLower.endsWith(".m4a") || pathLower.endsWith(".aac") ||
      pathLower.endsWith(".opus") || pathLower.endsWith(".ts") || pathLower.endsWith(".m4s")

  /**
   * Builds the uBlock Origin-style scriptlet + cosmetic CSS JS tailored to [pageUrl].
   */
  fun buildInjectionScript(pageUrl: String, cosmeticEnabled: Boolean): String {
    val c = compiledRef.get()
    val host = extractHost(pageUrl)?.removePrefix("www.")
    val domainSelectors =
      if (cosmeticEnabled && !host.isNullOrBlank()) {
        val out = ArrayList<String>()
        var cursor: String = host.orEmpty()
        while (cursor.isNotEmpty()) {
          c.domainCosmeticSelectors[cursor]?.let { out.addAll(it) }
          val dot = cursor.indexOf('.')
          if (dot < 0 || dot >= cursor.length - 1) break
          cursor = cursor.substring(dot + 1)
        }
        out
      } else {
        emptyList()
      }
    val allSelectors =
      if (cosmeticEnabled) {
        (BUILT_IN_COSMETIC_SELECTORS + domainSelectors + c.globalCosmeticSelectors).distinct()
      } else {
        emptyList()
      }
    val cssBlock =
      if (allSelectors.isNotEmpty()) {
        val jsonArray = JSONArray(allSelectors).toString()
        """
        var st = document.getElementById('hp-ubo-style');
        if (!st) {
          st = document.createElement('style');
          st.id = 'hp-ubo-style';
          (document.head || document.documentElement).appendChild(st);
        }
        var sels = $jsonArray;
        var hideDecl = ' { display: none !important; visibility: hidden !important; pointer-events: none !important; height: 0 !important; max-height: 0 !important; opacity: 0 !important; }';
        var ruleSig = (location.hostname || '') + ':' + sels.length;
        if (st.dataset.hpRuleSig !== ruleSig) {
          var sheet = st.sheet;
          if (sheet) {
            while (sheet.cssRules.length > 0) {
              try { sheet.deleteRule(0); } catch (_) { break; }
            }
            for (var si = 0; si < sels.length; si++) {
              try { sheet.insertRule(sels[si] + hideDecl, sheet.cssRules.length); } catch (_) {}
            }
            st.dataset.hpRuleSig = ruleSig;
          } else {
            st.textContent = sels.slice(0, 200).join(',') + hideDecl;
          }
        }
        """.trimIndent()
      } else {
        ""
      }
    return """
(function() {
  try {
    // 1. Neutralize window.open popunders cleanly (returns harmless stub so anti-adblock stays quiet).
    if (!window.__hpUboPatched) {
      window.__hpUboPatched = true;
      var fakeWin = { closed: false, focus: function(){}, blur: function(){}, close: function(){}, postMessage: function(){} };
      var adOpenRe = /(?:1xbet|melbet|mostbet|parimatch|betwinner|betway|dafabet|4rabet|lotus365|fairplay|exoclick|trafficjunky|adsterra|propellerads|stripchat|chaturbate|bongacams|popads|popcash|realsrv|magsrv|tsyndicate|doubleclick|googlesyndication)/i;
      window.open = function(rawUrl) {
        try {
          if (!rawUrl) return fakeWin;
          var resolved = new URL(String(rawUrl), window.location.href).href;
          if (!/^https?:/i.test(resolved)) return fakeWin;
          if (adOpenRe.test(resolved)) return fakeWin;
          var userActive = (navigator.userActivation && typeof navigator.userActivation.isActive === 'boolean')
            ? navigator.userActivation.isActive
            : false;
          var sameOrigin = false;
          try { sameOrigin = new URL(resolved).hostname === window.location.hostname; } catch (_) {}
          if (userActive || sameOrigin) {
            window.location.href = resolved;
            return window;
          }
        } catch (_) {}
        return fakeWin;
      };

      // 2. Capture-phase clickjacking & invisible overlay blocker (uBO style).
      document.addEventListener('click', function(ev) {
        try {
          var el = ev.target;
          if (!el || !el.closest) return;
          // Block full-screen invisible click-traps layered above video players.
          if (el.tagName === 'DIV' || el.tagName === 'A' || el.tagName === 'SECTION') {
            var cs = window.getComputedStyle(el);
            var r = el.getBoundingClientRect();
            var isHuge = r.width >= window.innerWidth * 0.75 && r.height >= window.innerHeight * 0.5;
            var isOverlay = (cs.position === 'fixed' || cs.position === 'absolute') && (parseInt(cs.zIndex, 10) || 0) >= 999;
            var isInvisible = parseFloat(cs.opacity || '1') <= 0.05 || cs.backgroundColor === 'rgba(0, 0, 0, 0)' || cs.backgroundColor === 'transparent';
            if (isHuge && isOverlay && isInvisible && !el.querySelector('video')) {
              ev.preventDefault();
              ev.stopPropagation();
              el.remove();
              return;
            }
          }
          // Block cross-domain _blank ad/betting link hijacks.
          var a = el.closest('a[target="_blank"]');
          if (a && a.href && /^https?:/i.test(a.href)) {
            var h = a.href.toLowerCase();
            if (/(?:1xbet|melbet|mostbet|parimatch|betwinner|betway|dafabet|4rabet|lotus365|fairplay|exoclick|trafficjunky|adsterra|propellerads|stripchat|chaturbate|bongacams|popads|popcash|realsrv|magsrv|tsyndicate)/.test(h)) {
              ev.preventDefault();
              ev.stopPropagation();
            }
          }
        } catch (_) {}
      }, true);

      // 3. Remove dynamically injected ad iframes & promo banners in real time.
      var adFrameRe = /(?:doubleclick|googlesyndication|exoclick|trafficjunky|adsterra|propellerads|realsrv|magsrv|pemsrv|tsyndicate|juicyads|popads|popcash|1xbet|melbet|mostbet|parimatch|stripchat|bongacams|chaturbate|jerkmate|cam4|camsoda)/i;
      function purgeAds(root) {
        if (!root || !root.querySelectorAll) return;
        var nodes = root.querySelectorAll('iframe[src], ins.adsbygoogle, [data-ad-slot], [data-ad-unit], [data-ad-zone]');
        for (var i = 0; i < nodes.length; i++) {
          var f = nodes[i];
          if (f.tagName === 'IFRAME') {
            if (adFrameRe.test(f.src || '')) f.remove();
          } else {
            f.remove();
          }
        }
      }
      purgeAds(document);
      if (window.MutationObserver) {
        new MutationObserver(function(muts) {
          for (var i = 0; i < muts.length; i++) {
            var added = muts[i].addedNodes;
            for (var j = 0; j < added.length; j++) {
              var n = added[j];
              if (n && n.nodeType === 1) {
                if (n.tagName === 'IFRAME' && adFrameRe.test(n.src || '')) n.remove();
                else if (n.querySelectorAll) purgeAds(n);
              }
            }
          }
        }).observe(document.documentElement, { childList: true, subtree: true });
      }
    }
    $cssBlock
  } catch (e) {}
})();
""".trimIndent()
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

  private val AD_SUBDOMAIN_PREFIX_REGEX =
    Regex("""^(?:ads?|adserv|banner|pop|track|pixel|analytics|telemetry|stat|metric)\d*\.""")

  private val BUILT_IN_COSMETIC_SELECTORS =
    listOf(
      "ins.adsbygoogle",
      "[id^=\"google_ads\"]",
      "[id*=\"div-gpt-ad\"]",
      "[class*=\"ad-banner\"]",
      "[class*=\"ad_banner\"]",
      "[class*=\"ad-container\"]",
      "[class*=\"ad-slot\"]",
      "[class*=\"ad-box\"]",
      "[class*=\"ad-wrapper\"]",
      "[class*=\"popunder\"]",
      "[class*=\"bet-banner\"]",
      "[class*=\"casino-banner\"]",
      "[id*=\"taboola\"]",
      "[id*=\"outbrain\"]",
      "[class*=\"taboola\"]",
      "[class*=\"outbrain\"]",
      "iframe[src*=\"doubleclick\"]",
      "iframe[src*=\"googlesyndication\"]",
      "iframe[src*=\"exoclick\"]",
      "iframe[src*=\"trafficjunky\"]",
      "iframe[src*=\"adsterra\"]",
      "iframe[src*=\"realsrv\"]",
      "iframe[src*=\"magsrv\"]",
      "iframe[src*=\"tsyndicate\"]",
      "iframe[src*=\"juicyads\"]",
      "a[href*=\"1xbet\"]",
      "a[href*=\"melbet\"]",
      "a[href*=\"mostbet\"]",
      "a[href*=\"parimatch\"]",
      "a[href*=\"betwinner\"]",
      "a[href*=\"betway\"]",
      "a[href*=\"dafabet\"]",
      "a[href*=\"4rabet\"]",
      "a[href*=\"stake.com\"]",
      "a[href*=\"lotus365\"]",
      "a[href*=\"fairplay\"]",
      "a[href*=\"stripchat\"]",
      "a[href*=\"chaturbate\"]",
      "a[href*=\"bongacams\"]",
      "a[href*=\"jerkmate\"]",
      "a[href*=\"exoclick\"]",
      "a[href*=\"trafficjunky\"]",
      "a[href*=\"adsterra\"]",
      "[data-ad-slot]",
      "[data-ad-unit]",
      "[data-ad-zone]",
      "[class*=\"sticky-ad\"]",
      "[class*=\"bottom-banner\"]",
      "[class*=\"cookie-banner\"]",
      "[id*=\"cookie-banner\"]",
      "[class*=\"consent-banner\"]",
      "[id*=\"consent-banner\"]",
      "[class*=\"gdpr-banner\"]",
      "[class*=\"sponsored-card\"]",
      "[class*=\"native-ad\"]",
    )
}
