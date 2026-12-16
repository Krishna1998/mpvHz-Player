/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.preferences

import android.content.Context
import android.net.Uri
import android.util.Log
import app.video.player.database.HorizonPlayerDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedBackupStats(
  val settingsCount: Int = 0,
  val databaseIncluded: Boolean = false,
  val mpvFilesCount: Int = 0,
)

class EncryptedBackupManager(
  private val context: Context,
  private val settingsManager: SettingsManager,
  private val database: HorizonPlayerDatabase,
) {
  companion object {
    private const val TAG = "EncryptedBackupManager"
    private val MAGIC = byteArrayOf('H'.code.toByte(), 'Z'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte())
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val KEY_BITS = 256
    private const val PBKDF2_ITERATIONS = 120_000
    private const val GCM_TAG_BITS = 128
    private const val MAX_BACKUP_BYTES = 64L * 1024L * 1024L
    private const val DB_NAME = "horizonplayer.db"
    private const val PENDING_DB_FILE = "pending_restore_horizonplayer.db"

    fun applyPendingDatabaseRestore(context: Context) {
      val staged = File(context.filesDir, PENDING_DB_FILE)
      if (!staged.exists() || !staged.isFile) return
      val target = context.getDatabasePath(DB_NAME)
      runCatching {
        target.parentFile?.mkdirs()
        File(target.path + "-wal").delete()
        File(target.path + "-shm").delete()
        staged.copyTo(target, overwrite = true)
        staged.delete()
        Log.i(TAG, "Applied staged database restore to ${target.absolutePath}")
      }.onFailure { error ->
        Log.e(TAG, "Failed to apply staged database restore", error)
      }
    }
  }

  fun getDefaultBackupFilename(): String {
    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return "horizon_backup_$timestamp.hzbackup"
  }

  suspend fun exportEncryptedBackup(
    outputUri: Uri,
    password: String,
  ): Result<EncryptedBackupStats> = withContext(Dispatchers.IO) {
    runCatching {
      require(password.length >= 4) { "Password must be at least 4 characters" }

      val tempSettings = File.createTempFile("hzbk_settings_", ".xml", context.cacheDir)
      try {
        val settingsStats = settingsManager.exportSettings(Uri.fromFile(tempSettings)).getOrThrow()

        // Flush WAL into main DB file before copying
        runCatching {
          database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").close()
        }
        val dbFile = context.getDatabasePath(DB_NAME)

        val zipBytes = ByteArrayOutputStream().use { baos ->
          var mpvCount = 0
          ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("settings.xml"))
            tempSettings.inputStream().use { it.copyTo(zos) }
            zos.closeEntry()

            if (dbFile.exists() && dbFile.isFile) {
              zos.putNextEntry(ZipEntry(DB_NAME))
              dbFile.inputStream().use { it.copyTo(zos) }
              zos.closeEntry()
            }

            val mpvFiles = context.filesDir.listFiles()?.filter { file ->
              file.isFile && (file.name.endsWith(".conf", ignoreCase = true) || file.name.endsWith(".glsl", ignoreCase = true))
            }.orEmpty()
            for (file in mpvFiles) {
              zos.putNextEntry(ZipEntry("mpv/${file.name}"))
              file.inputStream().use { it.copyTo(zos) }
              zos.closeEntry()
              mpvCount++
            }
          }
          val payload = encrypt(baos.toByteArray(), password)
          context.contentResolver.openOutputStream(outputUri)?.use { out ->
            out.write(payload)
            out.flush()
          } ?: error("Unable to open backup destination")

          EncryptedBackupStats(
            settingsCount = settingsStats.totalExported,
            databaseIncluded = dbFile.exists(),
            mpvFilesCount = mpvCount,
          )
        }
        zipBytes
      } finally {
        tempSettings.delete()
      }
    }
  }

  suspend fun importEncryptedBackup(
    inputUri: Uri,
    password: String,
  ): Result<EncryptedBackupStats> = withContext(Dispatchers.IO) {
    runCatching {
      require(password.isNotEmpty()) { "Password is required" }

      val encryptedBytes = context.contentResolver.openInputStream(inputUri)?.use { input ->
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
          val read = input.read(chunk)
          if (read <= 0) break
          total += read
          require(total <= MAX_BACKUP_BYTES) { "Backup file exceeds 64 MB limit" }
          buffer.write(chunk, 0, read)
        }
        buffer.toByteArray()
      } ?: error("Unable to open backup file")

      val plainZip = decrypt(encryptedBytes, password)

      var settingsCount = 0
      var dbRestored = false
      var mpvCount = 0

      val tempSettings = File.createTempFile("hzbk_import_", ".xml", context.cacheDir)
      try {
        ZipInputStream(ByteArrayInputStream(plainZip)).use { zis ->
          var entry = zis.nextEntry
          while (entry != null) {
            if (!entry.isDirectory) {
              when {
                entry.name == "settings.xml" -> {
                  tempSettings.outputStream().use { zis.copyTo(it) }
                  val stats = settingsManager.importSettings(Uri.fromFile(tempSettings)).getOrThrow()
                  settingsCount = stats.imported
                }
                entry.name == DB_NAME -> {
                  val staged = File(context.filesDir, PENDING_DB_FILE)
                  staged.outputStream().use { zis.copyTo(it) }
                  dbRestored = true
                }
                entry.name.startsWith("mpv/") -> {
                  val safeName = File(entry.name).name
                  if (safeName.isNotBlank() && !safeName.contains("..")) {
                    File(context.filesDir, safeName).outputStream().use { zis.copyTo(it) }
                    mpvCount++
                  }
                }
              }
            }
            zis.closeEntry()
            entry = zis.nextEntry
          }
        }
      } finally {
        tempSettings.delete()
      }

      EncryptedBackupStats(
        settingsCount = settingsCount,
        databaseIncluded = dbRestored,
        mpvFilesCount = mpvCount,
      )
    }
  }

  private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
    val keyBytes = factory.generateSecret(spec).encoded
    return SecretKeySpec(keyBytes, "AES")
  }

  private fun encrypt(plainBytes: ByteArray, password: String): ByteArray {
    val rng = SecureRandom()
    val salt = ByteArray(SALT_LEN).also(rng::nextBytes)
    val iv = ByteArray(IV_LEN).also(rng::nextBytes)
    val key = deriveKey(password, salt)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    val cipherText = cipher.doFinal(plainBytes)

    return ByteBuffer.allocate(MAGIC.size + SALT_LEN + IV_LEN + cipherText.size)
      .put(MAGIC)
      .put(salt)
      .put(iv)
      .put(cipherText)
      .array()
  }

  private fun decrypt(payload: ByteArray, password: String): ByteArray {
    require(payload.size > MAGIC.size + SALT_LEN + IV_LEN + 16) { "Invalid or truncated backup file" }
    val header = payload.copyOfRange(0, MAGIC.size)
    require(header.contentEquals(MAGIC)) { "Not a valid Horizon encrypted backup (.hzbackup)" }

    val saltStart = MAGIC.size
    val ivStart = saltStart + SALT_LEN
    val dataStart = ivStart + IV_LEN

    val salt = payload.copyOfRange(saltStart, ivStart)
    val iv = payload.copyOfRange(ivStart, dataStart)
    val cipherText = payload.copyOfRange(dataStart, payload.size)

    val key = deriveKey(password, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    return try {
      cipher.doFinal(cipherText)
    } catch (_: AEADBadTagException) {
      throw IllegalArgumentException("Incorrect password or corrupted backup file")
    }
  }
}
