/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.utils

import android.content.Context
import android.util.Log
import app.video.player.domain.archive.ZipArchiveMedia
import app.video.player.domain.network.NetworkImageRepository
import app.video.player.preferences.FoldersPreferences
import app.video.player.presentation.components.RemoteImageLoader
import app.video.player.ui.player.PlaybackSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared stale/temp cache cleaner used both by scheduled launch cleanup in [app.video.player.App]
 * and manual runs from Advanced Settings.
 */
object AppCacheCleaner {
  private const val TAG = "AppCacheCleaner"
  private const val THUMB_DISK_CAP_BYTES = 50L * 1024L * 1024L
  private const val THUMB_DISK_TARGET_BYTES = 35L * 1024L * 1024L

  fun totalCacheBytes(context: Context): Long {
    var total = 0L
    cacheDirs(context).forEach { dir ->
      if (dir.exists()) {
        dir.walkTopDown().filter { it.isFile }.forEach { total += it.length() }
      }
    }
    return total
  }

  private fun cacheDirs(context: Context): List<File> = listOf(
    File(context.cacheDir, "thumbnails"),
    File(context.filesDir, "thumbnails"),
    File(context.cacheDir, "remote_images"),
    File(context.cacheDir, "network_images"),
  )

  suspend fun clean(
    context: Context,
    foldersPreferences: FoldersPreferences,
    imageRepository: NetworkImageRepository,
    maxAgeDays: Int = 7,
  ): Long = withContext(Dispatchers.IO) {
    val beforeBytes = totalCacheBytes(context)

    runCatching {
      ZipArchiveMedia.clearLegacyCache(
        context,
        PlaybackSession.state.value.currentItem?.originalUri,
      )
    }.onFailure { Log.w(TAG, "Legacy zip cache cleanup failed", it) }

    runCatching {
      imageRepository.evictStaleImageCaches(maxAgeDays = maxAgeDays)
    }.onFailure { Log.w(TAG, "Network image cache cleanup failed", it) }

    runCatching {
      RemoteImageLoader.trimDiskCache(context)
    }.onFailure { Log.w(TAG, "Remote image cache cleanup failed", it) }

    // Also remove orphaned .tmp files immediately across known cache dirs.
    val nowMs = System.currentTimeMillis()
    cacheDirs(context).forEach { dir ->
      if (!dir.exists()) return@forEach
      dir.walkTopDown()
        .filter { it.isFile && it.name.endsWith(".tmp") && nowMs - it.lastModified() > 60_000L }
        .forEach { it.delete() }
    }

    // Trim thumbnail disk dirs synchronously so freed bytes reported to UI are accurate.
    val thumbFiles = listOf(
      File(context.cacheDir, "thumbnails"),
      File(context.filesDir, "thumbnails"),
    ).flatMap { dir ->
      if (dir.exists()) dir.walkTopDown().filter { it.isFile }.toList() else emptyList()
    }
    var thumbTotal = thumbFiles.sumOf { it.length() }
    if (thumbTotal > THUMB_DISK_CAP_BYTES) {
      thumbFiles.sortedBy { it.lastModified() }.forEach { file ->
        if (thumbTotal <= THUMB_DISK_TARGET_BYTES) return@forEach
        val len = file.length()
        if (file.delete()) thumbTotal -= len
      }
    }

    foldersPreferences.lastAutoCacheCleanEpochMs.set(nowMs)
    val afterBytes = totalCacheBytes(context)
    val freed = (beforeBytes - afterBytes).coerceAtLeast(0L)
    Log.e(TAG, "Cache cleanup finished: freed ${freed / 1024} KB (before=${beforeBytes / 1024} KB, after=${afterBytes / 1024} KB)")
    freed
  }
}
