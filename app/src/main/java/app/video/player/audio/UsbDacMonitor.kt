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
import app.video.player.ui.player.PlaybackSession
import com.decent.usbaudio.UsbAudioDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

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
  private val permissionRequestInFlight = AtomicBoolean(false)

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
        permissionRequestInFlight.set(false)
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
    // If the user manually enables Bit-Perfect while a DAC is already connected, request USB
    // host permission right away so the userspace driver activates without unplug/replug.
    scope.launch {
      audioPreferences.bitPerfectAudio.changes().collect { enabled ->
        if (enabled && hasConnectedUsbDac()) {
          requestUsbHostPermissionIfNeeded()
        }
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
        // UsbManager.deviceList can briefly lag behind AudioManager.onAudioDevicesAdded.
        var usbDev = usbAudio.findUsbAudioDevice()
        if (usbDev == null) {
          delay(400L)
          usbDev = usbAudio.findUsbAudioDevice()
        }
        if (usbDev == null) {
          delay(600L)
          usbDev = usbAudio.findUsbAudioDevice()
        }
        val target = usbDev ?: return@runCatching
        if (usbAudio.hasPermission(target)) {
          PlaybackSession.onUsbPermissionGranted()
          return@runCatching
        }
        if (lastPermissionRequestedDeviceId == target.deviceId) return@runCatching
        if (!permissionRequestInFlight.compareAndSet(false, true)) return@runCatching
        lastPermissionRequestedDeviceId = target.deviceId
        usbAudio.requestPermission(target) { granted ->
          permissionRequestInFlight.set(false)
          if (granted) {
            PlaybackSession.onUsbPermissionGranted()
          } else {
            // Allow retrying on the next plug-in / toggle.
            lastPermissionRequestedDeviceId = null
          }
        }
      }.onFailure {
        permissionRequestInFlight.set(false)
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
