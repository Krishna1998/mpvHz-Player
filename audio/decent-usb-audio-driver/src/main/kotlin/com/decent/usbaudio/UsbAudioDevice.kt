package com.decent.usbaudio

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.util.Log


/**
 * Manages the lifecycle of a USB Audio Class device for bit-perfect output.
 *
 * Responsibilities:
 * - Discover connected USB audio devices
 * - Request user permission via [UsbManager.requestPermission]
 * - Open the device and extract endpoint/interface info
 * - Provide the file descriptor and endpoint addresses to [UsbAudioStream]
 *
 * This class does NOT perform audio I/O — that's handled by the native layer
 * via [UsbAudioStream].
 *
 * @author DecentPlayer project
 */
class UsbAudioDevice private constructor(private val context: Context) {

    private var usbManager: UsbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private var connection: UsbDeviceConnection? = null
    private var currentDevice: UsbDevice? = null
    private var claimedInterface: UsbInterface? = null
    private var claimedControlInterface: UsbInterface? = null
    /**
     * bInterfaceNumber of the PLAYBACK AudioStreaming interface (-1 = unknown).
     * USB headset-style dongles also expose a CAPTURE (microphone) AS
     * interface; every alt-setting/descriptor operation must stay on the
     * playback one or the driver ends up driving the microphone.
     */
    @Volatile private var playbackInterfaceId: Int = -1
    @Volatile private var audioControlInterfaceId: Int = 0

    /** UAC version of the open device (100 / 200 / 300, 0 = unknown). */
    @Volatile var currentUacVersion: Int = 0
        private set

    /** Discovered playback Feature Unit hardware volume descriptor, if supported. */
    private class HardwareVolumeControl(
        val unitId: Int,
        val isUac2: Boolean,
        val volumeChannels: List<Int>,
        val muteChannels: List<Int>,
        val minRaw: Int,
        val maxRaw: Int,
        val effectiveMaxRaw: Int,
        val resRaw: Int,
    ) {
        val minDb: Float get() = minRaw / 256f
        val maxDb: Float get() = effectiveMaxRaw / 256f
    }

    private val volumeLock = Any()
    @Volatile private var hardwareVolume: HardwareVolumeControl? = null
    @Volatile private var lastHwVolumeRaw: Int = Int.MIN_VALUE
    @Volatile private var lastHwMuted: Boolean? = null
    @Volatile private var initialHwVolumeRaw: Int? = null
    @Volatile private var activeDeviceKey: String? = null
    private val hwRestorePrefs by lazy(LazyThreadSafetyMode.NONE) {
        context.applicationContext.getSharedPreferences("usb_dac_hw_restore", Context.MODE_PRIVATE)
    }

    /** True when the connected DAC exposes a usable playback UAC 1.0/2.0 hardware volume control. */
    val supportsHardwareVolume: Boolean
        get() = hardwareVolume != null

    /** Hardware volume range in dB (minDb, effectiveMaxDb), or null if unsupported. */
    val hardwareVolumeRangeDb: Pair<Float, Float>?
        get() = hardwareVolume?.let { it.minDb to it.maxDb }

    /** Per playback alt: sample rates from the UAC1 Format Type I descriptor (empty = not stated). */
    private var parsedAltRates: Map<Int, AltRates> = emptyMap()
    private var parsedAltChannels: Map<Int, Int> = emptyMap()
    @Volatile var lastRateWriteTrusted: Boolean = false
        private set

    private class AltRates(val discrete: List<Int>, val min: Int, val max: Int) {
        fun accepts(rate: Int): Boolean =
            if (discrete.isNotEmpty()) rate in discrete else min in 1..rate && rate <= max
        override fun toString(): String =
            if (discrete.isNotEmpty()) discrete.joinToString("/") else "$min-$max"
    }

    /** Human-readable trace of the last open/rate negotiation (copied from the signal-path page). */
    private val trace = StringBuilder()
    private fun trace(line: String) {
        synchronized(trace) {
            if (trace.length > 6000) trace.setLength(0)
            trace.append(line).append('\n')
        }
        Log.i(TAG, line)
    }

    /** Why the last [openDevice] returned null (for the signal-path page). */
    @Volatile var lastOpenError: String? = null
        private set

    companion object {
        private const val TAG = "UsbAudioDevice"
        private const val ACTION_USB_PERMISSION_SUFFIX = ".USB_AUDIO_PERMISSION"
        private const val CONTROL_TIMEOUT_MS = 100

        @Volatile
        private var instance: UsbAudioDevice? = null

        /**
         * DACs that get their async feedback endpoint polled while streaming.
         * Opt-in per device because polling disrupted ISO timing on other
         * hardware (#161).
         */
        private val CONTINUOUS_FEEDBACK_DEVICES = setOf(
            0x2fc6 to 0xf82d, // Luxury & Precision UAC Device (#474)
            0x2d87 to 0x003b, // Cayin RU3 UAC 2.0
        )

        fun needsContinuousFeedback(vendorId: Int, productId: Int): Boolean =
            (vendorId to productId) in CONTINUOUS_FEEDBACK_DEVICES

        /**
         * Get the singleton instance. All callers share the same connection
         * share the same connection and fd, preventing ENODEV from competing opens.
         */
        fun getInstance(context: Context): UsbAudioDevice {
            return instance ?: synchronized(this) {
                instance ?: UsbAudioDevice(context.applicationContext).also { instance = it }
            }
        }
    }


    /**
     * Find the first connected USB audio output device.
     *
     * Scans all USB devices for one with an AudioStreaming interface
     * (class=1, subclass=2) that has an isochronous OUT endpoint.
     *
     * @return The USB device, or null if none found.
     */
    fun findUsbAudioDevice(): UsbDevice? {
        for (device in usbManager.deviceList.values) {
            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                // USB Audio Class: class=1 (Audio), subclass=2 (AudioStreaming)
                if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                    iface.interfaceSubclass == 2) {
                    Log.i(TAG, "Found USB audio device: ${device.productName} " +
                            "(vendor=0x${device.vendorId.toString(16)}, " +
                            "product=0x${device.productId.toString(16)})")
                    return device
                }
            }
        }
        Log.d(TAG, "No USB audio device found")
        return null
    }

    /**
     * Check if we already have permission to access the device.
     */
    fun hasPermission(device: UsbDevice): Boolean {
        return usbManager.hasPermission(device)
    }

    /**
     * Request permission from the user to access the USB device.
     *
     * @param device   The USB device to request access for.
     * @param callback Called with true if permission granted, false otherwise.
     */
    fun requestPermission(device: UsbDevice, callback: (Boolean) -> Unit) {
        if (usbManager.hasPermission(device)) {
            Log.i(TAG, "Permission already granted for ${device.productName}")
            callback(true)
            return
        }

        val intent = Intent(context.packageName + ACTION_USB_PERMISSION_SUFFIX)
        intent.setPackage(context.packageName)
        val permissionIntent = PendingIntent.getBroadcast(
                context, 0,
                intent,
                PendingIntent.FLAG_MUTABLE
        )

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == context.packageName + ACTION_USB_PERMISSION_SUFFIX) {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    Log.i(TAG, "USB permission result: granted=$granted for ${device.productName}")
                    runCatching { context.unregisterReceiver(this) }
                    callback(granted)
                }
            }
        }

        val filter = IntentFilter(context.packageName + ACTION_USB_PERMISSION_SUFFIX)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }

        usbManager.requestPermission(device, permissionIntent)
        Log.i(TAG, "Permission requested for ${device.productName}")
    }

    /**
     * Open the USB device and extract all information needed for audio I/O.
     *
     * Finds the AudioStreaming interface, locates the isochronous OUT and
     * feedback IN endpoints, and returns everything the native layer needs.
     *
     * @param device The USB audio device to open.
     * @return Device info with fd and endpoint addresses, or null on failure.
     */
    /** Cached device info from the last successful openDevice() call. */
    private var cachedDeviceInfo: UsbAudioDeviceInfo? = null

    fun openDevice(device: UsbDevice): UsbAudioDeviceInfo? {
        // Return cached info if already open with valid connection
        val cached = cachedDeviceInfo
        if (cached != null && connection != null) {
            Log.i(TAG, "Device already open, reusing fd=${cached.fd}")
            return cached
        }
        // Close any stale connection before opening new
        closeDevice()
        lastOpenError = null
        val conn = usbManager.openDevice(device)
        if (conn == null) {
            Log.e(TAG, "Failed to open device ${device.productName}")
            lastOpenError = "Android refused to open the device"
            return null
        }
        // The playback AS interface is the one owning an isochronous OUT
        // endpoint in some alt setting (capture interfaces only have IN).
        playbackInterfaceId = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull { iface ->
                iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                    iface.interfaceSubclass == 2 &&
                    (0 until iface.endpointCount).any { e ->
                        val ep = iface.getEndpoint(e)
                        ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC && ep.direction == UsbConstants.USB_DIR_OUT
                    }
            }?.id ?: -1
        Log.i(TAG, "Playback AudioStreaming interface: $playbackInterfaceId")

        if (currentDevice?.vendorId != device.vendorId || currentDevice?.productId != device.productId) {
            cachedSupportedRates = emptyList()
            cachedRawSupportedRates = emptyList()
        }

        // Find the AudioStreaming interface and its endpoints
        var streamingInterface: UsbInterface? = null
        var endpointOut = -1
        var endpointFeedback = -1
        var maxPacketSize = 0
        var altSettingCount = 0

        // Count alternate settings for the streaming interface
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2 && isPlaybackId(iface.id)) {
                altSettingCount++

                // Look for endpoints in non-zero alt settings
                if (iface.endpointCount > 0 && streamingInterface == null) {
                    streamingInterface = iface

                    for (e in 0 until iface.endpointCount) {
                        val ep = iface.getEndpoint(e)
                        when {
                            // Isochronous OUT endpoint (audio data)
                            ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                                    ep.direction == UsbConstants.USB_DIR_OUT -> {
                                endpointOut = ep.address
                                maxPacketSize = ep.maxPacketSize
                                Log.i(TAG, "Found ISO OUT endpoint: address=0x${ep.address.toString(16)}, " +
                                        "maxPacket=$maxPacketSize, interval=${ep.interval}")
                            }
                            // Isochronous IN endpoint (feedback)
                            ep.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                                    ep.direction == UsbConstants.USB_DIR_IN -> {
                                endpointFeedback = ep.address
                                Log.i(TAG, "Found ISO IN (feedback) endpoint: address=0x${ep.address.toString(16)}, " +
                                        "interval=${ep.interval}")
                            }
                        }
                    }
                }
            }
        }

        if (streamingInterface == null || endpointOut < 0) {
            Log.e(TAG, "No suitable AudioStreaming interface/endpoint found")
            lastOpenError = "no playback endpoint in the USB descriptors"
            conn.close()
            return null
        }

        // Claim the AudioControl interface (0) with force=true to disconnect kernel driver
        val controlInterface = (0 until device.interfaceCount)
                .map { device.getInterface(it) }
                .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO && it.interfaceSubclass == 1 }

        if (controlInterface != null) {
            audioControlInterfaceId = controlInterface.id
            val claimed = conn.claimInterface(controlInterface, true)
            Log.i(TAG, "Claimed AudioControl interface ${controlInterface.id} force=true: $claimed")
            claimedControlInterface = if (claimed) controlInterface else null
        } else {
            audioControlInterfaceId = 0
            claimedControlInterface = null
        }

        // Claim the AudioStreaming interface with force=true to disconnect kernel driver (snd-usb-audio)
        // NOTE: We claim the zero-bandwidth alt setting (alt=0). The actual streaming alt setting
        // will be activated later via setInterface() which allocates USB bandwidth.
        val claimed = conn.claimInterface(streamingInterface, true)
        Log.i(TAG, "Claimed AudioStreaming interface ${streamingInterface.id} force=true: $claimed " +
                "(alt=${streamingInterface.alternateSetting}, endpoints=${streamingInterface.endpointCount})")
        if (!claimed) {
            Log.e(TAG, "Failed to claim streaming interface — kernel driver may still be active")
            lastOpenError = "Android kept the DAC (interface ${streamingInterface.id} could not be claimed)"
            conn.close()
            return null
        }
        claimedInterface = streamingInterface

        // Force alt=0 to stop any streaming left by kernel driver
        val zeroAlt = (0 until device.interfaceCount)
                .map { device.getInterface(it) }
                .firstOrNull { it.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                        it.interfaceSubclass == 2 && it.alternateSetting == 0 && isPlaybackId(it.id) }
        if (zeroAlt != null) {
            conn.setInterface(zeroAlt)
            Log.i(TAG, "Reset streaming to alt=0 (zero-bandwidth)")
        }
        Thread.sleep(100)

        // Log all available alt settings for debugging
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO && iface.interfaceSubclass == 2) {
                Log.d(TAG, "  AudioStreaming alt=${iface.alternateSetting}: " +
                        "id=${iface.id}, endpoints=${iface.endpointCount}")
            }
        }

        val fd = conn.fileDescriptor
        val interfaceId = streamingInterface.id

        Log.i(TAG, "Device opened: ${device.productName}, fd=$fd, " +
                "iface=$interfaceId, epOut=0x${endpointOut.toString(16)}, " +
                "epFb=0x${endpointFeedback.toString(16)}, " +
                "maxPacket=$maxPacketSize, altSettings=$altSettingCount")

        connection = conn
        currentDevice = device

        // Auto-detect Clock Source ID, best alt setting, UAC version, and playback Feature Unit volume
        val uacVersion = parseUacVersion(conn)
        currentUacVersion = uacVersion
        synchronized(trace) { trace.setLength(0) }
        trace("device=${device.productName} vid=0x${device.vendorId.toString(16)} pid=0x${device.productId.toString(16)} uac=$uacVersion playbackIface=$playbackInterfaceId speed=${UsbAudioStream.usbSpeedName(conn.fileDescriptor)}")
        val clockSourceId = parseClockSourceId(conn)
        synchronized(volumeLock) {
            lastHwVolumeRaw = Int.MIN_VALUE
            lastHwMuted = null
            activeDeviceKey = "${device.vendorId}:${device.productId}"
            val parsedHw = parsePlaybackHardwareVolume(conn, uacVersion)
            hardwareVolume = parsedHw
            initialHwVolumeRaw = if (parsedHw != null) {
                val savedDirty = hwRestorePrefs.getBoolean("dirty", false)
                val savedKey = hwRestorePrefs.getString("device_key", null)
                if (savedDirty && savedKey == activeDeviceKey && hwRestorePrefs.contains("initial_raw")) {
                    // Previous session died mid-Bit-Perfect; preserve its pre-Bit-Perfect level.
                    hwRestorePrefs.getInt("initial_raw", parsedHw.effectiveMaxRaw)
                        .coerceIn(parsedHw.minRaw, parsedHw.effectiveMaxRaw)
                } else {
                    queryCurrentVolumeRaw(conn, parsedHw)
                        ?.coerceIn(parsedHw.minRaw, parsedHw.effectiveMaxRaw)
                }
            } else {
                null
            }
            if (parsedHw != null) {
                trace("hwVol: initial=${initialHwVolumeRaw?.let { "%.1f dB".format(it / 256f) } ?: "unknown"}")
            }
        }
        val (bestAlt, bestBits) = parseBestAltSetting(conn, uacVersion)
        val bestAltInterface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull {
                it.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                    it.interfaceSubclass == 2 &&
                    it.alternateSetting == bestAlt &&
                    isPlaybackId(it.id)
            }
        val bestAltOut = bestAltInterface?.let { iface ->
            (0 until iface.endpointCount).map { iface.getEndpoint(it) }
                .firstOrNull {
                    it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                        it.direction == UsbConstants.USB_DIR_OUT
                }
        }
        val bestAltFeedback = bestAltInterface?.let { iface ->
            (0 until iface.endpointCount).map { iface.getEndpoint(it) }
                .firstOrNull {
                    it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                        it.direction == UsbConstants.USB_DIR_IN
                }
        }
        if (bestAltOut != null) {
            endpointOut = bestAltOut.address
            maxPacketSize = bestAltOut.maxPacketSize
        }
        if (bestAltFeedback != null) endpointFeedback = bestAltFeedback.address
        val dataInterval = bestAltOut?.interval ?: 1
        val feedbackPacketSize = bestAltFeedback?.maxPacketSize ?: 4
        val feedbackInterval = bestAltFeedback?.interval ?: dataInterval
        Log.i(TAG, "Auto-detected: clockSourceId=0x${clockSourceId.toString(16)}, " +
                "bestAlt=$bestAlt, bestBits=$bestBits, uacVersion=$uacVersion, " +
                "epOut=0x${endpointOut.toString(16)}, maxPacket=$maxPacketSize, " +
                "dataInterval=$dataInterval, epFb=0x${endpointFeedback.toString(16)}, " +
                "fbPacket=$feedbackPacketSize, fbInterval=$feedbackInterval")

        val info = UsbAudioDeviceInfo(
                connection = conn,
                fd = fd,
                deviceName = device.productName ?: "USB Audio Device",
                interfaceId = interfaceId,
                endpointOutAddress = endpointOut,
                endpointFeedbackAddress = endpointFeedback,
                maxPacketSize = maxPacketSize,
                dataInterval = dataInterval,
                feedbackPacketSize = feedbackPacketSize,
                feedbackInterval = feedbackInterval,
                altSettingCount = altSettingCount,
                clockSourceId = clockSourceId,
                bestAltSetting = bestAlt,
                bestBitDepth = bestBits,
                uacVersion = uacVersion,
        )
        cachedDeviceInfo = info
        return info
    }

    /**
     * Perform a USB device reset via native ioctl, then close and reopen.
     * This clears any stale clock/endpoint state left by the kernel driver.
     * After reset, the DAC reinitializes and will accept our SET_CUR.
     */
    fun resetAndReopen() {
        val conn = connection ?: return
        val fd = conn.fileDescriptor

        Log.i(TAG, "Performing REAL USBDEVFS_RESET on fd=$fd...")

        // Real USB port reset via native ioctl — resets DAC clock state
        val ret = UsbAudioStream.nativeUsbReset(fd)
        Log.i(TAG, "USBDEVFS_RESET result: $ret")

        // Reset releases all interface claims. The fd remains valid.
        // Clear cache so openDevice re-claims, but KEEP the connection
        // so the same fd is reused (native claims are on this fd).
        cachedDeviceInfo = null
        claimedInterface = null
        claimedControlInterface = null
        // DO NOT close connection — the fd from reset+native claim must be reused
        // The next openDevice() will see connection != null and skip re-opening
    }

    /** All parsed CLOCK_SOURCE (0x0A) entity IDs in AudioControl order. */
    private var parsedClockSourceIds: List<Int> = emptyList()
    /** Optional CLOCK_SELECTOR (0x0B) entity ID and its 1-indexed input pin -> clockSourceId list. */
    private var parsedClockSelectorId: Int = -1
    private var parsedClockSelectorPins: List<Int> = emptyList()
    /**
     * Clock Source IDs that actually drive the PLAYBACK path: the playback
     * AS interface's bTerminalLink -> USB-streaming Input Terminal ->
     * bCSourceID, followed through Clock Multipliers / Selectors. Empty when
     * the topology can't be resolved (then every parsed source is tried).
     *
     * DACs with a microphone/capture path expose more than one Clock Source
     * (e.g. CrinEar Protocol Micro: 0x1B for the mic, 0x1E for playback).
     * Setting/reading the first one in descriptor order programmed the mic
     * clock and then "verified" it, leaving the real playback clock at its
     * old rate; on an adaptive endpoint that underruns continuously and
     * sounds distorted/hissy.
     */
    private var playbackClockSourceIds: List<Int> = emptyList()
    /** Active clock source ID last selected via setSampleRate(). */
    @Volatile private var activeClockSourceId: Int = -1
    /** Per-Clock-Source supported sample rates discovered via GET_RANGE. */
    private val clockSourceRateMap = mutableMapOf<Int, Set<Int>>()

    /**
     * Parse raw USB descriptors to find all UAC2 Clock Source entity IDs (0x0A)
     * and any Clock Selector entity (0x0B) for dual-oscillator (44.1k + 48k) DACs.
     *
     * @return Primary Clock Source entity ID, or -1 if not found.
     */
    private fun parseClockSourceId(conn: UsbDeviceConnection): Int {
        val raw = conn.rawDescriptors ?: return -1
        val sources = mutableListOf<Int>()
        var selectorId = -1
        val selectorPins = mutableListOf<Int>()

        var i = 0
        var inAudioControl = false

        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2) break
            if (i + bLength > raw.size) break

            val bDescriptorType = raw[i + 1].toInt() and 0xFF

            // Interface descriptor (0x04)
            if (bDescriptorType == 0x04 && bLength >= 9) {
                val bInterfaceClass = raw[i + 5].toInt() and 0xFF
                val bInterfaceSubClass = raw[i + 6].toInt() and 0xFF
                // AudioControl = class 1, subclass 1
                inAudioControl = (bInterfaceClass == 1 && bInterfaceSubClass == 1)
            }

            // CS_INTERFACE descriptor (0x24) inside AudioControl
            if (inAudioControl && bDescriptorType == 0x24 && bLength >= 4) {
                val bDescriptorSubtype = raw[i + 2].toInt() and 0xFF
                // CLOCK_SOURCE = 0x0A
                if (bDescriptorSubtype == 0x0A && bLength >= 5) {
                    val bClockID = raw[i + 3].toInt() and 0xFF
                    if (bClockID > 0 && bClockID !in sources) {
                        sources += bClockID
                        Log.i(TAG, "parseClockSourceId: found CLOCK_SOURCE bClockID=0x${bClockID.toString(16)}")
                    }
                } else if (bDescriptorSubtype == 0x0B && bLength >= 5 && selectorId < 0) {
                    // CLOCK_SELECTOR = 0x0B: [bLength, 0x24, 0x0B, bClockID, bNrInPins, baCSourceID(1..p)...]
                    selectorId = raw[i + 3].toInt() and 0xFF
                    val nrPins = raw[i + 4].toInt() and 0xFF
                    for (p in 0 until nrPins) {
                        val off = i + 5 + p
                        if (off < i + bLength) {
                            selectorPins += raw[off].toInt() and 0xFF
                        }
                    }
                    Log.i(TAG, "parseClockSourceId: found CLOCK_SELECTOR id=0x${selectorId.toString(16)} pins=$selectorPins")
                }
            }

            i += bLength
        }

        val playbackClocks = resolvePlaybackClockSources(raw, sources)
        // Playback-path clocks first, so every "try in order" loop below
        // (set / read / range / valid) hits the right entity first.
        parsedClockSourceIds = (playbackClocks + sources).distinct()
        playbackClockSourceIds = playbackClocks
        parsedClockSelectorId = selectorId
        parsedClockSelectorPins = selectorPins
        if (playbackClocks.isNotEmpty()) {
            Log.i(TAG, "parseClockSourceId: playback clock(s)=${playbackClocks.map { "0x" + it.toString(16) }} of ${sources.map { "0x" + it.toString(16) }}")
            trace("playbackClock=${playbackClocks.joinToString(",") { "0x" + it.toString(16) }} allClocks=${sources.joinToString(",") { "0x" + it.toString(16) }}")
        }
        val primary = parsedClockSourceIds.firstOrNull() ?: -1
        activeClockSourceId = primary
        if (primary < 0) {
            Log.w(TAG, "parseClockSourceId: no CLOCK_SOURCE descriptor found")
        }
        return primary
    }

    /**
     * Walks the UAC2 topology from the playback streaming interface to the
     * Clock Source(s) feeding it. Returns an empty list when anything is
     * missing or ambiguous; callers then fall back to descriptor order.
     */
    private fun resolvePlaybackClockSources(raw: ByteArray, allSources: List<Int>): List<Int> = runCatching {
        if (allSources.size <= 1) return@runCatching allSources
        val inputTerminalClock = mutableMapOf<Int, Int>()   // terminal ID -> bCSourceID
        val multiplierSource = mutableMapOf<Int, Int>()     // multiplier ID -> bCSourceID
        val selectorInputs = mutableMapOf<Int, List<Int>>() // selector ID -> pins
        var terminalLink = -1
        var inAudioControl = false
        var currentIface = -1
        var i = 0
        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2 || i + bLength > raw.size) break
            val type = raw[i + 1].toInt() and 0xFF
            if (type == 0x04 && bLength >= 9) {
                currentIface = raw[i + 2].toInt() and 0xFF
                val cls = raw[i + 5].toInt() and 0xFF
                val sub = raw[i + 6].toInt() and 0xFF
                inAudioControl = cls == 1 && sub == 1
            } else if (type == 0x24 && bLength >= 4) {
                val subtype = raw[i + 2].toInt() and 0xFF
                if (inAudioControl) {
                    val id = raw[i + 3].toInt() and 0xFF
                    when (subtype) {
                        // INPUT_TERMINAL: [.., bTerminalID, wTerminalType(2), bAssocTerminal, bCSourceID, ..]
                        0x02 -> if (bLength >= 8) inputTerminalClock[id] = raw[i + 7].toInt() and 0xFF
                        // CLOCK_SELECTOR: [.., bClockID, bNrInPins, baCSourceID...]
                        0x0B -> if (bLength >= 5) {
                            val n = raw[i + 4].toInt() and 0xFF
                            selectorInputs[id] = (0 until n).mapNotNull { p ->
                                (i + 5 + p).takeIf { it < i + bLength }?.let { raw[it].toInt() and 0xFF }
                            }
                        }
                        // CLOCK_MULTIPLIER: [.., bClockID, bCSourceID, ..]
                        0x0C -> if (bLength >= 5) multiplierSource[id] = raw[i + 4].toInt() and 0xFF
                    }
                } else if (subtype == 0x01 && bLength >= 4 && terminalLink < 0 &&
                    playbackInterfaceId >= 0 && currentIface == playbackInterfaceId
                ) {
                    // AS_GENERAL of the playback interface: [.., bTerminalLink, ..]
                    terminalLink = raw[i + 3].toInt() and 0xFF
                }
            }
            i += bLength
        }
        val start = inputTerminalClock[terminalLink] ?: return@runCatching emptyList()
        val result = linkedSetOf<Int>()
        val seen = mutableSetOf<Int>()
        fun walk(id: Int) {
            if (!seen.add(id)) return
            when {
                id in allSources -> result += id
                id in multiplierSource -> walk(multiplierSource.getValue(id))
                id in selectorInputs -> selectorInputs.getValue(id).forEach { walk(it) }
            }
        }
        walk(start)
        result.toList()
    }.getOrDefault(emptyList())

    /**
     * Parse raw USB descriptors to find the best (highest bit depth) alt setting
     * for the AudioStreaming interface.
     *
     * Scans AS Format Type I descriptors (CS_INTERFACE 0x02) for bBitResolution
     * and returns the alt setting with the highest value.
     *
     * @return Pair(altSetting, bitDepth), or Pair(1, 16) as default.
     */
    /** Parsed alt setting: (altNumber, bitResolution) */
    private var parsedAltSettings: List<Pair<Int, Int>> = emptyList()

    private fun parseBestAltSetting(conn: UsbDeviceConnection, uacVersion: Int): Pair<Int, Int> {
        val raw = conn.rawDescriptors ?: return Pair(1, 16)
        val altSettings = mutableListOf<Pair<Int, Int>>()
        val altRates = HashMap<Int, AltRates>()
        val altChannels = HashMap<Int, Int>()

        var i = 0
        var currentAlt = 0
        var inAudioStreaming = false
        var bestAlt = 1
        var bestBits = 16

        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2) break
            if (i + bLength > raw.size) break

            val bDescriptorType = raw[i + 1].toInt() and 0xFF

            // Interface descriptor (0x04)
            if (bDescriptorType == 0x04 && bLength >= 9) {
                val bInterfaceNumber = raw[i + 2].toInt() and 0xFF
                val bInterfaceClass = raw[i + 5].toInt() and 0xFF
                val bInterfaceSubClass = raw[i + 6].toInt() and 0xFF
                val bAlternateSetting = raw[i + 3].toInt() and 0xFF
                inAudioStreaming = (bInterfaceClass == 1 && bInterfaceSubClass == 2) &&
                    isPlaybackId(bInterfaceNumber)
                if (inAudioStreaming) currentAlt = bAlternateSetting
            }

            if (inAudioStreaming && bDescriptorType == 0x24 && bLength >= 6) {
                val bDescriptorSubtype = raw[i + 2].toInt() and 0xFF
                if (bDescriptorSubtype == 0x01 && uacVersion != 100 && currentAlt > 0 && bLength >= 11) {
                    val nrCh = raw[i + 10].toInt() and 0xFF
                    if (nrCh in 1..16) altChannels[currentAlt] = nrCh
                } else if (bDescriptorSubtype == 0x02) {
                    if (uacVersion == 100 && currentAlt > 0) {
                        val nrCh = raw[i + 4].toInt() and 0xFF
                        if (nrCh in 1..16) altChannels[currentAlt] = nrCh
                    }
                    val bSubslotSize: Int
                    val bBitResolution: Int
                    if (uacVersion == 100) {
                        bSubslotSize = if (bLength >= 7) raw[i + 5].toInt() and 0xFF else 2
                        bBitResolution = if (bLength >= 7) raw[i + 6].toInt() and 0xFF else 16
                    } else {
                        bSubslotSize = raw[i + 4].toInt() and 0xFF
                        bBitResolution = raw[i + 5].toInt() and 0xFF
                    }
                    val containerBits = bSubslotSize * 8
                    Log.i(TAG, "parseBestAltSetting: alt=$currentAlt subslotSize=$bSubslotSize bitResolution=$bBitResolution containerBits=$containerBits")
                    if (uacVersion == 100 && currentAlt > 0 && bLength >= 8) {
                        val samFreqType = raw[i + 7].toInt() and 0xFF
                        val discrete = mutableListOf<Int>()
                        var lo = 0
                        var hi = 0
                        if (samFreqType == 0 && bLength >= 14) {
                            lo = readLeInt24(raw, i + 8)
                            hi = readLeInt24(raw, i + 11)
                        } else {
                            for (k in 0 until samFreqType) {
                                val off = i + 8 + k * 3
                                if (off + 2 < i + bLength) discrete += readLeInt24(raw, off)
                            }
                        }
                        altRates[currentAlt] = AltRates(discrete, lo, hi)
                    }
                    trace("alt=$currentAlt bits=$bBitResolution container=$containerBits ch=${altChannels[currentAlt] ?: "-"} rates=${altRates[currentAlt] ?: "-"}")

                    if (currentAlt > 0) {
                        altSettings.add(Pair(currentAlt, containerBits))
                    }
                    if (containerBits > bestBits && currentAlt > 0) {
                        bestBits = containerBits
                        bestAlt = currentAlt
                    }
                }
            }

            i += bLength
        }

        parsedAltSettings = altSettings
        parsedAltRates = altRates
        parsedAltChannels = altChannels
        Log.i(TAG, "parseBestAltSetting: best alt=$bestAlt bits=$bestBits, all=$altSettings")
        return Pair(bestAlt, bestBits)
    }

    /**
     * Parse the USB Audio Class version from the AudioControl interface header descriptor.
     *
     * Reads the `bcdADC` field (bytes 3–4 of the AC Header CS_INTERFACE descriptor,
     * subtype 0x01) to distinguish UAC 1.0 (0x0100) from UAC 2.0 (0x0200).
     *
     * - UAC 1.0 → returns 100 (simple USB headsets, e.g. Apple EarPods USB-C)
     * - UAC 2.0 → returns 200 (audiophile DACs with Clock Source entities)
     * - Unknown  → returns 0
     *
     * This is used to gate UAC 2.0-only features (exclusive isochronous output,
     * SET_CUR clock control) away from simple headsets that do not implement them.
     */
    fun parseUacVersion(conn: UsbDeviceConnection): Int {
        val raw = conn.rawDescriptors ?: return 0
        var i = 0
        var inAudioControl = false

        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2) break
            if (i + bLength > raw.size) break

            val bDescriptorType = raw[i + 1].toInt() and 0xFF

            // Interface descriptor (type 0x04)
            if (bDescriptorType == 0x04 && bLength >= 9) {
                val bInterfaceClass    = raw[i + 5].toInt() and 0xFF
                val bInterfaceSubClass = raw[i + 6].toInt() and 0xFF
                inAudioControl = (bInterfaceClass == 1 && bInterfaceSubClass == 1)
            }

            // CS_INTERFACE (0x24) inside AudioControl — subtype 0x01 = AC Header
            if (inAudioControl && bDescriptorType == 0x24 && bLength >= 5) {
                val bDescriptorSubtype = raw[i + 2].toInt() and 0xFF
                if (bDescriptorSubtype == 0x01) {
                    // bcdADC: bytes at offset 3 (LSB) and 4 (MSB)
                    val bcdLo = raw[i + 3].toInt() and 0xFF
                    val bcdHi = raw[i + 4].toInt() and 0xFF
                    val bcd = (bcdHi shl 8) or bcdLo
                    val version = when (bcdHi) {
                        1 -> 100  // UAC 1.x (e.g. 0x0100, 0x0110)
                        2 -> 200  // UAC 2.x
                        3 -> 300  // UAC 3.x
                        else -> when (bcd) {
                            0x0100 -> 100
                            0x0200 -> 200
                            0x0300 -> 300
                            else   -> 0
                        }
                    }
                    Log.i(TAG, "parseUacVersion: bcdADC=0x${bcd.toString(16).padStart(4,'0')} -> UAC $version")
                    return version
                }
            }

            i += bLength
        }
        Log.w(TAG, "parseUacVersion: no AC Header descriptor found, returning 0")
        return 0
    }

    /**
     * Find the alt setting that matches the given source bit depth exactly.
     * If no exact match, returns the next higher bit depth.
     * Fallback: returns the best (highest) alt setting.
     *
     * @return Pair(altSetting, bitDepth)
     */
    /**
     * Like [findAltSettingForBitDepth] but, when the descriptors state per-alt
     * sample rates (UAC1), only among alts that accept [rateHz]. UAC1 DACs
     * expose different alts for different rate ranges; streaming a rate the
     * selected alt does not support plays garbage.
     */
    fun findAltSetting(targetBitDepth: Int, rateHz: Int, channelCount: Int = 2): Pair<Int, Int> {
        val channelFiltered = if (parsedAltChannels.isNotEmpty() && channelCount > 0) {
            parsedAltSettings.filter { (alt, _) -> (parsedAltChannels[alt] ?: channelCount) == channelCount }
                .ifEmpty { parsedAltSettings }
        } else {
            parsedAltSettings
        }
        val rated = parsedAltRates
        val usable = if (rated.isNotEmpty() && rateHz > 0) {
            channelFiltered.filter { (alt, _) -> rated[alt]?.accepts(rateHz) ?: true }
                .ifEmpty {
                    trace("findAltSetting: no alt states $rateHz Hz for ${channelCount}ch; falling back")
                    channelFiltered
                }
        } else {
            channelFiltered
        }
        val pick = if (usable.isNotEmpty()) {
            usable.firstOrNull { it.second == targetBitDepth }
                ?: usable.filter { it.second > targetBitDepth }.minByOrNull { it.second }
                ?: usable.maxByOrNull { it.second }!!
        } else {
            findAltSettingForBitDepth(targetBitDepth)
        }
        trace("findAltSetting(bits=$targetBitDepth, rate=$rateHz, ch=$channelCount) -> alt=${pick.first} wireBits=${pick.second}")
        return pick
    }

    data class AltEndpointInfo(
        val endpointOut: Int,
        val maxPacketSize: Int,
        val dataInterval: Int,
        val endpointFeedback: Int,
        val feedbackPacketSize: Int,
        val feedbackInterval: Int,
    )

    /**
     * Returns endpoint descriptors specific to [altSetting] on the playback
     * AudioStreaming interface, or null if not found. Using the selected alt's
     * descriptors (rather than bestAlt's) avoids packet-size/interval mismatches
     * when playing 16-bit audio on a multi-alt DAC.
     */
    fun getEndpointsForAlt(altSetting: Int): AltEndpointInfo? {
        val device = currentDevice ?: return null
        val iface = (0 until device.interfaceCount)
            .map { device.getInterface(it) }
            .firstOrNull {
                it.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                    it.interfaceSubclass == 2 &&
                    it.alternateSetting == altSetting &&
                    isPlaybackId(it.id)
            } ?: return null
        val epOut = (0 until iface.endpointCount).map { iface.getEndpoint(it) }
            .firstOrNull {
                it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                    it.direction == UsbConstants.USB_DIR_OUT
            } ?: return null
        val epFb = (0 until iface.endpointCount).map { iface.getEndpoint(it) }
            .firstOrNull {
                it.type == UsbConstants.USB_ENDPOINT_XFER_ISOC &&
                    it.direction == UsbConstants.USB_DIR_IN
            }
        return AltEndpointInfo(
            endpointOut = epOut.address,
            maxPacketSize = epOut.maxPacketSize,
            dataInterval = epOut.interval,
            endpointFeedback = epFb?.address ?: -1,
            feedbackPacketSize = epFb?.maxPacketSize ?: 4,
            feedbackInterval = epFb?.interval ?: epOut.interval,
        )
    }

    /** Rates every playback alt states (UAC1); empty when the descriptors do not say. */
    fun statedRatesFor(alt: Int): String = parsedAltRates[alt]?.toString() ?: ""

    fun findAltSettingForBitDepth(targetBitDepth: Int): Pair<Int, Int> {
        if (parsedAltSettings.isEmpty()) {
            val info = cachedDeviceInfo ?: return Pair(1, 16)
            return Pair(info.bestAltSetting, info.bestBitDepth)
        }

        // Exact match
        val exact = parsedAltSettings.firstOrNull { it.second == targetBitDepth }
        if (exact != null) {
            Log.i(TAG, "findAltSettingForBitDepth($targetBitDepth): exact match alt=${exact.first}")
            return exact
        }

        // Next higher
        val higher = parsedAltSettings
                .filter { it.second > targetBitDepth }
                .minByOrNull { it.second }
        if (higher != null) {
            Log.i(TAG, "findAltSettingForBitDepth($targetBitDepth): next higher alt=${higher.first} bits=${higher.second}")
            return higher
        }

        // Fallback to best
        val best = parsedAltSettings.maxByOrNull { it.second } ?: Pair(1, 16)
        Log.i(TAG, "findAltSettingForBitDepth($targetBitDepth): fallback to best alt=${best.first} bits=${best.second}")
        return best
    }

    private var cachedSupportedRates: List<Int> = emptyList()
    private var cachedRawSupportedRates: List<Int> = emptyList()

    /**
     * Close the USB device and release all resources.
     */
    /** True for the playback AS interface, or for any when it is unknown. */
    private fun isPlaybackId(interfaceNumber: Int): Boolean =
        playbackInterfaceId < 0 || interfaceNumber == playbackInterfaceId

    fun closeDevice() {
        cachedDeviceInfo = null
        // Always unmute and restore the DAC's hardware Feature Unit to unity gain (effectiveMaxRaw,
        // usually 0.0 dB) before handing back to snd-usb-audio. Relying on a prior GET_CUR value
        // skips restoration when GET_CUR fails or restores a stale attenuated level from a previous
        // Bit-Perfect track, causing Android's software mixer to double-attenuate into low volume.
        val restoreConn = connection
        val restoreHw = hardwareVolume
        val prevInitialRaw = initialHwVolumeRaw
        val prevLastRaw = lastHwVolumeRaw
        if (restoreConn != null && restoreHw != null) {
            val wIndex = (restoreHw.unitId shl 8) or (audioControlInterfaceId and 0xFF)
            if (restoreHw.muteChannels.isNotEmpty()) {
                runCatching { writeFeatureControl(restoreConn, wIndex, 0x01, restoreHw.muteChannels, byteArrayOf(0)) }
            }
            if (restoreHw.volumeChannels.isNotEmpty()) {
                val targetRaw = restoreHw.effectiveMaxRaw
                val restoredOk = runCatching {
                    writeFeatureControl(restoreConn, wIndex, 0x02, restoreHw.volumeChannels, encodeSigned16Le(targetRaw))
                }.getOrDefault(false)
                Log.i(
                    TAG,
                    "closeDevice: restored hwVol=${"%.1f".format(targetRaw / 256f)} dB " +
                        "(last=${if (prevLastRaw != Int.MIN_VALUE) "%.1f".format(prevLastRaw / 256f) else "unset"}, " +
                        "initial=${prevInitialRaw?.let { "%.1f".format(it / 256f) } ?: "unknown"}) ok=$restoredOk",
                )
            }
        }
        runCatching { hwRestorePrefs.edit().putBoolean("dirty", false).apply() }
        synchronized(volumeLock) {
            hardwareVolume = null
            lastHwVolumeRaw = Int.MIN_VALUE
            lastHwMuted = null
            initialHwVolumeRaw = null
            activeDeviceKey = null
        }
        clockSourceRateMap.clear()
        parsedClockSourceIds = emptyList()
        playbackClockSourceIds = emptyList()
        parsedClockSelectorId = -1
        parsedClockSelectorPins = emptyList()
        activeClockSourceId = -1
        parsedAltChannels = emptyMap()
        lastRateWriteTrusted = false
        val conn = connection
        val fd = conn?.fileDescriptor ?: -1
        val controlIface = claimedControlInterface
        val streamIface = claimedInterface
        claimedControlInterface = null
        claimedInterface = null
        // Release ALL interfaces BEFORE calling USBDEVFS_CONNECT on AudioControl.
        // Skip an extra setInterface(alt=0) control transfer here to speed up focus-loss handoff;
        // Linux usb_driver_release_interface() resets the active alt setting to 0 automatically.
        // snd-usb-audio probes AudioControl and immediately claims all AudioStreaming
        // interfaces; if AudioStreaming is still claimed by us, probe fails with -EBUSY.
        val streamReleased = streamIface?.let { iface ->
            val ok = runCatching { conn?.releaseInterface(iface) == true }.getOrDefault(false)
            if (!ok) {
                Log.e(TAG, "closeDevice: releaseInterface(stream=${iface.id}) failed")
            }
            ok
        } ?: true
        val controlReleased = controlIface?.let { iface ->
            val ok = runCatching { conn?.releaseInterface(iface) == true }.getOrDefault(false)
            if (!ok) {
                Log.e(TAG, "closeDevice: releaseInterface(control=${iface.id}) failed")
            }
            ok
        } ?: true
        if (fd >= 0) {
            val controlAttachRet = controlIface?.let { iface ->
                runCatching { UsbAudioStream.nativeUsbAttachKernelDriver(fd, iface.id) }.getOrDefault(-1)
            } ?: 0
            val streamAttachRet = streamIface?.let { iface ->
                runCatching { UsbAudioStream.nativeUsbAttachKernelDriver(fd, iface.id) }.getOrDefault(-1)
            } ?: 0
            // Never call USBDEVFS_RESET during closeDevice(): on Android 17 / Qualcomm kernels,
            // repeated USBDEVFS_RESET while snd-usb-audio/AudioFlinger are active can trigger a
            // kernel panic / phone reboot and stalls every pause/switch by ~380 ms.
            if (!streamReleased || !controlReleased || controlAttachRet < 0 || streamAttachRet < 0) {
                Log.e(
                    TAG,
                    "closeDevice: release/attach incomplete " +
                        "(streamRel=$streamReleased ctrlRel=$controlReleased " +
                        "ctrlAttach=$controlAttachRet streamAttach=$streamAttachRet)",
                )
            }
        }
        runCatching { conn?.close() }
        connection = null
        currentDevice = null
        playbackInterfaceId = -1
        audioControlInterfaceId = 0
        Log.i(TAG, "USB device closed")
    }

    /**
     * Queries all hardware-clock sample rates supported by the connected USB DAC.
     * Combines UAC 2.0 Clock Source GET_RANGE (CS_SAM_FREQ_CONTROL = 0x01) across
     * all Clock Source entities (supporting dual-crystal 44.1k+48k DACs) and
     * UAC 1.0 AudioStreaming Format Type I tSamFreq descriptor tables.
     */
    fun querySupportedSampleRates(): List<Int> {
        if (cachedSupportedRates.isNotEmpty()) return cachedSupportedRates
        val conn = connection ?: return emptyList()
        val rates = linkedSetOf<Int>()

        // 1. Probe UAC 2.0 Clock Source GET_RANGE (bRequest = 0x02, wValue = 0x0100).
        //    Never on UAC1: those IDs would address unrelated units.
        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val candidateIds = if (currentUacVersion == 100) emptyList() else buildList {
            if (parsedClockSourceIds.isNotEmpty()) {
                addAll(parsedClockSourceIds)
            } else if (detectedId > 0) {
                add(detectedId)
            } else {
                addAll(listOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x28, 0x29, 0x06, 0x07, 0x08, 0x10, 0x20))
            }
        }.distinct()
        val rangeBuf = ByteArray(258)
        val stopOnFirstHit = parsedClockSourceIds.size <= 1
        for (csId in candidateIds) {
            val wIndex = (csId shl 8) or (audioControlInterfaceId and 0xFF)
            val ret = conn.controlTransfer(
                0xA1,
                0x02,   // GET_RANGE
                0x0100, // CS_SAM_FREQ_CONTROL
                wIndex,
                rangeBuf,
                rangeBuf.size,
                CONTROL_TIMEOUT_MS,
            )
            if (ret >= 14) {
                val csRates = linkedSetOf<Int>()
                val count = (rangeBuf[0].toInt() and 0xFF) or ((rangeBuf[1].toInt() and 0xFF) shl 8)
                val maxEntries = ((ret - 2) / 12).coerceAtMost(count)
                for (idx in 0 until maxEntries) {
                    val base = 2 + idx * 12
                    val dMin = readLeInt32(rangeBuf, base)
                    val dMax = readLeInt32(rangeBuf, base + 4)
                    val dRes = readLeInt32(rangeBuf, base + 8)
                    if (dMin in 8000..1536000 && dMax >= dMin) {
                        csRates += supportedStandardRatesInRange(dMin, dMax, dRes)
                    }
                }
                if (csRates.isNotEmpty()) {
                    clockSourceRateMap[csId] = csRates
                    rates.addAll(csRates)
                    if (stopOnFirstHit && csId !in parsedClockSourceIds) break
                }
            }
        }

        // 2. Parse UAC 1.0 Format Type I discrete/continuous tSamFreq from raw USB descriptors
        val raw = conn.rawDescriptors
        if (raw != null) {
            var i = 0
            var inAudioStreaming = false
            while (i + 1 < raw.size) {
                val bLength = raw[i].toInt() and 0xFF
                if (bLength < 2 || i + bLength > raw.size) break
                val bDescriptorType = raw[i + 1].toInt() and 0xFF
                if (bDescriptorType == 0x04 && bLength >= 9) {
                    val num = raw[i + 2].toInt() and 0xFF
                    val cls = raw[i + 5].toInt() and 0xFF
                    val sub = raw[i + 6].toInt() and 0xFF
                    inAudioStreaming = (cls == 1 && sub == 2) && isPlaybackId(num)
                } else if (inAudioStreaming && bDescriptorType == 0x24 && bLength >= 8) {
                    val subtype = raw[i + 2].toInt() and 0xFF
                    if (subtype == 0x02) { // FORMAT_TYPE
                        val samFreqType = raw[i + 7].toInt() and 0xFF
                        if (samFreqType == 0 && bLength >= 14) {
                            val lower = readLeInt24(raw, i + 8)
                            val upper = readLeInt24(raw, i + 11)
                            if (lower in 8000..1536000) rates += lower
                            if (upper in 8000..1536000) rates += upper
                            rates += supportedStandardRatesInRange(lower, upper, 0)
                        } else if (samFreqType > 0) {
                            for (k in 0 until samFreqType) {
                                val off = i + 8 + k * 3
                                if (off + 2 < i + bLength) {
                                    val freq = readLeInt24(raw, off)
                                    if (freq in 8000..1536000) rates += freq
                                }
                            }
                        }
                    }
                }
                i += bLength
            }
        }

        val sorted = rates.sorted()
        if (sorted.isNotEmpty()) {
            cachedRawSupportedRates = sorted
            cachedSupportedRates = sorted
            Log.i(TAG, "querySupportedSampleRates: DAC hardware clock rates=$sorted (perClock=$clockSourceRateMap)")
        }
        return sorted
    }

    /**
     * Returns all hardware sample rates advertised by the DAC's descriptors without stripping
     * 44.1 kHz high-rate multiples (88.2 / 176.4 / 352.8 / 705.6 kHz). Required for DoP (DSD over PCM)
     * streams which cannot be sample-rate converted without destroying the DoP markers.
     */
    fun queryRawSupportedSampleRates(): List<Int> {
        if (cachedRawSupportedRates.isEmpty()) {
            querySupportedSampleRates()
        }
        return cachedRawSupportedRates
    }

    private fun readLeInt24(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16)

    private fun readLeInt32(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun readLeSigned16(buf: ByteArray, offset: Int): Int {
        val u = (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)
        return if (u >= 0x8000) u - 0x10000 else u
    }

    private fun readLeUnsigned16(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or ((buf[offset + 1].toInt() and 0xFF) shl 8)

    private data class ParsedFeatureUnit(
        val unitId: Int,
        val sourceId: Int,
        val volumeChannels: List<Int>,
        val muteChannels: List<Int>,
    )

    /**
     * Universally probes UAC 1.0 / UAC 2.0 AudioControl descriptors for the PLAYBACK
     * Feature Unit (`0x06`) with host-programmable volume control (`CS_VOLUME = 0x02`).
     * Walks backward from playback Output Terminals (speakers, headphones, headsets,
     * line/analog outs — never USB Streaming OUT or mic capture terminals) so combo
     * headset dongles never adjust the microphone gain instead of playback volume.
     */
    private fun parsePlaybackHardwareVolume(
        conn: UsbDeviceConnection,
        uacVersion: Int,
    ): HardwareVolumeControl? {
        if (uacVersion <= 0 || uacVersion >= 300) {
            trace("hwVol: unsupported UAC version=$uacVersion")
            return null
        }
        val raw = conn.rawDescriptors ?: return null
        val isUac2 = uacVersion >= 200

        val featureUnits = mutableMapOf<Int, ParsedFeatureUnit>()
        val sourceLinks = mutableMapOf<Int, List<Int>>() // unit/terminal ID -> upstream source ID(s)
        val inputTerminalTypes = mutableMapOf<Int, Int>()
        val playbackOutputTerminals = mutableListOf<Int>()

        var i = 0
        var inAudioControl = false
        while (i + 1 < raw.size) {
            val bLength = raw[i].toInt() and 0xFF
            if (bLength < 2 || i + bLength > raw.size) break
            val type = raw[i + 1].toInt() and 0xFF
            if (type == 0x04 && bLength >= 9) {
                val cls = raw[i + 5].toInt() and 0xFF
                val sub = raw[i + 6].toInt() and 0xFF
                inAudioControl = (cls == 1 && sub == 1)
            } else if (inAudioControl && type == 0x24 && bLength >= 4) {
                val subtype = raw[i + 2].toInt() and 0xFF
                val id = raw[i + 3].toInt() and 0xFF
                when (subtype) {
                    0x02 -> { // INPUT_TERMINAL
                        if (bLength >= 6) {
                            inputTerminalTypes[id] = readLeUnsigned16(raw, i + 4)
                        }
                    }
                    0x03 -> { // OUTPUT_TERMINAL
                        if (bLength >= 8) {
                            val termType = readLeUnsigned16(raw, i + 4)
                            val sourceId = raw[i + 7].toInt() and 0xFF
                            sourceLinks[id] = listOf(sourceId)
                            // Exclude USB Streaming (0x0101 = mic/capture return to host).
                            val isPlaybackOut = termType in 0x0300..0x03FF ||
                                termType in 0x0400..0x04FF ||
                                termType in 0x0600..0x06FF ||
                                termType in 0x0700..0x07FF
                            if (isPlaybackOut) {
                                playbackOutputTerminals += id
                            }
                        }
                    }
                    0x04, 0x05 -> { // MIXER_UNIT, SELECTOR_UNIT
                        if (bLength >= 5) {
                            val nrInPins = raw[i + 4].toInt() and 0xFF
                            val pins = (0 until nrInPins).mapNotNull { p ->
                                (i + 5 + p).takeIf { it < i + bLength }?.let { raw[it].toInt() and 0xFF }
                            }
                            if (pins.isNotEmpty()) sourceLinks[id] = pins
                        }
                    }
                    0x06 -> { // FEATURE_UNIT
                        if (bLength >= 6) {
                            val sourceId = raw[i + 4].toInt() and 0xFF
                            sourceLinks[id] = listOf(sourceId)
                            val volCh = mutableListOf<Int>()
                            val muteCh = mutableListOf<Int>()
                            if (isUac2) {
                                // UAC 2.0: bmaControls start at offset 5, 4 bytes each, trailing iFeature byte.
                                val chCount = ((bLength - 6) / 4).coerceAtLeast(0)
                                for (ch in 0 until chCount) {
                                    val off = i + 5 + ch * 4
                                    if (off + 3 >= i + bLength) break
                                    val ctl = readLeInt32(raw, off)
                                    val muteBits = ctl and 0x03
                                    val volBits = (ctl ushr 2) and 0x03
                                    if (volBits == 0x03) volCh += ch
                                    if (muteBits == 0x03) muteCh += ch
                                }
                            } else {
                                // UAC 1.0: bControlSize at offset 5, bmaControls start at offset 6, trailing iFeature.
                                val controlSize = raw[i + 5].toInt() and 0xFF
                                if (controlSize in 1..4 && bLength >= 7 + controlSize) {
                                    val chCount = ((bLength - 7) / controlSize).coerceAtLeast(0)
                                    for (ch in 0 until chCount) {
                                        val off = i + 6 + ch * controlSize
                                        if (off >= i + bLength) break
                                        val b0 = raw[off].toInt() and 0xFF
                                        if ((b0 and 0x02) != 0) volCh += ch
                                        if ((b0 and 0x01) != 0) muteCh += ch
                                    }
                                }
                            }
                            if (volCh.isNotEmpty()) {
                                // Prefer master channel (0) when present; otherwise use per-channel (e.g., L=1, R=2).
                                val chosenVol = if (0 in volCh) listOf(0) else volCh.take(8)
                                val chosenMute = if (0 in muteCh) listOf(0) else muteCh.take(8)
                                featureUnits[id] = ParsedFeatureUnit(id, sourceId, chosenVol, chosenMute)
                            }
                        }
                    }
                    0x07, 0x08 -> { // PROCESSING_UNIT, EXTENSION_UNIT
                        if (bLength >= 7) {
                            val nrInPins = raw[i + 6].toInt() and 0xFF
                            val pins = (0 until nrInPins).mapNotNull { p ->
                                (i + 7 + p).takeIf { it < i + bLength }?.let { raw[it].toInt() and 0xFF }
                            }
                            if (pins.isNotEmpty()) sourceLinks[id] = pins
                        }
                    }
                }
            }
            i += bLength
        }

        if (featureUnits.isEmpty()) {
            trace("hwVol: no writable playback FEATURE_UNIT found (uac=$uacVersion)")
            return null
        }

        // BFS backward from playback output terminals so the unit closest to output wins
        // and capture/microphone units are never selected.
        val orderedCandidates = linkedSetOf<ParsedFeatureUnit>()
        val visited = mutableSetOf<Int>()
        val queue = ArrayDeque<Int>(playbackOutputTerminals)
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            if (!visited.add(id)) continue
            featureUnits[id]?.let { orderedCandidates += it }
            sourceLinks[id]?.forEach { upstream ->
                val upType = inputTerminalTypes[upstream]
                // Never follow a microphone/capture input terminal branch (0x0200..0x02FF).
                if (upType == null || upType !in 0x0200..0x02FF) {
                    queue.addLast(upstream)
                }
            }
        }
        // Fallback when output-terminal topology wasn't resolved: accept units not fed by a mic terminal.
        if (orderedCandidates.isEmpty()) {
            for (fu in featureUnits.values) {
                val srcType = inputTerminalTypes[fu.sourceId]
                if (srcType == null || srcType !in 0x0200..0x02FF) {
                    orderedCandidates += fu
                }
            }
        }

        for (fu in orderedCandidates) {
            val range = queryFeatureUnitVolumeRange(conn, fu, isUac2) ?: continue
            val (minRaw, maxRaw, resRaw) = range
            // Never apply positive digital/analog boost at 100% volume (prevents clipping).
            val effectiveMaxRaw = if (maxRaw > 0 && minRaw < 0) 0 else maxRaw
            val spanRaw = effectiveMaxRaw - minRaw.coerceAtLeast(-127 * 256)
            // Require at least 6 dB usable hardware attenuation range; otherwise let software -60 dB handle it.
            if (spanRaw < 6 * 256) {
                trace("hwVol: unit=0x${fu.unitId.toString(16)} range too narrow (${minRaw / 256f}..${effectiveMaxRaw / 256f} dB), skipping")
                continue
            }
            val safeRes = if (resRaw in 1..(effectiveMaxRaw - minRaw)) resRaw else 0
            val control = HardwareVolumeControl(
                unitId = fu.unitId,
                isUac2 = isUac2,
                volumeChannels = fu.volumeChannels,
                muteChannels = fu.muteChannels,
                minRaw = minRaw,
                maxRaw = maxRaw,
                effectiveMaxRaw = effectiveMaxRaw,
                resRaw = safeRes,
            )
            trace(
                "hwVol: DETECTED unit=0x${fu.unitId.toString(16)} uac=${if (isUac2) "2.0" else "1.0"} " +
                    "ch=${fu.volumeChannels} muteCh=${fu.muteChannels} " +
                    "range=[${"%.1f".format(minRaw / 256f)}, ${"%.1f".format(effectiveMaxRaw / 256f)}] dB " +
                    "(rawMax=${"%.1f".format(maxRaw / 256f)} dB, res=${"%.2f".format(safeRes / 256f)} dB)",
            )
            return control
        }

        trace("hwVol: candidate FEATURE_UNIT(s) failed GET_RANGE/GET_MIN-MAX; using -60 dB software curve")
        return null
    }

    /** Returns (minRaw, maxRaw, resRaw) in 1/256 dB signed units, or null if unsupported/invalid. */
    private fun queryFeatureUnitVolumeRange(
        conn: UsbDeviceConnection,
        fu: ParsedFeatureUnit,
        isUac2: Boolean,
    ): Triple<Int, Int, Int>? {
        val ch = fu.volumeChannels.firstOrNull() ?: return null
        val wIndex = (fu.unitId shl 8) or (audioControlInterfaceId and 0xFF)
        val wValue = (0x02 shl 8) or (ch and 0xFF) // FU_VOLUME_CONTROL = 0x02
        if (isUac2) {
            val buf = ByteArray(64)
            val ret = conn.controlTransfer(0xA1, 0x02, wValue, wIndex, buf, buf.size, CONTROL_TIMEOUT_MS)
            if (ret < 8) return null
            val numSubRanges = readLeUnsigned16(buf, 0)
            if (numSubRanges <= 0) return null
            val available = ((ret - 2) / 6).coerceAtMost(numSubRanges)
            var bestMin = 0
            var bestMax = 0
            var bestRes = 0
            var bestSpan = -1
            for (idx in 0 until available) {
                val base = 2 + idx * 6
                val rMin = readLeSigned16(buf, base)
                val rMax = readLeSigned16(buf, base + 2)
                val rRes = readLeUnsigned16(buf, base + 4)
                if (rMax > rMin) {
                    val span = (if (rMax > 0 && rMin < 0) 0 else rMax) - rMin.coerceAtLeast(-127 * 256)
                    if (span > bestSpan) {
                        bestSpan = span
                        bestMin = rMin
                        bestMax = rMax
                        bestRes = rRes
                    }
                }
            }
            return if (bestSpan > 0) Triple(bestMin, bestMax, bestRes) else null
        } else {
            val minBuf = ByteArray(2)
            val maxBuf = ByteArray(2)
            val resBuf = ByteArray(2)
            val rMinRet = conn.controlTransfer(0xA1, 0x82, wValue, wIndex, minBuf, 2, CONTROL_TIMEOUT_MS)
            val rMaxRet = conn.controlTransfer(0xA1, 0x83, wValue, wIndex, maxBuf, 2, CONTROL_TIMEOUT_MS)
            if (rMinRet < 2 || rMaxRet < 2) return null
            val rMin = readLeSigned16(minBuf, 0)
            val rMax = readLeSigned16(maxBuf, 0)
            if (rMax <= rMin) return null
            val rResRet = conn.controlTransfer(0xA1, 0x84, wValue, wIndex, resBuf, 2, CONTROL_TIMEOUT_MS)
            val rRes = if (rResRet >= 2) readLeUnsigned16(resBuf, 0) else 0
            return Triple(rMin, rMax, rRes)
        }
    }

    /**
     * Applies normalized volume (0f..1f) directly to the connected DAC's UAC 1.0/2.0
     * hardware Feature Unit using a universal perceptual -60 dB curve.
     *
     * Return value (residual linear software gain):
     * - `1f`  : hardware handled the full target volume -> keep PCM bytes 100% untouched (True BitPerfect!).
     * - `<1f` : hardware hit its floor (e.g. a -30 dB dongle asked for -48 dB) -> apply ONLY this small
     *           residual gain in software so 20% volume feels identically quiet across all DACs.
     * - `0f`  : true mute at 0%.
     * - `null`: hardware volume unsupported or USB control transfer failed -> use full -60 dB software fallback.
     */
    fun applyHardwareVolume(normalized: Float, force: Boolean = false): Float? {
        synchronized(volumeLock) {
            val hw = hardwareVolume ?: return null
            val conn = connection ?: return null
            val v = normalized.coerceIn(0f, 1f)
            val wIndex = (hw.unitId shl 8) or (audioControlInterfaceId and 0xFF)

            if (v <= 0.001f) {
                var ok = false
                if (hw.muteChannels.isNotEmpty() && (force || lastHwMuted != true)) {
                    val muteBuf = byteArrayOf(1)
                    ok = writeFeatureControl(conn, wIndex, 0x01, hw.muteChannels, muteBuf)
                    if (ok) lastHwMuted = true
                } else if (lastHwMuted == true) {
                    ok = true
                }
                if (force || lastHwVolumeRaw != hw.minRaw) {
                    val volBuf = encodeSigned16Le(hw.minRaw)
                    if (writeFeatureControl(conn, wIndex, 0x02, hw.volumeChannels, volBuf)) {
                        lastHwVolumeRaw = hw.minRaw
                        ok = true
                    }
                } else if (lastHwVolumeRaw == hw.minRaw) {
                    ok = true
                }
                return if (ok) 0f else null
            }

            // Ensure unmuted above 0% volume.
            if (hw.muteChannels.isNotEmpty() && (force || lastHwMuted != false)) {
                val unmuteBuf = byteArrayOf(0)
                if (writeFeatureControl(conn, wIndex, 0x01, hw.muteChannels, unmuteBuf)) {
                    lastHwMuted = false
                }
            }

            // Map 0..1 perceptually over a 60 dB range anchored at effectiveMaxDb (usually 0 dB).
            val minDb = hw.minDb
            val maxDb = hw.maxDb
            val desiredDb = if (v >= 0.999f) maxDb else maxDb + 60f * (v - 1f)
            val hwDb = desiredDb.coerceIn(minDb, maxDb)
            val rawTarget = snapRawToResolution((hwDb * 256f).toInt(), hw)

            if (force || lastHwVolumeRaw != rawTarget) {
                val volBuf = encodeSigned16Le(rawTarget)
                if (!writeFeatureControl(conn, wIndex, 0x02, hw.volumeChannels, volBuf)) {
                    Log.w(TAG, "applyHardwareVolume: SET_CUR failed (unit=0x${hw.unitId.toString(16)} raw=$rawTarget)")
                    return null
                }
                lastHwVolumeRaw = rawTarget
                persistDirtyHardwareVolume(hw)
            }

            if (v >= 0.999f) return 1f
            // If DAC's hardware floor is shallower than our -60 dB target (e.g. minDb = -30 dB at 20% = -48 dB),
            // trim only the leftover deficit in software so sensitive IEMs never blast.
            val deficitDb = desiredDb - minDb
            return if (deficitDb < -0.5f) {
                Math.pow(10.0, deficitDb / 20.0).toFloat().coerceIn(0f, 1f)
            } else {
                1f
            }
        }
    }

    private fun queryCurrentVolumeRaw(
        conn: UsbDeviceConnection,
        hw: HardwareVolumeControl,
    ): Int? {
        val ch = hw.volumeChannels.firstOrNull() ?: return null
        val wIndex = (hw.unitId shl 8) or (audioControlInterfaceId and 0xFF)
        val wValue = (0x02 shl 8) or (ch and 0xFF)
        val buf = ByteArray(2)
        val bRequest = if (hw.isUac2) 0x01 else 0x81
        val ret = conn.controlTransfer(0xA1, bRequest, wValue, wIndex, buf, 2, CONTROL_TIMEOUT_MS)
        return if (ret >= 2) readLeSigned16(buf, 0) else null
    }

    private fun persistDirtyHardwareVolume(hw: HardwareVolumeControl) {
        val key = activeDeviceKey ?: return
        runCatching {
            hwRestorePrefs.edit()
                .putBoolean("dirty", true)
                .putString("device_key", key)
                .putInt("unit_id", hw.unitId)
                .putInt("ctrl_iface", audioControlInterfaceId)
                .putString("vol_channels", hw.volumeChannels.joinToString(","))
                .putString("mute_channels", hw.muteChannels.joinToString(","))
                // Always restore to unity gain (effectiveMaxRaw, capped at 0 dB) after a killed
                // session instead of a possibly stale attenuated GET_CUR reading.
                .putInt("initial_raw", hw.effectiveMaxRaw)
                .apply()
        }
    }

    /**
     * If a previous process was killed mid-Bit-Perfect, safely restores the DAC's saved
     * pre-Bit-Perfect hardware volume and unmutes it via control-only transfers WITHOUT
     * detaching `snd-usb-audio` or claiming interfaces.
     */
    fun restoreAfterKilledSessionIfNeeded(): Boolean {
        if (!hwRestorePrefs.getBoolean("dirty", false)) return false
        val savedKey = hwRestorePrefs.getString("device_key", null) ?: return false
        val dev = findUsbAudioDevice() ?: return false
        if ("${dev.vendorId}:${dev.productId}" != savedKey) return false
        if (!hasPermission(dev)) return false
        val unitId = hwRestorePrefs.getInt("unit_id", -1)
        val ctrlIface = hwRestorePrefs.getInt("ctrl_iface", -1)
        val volChannels = hwRestorePrefs.getString("vol_channels", "")
            .orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        val muteChannels = hwRestorePrefs.getString("mute_channels", "")
            .orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        val initRaw = hwRestorePrefs.getInt("initial_raw", 0)
        if (unitId < 0 || ctrlIface < 0) {
            hwRestorePrefs.edit().putBoolean("dirty", false).apply()
            return false
        }
        val tempConn = runCatching { usbManager.openDevice(dev) }.getOrNull() ?: return false
        return try {
            val wIndex = (unitId shl 8) or (ctrlIface and 0xFF)
            if (muteChannels.isNotEmpty()) {
                runCatching { writeFeatureControl(tempConn, wIndex, 0x01, muteChannels, byteArrayOf(0)) }
            }
            val ok = if (volChannels.isNotEmpty()) {
                runCatching { writeFeatureControl(tempConn, wIndex, 0x02, volChannels, encodeSigned16Le(initRaw)) }
                    .getOrDefault(false)
            } else {
                true
            }
            hwRestorePrefs.edit().putBoolean("dirty", false).apply()
            Log.i(TAG, "Restored USB DAC hardware volume after killed session: ${"%.1f".format(initRaw / 256f)} dB ok=$ok")
            ok
        } finally {
            runCatching { tempConn.close() }
        }
    }

    private fun writeFeatureControl(
        conn: UsbDeviceConnection,
        wIndex: Int,
        controlSelector: Int,
        channels: List<Int>,
        data: ByteArray,
    ): Boolean {
        var anyOk = false
        for (ch in channels) {
            val wValue = (controlSelector shl 8) or (ch and 0xFF)
            val ret = conn.controlTransfer(
                0x21, // Host-to-Device | Class | Interface
                0x01, // SET_CUR
                wValue,
                wIndex,
                data,
                data.size,
                CONTROL_TIMEOUT_MS,
            )
            if (ret == data.size) {
                anyOk = true
            }
        }
        return anyOk
    }

    private fun encodeSigned16Le(value: Int): ByteArray {
        val clamped = value.coerceIn(-32768, 32767)
        return byteArrayOf((clamped and 0xFF).toByte(), ((clamped shr 8) and 0xFF).toByte())
    }

    private fun snapRawToResolution(targetRaw: Int, hw: HardwareVolumeControl): Int {
        if (targetRaw >= hw.effectiveMaxRaw) return hw.effectiveMaxRaw
        if (targetRaw <= hw.minRaw) return hw.minRaw
        val res = hw.resRaw
        if (res <= 0) return targetRaw
        val steps = Math.round((targetRaw - hw.minRaw).toFloat() / res.toFloat())
        return (hw.minRaw + steps * res).coerceIn(hw.minRaw, hw.effectiveMaxRaw)
    }

    private fun selectClockSelectorPinIfNeeded(conn: UsbDeviceConnection, targetClockSourceId: Int) {
        if (parsedClockSelectorId <= 0 || parsedClockSelectorPins.isEmpty()) return
        val pinZeroIndex = parsedClockSelectorPins.indexOf(targetClockSourceId)
        if (pinZeroIndex < 0) return
        val pinNumber = (pinZeroIndex + 1).toByte() // UAC2 Clock Selector pins are 1-based
        val pinData = byteArrayOf(pinNumber)
        val wIndex = (parsedClockSelectorId shl 8) or (audioControlInterfaceId and 0xFF)
        val ret = conn.controlTransfer(
            0x21,
            0x01,   // SET_CUR
            0x0100, // CS_CLOCK_SELECTOR_CONTROL
            wIndex,
            pinData,
            pinData.size,
            CONTROL_TIMEOUT_MS,
        )
        Log.i(TAG, "selectClockSelectorPin: selector=0x${parsedClockSelectorId.toString(16)} -> pin=$pinNumber (csId=0x${targetClockSourceId.toString(16)}, ret=$ret)")
    }

    /**
     * Set the sample rate on a UAC2 Clock Source entity via SET_CUR control transfer,
     * with Clock Selector switching for dual-oscillator DACs and UAC1 Endpoint fallback.
     */
    fun setSampleRate(sampleRateHz: Int): Boolean {
        val conn = connection ?: return false
        lastRateWriteTrusted = false
        if (currentUacVersion == 100) {
            // UAC1 has no Clock Source entities. Blasting UAC2 SET_CUR at
            // guessed entity IDs can hit a Feature/Mixer unit instead and
            // never sets the rate. UAC1 sets it on the streaming endpoint.
            val ok = setUac1EndpointRate(conn, sampleRateHz)
            lastRateWriteTrusted = ok
            trace("setSampleRate($sampleRateHz) UAC1 endpoint: ${if (ok) "OK" else "FAILED"}")
            return ok
        }

        val data = ByteArray(4)
        data[0] = (sampleRateHz and 0xFF).toByte()
        data[1] = ((sampleRateHz shr 8) and 0xFF).toByte()
        data[2] = ((sampleRateHz shr 16) and 0xFF).toByte()
        data[3] = ((sampleRateHz shr 24) and 0xFF).toByte()

        // Prioritize the Clock Source entity whose GET_RANGE explicitly includes sampleRateHz
        // (critical for dual-oscillator DACs with separate 44.1kHz and 48kHz crystals).
        // When several clocks accept the rate, prefer the one with the widest
        // range: a clock fixed to a single rate (typically 48 kHz) is almost
        // always the capture/mic path (e.g. KEFINE Loric: 0x3={48k} vs
        // 0x6={44.1k..384k}). Only matters if the topology walk failed.
        val matchingClockSources = clockSourceRateMap.entries
            .filter { sampleRateHz in it.value }
            .sortedByDescending { it.value.size }
            .map { it.key }
        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val playbackClocks = playbackClockSourceIds
        val clockSourceIds = buildList {
            if (playbackClocks.isNotEmpty()) {
                // Known topology: only ever program the playback path. A
                // capture-path clock accepting the rate proves nothing.
                addAll(matchingClockSources.filter { it in playbackClocks })
                addAll(playbackClocks)
            } else if (matchingClockSources.isNotEmpty()) {
                addAll(matchingClockSources)
            } else if (parsedClockSourceIds.isNotEmpty()) {
                addAll(parsedClockSourceIds)
            } else if (detectedId > 0) {
                add(detectedId)
            } else {
                addAll(
                    listOf(
                        0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x0D,
                        0x28, 0x29, 0x2A, 0x06, 0x07, 0x08,
                        0x10, 0x11, 0x12, 0x20, 0x21, 0x22,
                    )
                )
            }
        }.distinct()

        for (csId in clockSourceIds) {
            selectClockSelectorPinIfNeeded(conn, csId)
            val wIndex = (csId shl 8) or (audioControlInterfaceId and 0xFF)
            val ret = conn.controlTransfer(
                    0x21,    // bmRequestType: Host-to-Device, Class, Interface
                    0x01,    // bRequest: SET_CUR
                    0x0100,  // wValue: CS_SAM_FREQ_CONTROL
                    wIndex,
                    data,
                    data.size,
                    CONTROL_TIMEOUT_MS     // timeout ms
            )
            if (ret == data.size) {
                activeClockSourceId = csId
                lastRateWriteTrusted = csId in parsedClockSourceIds ||
                    csId in playbackClockSourceIds ||
                    clockSourceRateMap[csId]?.contains(sampleRateHz) == true
                Log.i(TAG, "setSampleRate($sampleRateHz Hz): SUCCESS with clockSourceId=0x${csId.toString(16)} (wIndex=0x${wIndex.toString(16)}, ret=$ret, trusted=$lastRateWriteTrusted)")
                return true
            }
        }

        // UAC 1.0 fallback: Endpoint SAMPLING_FREQ_CONTROL (bmRequestType=0x22, bRequest=0x01, wValue=0x0100)
        val epOut = cachedDeviceInfo?.endpointOutAddress ?: -1
        if (epOut > 0) {
            val uac1Data = byteArrayOf(
                (sampleRateHz and 0xFF).toByte(),
                ((sampleRateHz shr 8) and 0xFF).toByte(),
                ((sampleRateHz shr 16) and 0xFF).toByte(),
            )
            val ret = conn.controlTransfer(
                0x22,
                0x01,
                0x0100,
                epOut,
                uac1Data,
                uac1Data.size,
                CONTROL_TIMEOUT_MS,
            )
            if (ret == uac1Data.size) {
                lastRateWriteTrusted = true
                Log.i(TAG, "setSampleRate($sampleRateHz Hz): SUCCESS via UAC1 endpoint 0x${epOut.toString(16)}")
                return true
            }
        }

        Log.w(TAG, "setSampleRate($sampleRateHz Hz): all clock source IDs failed, DAC may auto-detect")
        return false
    }

    /**
     * Read the current sample rate from the DAC via UAC2 GET_CUR (or UAC1 Endpoint GET_CUR).
     * This verifies whether our SET_CUR actually took effect.
     */
    fun readSampleRate(): Int {
        val conn = connection ?: return -1
        if (currentUacVersion == 100) {
            val rate = readUac1EndpointRate(conn)
            trace("readSampleRate UAC1 endpoint: ${if (rate > 0) "$rate Hz" else "not supported by the DAC"}")
            return rate
        }
        val data = ByteArray(4)

        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val clockSourceIds = buildList {
            if (activeClockSourceId > 0) add(activeClockSourceId)
            if (parsedClockSourceIds.isNotEmpty()) {
                addAll(parsedClockSourceIds)
            } else if (detectedId > 0) {
                add(detectedId)
            } else {
                addAll(listOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x28, 0x29))
            }
        }.distinct()
        for (csId in clockSourceIds) {
            val wIndex = (csId shl 8) or (audioControlInterfaceId and 0xFF)
            val ret = conn.controlTransfer(
                    0xA1,    // bmRequestType: Device-to-Host, Class, Interface
                    0x01,    // bRequest: GET_CUR (actually CUR is 0x01 for both)
                    0x0100,  // wValue: CS_SAM_FREQ_CONTROL
                    wIndex,
                    data,
                    data.size,
                    CONTROL_TIMEOUT_MS
            )
            if (ret >= 4) {
                val rate = (data[0].toInt() and 0xFF) or
                        ((data[1].toInt() and 0xFF) shl 8) or
                        ((data[2].toInt() and 0xFF) shl 16) or
                        ((data[3].toInt() and 0xFF) shl 24)
                Log.i(TAG, "readSampleRate: GET_CUR clockSourceId=0x${csId.toString(16)} " +
                        "returned $rate Hz (raw=${data.joinToString(",") { "0x${(it.toInt() and 0xFF).toString(16)}" }})")
                return rate
            }
        }

        val epOut = cachedDeviceInfo?.endpointOutAddress ?: -1
        if (epOut > 0) {
            val uac1Data = ByteArray(3)
            val ret = conn.controlTransfer(
                0xA2,
                0x81, // UAC1 GET_CUR
                0x0100,
                epOut,
                uac1Data,
                uac1Data.size,
                CONTROL_TIMEOUT_MS,
            )
            if (ret >= 3) {
                val rate = readLeInt24(uac1Data, 0)
                if (rate in 8000..1536000) {
                    Log.i(TAG, "readSampleRate: UAC1 endpoint 0x${epOut.toString(16)} returned $rate Hz")
                    return rate
                }
            }
        }

        Log.w(TAG, "readSampleRate: all GET_CUR attempts failed")
        return -1
    }

    /**
     * Read the CLOCK_VALID control from the DAC via UAC2 GET_CUR.
     * This checks whether the Clock Source entity's clock is locked and stable
     * after a sample rate change. Standard practice per UAC2 spec: verify clock after SET_CUR before proceeding.
     *
     * UAC2 spec: Clock Source descriptor, CS = 0x02 (CUR_CLOCK_VALID_CONTROL)
     * Returns: true if clock is valid, false if not or on error.
     */
    private fun setUac1EndpointRate(conn: UsbDeviceConnection, rate: Int): Boolean {
        val epOut = cachedDeviceInfo?.endpointOutAddress ?: return false
        if (epOut <= 0) return false
        val data = byteArrayOf(
            (rate and 0xFF).toByte(),
            ((rate shr 8) and 0xFF).toByte(),
            ((rate shr 16) and 0xFF).toByte(),
        )
        // bmRequestType 0x22 = Host-to-Device | Class | Endpoint, SET_CUR (0x01),
        // wValue = SAMPLING_FREQ_CONTROL (0x01) << 8, wIndex = endpoint address.
        return conn.controlTransfer(0x22, 0x01, 0x0100, epOut, data, data.size, CONTROL_TIMEOUT_MS) == data.size
    }

    private fun readUac1EndpointRate(conn: UsbDeviceConnection): Int {
        val epOut = cachedDeviceInfo?.endpointOutAddress ?: return -1
        if (epOut <= 0) return -1
        val data = ByteArray(3)
        val ret = conn.controlTransfer(0xA2, 0x81, 0x0100, epOut, data, data.size, CONTROL_TIMEOUT_MS)
        if (ret < 3) return -1
        val rate = readLeInt24(data, 0)
        return if (rate in 8000..1536000) rate else -1
    }

    /** Text report of what the driver saw and decided, plus raw descriptors. */
    fun diagnosticReport(): String = buildString {
        synchronized(trace) { append(trace) }
        val raw = connection?.rawDescriptors
        if (raw != null) {
            append("descriptors(${raw.size} B):\n")
            raw.toList().chunked(32).forEach { row ->
                append(row.joinToString("") { "%02x".format(it.toInt() and 0xFF) }).append('\n')
            }
        }
    }

    fun readClockValid(): Boolean {
        val conn = connection ?: return false
        val data = ByteArray(1)

        val detectedId = cachedDeviceInfo?.clockSourceId ?: -1
        val clockSourceIds = if (detectedId > 0) intArrayOf(detectedId)
                else intArrayOf(0x05, 0x09, 0x0A, 0x0B, 0x0C, 0x28, 0x29)
        for (csId in clockSourceIds) {
            val wIndex = (csId shl 8) or (audioControlInterfaceId and 0xFF)
            val ret = conn.controlTransfer(
                    0xA1,    // bmRequestType: Device-to-Host, Class, Interface
                    0x01,    // bRequest: GET_CUR
                    0x0200,  // wValue: CS=0x02 (CLOCK_VALID_CONTROL), CN=0x00
                    wIndex,
                    data,
                    data.size,
                    CONTROL_TIMEOUT_MS
            )
            if (ret >= 1) {
                val valid = data[0].toInt() and 0x01
                Log.i(TAG, "readClockValid: clockSourceId=0x${csId.toString(16)} valid=$valid")
                return valid == 1
            }
        }
        Log.w(TAG, "readClockValid: all GET_CUR attempts failed")
        return false
    }

    /**
     * Set the alternate setting on the streaming interface via Java API.
     * This may properly allocate USB bandwidth, which the native ioctl might not.
     */
    fun setAltSetting(altSetting: Int): Boolean {
        val conn = connection ?: return false
        val device = currentDevice ?: return false

        // Find the UsbInterface with the matching alt setting
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2 &&
                iface.alternateSetting == altSetting &&
                isPlaybackId(iface.id)) {
                val result = conn.setInterface(iface)
                Log.i(TAG, "setAltSetting($altSetting) via Java API: $result " +
                        "(iface id=${iface.id}, endpoints=${iface.endpointCount})")
                return result
            }
        }

        Log.w(TAG, "setAltSetting($altSetting): no matching UsbInterface found, " +
                "trying all AudioStreaming interfaces...")

        // Fallback: try any AudioStreaming interface with matching alt
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == UsbConstants.USB_CLASS_AUDIO &&
                iface.interfaceSubclass == 2) {
                Log.d(TAG, "  interface $i: id=${iface.id} alt=${iface.alternateSetting} " +
                        "endpoints=${iface.endpointCount}")
            }
        }

        return false
    }

}

/**
 * Expands a UAC clock/format rate interval to common sample rates that the
 * interval actually permits. A zero resolution means the interval is
 * continuous; a positive resolution admits rates aligned from [minimumHz].
 */
fun supportedStandardRatesInRange(minimumHz: Int, maximumHz: Int, resolutionHz: Int): Set<Int> {
    if (minimumHz <= 0 || maximumHz < minimumHz) return emptySet()
    val standardRates = intArrayOf(
        44100, 48000, 88200, 96000, 176400, 192000, 352800, 384000, 705600, 768000,
    )
    return buildSet {
        add(minimumHz)
        add(maximumHz)
        for (rate in standardRates) {
            if (rate in minimumHz..maximumHz &&
                (resolutionHz <= 0 || (rate - minimumHz) % resolutionHz == 0)
            ) {
                add(rate)
            }
        }
    }
}
