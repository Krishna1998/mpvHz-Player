/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.audio

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Tiny persistent flight recorder for Bit-Perfect USB audio lifecycle transitions.
 *
 * Every entry is appended and `fsync`'d to internal storage so the exact last USB operation
 * survives a kernel panic / full device reboot when RAM logcat is wiped.
 * Only low-frequency lifecycle events are written (never per-PCM-buffer), keeping overhead ~0.
 */
object BitPerfectFlightRecorder {
  private const val TAG = "BitPerfectTrace"
  private const val FILE_NAME = "bitperfect_trace.log"
  private const val MAX_BYTES = 64 * 1024L
  private const val KEEP_BYTES = 32 * 1024

  private val lock = Any()
  @Volatile private var traceFile: File? = null
  private val dateFmt = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

  fun init(context: Context?) {
    if (context == null || traceFile != null) return
    synchronized(lock) {
      if (traceFile == null) {
        traceFile = File(context.applicationContext.filesDir, FILE_NAME)
      }
    }
  }

  fun record(event: String, syncToDisk: Boolean = true) {
    val line =
      synchronized(lock) {
        val ts = dateFmt.format(Date())
        "$ts [t=${Thread.currentThread().name}] $event\n"
      }
    Log.i(TAG, event)
    val file = traceFile ?: return
    synchronized(lock) {
      runCatching {
        file.parentFile?.let { if (!it.exists()) it.mkdirs() }
        if (file.isFile && file.length() > MAX_BYTES) {
          val bytes = file.readBytes()
          val tail =
            if (bytes.size > KEEP_BYTES) bytes.copyOfRange(bytes.size - KEEP_BYTES, bytes.size) else bytes
          FileOutputStream(file, false).use { out ->
            out.write(tail)
            out.flush()
            out.fd.sync()
          }
        }
        FileOutputStream(file, true).use { out ->
          out.write(line.toByteArray(Charsets.UTF_8))
          out.flush()
          if (syncToDisk) out.fd.sync()
        }
      }
    }
  }

  fun readRecent(context: Context? = null, maxBytes: Int = 16 * 1024): String {
    init(context)
    val file = traceFile ?: return ""
    return synchronized(lock) {
      runCatching {
        if (!file.isFile || file.length() <= 0L) return@runCatching ""
        val bytes = file.readBytes()
        if (bytes.size <= maxBytes) {
          String(bytes, Charsets.UTF_8).trimEnd()
        } else {
          String(bytes, bytes.size - maxBytes, maxBytes, Charsets.UTF_8)
            .substringAfter('\n', missingDelimiterValue = "")
            .trimEnd()
        }
      }.getOrDefault("")
    }
  }

  fun clear() {
    val file = traceFile ?: return
    synchronized(lock) {
      runCatching { if (file.exists()) file.delete() }
    }
  }
}
