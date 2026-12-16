/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import app.video.player.preferences.AudioPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioOutputRoute(val label: String) {
  SPEAKER("Phone Speaker"),
  WIRED("Wired Headphones"),
  BLUETOOTH("Bluetooth"),
  USB_DAC("USB DAC"),
}

data class AudioOutputProfile(
  val eqEnabled: Boolean,
  val eqBands: List<Float>,
  val crossfeedEnabled: Boolean,
  val crossfadeSec: Int,
) {
  fun serialize(): String =
    buildString {
      append(if (eqEnabled) "1" else "0")
      append("|")
      append(eqBands.joinToString(","))
      append("|")
      append(if (crossfeedEnabled) "1" else "0")
      append("|")
      append(crossfadeSec)
    }

  companion object {
    fun deserialize(raw: String): AudioOutputProfile? {
      if (raw.isBlank()) return null
      val parts = raw.split("|")
      if (parts.size < 4) return null
      val eqEnabled = parts[0] == "1"
      val eqBands =
        parts[1]
          .split(",")
          .mapNotNull { it.trim().toFloatOrNull()?.coerceIn(-12f, 12f) }
          .let { list -> if (list.size == 7) list else List(7) { list.getOrElse(it) { 0f } } }
      val crossfeed = parts[2] == "1"
      val crossfade = parts[3].toIntOrNull()?.coerceIn(0, 12) ?: 0
      return AudioOutputProfile(eqEnabled, eqBands, crossfeed, crossfade)
    }
  }
}

object AudioOutputProfileManager {
  private val _activeRoute = MutableStateFlow(AudioOutputRoute.SPEAKER)
  val activeRoute: StateFlow<AudioOutputRoute> = _activeRoute.asStateFlow()

  private var audioManager: AudioManager? = null
  private var callback: AudioDeviceCallback? = null
  private var lastAppliedRoute: AudioOutputRoute? = null

  fun startMonitoring(context: Context, preferences: AudioPreferences) {
    val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    if (callback != null) {
      refreshActiveRoute(manager, preferences, applyIfChanged = false)
      return
    }
    audioManager = manager
    val cb =
      object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
          refreshActiveRoute(manager, preferences, applyIfChanged = true)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
          refreshActiveRoute(manager, preferences, applyIfChanged = true)
        }
      }
    callback = cb
    manager.registerAudioDeviceCallback(cb, Handler(Looper.getMainLooper()))
    refreshActiveRoute(manager, preferences, applyIfChanged = false)
  }

  fun detectActiveRoute(context: Context): AudioOutputRoute {
    val manager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return AudioOutputRoute.SPEAKER
    return resolveRoute(manager)
  }

  private fun refreshActiveRoute(
    manager: AudioManager,
    preferences: AudioPreferences,
    applyIfChanged: Boolean,
  ) {
    val route = resolveRoute(manager)
    _activeRoute.value = route
    if (applyIfChanged && preferences.perOutputProfilesEnabled.get() && route != lastAppliedRoute) {
      lastAppliedRoute = route
      applySavedProfile(route, preferences)
    }
  }

  private fun resolveRoute(manager: AudioManager): AudioOutputRoute {
    val devices = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    var hasWired = false
    var hasBt = false
    for (device in devices) {
      if (!device.isSink) continue
      when (device.type) {
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY,
        -> return AudioOutputRoute.USB_DAC
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER,
        AudioDeviceInfo.TYPE_HEARING_AID,
        -> hasBt = true
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_LINE_ANALOG,
        AudioDeviceInfo.TYPE_AUX_LINE,
        -> hasWired = true
      }
    }
    return when {
      hasBt -> AudioOutputRoute.BLUETOOTH
      hasWired -> AudioOutputRoute.WIRED
      else -> AudioOutputRoute.SPEAKER
    }
  }

  fun preferenceFor(route: AudioOutputRoute, preferences: AudioPreferences) =
    when (route) {
      AudioOutputRoute.SPEAKER -> preferences.outputProfileSpeaker
      AudioOutputRoute.WIRED -> preferences.outputProfileWired
      AudioOutputRoute.BLUETOOTH -> preferences.outputProfileBluetooth
      AudioOutputRoute.USB_DAC -> preferences.outputProfileUsbDac
    }

  fun saveCurrentProfile(route: AudioOutputRoute, preferences: AudioPreferences) {
    val profile =
      AudioOutputProfile(
        eqEnabled = preferences.equalizerEnabled.get(),
        eqBands = preferences.equalizerBands.get(),
        crossfeedEnabled = preferences.spatialAudio.get(),
        crossfadeSec = preferences.crossfadeDurationSeconds.get(),
      )
    preferenceFor(route, preferences).set(profile.serialize())
  }

  fun clearProfile(route: AudioOutputRoute, preferences: AudioPreferences) {
    preferenceFor(route, preferences).set("")
  }

  fun applySavedProfile(route: AudioOutputRoute, preferences: AudioPreferences): Boolean {
    val raw = preferenceFor(route, preferences).get()
    val profile = AudioOutputProfile.deserialize(raw) ?: return false
    preferences.equalizerEnabled.set(profile.eqEnabled)
    preferences.equalizerBands.set(profile.eqBands)
    preferences.spatialAudio.set(profile.crossfeedEnabled)
    preferences.crossfadeDurationSeconds.set(profile.crossfadeSec)
    return true
  }
}
