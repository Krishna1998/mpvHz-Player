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
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Monitors OS audio mode transitions and active voice/ringtone playback streams without
 * requiring runtime phone-state permissions so YouTube Music, YouTube Video, and local media
 * pause cleanly when a call starts or arrives—even in PiP, on silent/vibrate, with "Ignore Audio
 * Focus" enabled, or on devices that delay transient focus loss.
 */
internal object PlaybackCallMonitor {
  private const val TAG = "PlaybackCallMonitor"

  private class OwnerCallbacks(
    val shouldPauseForCall: () -> Boolean,
    val canResumeAfterCall: () -> Boolean,
  )

  private val mainHandler = Handler(Looper.getMainLooper())
  private val lock = Any()
  private val owners = LinkedHashMap<String, OwnerCallbacks>()
  private var appContext: Context? = null
  private var registeredModeListener: Any? = null
  private var registeredCommDeviceListener: Any? = null
  private var registeredPlaybackCallback: AudioManager.AudioPlaybackCallback? = null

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

  private fun isCallAudioUsage(usage: Int): Boolean =
    usage == AudioAttributes.USAGE_VOICE_COMMUNICATION ||
      usage == AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING ||
      usage == AudioAttributes.USAGE_NOTIFICATION_RINGTONE

  fun isCallActive(
    audioManager: AudioManager?,
    playbackConfigsOverride: List<AudioPlaybackConfiguration>? = null,
  ): Boolean {
    if (audioManager == null) return false
    if (runCatching { isCallAudioMode(audioManager.mode) }.getOrDefault(false)) return true
    val configs =
      playbackConfigsOverride
        ?: runCatching { audioManager.activePlaybackConfigurations }.getOrNull().orEmpty()
    return configs.any { config -> isCallAudioUsage(config.audioAttributes.usage) }
  }

  fun clearPausedByCall() {
    pausedByCall = false
  }

  fun attach(
    context: Context,
    ownerKey: String,
    shouldPauseForCall: () -> Boolean = { true },
    canResumeAfterCall: () -> Boolean,
  ) {
    val application = context.applicationContext
    val audioManager = application.getSystemService(AudioManager::class.java)
    synchronized(lock) {
      appContext = application
      owners[ownerKey] = OwnerCallbacks(shouldPauseForCall, canResumeAfterCall)
      if (registeredPlaybackCallback == null && audioManager != null) {
        registerPlaybackCallbackLocked(audioManager)
      }
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && audioManager != null) {
        if (registeredModeListener == null) {
          registerApi31ModeListenerLocked(application, audioManager)
        }
        if (registeredCommDeviceListener == null) {
          registerApi31CommDeviceListenerLocked(application, audioManager)
        }
      }
    }
    if (audioManager != null && isCallActive(audioManager)) {
      if (Looper.myLooper() == Looper.getMainLooper()) {
        evaluateCallState(audioManager)
      } else {
        mainHandler.post { evaluateCallState(audioManager) }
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
        val audioManager = appContext?.getSystemService(AudioManager::class.java)
        unregisterPlaybackCallbackLocked(audioManager)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          unregisterApi31ListenersLocked(audioManager)
        }
      }
    }
  }

  private fun registerPlaybackCallbackLocked(audioManager: AudioManager) {
    val callback =
      object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
          evaluateCallState(audioManager, playbackConfigsOverride = configs.orEmpty())
        }
      }
    runCatching {
      audioManager.registerAudioPlaybackCallback(callback, mainHandler)
      registeredPlaybackCallback = callback
    }.onFailure { error ->
      Log.w(TAG, "Failed to register AudioManager.AudioPlaybackCallback", error)
    }
  }

  private fun unregisterPlaybackCallbackLocked(audioManager: AudioManager?) {
    val callback = registeredPlaybackCallback ?: return
    registeredPlaybackCallback = null
    audioManager ?: return
    runCatching {
      audioManager.unregisterAudioPlaybackCallback(callback)
    }.onFailure { error ->
      Log.w(TAG, "Failed to unregister AudioManager.AudioPlaybackCallback", error)
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun registerApi31ModeListenerLocked(
    application: Context,
    audioManager: AudioManager,
  ) {
    val listener =
      AudioManager.OnModeChangedListener { mode ->
        evaluateCallState(audioManager, modeOverride = mode)
      }
    runCatching {
      audioManager.addOnModeChangedListener(ContextCompat.getMainExecutor(application), listener)
      registeredModeListener = listener
    }.onFailure { error ->
      Log.w(TAG, "Failed to register AudioManager.OnModeChangedListener", error)
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun registerApi31CommDeviceListenerLocked(
    application: Context,
    audioManager: AudioManager,
  ) {
    val listener =
      AudioManager.OnCommunicationDeviceChangedListener { _ ->
        evaluateCallState(audioManager)
      }
    runCatching {
      audioManager.addOnCommunicationDeviceChangedListener(
        ContextCompat.getMainExecutor(application),
        listener,
      )
      registeredCommDeviceListener = listener
    }.onFailure { error ->
      Log.w(TAG, "Failed to register AudioManager.OnCommunicationDeviceChangedListener", error)
    }
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun unregisterApi31ListenersLocked(audioManager: AudioManager?) {
    val modeListener = registeredModeListener as? AudioManager.OnModeChangedListener
    registeredModeListener = null
    val commListener =
      registeredCommDeviceListener as? AudioManager.OnCommunicationDeviceChangedListener
    registeredCommDeviceListener = null
    audioManager ?: return
    if (modeListener != null) {
      runCatching {
        audioManager.removeOnModeChangedListener(modeListener)
      }.onFailure { error ->
        Log.w(TAG, "Failed to unregister AudioManager.OnModeChangedListener", error)
      }
    }
    if (commListener != null) {
      runCatching {
        audioManager.removeOnCommunicationDeviceChangedListener(commListener)
      }.onFailure { error ->
        Log.w(TAG, "Failed to unregister AudioManager.OnCommunicationDeviceChangedListener", error)
      }
    }
  }

  private fun evaluateCallState(
    audioManager: AudioManager?,
    modeOverride: Int? = null,
    playbackConfigsOverride: List<AudioPlaybackConfiguration>? = null,
  ) {
    val callActive =
      (modeOverride != null && isCallAudioMode(modeOverride)) ||
        isCallActive(audioManager, playbackConfigsOverride)
    val sessionState = PlaybackSession.state.value
    val activePhase =
      PlaybackSession.isInitialized &&
        sessionState.currentItem != null &&
        (
          sessionState.phase == PlaybackPhase.LOADING ||
            sessionState.phase == PlaybackPhase.READY ||
            sessionState.phase == PlaybackPhase.BACKGROUND
          )
    if (!activePhase) {
      if (!callActive) pausedByCall = false
      return
    }

    if (callActive) {
      val shouldPause =
        synchronized(lock) {
          owners.values.isEmpty() || owners.values.any { it.shouldPauseForCall() }
        }
      if (!shouldPause) return
      val isPlaying =
        PlaybackSession.getPropertyBoolean("pause") == false || !sessionState.paused
      if (isPlaying) {
        app.video.player.audio.BitPerfectFlightRecorder.record(
          "call:pause mode=${runCatching { audioManager?.mode }.getOrNull()}",
          syncToDisk = false,
        )
        pausedByCall = true
        PlaybackSession.setPropertyBoolean("pause", true)
      }
      return
    }

    if (pausedByCall) {
      pausedByCall = false
      val stillPaused = PlaybackSession.getPropertyBoolean("pause") ?: sessionState.paused
      if (!stillPaused) return
      val callbacks = synchronized(lock) { owners.values.toList().asReversed() }
      if (callbacks.any { it.canResumeAfterCall() }) {
        PlaybackSession.setPropertyBoolean("pause", false)
      }
    }
  }
}
