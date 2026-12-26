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
import android.util.Log
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
      val reply = sendRequest(pkg, MediaExtractorPluginContract.MSG_GET_INFO, Bundle(), timeoutMs = 8_000L)
      val resolved =
        if (reply != null && reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
          PluginStatus.Installed(
            packageName = pkg,
            pluginVersion = reply.getString(MediaExtractorPluginContract.KEY_PLUGIN_VERSION).orEmpty().ifBlank { "1.0" },
            ytdlpVersion = reply.getString(MediaExtractorPluginContract.KEY_YTDLP_VERSION).orEmpty().ifBlank { "bundled" },
            hasFfmpeg = reply.getBoolean(MediaExtractorPluginContract.KEY_HAS_FFMPEG, false),
          )
        } else {
          PluginStatus.Installed(
            packageName = pkg,
            pluginVersion = "installed",
            ytdlpVersion = "unknown",
            hasFfmpeg = false,
          )
        }
      _status.value = resolved
      resolved
    }

  suspend fun resolve(url: String): Result<PluginResolvedMedia> =
    withContext(Dispatchers.IO) {
      val pkg = findInstalledPackage() ?: return@withContext Result.failure(IllegalStateException("Plugin not installed"))
      if (!isSignatureTrusted(pkg)) {
        return@withContext Result.failure(SecurityException("Plugin signature does not match HorizonPlayer"))
      }
      val args = Bundle().apply { putString(MediaExtractorPluginContract.KEY_URL, url) }
      val reply =
        sendRequest(pkg, MediaExtractorPluginContract.MSG_RESOLVE_URL, args, timeoutMs = 45_000L)
          ?: return@withContext Result.failure(IllegalStateException("Plugin did not respond"))
      if (!reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
        return@withContext Result.failure(
          IllegalStateException(reply.getString(MediaExtractorPluginContract.KEY_ERROR) ?: "Plugin extraction failed"),
        )
      }
      val streamUrl = reply.getString(MediaExtractorPluginContract.KEY_STREAM_URL).orEmpty()
      if (!streamUrl.startsWith("http", ignoreCase = true)) {
        return@withContext Result.failure(IllegalStateException("Plugin returned no playable URL"))
      }
      val headers = parseHeadersJson(reply.getString(MediaExtractorPluginContract.KEY_HEADERS_JSON))
      Result.success(
        PluginResolvedMedia(
          streamUrl = streamUrl,
          title = reply.getString(MediaExtractorPluginContract.KEY_TITLE).orEmpty().ifBlank { "Video" },
          ext = reply.getString(MediaExtractorPluginContract.KEY_EXT).orEmpty().ifBlank { "mp4" },
          headers = headers,
        ),
      )
    }

  suspend fun download(
    url: String,
    outputDir: File,
    fileName: String? = null,
    formatSelector: String? = null,
    onProgress: (progress: Int, statusLine: String) -> Unit = { _, _ -> },
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val pkg = findInstalledPackage() ?: return@withContext Result.failure(IllegalStateException("Plugin not installed"))
      if (!isSignatureTrusted(pkg)) {
        return@withContext Result.failure(SecurityException("Plugin signature does not match HorizonPlayer"))
      }
      val requestId = UUID.randomUUID().toString()
      activeProgressCallbacks[requestId] = onProgress
      try {
        val args =
          Bundle().apply {
            putString(MediaExtractorPluginContract.KEY_REQUEST_ID, requestId)
            putString(MediaExtractorPluginContract.KEY_URL, url)
            putString(MediaExtractorPluginContract.KEY_OUTPUT_DIR, outputDir.absolutePath)
            if (!fileName.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_FILE_NAME, fileName)
            if (!formatSelector.isNullOrBlank()) putString(MediaExtractorPluginContract.KEY_FORMAT_SELECTOR, formatSelector)
          }
        val reply =
          sendRequest(
            pluginPackage = pkg,
            what = MediaExtractorPluginContract.MSG_DOWNLOAD,
            args = args,
            timeoutMs = 15 * 60_000L,
            requestId = requestId,
          ) ?: return@withContext Result.failure(IllegalStateException("Plugin download timed out"))
        if (!reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
          return@withContext Result.failure(
            IllegalStateException(reply.getString(MediaExtractorPluginContract.KEY_ERROR) ?: "Plugin download failed"),
          )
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
      val reply =
        sendRequest(pkg, MediaExtractorPluginContract.MSG_UPDATE_ENGINE, Bundle(), timeoutMs = 120_000L)
          ?: return@withContext Result.failure(IllegalStateException("Plugin update timed out"))
      if (!reply.getBoolean(MediaExtractorPluginContract.KEY_OK, false)) {
        return@withContext Result.failure(
          IllegalStateException(reply.getString(MediaExtractorPluginContract.KEY_ERROR) ?: "Update failed"),
        )
      }
      val version = reply.getString(MediaExtractorPluginContract.KEY_YTDLP_VERSION).orEmpty().ifBlank { "updated" }
      refreshStatus()
      Result.success(version)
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

  private suspend fun sendRequest(
    pluginPackage: String,
    what: Int,
    args: Bundle,
    timeoutMs: Long,
    requestId: String? = null,
  ): Bundle? =
    withTimeoutOrNull(timeoutMs) {
      suspendCancellableCoroutine<Bundle?> { cont ->
        val intent =
          Intent(MediaExtractorPluginContract.PLUGIN_SERVICE_ACTION).apply {
            setPackage(pluginPackage)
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
                safeUnbind()
                if (cont.isActive) cont.resume(null)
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
                Log.w(TAG, "Failed to send IPC message $what", err)
                safeUnbind()
                if (cont.isActive) cont.resume(null)
              }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
              remoteMessenger = null
              safeUnbind()
              if (cont.isActive) cont.resume(null)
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
          }.getOrDefault(false)
        if (!bound) {
          safeUnbind()
          if (cont.isActive) cont.resume(null)
        }
      }
    }

  companion object {
    private const val TAG = "MediaExtractorPlugin"
  }
}
