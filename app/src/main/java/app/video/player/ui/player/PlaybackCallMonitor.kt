/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Monitors OS audio mode transitions (phone calls, ringtone, VoIP calls) without needing
 * runtime phone-state permissions so YouTube Music, YouTube Video, and local media pause
 * cleanly when a call arrives—even on silent/vibrate or devices that delay transient focus loss.
 */
internal object PlaybackCallMonitor {
  private const val TAG = "PlaybackCallMonitor"

  private val lock = Any()
  private val owners = LinkedHashMap<String, () -> Boolean>()
  private var appContext: Context? = null
  private var registeredListener: Any? = null

  @Volatile
  private var pausedByCall = false

  fun isCallAudioMode(mode: Int): Boolean =
    mode == AudioManager.MODE_RINGTONE ||
      mode == AudioManager.MODE_IN_CALL ||
      mode == AudioManager.MODE_IN_COMMUNICATION ||
      (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == AudioManager.MODE_CALL_SCREENING) ||
      (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
          (mode == AudioManager.MODE_CALL_REDIRECT || mode == AudioManager.MODE_COMMUNICATION_REDIRECT)
      )

  fun isCallActive(audioManager: AudioManager?): Boolean =
    audioManager != null && runCatching { isCallAudioMode(audioManager.mode) }.getOrDefault(false)

  fun clearPausedByCall() {
    pausedByCall = false
  }

  fun attach(
    context: Context,
    ownerKey: String,
    canResumeAfterCall: () -> Boolean,
  ) {
    val application = context.applicationContext
    synchronized(lock) {
      appContext = application
      owners[ownerKey] = canResumeAfterCall
      if (registeredListener == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        registerApi31ListenerLocked(application)
      }
    }
  }

  fun detach(
    ownerKey: String,
  ) {
    synchronized(lock) {
      owners.remove(ownerKey)
      if (owners.isEmpty()) {
        pausedByCall = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          unregisterApi31ListenerLocked()
        }
      }
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun registerApi31ListenerLocked(application: Context) {
    val audioManager = application.getSystemService(AudioManager::class.java) ?: return
    val listener =
      AudioManager.OnModeChangedListener { mode ->
        handleAudioModeChanged(mode)
      }
    runCatching {
      audioManager.addOnModeChangedListener(ContextCompat.getMainExecutor(application), listener)
      registeredListener = listener
    }.onFailure { error ->
      Log.w(TAG, "Failed to register AudioManager.OnModeChangedListener", error)
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun unregisterApi31ListenerLocked() {
    val listener = registeredListener as? AudioManager.OnModeChangedListener ?: return
    registeredListener = null
    val audioManager = appContext?.getSystemService(AudioManager::class.java) ?: return
    runCatching {
      audioManager.removeOnModeChangedListener(listener)
    }.onFailure { error ->
      Log.w(TAG, "Failed to unregister AudioManager.OnModeChangedListener", error)
    }
  }

  private fun handleAudioModeChanged(mode: Int) {
    val sessionState = PlaybackSession.state.value
    val activePhase =
      sessionState.phase == PlaybackPhase.READY || sessionState.phase == PlaybackPhase.BACKGROUND
    if (!activePhase) {
      if (mode == AudioManager.MODE_NORMAL) pausedByCall = false
      return
    }

    if (isCallAudioMode(mode)) {
      val isPlaying =
        PlaybackSession.getPropertyBoolean("pause") == false || !sessionState.paused
      if (isPlaying) {
        pausedByCall = true
        PlaybackSession.setPropertyBoolean("pause", true)
      }
      return
    }

    if (mode == AudioManager.MODE_NORMAL && pausedByCall) {
      pausedByCall = false
      val stillPaused = PlaybackSession.getPropertyBoolean("pause") ?: sessionState.paused
      if (!stillPaused) return
      val callbacks = synchronized(lock) { owners.values.toList().asReversed() }
      if (callbacks.any { it() }) {
        PlaybackSession.setPropertyBoolean("pause", false)
      }
    }
  }
}
