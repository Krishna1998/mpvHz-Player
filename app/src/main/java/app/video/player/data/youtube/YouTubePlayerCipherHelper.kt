/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.data.youtube

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.util.Log
import android.util.LruCache
import android.webkit.WebSettings
import android.webkit.WebView
import app.video.player.network.awaitResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Fetches YouTube's active web player JS (`base.js`) to extract `signatureTimestamp` (`sts`)
 * and decipher `signatureCipher` / `cipher` stream URLs for authenticated `WEB` / `MWEB` / `TVHTML5`
 * InnerTube `/player` responses.
 */
class YouTubePlayerCipherHelper(
  private val okHttpClient: OkHttpClient,
  private val context: Context? = null,
) {
  companion object {
    private const val TAG = "YouTubePlayerCipher"
    private const val CACHE_TTL_MS = 30 * 60_000L
    private const val N_TRANSFORM_TIMEOUT_MS = 2_500L
    private const val WEB_UA =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val EMBED_JS_URL_REGEX = Regex(""""jsUrl"\s*:\s*"(/s/player/[^"]+\.js)"""")
    private val IFRAME_API_PLAYER_ID_REGEX = Regex("""youtube\.com/s/player/([0-9a-fA-F]+)/""")
    private val STS_REGEX = Regex("""signatureTimestamp\s*:\s*(\d{4,6})""")
    private val N_CALL_REGEX =
      Regex("""(?:\.get\("n"\)|String\.fromCharCode\(110\))\)\)&&\(b=([A-Za-z0-9_$]+)(?:\[(\d+)\])?\([A-Za-z0-9_$]+\)""")
    private val N_QUERY_PARAM_REGEX = Regex("""([?&]n=)([^&]+)""")

    private val SIG_FN_EXPR_REGEX =
      Regex(
        """(?:^|[;,\n\r\s])(?:var\s+)?[A-Za-z0-9_$]+\s*=\s*function\((\w+)\)\{\1=\1\.split\(["']{2}\);([\s\S]{10,700}?)return\s+\1\.join\(["']{2}\)\}""",
      )
    private val SIG_FN_DECL_REGEX =
      Regex(
        """function\s+[A-Za-z0-9_$]+\((\w+)\)\{\1=\1\.split\(["']{2}\);([\s\S]{10,700}?)return\s+\1\.join\(["']{2}\)\}""",
      )
    private val HELPER_CALL_REGEX =
      Regex("""([A-Za-z0-9_$]+)\.([A-Za-z0-9_$]+)\(\w+,(\d+)\)""")
  }

  enum class CipherOpKind {
    REVERSE,
    SPLICE,
    SWAP,
  }

  data class CipherStep(
    val kind: CipherOpKind,
    val arg: Int,
  )

  class PlayerData internal constructor(
    val signatureTimestamp: Int,
    val playerUrl: String,
    private val steps: List<CipherStep>,
    internal val nFuncJs: String? = null,
  ) {
    val canDecipher: Boolean get() = steps.isNotEmpty()
    val canTransformN: Boolean get() = !nFuncJs.isNullOrBlank()

    fun decipherSignature(sig: String): String {
      if (sig.isEmpty() || steps.isEmpty()) return sig
      val chars = sig.toMutableList()
      for (step in steps) {
        when (step.kind) {
          CipherOpKind.REVERSE -> chars.reverse()
          CipherOpKind.SPLICE -> {
            val count = step.arg.coerceIn(0, chars.size)
            if (count > 0) {
              chars.subList(0, count).clear()
            }
          }
          CipherOpKind.SWAP -> {
            if (chars.isNotEmpty()) {
              val idx = ((step.arg % chars.size) + chars.size) % chars.size
              val tmp = chars[0]
              chars[0] = chars[idx]
              chars[idx] = tmp
            }
          }
        }
      }
      return String(chars.toCharArray())
    }
  }

  private val mutex = Mutex()
  private val nMutex = Mutex()
  private val nCache = LruCache<String, String>(32)
  @Volatile private var cachedPlayerData: PlayerData? = null
  @Volatile private var cachedAtMs: Long = 0L

  fun invalidate() {
    cachedPlayerData = null
    cachedAtMs = 0L
    nCache.evictAll()
  }

  suspend fun getPlayerData(videoId: String): PlayerData? {
    val now = System.currentTimeMillis()
    val existing = cachedPlayerData
    if (existing != null && (now - cachedAtMs) < CACHE_TTL_MS) {
      return existing
    }

    return mutex.withLock {
      val recheckNow = System.currentTimeMillis()
      val recheckExisting = cachedPlayerData
      if (recheckExisting != null && (recheckNow - cachedAtMs) < CACHE_TTL_MS) {
        return@withLock recheckExisting
      }
      val fetched =
        try {
          fetchPlayerDataInternal(videoId)
        } catch (cancel: CancellationException) {
          throw cancel
        } catch (e: Throwable) {
          Log.w(TAG, "Failed fetching YouTube player JS data: ${e.message}")
          null
        }
      if (fetched != null) {
        cachedPlayerData = fetched
        cachedAtMs = System.currentTimeMillis()
      }
      fetched ?: cachedPlayerData
    }
  }

  /**
   * Resolves a stream format's playable URL and transforms its `n` query parameter if present.
   */
  suspend fun extractFormatUrlAsync(
    fmt: JsonObject,
    playerData: PlayerData?,
  ): String? {
    val base = extractFormatUrl(fmt, playerData) ?: return null
    if (playerData == null || !playerData.canTransformN) return base
    val match = N_QUERY_PARAM_REGEX.find(base) ?: return base
    val rawN = decodeUrlComponent(match.groupValues[2])
    if (rawN.isBlank()) return base
    val transformed = transformN(rawN, playerData) ?: return base
    val encodedN = URLEncoder.encode(transformed, StandardCharsets.UTF_8.name())
    return N_QUERY_PARAM_REGEX.replaceFirst(base, "${match.groupValues[1]}$encodedN")
  }

  @SuppressLint("SetJavaScriptEnabled")
  private suspend fun transformN(
    nValue: String,
    playerData: PlayerData,
  ): String? {
    val cacheKey = "${playerData.playerUrl}|$nValue"
    nCache.get(cacheKey)?.let { return it }
    val nFunc = playerData.nFuncJs ?: return null
    val appContext = context ?: return null

    return nMutex.withLock {
      nCache.get(cacheKey)?.let { return@withLock it }
      val result =
        try {
          withTimeout(N_TRANSFORM_TIMEOUT_MS) {
            withContext(Dispatchers.Main) {
              val wv =
                WebView(appContext).apply {
                  settings.apply {
                    javaScriptEnabled = true
                    blockNetworkLoads = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                  }
                }
              try {
                val escapedN =
                  nValue
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "")
                    .replace("\r", "")
                val script = "(function(){try{var _fn=$nFunc;var _r=_fn(\"$escapedN\");return (_r===undefined||_r===null)?'':String(_r);}catch(e){return '';}})()"
                suspendCancellableCoroutine<String?> { cont ->
                  wv.evaluateJavascript(script) { raw ->
                    if (!cont.isActive) return@evaluateJavascript
                    val parsed =
                      if (raw != null && raw.startsWith("\"") && raw.endsWith("\"")) {
                        runCatching { org.json.JSONTokener(raw).nextValue() as? String }.getOrNull()
                      } else {
                        raw
                      }
                    cont.resume(parsed?.takeIf { it.isNotBlank() && it != "null" && it != "undefined" })
                  }
                }
              } finally {
                runCatching {
                  wv.stopLoading()
                  wv.destroy()
                }
              }
            }
          }
        } catch (cancel: CancellationException) {
          throw cancel
        } catch (e: Throwable) {
          Log.w(TAG, "n-param transform failed: ${e.message}")
          null
        }
      if (!result.isNullOrBlank()) {
        nCache.put(cacheKey, result)
      }
      result
    }
  }
  /**
   * Resolves a stream format's playable URL directly from `url` or by deciphering `signatureCipher`/`cipher`.
   */
  fun extractFormatUrl(
    fmt: JsonObject,
    playerData: PlayerData?,
  ): String? {
    val direct = fmt["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    if (direct != null) return direct

    val cipherRaw =
      fmt["signatureCipher"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: fmt["cipher"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        ?: return null

    val params = parseQueryParams(cipherRaw)
    val baseUrl = params["url"]?.takeIf { it.isNotBlank() } ?: return null
    val encSig = params["s"]
    if (encSig.isNullOrBlank()) return baseUrl
    if (playerData == null || !playerData.canDecipher) return null

    val decipheredSig = playerData.decipherSignature(encSig)
    val sigParamName = params["sp"]?.takeIf { it.isNotBlank() } ?: "sig"
    val separator = if (baseUrl.contains('?')) '&' else '?'
    val encodedParam = URLEncoder.encode(sigParamName, StandardCharsets.UTF_8.name())
    val encodedSig = URLEncoder.encode(decipheredSig, StandardCharsets.UTF_8.name())
    return "$baseUrl$separator$encodedParam=$encodedSig"
  }

  private suspend fun fetchPlayerDataInternal(videoId: String): PlayerData? =
    withContext(Dispatchers.IO) {
      val playerPath = discoverPlayerPath(videoId) ?: return@withContext null
      val fullUrl =
        when {
          playerPath.startsWith("https://") -> playerPath
          playerPath.startsWith("//") -> "https:$playerPath"
          playerPath.startsWith("/") -> "https://www.youtube.com$playerPath"
          else -> "https://www.youtube.com/$playerPath"
        }

      val jsBody = fetchText(fullUrl) ?: return@withContext null
      val sts = STS_REGEX.find(jsBody)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@withContext null
      val steps = parseCipherSteps(jsBody)
      val nFuncJs = parseNFunctionCode(jsBody)
      PlayerData(
        signatureTimestamp = sts,
        playerUrl = fullUrl,
        steps = steps,
        nFuncJs = nFuncJs,
      )
    }

  private suspend fun discoverPlayerPath(videoId: String): String? {
    val iframeApi = fetchText("https://www.youtube.com/iframe_api")
    val playerId =
      iframeApi?.let { body ->
        IFRAME_API_PLAYER_ID_REGEX.find(body)?.groupValues?.getOrNull(1)
      }
    if (!playerId.isNullOrBlank()) {
      return "/s/player/$playerId/player_ias.vflset/en_US/base.js"
    }

    val embedHtml = fetchText("https://www.youtube.com/embed/$videoId") ?: return null
    val rawJsUrl = EMBED_JS_URL_REGEX.find(embedHtml)?.groupValues?.getOrNull(1) ?: return null
    return rawJsUrl.replace("\\/", "/")
  }

  private suspend fun fetchText(url: String): String? {
    val req =
      Request
        .Builder()
        .url(url)
        .header("User-Agent", WEB_UA)
        .header("Accept-Language", "en-US,en;q=0.9")
        .get()
        .build()
    return okHttpClient.newCall(req).awaitResponse().use { resp ->
      if (!resp.isSuccessful) null else resp.body.string()
    }
  }

  private fun parseCipherSteps(playerJs: String): List<CipherStep> {
    val body =
      SIG_FN_EXPR_REGEX.find(playerJs)?.groupValues?.getOrNull(2)
        ?: SIG_FN_DECL_REGEX.find(playerJs)?.groupValues?.getOrNull(2)
        ?: return emptyList()

    val calls = HELPER_CALL_REGEX.findAll(body).toList()
    if (calls.isEmpty()) return emptyList()

    val helperObjName = calls.first().groupValues[1]
    val escapedHelperName = Regex.escape(helperObjName)
    val helperRegex = Regex("""(?:var\s+)?$escapedHelperName\s*=\s*\{([\s\S]{10,700}?)\};""")
    val helperBlock = helperRegex.find(playerJs)?.groupValues?.getOrNull(1) ?: return emptyList()

    val methodKinds = mutableMapOf<String, CipherOpKind>()
    val methodRegex = Regex("""([A-Za-z0-9_$]+)\s*:\s*function\([^)]*\)\{([^}]*)\}""")
    methodRegex.findAll(helperBlock).forEach { match ->
      val methodName = match.groupValues[1]
      val methodBody = match.groupValues[2]
      val kind =
        when {
          methodBody.contains(".reverse(") -> CipherOpKind.REVERSE
          methodBody.contains(".splice(") -> CipherOpKind.SPLICE
          methodBody.contains(".length") || methodBody.contains("[0]") -> CipherOpKind.SWAP
          else -> null
        }
      if (kind != null) {
        methodKinds[methodName] = kind
      }
    }
    if (methodKinds.isEmpty()) return emptyList()

    val steps = mutableListOf<CipherStep>()
    for (call in calls) {
      if (call.groupValues[1] != helperObjName) continue
      val methodName = call.groupValues[2]
      val arg = call.groupValues[3].toIntOrNull() ?: 0
      val kind = methodKinds[methodName] ?: return emptyList()
      steps.add(CipherStep(kind = kind, arg = arg))
    }
    return steps
  }

  private fun parseNFunctionCode(playerJs: String): String? {
    val callMatch = N_CALL_REGEX.find(playerJs) ?: return null
    val rawName = callMatch.groupValues[1]
    val arrIndex = callMatch.groupValues.getOrNull(2)?.toIntOrNull()
    val fnName =
      if (arrIndex != null) {
        val arrRegex = Regex("""(?:var\s+)?${Regex.escape(rawName)}\s*=\s*\[([^\]]+)\]""")
        val items = arrRegex.find(playerJs)?.groupValues?.getOrNull(1)?.split(',')?.map { it.trim() }
        items?.getOrNull(arrIndex)?.takeIf { it.isNotBlank() } ?: return null
      } else {
        rawName
      }
    val escaped = Regex.escape(fnName)
    val exprRegex = Regex("""(?:^|[;,\n\r\s])(?:var\s+)?$escaped\s*=\s*(function\([^)]*\)\{)""")
    val declRegex = Regex("""function\s+$escaped\s*(\([^)]*\)\{)""")
    val (fnStartIdx, prefix) =
      exprRegex.find(playerJs)?.let { m ->
        (m.range.last) to "function${m.groupValues[1].removePrefix("function")}"
      }
        ?: declRegex.find(playerJs)?.let { m ->
          (m.range.last) to "function${m.groupValues[1]}"
        }
        ?: return null

    var depth = 1
    var i = fnStartIdx + 1
    var inSingle = false
    var inDouble = false
    var inBacktick = false
    var escapedChar = false
    val len = playerJs.length
    while (i < len && depth > 0) {
      val c = playerJs[i]
      if (escapedChar) {
        escapedChar = false
      } else if (c == '\\' && (inSingle || inDouble || inBacktick)) {
        escapedChar = true
      } else if (!inDouble && !inBacktick && c == '\'') {
        inSingle = !inSingle
      } else if (!inSingle && !inBacktick && c == '"') {
        inDouble = !inDouble
      } else if (!inSingle && !inDouble && c == '`') {
        inBacktick = !inBacktick
      } else if (!inSingle && !inDouble && !inBacktick) {
        if (c == '{') depth++
        else if (c == '}') depth--
      }
      i++
    }
    if (depth != 0) return null
    val bodyAndClose = playerJs.substring(fnStartIdx + 1, i)
    return "$prefix$bodyAndClose"
  }

  private fun parseQueryParams(raw: String): Map<String, String> {
    val result = linkedMapOf<String, String>()
    raw.split('&').forEach { part ->
      val eq = part.indexOf('=')
      if (eq > 0) {
        val key = decodeUrlComponent(part.substring(0, eq))
        val value = decodeUrlComponent(part.substring(eq + 1))
        if (key.isNotBlank()) {
          result[key] = value
        }
      }
    }
    return result
  }

  private fun decodeUrlComponent(raw: String): String =
    runCatching {
      URLDecoder.decode(raw, StandardCharsets.UTF_8.name())
    }.getOrDefault(raw)
}
