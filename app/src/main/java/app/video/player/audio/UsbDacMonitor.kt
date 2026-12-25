package app.video.player.audio

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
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
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Monitors USB DAC connections via [AudioManager.registerAudioDeviceCallback].
 * Prompts the user with an Accept / Refuse dialog instead of silently auto-enabling
 * [AudioPreferences.bitPerfectAudio], and requests USB host permission when enabled.
 */
class UsbDacMonitor(
  context: Context,
  private val audioPreferences: AudioPreferences,
) {
  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val mainHandler = Handler(Looper.getMainLooper())
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _isUsbDacConnected = MutableStateFlow(false)
  val isUsbDacConnected: StateFlow<Boolean> = _isUsbDacConnected.asStateFlow()
  @Volatile
  private var lastPermissionRequestedDeviceId: Int? = null
  private val permissionRequestInFlight = AtomicBoolean(false)
  @Volatile
  private var pendingPromptDacName: String? = null
  private var currentActivityRef: WeakReference<Activity>? = null
  private var activePromptDialog: AlertDialog? = null

  private val callback = object : AudioDeviceCallback() {
    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
      if (SystemClock.elapsedRealtime() < BitPerfectAudioManager.suppressDacEventsUntilMs) return
      if (addedDevices.any { it.isUsbDacSink() }) {
        val wasConnected = _isUsbDacConnected.value
        _isUsbDacConnected.value = true
        if (audioPreferences.bitPerfectAudio.get()) {
          clearPrompt()
          requestUsbHostPermissionIfNeeded()
        } else if (!wasConnected) {
          val dacName = getConnectedDacName(appContext) ?: "USB DAC"
          pendingPromptDacName = dacName
          showPendingPromptIfPossible()
        }
      }
    }

    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
      if (SystemClock.elapsedRealtime() < BitPerfectAudioManager.suppressDacEventsUntilMs) return
      val stillConnected = hasConnectedUsbDac()
      _isUsbDacConnected.value = stillConnected
      if (!stillConnected) {
        clearPrompt()
        lastPermissionRequestedDeviceId = null
        permissionRequestInFlight.set(false)
        if (audioPreferences.bitPerfectAutoEnabled.get()) {
          audioPreferences.bitPerfectAutoEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(false)
          PlaybackSession.onBitPerfectToggled(false)
        }
      }
    }
  }

  fun start() {
    val manager = audioManager ?: return
    manager.registerAudioDeviceCallback(callback, mainHandler)
    scope.launch {
      val connected = hasConnectedUsbDac()
      _isUsbDacConnected.value = connected
      if (connected) {
        if (audioPreferences.bitPerfectAudio.get()) {
          requestUsbHostPermissionIfNeeded()
        } else {
          pendingPromptDacName = getConnectedDacName(appContext) ?: "USB DAC"
          showPendingPromptIfPossible()
        }
      } else if (audioPreferences.bitPerfectAutoEnabled.get()) {
        audioPreferences.bitPerfectAutoEnabled.set(false)
        audioPreferences.bitPerfectAudio.set(false)
      }
    }
    // If the user enables Bit-Perfect while a DAC is already connected (e.g. from the Accept
    // popup, the audio player 3-dot menu, or Settings), request USB host permission right away.
    scope.launch {
      audioPreferences.bitPerfectAudio.changes().collect { enabled ->
        if (enabled) {
          clearPrompt()
          if (hasConnectedUsbDac()) {
            requestUsbHostPermissionIfNeeded()
          }
        }
      }
    }
  }

  fun stop() {
    clearPrompt()
    audioManager?.unregisterAudioDeviceCallback(callback)
  }

  fun onActivityResumed(activity: Activity) {
    currentActivityRef = WeakReference(activity)
    if (pendingPromptDacName != null && hasConnectedUsbDac() && !audioPreferences.bitPerfectAudio.get()) {
      showPendingPromptIfPossible()
    }
  }

  fun onActivityPaused(activity: Activity) {
    if (currentActivityRef?.get() === activity) {
      currentActivityRef = null
      dismissDialogOnly()
    }
  }

  private fun clearPrompt() {
    pendingPromptDacName = null
    dismissDialogOnly()
  }

  private fun dismissDialogOnly() {
    mainHandler.post {
      runCatching { activePromptDialog?.dismiss() }
      activePromptDialog = null
    }
  }

  private fun showPendingPromptIfPossible() {
    mainHandler.post {
      val dacName = pendingPromptDacName ?: return@post
      if (audioPreferences.bitPerfectAudio.get()) {
        pendingPromptDacName = null
        return@post
      }
      val activity = currentActivityRef?.get() ?: return@post
      if (activity.isFinishing || activity.isDestroyed) return@post
      if (activePromptDialog?.isShowing == true) return@post

      val isNight =
        (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
          Configuration.UI_MODE_NIGHT_YES
      val theme =
        if (isNight) {
          android.R.style.Theme_DeviceDefault_Dialog_Alert
        } else {
          android.R.style.Theme_DeviceDefault_Light_Dialog_Alert
        }

      val pm = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
      val needsBatteryExemption = pm?.isIgnoringBatteryOptimizations(appContext.packageName) == false

      val builder = AlertDialog.Builder(activity, theme)
        .setTitle("USB DAC Detected")
        .setMessage(
          buildString {
            append("$dacName is connected.\n\n")
            append("Enable Bit-Perfect Audio to bypass Android resampling? ")
            append("Select Refuse to keep standard audio output.\n\n")
            append("Bit-Perfect playback stays active in the background using a keep-alive media session.")
            if (needsBatteryExemption) {
              append("\n\nTip: On HyperOS / MIUI / ColorOS, tap \"Battery\" and choose \"No restrictions\" so the system never freezes USB playback.")
            }
          },
        )
        .setPositiveButton("Accept") { _, _ ->
          pendingPromptDacName = null
          activePromptDialog = null
          audioPreferences.bitPerfectAutoEnabled.set(true)
          audioPreferences.autoEqEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(true)
          PlaybackSession.onBitPerfectToggled(true)
        }
        .setNegativeButton("Refuse") { _, _ ->
          pendingPromptDacName = null
          activePromptDialog = null
          audioPreferences.bitPerfectAutoEnabled.set(false)
        }
        .setOnCancelListener {
          pendingPromptDacName = null
          activePromptDialog = null
          audioPreferences.bitPerfectAutoEnabled.set(false)
        }

      if (needsBatteryExemption) {
        builder.setNeutralButton("Battery") { _, _ ->
          runCatching {
            activity.startActivity(
              Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
          }
        }
      }

      val dialog = builder.create()

      activePromptDialog = dialog
      runCatching { dialog.show() }.onFailure { activePromptDialog = null }
    }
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
