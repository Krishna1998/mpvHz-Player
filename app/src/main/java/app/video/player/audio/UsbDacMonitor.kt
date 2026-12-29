package app.video.player.audio

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.video.player.R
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
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Monitors USB DAC connections via [AudioManager.registerAudioDeviceCallback].
 * Prompts the user with an Accept / Refuse dialog in the foreground or an interactive
 * notification in the background (Accept / Refuse / Turn On / Turn Off) instead of silently
 * auto-enabling [AudioPreferences.bitPerfectAudio], and requests USB host permission when enabled.
 */
class UsbDacMonitor(
  context: Context,
  private val audioPreferences: AudioPreferences,
) {
  private val appContext = context.applicationContext
  private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
  private val notificationManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
  private val mainHandler = Handler(Looper.getMainLooper())
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _isUsbDacConnected = MutableStateFlow(false)
  val isUsbDacConnected: StateFlow<Boolean> = _isUsbDacConnected.asStateFlow()
  @Volatile
  private var lastPermissionRequestedDeviceId: Int? = null
  private val permissionRequestInFlight = AtomicBoolean(false)
  @Volatile
  private var pendingPromptDacName: String? = null
  @Volatile
  private var acceptedThisConnection: Boolean = false
  private var currentActivityRef: WeakReference<Activity>? = null
  private var activePromptDialog: Dialog? = null
  private var receiverRegistered = false
  private val recheckDisconnectRunnable = Runnable {
    if (!isAnyUsbDacConnected()) {
      handleDacDisconnected()
    }
  }

  private val usbDetachReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      if (intent?.action != UsbManager.ACTION_USB_DEVICE_DETACHED) return
      // Physical unplug: bypass suppressDacEventsUntilMs because the cable is actually gone.
      val usbAudio = runCatching { UsbAudioDevice.getInstance(appContext) }.getOrNull()
      val hasUsbHostDac = runCatching { usbAudio?.findUsbAudioDevice() != null }.getOrDefault(false)
      if (!hasUsbHostDac) {
        handleDacDisconnected()
      } else {
        mainHandler.removeCallbacks(recheckDisconnectRunnable)
        mainHandler.postDelayed(recheckDisconnectRunnable, 300L)
      }
    }
  }

  private val actionReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
      when (intent?.action) {
        ACTION_ACCEPT -> {
          pendingPromptDacName = null
          acceptedThisConnection = true
          dismissDialogOnly()
          audioPreferences.bitPerfectAutoEnabled.set(true)
          audioPreferences.autoEqEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(true)
          val hasUsbPerm = runCatching {
            val usbAudio = UsbAudioDevice.getInstance(appContext)
            usbAudio.findUsbAudioDevice()?.let { usbAudio.hasPermission(it) } == true
          }.getOrDefault(false)
          // If USB permission is not yet granted, wait for Android's OK callback (which calls
          // PlaybackSession.onUsbPermissionGranted()) instead of failing/stopping active playback.
          if (hasUsbPerm) {
            PlaybackSession.onBitPerfectToggled(true)
          }
          if (hasConnectedUsbDac()) {
            showActiveToggleNotification(getConnectedDacName(appContext) ?: "USB DAC")
          } else {
            cancelNotification()
          }
        }
        ACTION_REFUSE -> {
          pendingPromptDacName = null
          acceptedThisConnection = false
          dismissDialogOnly()
          audioPreferences.bitPerfectAutoEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(false)
          PlaybackSession.onBitPerfectToggled(false)
          scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { UsbAudioDevice.getInstance(appContext).restoreAfterKilledSessionIfNeeded() }
          }
          cancelNotification()
        }
        ACTION_TURN_OFF -> {
          pendingPromptDacName = null
          acceptedThisConnection = false
          dismissDialogOnly()
          audioPreferences.bitPerfectAutoEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(false)
          PlaybackSession.onBitPerfectToggled(false)
          if (hasConnectedUsbDac()) {
            showOffToggleNotification(getConnectedDacName(appContext) ?: "USB DAC")
          } else {
            cancelNotification()
          }
        }
      }
    }
  }

  private val callback = object : AudioDeviceCallback() {
    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
      if (SystemClock.elapsedRealtime() < BitPerfectAudioManager.suppressDacEventsUntilMs) return
      if (addedDevices.any { it.isUsbDacSink() }) {
        val wasConnected = _isUsbDacConnected.value
        _isUsbDacConnected.value = true
        val dacName = getConnectedDacName(appContext) ?: "USB DAC"
        if (!wasConnected) {
          // Strict Accept-first: every fresh plug-in starts with Bit-Perfect OFF until the user
          // explicitly accepts (prevents both silent auto-enable and premature USB permission prompts).
          acceptedThisConnection = false
          audioPreferences.bitPerfectAutoEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(false)
          PlaybackSession.onBitPerfectToggled(false)
          pendingPromptDacName = dacName
          showPendingPromptIfPossible()
        } else if (audioPreferences.bitPerfectAudio.get() && acceptedThisConnection) {
          clearPrompt()
          requestUsbHostPermissionIfNeeded()
          showActiveToggleNotification(dacName)
        }
      }
    }

    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
      val now = SystemClock.elapsedRealtime()
      val suppressUntil = BitPerfectAudioManager.suppressDacEventsUntilMs
      if (now < suppressUntil) {
        // Re-check once the suppression window expires so a real unplug during pause/switch
        // still clears the notification and auto-enabled Bit-Perfect state.
        mainHandler.removeCallbacks(recheckDisconnectRunnable)
        mainHandler.postDelayed(recheckDisconnectRunnable, (suppressUntil - now + 150L).coerceAtLeast(150L))
        return
      }
      val removedUsbDac = removedDevices.any { it.isUsbDacSink() }
      val stillConnected = hasConnectedUsbDac()
      if (!stillConnected) {
        handleDacDisconnected(forcePause = removedUsbDac)
      } else {
        _isUsbDacConnected.value = true
      }
    }
  }

  private fun isAnyUsbDacConnected(): Boolean {
    if (hasConnectedUsbDac()) return true
    return runCatching { UsbAudioDevice.getInstance(appContext).findUsbAudioDevice() != null }
      .getOrDefault(false)
  }

  private fun hasAnyDacSessionState(): Boolean =
    _isUsbDacConnected.value ||
      acceptedThisConnection ||
      pendingPromptDacName != null ||
      PlaybackSession.currentBitPerfectUserspaceUsb ||
      audioPreferences.bitPerfectAudio.get() ||
      audioPreferences.bitPerfectAutoEnabled.get()

  private fun handleDacDisconnected(forcePause: Boolean = false) {
    val wasConnected = hasAnyDacSessionState()
    mainHandler.removeCallbacks(recheckDisconnectRunnable)
    _isUsbDacConnected.value = false
    acceptedThisConnection = false
    clearPrompt()
    cancelNotification()
    lastPermissionRequestedDeviceId = null
    permissionRequestInFlight.set(false)
    // Always reset Bit-Perfect on physical disconnect (even if toggled manually) so re-plugging
    // an IEM/DAC never silently resumes Bit-Perfect before the user accepts.
    val wasBitPerfectRunning =
      PlaybackSession.currentBitPerfectUserspaceUsb || PlaybackSession.isBitPerfectActive
    val wasPlayingNow = PlaybackSession.state.value.let { it.currentItem != null && !it.paused }
    if (audioPreferences.bitPerfectAutoEnabled.get() ||
      audioPreferences.bitPerfectAudio.get() ||
      PlaybackSession.currentBitPerfectUserspaceUsb
    ) {
      audioPreferences.bitPerfectAutoEnabled.set(false)
      audioPreferences.bitPerfectAudio.set(false)
      PlaybackSession.onBitPerfectToggled(false, pauseOnSwitch = true)
    }
    // Pause active video or standard libmpv audio playback ONLY when a USB DAC actually
    // disconnected (never on an ordinary app resume when no DAC was plugged in).
    if (wasConnected || forcePause) {
      val sessionState = PlaybackSession.state.value
      if (sessionState.currentItem != null && !sessionState.paused) {
        Log.i(TAG, "USB DAC disconnected while playing; pausing active playback")
        PlaybackSession.setPropertyBoolean("pause", true)
      }
    }
    if (wasBitPerfectRunning && wasPlayingNow) {
      showDisconnectCooldownPopup()
    }
  }

  private var activeCooldownDialog: Dialog? = null
  private var cooldownCountdownRunnable: Runnable? = null
  private var lastCooldownShownAtMs: Long = 0L

  private fun dismissCooldownDialog() {
    cooldownCountdownRunnable?.let { mainHandler.removeCallbacks(it) }
    cooldownCountdownRunnable = null
    activeCooldownDialog?.let { dlg -> runCatching { if (dlg.isShowing) dlg.dismiss() } }
    activeCooldownDialog = null
  }

  private fun showDisconnectCooldownPopup() {
    mainHandler.post {
      val nowMs = SystemClock.elapsedRealtime()
      if (nowMs - lastCooldownShownAtMs < 2_500L) {
        return@post
      }
      lastCooldownShownAtMs = nowMs
      dismissCooldownDialog()
      val activity = currentActivityRef?.get()
      if (activity == null || activity.isFinishing || activity.isDestroyed) {
        Log.i(TAG, "Showing USB DAC disconnect cooldown toast (no foreground activity)")
        android.widget.Toast.makeText(
          appContext,
          "USB DAC disconnected — switching to speaker (wait 2s before Play)",
          android.widget.Toast.LENGTH_SHORT,
        ).show()
        return@post
      }
      Log.i(TAG, "Showing USB DAC disconnect cooldown dialog")
      val isNight =
        (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
          Configuration.UI_MODE_NIGHT_YES
      val density = activity.resources.displayMetrics.density
      fun dp(v: Int): Int = (v * density).toInt()

      val cardBg = if (isNight) Color.parseColor("#1D1B22") else Color.parseColor("#FFFFFF")
      val warnStroke = if (isNight) Color.parseColor("#99FFB74D") else Color.parseColor("#D97706")
      val titleColor = if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#111827")
      val bodyColor = if (isNight) Color.parseColor("#E6E1E5") else Color.parseColor("#374151")
      val pillBg = if (isNight) Color.parseColor("#2E2110") else Color.parseColor("#FEF3C7")
      val pillText = if (isNight) Color.parseColor("#FFD180") else Color.parseColor("#92400E")

      val dialog = Dialog(activity).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
      }

      val card = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(22), dp(20), dp(22), dp(20))
        background = GradientDrawable().apply {
          cornerRadius = dp(22).toFloat()
          setColor(cardBg)
          setStroke(dp(1), warnStroke)
        }
      }

      card.addView(
        TextView(activity).apply {
          text = "USB DAC Disconnected"
          setTextColor(titleColor)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
          setTypeface(typeface, Typeface.BOLD)
          gravity = Gravity.CENTER
        },
      )

      card.addView(
        TextView(activity).apply {
          text = "Audio is paused and switching back to your phone speaker. Please wait a moment before pressing Play."
          setTextColor(bodyColor)
          setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
          gravity = Gravity.CENTER
          setPadding(0, dp(8), 0, dp(14))
        },
      )

      val countdownPill = TextView(activity).apply {
        text = "Ready in 2s"
        setTextColor(pillText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(18), dp(8), dp(18), dp(8))
        background = GradientDrawable().apply {
          cornerRadius = dp(999).toFloat()
          setColor(pillBg)
          setStroke(dp(1), warnStroke)
        }
      }
      card.addView(countdownPill)
      dialog.setContentView(card)

      var remainingSec = 2
      val tickRunnable = object : Runnable {
        override fun run() {
          remainingSec--
          if (remainingSec > 0 && dialog.isShowing) {
            countdownPill.text = "Ready in ${remainingSec}s"
            mainHandler.postDelayed(this, 1_000L)
          } else {
            dismissCooldownDialog()
          }
        }
      }
      cooldownCountdownRunnable = tickRunnable
      dialog.setOnDismissListener {
        cooldownCountdownRunnable?.let { mainHandler.removeCallbacks(it) }
        cooldownCountdownRunnable = null
        if (activeCooldownDialog === dialog) activeCooldownDialog = null
      }
      val maxWidthPx = (activity.resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(dp(420))
      activeCooldownDialog = dialog
      runCatching {
        dialog.show()
        dialog.window?.setLayout(maxWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        mainHandler.postDelayed(tickRunnable, 1_000L)
      }.onFailure {
        Log.e(TAG, "Failed to show USB DAC disconnect cooldown dialog", it)
        dismissCooldownDialog()
      }
    }
  }

  fun start() {
    activeInstance = WeakReference(this)
    ensureNotificationChannel()
    if (!receiverRegistered) {
      val filter = IntentFilter().apply {
        addAction(ACTION_ACCEPT)
        addAction(ACTION_REFUSE)
        addAction(ACTION_TURN_OFF)
      }
      ContextCompat.registerReceiver(appContext, actionReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
      ContextCompat.registerReceiver(
        appContext,
        usbDetachReceiver,
        IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED),
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      receiverRegistered = true
    }
    val manager = audioManager ?: return
    manager.registerAudioDeviceCallback(callback, mainHandler)
    scope.launch {
      // Cold start: never silently auto-enable Bit-Perfect (or trigger Android's USB permission
      // popup) from a leftover preference value; always require explicit Accept for this session.
      acceptedThisConnection = false
      if (audioPreferences.bitPerfectAutoEnabled.get() || audioPreferences.bitPerfectAudio.get()) {
        audioPreferences.bitPerfectAutoEnabled.set(false)
        audioPreferences.bitPerfectAudio.set(false)
        PlaybackSession.onBitPerfectToggled(false)
      }
      val connected = hasConnectedUsbDac()
      _isUsbDacConnected.value = connected
      if (connected) {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
          runCatching { UsbAudioDevice.getInstance(appContext).restoreAfterKilledSessionIfNeeded() }
        }
        val dacName = getConnectedDacName(appContext) ?: "USB DAC"
        pendingPromptDacName = dacName
        showPendingPromptIfPossible()
      }
    }
    // If the user enables Bit-Perfect while a DAC is already connected (e.g. from the Accept
    // popup, the notification, the audio player 3-dot menu, or Settings), request USB host
    // permission right away and keep the toggle notification in sync.
    scope.launch {
      // Skip the initial emission from Preference.changes() so start() does not overwrite the
      // Accept / Refuse prompt with the "Turn On" toggle notification.
      audioPreferences.bitPerfectAudio.changes().drop(1).collect { enabled ->
        if (_isUsbDacConnected.value && hasConnectedUsbDac()) {
          val dacName = getConnectedDacName(appContext) ?: "USB DAC"
          if (enabled) {
            acceptedThisConnection = true
            clearPrompt()
            requestUsbHostPermissionIfNeeded()
            showActiveToggleNotification(dacName)
          } else {
            acceptedThisConnection = false
            if (pendingPromptDacName == null) {
              showOffToggleNotification(dacName)
            }
          }
        } else {
          cancelNotification()
        }
      }
    }
  }

  fun stop() {
    if (activeInstance?.get() === this) activeInstance = null
    mainHandler.removeCallbacks(recheckDisconnectRunnable)
    dismissCooldownDialog()
    clearPrompt()
    cancelNotification()
    if (receiverRegistered) {
      runCatching { appContext.unregisterReceiver(actionReceiver) }
      runCatching { appContext.unregisterReceiver(usbDetachReceiver) }
      receiverRegistered = false
    }
    audioManager?.unregisterAudioDeviceCallback(callback)
  }

  fun onActivityResumed(activity: Activity) {
    currentActivityRef = WeakReference(activity)
    if (!isAnyUsbDacConnected()) {
      // Only handle disconnect when a DAC was actually connected/active before; otherwise
      // returning from another app while listening on phone speaker would pause playback.
      if (hasAnyDacSessionState()) {
        handleDacDisconnected()
      }
      return
    }
    if (pendingPromptDacName != null && !audioPreferences.bitPerfectAudio.get()) {
      showPendingPromptIfPossible()
    }
  }

  fun onActivityPaused(activity: Activity) {
    if (currentActivityRef?.get() === activity) {
      currentActivityRef = null
      dismissCooldownDialog()
      dismissDialogOnly()
      val dacName = pendingPromptDacName
      if (dacName != null && hasConnectedUsbDac() && !audioPreferences.bitPerfectAudio.get()) {
        showPromptNotification(dacName)
      }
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
        showActiveToggleNotification(dacName)
        return@post
      }
      val activity = currentActivityRef?.get()
      if (activity == null || activity.isFinishing || activity.isDestroyed) {
        // App is in the background: Android forbids background AlertDialogs, so surface an
        // interactive notification with Accept / Refuse actions instead.
        showPromptNotification(dacName)
        return@post
      }
      if (activePromptDialog?.isShowing == true) return@post

      // Foreground dialog will be visible; dismiss any duplicate prompt notification.
      cancelNotification()

      val isNight =
        (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
          Configuration.UI_MODE_NIGHT_YES
      val density = activity.resources.displayMetrics.density
      fun dp(v: Int): Int = (v * density).toInt()

      val cardBg = if (isNight) Color.parseColor("#1D1B22") else Color.parseColor("#FFFFFF")
      val cardStroke = if (isNight) Color.parseColor("#40FFFFFF") else Color.parseColor("#1F000000")
      val titleColor = if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#111827")
      val bodyColor = if (isNight) Color.parseColor("#E6E1E5") else Color.parseColor("#374151")
      val warnBg = if (isNight) Color.parseColor("#2E2110") else Color.parseColor("#FEF3C7")
      val warnStroke = if (isNight) Color.parseColor("#80FFB74D") else Color.parseColor("#D97706")
      val warnText = if (isNight) Color.parseColor("#FFD180") else Color.parseColor("#92400E")
      val acceptBg = if (isNight) Color.parseColor("#10B981") else Color.parseColor("#059669")
      val acceptText = Color.parseColor("#FFFFFF")
      val refuseStroke = if (isNight) Color.parseColor("#99FFFFFF") else Color.parseColor("#6B7280")
      val refuseText = if (isNight) Color.parseColor("#FFFFFF") else Color.parseColor("#111827")

      val dialog = Dialog(activity).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setCancelable(true)
        setCanceledOnTouchOutside(false)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
      }

      val card = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(22), dp(22), dp(22), dp(18))
        background = GradientDrawable().apply {
          cornerRadius = dp(24).toFloat()
          setColor(cardBg)
          setStroke(dp(1), cardStroke)
        }
      }

      val titleView = TextView(activity).apply {
        text = "USB DAC Detected"
        setTextColor(titleColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        setTypeface(typeface, Typeface.BOLD)
      }
      card.addView(titleView)

      val subView = TextView(activity).apply {
        text = "$dacName is connected.\n\nEnable Bit-Perfect Audio to bypass Android resampling? Tap Refuse to keep standard audio output."
        setTextColor(bodyColor)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        setLineSpacing(dp(2).toFloat(), 1.1f)
        setPadding(0, dp(10), 0, dp(12))
      }
      card.addView(subView)

      val warnView = TextView(activity).apply {
        text = "⚠ Important: Accept only if you have a USB DAC. Pause playback here before playing video or audio in another app so sound switches over cleanly."
        setTextColor(warnText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = GradientDrawable().apply {
          cornerRadius = dp(12).toFloat()
          setColor(warnBg)
          setStroke(dp(1), warnStroke)
        }
      }
      card.addView(warnView)

      val buttonRow = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END
        setPadding(0, dp(18), 0, 0)
      }

      val refuseBtn = TextView(activity).apply {
        text = "Refuse"
        setTextColor(refuseText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(20), dp(11), dp(20), dp(11))
        background = GradientDrawable().apply {
          cornerRadius = dp(999).toFloat()
          setColor(Color.TRANSPARENT)
          setStroke(dp(1), refuseStroke)
        }
        setOnClickListener {
          pendingPromptDacName = null
          acceptedThisConnection = false
          activePromptDialog = null
          audioPreferences.bitPerfectAutoEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(false)
          PlaybackSession.onBitPerfectToggled(false)
          scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { UsbAudioDevice.getInstance(appContext).restoreAfterKilledSessionIfNeeded() }
          }
          cancelNotification()
          runCatching { dialog.dismiss() }
        }
      }

      val acceptBtn = TextView(activity).apply {
        text = "Accept (5s)"
        isEnabled = false
        alpha = 0.45f
        setTextColor(acceptText)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(24), dp(11), dp(24), dp(11))
        background = GradientDrawable().apply {
          cornerRadius = dp(999).toFloat()
          setColor(acceptBg)
        }
        setOnClickListener {
          if (!isEnabled) return@setOnClickListener
          pendingPromptDacName = null
          acceptedThisConnection = true
          activePromptDialog = null
          audioPreferences.bitPerfectAutoEnabled.set(true)
          audioPreferences.autoEqEnabled.set(false)
          audioPreferences.bitPerfectAudio.set(true)
          val hasUsbPerm = runCatching {
            val usbAudio = UsbAudioDevice.getInstance(appContext)
            usbAudio.findUsbAudioDevice()?.let { usbAudio.hasPermission(it) } == true
          }.getOrDefault(false)
          if (hasUsbPerm) {
            PlaybackSession.onBitPerfectToggled(true)
          }
          showActiveToggleNotification(dacName)
          runCatching { dialog.dismiss() }
        }
      }

      var remainingSec = 5
      val countdownRunnable = object : Runnable {
        override fun run() {
          remainingSec--
          if (remainingSec > 0) {
            acceptBtn.text = "Accept (${remainingSec}s)"
            mainHandler.postDelayed(this, 1_000L)
          } else {
            acceptBtn.text = "Accept"
            acceptBtn.isEnabled = true
            acceptBtn.alpha = 1f
          }
        }
      }

      buttonRow.addView(
        refuseBtn,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
          marginEnd = dp(10)
        },
      )
      buttonRow.addView(
        acceptBtn,
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT),
      )
      card.addView(buttonRow)

      dialog.setOnCancelListener {
        mainHandler.removeCallbacks(countdownRunnable)
        pendingPromptDacName = null
        activePromptDialog = null
      }
      dialog.setOnDismissListener {
        mainHandler.removeCallbacks(countdownRunnable)
      }
      dialog.setContentView(card)

      val maxWidthPx = (activity.resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(dp(440))
      activePromptDialog = dialog
      runCatching {
        dialog.show()
        dialog.window?.setLayout(maxWidthPx, ViewGroup.LayoutParams.WRAP_CONTENT)
        mainHandler.postDelayed(countdownRunnable, 1_000L)
      }.onFailure {
        mainHandler.removeCallbacks(countdownRunnable)
        activePromptDialog = null
      }
    }
  }

  private fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = notificationManager ?: return
    if (manager.getNotificationChannel(PROMPT_CHANNEL_ID) == null) {
      val promptChannel = NotificationChannel(
        PROMPT_CHANNEL_ID,
        "USB DAC Prompts",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Accept / Refuse prompt when a USB DAC is connected in the background"
        setSound(null, null)
        enableVibration(true)
        setShowBadge(false)
      }
      manager.createNotificationChannel(promptChannel)
    }
    if (manager.getNotificationChannel(CHANNEL_ID) == null) {
      val toggleChannel = NotificationChannel(
        CHANNEL_ID,
        "USB DAC Bit-Perfect",
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = "Quick Turn On / Turn Off toggle for USB DAC Bit-Perfect Audio"
        setSound(null, null)
        enableVibration(false)
        setShowBadge(false)
      }
      manager.createNotificationChannel(toggleChannel)
    }
  }

  private fun canPostNotifications(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
      PackageManager.PERMISSION_GRANTED
  }

  private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
    val intent = Intent(action).setPackage(appContext.packageName)
    return PendingIntent.getBroadcast(
      appContext,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun launchAppPendingIntent(): PendingIntent? {
    val launchIntent = appContext.packageManager.getLaunchIntentForPackage(appContext.packageName) ?: return null
    launchIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(
      appContext,
      REQ_OPEN_APP,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun showPromptNotification(dacName: String) {
    if (!canPostNotifications()) {
      Log.e(TAG, "Cannot post USB DAC prompt notification: POST_NOTIFICATIONS denied")
      return
    }
    ensureNotificationChannel()
    val manager = notificationManager ?: return
    val notification = NotificationCompat.Builder(appContext, PROMPT_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_monochrome)
      .setContentTitle("USB DAC Detected: $dacName")
      .setContentText("Enable Bit-Perfect Audio? Tap Accept or Refuse.")
      .setStyle(
        NotificationCompat.BigTextStyle().bigText(
          "Enable Bit-Perfect Audio to bypass Android resampling.\n" +
            "Important: Pause playback here before playing a video in another app (YouTube/browser) for proper audio.",
        ),
      )
      .setCategory(NotificationCompat.CATEGORY_STATUS)
      .setPriority(NotificationCompat.PRIORITY_HIGH)
      .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
      .setOngoing(false)
      .setAutoCancel(false)
      .setOnlyAlertOnce(false)
      .setContentIntent(launchAppPendingIntent())
      .addAction(0, "Accept", actionPendingIntent(ACTION_ACCEPT, REQ_ACCEPT))
      .addAction(0, "Refuse", actionPendingIntent(ACTION_REFUSE, REQ_REFUSE))
      .build()
    runCatching { manager.notify(NOTIFICATION_ID, notification) }
      .onFailure { Log.e(TAG, "Failed to post USB DAC prompt notification", it) }
  }

  private fun showActiveToggleNotification(dacName: String) {
    if (!canPostNotifications()) return
    ensureNotificationChannel()
    val manager = notificationManager ?: return
    val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_monochrome)
      .setContentTitle("Bit-Perfect Audio ON • $dacName")
      .setContentText("Pause here before playing videos in other apps for proper audio.")
      .setStyle(
        NotificationCompat.BigTextStyle().bigText(
          "Bit-Perfect Audio is ON for $dacName.\n" +
            "Important: Pause playback here before playing a video in another app (YouTube/browser) for proper audio.",
        ),
      )
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setSilent(true)
      .setOngoing(false)
      .setOnlyAlertOnce(true)
      .setContentIntent(launchAppPendingIntent())
      .addAction(0, "Turn Off", actionPendingIntent(ACTION_TURN_OFF, REQ_TURN_OFF))
      .build()
    runCatching { manager.notify(NOTIFICATION_ID, notification) }
  }

  private fun showOffToggleNotification(dacName: String) {
    if (!canPostNotifications()) return
    ensureNotificationChannel()
    val manager = notificationManager ?: return
    val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_monochrome)
      .setContentTitle("Bit-Perfect Audio OFF • $dacName")
      .setContentText("Using standard Android audio output. Tap Turn On to enable Bit-Perfect.")
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setSilent(true)
      .setOngoing(false)
      .setOnlyAlertOnce(true)
      .setContentIntent(launchAppPendingIntent())
      .addAction(0, "Turn On", actionPendingIntent(ACTION_ACCEPT, REQ_ACCEPT))
      .build()
    runCatching { manager.notify(NOTIFICATION_ID, notification) }
  }

  private fun cancelNotification() {
    runCatching { notificationManager?.cancel(NOTIFICATION_ID) }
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
            // Allow retrying on the next plug-in / toggle and avoid leaving Bit-Perfect falsely ON.
            lastPermissionRequestedDeviceId = null
            audioPreferences.bitPerfectAutoEnabled.set(false)
            audioPreferences.bitPerfectAudio.set(false)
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
    private const val TAG = "UsbDacMonitor"
    private const val PROMPT_CHANNEL_ID = "usb_dac_bit_perfect_prompt"
    private const val CHANNEL_ID = "usb_dac_bit_perfect"
    private const val NOTIFICATION_ID = 4207
    private const val ACTION_ACCEPT = "app.video.player.action.USB_DAC_ACCEPT"
    private const val ACTION_REFUSE = "app.video.player.action.USB_DAC_REFUSE"
    private const val ACTION_TURN_OFF = "app.video.player.action.USB_DAC_TURN_OFF"
    private const val REQ_ACCEPT = 4201
    private const val REQ_REFUSE = 4202
    private const val REQ_TURN_OFF = 4203
    private const val REQ_OPEN_APP = 4204

    @Volatile
    private var activeInstance: WeakReference<UsbDacMonitor>? = null

    /**
     * Triggers the 2s USB DAC disconnect cooldown dialog directly when the direct USB stream
     * hits ENODEV before Android delivers ACTION_USB_DEVICE_DETACHED / onAudioDevicesRemoved.
     */
    fun notifyBitPerfectStreamDisconnected() {
      activeInstance?.get()?.showDisconnectCooldownPopup()
    }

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

    /** Returns true if any USB audio output sink or UAC host device is currently attached. */
    fun hasAnyUsbAudioDevice(context: Context): Boolean {
      val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      val outputs = manager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
      val hasAudioSink =
        outputs.any {
          it.isSink &&
            (it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
              it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
              it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY)
        }
      if (hasAudioSink) return true
      return runCatching {
        UsbAudioDevice.getInstance(context).findUsbAudioDevice() != null
      }.getOrDefault(false)
    }
  }
}
