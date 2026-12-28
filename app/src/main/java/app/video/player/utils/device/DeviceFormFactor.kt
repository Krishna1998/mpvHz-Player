/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.utils.device

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build

object DeviceFormFactor {
  @Volatile private var cachedTelevisionFeature: Boolean? = null
  @Volatile private var cachedPictureInPictureFeature: Boolean? = null

  fun isTablet(context: Context): Boolean =
    !isTelevision(context) && context.resources.configuration.smallestScreenWidthDp >= 600

  /** Request the highest refresh rate mode matching current physical resolution (e.g., 90/120Hz tablets). */
  fun preferHighestDisplayRefreshRate(activity: Activity) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val display =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display
      } else {
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay
      } ?: return
    val currentMode = display.mode ?: return
    val bestMode =
      display.supportedModes
        .asSequence()
        .filter {
          it.physicalWidth == currentMode.physicalWidth &&
            it.physicalHeight == currentMode.physicalHeight
        }
        .maxByOrNull { it.refreshRate }
        ?: return
    if (bestMode.modeId != currentMode.modeId && bestMode.refreshRate > currentMode.refreshRate + 0.5f) {
      activity.window.attributes =
        activity.window.attributes.apply {
          preferredDisplayModeId = bestMode.modeId
        }
    }
  }

  /** Request the lowest refresh rate mode matching current physical resolution (e.g., 60Hz for Audio Mode). */
  fun preferLowestDisplayRefreshRate(activity: Activity) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val display =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display
      } else {
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay
      } ?: return
    val currentMode = display.mode ?: return
    val lowestMode =
      display.supportedModes
        .asSequence()
        .filter {
          it.physicalWidth == currentMode.physicalWidth &&
            it.physicalHeight == currentMode.physicalHeight
        }
        .minByOrNull { it.refreshRate }
        ?: return
    val attrs = activity.window.attributes
    if (attrs.preferredDisplayModeId != lowestMode.modeId) {
      activity.window.attributes = attrs.apply {
        preferredDisplayModeId = lowestMode.modeId
      }
    }
  }

  /**
   * Drop display refresh rate down to 60 Hz when playing <= 60 fps video, or restore highest
   * refresh rate for > 60 fps content (e.g. 90/120 fps).
   */
  fun preferVideoDisplayRefreshRate(activity: Activity, videoFps: Float? = null) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val display =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display
      } else {
        @Suppress("DEPRECATION")
        activity.windowManager.defaultDisplay
      } ?: return
    val currentMode = display.mode ?: return
    val sameResModes =
      display.supportedModes
        .asSequence()
        .filter {
          it.physicalWidth == currentMode.physicalWidth &&
            it.physicalHeight == currentMode.physicalHeight
        }
        .toList()
    if (sameResModes.isEmpty()) return

    val targetMode =
      if (
        videoFps != null &&
        (
          videoFps > 61f ||
            (videoFps > 31f && kotlin.math.abs(videoFps - 60f) > 2f && sameResModes.any { it.refreshRate > 90f })
        )
      ) {
        sameResModes.maxByOrNull { it.refreshRate }
      } else {
        sameResModes
          .filter { it.refreshRate in 58f..62f }
          .minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
          ?: sameResModes
            .filter { it.refreshRate >= 49f }
            .minByOrNull { it.refreshRate }
      } ?: return

    val attrs = activity.window.attributes
    if (attrs.preferredDisplayModeId != targetMode.modeId) {
      activity.window.attributes = attrs.apply {
        preferredDisplayModeId = targetMode.modeId
      }
    }
  }

  // TV PiP is reserved for communication, smart-home, health and ticker use cases,
  // not media playback. Ignore a restored phone PiP preference on a television.
  fun supportsPlaybackPictureInPicture(context: Context): Boolean {
    if (isTelevision(context)) return false
    return cachedPictureInPictureFeature ?: synchronized(this) {
      cachedPictureInPictureFeature ?: context.packageManager
        .hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        .also { cachedPictureInPictureFeature = it }
    }
  }

  fun isTelevision(context: Context): Boolean {
    // Configuration.uiMode carries the same mode type as UiModeManager.currentModeType, but as a
    // local field read. The manager call is a binder IPC, and this runs while composing every list
    // card and on every player seekbar update.
    val modeType = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
    if (modeType == Configuration.UI_MODE_TYPE_TELEVISION) return true

    cachedTelevisionFeature?.let { return it }
    return synchronized(this) {
      cachedTelevisionFeature ?: context.packageManager.let { packageManager ->
        (
          packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK_ONLY)
        ).also { cachedTelevisionFeature = it }
      }
    }
  }
}
