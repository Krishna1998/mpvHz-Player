/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player

import app.video.player.preferences.AudioPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Process-wide audio queue crossfade controller shared between [PlayerViewModel] and
 * [MediaPlaybackService] so crossfade works seamlessly in foreground, mini-player, and
 * background playback without volume getting stuck at zero across track transitions.
 */
object AudioCrossfadeController {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private var crossfadeJob: Job? = null
  private var baselineVolume: Int? = null
  private var monitorGeneration: Long = -1L

  @Volatile private var pendingFadeIn: Boolean = false
  @Volatile private var isFadingOut: Boolean = false
  @Volatile private var isFadingIn: Boolean = false
  @Volatile private var triggerNextCallback: (() -> Unit)? = null

  fun onLoadStarted() {
    crossfadeJob?.cancel()
    crossfadeJob = null
    monitorGeneration = -1L
    if (isFadingOut || isFadingIn) {
      pendingFadeIn = true
      isFadingOut = false
      isFadingIn = false
    }
  }

  fun onTrackReady(
    audioPreferences: AudioPreferences,
    isTimerActive: () -> Boolean = { false },
    fallbackDurationSeconds: () -> Double? = { null },
    fallbackPositionSeconds: () -> Double? = { null },
    isPausedOverride: () -> Boolean? = { null },
    isAudioItemOverride: () -> Boolean = { false },
    onTriggerNext: () -> Unit,
  ) {
    triggerNextCallback = onTriggerNext
    val crossfadeSec = audioPreferences.crossfadeDurationSeconds.get().coerceIn(0, 12)
    val item = PlaybackSession.state.value.currentItem
    val ext =
      (item?.originalUri?.takeIf { it.isNotBlank() } ?: item?.playableUri)
        ?.substringBefore('?')
        ?.substringAfterLast('.', "")
        ?.lowercase()
        .orEmpty()
    val isAudioItem =
      item != null &&
        (isAudioItemOverride() ||
          item.effectiveMediaKind() == DeclaredPlaybackMediaKind.AUDIO ||
          item.preferAudioMode ||
          item.isYouTubeMusic ||
          item.mimeType?.startsWith("audio/") == true ||
          item.audiobook != null ||
          ext in app.video.player.utils.storage.FileTypeUtils.AUDIO_EXTENSIONS)

    if (crossfadeSec <= 0 || audioPreferences.bitPerfectAudio.get() || !isAudioItem) {
      android.util.Log.d(
        "AudioCrossfade",
        "Skipping monitor: sec=$crossfadeSec bitPerfect=${audioPreferences.bitPerfectAudio.get()} isAudio=$isAudioItem",
      )
      resetAndRestoreVolume()
      return
    }

    val generation = PlaybackSession.state.value.activeGeneration
    // FILE_LOADED and PLAYBACK_RESTART both fire for the same track; never cancel an active monitor/fade-in.
    if (crossfadeJob?.isActive == true && monitorGeneration == generation) {
      return
    }

    crossfadeJob?.cancel()
    monitorGeneration = generation
    android.util.Log.i("AudioCrossfade", "Monitoring started: gen=$generation sec=$crossfadeSec isAudio=$isAudioItem")
    crossfadeJob =
      scope.launch {
        var targetVolume = baselineVolume ?: (PlaybackSession.getPropertyInt("volume") ?: 100)
        baselineVolume = targetVolume

        if (pendingFadeIn) {
          pendingFadeIn = false
          isFadingIn = true
          try {
            val steps = (crossfadeSec * 10).coerceIn(5, 60)
            val stepDelay = (crossfadeSec * 1000L) / steps
            for (step in 1..steps) {
              if (!isActive || audioPreferences.bitPerfectAudio.get()) break
              val ratio = step.toFloat() / steps
              setMpvVolume((targetVolume * ratio).roundToInt().coerceIn(0, targetVolume))
              delay(stepDelay)
            }
            setMpvVolume(targetVolume)
          } finally {
            isFadingIn = false
          }
        }

        while (isActive) {
          val fadeSec = audioPreferences.crossfadeDurationSeconds.get().coerceIn(0, 12)
          if (fadeSec <= 0 || audioPreferences.bitPerfectAudio.get() || isTimerActive()) {
            if (isFadingOut) {
              isFadingOut = false
              setMpvVolume(targetVolume)
            }
            delay(500L)
            continue
          }

          val hasNext = PlaybackSession.hasNext()
          val isPaused = isPausedOverride() ?: (PlaybackSession.getPropertyBoolean("pause") ?: false)
          if (!hasNext || isPaused) {
            if (!hasNext && isFadingOut) {
              isFadingOut = false
              setMpvVolume(targetVolume)
            }
            delay(400L)
            continue
          }

          val dur =
            PlaybackSession.getPropertyDouble("duration")?.takeIf { it > 0.0 }
              ?: fallbackDurationSeconds()?.takeIf { it > 0.0 }
              ?: 0.0
          val pos =
            PlaybackSession.getPropertyDouble("time-pos")
              ?: fallbackPositionSeconds()
              ?: 0.0
          val remaining = (dur - pos).coerceAtLeast(0.0)

          if (dur > fadeSec * 2.0 && remaining <= fadeSec) {
            if (!isFadingOut) {
              android.util.Log.d("AudioCrossfade", "Fade-out started: dur=$dur pos=$pos fadeSec=$fadeSec targetVol=$targetVolume")
            }
            isFadingOut = true
            if (remaining <= 0.35) {
              android.util.Log.d("AudioCrossfade", "Triggering next track at remaining=$remaining")
              isFadingOut = false
              pendingFadeIn = true
              triggerNextCallback?.invoke()
              break
            }
            val ratio = (remaining.toFloat() / fadeSec).coerceIn(0f, 1f)
            setMpvVolume((targetVolume * ratio).roundToInt().coerceIn(0, targetVolume))
            delay(100L)
          } else {
            if (isFadingOut) {
              isFadingOut = false
              setMpvVolume(targetVolume)
            } else {
              val currentVol = PlaybackSession.getPropertyInt("volume")
              if (currentVol != null) {
                targetVolume = currentVol
                baselineVolume = currentVol
              }
            }
            delay(350L)
          }
        }
      }
  }

  fun onForegroundOwnerCleared(serviceActive: Boolean) {
    if (serviceActive) return
    resetAndRestoreVolume()
  }

  fun resetAndRestoreVolume() {
    crossfadeJob?.cancel()
    crossfadeJob = null
    monitorGeneration = -1L
    pendingFadeIn = false
    isFadingOut = false
    isFadingIn = false
    baselineVolume?.let { baseline ->
      baselineVolume = null
      setMpvVolume(baseline)
    }
  }

  private fun setMpvVolume(volume: Int) {
    PlaybackSession.setPropertyInt("volume", volume)
  }
}
