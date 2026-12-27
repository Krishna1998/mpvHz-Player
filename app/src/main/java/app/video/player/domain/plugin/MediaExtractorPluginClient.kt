/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.plugin

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Signature-verified Messenger IPC client for the optional companion Media Extractor Plugin APK.
 *
 * Security model:
 * - Only binds when the plugin package is installed AND its signing certificate SHA-256 matches
 *   this app's signing certificate SHA-256 (preventing fake/spoofed plugins).
 * - Uses timeouts and clean unbinding so a missing or crashed plugin never blocks the main app.
 */
class MediaExtractorPluginClient(
  private val context: Context,
) {
  private val _status = MutableStateFlow<PluginStatus>(PluginStatus.NotInstalled)
  val status: StateFlow<PluginStatus> = _status.asStateFlow()

  private val mainHandler = Handler(Looper.getMainLooper())
  private val activeProgressCallbacks = ConcurrentHashMap<String, (Int, String) -> Unit>()

  fun findInstalledPackage(): String? {
    val candidates =
      listOf(
        MediaExtractorPluginContract.PLUGIN_PACKAGE,
        MediaExtractorPluginContract.PLUGIN_PACKAGE_DEBUG,
      )
    return candidates.firstOrNull { pkg ->
      runCatching {
        context.packageManager.getPackageInfo(pkg, 0)
        true
      }.getOrDefault(false)
    }
  }

  fun isSignatureTrusted(pluginPackage: String): Boolean {
    val hostDigests = getCertDigests(context.packageName)
    val pluginDigests = getCertDigests(pluginPackage)
    if (hostDigests.isNotEmpty() && pluginDigests.isNotEmpty() && hostDigests.any { it in pluginDigests }) {
      return true
    }
    // CI debug/preview builds are signed with ephemeral runner debug keystores, so allow the
    // debug plugin package during local debug or beta/preview testing while keeping strict
    // SHA-256 verification enforced for all release plugins.
    return pluginPackage == MediaExtractorPluginContract.PLUGIN_PACKAGE_DEBUG &&
      (app.video.player.BuildConfig.DEBUG || app.video.player.BuildConfig.IS_PREVIEW_BUILD)
  }

  @Suppress("DEPRECATION")
  private fun getCertDigests(packageName: String): Set<String> =
    runCatching {
      val pm = context.packageManager
      val certs =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
          val signingInfo = info.signingInfo ?: return@runCatching emptySet()
          if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
          } else {
            signingInfo.signingCertificateHistory
          }
        } else {
          pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures.orEmpty()
        }
      certs.map { sig -> sha256Hex(sig.toByteArray()) }.toSet()
    }.getOrDefault(emptySet())

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }

  suspend fun refreshStatus(): PluginStatus =
    withContext(Dispatchers.IO) {
      val pkg = findInstalledPackage()
      if (pkg == null) {
        return@withContext PluginStatus.NotInstalled.also { _status.value = it }
      }
      if (!isSignatureTrusted(pkg)) {
        return@withContext PluginStatus.SignatureMismatch(pkg).also { _status.value = it }
      }
      val result = sendRequest(pkg, MediaExtractorPluginContract.MSG_GET_INFO, Bundle(), timeoutMs = 12_000L)
      val reply = result.bundle
      val resolved =
        if (reply != null && reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
          PluginStatus.Installed(
            packageName = pkg,
            pluginVersion = reply.getString(MediaExtractorPluginContract.KEY_PLUGIN_VERSION).orEmpty().ifBlank { "1.0" },
            ytdlpVersion = reply.getString(MediaExtractorPluginContract.KEY_YTDLP_VERSION).orEmpty().ifBlank { "bundled" },
            hasFfmpeg = reply.getBoolean(MediaExtractorPluginContract.KEY_HAS_FFMPEG, false),
          )
        } else {
          val reason =
            reply?.getString(MediaExtractorPluginContract.KEY_ERROR)?.takeIf { it.isNotBlank() }
              ?: result.errorReason
              ?: "Plugin did not respond"
          Log.e(TAG, "Plugin GET_INFO failed for $pkg: $reason")
          PluginStatus.Unresponsive(
            packageName = pkg,
            reason = reason,
          )
        }
      _status.value = resolved
      resolved
    }

  suspend fun resolve(
    url: String,
    cookiesTxt: String? = BrowserCookiesHelper.buildNetscapeCookiesTxt(url),
  ): Result<PluginResolvedMedia> =
    withContext(Dispatchers.IO) {
      val pkg = findInstalledPackage() ?: return@withContext Result.failure(IllegalStateException("Plugin not installed"))
      if (!isSignatureTrusted(pkg)) {
        return@withContext Result.failure(SecurityException("Plugin signature does not match HorizonPlayer"))
      }
      val args =
        Bundle().apply {
          putString(MediaExtractorPluginContract.KEY_URL, url)
          if (!cookiesTxt.isNullOrBlank()) {
            putString(MediaExtractorPluginContract.KEY_COOKIES_TXT, cookiesTxt)
          }
        }
      val result = sendRequest(pkg, MediaExtractorPluginContract.MSG_RESOLVE_URL, args, timeoutMs = 45_000L)
      val reply =
        result.bundle
          ?: return@withContext Result.failure(
            IllegalStateException(result.errorReason ?: "Plugin did not respond"),
          )
      if (!reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
        return@withContext Result.failure(
          IllegalStateException(reply.getString(MediaExtractorPluginContract.KEY_ERROR) ?: "Plugin extraction failed"),
        )
      }
      val streamUrl = reply.getString(MediaExtractorPluginContract.KEY_STREAM_URL).orEmpty()
      if (!streamUrl.startsWith("http", ignoreCase = true)) {
        return@withContext Result.failure(IllegalStateException("Plugin returned no playable URL"))
      }
      val audioUrl =
        reply.getString(MediaExtractorPluginContract.KEY_AUDIO_URL)
          ?.trim()
          ?.takeIf { it.startsWith("http", ignoreCase = true) && it != streamUrl }
      val headers = parseHeadersJson(reply.getString(MediaExtractorPluginContract.KEY_HEADERS_JSON))
      val qualities = parseQualitiesJson(reply.getString(MediaExtractorPluginContract.KEY_QUALITIES_JSON))
      Result.success(
        PluginResolvedMedia(
          streamUrl = streamUrl,
          title = reply.getString(MediaExtractorPluginContract.KEY_TITLE).orEmpty().ifBlank { "Video" },
          ext = reply.getString(MediaExtractorPluginContract.KEY_EXT).orEmpty().ifBlank { "mp4" },
          headers = headers,
          audioUrl = audioUrl,
          qualities = qualities,
        ),
      )
    }

  suspend fun download(
    url: String,
    outputDir: File,
    fileName: String? = null,
    formatSelector: String? = null,
    referer: String? = null,
    userAgent: String? = null,
    concurrentFragments: Int = 4,
    rateLimitKbps: Int = 0,
    cookiesTxt: String? = BrowserCookiesHelper.buildNetscapeCookiesTxt(url),
    onProgress: (progress: Int, statusLine: String) -> Unit = { _, _ -> },
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val pkg = findInstalledPackage() ?: return@withContext Result.failure(IllegalStateException("Plugin not installed"))
      if (!isSignatureTrusted(pkg)) {
        return@withContext Result.failure(SecurityException("Plugin signature does not match HorizonPlayer"))
      }
      val requestId = UUID.randomUUID().toString()
      val lastActivityMs = AtomicLong(System.currentTimeMillis())
      val lastPct = AtomicInteger(0)
      val stallReason = AtomicReference<String?>(null)
      activeProgressCallbacks[requestId] = { pct, statusLine ->
        lastActivityMs.set(System.currentTimeMillis())
        if (pct > lastPct.get()) lastPct.set(pct)
        onProgress(pct, statusLine)
      }
      try {
        val args =
          Bundle().apply {
            putString(MediaExtractorPluginContract.KEY_REQUEST_ID, requestId)
            putString(MediaExtractorPluginContract.KEY_URL, url)
            putString(MediaExtractorPluginContract.KEY_OUTPUT_DIR, outputDir.absolutePath)
            if (!fileName.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_FILE_NAME, fileName)
            if (!formatSelector.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_FORMAT_SELECTOR, formatSelector)
            if (!referer.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_REFERER, referer)
            if (!userAgent.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_USER_AGENT, userAgent)
            putInt(MediaExtractorPluginContract.KEY_CONCURRENT_FRAGMENTS, concurrentFragments.coerceIn(1, 16))
            if (rateLimitKbps > 0) putInt(MediaExtractorPluginContract.KEY_RATE_LIMIT_KBPS, rateLimitKbps)
            if (!cookiesTxt.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_COOKIES_TXT, cookiesTxt)
          }
        val result =
          coroutineScope {
            val ipcDeferred =
              async {
                sendRequest(
                  pluginPackage = pkg,
                  what = MediaExtractorPluginContract.MSG_DOWNLOAD,
                  args = args,
                  timeoutMs = 15 * 60_000L,
                  requestId = requestId,
                )
              }
            val watchdogJob =
              launch {
                while (ipcDeferred.isActive) {
                  delay(5_000L)
                  val idleMs = System.currentTimeMillis() - lastActivityMs.get()
                  val pct = lastPct.get()
                  if (pct <= 0 && idleMs > 90_000L) {
                    stallReason.set("Plugin stalled at 0% (no response from site). Try Refresh or Page.")
                    ipcDeferred.cancel()
                    break
                  }
                  if (pct > 0 && idleMs > 120_000L) {
                    stallReason.set("Plugin download stalled (no progress for 2 min). Try Refresh or Page.")
                    ipcDeferred.cancel()
                    break
                  }
                }
              }
            try {
              ipcDeferred.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
              val reason = stallReason.get()
              if (reason != null) {
                IpcResult(null, reason)
              } else {
                throw e
              }
            } finally {
              watchdogJob.cancel()
            }
          }
        val reply =
          result.bundle
            ?: return@withContext Result.failure(
              IllegalStateException(stallReason.get() ?: result.errorReason ?: "Plugin download timed out"),
            )
        if (!reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
          return@withContext Result.failure(
            IllegalStateException(reply.getString(MediaExtractorPluginContract.KEY_ERROR) ?: "Plugin download failed"),
          )
        }
        val pfd =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            reply.getParcelable(MediaExtractorPluginContract.KEY_OUTPUT_PFD, ParcelFileDescriptor::class.java)
          } else {
            @Suppress("DEPRECATION")
            reply.getParcelable(MediaExtractorPluginContract.KEY_OUTPUT_PFD)
          }
        if (pfd != null) {
          val rawName =
            reply.getString(MediaExtractorPluginContract.KEY_FILE_NAME)
              ?.takeIf { it.isNotBlank() }
              ?: fileName?.takeIf { it.isNotBlank() }
              ?: "video.mp4"
          val safeName = File(rawName).name.ifBlank { "video.mp4" }
          if (!outputDir.exists()) outputDir.mkdirs()
          val destFile = resolveUniqueFile(outputDir, safeName)
          val tempFile = File(outputDir, ".${destFile.name}.${System.currentTimeMillis()}.tmp")
          return@withContext runCatching {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
              tempFile.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
              }
            }
            if (tempFile.length() <= 0L) {
              error("Plugin returned empty output file")
            }
            if (!tempFile.renameTo(destFile)) {
              tempFile.copyTo(destFile, overwrite = true)
              tempFile.delete()
            }
            destFile
          }.onFailure {
            runCatching { tempFile.delete() }
          }
        }
        val path = reply.getString(MediaExtractorPluginContract.KEY_OUTPUT_PATH).orEmpty()
        val file = File(path)
        if (!file.isFile) {
          return@withContext Result.failure(IllegalStateException("Plugin output file missing"))
        }
        Result.success(file)
      } finally {
        activeProgressCallbacks.remove(requestId)
      }
    }

  suspend fun updateEngine(): Result<String> =
    withContext(Dispatchers.IO) {
      val pkg = findInstalledPackage() ?: return@withContext Result.failure(IllegalStateException("Plugin not installed"))
      if (!isSignatureTrusted(pkg)) {
        return@withContext Result.failure(SecurityException("Plugin signature does not match HorizonPlayer"))
      }
      val result = sendRequest(pkg, MediaExtractorPluginContract.MSG_UPDATE_ENGINE, Bundle(), timeoutMs = 120_000L)
      val reply = result.bundle
      if (reply == null) {
        val reason = result.errorReason ?: "Plugin update timed out"
        Log.e(TAG, "Plugin UPDATE_ENGINE failed for $pkg: $reason")
        return@withContext Result.failure(
          IllegalStateException("$reason. Enable Autostart & set Battery to No restrictions in Plugin App Info, then retry."),
        )
      }
      if (!reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
        val err = reply.getString(MediaExtractorPluginContract.KEY_ERROR) ?: "Update failed"
        Log.e(TAG, "Plugin UPDATE_ENGINE returned error for $pkg: $err")
        return@withContext Result.failure(IllegalStateException(err))
      }
      val version = reply.getString(MediaExtractorPluginContract.KEY_YTDLP_VERSION).orEmpty().ifBlank { "updated" }
      refreshStatus()
      Result.success(version)
    }

  private fun resolveUniqueFile(dir: File, name: String): File {
    val candidate = File(dir, name)
    if (!candidate.exists()) return candidate
    val dot = name.lastIndexOf('.')
    val base = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    for (i in 1..999) {
      val next = File(dir, "${base}_$i$ext")
      if (!next.exists()) return next
    }
    return File(dir, "${base}_${System.currentTimeMillis()}$ext")
  }

  private fun parseQualitiesJson(raw: String?): List<PluginQualityOption> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      val arr = org.json.JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val obj = arr.optJSONObject(i) ?: continue
          val url = obj.optString("url").trim()
          if (!url.startsWith("http", ignoreCase = true)) continue
          add(
            PluginQualityOption(
              label = obj.optString("label").ifBlank { "Video" },
              streamUrl = url,
              audioUrl = obj.optString("audio_url").takeIf { it.startsWith("http", true) },
              height = obj.optInt("height", 0),
              ext = obj.optString("ext").ifBlank { "mp4" },
              isAudioOnly = obj.optBoolean("audio_only", false),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun parseHeadersJson(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    return runCatching {
      val obj = JSONObject(raw)
      buildMap {
        val keys = obj.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = obj.optString(k)
          if (v.isNotBlank()) put(k, v)
        }
      }
    }.getOrDefault(emptyMap())
  }

  private data class IpcResult(
    val bundle: Bundle?,
    val errorReason: String? = null,
  )

  private suspend fun sendRequest(
    pluginPackage: String,
    what: Int,
    args: Bundle,
    timeoutMs: Long,
    requestId: String? = null,
  ): IpcResult {
    var failureReason: String? = null
    val bundle =
      withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine<Bundle?> { cont ->
          val intent =
            Intent(MediaExtractorPluginContract.PLUGIN_SERVICE_ACTION).apply {
              setPackage(pluginPackage)
              // Required so Android/MIUI can wake a service-only companion plugin APK from stopped state.
              addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            }

          var remoteMessenger: Messenger? = null
          var unbound = false

          lateinit var connection: ServiceConnection

          fun safeUnbind() {
            if (!unbound) {
              unbound = true
              runCatching { context.unbindService(connection) }
            }
          }

          fun failAndResume(reason: String) {
            if (failureReason == null) failureReason = reason
            Log.e(TAG, "IPC msg=$what pkg=$pluginPackage failed: $reason")
            safeUnbind()
            if (cont.isActive) cont.resume(null)
          }

          val replyMessenger =
            Messenger(
              object : Handler(mainHandler.looper) {
                override fun handleMessage(msg: Message) {
                  val data = msg.data ?: Bundle()
                  when (msg.what) {
                    MediaExtractorPluginContract.MSG_DOWNLOAD_PROGRESS -> {
                      val reqId = data.getString(MediaExtractorPluginContract.KEY_REQUEST_ID) ?: requestId
                      if (!reqId.isNullOrBlank()) {
                        val pct = data.getInt(MediaExtractorPluginContract.KEY_PROGRESS, 0)
                        val line = data.getString(MediaExtractorPluginContract.KEY_STATUS_LINE).orEmpty()
                        activeProgressCallbacks[reqId]?.invoke(pct, line)
                      }
                    }
                    MediaExtractorPluginContract.MSG_INFO_RESULT,
                    MediaExtractorPluginContract.MSG_RESOLVE_RESULT,
                    MediaExtractorPluginContract.MSG_DOWNLOAD_DONE,
                    MediaExtractorPluginContract.MSG_UPDATE_RESULT,
                    -> {
                      safeUnbind()
                      if (cont.isActive) cont.resume(data)
                    }
                  }
                }
              },
            )

          connection =
            object : ServiceConnection {
              override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) {
                  failAndResume("Service returned null binder")
                  return
                }
                val messenger = Messenger(service)
                remoteMessenger = messenger
                val msg =
                  Message.obtain(null, what).apply {
                    data = args
                    replyTo = replyMessenger
                  }
                runCatching { messenger.send(msg) }.onFailure { err ->
                  failAndResume("IPC send failed: ${err.message ?: err.javaClass.simpleName}")
                }
              }

              override fun onServiceDisconnected(name: ComponentName?) {
                remoteMessenger = null
                failAndResume("Plugin service disconnected")
              }

              override fun onNullBinding(name: ComponentName?) {
                failAndResume("Plugin rejected binding (null binder)")
              }

              override fun onBindingDied(name: ComponentName?) {
                remoteMessenger = null
                failAndResume("Plugin process stopped unexpectedly")
              }
            }

          cont.invokeOnCancellation {
            if (!requestId.isNullOrBlank()) {
              runCatching {
                remoteMessenger?.send(
                  Message.obtain(null, MediaExtractorPluginContract.MSG_CANCEL_DOWNLOAD).apply {
                    data = Bundle().apply { putString(MediaExtractorPluginContract.KEY_REQUEST_ID, requestId) }
                  },
                )
              }
            }
            safeUnbind()
          }

          val bound =
            runCatching {
              context.bindService(intent, connection, Context.BIND_AUTO_CREATE)
            }.getOrElse { err ->
              failAndResume("bindService threw ${err.message ?: err.javaClass.simpleName}")
              return@suspendCancellableCoroutine
            }
          if (!bound) {
            failAndResume("Android blocked binding to plugin service")
          }
        }
      }
    return if (bundle != null) {
      IpcResult(bundle)
    } else {
      IpcResult(null, failureReason ?: "Timed out waiting for plugin response")
    }
  }

  companion object {
    private const val TAG = "MediaExtractorPlugin"
  }
}
