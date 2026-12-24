package app.video.player.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import app.video.player.preferences.AudioPreferences
import com.decent.usbaudio.UsbAudioDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Monitors USB DAC connections via [AudioManager.registerAudioDeviceCallback]
 * and automatically enables [AudioPreferences.bitPerfectAudio] when a USB DAC
 * sink is connected.
 */
class UsbDacMonitor(
  context: Context,
  private val audioPreferences: AudioPreferences,
) {
  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _isUsbDacConnected = MutableStateFlow(false)
  val isUsbDacConnected: StateFlow<Boolean> = _isUsbDacConnected.asStateFlow()
  @Volatile
  private var lastPermissionRequestedDeviceId: Int? = null

  private val callback = object : AudioDeviceCallback() {
    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
      if (addedDevices.any { it.isUsbDacSink() }) {
        val wasConnected = _isUsbDacConnected.value
        _isUsbDacConnected.value = true
        if (!wasConnected && !audioPreferences.bitPerfectAudio.get()) {
          audioPreferences.bitPerfectAutoEnabled.set(true)
          audioPreferences.bitPerfectAudio.set(true)
        }
        requestUsbHostPermissionIfNeeded()
      }
    }

    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
      val stillConnected = hasConnectedUsbDac()
      _isUsbDacConnected.value = stillConnected
      if (!stillConnected) {
        lastPermissionRequestedDeviceId = null
        if (audioPreferences.bitPerfectAutoEnabled.get()) {
          audioPreferences.bitPerfectAutoEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(false)
        }
      }
    }
  }

  fun start() {
    val manager = audioManager ?: return
    manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
    scope.launch {
      val connected = hasConnectedUsbDac()
      _isUsbDacConnected.value = connected
      if (connected) {
        if (audioPreferences.bitPerfectAudio.get()) {
          requestUsbHostPermissionIfNeeded()
        }
      } else if (audioPreferences.bitPerfectAutoEnabled.get()) {
        audioPreferences.bitPerfectAutoEnabled.set(false)
        audioPreferences.bitPerfectAudio.set(false)
      }
    }
  }

  fun stop() {
    audioManager?.unregisterAudioDeviceCallback(callback)
  }

  private fun hasConnectedUsbDac(): Boolean {
    val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return false
    return devices.any { it.isUsbDacSink() }
  }

  private fun requestUsbHostPermissionIfNeeded() {
    if (!audioPreferences.bitPerfectAudio.get()) return
    scope.launch {
      runCatching {
        val usbAudio = UsbAudioDevice.getInstance(appContext)
        val usbDev = usbAudio.findUsbAudioDevice() ?: return@runCatching
        if (!usbAudio.hasPermission(usbDev) && lastPermissionRequestedDeviceId != usbDev.deviceId) {
          lastPermissionRequestedDeviceId = usbDev.deviceId
          usbAudio.requestPermission(usbDev) { _ -> }
        }
      }
    }
  }

  private fun AudioDeviceInfo.isUsbDacSink(): Boolean {
    if (!isSink) return false
    if (type == AudioDeviceInfo.TYPE_USB_DEVICE) return true
    if (type != AudioDeviceInfo.TYPE_USB_HEADSET) return false
    // Many USB-C DACs (e.g., Cayin RU3, ColorOS/OxygenOS dongles) report as TYPE_USB_HEADSET.
    // Treat them as a USB DAC if they support >48 kHz (or arbitrary) sample rates, advertise
    // BIT_PERFECT mixer attributes on Android 14+, or expose a UAC streaming interface.
    val rates = sampleRates
    if (rates.isEmpty() || rates.any { it > 48_000 }) return true
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      val supportsBitPerfect = runCatching {
        audioManager?.getSupportedMixerAttributes(this)
          ?.any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT } == true
      }.getOrDefault(false)
      if (supportsBitPerfect) return true
    }
    return runCatching { UsbAudioDevice.getInstance(appContext).findUsbAudioDevice() != null }
      .getOrDefault(false)
  }

  companion object {
    fun getConnectedDacName(context: Context): String? {
      val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      val outputs = manager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
      val dac =
        outputs.firstOrNull { it.isSink && it.type == AudioDeviceInfo.TYPE_USB_DEVICE }
          ?: outputs.firstOrNull { it.isSink && it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
          ?: outputs.firstOrNull { it.isSink && it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY }
      if (dac != null) {
        return dac.productName?.toString()?.takeIf { it.isNotBlank() } ?: "USB DAC"
      }
      return runCatching {
        UsbAudioDevice.getInstance(context).findUsbAudioDevice()?.productName?.takeIf { it.isNotBlank() }
      }.getOrNull()
    }
  }
}
