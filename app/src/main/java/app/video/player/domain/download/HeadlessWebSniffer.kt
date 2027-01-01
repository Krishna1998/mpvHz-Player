/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import app.video.player.ui.browser.networkstreaming.BrowserAdBlocker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Invisible background WebView resolver that renders a webpage briefly (with images blocked
 * and AdBlock enabled), captures the real `.m3u8` / `.mpd` / `.mp4` stream URL along with live
 * browser cookies/headers, and tears down the WebView cleanly in `finally`.
 *
 * Allows pasted webpage links and expired-link refreshes to feed straight into the built-in
 * HTTP/HLS/DASH download engines with zero `yt-dlp` or external plugin dependency.
 */
internal object HeadlessWebSniffer {
  private const val DEFAULT_TIMEOUT_MS = 15_000L
  private const val SETTLE_AFTER_HIT_MS = 1_800L
  private const val SCAN_INTERVAL_MS = 1_500L

  private val DIRECT_MEDIA_EXTS =
    setOf("mp4", "m4v", "webm", "mov", "mkv", "m4a", "mp3", "aac", "opus", "ogg", "flac")

  private val DOM_SCAN_JS =
    """
    (function(){
      try {
        var out = [];
        var seen = Object.create(null);
        function add(u){
          if (!u || typeof u !== 'string') return;
          u = u.trim();
          if (!/^https?:\/\//i.test(u) || seen[u]) return;
          seen[u] = 1;
          out.push(u);
        }
        var vids = document.querySelectorAll('video, source');
        for (var i = 0; i < vids.length; i++) {
          var el = vids[i];
          add(el.currentSrc);
          add(el.src);
          add(el.getAttribute && el.getAttribute('src'));
        }
        var metas = document.querySelectorAll('meta[property="og:video"], meta[property="og:video:url"], meta[property="og:video:secure_url"]');
        for (var m = 0; m < metas.length; m++) {
          add(metas[m].getAttribute('content'));
        }
        if (window.performance && performance.getEntriesByType) {
          var res = performance.getEntriesByType('resource');
          for (var r = 0; r < res.length; r++) {
            var n = res[r].name || '';
            if (/\.(m3u8|mpd|mp4|webm|m4v|m4a)(\?|$|#)/i.test(n)) add(n);
          }
        }
        return JSON.stringify({ title: document.title || '', urls: out.slice(0, 24) });
      } catch (e) {
        return JSON.stringify({ title: '', urls: [] });
      }
    })();
    """.trimIndent()

  data class ResolvedStream(
    val url: String,
    val title: String,
    val headers: Map<String, String>,
    val isManifest: Boolean,
    val isAudioOnly: Boolean,
  )

  private data class RankedCandidate(
    val url: String,
    val score: Int,
    val isManifest: Boolean,
    val isAudioOnly: Boolean,
    val headers: Map<String, String>,
  )

  @SuppressLint("SetJavaScriptEnabled")
  suspend fun resolve(
    context: Context,
    pageUrl: String,
    timeoutMs: Long = DEFAULT_TIMEOUT_MS,
  ): ResolvedStream? {
    val target = pageUrl.trim()
    if (!target.startsWith("http://", true) && !target.startsWith("https://", true)) return null

    var webView: WebView? = null
    val finished = CompletableDeferred<ResolvedStream?>()
    val settled = AtomicBoolean(false)
    val mainHandler = Handler(Looper.getMainLooper())
    var bestCandidate: RankedCandidate? = null
    val lock = Any()
    val currentPageUrlRef = AtomicReference(target)
    val pageTitleRef = AtomicReference("")
    val userAgentRef = AtomicReference("")
    var settleRunnable: Runnable? = null
    var scanJob: Job? = null

    fun buildHeaders(streamUrl: String, extra: Map<String, String> = emptyMap()): Map<String, String> {
      val map = LinkedHashMap<String, String>()
      val ua = userAgentRef.get().ifBlank { extra["User-Agent"].orEmpty() }
      if (ua.isNotBlank()) map["User-Agent"] = ua
      val ref = extra["Referer"]?.takeIf(String::isNotBlank) ?: currentPageUrlRef.get()
      if (ref.startsWith("http", true)) map["Referer"] = ref
      runCatching { Uri.parse(ref) }.getOrNull()?.let { uri ->
        val scheme = uri.scheme
        val host = uri.host
        if (!scheme.isNullOrBlank() && !host.isNullOrBlank()) {
          map["Origin"] = "$scheme://$host"
        }
      }
      runCatching { CookieManager.getInstance().getCookie(streamUrl) }
        .getOrNull()
        ?.takeIf(String::isNotBlank)
        ?.let { map["Cookie"] = it }
      return map
    }

    fun toResolved(c: RankedCandidate): ResolvedStream =
      ResolvedStream(
        url = c.url,
        title = pageTitleRef.get().trim().take(80),
        headers = c.headers,
        isManifest = c.isManifest,
        isAudioOnly = c.isAudioOnly,
      )

    fun consider(rawUrl: String, reqHeaders: Map<String, String> = emptyMap()) {
      if (finished.isCompleted) return
      val cleanUrl = rawUrl.trim()
      if (!cleanUrl.startsWith("http://", true) && !cleanUrl.startsWith("https://", true)) return
      if (MediaUrlClassifier.isTinyJunkMediaUrl(cleanUrl)) return
      val isManifest = MediaUrlClassifier.isManifestUrl(cleanUrl)
      val ext = cleanUrl.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
      if (!isManifest && ext !in DIRECT_MEDIA_EXTS) return

      val classified = MediaUrlClassifier.classify(cleanUrl)
      // Prefer full muxed streams and master playlists over video-only/audio-only variants.
      val isAudioOnly = classified.kind == MediaTrackKind.AUDIO_ONLY
      val baseScore =
        when {
          isManifest && (cleanUrl.contains("master", true) || cleanUrl.contains("playlist", true) || cleanUrl.contains("index", true)) -> 1_000
          isManifest && !isAudioOnly -> 850
          classified.kind == MediaTrackKind.PROGRESSIVE -> 700
          classified.kind == MediaTrackKind.VIDEO_ONLY -> 400
          else -> 200
        }
      val score = baseScore + classified.qualityScore.coerceIn(0, 2160) / 10
      val candidate =
        RankedCandidate(
          url = cleanUrl,
          score = score,
          isManifest = isManifest,
          isAudioOnly = isAudioOnly,
          headers = buildHeaders(cleanUrl, reqHeaders),
        )

      val shouldCompleteNow: Boolean
      synchronized(lock) {
        val current = bestCandidate
        if (current == null || candidate.score > current.score) {
          bestCandidate = candidate
        }
        shouldCompleteNow = (bestCandidate?.score ?: 0) >= 1_000
      }

      if (shouldCompleteNow && settled.compareAndSet(false, true)) {
        mainHandler.post {
          settleRunnable?.let(mainHandler::removeCallbacks)
          val winner = synchronized(lock) { bestCandidate }
          finished.complete(winner?.let(::toResolved))
        }
      } else if (!settled.get()) {
        mainHandler.post {
          if (settleRunnable == null && !finished.isCompleted) {
            val r = Runnable {
              if (settled.compareAndSet(false, true)) {
                val winner = synchronized(lock) { bestCandidate }
                finished.complete(winner?.let(::toResolved))
              }
            }
            settleRunnable = r
            mainHandler.postDelayed(r, SETTLE_AFTER_HIT_MS)
          }
        }
      }
    }

    return try {
      withContext(Dispatchers.Main.immediate) {
        val wv =
          runCatching {
            WebView(context.applicationContext).apply {
              visibility = View.GONE
              settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                mediaPlaybackRequiresUserGesture = false
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                loadsImagesAutomatically = false
                blockNetworkImage = true
                cacheMode = WebSettings.LOAD_DEFAULT
              }
              runCatching {
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
              }
              userAgentRef.set(settings.userAgentString.orEmpty())
              webChromeClient =
                object : WebChromeClient() {
                  override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) pageTitleRef.set(title)
                  }
                }
              webViewClient =
                object : WebViewClient() {
                  override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    if (!url.isNullOrBlank()) currentPageUrlRef.set(url)
                  }

                  override fun onPageFinished(view: WebView?, url: String?) {
                    if (!url.isNullOrBlank()) currentPageUrlRef.set(url)
                    view?.title?.takeIf(String::isNotBlank)?.let { pageTitleRef.set(it) }
                    runCatching {
                      view?.evaluateJavascript(DOM_SCAN_JS) { raw ->
                        parseDomScan(raw)?.let { (title, urls) ->
                          if (title.isNotBlank() && pageTitleRef.get().isBlank()) pageTitleRef.set(title)
                          urls.forEach { consider(it) }
                        }
                      }
                    }
                  }

                  override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                  ): WebResourceResponse? {
                    val req = request ?: return null
                    val reqUrl = req.url?.toString().orEmpty()
                    if (reqUrl.isBlank()) return null
                    if (BrowserAdBlocker.shouldBlockRequest(reqUrl, currentPageUrlRef.get(), enabled = true)) {
                      return WebResourceResponse("text/plain", "utf-8", 204, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                    consider(reqUrl, req.requestHeaders.orEmpty())
                    return null
                  }
                }
              loadUrl(target)
            }
          }.getOrNull() ?: return@withContext null

        webView = wv
        scanJob =
          launch {
            while (!finished.isCompleted) {
              delay(SCAN_INTERVAL_MS)
              if (finished.isCompleted) break
              runCatching {
                wv.evaluateJavascript(DOM_SCAN_JS) { raw ->
                  parseDomScan(raw)?.let { (title, urls) ->
                    if (title.isNotBlank() && pageTitleRef.get().isBlank()) pageTitleRef.set(title)
                    urls.forEach { consider(it) }
                  }
                }
              }
            }
          }

        withTimeoutOrNull(timeoutMs) { finished.await() }
          ?: synchronized(lock) { bestCandidate }?.let(::toResolved)
      }
    } finally {
      scanJob?.cancel()
      withContext(Dispatchers.Main.immediate) {
        settleRunnable?.let(mainHandler::removeCallbacks)
        webView?.let { wv ->
          runCatching {
            wv.stopLoading()
            wv.webChromeClient = null
            wv.webViewClient = WebViewClient()
            wv.loadUrl("about:blank")
            wv.destroy()
          }
        }
      }
    }
  }

  private fun parseDomScan(raw: String?): Pair<String, List<String>>? {
    if (raw.isNullOrBlank() || raw == "null") return null
    return runCatching {
      val decoded = JSONTokener(raw).nextValue() as? String ?: return@runCatching null
      val obj = JSONObject(decoded)
      val title = obj.optString("title")
      val arr = obj.optJSONArray("urls") ?: JSONArray()
      val urls = buildList {
        for (i in 0 until arr.length()) {
          val u = arr.optString(i)
          if (u.startsWith("http", true)) add(u)
        }
      }
      title to urls
    }.getOrNull()
  }
}
