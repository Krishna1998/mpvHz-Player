/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.theme

import android.content.Context
import android.net.Uri
import android.util.Log
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.DailyWallpaperCategory
import app.video.player.preferences.DailyWallpaperSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

object DailyWallpaperHelper {
  private const val TAG = "DailyWallpaperHelper"
  private const val BING_API_URL = "https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=en-IN"
  private const val PICSUM_URL = "https://picsum.photos/1080/1920"
  private const val CONNECT_TIMEOUT_MS = 12_000
  private const val READ_TIMEOUT_MS = 20_000

  suspend fun refreshIfNeeded(
    context: Context,
    preferences: AppearancePreferences,
    force: Boolean = false,
  ): Result<String?> = withContext(Dispatchers.IO) {
    val source = preferences.dailyWallpaperSource.get()
    if (source == DailyWallpaperSource.Off) return@withContext Result.success(null)

    val today = LocalDate.now().toString()
    val currentUri = preferences.customWallpaperUri.get()
    val wallpaperDir = File(context.filesDir, "wallpapers").apply { mkdirs() }
    val currentFile = currentUri.removePrefix("file://").takeIf { it.isNotBlank() }?.let(::File)

    if (
      !force &&
      preferences.dailyWallpaperLastDate.get() == today &&
      currentFile != null &&
      currentFile.exists() &&
      currentFile.name.startsWith("daily_wallpaper_")
    ) {
      return@withContext Result.success(Uri.fromFile(currentFile).toString())
    }

    runCatching {
      val category = preferences.dailyWallpaperCategory.get()
      val (imageUrl, credit) = when (source) {
        DailyWallpaperSource.BingDaily -> {
          if (category == DailyWallpaperCategory.All) {
            resolveBingImage()
          } else {
            // Bing's free feed doesn't support category filters; use SFW Wallhaven search for categories.
            resolveWallhavenImage(category)
          }
        }
        DailyWallpaperSource.PicsumRandom -> {
          if (category == DailyWallpaperCategory.All) {
            PICSUM_URL to "Random photo (Picsum)"
          } else {
            resolveWallhavenImage(category)
          }
        }
        DailyWallpaperSource.Off -> return@withContext Result.success(null)
      }

      val tmpFile = File(wallpaperDir, "daily_wallpaper.tmp")
      downloadToFile(imageUrl, tmpFile)
      if (tmpFile.length() < 1024L) {
        tmpFile.delete()
        error("Downloaded wallpaper was empty")
      }
      // Unique timestamped filename so Compose LaunchedEffect(wallpaperUri) immediately reloads.
      val destFile = File(wallpaperDir, "daily_wallpaper_${System.currentTimeMillis()}.jpg")
      if (!tmpFile.renameTo(destFile)) {
        tmpFile.copyTo(destFile, overwrite = true)
        tmpFile.delete()
      }
      // Clean up older daily wallpaper files so storage never grows.
      wallpaperDir.listFiles()
        ?.filter { it.name.startsWith("daily_wallpaper") && it.name != destFile.name }
        ?.forEach { it.delete() }

      val fileUri = Uri.fromFile(destFile).toString()
      preferences.customWallpaperUri.set(fileUri)
      preferences.dailyWallpaperLastDate.set(today)
      preferences.dailyWallpaperCredit.set(credit)
      Log.d(TAG, "Updated daily wallpaper from $source: $credit -> $fileUri")
      fileUri
    }.onFailure { err ->
      Log.e(TAG, "Failed to update daily wallpaper from $source", err)
    }
  }

  private fun resolveBingImage(): Pair<String, String> {
    val conn = (URL(BING_API_URL).openConnection() as HttpURLConnection).apply {
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      instanceFollowRedirects = true
      setRequestProperty("User-Agent", "HorizonPlayer/1.0")
      setRequestProperty("Accept", "application/json")
    }
    return try {
      val code = conn.responseCode
      if (code !in 200..299) error("Bing HTTP $code")
      val body = conn.inputStream.bufferedReader().use { it.readText() }
      val root = JSONObject(body)
      val images = root.getJSONArray("images")
      if (images.length() == 0) error("Bing returned no images")
      val first = images.getJSONObject(0)
      val relativePath = first.getString("url")
      val fullUrl = if (relativePath.startsWith("http")) relativePath else "https://www.bing.com$relativePath"
      val credit = first.optString("title").ifBlank {
        first.optString("copyright").substringBefore(" (").trim()
      }.ifBlank { "Bing Daily Wallpaper" }
      fullUrl to credit
    } finally {
      conn.disconnect()
    }
  }

  private fun resolveWallhavenImage(category: DailyWallpaperCategory): Pair<String, String> {
    val q = if (category.query.isNotBlank()) "&q=${category.query}" else ""
    val primaryUrl = "https://wallhaven.cc/api/v1/search?purity=100&sorting=toplist&topRange=1y$q"
    val fallbackUrl = "https://wallhaven.cc/api/v1/search?purity=100&sorting=random$q"
    val data = fetchWallhavenData(primaryUrl).takeIf { it.length() > 0 } ?: fetchWallhavenData(fallbackUrl)
    if (data.length() == 0) error("No wallpapers found for ${category.name}")
    val idx = (Math.random() * minOf(data.length(), 24)).toInt()
    val item = data.getJSONObject(idx)
    val path = item.getString("path")
    return path to "Wallhaven • ${category.name}"
  }

  private fun fetchWallhavenData(apiUrl: String): org.json.JSONArray {
    val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      instanceFollowRedirects = true
      setRequestProperty("User-Agent", "HorizonPlayer/1.0")
      setRequestProperty("Accept", "application/json")
    }
    return try {
      val code = conn.responseCode
      if (code !in 200..299) error("Wallhaven HTTP $code")
      val body = conn.inputStream.bufferedReader().use { it.readText() }
      JSONObject(body).getJSONArray("data")
    } finally {
      conn.disconnect()
    }
  }

  private fun downloadToFile(urlStr: String, target: File) {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
      connectTimeout = CONNECT_TIMEOUT_MS
      readTimeout = READ_TIMEOUT_MS
      instanceFollowRedirects = true
      setRequestProperty("User-Agent", "HorizonPlayer/1.0")
    }
    try {
      val code = conn.responseCode
      if (code !in 200..299) error("Download HTTP $code")
      conn.inputStream.use { input ->
        FileOutputStream(target).use { output ->
          input.copyTo(output, bufferSize = 16 * 1024)
        }
      }
    } finally {
      conn.disconnect()
    }
  }
}
