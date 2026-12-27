/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package video.music.player.mediaplugin

import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import java.security.MessageDigest
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Companion APK IPC service mirroring HorizonPlayer's `MediaExtractorPluginContract`.
 * Bundles yt-dlp + FFmpeg inside its own `jniLibs` so Android 10–16 executes binaries cleanly
 * without adding any weight to the main HorizonPlayer APK.
 */
class MediaExtractorPluginService : Service() {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val activeJobs = ConcurrentHashMap<String, Boolean>()
  @Volatile private var engineInitialized = false
  @Volatile private var hasFfmpeg = false

  private val messenger =
    Messenger(
      object : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
          val replyTo = msg.replyTo ?: return
          if (!isCallerTrusted(msg.sendingUid)) {
            Log.e(TAG, "Rejected untrusted caller uid=${msg.sendingUid} packages=${packageManager.getPackagesForUid(msg.sendingUid)?.joinToString()}")
            val err = Bundle().apply {
              putBoolean(KEY_OK, false)
              putString(KEY_ERROR, "Untrusted caller signature")
            }
            val resultWhat =
              when (msg.what) {
                MSG_GET_INFO -> MSG_INFO_RESULT
                MSG_RESOLVE_URL -> MSG_RESOLVE_RESULT
                MSG_DOWNLOAD -> MSG_DOWNLOAD_DONE
                MSG_UPDATE_ENGINE -> MSG_UPDATE_RESULT
                else -> return
              }
            sendReply(replyTo, resultWhat, err)
            return
          }
          val args = msg.data ?: Bundle()
          when (msg.what) {
            MSG_GET_INFO -> scope.launch { handleGetInfo(replyTo) }
            MSG_RESOLVE_URL -> scope.launch { handleResolve(args, replyTo) }
            MSG_DOWNLOAD -> scope.launch { handleDownload(args, replyTo) }
            MSG_CANCEL_DOWNLOAD -> {
              val reqId = args.getString(KEY_REQUEST_ID).orEmpty()
              if (reqId.isNotBlank()) {
                activeJobs[reqId] = false
                runCatching { YoutubeDL.getInstance().destroyProcessById(reqId) }
              }
            }
            MSG_UPDATE_ENGINE -> scope.launch { handleUpdate(replyTo) }
          }
        }
      },
    )

  override fun onBind(intent: Intent?): IBinder = messenger.binder

  override fun onDestroy() {
    super.onDestroy()
    scope.cancel()
  }

  private fun ensureInitialized() {
    if (engineInitialized) return
    synchronized(this) {
      if (engineInitialized) return
      YoutubeDL.getInstance().init(applicationContext)
      hasFfmpeg = runCatching {
        FFmpeg.getInstance().init(applicationContext)
        true
      }.getOrDefault(false)
      engineInitialized = true
    }
  }

  private fun handleGetInfo(replyTo: Messenger) {
    val bundle = Bundle()
    runCatching {
      ensureInitialized()
      val ytdlpVer = runCatching { YoutubeDL.getInstance().version(applicationContext) }.getOrNull().orEmpty()
      val pkgVer = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull().orEmpty()
      bundle.putBoolean(KEY_OK, true)
      bundle.putString(KEY_PLUGIN_VERSION, pkgVer.ifBlank { "1.0.0" })
      bundle.putString(KEY_YTDLP_VERSION, ytdlpVer.ifBlank { "bundled" })
      bundle.putBoolean(KEY_HAS_FFMPEG, hasFfmpeg)
    }.onFailure { err ->
      Log.e(TAG, "GET_INFO failed", err)
      bundle.putBoolean(KEY_OK, false)
      bundle.putString(KEY_ERROR, err.message ?: "Initialization failed")
    }
    sendReply(replyTo, MSG_INFO_RESULT, bundle)
  }

  private fun writeTempCookiesFile(cookiesTxt: String?, tag: String): File? {
    if (cookiesTxt.isNullOrBlank()) return null
    val safeTag = tag.replace(Regex("""[^A-Za-z0-9_-]"""), "_").take(40).ifBlank { "req" }
    return runCatching {
      File(cacheDir, "cookies_${safeTag}_${System.nanoTime()}.txt").apply {
        writeText(cookiesTxt, Charsets.UTF_8)
      }
    }.getOrNull()
  }

  private fun handleResolve(args: Bundle, replyTo: Messenger) {
    val url = args.getString(KEY_URL).orEmpty().trim()
    val cookiesFile = writeTempCookiesFile(args.getString(KEY_COOKIES_TXT), "resolve")
    val bundle = Bundle()
    try {
      ensureInitialized()
      val request =
        YoutubeDLRequest(url).apply {
          addOption("--no-playlist")
          addOption("--socket-timeout", "15")
          addOption("--retries", "3")
          addOption("--extractor-retries", "2")
          addOption("--geo-bypass")
          if (cookiesFile != null) {
            addOption("--cookies", cookiesFile.absolutePath)
          }
        }
      val info = YoutubeDL.getInstance().getInfo(request)
      val formats = info.formats.orEmpty()
      val httpFormats = formats.filter { !it.url.isNullOrBlank() && it.url!!.startsWith("http", ignoreCase = true) }
      val bestCombined =
        httpFormats
          .filter { it.vcodec != null && it.vcodec != "none" && it.acodec != null && it.acodec != "none" }
          .maxByOrNull { (it.height ?: 0) * 10 + if (it.ext == "mp4") 2 else 0 }
      val bestImplicitCombined =
        httpFormats
          .filter { it.vcodec == null && it.acodec == null && (it.ext == "mp4" || it.ext == "m3u8" || it.ext == "mpd") }
          .maxByOrNull { (it.height ?: 0) * 10 + if (it.ext == "mp4") 2 else 0 }
      val bestVideoOnly =
        httpFormats
          .filter { it.vcodec != null && it.vcodec != "none" && (it.acodec == null || it.acodec == "none") }
          .maxByOrNull {
            val isAvc = it.vcodec?.startsWith("avc", ignoreCase = true) == true || it.vcodec?.contains("h264", ignoreCase = true) == true
            (it.height ?: 0) * 10 + (if (it.ext == "mp4") 3 else 0) + (if (isAvc) 2 else 0)
          }
      val bestAudioOnly =
        httpFormats
          .filter { it.vcodec == "none" && it.acodec != null && it.acodec != "none" }
          .maxByOrNull {
            val isM4a = it.ext == "m4a" || it.ext == "mp4" || it.acodec?.contains("mp4a", ignoreCase = true) == true
            if (isM4a) 10 else 1
          }
      val chosenVideo = bestCombined ?: bestImplicitCombined ?: bestVideoOnly
      val bestUrl =
        chosenVideo?.url?.takeIf { it.startsWith("http", ignoreCase = true) }
          ?: info.url?.takeIf { it.startsWith("http", ignoreCase = true) }
          ?: httpFormats.firstOrNull()?.url
          ?: error("No playable stream found")
      val pairedAudioUrl =
        if (bestCombined == null && bestImplicitCombined == null && bestVideoOnly != null) {
          bestAudioOnly?.url?.takeIf { it.startsWith("http", ignoreCase = true) && it != bestUrl }
        } else {
          null
        }
      val headersJson = JSONObject()
      info.httpHeaders?.forEach { (k, v) -> headersJson.put(k, v) }
      if (!headersJson.has("Referer") && !headersJson.has("referer") && url.startsWith("http", ignoreCase = true)) {
        headersJson.put("Referer", url)
      }
      val qualitiesArr = org.json.JSONArray()
      val seenQualityLabels = HashSet<String>()
      val bestAudioUrlForMux =
        bestAudioOnly?.url?.takeIf { it.startsWith("http", ignoreCase = true) }
      val heightResRe = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
      val dimResRe = Regex("""(\d{3,4})x(\d{3,4})""", RegexOption.IGNORE_CASE)
      fun inferFormatHeight(fmt: com.yausername.youtubedl_android.mapper.VideoFormat): Int {
        fmt.height?.takeIf { it in 144..4320 }?.let { return it }
        val meta = "${fmt.formatNote.orEmpty()} ${fmt.format.orEmpty()} ${fmt.formatId.orEmpty()} ${fmt.url.orEmpty()}"
        heightResRe.find(meta)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 144..4320 }?.let { return it }
        dimResRe.find(meta)?.let { m ->
          val w = m.groupValues[1].toIntOrNull() ?: 0
          val h = m.groupValues[2].toIntOrNull() ?: 0
          minOf(w, h).takeIf { it in 144..4320 }?.let { return it }
        }
        return 0
      }

      // Build deduplicated quality choices (highest -> lowest) + Audio only for pre-stream & download pickers.
      val allVideoCandidates =
        (
          httpFormats.filter { it.vcodec != null && it.vcodec != "none" && it.acodec != null && it.acodec != "none" } +
            httpFormats.filter { it.vcodec == null && it.acodec == null && (it.ext == "mp4" || it.ext == "m3u8" || it.ext == "mpd") } +
            httpFormats.filter { it.vcodec != null && it.vcodec != "none" && (it.acodec == null || it.acodec == "none") }
        ).sortedWith(
          compareByDescending<com.yausername.youtubedl_android.mapper.VideoFormat> { inferFormatHeight(it) }
            .thenByDescending { it.vcodec != null && it.vcodec != "none" && it.acodec != null && it.acodec != "none" }
            .thenByDescending { it.ext == "mp4" },
        )
      allVideoCandidates.forEach { fmt ->
        val fmtUrl = fmt.url?.takeIf { it.startsWith("http", ignoreCase = true) } ?: return@forEach
        val h = inferFormatHeight(fmt)
        val extName =
          when {
            fmtUrl.contains(".m3u8", true) -> "HLS"
            fmtUrl.contains(".mpd", true) -> "DASH"
            else -> fmt.ext.orEmpty().uppercase().ifBlank { "MP4" }
          }
        val isSplit = fmt.vcodec != null && fmt.vcodec != "none" && (fmt.acodec == null || fmt.acodec == "none")
        if (isSplit && bestAudioUrlForMux == null) return@forEach
        val resLabel = if (h > 0) "${h}p" else extName
        val key = if (h > 0) "${h}p" else "$extName-${fmt.formatId.orEmpty()}"
        if (!seenQualityLabels.add(key)) return@forEach
        qualitiesArr.put(
          JSONObject().apply {
            put("label", if (h > 0) "$resLabel · $extName${if (isSplit) " (V+A)" else ""}" else "$extName · ${fmt.formatNote.orEmpty().ifBlank { "Stream" }}")
            put("url", fmtUrl)
            if (isSplit && bestAudioUrlForMux != null && bestAudioUrlForMux != fmtUrl) {
              put("audio_url", bestAudioUrlForMux)
            }
            put("height", h)
            put("ext", fmt.ext.orEmpty().ifBlank { "mp4" })
            put("audio_only", false)
          },
        )
      }
      if (bestAudioUrlForMux != null) {
        qualitiesArr.put(
          JSONObject().apply {
            put("label", "Audio only · ${(bestAudioOnly?.ext ?: "m4a").uppercase()}")
            put("url", bestAudioUrlForMux)
            put("height", 0)
            put("ext", bestAudioOnly?.ext.orEmpty().ifBlank { "m4a" })
            put("audio_only", true)
          },
        )
      }
      bundle.putBoolean(KEY_OK, true)
      bundle.putString(KEY_STREAM_URL, bestUrl)
      if (!pairedAudioUrl.isNullOrBlank()) {
        bundle.putString(KEY_AUDIO_URL, pairedAudioUrl)
      }
      if (qualitiesArr.length() > 0) {
        bundle.putString(KEY_QUALITIES_JSON, qualitiesArr.toString())
      }
      bundle.putString(KEY_TITLE, info.title.orEmpty().ifBlank { "Video" })
      bundle.putString(KEY_EXT, chosenVideo?.ext ?: info.ext.orEmpty().ifBlank { "mp4" })
      bundle.putString(KEY_HEADERS_JSON, headersJson.toString())
    } catch (err: Throwable) {
      Log.e(TAG, "RESOLVE_URL failed for $url", err)
      bundle.putBoolean(KEY_OK, false)
      bundle.putString(KEY_ERROR, err.message ?: "Extraction failed")
    } finally {
      runCatching { cookiesFile?.delete() }
      sendReply(replyTo, MSG_RESOLVE_RESULT, bundle)
    }
  }

  private fun cleanupStaleDownloads(root: File) {
    val cutoffMs = System.currentTimeMillis() - 30 * 60_000L
    root.listFiles()?.forEach { entry ->
      if (entry.lastModified() < cutoffMs) {
        runCatching { entry.deleteRecursively() }
      }
    }
  }

  private fun handleDownload(args: Bundle, replyTo: Messenger) {
    val reqId = args.getString(KEY_REQUEST_ID).orEmpty().ifBlank { System.currentTimeMillis().toString() }
    val safeReqId = reqId.replace(Regex("""[^A-Za-z0-9_-]"""), "_").take(64).ifBlank { "job" }
    val url = args.getString(KEY_URL).orEmpty().trim()
    val fileName = File(args.getString(KEY_FILE_NAME).orEmpty().trim()).name
    val formatSelector = args.getString(KEY_FORMAT_SELECTOR).orEmpty().trim()
    val referer = args.getString(KEY_REFERER).orEmpty().trim()
    val userAgent = args.getString(KEY_USER_AGENT).orEmpty().trim()
    val concurrentFragments = args.getInt(KEY_CONCURRENT_FRAGMENTS, 4).coerceIn(1, 16)
    val rateLimitKbps = args.getInt(KEY_RATE_LIMIT_KBPS, 0).coerceAtLeast(0)
    val downloadsRoot = File(cacheDir, "downloads")
    val jobDir = File(downloadsRoot, safeReqId)
    val bundle = Bundle()
    var outputPfd: ParcelFileDescriptor? = null
    val cookiesFile = writeTempCookiesFile(args.getString(KEY_COOKIES_TXT), safeReqId)
    activeJobs[reqId] = true

    try {
      ensureInitialized()
      if (!downloadsRoot.exists()) downloadsRoot.mkdirs()
      cleanupStaleDownloads(downloadsRoot)
      // Always download inside the plugin's own private sandbox cache to avoid Android 10–16
      // Scoped Storage EPERM errors when writing to the host app's shared storage folders.
      if (jobDir.exists()) jobDir.deleteRecursively()
      jobDir.mkdirs()
      val template =
        if (fileName.isNotBlank()) {
          File(jobDir, "${fileName.substringBeforeLast('.')}.%(ext)s").absolutePath
        } else {
          File(jobDir, "%(title).72s.%(ext)s").absolutePath
        }
      val request =
        YoutubeDLRequest(url).apply {
          addOption("-o", template)
          addOption("--no-mtime")
          addOption("--no-playlist")
          addOption("--socket-timeout", "15")
          addOption("--retries", "3")
          addOption("--fragment-retries", "3")
          addOption("--extractor-retries", "2")
          addOption("--concurrent-fragments", concurrentFragments.toString())
          if (rateLimitKbps > 0) {
            addOption("--limit-rate", "${rateLimitKbps}K")
          }
          addOption("--geo-bypass")
          if (cookiesFile != null) {
            addOption("--cookies", cookiesFile.absolutePath)
          }
          if (referer.startsWith("http", ignoreCase = true)) {
            addOption("--referer", referer)
          }
          if (userAgent.isNotBlank()) {
            addOption("--user-agent", userAgent)
          }
          val effectiveFormat =
            when {
              formatSelector.equals("best", ignoreCase = true) || formatSelector.isBlank() ->
                if (hasFfmpeg) "bv*[ext=mp4]+ba[ext=m4a]/bv*+ba/b[ext=mp4]/b"
                else "b[ext=mp4]/b[vcodec!=none][acodec!=none]/b"
              else -> formatSelector
            }
          addOption("-f", effectiveFormat)
          if (hasFfmpeg) {
            addOption("--merge-output-format", "mp4")
          }
        }
      YoutubeDL.getInstance().execute(request, processId = reqId) { progress, _, line ->
        val progBundle =
          Bundle().apply {
            putString(KEY_REQUEST_ID, reqId)
            putInt(KEY_PROGRESS, progress.toInt().coerceIn(0, 100))
            putString(KEY_STATUS_LINE, line.orEmpty())
          }
        sendReply(replyTo, MSG_DOWNLOAD_PROGRESS, progBundle)
      }
      val latestFile =
        jobDir.listFiles()
          ?.filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.endsWith(".tmp") }
          ?.maxByOrNull { it.lastModified() }
          ?: error("Output file not found")
      outputPfd = ParcelFileDescriptor.open(latestFile, ParcelFileDescriptor.MODE_READ_ONLY)
      bundle.putBoolean(KEY_OK, true)
      bundle.putString(KEY_OUTPUT_PATH, latestFile.absolutePath)
      bundle.putString(KEY_FILE_NAME, latestFile.name)
      bundle.putParcelable(KEY_OUTPUT_PFD, outputPfd)
    } catch (err: Throwable) {
      Log.e(TAG, "DOWNLOAD failed for $url", err)
      val rawMsg = err.message ?: "Download failed"
      val conciseError =
        rawMsg
          .lineSequence()
          .map { it.trim() }
          .firstOrNull { it.startsWith("ERROR:", ignoreCase = true) }
          ?: rawMsg.lineSequence().map { it.trim() }.filter { !it.startsWith("WARNING:", ignoreCase = true) && it.isNotBlank() }.firstOrNull()
          ?: rawMsg
      bundle.putBoolean(KEY_OK, false)
      bundle.putString(KEY_ERROR, conciseError)
    } finally {
      activeJobs.remove(reqId)
      runCatching { cookiesFile?.delete() }
      sendReply(replyTo, MSG_DOWNLOAD_DONE, bundle)
      runCatching { outputPfd?.close() }
      runCatching { jobDir.deleteRecursively() }
    }
  }

  private fun handleUpdate(replyTo: Messenger) {
    val bundle = Bundle()
    runCatching {
      ensureInitialized()
      val status = YoutubeDL.getInstance().updateYoutubeDL(applicationContext)
      val ver = runCatching { YoutubeDL.getInstance().version(applicationContext) }.getOrNull().orEmpty()
      bundle.putBoolean(KEY_OK, true)
      bundle.putString(KEY_YTDLP_VERSION, ver.ifBlank { status?.name ?: "updated" })
    }.onFailure { err ->
      Log.e(TAG, "UPDATE_ENGINE failed", err)
      bundle.putBoolean(KEY_OK, false)
      bundle.putString(KEY_ERROR, err.message ?: "Update failed")
    }
    sendReply(replyTo, MSG_UPDATE_RESULT, bundle)
  }

  private fun isCallerTrusted(callingUid: Int): Boolean {
    if (callingUid == Process.myUid()) return true
    val callerPackages = packageManager.getPackagesForUid(callingUid).orEmpty()
    if (callerPackages.isEmpty()) return false
    val ownDigests = getCertDigests(packageName)
    if (ownDigests.isNotEmpty() && callerPackages.any { pkg -> getCertDigests(pkg).any { it in ownDigests } }) {
      return true
    }
    // Allow HorizonPlayer debug/preview builds to bind to the debug plugin APK even when
    // CI signed each run with a fresh ephemeral debug keystore.
    if (packageName.endsWith(".debug")) {
      return callerPackages.any { pkg ->
        pkg == "video.music.player" || pkg == "video.music.player.debug" || pkg == "video.music.player.beta"
      }
    }
    return false
  }

  @Suppress("DEPRECATION")
  private fun getCertDigests(pkgName: String): Set<String> =
    runCatching {
      val certs =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val info = packageManager.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
          val signingInfo = info.signingInfo ?: return@runCatching emptySet()
          if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
          } else {
            signingInfo.signingCertificateHistory
          }
        } else {
          packageManager.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES).signatures.orEmpty()
        }
      certs.map { sig ->
        MessageDigest.getInstance("SHA-256")
          .digest(sig.toByteArray())
          .joinToString("") { "%02x".format(it) }
      }.toSet()
    }.getOrDefault(emptySet())

  private fun sendReply(replyTo: Messenger, what: Int, data: Bundle) {
    runCatching {
      replyTo.send(Message.obtain(null, what).apply { this.data = data })
    }
  }

  companion object {
    private const val TAG = "MediaPluginService"
    private const val MSG_GET_INFO = 1
    private const val MSG_INFO_RESULT = 2
    private const val MSG_RESOLVE_URL = 10
    private const val MSG_RESOLVE_RESULT = 11
    private const val MSG_DOWNLOAD = 20
    private const val MSG_DOWNLOAD_PROGRESS = 21
    private const val MSG_DOWNLOAD_DONE = 22
    private const val MSG_CANCEL_DOWNLOAD = 23
    private const val MSG_UPDATE_ENGINE = 30
    private const val MSG_UPDATE_RESULT = 31

    private const val KEY_REQUEST_ID = "request_id"
    private const val KEY_URL = "url"
    private const val KEY_COOKIES_TXT = "cookies_txt"
    private const val KEY_OUTPUT_DIR = "output_dir"
    private const val KEY_FILE_NAME = "file_name"
    private const val KEY_FORMAT_SELECTOR = "format_selector"
    private const val KEY_REFERER = "referer"
    private const val KEY_USER_AGENT = "user_agent"
    private const val KEY_CONCURRENT_FRAGMENTS = "concurrent_fragments"
    private const val KEY_RATE_LIMIT_KBPS = "rate_limit_kbps"
    private const val KEY_OK = "ok"
    private const val KEY_ERROR = "error"
    private const val KEY_PLUGIN_VERSION = "plugin_version"
    private const val KEY_YTDLP_VERSION = "ytdlp_version"
    private const val KEY_HAS_FFMPEG = "has_ffmpeg"
    private const val KEY_TITLE = "title"
    private const val KEY_STREAM_URL = "stream_url"
    private const val KEY_AUDIO_URL = "audio_url"
    private const val KEY_QUALITIES_JSON = "qualities_json"
    private const val KEY_EXT = "ext"
    private const val KEY_HEADERS_JSON = "headers_json"
    private const val KEY_OUTPUT_PATH = "output_path"
    private const val KEY_OUTPUT_PFD = "output_pfd"
    private const val KEY_PROGRESS = "progress"
    private const val KEY_STATUS_LINE = "status_line"
  }
}
