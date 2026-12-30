/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import app.video.player.audio.BitPerfectLocalAudioPlayer
import app.video.player.data.network.proxy.NetworkStreamingProxy
import app.video.player.data.network.proxy.XtreamStreamingProxy
import app.video.player.domain.network.NetworkPlaybackUri
import app.video.player.domain.network.XtreamPlaybackUri
import app.video.player.network.AndroidCookieJar
import app.video.player.preferences.AdvancedPreferences
import app.video.player.preferences.AudioChannels
import app.video.player.preferences.AudioPreferences
import app.video.player.preferences.PlayerPreferences
import app.video.player.preferences.SpatialAudioMode
import app.video.player.preferences.MpvConfigControlledFeatures
import app.video.player.preferences.MpvConfigOverridePolicy
import app.video.player.utils.media.HttpUtils
import `is`.xyz.mpv.MPVLib
import `is`.xyz.mpv.MPVNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.withLock
import kotlin.concurrent.write

data class PlaybackSessionState(
  val phase: PlaybackPhase = PlaybackPhase.UNINITIALIZED,
  val generation: Long = 0L,
  val activeGeneration: Long = 0L,
  val surfaceAttached: Boolean = false,
  val paused: Boolean = true,
  val currentItem: PlaybackItem? = null,
  val error: String? = null,
  /** Why the current network media is waiting for data, or null while it plays (or is local). */
  val bufferingReason: BufferingReason? = null,
) {
  val isBuffering: Boolean
    get() = bufferingReason != null
}

/** What a playing network stream is waiting for. File opening is reported by the player screen. */
enum class BufferingReason {
  /** mpv paused playback until enough media is cached. */
  CACHE,

  /** A seek is waiting for the stream to deliver data at the new position. */
  SEEKING,
}

data class PlaybackPositionRestoreOverride(
  val positionSeconds: Double?,
  val paused: Boolean,
)

/** A native-backed property that remains safe to access before the libmpv core exists. */
class PlaybackProperty<T> internal constructor(
  internal val format: Int,
  private val reader: (String) -> T?,
) {
  private val states = ConcurrentHashMap<String, MutableStateFlow<T?>>()

  operator fun get(property: String): StateFlow<T?> {
    val candidate = MutableStateFlow<T?>(null)
    val existing = states.putIfAbsent(property, candidate)
    val state = existing ?: candidate
    if (existing == null) {
      PlaybackSession.observeProperty(property, format)
      state.value = reader(property)
    }
    return state.asStateFlow()
  }

  internal fun emit(
    property: String,
    value: T?,
  ) {
    states[property]?.value = value
  }

  internal fun reobserve() {
    states.forEach { (property, state) ->
      PlaybackSession.observeProperty(property, format)
      state.value = reader(property)
    }
  }
}

/**
 * The one process-wide owner of libmpv playback state.
 *
 * Android screens and the playback service may observe or control this object, but none of them
 * owns the native core. This makes rotation, PiP, background playback, and notification re-entry
 * attachment changes instead of competing create/destroy cycles.
 */
@Suppress("TooManyFunctions")
object PlaybackSession : MPVLib.EventObserver {
  private const val TAG = "PlaybackSession"
  private const val SPATIAL_AUDIO_LABEL = "horizonplayer-spatial"
  private const val BALANCE_AUDIO_LABEL = "horizonplayer-balance"
  private const val AUTO_EQ_LABEL = "horizonplayer-autoeq"
  // Increase side/mid ratio without adding peak gain: each row's absolute weights sum to 1.
  private const val SPATIAL_AUDIO_FILTER =
    "@horizonplayer-spatial:lavfi=[pan=stereo|c0=0.85*c0-0.15*c1|c1=0.85*c1-0.15*c0]"
  private var spatialAudioObserverStarted = false
  private var appliedSpatialFilter: String? = null
  private var appliedBalanceFilter: String? = null
  private var appliedAutoEqFilter: String? = null
  private val nativeEvents = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
  private var nativeObserver: NativeEventObserver? = null

  private class NativeEventObserver : MPVLib.EventObserver {
    private fun enqueue(action: () -> Unit) {
      nativeEvents.launch {
        nativeLifecycleLock.read {
          stateLock.withLock {
            if (nativeObserver === this@NativeEventObserver) action()
          }
        }
      }
    }

    override fun eventProperty(property: String) = enqueue { PlaybackSession.eventProperty(property) }

    override fun eventProperty(property: String, value: Long) = enqueue { PlaybackSession.eventProperty(property, value) }

    override fun eventProperty(property: String, value: Boolean) = enqueue { PlaybackSession.eventProperty(property, value) }

    override fun eventProperty(property: String, value: String) = enqueue { PlaybackSession.eventProperty(property, value) }

    override fun eventProperty(property: String, value: Double) = enqueue { PlaybackSession.eventProperty(property, value) }

    override fun eventProperty(property: String, value: MPVNode) = enqueue { PlaybackSession.eventProperty(property, value) }

    override fun event(eventId: Int, data: MPVNode) = enqueue { PlaybackSession.event(eventId, data) }
  }

  private fun unregisterNativeObserver() {
    val observer = nativeObserver ?: return
    nativeObserver = null
    MPVLib.removeObserver(observer)
  }

  private val BUFFERING_STATUS_PROPERTIES = setOf("pause", "paused-for-cache", "seeking", "demuxer-via-network", "eof-reached")
  private const val PLAYBACK_TRANSITION_AUDIO_RESTORE_DELAY_MS = 180L
  private const val AMBIENT_SHADER_PREFIX = "ambient_"
  private const val AMBIENT_SHADER_SUFFIX = ".glsl"
  private val TIMELINE_PROPERTIES =
    setOf(
      "time-pos",
      "duration",
      "playback-time",
      "playtime-remaining",
      "time-remaining",
      "percent-pos",
    )
  private val AUDIO_SUBTITLE_TRACK_PROPERTIES = setOf("aid", "sid", "secondary-sid")

  /**
   * Stronger libavformat probing only for local audio/video items whose library duration is
   * missing. This check never reads files or metadata and is therefore safe on the load path.
   * Network streams, archive entries and audiobooks keep their normal startup settings.
   */
  private fun shouldProbeMissingDuration(item: PlaybackItem, playableUri: String): Boolean {
    if ((item.durationSeconds ?: 0) > 0 || item.audiobook != null) return false
    if (item.networkSource != null || item.declaredMediaKind() == DeclaredPlaybackMediaKind.UNKNOWN) return false
    if (app.video.player.domain.archive.ZipArchiveMedia.isPlaybackUri(item.originalUri)) return false
    return playableUri.startsWith("/") ||
      playableUri.startsWith("file://", ignoreCase = true) ||
      playableUri.startsWith("content://", ignoreCase = true) ||
      playableUri.startsWith("fd://", ignoreCase = true)
  }

  /** URI schemes whose playback goes through a network protocol in libmpv. */
  private val STREAMING_OPTION_SCHEMES =
    setOf(
      "http", "https", "smb", "nfs", "ftp", "ftps", "sftp",
      "rtmp", "rtmps", "rtsp", "rtsps", "mms", "mmsh", "sctp", "gopher",
    )

  private enum class EndFileReason {
    EOF,
    STOP,
    QUIT,
    ERROR,
    REDIRECT,
    UNKNOWN,
  }

  private data class NetworkStreamRegistration(
    val proxy: NetworkStreamingProxy? = null,
    val xtreamProxy: XtreamStreamingProxy? = null,
    val streamId: String,
    val archiveDescriptor: android.os.ParcelFileDescriptor? = null,
  )

  private data class ResolvedPlayable(
    val uri: String,
    val registration: NetworkStreamRegistration? = null,
  )

  /** A video selection belongs to one file, not to the Activity or its replacement Surface. */
  private data class SuspendedVideoTrack(
    val id: Int,
    val generation: Long,
  )

  /**
   * Write-locked only during native core creation/destruction; read-locked around active-core
   * [MPVLib] calls so concurrent commands or property reads never block [stateLock] or each other.
   */
  private val nativeLifecycleLock = ReentrantReadWriteLock()
  /** Guards Kotlin-side session, queue, and surface state. Never hold across blocking `MPVLib.command`. */
  private val stateLock = ReentrantLock(true)
  /** Serializes `load` and `stop` native sequences without blocking [stateLock]. */
  private val loadStopLock = ReentrantLock(true)
  private val audioPreferences by lazy {
    org.koin.java.KoinJavaComponent.get<AudioPreferences>(AudioPreferences::class.java)
  }
  private val playerPreferences by lazy {
    org.koin.java.KoinJavaComponent.get<PlayerPreferences>(PlayerPreferences::class.java)
  }
  private val observers = CopyOnWriteArraySet<MPVLib.EventObserver>()
  private val _state = MutableStateFlow(PlaybackSessionState())
  private val _queue = MutableStateFlow(PlaybackQueueState())
  private val _videoZoom = MutableStateFlow(0f)
  private val _videoPanX = MutableStateFlow(0f)
  private val _videoPanY = MutableStateFlow(0f)
  private val streamSequence = AtomicLong()
  private val observedProperties = mutableSetOf<Pair<String, Int>>()
  private val playbackTransitionAudioGuardHandler = Handler(Looper.getMainLooper())

  val state: StateFlow<PlaybackSessionState> = _state.asStateFlow()
  val queue: StateFlow<PlaybackQueueState> = _queue.asStateFlow()
  val videoZoom: StateFlow<Float> = _videoZoom.asStateFlow()
  val videoPanX: StateFlow<Float> = _videoPanX.asStateFlow()
  val videoPanY: StateFlow<Float> = _videoPanY.asStateFlow()

  val videoBackgroundPlaybackEnabled: Flow<Boolean> by lazy {
    audioPreferences.videoBackgroundPlaybackChanges(state.map(::videoBackgroundPlaybackId).distinctUntilChanged())
  }

  internal fun videoBackgroundPlaybackId(playbackState: PlaybackSessionState): String? =
    playbackState.currentItem?.takeUnless { it.audiobook != null || it.isDefinitelyAudioOnly() }?.stableId

  fun isVideoBackgroundPlaybackEnabled(): Boolean {
    val current = _state.value
    val item = current.currentItem
    if (item != null && YouTubePlaybackResolver.isYouTubeItem(item) && !item.isDefinitelyAudioOnly()) {
      val behavior =
        runCatching {
          org.koin.core.context.GlobalContext.get().get<app.video.player.data.youtube.YouTubeTabStore>().config.value.videoBackgroundBehavior
        }.getOrNull()
      if (behavior != null) {
        return behavior != app.video.player.data.youtube.YouTubeBackgroundBehavior.PAUSE
      }
    }
    return audioPreferences.getVideoBackgroundPlayback(videoBackgroundPlaybackId(current))
  }

  fun setVideoBackgroundPlaybackEnabled(enabled: Boolean) {
    stateLock.withLock {
      audioPreferences.setVideoBackgroundPlayback(videoBackgroundPlaybackId(_state.value), enabled)
    }
  }

  fun setVideoTransformZoom(zoom: Float) {
    _videoZoom.value = zoom
  }

  fun setVideoTransformPan(
    x: Float,
    y: Float,
  ) {
    _videoPanX.value = x
    _videoPanY.value = y
  }

  @Volatile private var bitPerfectPlayer: BitPerfectLocalAudioPlayer? = null
  @Volatile private var bitPerfectActive = false
  @Volatile private var bitPerfectUsingUserspaceUsb = false
  @Volatile private var bitPerfectGeneration = 0L
  @Volatile private var bitPerfectDurationSec: Double? = null
  @Volatile private var bitPerfectPositionSec = 0.0
  @Volatile private var bitPerfectSampleRate: Int? = null
  @Volatile private var bitPerfectChannelCount: Int? = null
  @Volatile private var bitPerfectFormat: String? = null
  @Volatile private var bitPerfectCodec: String? = null
  @Volatile private var bitPerfectBitsPerSample: String? = null
  @Volatile private var bitPerfectEofReached = false
  @Volatile private var bitPerfectLastObserverEmitMs = 0L

  @Volatile private var bitPerfectVolumeModeLabel: String = ""
  @Volatile private var lastBitPerfectToggleUri: String? = null
  @Volatile private var lastBitPerfectTogglePosSec: Double = 0.0
  @Volatile private var lastBitPerfectReloadUri: String? = null
  @Volatile private var lastBitPerfectReloadAtMs: Long = 0L
  @Volatile private var lastBitPerfectDisableUri: String? = null
  @Volatile private var lastBitPerfectDisableAtMs: Long = 0L

  val isBitPerfectActive: Boolean
    get() = bitPerfectActive

  val currentBitPerfectVolumeMode: String
    get() = bitPerfectVolumeModeLabel

  val currentBitPerfectUserspaceUsb: Boolean
    get() = bitPerfectUsingUserspaceUsb

  private fun stopBitPerfectLocked(keepUsbWarm: Boolean = false) {
    bitPerfectActive = false
    bitPerfectUsingUserspaceUsb = false
    bitPerfectVolumeModeLabel = ""
    bitPerfectGeneration = 0L
    bitPerfectDurationSec = null
    bitPerfectPositionSec = 0.0
    bitPerfectSampleRate = null
    bitPerfectChannelCount = null
    bitPerfectFormat = null
    bitPerfectCodec = null
    bitPerfectBitsPerSample = null
    bitPerfectEofReached = false
    bitPerfectLastObserverEmitMs = 0L
    // Keep the reusable player instance so the next play() joins its teardown job before
    // opening the USB device again.
    if (keepUsbWarm) {
      bitPerfectPlayer?.prepareForNextTrack()
    } else {
      bitPerfectPlayer?.stop()
    }
  }

  fun setBitPerfectVolume(volumeNormalized: Float) {
    bitPerfectPlayer?.setVolume(volumeNormalized)
  }

  /**
   * Switches the currently active local audio track between Bit-Perfect direct output and
   * standard libmpv playback immediately without losing playback position.
   */
  fun onBitPerfectToggled(enabled: Boolean, pauseOnSwitch: Boolean = false) {
    if (enabled) {
      stateLock.withLock {
        lastBitPerfectDisableUri = null
        lastBitPerfectDisableAtMs = 0L
      }
      onUsbPermissionGranted()
      return
    }
    val reload =
      stateLock.withLock {
        lastBitPerfectReloadUri = null
        lastBitPerfectReloadAtMs = 0L
        if (!initialized || !bitPerfectActive) return@withLock null
        val current = _state.value
        val item = current.currentItem ?: return@withLock null
        if (current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND, PlaybackPhase.LOADING)) {
          return@withLock null
        }
        val uri = item.playableUri
        val nowMs = android.os.SystemClock.elapsedRealtime()
        // Guard against duplicate back-to-back unplug / preference-observer calls firing two stops.
        if (lastBitPerfectDisableUri == uri && nowMs - lastBitPerfectDisableAtMs < 1_200L) {
          return@withLock null
        }
        lastBitPerfectDisableUri = uri
        lastBitPerfectDisableAtMs = nowMs
        val posSec =
          bitPerfectPositionSec.takeIf { it.isFinite() && it > 0.0 }
            ?: propDouble["time-pos"].value?.takeIf { it.isFinite() && it > 0.0 }
            ?: 0.0
        val shouldPause = pauseOnSwitch || desiredPaused
        if (pauseOnSwitch) {
          desiredPaused = true
          propBoolean.emit("pause", true)
          updateState { it.copy(paused = true) }
        }
        lastBitPerfectToggleUri = uri
        lastBitPerfectTogglePosSec = posSec
        Triple(item, posSec, shouldPause)
      } ?: return
    val (item, posSec, shouldPause) = reload
    if (pauseOnSwitch) {
      observerSnapshot().forEach { observer ->
        runCatching { observer.eventProperty("pause", true) }
      }
    }
    Log.i(TAG, "Bit-Perfect disabled; switching active audio back to libmpv at ${posSec}s (paused=$shouldPause)")
    nativeEvents.launch(Dispatchers.IO) {
      val gen =
        load(
          item = item,
          restoreSavedPosition = false,
          positionRestoreOverride =
            if (shouldPause) {
              PlaybackPositionRestoreOverride(positionSeconds = posSec, paused = true)
            } else {
              null
            },
          initialPositionSeconds = posSec,
        )
      // Respect any Play tap the user made during the USB -> speaker handoff instead of re-pausing.
      if (gen > 0L && shouldPause && stateLock.withLock { desiredPaused }) {
        setPausedForGeneration(gen, true)
      }
    }
  }

  /**
   * Called by [app.video.player.audio.UsbDacMonitor] when USB host permission is granted.
   * Seamlessly switches an active local audio track onto the userspace USB DAC driver so the
   * user never has to unplug and replug on first connection.
   */
  fun onUsbPermissionGranted() {
    val reload =
      stateLock.withLock {
        if (!initialized || !audioPreferences.bitPerfectAudio.get()) return@withLock null
        val current = _state.value
        val item = current.currentItem ?: return@withLock null
        if (!item.isDefinitelyAudioOnly()) return@withLock null
        if (current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND, PlaybackPhase.LOADING)) {
          return@withLock null
        }
        if (bitPerfectActive && bitPerfectUsingUserspaceUsb) return@withLock null
        val uri = item.playableUri
        if (HttpUtils.isNetworkStream(Uri.parse(uri)) ||
          uri.startsWith("smb://", ignoreCase = true) ||
          uri.startsWith("ftp://", ignoreCase = true)
        ) {
          return@withLock null
        }
        val nowMs = android.os.SystemClock.elapsedRealtime()
        // Guard against duplicate back-to-back triggers from preference observers + explicit toggle
        // calls (which otherwise spawn two racing player:play calls and reset posMs to 0).
        if (lastBitPerfectReloadUri == uri && nowMs - lastBitPerfectReloadAtMs < 1_200L) {
          return@withLock null
        }
        lastBitPerfectReloadUri = uri
        lastBitPerfectReloadAtMs = nowMs
        val posSec =
          if (bitPerfectActive) {
            bitPerfectPositionSec.takeIf { it.isFinite() && it > 0.0 }
              ?: propDouble["time-pos"].value?.takeIf { it.isFinite() && it > 0.0 }
              ?: 0.0
          } else {
            runCatching { MPVLib.getPropertyDouble("time-pos") }.getOrNull()?.takeIf { it.isFinite() && it > 0.0 }
              ?: propDouble["time-pos"].value?.takeIf { it.isFinite() && it > 0.0 }
              ?: (if (lastBitPerfectToggleUri == uri) lastBitPerfectTogglePosSec else 0.0)
          }
        lastBitPerfectToggleUri = uri
        lastBitPerfectTogglePosSec = posSec.coerceAtLeast(0.0)
        Triple(item, posSec.coerceAtLeast(0.0), desiredPaused)
      } ?: return
    val (item, posSec, wasPaused) = reload
    Log.i(TAG, "USB DAC permission granted; switching active audio to userspace USB driver at ${posSec}s")
    nativeEvents.launch(Dispatchers.IO) {
      val gen =
        load(
          item = item,
          restoreSavedPosition = false,
          initialPositionSeconds = posSec,
        )
      if (gen > 0L && wasPaused) {
        setPausedForGeneration(gen, true)
      }
    }
  }

  private fun handleBitPerfectSeekLocked(command: Array<out String>): Double? {
    if (!bitPerfectActive) return null
    if (command.firstOrNull() != "seek") return null
    val target = command.getOrNull(1)?.toDoubleOrNull() ?: return null
    val flags = command.getOrNull(2)?.split('+') ?: listOf("relative")
    val duration = bitPerfectDurationSec ?: 0.0
    val targetSec =
      when {
        "absolute-percent" in flags && duration > 0.0 -> (target / 100.0) * duration
        "absolute" in flags -> target
        else -> bitPerfectPositionSec + target
      }.coerceIn(0.0, duration.takeIf { it > 0.0 } ?: Double.MAX_VALUE)
    bitPerfectEofReached = false
    bitPerfectPositionSec = targetSec
    bitPerfectPlayer?.seekTo((targetSec * 1000.0).toLong())
    propDouble.emit("time-pos", targetSec)
    if (duration > 0.0) propDouble.emit("time-remaining", (duration - targetSec).coerceAtLeast(0.0))
    propBoolean.emit("eof-reached", false)
    return targetSec
  }

  private fun notifyBitPerfectSeekObservers(targetSec: Double) {
    val snapshot = observerSnapshot()
    snapshot.forEach { observer ->
      runCatching {
        observer.eventProperty("eof-reached", false)
        observer.eventProperty("time-pos", targetSec)
      }
    }
  }

  private fun notifyBitPerfectPauseObservers(paused: Boolean, positionSec: Double) {
    val snapshot = observerSnapshot()
    snapshot.forEach { observer ->
      runCatching {
        observer.eventProperty("time-pos", positionSec)
        observer.eventProperty("pause", paused)
      }
    }
  }

  @Volatile private var initialized = false
  @Volatile private var nativeCoreReady = false

  private var pendingEofSeekGeneration: Long? = null
  private var applicationContext: Context? = null
  private var desiredVideoOutput = "gpu"
  private var activeCoreConfigurationKey: String? = null
  private var activeUserScriptsKey: String? = null
  private var attachedSurfaceOwner: Any? = null
  private var attachedSurfaceWidth = 0
  private var attachedSurfaceHeight = 0
  private var surfaceAttachmentToken = 0L
  private var rendererOutputReady = false
  private val surfaceCallbackHandler = Handler(Looper.getMainLooper())
  private var activeNetworkStream: NetworkStreamRegistration? = null
  private val auxiliaryNetworkStreams = linkedMapOf<String, NetworkStreamRegistration>()
  private var suspendedVideoTrack: SuspendedVideoTrack? = null
  private var audioModeSuspendedVideoTrack: Int? = null
  private var deferredVideoSelectionGeneration: Long? = null
  private var pendingAudioToVideoKeyframeSyncGeneration: Long? = null
  private var pendingStopClearQueue = false
  private var supersededStopGeneration = 0L
  private var desiredPaused = true
  private var loadedGeneration = 0L
  private var loadedPlaybackItem: PlaybackItem? = null
  private var loadedAudiobookDurationMs = 0L
  private var loadedAudiobookEnded = false
  private var speedBeforeAudiobook: Float? = null
  private var defaultUserAgent: String? = null
  private var pendingPositionRestoreGeneration = 0L
  private var pendingPositionRestoreOverride: Pair<Long, PlaybackPositionRestoreOverride>? = null
  private var initialPositionGeneration = 0L
  private var playbackTransitionAudioGuardToken = 0L
  private var playbackTransitionAudioGuardPreviousMute: Boolean? = null
  private var playbackTransitionAudioGuardCanRestore = false
  private val activeAmbientShaderPaths = linkedSetOf<String>()
  private var desiredAmbientScaleX = 1.0
  private var desiredAmbientScaleY = 1.0
  // Logical video transforms remain available to gestures while Ambient owns the OUTPUT canvas.
  private var ambientVideoTransform: MutableMap<String, Double>? = null
  @Volatile var isAmbientShaderActive: Boolean = false
    private set
  @Volatile var isPipMode: Boolean = false
  @Volatile var sleepTimerEndOfTrack: Boolean = false
  private val ambientTransformProperties = setOf("video-zoom", "video-pan-x", "video-pan-y")
  private var streamingOptionsApplied = false
  private var appliedStreamLavfLoopback: Boolean? = null
  private var appliedUserAgent: String? = null
  private var defaultHttpHeaderFields: String? = null
  private var appliedHttpHeaderFields: String? = null
  private var defaultRequestHeaders: Map<String, String> = emptyMap()

  val isInitialized: Boolean
    get() = initialized

  fun invalidateCoreConfiguration() {
    stateLock.withLock { activeCoreConfigurationKey = null }
  }


/**
 * Whether a core built for [currentKey] must be recreated for a changed user-script selection.
 *
 * [AdvancedPreferences.USER_SCRIPTS_DISABLED] can never mismatch: [initialize] stores that exact
 * key for a core created with scripts off, so this answers `false` without taking [stateLock].
 * The open path calls this on the main thread before the core exists, where acquiring the lock
 * would contend with the MPV event thread for a decision that is already known.
 */
internal fun userScriptsNeedReload(currentKey: String): Boolean {
  if (currentKey == AdvancedPreferences.USER_SCRIPTS_DISABLED) return false
  return stateLock.withLock { initialized && activeUserScriptsKey != currentKey }
}

  fun reloadMpvConfig(configPath: String): Boolean =
    nativeLifecycleLock.read {
      stateLock.withLock {
        activeCoreConfigurationKey = null
        if (!initialized) return@read false
      }
      runCatching {
        // A live core may still carry the previous item's credentials. Clear the header/referrer
        // options before reloading, so removed config values and per-item credentials cannot linger.
        MPVLib.setPropertyString("user-agent", stateLock.withLock { defaultUserAgent.orEmpty() })
        MPVLib.setPropertyString("http-header-fields", "")
        MPVLib.setPropertyString("referrer", "")
        MPVLib.command("load-config-file", configPath)
        stateLock.withLock { captureHttpDefaultsLocked() }
        true
      }.onFailure { error ->
        Log.e(TAG, "Failed to reload mpv.conf", error)
      }.getOrDefault(false)
    }

  /** Config defaults first, explicit per-media headers next, generated fallbacks last. */
  internal fun resolveHttpHeaders(
    playableUri: String,
    vararg sources: Map<String, String>,
  ): Map<String, String> =
    stateLock.withLock {
      val headers =
        PlaybackHttpHeaders.withDefault(
          PlaybackHttpHeaders.merge(defaultRequestHeaders, *sources),
          "User-Agent",
          defaultUserAgent,
        )
      if (playableUri.startsWith("http://", ignoreCase = true) || playableUri.startsWith("https://", ignoreCase = true)) {
        PlaybackHttpHeaders.withDefault(headers, "Referer", HttpUtils.extractRefererDomain(Uri.parse(playableUri)))
      } else {
        headers
      }
    }

  private fun captureHttpDefaultsLocked() {
    defaultUserAgent = MPVLib.getPropertyString("user-agent")
    appliedUserAgent = defaultUserAgent
    defaultHttpHeaderFields = MPVLib.getPropertyString("http-header-fields").orEmpty()
    appliedHttpHeaderFields = defaultHttpHeaderFields
    // Read the native list rather than splitting its string representation: header values may
    // contain commas, and mpv has already handled config quoting, includes and list operations.
    val headers =
      PlaybackHttpHeaders.fromHeaderFields(
        MPVLib.getPropertyNode("http-header-fields")?.toObject<List<String>>(Json).orEmpty(),
      )
    defaultRequestHeaders = PlaybackHttpHeaders.withDefault(headers, "Referer", MPVLib.getPropertyString("referrer"))
  }

  val propInt = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_INT64, ::getPropertyInt)
  val propLong = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_INT64, ::getPropertyLong)
  val propBoolean = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_FLAG, ::getPropertyBoolean)
  val propDouble = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_DOUBLE, ::getPropertyDouble)
  val propFloat = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_DOUBLE, ::getPropertyFloat)
  val propString = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_STRING, ::getPropertyString)
  val propNode = PlaybackProperty(MPVLib.MpvFormat.MPV_FORMAT_NODE, ::getPropertyNode)

  /** Returns true when this call created the core, false when it was already alive. */
  fun initialize(
    context: Context,
    configDir: String,
    cacheDir: String,
    coreConfigurationKey: String,
    initOptions: () -> Unit,
    postInitOptions: () -> Unit,
    observeProperties: () -> Unit,
    userScriptsKey: String? = null,
  ): Result<Boolean> =
    runCatching {
      nativeLifecycleLock.write {
        stateLock.withLock {
          if (initialized && activeCoreConfigurationKey == coreConfigurationKey) {
            return@withLock false
          }
        if (initialized) {
          Log.i(TAG, "Playback core configuration changed; recreating the libmpv core")
          destroyLocked()
        }

        applicationContext = context.applicationContext
        app.video.player.audio.BitPerfectFlightRecorder.init(applicationContext)
        appliedSpatialFilter = null
        appliedBalanceFilter = null
        appliedAutoEqFilter = null
        nativeCoreReady = false
        observedProperties.clear()
        suspendedVideoTrack = null
        rendererOutputReady = false
        deferredVideoSelectionGeneration = null
        pendingStopClearQueue = false
        supersededStopGeneration = 0L
        desiredPaused = true
        loadedGeneration = 0L
        defaultUserAgent = null
        defaultRequestHeaders = emptyMap()
        appliedUserAgent = null
        defaultHttpHeaderFields = null
        appliedHttpHeaderFields = null
        pendingPositionRestoreGeneration = 0L
        pendingPositionRestoreOverride = null
        initialPositionGeneration = 0L
        clearPlaybackTransitionAudioGuardLocked(restoreMute = false)
        resetAmbientShaderTrackingLocked()
        updateState { it.copy(phase = PlaybackPhase.INITIALIZING, error = null) }
        try {
          MPVLib.create(context.applicationContext)
          MPVLib.setOptionString("config", "yes")
          MPVLib.setOptionString("config-dir", configDir)
          MPVLib.setOptionString("gpu-shader-cache-dir", cacheDir)
          MPVLib.setOptionString("icc-cache-dir", cacheDir)
          // Keep app defaults before initialization. libmpv then parses the native mpv.conf once
          // during init, preserving its profiles, includes and quoting without runtime replay.
          initOptions()
          MPVLib.init()
          // Runtime properties do not exist between MPVLib.create() and MPVLib.init(). Keep option
          // writes available in that window, but permit property reads only from this point on.
          nativeCoreReady = true
          // Preserve the effective default after mpv.conf has been parsed. Per-media request
          // headers may temporarily override it, but must not leak into the next item.
          captureHttpDefaultsLocked()
          postInitOptions()
          MPVLib.getPropertyString("vo")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?.let { desiredVideoOutput = it }
          MPVLib.setPropertyString("vo", "null")
          MPVLib.setPropertyString("force-window", "no")
          MPVLib.setPropertyString("idle", "yes")
          NativeEventObserver().also { observer ->
            nativeObserver = observer
            MPVLib.addObserver(observer)
          }
          reobserveTrackedProperties()
          observeProperties()
          initialized = true
          observeProperty("audio-params", MPVLib.MpvFormat.MPV_FORMAT_NODE)
          observeProperty("audio-out-params", MPVLib.MpvFormat.MPV_FORMAT_NODE)
          startSpatialAudioObserverLocked()
          activeCoreConfigurationKey = coreConfigurationKey
          activeUserScriptsKey = userScriptsKey
          updateState { it.copy(phase = PlaybackPhase.IDLE, paused = true, error = null) }
          true
        } catch (error: Throwable) {
          runCatching { unregisterNativeObserver() }
          runCatching { MPVLib.destroy() }
          initialized = false
          nativeCoreReady = false
          activeCoreConfigurationKey = null
          activeUserScriptsKey = null
          suspendedVideoTrack = null
          deferredVideoSelectionGeneration = null
          pendingStopClearQueue = false
          supersededStopGeneration = 0L
          desiredPaused = true
          loadedGeneration = 0L
          defaultUserAgent = null
          defaultRequestHeaders = emptyMap()
          appliedUserAgent = null
          pendingPositionRestoreGeneration = 0L
          pendingPositionRestoreOverride = null
          initialPositionGeneration = 0L
          clearPlaybackTransitionAudioGuardLocked(restoreMute = false)
          resetAmbientShaderTrackingLocked()
          updateState {
            it.copy(
              phase = PlaybackPhase.ERROR,
              error = error.message ?: error.javaClass.simpleName,
            )
          }
          throw error
        }
      }
      }
    }

  fun bindSurface(
    surface: Surface,
    width: Int? = null,
    height: Int? = null,
    owner: Any,
    ownerIsActive: () -> Boolean = { true },
    onRendererReady: (() -> Unit)? = null,
    onRendererFailed: (() -> Unit)? = null,
  ): Boolean =
    withCore(default = false) {
      if (!ownerIsActive() || !surface.isValid) {
        Log.w(TAG, "Skipping stale/invalid Android Surface attachment: valid=${surface.isValid}")
        return@withCore false
      }

      val targetWidth = width?.takeIf { it > 0 } ?: return@withCore false
      val targetHeight = height?.takeIf { it > 0 } ?: return@withCore false
      // Both vo and wid changes seek the whole file when a video track is selected. Finish
      // deselecting video before either changes, including direct fullscreen/mini-player handoffs.
      // AudioTrack and its clock stay running while the video decoder/output are replaced.
      detachRendererSurfaceLocked()
      val token = ++surfaceAttachmentToken
      MPVLib.attachSurface(surface)
      MPVLib.setPropertyString("android-surface-size", "${targetWidth}x$targetHeight")
      attachedSurfaceWidth = targetWidth
      attachedSurfaceHeight = targetHeight
      attachedSurfaceOwner = owner
      updateState { it.copy(surfaceAttached = true) }

      // The initial JNI attachSurface() queues wid through mpv_set_option. The
      // playback thread can run before mpv has consumed that option, producing
      // "Missing surface pointer", dropping the video track and a permanent black screen.
      // Never request gpu-next or select a video decoder until wid is observable.
      nativeEvents.launch {
        var activated = false
        try {
          // Waking a suspended process/driver can take longer than a second. Readiness has one
          // owner here; a separate View timer must not give up before this job finishes.
          repeat(300) { attempt ->
            // A ready native window should take the direct attach/load path. Yield only after
            // an unsuccessful check; retain bounded retries for slow drivers and handoffs.
            if (attempt > 0) delay(16)
            val ready = nativeLifecycleLock.read {
              stateLock.withLock {
                if (token != surfaceAttachmentToken || attachedSurfaceOwner !== owner ||
                  !_state.value.surfaceAttached || !surface.isValid ||
                  !initialized
                ) return@withLock null
                if (_state.value.phase == PlaybackPhase.STOPPING) return@withLock false
                // The JNI Int accessor truncates int64 values. wid is a native reference,
                // so its low 32 bits must never decide whether the Surface is attached.
                val windowId = MPVLib.getPropertyString("wid")?.toLongOrNull() ?: 0L
                if (windowId == 0L || windowId == -1L) return@withLock false

                val activated = runCatching {
                  MPVLib.setPropertyString("vo", desiredVideoOutput)
                  MPVLib.setPropertyString("force-window", "yes")
                  // Read back the actual output, not just the requested option. Video selection
                  // must be the final step, after JNI's window and the new output are usable.
                  if (MPVLib.getPropertyString("current-vo") != desiredVideoOutput) return@withLock false
                  rendererOutputReady = true
                  restoreSuspendedVideoTrackLocked()
                  applyDeferredVideoSelectionLocked()
                  Log.d(TAG, "Android renderer ready: generation=${_state.value.generation}, wid=$windowId")
                }.onFailure {
                  rendererOutputReady = false
                  Log.e(TAG, "Could not activate video output after Surface attachment", it)
                }
                activated.isSuccess
              }
            }
            if (ready == null) return@launch
            if (ready) {
              activated = true
              onRendererReady?.let { callback ->
                surfaceCallbackHandler.post {
                  val stillCurrent = stateLock.withLock {
                    token == surfaceAttachmentToken && attachedSurfaceOwner === owner && rendererOutputReady
                  }
                  if (stillCurrent) callback()
                }
              }
              return@launch
            }
          }
        } finally {
          if (!activated) {
            val detached = nativeLifecycleLock.read {
              stateLock.withLock {
                if (token != surfaceAttachmentToken || attachedSurfaceOwner !== owner || !initialized) {
                  false
                } else {
                  // A failed bind must be retryable. Leaving surfaceAttached=true strands every
                  // later ensureSurfaceAttached() call behind an attachment that never became ready.
                  detachRendererSurfaceLocked()
                  true
                }
              }
            }
            if (detached) {
              Log.e(TAG, "Native Android renderer did not become ready; released failed attachment")
              onRendererFailed?.let { callback -> surfaceCallbackHandler.post { callback() } }
            }
          }
        }
      }
      Log.d(TAG, "Android Surface attached; waiting for native window: generation=${_state.value.generation}, " +
        "phase=${_state.value.phase}, size=${attachedSurfaceWidth}x$attachedSurfaceHeight")
      true
    }

  fun resizeSurface(
    width: Int,
    height: Int,
    owner: Any,
  ): Boolean =
    withCore(default = false) {
      if (width <= 0 || height <= 0 || attachedSurfaceOwner !== owner || !_state.value.surfaceAttached) {
        return@withCore false
      }
      if (width == attachedSurfaceWidth && height == attachedSurfaceHeight) return@withCore true
      MPVLib.setPropertyString("android-surface-size", "${width}x$height")
      attachedSurfaceWidth = width
      attachedSurfaceHeight = height
      if (_state.value.paused) {
        val token = surfaceAttachmentToken
        // EGL can finish a resize after the first paused redraw has already been submitted.
        // Redraw once after the window settles so its old-sized buffer is not left scaled/cropped.
        // This also covers the mini player; a detached/replaced window cancels the work by token.
        surfaceCallbackHandler.postDelayed({
          val shouldRedraw = stateLock.withLock {
            nativeCoreReady && rendererOutputReady && surfaceAttachmentToken == token &&
              attachedSurfaceOwner === owner && attachedSurfaceWidth == width &&
              attachedSurfaceHeight == height && _state.value.paused
          }
          if (shouldRedraw) redrawVideoFrame()
        }, 150L)
      }
      true
    }

  fun isSurfaceAttachedTo(owner: Any): Boolean =
    stateLock.withLock { _state.value.surfaceAttached && attachedSurfaceOwner === owner }

  fun isRendererReadyFor(owner: Any): Boolean =
    stateLock.withLock { rendererOutputReady && _state.value.surfaceAttached && attachedSurfaceOwner === owner }

  fun unbindSurface(owner: Any): Boolean =
    withCore(default = false) {
      if (attachedSurfaceOwner !== owner || !_state.value.surfaceAttached) return@withCore false
      detachRendererSurfaceLocked()
      true
    }

  /**
   * Stops video before changing vo/wid. These operations must stay under the same native lock;
   * restoring vid before the replacement output is ready would reintroduce a whole-file seek.
   */
  private fun detachRendererSurfaceLocked() {
    ++surfaceAttachmentToken
    suspendVideoTrackLocked()
    rendererOutputReady = false
    MPVLib.setPropertyString("vo", "null")
    MPVLib.setPropertyString("force-window", "no")
    MPVLib.detachSurface()
    attachedSurfaceOwner = null
    attachedSurfaceWidth = 0
    attachedSurfaceHeight = 0
    updateState { it.copy(surfaceAttached = false) }
  }

  /** A retained VO can redraw its current frame without seeking or touching audio buffers. */
  fun redrawVideoFrame() {
    withReadyNativeRead(Unit) {
      val ready = stateLock.withLock { nativeCoreReady && rendererOutputReady }
      if (ready) MPVLib.command("osd-overlay", "2147483647", "ass-events", "")
    }
  }

  fun setVideoOutput(videoOutput: String) {
    desiredVideoOutput = videoOutput
    withCore(Unit, allowInitializing = true) {
      // Track selection does not require an Android Surface, but a GPU video output does.
      // bindSurface() performs the real null -> configured output transition later.
      setNativeOptionLocked("vo", if (rendererOutputReady) videoOutput else "null")
    }
  }

  /** The configured video output, even while background playback has swapped mpv to `null`. */
  val videoOutput: String
    get() = desiredVideoOutput

  fun markBackground() {
    updateState { current ->
      if (current.phase == PlaybackPhase.READY) current.copy(phase = PlaybackPhase.BACKGROUND) else current
    }
  }

  fun markForeground() {
    withCore(Unit) {
      updateState { current ->
        if (current.phase == PlaybackPhase.BACKGROUND) current.copy(phase = PlaybackPhase.READY) else current
      }
      restoreSuspendedVideoTrackLocked()
      applyDeferredVideoSelectionLocked()
    }
  }

  /** Stop playback while keeping the app-scoped core ready for a later screen attachment. */
  fun isStoppingWithPreservedQueue(): Boolean =
    stateLock.withLock { _state.value.phase == PlaybackPhase.STOPPING && !pendingStopClearQueue }

  fun stop(clearQueue: Boolean = true) {
    withNativeRead(Unit) {
      loadStopLock.withLock {
        val sendNativeStop =
          stateLock.withLock {
            if (!nativeCoreReady) return@withLock false
            AudiobookPlayback.capture()
            loadedPlaybackItem = null
            AudiobookPlayback.clearTimer()
            val previousPhase = _state.value.phase
            if (previousPhase == PlaybackPhase.STOPPING) {
              pendingStopClearQueue = pendingStopClearQueue || clearQueue
              return@withLock false
            }

            val nextGeneration = _state.value.generation + 1L
            supersededStopGeneration = 0L
            sleepTimerEndOfTrack = false
            isPipMode = false
            suspendedVideoTrack = null
            audioModeSuspendedVideoTrack = null
            deferredVideoSelectionGeneration = null
            pendingAudioToVideoKeyframeSyncGeneration = null
            desiredPaused = true
            loadedGeneration = 0L
            pendingPositionRestoreGeneration = 0L
            pendingPositionRestoreOverride = null
            initialPositionGeneration = 0L

            // Ambient shaders contain dimensions and scale baked for one video. Never leave them attached
            // to the process-wide core after playback ends, even if the Activity/ViewModel that created
            // them has already gone away.
            clearAmbientShadersLocked(resetDesired = true)

            // Stop/quit must silence the native audio output before its decoder/output queues are torn
            // down, so no buffered tail escapes after the Activity had already disappeared.
            val wasBitPerfect = bitPerfectActive
            stopBitPerfectLocked()
            beginPlaybackTransitionAudioGuardLocked(canRestore = false)
            runCatching { MPVLib.setPropertyBoolean("pause", true) }
            pendingStopClearQueue = clearQueue
            updateState {
              it.copy(
                phase = PlaybackPhase.STOPPING,
                generation = nextGeneration,
                activeGeneration = nextGeneration,
                paused = true,
                error = null,
              )
            }
            propBoolean.emit("pause", true)
            clearTimelinePropertiesLocked()
            PlaybackPerformanceTrace.mark("MPV_STOP_SENT", "generation=$nextGeneration")

            if (wasBitPerfect || previousPhase !in setOf(PlaybackPhase.LOADING, PlaybackPhase.READY, PlaybackPhase.BACKGROUND)) {
              finalizeStopLocked()
              false
            } else {
              true
            }
          }
        if (sendNativeStop) {
          runCatching { MPVLib.command("stop") }
            .onFailure { error ->
              Log.e(TAG, "Failed to stop libmpv playback", error)
              stateLock.withLock { finalizeStopLocked() }
            }
        }
      }
    }
  }

  /**
   * Resolves the stop/load race for an incoming media request.
   *
   * A genuine session stop still enters [PlaybackPhase.STOPPING] and waits for libmpv to finish.
   * When a newer direct/local request arrives before that END_FILE, however, there is no app-owned
   * proxy lifetime that requires the Activity to wait for the event round-trip. In that case the
   * new generation may supersede the stop and enqueue `loadfile replace` immediately. App-owned
   * network/HLS/sidecar registrations deliberately retain the conservative wait until their
   * lifetime can be transferred with equivalent guarantees.
   */
  suspend fun awaitStopCompletion(timeoutMillis: Long = 3_000L): Boolean {
    if (_state.value.phase != PlaybackPhase.STOPPING) return true
    if (trySupersedeStopForReplacement()) return true

    val startedAt = android.os.SystemClock.elapsedRealtime()
    PlaybackPerformanceTrace.mark("WAIT_FOR_STOP_START")
    val completed =
      withTimeoutOrNull(timeoutMillis) {
        state.first { it.phase != PlaybackPhase.STOPPING }
      } != null
    PlaybackPerformanceTrace.mark(
      "WAIT_FOR_STOP_END",
      "durationMs=${android.os.SystemClock.elapsedRealtime() - startedAt},completed=$completed",
    )
    return completed
  }

  private fun trySupersedeStopForReplacement(): Boolean =
    stateLock.withLock {
      val current = _state.value
      if (current.phase != PlaybackPhase.STOPPING) return@withLock true
      if (!initialized || activeNetworkStream != null || auxiliaryNetworkStreams.isNotEmpty()) {
        return@withLock false
      }

      pendingStopClearQueue = false
      supersededStopGeneration = current.generation
      updateState {
        it.copy(
          phase = PlaybackPhase.IDLE,
          activeGeneration = 0L,
          paused = true,
          error = null,
        )
      }
      PlaybackPerformanceTrace.mark("WAIT_FOR_STOP_SUPERSEDED", "generation=${current.generation}")
      true
    }

  private fun finalizeStopLocked() {
    if (pendingStopClearQueue) _queue.value = PlaybackQueueState()
    pendingStopClearQueue = false
    supersededStopGeneration = 0L
    releaseActiveNetworkStreamLocked()
    releaseAuxiliaryNetworkStreamsLocked()
    updateState {
      it.copy(
        phase = PlaybackPhase.IDLE,
        activeGeneration = 0L,
        paused = true,
        currentItem = _queue.value.currentItem,
        error = null,
      )
    }
    propBoolean.emit("pause", true)
    clearTimelinePropertiesLocked()
  }

  /**
    * Destroys a core that must not be reused, including process shutdown and an unrecoverable
    * initialization reset. Normal Activity launches reuse the process-wide core.
   */
  fun destroy() {
    nativeLifecycleLock.write {
      stateLock.withLock {
        if (!initialized) return
        destroyLocked()
      }
    }
  }

  /**
   * Silence the audio output immediately without pausing/stopping playback or altering the
   * playback position.
   *
   * The deferred [onDestroy]/[cleanupMPV] teardown ([stop]) already mutes via the playback
   * transition audio guard, but it only runs after the Android Activity is actually destroyed —
   * leaving a window where the native audio buffer keeps playing after the user closes the player.
   * Calling this the instant the user initiates a close mutes the output synchronously so no
   * buffered tail escapes. It does not change `time-pos`, so the resume position captured in
   * `onDestroy` stays accurate. The guard armed here is never restored on this teardown path
   * ([stop] does not schedule a restore, and SHUTDOWN clears it with `restoreMute = false`),
   * so the output remains muted through destruction.
   */
  fun muteForTeardown() {
    PlaybackPerformanceTrace.mark("CLOSE_AUDIO_SILENCE")
    withCore(Unit) { beginPlaybackTransitionAudioGuardLocked(canRestore = false) }
  }

  private fun destroyLocked() {
    sleepTimerEndOfTrack = false
    isPipMode = false
    AudiobookPlayback.capture()
    loadedPlaybackItem = null
    speedBeforeAudiobook = null
    AudiobookPlayback.clearTimer()
    updateState { it.copy(phase = PlaybackPhase.STOPPING) }
    desiredPaused = true
    loadedGeneration = 0L
    defaultUserAgent = null
    defaultRequestHeaders = emptyMap()
    appliedUserAgent = null
    pendingPositionRestoreGeneration = 0L
    pendingPositionRestoreOverride = null
    initialPositionGeneration = 0L
    suspendedVideoTrack = null
    deferredVideoSelectionGeneration = null
    pendingStopClearQueue = false
    supersededStopGeneration = 0L
    clearPlaybackTransitionAudioGuardLocked(restoreMute = false)
    runCatching { MPVLib.setPropertyBoolean("mute", true) }
    runCatching { MPVLib.setPropertyBoolean("pause", true) }
    runCatching { MPVLib.setPropertyString("vo", "null") }
    runCatching { MPVLib.detachSurface() }
    rendererOutputReady = false
    attachedSurfaceOwner = null
    attachedSurfaceWidth = 0
    attachedSurfaceHeight = 0
    runCatching { unregisterNativeObserver() }
    runCatching { MPVLib.destroy() }
      .onFailure { error -> Log.e(TAG, "Failed to destroy libmpv", error) }
    releaseActiveNetworkStreamLocked()
    releaseAuxiliaryNetworkStreamsLocked()
    observers.clear()
    observedProperties.clear()
    resetAmbientShaderTrackingLocked()
    _videoZoom.value = 0f
    _videoPanX.value = 0f
    _videoPanY.value = 0f
    initialized = false
    nativeCoreReady = false
    streamingOptionsApplied = false
    appliedStreamLavfLoopback = null
    activeCoreConfigurationKey = null
    activeUserScriptsKey = null
    clearTimelinePropertiesLocked()
    updateState { PlaybackSessionState(phase = PlaybackPhase.UNINITIALIZED) }
  }

  fun replaceQueue(
    items: List<PlaybackItem>,
    currentIndex: Int,
    isExplicitQueue: Boolean = false,
    isM3u: Boolean = false,
  ) {
    stateLock.withLock {
      if (items.isNotEmpty() && _state.value.phase == PlaybackPhase.STOPPING) {
        // A newly accepted launch supersedes the old Activity's pending clear-queue request.
        pendingStopClearQueue = false
      }
      _queue.value = PlaybackQueueReducer.replace(_queue.value, items, currentIndex, isExplicitQueue, isM3u)
      if (_queue.value.currentItem?.audiobook != null) {
        _queue.value = PlaybackQueueReducer.setRepeatMode(PlaybackQueueReducer.setShuffleEnabled(_queue.value, false), RepeatMode.OFF)
      }
      updateState { it.copy(currentItem = _queue.value.currentItem) }
    }
  }

  /**
   * Switches the active playback item between Video mode and Audio-only mode while preserving the
   * item in the queue, suspending or restoring the native video track as needed.
   */
  fun setPreferAudioMode(preferAudio: Boolean): PlaybackItem? =
    stateLock.withLock {
      val current = _state.value
      val currentItem = current.currentItem ?: _queue.value.currentItem ?: return@withLock null
      val updatedItem =
        if (currentItem.preferAudioMode == preferAudio) {
          currentItem
        } else {
          currentItem.copy(preferAudioMode = preferAudio)
        }
      updateCurrentItemLocked(updatedItem)

      if (initialized && loadedGeneration == current.generation) {
        if (preferAudio) {
          val selectedVid = MPVLib.getPropertyString("vid")?.toIntOrNull()
          if (selectedVid != null && selectedVid > 0) {
            audioModeSuspendedVideoTrack = selectedVid
          }
          suspendedVideoTrack = null
          deferredVideoSelectionGeneration = null
          pendingAudioToVideoKeyframeSyncGeneration = null
          MPVLib.setPropertyString("vid", "no")
        } else {
          pendingAudioToVideoKeyframeSyncGeneration = current.generation
          if (rendererOutputReady && current.surfaceAttached &&
            current.phase in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
          ) {
            restoreVideoTrackFromAudioModeLocked(current.generation)
            deferredVideoSelectionGeneration = null
          } else {
            deferredVideoSelectionGeneration = current.generation
          }
        }
      }
      updatedItem
    }

  /** Updates the current session and queue item in place without resetting playback state. */
  fun updateCurrentPlaybackItem(transform: (PlaybackItem) -> PlaybackItem): PlaybackItem? =
    stateLock.withLock {
      val currentItem = _state.value.currentItem ?: _queue.value.currentItem ?: return@withLock null
      val updated = transform(currentItem)
      updateCurrentItemLocked(updated)
      updated
    }

  /**
   * Propagates Audio-only vs Video mode preference across every item in the active queue so
   * advancing to the next song in a playlist preserves the user's chosen playback mode.
   */
  fun setQueueAudioModePreference(preferAudio: Boolean) {
    stateLock.withLock {
      val queueState = _queue.value
      if (queueState.items.isEmpty()) return@withLock
      val updatedItems =
        queueState.items.map { item ->
          if (item.audiobook != null) {
            item
          } else if (item.stableId.startsWith("youtube:") && item.playableUri == item.originalUri) {
            item.copy(
              preferAudioMode = preferAudio,
              mimeType = if (preferAudio) "audio/*" else "video/*",
            )
          } else if (item.preferAudioMode != preferAudio) {
            item.copy(preferAudioMode = preferAudio)
          } else {
            item
          }
        }
      _queue.value = queueState.copy(items = updatedItems)
      val currentIndex = queueState.currentIndex
      val updatedCurrent = updatedItems.getOrNull(currentIndex)
      if (updatedCurrent != null) {
        if (loadedPlaybackItem?.queueEntryId == updatedCurrent.queueEntryId ||
          loadedPlaybackItem?.stableId == updatedCurrent.stableId
        ) {
          loadedPlaybackItem = updatedCurrent
        }
        updateState { state -> state.copy(currentItem = updatedCurrent) }
      }
    }
  }

  /** Updates a single queue item while guarding against index shifts after insertions or removals. */
  fun updateQueueItemAt(
    index: Int,
    updatedItem: PlaybackItem,
  ) {
    stateLock.withLock {
      val queueState = _queue.value
      val byEntry = queueState.items.indexOfFirst { it.queueEntryId == updatedItem.queueEntryId }
      val targetIndex =
        when {
          byEntry >= 0 -> byEntry
          index in queueState.items.indices && queueState.items[index].stableId == updatedItem.stableId -> index
          else -> return@withLock
        }
      val updatedItems = queueState.items.toMutableList().apply { set(targetIndex, updatedItem) }
      _queue.value = queueState.copy(items = updatedItems)
      if (targetIndex == queueState.currentIndex) {
        if (loadedPlaybackItem?.queueEntryId == updatedItem.queueEntryId ||
          loadedPlaybackItem?.stableId == updatedItem.stableId
        ) {
          loadedPlaybackItem = updatedItem
        }
        updateState { state -> state.copy(currentItem = updatedItem) }
      }
    }
  }

  private fun updateCurrentItemLocked(updatedItem: PlaybackItem) {
    val queueState = _queue.value
    val index = queueState.currentIndex
    if (index in queueState.items.indices) {
      val updatedItems = queueState.items.toMutableList().apply { set(index, updatedItem) }
      _queue.value = queueState.copy(items = updatedItems)
    }
    if (loadedPlaybackItem?.queueEntryId == updatedItem.queueEntryId ||
      loadedPlaybackItem?.stableId == updatedItem.stableId
    ) {
      loadedPlaybackItem = updatedItem
    }
    updateState { state -> state.copy(currentItem = updatedItem) }
  }

  fun clearQueue() {
    replaceQueue(emptyList(), -1)
  }

  fun moveQueueItem(
    from: Int,
    to: Int,
  ): Boolean =
    stateLock.withLock {
      if (_queue.value.items.any { it.audiobook != null }) return@withLock false
      val next = PlaybackQueueReducer.move(_queue.value, from, to) ?: return@withLock false
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      true
    }

  fun insertQueueItemsNext(items: List<PlaybackItem>): Boolean =
    stateLock.withLock {
      if (_queue.value.items.any { it.audiobook != null } || items.any { it.audiobook != null }) return@withLock false
      val next = PlaybackQueueReducer.insertNext(_queue.value, items) ?: return@withLock false
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      true
    }

  fun appendQueueItems(items: List<PlaybackItem>): Boolean =
    stateLock.withLock {
      if (_queue.value.items.any { it.audiobook != null } || items.any { it.audiobook != null }) return@withLock false
      val next = PlaybackQueueReducer.append(_queue.value, items) ?: return@withLock false
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      true
    }

  fun removeUpcomingQueueItemsWhere(predicate: (PlaybackItem) -> Boolean): Boolean =
    stateLock.withLock {
      val next =
        PlaybackQueueReducer.removeWhere(
          previous = _queue.value,
          preserveCurrent = true,
          predicate = predicate,
        ) ?: return@withLock false
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      true
    }

  fun removeQueueItemByEntryId(queueEntryId: Long): Boolean =
    stateLock.withLock {
      val next =
        PlaybackQueueReducer.removeWhere(
          previous = _queue.value,
          preserveCurrent = false,
          predicate = { it.queueEntryId == queueEntryId },
        ) ?: return@withLock false
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      true
    }

  fun selectQueueItem(index: Int): PlaybackItem? =
    stateLock.withLock {
      val next = PlaybackQueueReducer.select(_queue.value, index) ?: return@withLock null
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      next.currentItem
    }

  fun setRepeatMode(repeatMode: RepeatMode) {
    stateLock.withLock {
      _queue.value = PlaybackQueueReducer.setRepeatMode(_queue.value, if (_queue.value.currentItem?.audiobook != null) RepeatMode.OFF else repeatMode)
    }
  }

  fun setShuffleEnabled(enabled: Boolean) {
    stateLock.withLock {
      _queue.value = PlaybackQueueReducer.setShuffleEnabled(_queue.value, enabled && _queue.value.currentItem?.audiobook == null)
    }
  }

  // These are UI/MediaSession read-only queries. StateFlow publishes an immutable, coherent
  // snapshot of the queue; the reducer only examines that snapshot. Taking nativeLock here
  // can ANR the main thread during a slow network/disc open (see #928).
  // Mutations and queue selection remain serialized under nativeLock.
  fun hasNext(): Boolean = PlaybackQueueReducer.hasNext(_queue.value)

  fun hasPrevious(): Boolean = PlaybackQueueReducer.hasPrevious(_queue.value)

  fun selectNext(): PlaybackItem? =
    stateLock.withLock {
      val next = PlaybackQueueReducer.next(_queue.value) ?: return@withLock null
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      next.currentItem
    }

  fun selectPrevious(): PlaybackItem? =
    stateLock.withLock {
      val next = PlaybackQueueReducer.previous(_queue.value) ?: return@withLock null
      _queue.value = next
      updateState { it.copy(currentItem = next.currentItem) }
      next.currentItem
    }

  internal fun seekAudiobookTrack(bookId: Long, trackId: Long, positionMs: Long, expectedGeneration: Long, resumePlayback: Boolean = false): Boolean =
    stateLock.withLock {
      val current = _state.value
      if (current.generation != expectedGeneration || current.currentItem?.audiobook?.bookId != bookId ||
        current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
      ) return@withLock false
      val index = _queue.value.items.indexOfFirst { it.audiobook == AudiobookPlaybackInfo(bookId, trackId) }
      if (index < 0) return@withLock false
      val paused = !resumePlayback && (MPVLib.getPropertyBoolean("pause") ?: current.paused)
      val item = selectQueueItem(index) ?: return@withLock false
      if (load(item, initialPositionSeconds = positionMs.coerceAtLeast(0) / 1000.0) < 0) return@withLock false
      setPropertyBoolean("pause", paused)
      true
    }

  fun playQueueItem(index: Int): PlaybackItem? =
    nativeLifecycleLock.read {
      loadStopLock.withLock {
        val item = selectQueueItem(index) ?: return@withLock null
        load(item)
        item
      }
    }

  fun playNext(): PlaybackItem? =
    nativeLifecycleLock.read {
      loadStopLock.withLock {
        val item = selectNext() ?: return@withLock null
        load(item)
        item
      }
    }

  fun playPrevious(): PlaybackItem? =
    nativeLifecycleLock.read {
      loadStopLock.withLock {
        val item = selectPrevious() ?: return@withLock null
        load(item)
        item
      }
    }

  fun load(
    item: PlaybackItem,
    restoreSavedPosition: Boolean = false,
    positionRestoreOverride: PlaybackPositionRestoreOverride? = null,
    initialPositionSeconds: Double? = null,
    flattenEditions: Boolean = false,
    commit: ((() -> Long) -> Long)? = null,
  ): Long {
    val preparationStartedAt = android.os.SystemClock.elapsedRealtime()
    PlaybackPerformanceTrace.mark("MEDIA_PREPARATION_START")
    val resolved =
      try {
        resolvePlayableUri(item)
      } finally {
        PlaybackPerformanceTrace.mark(
          "MEDIA_PREPARATION_END",
          "durationMs=${android.os.SystemClock.elapsedRealtime() - preparationStartedAt}",
        )
      }
    return try {
      var previous: NetworkStreamRegistration? = null
      var previousAuxiliary = emptyList<NetworkStreamRegistration>()
      val performCommit = {
        nativeLifecycleLock.read {
          loadStopLock.withLock {
            val generation =
              load(
                playableUri = resolved.uri,
                item = item,
                restoreSavedPosition = restoreSavedPosition,
                positionRestoreOverride = positionRestoreOverride,
                initialPositionSeconds = initialPositionSeconds,
                flattenEditions = flattenEditions,
              )
            if (generation >= 0L) {
              stateLock.withLock {
                previous = activeNetworkStream
                activeNetworkStream = resolved.registration
                previousAuxiliary = auxiliaryNetworkStreams.values.toList()
                auxiliaryNetworkStreams.clear()
              }
            }
            generation
          }
        }
      }
      val generation = commit?.invoke(performCommit) ?: performCommit()
      if (generation < 0L) {
        resolved.registration?.let(::releaseNetworkStream)
        generation
      } else {
        val previousRegistration = previous
        if (previousRegistration != null && previousRegistration != resolved.registration) {
          releaseNetworkStream(previousRegistration)
        }
        previousAuxiliary.forEach(::releaseNetworkStream)
        generation
      }
    } catch (error: Throwable) {
      resolved.registration?.let(::releaseNetworkStream)
      throw error
    }
  }

  private fun load(
    playableUri: String,
    item: PlaybackItem? = null,
    restoreSavedPosition: Boolean = false,
    positionRestoreOverride: PlaybackPositionRestoreOverride? = null,
    initialPositionSeconds: Double? = null,
    flattenEditions: Boolean = false,
  ): Long {
    val smbPath = item?.networkSource?.let { source ->
        try {
            val conn = kotlinx.coroutines.runBlocking {
                org.koin.java.KoinJavaComponent.get<app.video.player.repository.NetworkRepository>(
                    app.video.player.repository.NetworkRepository::class.java
                ).getConnectionById(source.connectionId)
            }
            if (conn != null) {
                val host = conn.host
                val filePath = source.relativePath.removePrefix("/")
                "smb://$host/${conn.path.trim('/')}/$filePath"
            } else null
        } catch (_: Exception) { null }
    }
    return withNativeRead(default = -1L) {
      loadStopLock.withLock {
        val loadParams =
          stateLock.withLock {
            if (!nativeCoreReady || _state.value.phase == PlaybackPhase.STOPPING) return@withLock null
            val wasBitPerfectBeforeStop = bitPerfectActive
            val nextWillUseBitPerfect =
              audioPreferences.bitPerfectAudio.get() &&
                (item ?: PlaybackItem.fromUri(playableUri)).isDefinitelyAudioOnly() &&
                !HttpUtils.isNetworkStream(Uri.parse(playableUri)) &&
                !playableUri.startsWith("smb://", ignoreCase = true) &&
                !playableUri.startsWith("ftp://", ignoreCase = true) &&
                applicationContext != null
            stopBitPerfectLocked(keepUsbWarm = nextWillUseBitPerfect)
            applyStreamingOptionsLocked(playableUri)
            AudiobookPlayback.capture()
            val resolvedItem = item ?: PlaybackItem.fromUri(playableUri)
            loadedPlaybackItem = null
            if (resolvedItem.audiobook != null) AudiobookPlayback.ensureStarted()
            val isAudioOnlyItem = resolvedItem.isDefinitelyAudioOnly()
            val savedAudiobookSpeed = speedBeforeAudiobook
            val effectiveTargetSpeed =
              if (resolvedItem.audiobook == null && savedAudiobookSpeed != null) {
                if (!MpvConfigOverridePolicy.isOwnedByMpvConf("speed")) MPVLib.setPropertyDouble("speed", savedAudiobookSpeed.toDouble())
                speedBeforeAudiobook = null
                savedAudiobookSpeed
              } else if (resolvedItem.audiobook == null && !MpvConfigOverridePolicy.isOwnedByMpvConf("speed")) {
                val targetSpeed = if (isAudioOnlyItem) {
                  audioPreferences.defaultAudioSpeed.get()
                } else {
                  playerPreferences.defaultSpeed.get()
                }
                MPVLib.setPropertyDouble("speed", targetSpeed.toDouble())
                targetSpeed
              } else {
                runCatching { MPVLib.getPropertyDouble("speed")?.toFloat() }.getOrNull() ?: 1f
              }
            if (!MpvConfigOverridePolicy.isOwnedByMpvConf("audio-buffer")) {
              val targetAudioBuffer = if (isAudioOnlyItem && effectiveTargetSpeed <= 1.05f) 0.2 else 0.5
              val currentAudioBuffer = runCatching { MPVLib.getPropertyDouble("audio-buffer") }.getOrNull()
              if (currentAudioBuffer == null || kotlin.math.abs(currentAudioBuffer - targetAudioBuffer) > 0.01) {
                runCatching { MPVLib.setPropertyDouble("audio-buffer", targetAudioBuffer) }
              }
            }
            val videoSelection = resolvedItem.videoSelection()
            // MediaCodec needs a valid native window when the video decoder is created. The optimized
            // startup path can issue loadfile before SurfaceView.surfaceCreated, so defer video-track
            // selection until bindSurface has activated the native window and video output.
            val selectVideoForNewFile = videoSelection == PlaybackVideoSelection.IMMEDIATE
            val deferVideoSelectionUntilSurface =
              selectVideoForNewFile && !rendererOutputReady
            // MPV's ytdl_hook checks options/vid during extraction. Passing vid=no while the
            // Surface is pending makes yt-dlp request bestaudio only; restoring vid later cannot
            // recover the video formats that were never extracted. Preserve video selection for
            // yt-dlp URLs, but keep decoder/surface deferral for ordinary local and direct streams.
            val ytdlVideoRequiresSelection = selectVideoForNewFile &&
              app.video.player.ui.player.ytdlp.YtdlpManager.requiresYtdlp(playableUri)

            // An OUTPUT Ambient shader bakes the previous video's aspect ratio into its GLSL. Because the
            // libmpv core outlives PlayerActivity, a late/cancelled Ambient job can otherwise poison the
            // next file even when the UI preference is OFF. Start every replacement load from a clean,
            // identity-scaled shader state; an enabled Ambient mode will re-append after FILE_LOADED.
            clearAmbientShadersLocked(resetDesired = true)

            // A saved video-track id belongs to the outgoing file only. Never carry it into a new load.
            suspendedVideoTrack = null
            audioModeSuspendedVideoTrack = null
            pendingAudioToVideoKeyframeSyncGeneration = null
            desiredPaused = positionRestoreOverride?.paused ?: false

            // Keep replacement/startup audio muted until mpv has restarted cleanly. FILE_LOADED can be
            // followed by saved-position and audio-track restoration; without this guard tiny fragments
            // from the pre-restore timeline can reach AudioTrack and sound like a glitch/warble.
            beginPlaybackTransitionAudioGuardLocked(canRestore = true)

            val generation = _state.value.generation + 1L
            val initialPosition = initialPositionSeconds?.takeIf { it.isFinite() && it > 0.0 }
            pendingPositionRestoreGeneration =
              generation.takeIf {
                positionRestoreOverride != null || (restoreSavedPosition && !resolvedItem.isDefinitelyAudioOnly())
              } ?: 0L
            pendingPositionRestoreOverride = positionRestoreOverride?.let { generation to it }
            initialPositionGeneration = generation.takeIf { initialPosition != null } ?: 0L
            val holdForPositionRestore = pendingPositionRestoreGeneration == generation
            deferredVideoSelectionGeneration =
              generation.takeIf { deferVideoSelectionUntilSurface }
            updateState {
              it.copy(
                phase = PlaybackPhase.LOADING,
                generation = generation,
                paused = holdForPositionRestore || desiredPaused,
                currentItem = resolvedItem,
                error = null,
              )
            }
            clearTimelinePropertiesLocked()
            // URL-specific headers are request metadata, not a global mpv preference. Always apply the
            // media UA, then restore the post-mpv.conf default for a headerless item. Both writes are
            // skipped when the value already matches what is applied, so a local file after another
            // local file costs nothing while a headerless item still gets the default back.
            val requestHeaders = resolveHttpHeaders(resolvedItem.playableUri, resolvedItem.headers)
            val userAgent = PlaybackHttpHeaders.userAgent(requestHeaders) ?: defaultUserAgent.orEmpty()
            if (userAgent != appliedUserAgent) {
              MPVLib.setPropertyString("user-agent", userAgent)
              appliedUserAgent = userAgent
            }
            // http-header-fields is a core-wide mpv property. Reset it to the mpv.conf default
            // when the incoming item has no headers; otherwise a previous stream's Referer,
            // Authorization, or Cookie can leak into an unrelated media request.
            val nextHttpHeaders =
              if (resolvedItem.headers.isEmpty() && !HttpUtils.isNetworkStream(Uri.parse(resolvedItem.playableUri))) {
                defaultHttpHeaderFields.orEmpty()
              } else {
                PlaybackHttpHeaders.toMpvHeaderFields(requestHeaders)
              }
            if (nextHttpHeaders != appliedHttpHeaderFields) {
              MPVLib.setPropertyString("http-header-fields", nextHttpHeaders)
              appliedHttpHeaderFields = nextHttpHeaders
            }
            MPVLib.setPropertyString("force-media-title", "")
            // Clear any previously loaded external chapters-file (e.g., YouTube chapters) so it
            // never leaks into subsequent local/offline tracks. PlayerActivity re-sets it for YT items.
            if (resolvedItem.youtubeChapters.isEmpty()) {
              MPVLib.setPropertyString("chapters-file", "")
            }
            MPVLib.setPropertyString("user-data/horizonplayer/original-path", smbPath ?: resolvedItem.originalUri)

            if (!rendererOutputReady) {
              MPVLib.setPropertyString("vo", "null")
              MPVLib.setPropertyString("force-window", "no")
            }

            // Disable the outgoing track only once this replacement request owns the state lock. Doing
            // it during asynchronous URI preparation can blank playback even when that work is cancelled.
            MPVLib.setPropertyString("vid", "no")

            val loadOptions =
              buildList {
                add("pause=yes")
                add(if (selectVideoForNewFile && (!deferVideoSelectionUntilSurface || ytdlVideoRequiresSelection)) "vid=auto" else "vid=no")
                initialPosition?.let { add("start=$it") }
                // Keep ordinary files on mpv's fast path. Only files with no indexed duration need
                // stream probing; loadfile scopes these options to the current file.
                if (shouldProbeMissingDuration(resolvedItem, playableUri)) {
                  add("demuxer-lavf-probe-info=yes")
                }
                if (flattenEditions && !MpvConfigOverridePolicy.isOwnedByMpvConf("flatten-editions")) {
                  add("flatten-editions=yes")
                }
              }.joinToString(",")
            PlaybackPerformanceTrace.mark("LOADFILE_SENT", "generation=$generation")
            propBoolean.emit("pause", holdForPositionRestore || desiredPaused)
            val useBitPerfectLocal =
              audioPreferences.bitPerfectAudio.get() &&
                resolvedItem.isDefinitelyAudioOnly() &&
                !HttpUtils.isNetworkStream(Uri.parse(playableUri)) &&
                !playableUri.startsWith("smb://", ignoreCase = true) &&
                !playableUri.startsWith("ftp://", ignoreCase = true) &&
                applicationContext != null
            if (useBitPerfectLocal) {
              bitPerfectActive = true
              bitPerfectGeneration = generation
              bitPerfectEofReached = false
            }
            Triple(
              generation to wasBitPerfectBeforeStop,
              loadOptions,
              useBitPerfectLocal to (resolvedItem to (initialPosition ?: 0.0)),
            )
          } ?: return@withLock -1L
        val (genPair, loadOptions, bitPerfectMeta) = loadParams
        val (generation, wasBitPerfectBeforeStop) = genPair
        val (useBitPerfectLocal, itemAndPos) = bitPerfectMeta
        if (useBitPerfectLocal) {
          // Always pause and stop libmpv before claiming the USB DAC so no orphaned AudioTrack
          // can play simultaneously out of the phone speaker or reroute back to the DAC on pause.
          runCatching {
            MPVLib.setPropertyBoolean("pause", true)
            MPVLib.command("stop")
          }
          val ctx = applicationContext ?: run {
            stateLock.withLock { stopBitPerfectLocked() }
            MPVLib.command("loadfile", playableUri, "replace", "-1", loadOptions)
            return@withLock generation
          }
          val startPaused = pendingPositionRestoreGeneration == generation || desiredPaused
          val startPosMs = (itemAndPos.second * 1000.0).toLong().coerceAtLeast(0L)
          val player = bitPerfectPlayer ?: BitPerfectLocalAudioPlayer(ctx).also { bitPerfectPlayer = it }
          val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? android.media.AudioManager
          if (audioManager != null) {
            val maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
            if (maxVol > 0) {
              player.setVolume(audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat() / maxVol.toFloat())
            }
          }
          val bitPerfectFilePath =
            if (playableUri.startsWith("fd://", ignoreCase = true) &&
              itemAndPos.first.originalUri.startsWith("content://", ignoreCase = true)
            ) {
              itemAndPos.first.originalUri
            } else {
              playableUri
            }
          val unusedDetachedFd =
            if (bitPerfectFilePath != playableUri && playableUri.startsWith("fd://", ignoreCase = true)) {
              playableUri.removePrefix("fd://").trim().toIntOrNull()
            } else {
              null
            }
          val unusedFdClosed = java.util.concurrent.atomic.AtomicBoolean(false)
          fun closeUnusedDetachedFd() {
            val fdNum = unusedDetachedFd ?: return
            if (unusedFdClosed.compareAndSet(false, true)) {
              runCatching { android.os.ParcelFileDescriptor.adoptFd(fdNum).close() }
            }
          }
          val fallbackDurationSec =
            propDouble["duration"].value?.takeIf { it.isFinite() && it > 1.5 }
              ?: bitPerfectDurationSec?.takeIf { it.isFinite() && it > 1.5 }
          player.play(
            filePath = bitPerfectFilePath,
            startPaused = startPaused,
            startPositionMs = startPosMs,
            onMetadata = { meta ->
              stateLock.withLock {
                if (!bitPerfectActive || bitPerfectGeneration != generation || _state.value.generation != generation) {
                  return@withLock
                }
                val metaDurSec = meta.durationMs / 1000.0
                if (metaDurSec > 1.5) {
                  bitPerfectDurationSec = metaDurSec
                } else if ((bitPerfectDurationSec ?: 0.0) <= 1.5 && fallbackDurationSec != null) {
                  bitPerfectDurationSec = fallbackDurationSec
                } else if (metaDurSec > 0.0 && bitPerfectDurationSec == null) {
                  bitPerfectDurationSec = metaDurSec
                }
                bitPerfectSampleRate = meta.sampleRateHz
                bitPerfectChannelCount = meta.channelCount
                bitPerfectFormat = meta.formatLabel
                bitPerfectCodec = meta.codecName
                bitPerfectBitsPerSample = meta.bitDepth?.toString()
                bitPerfectDurationSec?.let {
                  propDouble.emit("duration", it)
                  propInt.emit("duration", it.toInt())
                }
                propInt.emit("audio-params/samplerate", meta.sampleRateHz)
                propInt.emit("audio-params/channel-count", meta.channelCount)
                propString.emit("audio-params/format", meta.formatLabel)
                propString.emit("audio-codec-name", meta.codecName)
                propString.emit("current-tracks/audio/codec", meta.codecName)
                propString.emit("current-tracks/audio/codec-profile", null)
                propString.emit("metadata/by-key/BITS_PER_SAMPLE", bitPerfectBitsPerSample)
                propString.emit("metadata/by-key/bits_per_sample", bitPerfectBitsPerSample)
              }
            },
            onPrepared = { info ->
              var preparedPaused = false
              var preparedDur = 0.0
              val preparedPos = startPosMs / 1000.0
              val accepted =
                stateLock.withLock {
                  if (!bitPerfectActive || bitPerfectGeneration != generation || _state.value.generation != generation) {
                    return@withLock false
                  }
                  loadedGeneration = generation
                  loadedPlaybackItem = itemAndPos.first
                  bitPerfectUsingUserspaceUsb = info.isUsingUserspaceUsb
                  bitPerfectVolumeModeLabel = player.volumeModeLabel
                  val rawPreparedDur = info.durationMs / 1000.0
                  preparedDur =
                    if (rawPreparedDur > 1.5) {
                      rawPreparedDur
                    } else {
                      fallbackDurationSec
                        ?: bitPerfectDurationSec?.takeIf { it.isFinite() && it > 1.5 }
                        ?: rawPreparedDur
                    }
                  bitPerfectDurationSec = preparedDur
                  bitPerfectSampleRate = info.sampleRateHz
                  bitPerfectChannelCount = info.channelCount
                  bitPerfectFormat = info.formatLabel
                  bitPerfectCodec = info.codecName
                  bitPerfectBitsPerSample = info.bitDepth?.toString()
                  bitPerfectPositionSec = preparedPos
                  bitPerfectLastObserverEmitMs = android.os.SystemClock.elapsedRealtime()
                  propDouble.emit("duration", bitPerfectDurationSec)
                  bitPerfectDurationSec?.let { propInt.emit("duration", it.toInt()) }
                  propDouble.emit("time-pos", bitPerfectPositionSec)
                  propInt.emit("time-pos", bitPerfectPositionSec.toInt())
                  propDouble.emit("time-remaining", (preparedDur - bitPerfectPositionSec).coerceAtLeast(0.0))
                  propInt.emit("audio-params/samplerate", info.sampleRateHz)
                  propInt.emit("audio-params/channel-count", info.channelCount)
                  propString.emit("audio-params/format", info.formatLabel)
                  propString.emit("audio-codec-name", info.codecName)
                  propString.emit("current-tracks/audio/codec", info.codecName)
                  propString.emit("current-tracks/audio/codec-profile", null)
                  propString.emit("metadata/by-key/BITS_PER_SAMPLE", bitPerfectBitsPerSample)
                  propString.emit("metadata/by-key/bits_per_sample", bitPerfectBitsPerSample)
                  propBoolean.emit("seekable", true)
                  propBoolean.emit("eof-reached", false)
                  preparedPaused = desiredPaused
                  propBoolean.emit("pause", preparedPaused)
                  updateState {
                    it.copy(
                      phase = if (it.phase == PlaybackPhase.BACKGROUND) PlaybackPhase.BACKGROUND else PlaybackPhase.READY,
                      activeGeneration = generation,
                      paused = preparedPaused,
                      error = null,
                    )
                  }
                  true
                }
              if (accepted) {
                closeUnusedDetachedFd()
                observerSnapshot().forEach { observer ->
                  runCatching {
                    observer.event(MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED, MPVNode.BooleanNode(true))
                    observer.eventProperty("speed", 1.0)
                    observer.eventProperty("duration", preparedDur)
                    observer.eventProperty("time-pos", preparedPos)
                    observer.eventProperty("eof-reached", false)
                    observer.eventProperty("pause", preparedPaused)
                  }
                }
              }
            },
            onProgress = { posMs, durMs ->
              if (!bitPerfectActive || bitPerfectGeneration != generation) return@play
              val posSec = posMs / 1000.0
              val rawDurSec = durMs / 1000.0
              val prevDur = bitPerfectDurationSec ?: 0.0
              val durSec =
                if (rawDurSec > 1.5) {
                  rawDurSec
                } else if (prevDur > 1.5) {
                  prevDur
                } else {
                  fallbackDurationSec ?: rawDurSec
                }
              bitPerfectPositionSec = posSec
              if (durSec > 0.0) bitPerfectDurationSec = durSec
              propDouble.emit("time-pos", posSec)
              propInt.emit("time-pos", posSec.toInt())
              if (durSec > 0.0) {
                propDouble.emit("duration", durSec)
                propInt.emit("duration", durSec.toInt())
                propDouble.emit("time-remaining", (durSec - posSec).coerceAtLeast(0.0))
              }
              val nowMs = android.os.SystemClock.elapsedRealtime()
              val durChanged = durSec > 0.0 && kotlin.math.abs(durSec - prevDur) > 0.5
              if (durChanged || nowMs - bitPerfectLastObserverEmitMs >= 500L) {
                bitPerfectLastObserverEmitMs = nowMs
                observerSnapshot().forEach { observer ->
                  runCatching {
                    if (durChanged) observer.eventProperty("duration", durSec)
                    observer.eventProperty("time-pos", posSec)
                  }
                }
              }
            },
            onError = { error ->
              val msg = error.message.orEmpty()
              val hasExplicitDisconnect =
                msg.contains("usb dac", ignoreCase = true) ||
                  msg.contains("no such device", ignoreCase = true) ||
                  msg.contains("enodev", ignoreCase = true) ||
                  msg.contains("errno=19", ignoreCase = true)
              var isDisconnectError = false
              var resumePosSec = 0.0
              var shouldNotifyDisconnect = false
              val shouldFallback =
                stateLock.withLock {
                  if (bitPerfectActive && bitPerfectGeneration == generation && _state.value.generation == generation) {
                    val wasUserspaceUsb = bitPerfectUsingUserspaceUsb
                    isDisconnectError =
                      hasExplicitDisconnect ||
                        (wasUserspaceUsb && msg.contains("disconnected", ignoreCase = true)) ||
                        (wasUserspaceUsb && !app.video.player.audio.UsbDacMonitor.hasAnyUsbAudioDevice(ctx))
                    resumePosSec = bitPerfectPositionSec.coerceAtLeast(0.0)
                    val wasPlaying = !desiredPaused
                    stopBitPerfectLocked()
                    if (isDisconnectError) {
                      shouldNotifyDisconnect = wasPlaying
                      // Pause immediately on physical USB DAC unplug so playback never blasts
                      // out of the phone speaker.
                      desiredPaused = true
                      propBoolean.emit("pause", true)
                      updateState { it.copy(paused = true) }
                    }
                    true
                  } else {
                    false
                  }
                }
              Log.w(TAG, "BitPerfectLocalAudioPlayer failed (disconnect=$isDisconnectError), falling back to libmpv", error)
              app.video.player.audio.BitPerfectFlightRecorder.record(
                "session:bp_fallback gen=$generation disconnect=$isDisconnectError pos=$resumePosSec fallback=$shouldFallback err=${msg.take(100)}",
                syncToDisk = false,
              )
              if (shouldNotifyDisconnect) {
                app.video.player.audio.UsbDacMonitor.notifyBitPerfectStreamDisconnected()
              }
              if (shouldFallback && isDisconnectError) {
                observerSnapshot().forEach { observer ->
                  runCatching { observer.eventProperty("pause", true) }
                }
              }
              if (shouldFallback && nativeCoreReady) {
                val baseOptions =
                  loadOptions
                    .split(',')
                    .filterNot {
                      it.isBlank() ||
                        (resumePosSec > 0.5 && it.startsWith("start=")) ||
                        (isDisconnectError && it.startsWith("pause="))
                    }
                val fallbackOptions =
                  buildList {
                    addAll(baseOptions)
                    if (isDisconnectError) add("pause=yes")
                    if (resumePosSec > 0.5) add("start=$resumePosSec")
                  }.joinToString(",")
                // Allow snd-usb-audio & AudioFlinger to finish binding the DAC after closeDevice()
                // so the fallback libmpv AudioTrack is audible immediately instead of silent.
                runCatching { Thread.sleep(220L) }
                // Re-verify generation and ownership under loadStopLock -> stateLock so a stale
                // onError fallback can NEVER fire loadfile after a newer Bit-Perfect or stop request
                // started during the 220ms settle window (prevents dual speaker + DAC output).
                withNativeRead(Unit) {
                  loadStopLock.withLock {
                    val stillOwnsFallback =
                      stateLock.withLock {
                        val current = _state.value
                        if (!nativeCoreReady ||
                          bitPerfectActive ||
                          current.generation != generation ||
                          current.phase in setOf(PlaybackPhase.STOPPING, PlaybackPhase.IDLE)
                        ) {
                          null
                        } else {
                          isDisconnectError || desiredPaused
                        }
                      } ?: run {
                        Log.i(TAG, "Aborting stale Bit-Perfect libmpv fallback for gen=$generation")
                        return@withLock
                      }
                    val effectiveOptions =
                      if (stillOwnsFallback && !isDisconnectError) {
                        buildList {
                          addAll(fallbackOptions.split(',').filterNot { it.isBlank() || it.startsWith("pause=") })
                          add("pause=yes")
                        }.joinToString(",")
                      } else {
                        fallbackOptions
                      }
                    val fallbackUri =
                      if (unusedFdClosed.get() &&
                        itemAndPos.first.originalUri.startsWith("content://", ignoreCase = true)
                      ) {
                        Uri.parse(itemAndPos.first.originalUri).openContentFd(ctx) ?: playableUri
                      } else {
                        playableUri
                      }
                    MPVLib.command("loadfile", fallbackUri, "replace", "-1", effectiveOptions)
                  }
                }
              }
            },
            onCompleted = {
              val isCurrent =
                stateLock.withLock {
                  if (!bitPerfectActive || bitPerfectGeneration != generation || _state.value.generation != generation) {
                    false
                  } else {
                    bitPerfectEofReached = true
                    desiredPaused = true
                    propBoolean.emit("eof-reached", true)
                    propBoolean.emit("pause", true)
                    updateState { it.copy(paused = true) }
                    true
                  }
                }
              if (isCurrent) {
                observerSnapshot().forEach { observer ->
                  runCatching { observer.eventProperty("eof-reached", true) }
                }
              }
            },
          )
        } else {
          // Wait for the userspace USB DAC driver to release interfaces back to snd-usb-audio
          // BEFORE mpv starts playing, eliminating underruns, EBUSY races, and silent handoffs.
          if (wasBitPerfectBeforeStop) {
            kotlinx.coroutines.runBlocking {
              bitPerfectPlayer?.stopAndAwait(timeoutMs = 1_500L)
            }
            runCatching { Thread.sleep(220L) }
          }
          MPVLib.command("loadfile", playableUri, "replace", "-1", loadOptions)
        }
        generation
      }
    }
  }

  /** Publishes a terminal UI state when a load never produces a native completion event. */
  fun reportLoadTimeout(
    expectedGeneration: Long,
    message: String,
  ): Boolean =
    stateLock.withLock {
      val current = _state.value
      if (!initialized || current.generation != expectedGeneration ||
        current.phase !in setOf(PlaybackPhase.LOADING, PlaybackPhase.ERROR)
      ) {
        return@withLock false
      }
      desiredPaused = true
      updateState { it.copy(phase = PlaybackPhase.ERROR, paused = true, error = message) }
      propBoolean.emit("pause", true)
      clearTimelinePropertiesLocked()
      true
    }

  fun isCurrentGeneration(generation: Long): Boolean = generation > 0L && _state.value.generation == generation

  fun isPositionRestorePending(generation: Long): Boolean =
    stateLock.withLock {
      generation > 0L && pendingPositionRestoreGeneration == generation
    }

  fun positionRestoreOverride(generation: Long): PlaybackPositionRestoreOverride? =
    stateLock.withLock {
      pendingPositionRestoreOverride?.takeIf { it.first == generation }?.second
    }

  fun wasInitialPositionApplied(generation: Long): Boolean =
    stateLock.withLock {
      generation > 0L && initialPositionGeneration == generation
    }

  fun completePositionRestore(generation: Long) {
    nativeLifecycleLock.read {
      stateLock.withLock {
      if (pendingPositionRestoreGeneration != generation) return@withLock
      pendingPositionRestoreGeneration = 0L
      if (pendingPositionRestoreOverride?.first == generation) pendingPositionRestoreOverride = null
      if (initialPositionGeneration == generation) initialPositionGeneration = 0L
      val current = _state.value
      if (current.generation != generation || loadedGeneration != generation || current.phase != PlaybackPhase.LOADING) {
        return@withLock
      }

      MPVLib.setPropertyBoolean("pause", desiredPaused)
      updateState {
        it.copy(
          phase = if (it.phase == PlaybackPhase.BACKGROUND) PlaybackPhase.BACKGROUND else PlaybackPhase.READY,
          paused = desiredPaused,
          error = null,
        )
      }
      // A Surface can return while the saved position is still restoring. Its ready callback
      // cannot restore a suspended track in LOADING; retry once this generation is READY.
      restoreSuspendedVideoTrackLocked()
      applyDeferredVideoSelectionLocked()
      applySpatialAudioLocked()
      publishTimelinePropertiesLocked()
      propBoolean.emit("pause", desiredPaused)
      refreshBufferingState()
    }
    }
  }

  fun addObserver(observer: MPVLib.EventObserver) {
    observers += observer
  }

  fun removeObserver(observer: MPVLib.EventObserver) {
    observers -= observer
  }

  fun command(vararg command: String) {
    if (MpvConfigOverridePolicy.shouldSuppress(command)) return
    var bitPerfectSeekPos: Double? = null
    withNativeRead(Unit) {
      val preparedCommand =
        stateLock.withLock {
          if (bitPerfectActive) {
            bitPerfectSeekPos = handleBitPerfectSeekLocked(command)
            return@withLock null
          }
          if (!nativeCoreReady) return@withLock null
          val prepared = prepareSeekCommandLocked(command)
          if (handleAmbientShaderCommandLocked(prepared)) return@withLock null
          prepared
        } ?: return@withNativeRead
      MPVLib.command(*preparedCommand)
    }
    bitPerfectSeekPos?.let(::notifyBitPerfectSeekObservers)
  }

  /** Executes a media-specific command only while its load generation is still current. */
  fun commandForGeneration(
    expectedGeneration: Long,
    vararg command: String,
  ): Boolean {
    var bitPerfectSeekPos: Double? = null
    val result =
      withNativeRead(false) {
        var runCommand = false
        val preparedCommand =
          stateLock.withLock {
            if (!initialized || _state.value.generation != expectedGeneration) return@withLock null
            if (bitPerfectActive) {
              bitPerfectSeekPos = handleBitPerfectSeekLocked(command)
              return@withLock emptyArray<String>()
            }
            if (MpvConfigOverridePolicy.shouldSuppress(command)) return@withLock emptyArray<String>()
            val prepared = prepareSeekCommandLocked(command)
            if (handleAmbientShaderCommandLocked(prepared)) return@withLock emptyArray<String>()
            runCommand = true
            prepared
          } ?: return@withNativeRead false
        if (runCommand) MPVLib.command(*preparedCommand)
        true
      }
    bitPerfectSeekPos?.let(::notifyBitPerfectSeekObservers)
    return result
  }

  internal fun setPausedForGeneration(expectedGeneration: Long, paused: Boolean): Boolean =
    withReadyCore(false) {
      if (_state.value.generation != expectedGeneration || loadedGeneration != expectedGeneration) return@withReadyCore false
      setPropertyBoolean("pause", paused)
      true
    }

  fun commandNode(vararg command: String): MPVNode? = withNativeRead(null) { MPVLib.commandNode(*command) }

  internal fun removeVideoFilter(label: String) {
    val removal = arrayOf("vf", "remove", "@$label")
    if (MpvConfigOverridePolicy.shouldSuppress(removal)) return
    withNativeRead(Unit) {
      val filters = MPVLib.getPropertyNode("vf")?.toObject<List<JsonObject>>(Json).orEmpty()
      if (filters.any { (it["label"] as? JsonPrimitive)?.content == label }) {
        MPVLib.command(*removal)
      }
    }
  }

  /** Shared runtime path for the real Decoder preferences page and the existing debanding controls. */
  internal fun applyDebanding(mode: Debanding) = withReadyCore(Unit) {
    setOptionString("deband", if (mode == Debanding.GPU) "yes" else "no")
    removeVideoFilter("deband")
    if (mode == Debanding.CPU) command("vf", "add", "@deband:gradfun=radius=12")
  }

  fun observeProperty(
    property: String,
    format: Int,
  ) {
    withCore(Unit, allowInitializing = true) {
      if (observedProperties.add(property to format)) MPVLib.observeProperty(property, format)
    }
  }

  fun setOptionString(
    name: String,
    value: String,
  ): Int {
    if (MpvConfigOverridePolicy.isOwnedByMpvConf(name)) return 0
    return withCore(-1, allowInitializing = true) {
      val result = setNativeOptionLocked(name, value)
      if (nativeCoreReady && name == "user-agent" && result >= 0) {
        // A refreshed yt-dlp preference is the new default. Per-item headers in load()
        // must restore that value, not the preference captured at the first core startup.
        defaultUserAgent = value
        appliedUserAgent = value
      }
      result
    }
  }

  /**
   * Applies an app-owned integration prerequisite even when a broad mpv.conf ownership group is
   * selected. Use this only for infrastructure required to connect a bundled component to libmpv,
   * never for a user-facing playback preference.
   */
  fun setIntegrationOptionString(
    name: String,
    value: String,
  ): Int = withCore(-1, allowInitializing = true) { setNativeOptionLocked(name, value) }

  private fun setNativeOptionLocked(name: String, value: String): Int {
    if (!nativeCoreReady) return MPVLib.setOptionString(name, value)
    // List-operation suffixes are option syntax, not property names. In particular,
    // ytdl_hook must receive its bundled executable path when refreshing a live core.
    if (name == "script-opts-append") {
      MPVLib.command("change-list", "script-opts", "append", value)
    } else {
      MPVLib.setPropertyString(name, value)
    }
    return 0
  }

  fun getPropertyInt(property: String): Int? {
    if (bitPerfectActive) {
      return when (property) {
        "time-pos" -> bitPerfectPositionSec.toInt()
        "duration" -> bitPerfectDurationSec?.toInt()
        "audio-params/samplerate" -> bitPerfectSampleRate
        "audio-params/channel-count" -> bitPerfectChannelCount
        else -> null
      }
    }
    return withReadyNativeRead(null) { MPVLib.getPropertyInt(property) }
  }

  // mpvlib's getPropertyLong delegates through Int; string conversion preserves all 64 bits.
  fun getPropertyLong(property: String): Long? =
    withReadyNativeRead(null) { MPVLib.getPropertyString(property)?.toLongOrNull() }

  fun setPropertyInt(
    property: String,
    value: Int,
  ) {
    if (MpvConfigOverridePolicy.isOwnedByMpvConf(property)) return
    withCore(Unit) {
      if (property in AUDIO_SUBTITLE_TRACK_PROPERTIES && MPVLib.getPropertyString(property)?.toIntOrNull() == value) {
        return@withCore
      }
      if (property == "vid") {
        suspendedVideoTrack = null
        deferredVideoSelectionGeneration = null
        if (value > 0 && !rendererOutputReady && loadedGeneration == _state.value.generation) {
          suspendedVideoTrack = SuspendedVideoTrack(value, _state.value.generation)
          return@withCore
        }
      }
      MPVLib.setPropertyInt(property, value)
    }
  }

  internal fun selectVideoTracks(
    expectedGeneration: Long,
    videoTrackId: Int,
    audioTrackId: Int?,
  ) {
    nativeLifecycleLock.read {
      stateLock.withLock {
        val current = _state.value
        if (!initialized || current.generation != expectedGeneration || loadedGeneration != expectedGeneration ||
          current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND) ||
          MpvConfigOverridePolicy.isOwnedByMpvConf("vid")
        ) return@withLock

        val audioEnabled = MPVLib.getPropertyString("aid") != "no"
        setPropertyInt("vid", videoTrackId)
        if (audioEnabled && audioTrackId != null) setPropertyInt("aid", audioTrackId)
      }
    }
  }

  fun getPropertyDouble(property: String): Double? {
    if (bitPerfectActive) {
      return when (property) {
        "time-pos" -> bitPerfectPositionSec
        "duration" -> bitPerfectDurationSec
        "time-remaining" -> bitPerfectDurationSec?.let { (it - bitPerfectPositionSec).coerceAtLeast(0.0) }
        "speed" -> 1.0
        else -> null
      }
    }
    return withReadyNativeRead(null) {
      val cached = stateLock.withLock { ambientVideoTransform?.get(property) }
      cached ?: MPVLib.getPropertyDouble(property)
    }
  }

  fun setPropertyDouble(
    property: String,
    value: Double,
  ) {
    if (MpvConfigOverridePolicy.isOwnedByMpvConf(property)) return
    var bitPerfectSeekPos: Double? = null
    withCore(Unit) {
      if (bitPerfectActive) {
        if (property == "time-pos" && value.isFinite()) {
          val duration = bitPerfectDurationSec ?: 0.0
          val targetSec = value.coerceIn(0.0, duration.takeIf { it > 0.0 } ?: Double.MAX_VALUE)
          bitPerfectEofReached = false
          bitPerfectPositionSec = targetSec
          bitPerfectPlayer?.seekTo((targetSec * 1000.0).toLong())
          propDouble.emit("time-pos", targetSec)
          if (duration > 0.0) propDouble.emit("time-remaining", (duration - targetSec).coerceAtLeast(0.0))
          propBoolean.emit("eof-reached", false)
          bitPerfectSeekPos = targetSec
        }
        return@withCore
      }
      val transformMap = ambientVideoTransform
      if (property in ambientTransformProperties && transformMap != null) {
        transformMap[property] = value
        return@withCore
      }
      when (property) {
        "time-pos" -> {
          rememberEofSeekLocked(value, listOf("absolute"))
          MPVLib.setPropertyDouble(property, value)
        }
        else -> MPVLib.setPropertyDouble(property, value)
      }
    }
    bitPerfectSeekPos?.let(::notifyBitPerfectSeekObservers)
  }

  fun getPropertyFloat(property: String): Float? {
    if (bitPerfectActive) {
      return when (property) {
        "speed" -> 1f
        "time-pos" -> bitPerfectPositionSec.toFloat()
        "duration" -> bitPerfectDurationSec?.toFloat()
        else -> null
      }
    }
    return withReadyNativeRead(null) {
      val cached = stateLock.withLock { ambientVideoTransform?.get(property)?.toFloat() }
      cached ?: MPVLib.getPropertyFloat(property)
    }
  }

  fun setPropertyFloat(
    property: String,
    value: Float,
  ) {
    if (MpvConfigOverridePolicy.isOwnedByMpvConf(property)) return
    withCore(Unit) {
      val transformMap = ambientVideoTransform
      if (property in ambientTransformProperties && transformMap != null) {
        transformMap[property] = value.toDouble()
      } else {
        MPVLib.setPropertyFloat(property, value)
      }
    }
  }

  fun getPropertyBoolean(property: String): Boolean? {
    if (bitPerfectActive) {
      return when (property) {
        "pause" -> desiredPaused
        "eof-reached" -> bitPerfectEofReached
        "seekable" -> true
        "paused-for-cache", "seeking", "demuxer-via-network" -> false
        else -> null
      }
    }
    return withReadyNativeRead(null) { MPVLib.getPropertyBoolean(property) }
  }

  internal fun audiobookProgress(reachedEnd: Boolean = false): AudiobookProgress? = withCore(null) {
    val book = loadedPlaybackItem?.audiobook ?: return@withCore null
    val current = _state.value
    if (loadedGeneration != current.generation || current.phase == PlaybackPhase.STOPPING) return@withCore null
    if (!reachedEnd && current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)) return@withCore null
    if (reachedEnd) loadedAudiobookEnded = true
    val position = if (reachedEnd) loadedAudiobookDurationMs else {
      val seconds =
        (if (bitPerfectActive) bitPerfectPositionSec else MPVLib.getPropertyDouble("time-pos"))
          ?.takeIf { it.isFinite() } ?: return@withCore null
      (seconds * 1000).toLong().coerceAtLeast(0)
    }
    val eof = if (bitPerfectActive) bitPerfectEofReached else (MPVLib.getPropertyBoolean("eof-reached") == true)
    AudiobookProgress(book, position, loadedAudiobookEnded || eof,
      android.os.SystemClock.elapsedRealtimeNanos())
  }

  internal fun bookmarkSnapshot(): Pair<PlaybackItem, Long>? = withReadyCore(null) {
    val state = _state.value
    val item = loadedPlaybackItem ?: return@withReadyCore null
    if (state.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND) || loadedGeneration != state.generation ||
      state.currentItem?.stableId != item.stableId || state.currentItem.audiobook != item.audiobook ||
      (!bitPerfectActive && MPVLib.getPropertyBoolean("seekable") == false)
    ) return@withReadyCore null
    val position =
      (if (bitPerfectActive) bitPerfectPositionSec else MPVLib.getPropertyDouble("time-pos"))
        ?.takeIf { it.isFinite() && it >= 0 } ?: return@withReadyCore null
    item to (position * 1000).toLong()
  }

  internal fun <T> readLoadedPlaybackState(
    mediaIdentifier: String,
    capture: (positionSeconds: Double, durationSeconds: Double) -> T,
  ): T? = withReadyCore(null) {
    val current = _state.value
    val item = loadedPlaybackItem ?: return@withReadyCore null
    if (item.stableId != mediaIdentifier || loadedGeneration != current.generation ||
      current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
    ) return@withReadyCore null
    val position =
      (if (bitPerfectActive) bitPerfectPositionSec else MPVLib.getPropertyDouble("time-pos"))
        ?.takeIf { it.isFinite() && it >= 0.0 }
        ?: return@withReadyCore null
    val duration =
      (if (bitPerfectActive) bitPerfectDurationSec else MPVLib.getPropertyDouble("duration"))
        ?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
    capture(position, duration)
  }

  internal fun applyAudiobookSpeed(generation: Long, speed: Float) = withCore(Unit) {
    if (_state.value.generation != generation || _state.value.currentItem?.audiobook == null || MpvConfigOverridePolicy.isOwnedByMpvConf("speed")) {
      return@withCore
    }
    if (speedBeforeAudiobook == null) speedBeforeAudiobook = MPVLib.getPropertyDouble("speed")?.toFloat() ?: 1f
    MPVLib.setPropertyDouble("speed", speed.coerceIn(0.1f, 4f).toDouble())
  }

  fun setPropertyBoolean(
    property: String,
    value: Boolean,
  ) {
    if (MpvConfigOverridePolicy.isOwnedByMpvConf(property)) return
    var notifyPausePos: Double? = null
    withNativeRead(Unit) {
      val resumeSeekCommand =
        stateLock.withLock {
          if (!nativeCoreReady) return@withLock null
          var seekCmd: Array<out String>? = null
          if (property == "pause") {
            AudiobookPlayback.onPauseRequested(value)
            if (bitPerfectActive) {
              desiredPaused = value
              if (value) {
                bitPerfectPlayer?.pause()
                // Safety belt: guarantee libmpv cannot remain unpaused behind Bit-Perfect mode.
                runCatching { MPVLib.setPropertyBoolean("pause", true) }
              } else {
                bitPerfectPlayer?.resume()
              }
              updateState { it.copy(paused = value) }
              propBoolean.emit(property, value)
              notifyPausePos = bitPerfectPositionSec
              return@withLock null
            }
            if (!value && _state.value.phase != PlaybackPhase.LOADING) {
              seekCmd = prepareResumeFromEofCommandLocked()
            }
            desiredPaused = value
            // Loading may include an asynchronous saved-position restore. Record user/service intent
            // now, then apply it once the load owner publishes READY.
            if (_state.value.phase != PlaybackPhase.LOADING) {
              MPVLib.setPropertyBoolean(property, value)
            }
            updateState { it.copy(paused = value) }
            propBoolean.emit(property, value)
            refreshBufferingState()
          } else if (property == "mute" && playbackTransitionAudioGuardPreviousMute != null) {
            // A user mute/unmute action while the transition guard is active should update the value that
            // will be restored, but must not open the guard and leak transition audio immediately.
            playbackTransitionAudioGuardPreviousMute = value
            MPVLib.setPropertyBoolean("mute", true)
          } else {
            MPVLib.setPropertyBoolean(property, value)
          }
          seekCmd
        }
      if (resumeSeekCommand != null) MPVLib.command(*resumeSeekCommand)
    }
    notifyPausePos?.let { notifyBitPerfectPauseObservers(value, it) }
  }

  private fun rememberEofSeekLocked(target: Double, flags: List<String>): Boolean {
    val current = _state.value
    if (!target.isFinite() || current.currentItem == null || current.currentItem.audiobook != null ||
      loadedGeneration != current.generation ||
      (current.phase != PlaybackPhase.READY && current.phase != PlaybackPhase.BACKGROUND) ||
      MPVLib.getPropertyBoolean("eof-reached") != true || MPVLib.getPropertyBoolean("seekable") == false
    ) return false

    val seeksBackwards = when {
      "absolute-percent" in flags -> target < 100.0
      "absolute" in flags -> target < (MPVLib.getPropertyDouble("duration") ?: Double.POSITIVE_INFINITY)
      else -> target < 0.0
    }
    if (!seeksBackwards) return false
    if (pendingEofSeekGeneration != current.generation) {
      desiredPaused = MPVLib.getPropertyBoolean("pause") ?: current.paused
    }
    pendingEofSeekGeneration = current.generation
    return true
  }

  private fun prepareSeekCommandLocked(command: Array<out String>): Array<out String> {
    if (command.firstOrNull() != "seek") return command
    loadedAudiobookEnded = false
    val target = command.getOrNull(1)?.toDoubleOrNull() ?: return command
    val flags = command.getOrNull(2)?.split('+') ?: listOf("relative")
    val fromEof = rememberEofSeekLocked(target, flags)
    val hasExternalAudio = !_state.value.currentItem?.externalAudioUrl.isNullOrBlank()
    if (fromEof && target == 0.0 && "exact" !in flags &&
      ("absolute" in flags || "absolute-percent" in flags)
    ) {
      return command.toMutableList().apply {
        this[2] = (flags.filterNot { it == "keyframes" } + "exact").joinToString("+")
      }.toTypedArray()
    }

    // External adaptive audio tracks desync/go silent after non-HR keyframe seeks in mpv.
    if (hasExternalAudio && "exact" !in flags && "keyframes" !in flags) {
      val updatedFlags = (flags + "exact").joinToString("+")
      return if (command.size >= 3) {
        command.toMutableList().apply { this[2] = updatedFlags }.toTypedArray()
      } else {
        arrayOf("seek", command[1], updatedFlags)
      }
    }

    return command
  }

  private fun prepareResumeFromEofCommandLocked(): Array<out String>? {
    val current = _state.value
    if (current.currentItem == null || current.currentItem.audiobook != null ||
      loadedGeneration != current.generation || pendingEofSeekGeneration == current.generation ||
      (current.phase != PlaybackPhase.READY && current.phase != PlaybackPhase.BACKGROUND) ||
      MPVLib.getPropertyBoolean("eof-reached") != true || MPVLib.getPropertyBoolean("seeking") == true ||
      MPVLib.getPropertyBoolean("seekable") == false
    ) return null

    val duration = MPVLib.getPropertyDouble("duration")?.takeIf { it.isFinite() && it > 0.0 } ?: return null
    val position = MPVLib.getPropertyDouble("time-pos")?.takeIf { it.isFinite() } ?: return null
    if (position < duration - 2.0) return null
    return prepareSeekCommandLocked(arrayOf("seek", "0", "absolute+exact"))
  }

  /** Atomically toggles pause so rapid UI/media-button taps cannot race separate reads and writes. */
  fun togglePause(): Boolean? {
    var notifyPausePos: Double? = null
    val result =
      withNativeRead(default = null) {
        var resumeSeekCommand: Array<out String>? = null
        val nextPaused =
          stateLock.withLock {
            if (bitPerfectActive) {
              val next = !desiredPaused
              desiredPaused = next
              if (next) {
                bitPerfectPlayer?.pause()
                if (nativeCoreReady) runCatching { MPVLib.setPropertyBoolean("pause", true) }
              } else {
                bitPerfectPlayer?.resume()
              }
              updateState { it.copy(paused = next) }
              propBoolean.emit("pause", next)
              notifyPausePos = bitPerfectPositionSec
              return@withLock next
            }
            if (!nativeCoreReady) return@withLock null
            val currentPaused =
              if (_state.value.phase == PlaybackPhase.LOADING) {
                desiredPaused
              } else {
                MPVLib.getPropertyBoolean("pause") ?: desiredPaused
              }
            val next = !currentPaused
            AudiobookPlayback.onPauseRequested(next)
            if (!next && _state.value.phase != PlaybackPhase.LOADING) {
              resumeSeekCommand = prepareResumeFromEofCommandLocked()
            }
            desiredPaused = next
            if (_state.value.phase != PlaybackPhase.LOADING) {
              MPVLib.setPropertyBoolean("pause", next)
            }
            updateState { it.copy(paused = next) }
            propBoolean.emit("pause", next)
            refreshBufferingState()
            next
          }
        resumeSeekCommand?.let { MPVLib.command(*it) }
        nextPaused
      }
    notifyPausePos?.let { pos -> if (result != null) notifyBitPerfectPauseObservers(result, pos) }
    return result
  }

  fun getPropertyString(property: String): String? {
    if (bitPerfectActive) {
      return when (property) {
        "audio-params/format" -> bitPerfectFormat
        "audio-codec-name", "current-tracks/audio/codec" -> bitPerfectCodec
        "current-tracks/audio/codec-profile" -> null
        "metadata/by-key/BITS_PER_SAMPLE", "metadata/by-key/bits_per_sample" -> bitPerfectBitsPerSample
        "audio-params/channels", "audio-params/hr-channels" ->
          when (bitPerfectChannelCount) {
            1 -> "mono"
            2 -> "stereo"
            else -> bitPerfectChannelCount?.toString()
          }
        "path" -> _state.value.currentItem?.playableUri
        else -> null
      }
    }
    return withReadyNativeRead(null) { MPVLib.getPropertyString(property) }
  }

  /**
   * The current item's source in a form that still resolves after this session ends.
   *
   * For SMB/FTP/WebDAV media mpv reports the *loopback proxy URL* through `path` — a random port plus
   * a one-shot capability token — so anything persisted from it is dead by the next launch. The queue
   * item keeps the durable reference the proxy was built from, and is preferred whenever the live path
   * points back at our own proxy. Local and `content://` media are passed through untouched.
   */
  fun persistableSourceUri(): String {
    val livePath = getPropertyString("path").orEmpty()
    if (!isLoopbackProxyUrl(livePath)) return livePath
    return state.value.currentItem?.originalUri?.takeIf { it.isNotBlank() } ?: livePath
  }

  private fun isLoopbackProxyUrl(raw: String): Boolean {
    if (!raw.startsWith("http://", ignoreCase = true)) return false
    val authority = raw.substringAfter("://").substringBefore('/')
    val host = authority.substringBeforeLast(':', authority).removeSurrounding("[", "]").lowercase()
    return host == "127.0.0.1" || host == "localhost" || host == "0.0.0.0" || host == "::1"
  }

  fun getPropertyNode(property: String): MPVNode? = withReadyNativeRead(null) { MPVLib.getPropertyNode(property) }

  /**
   * Runs [block] atomically against [generation]'s loaded file.
   *
   * The native lock serializes this with load/stop, so a geometry read can never combine the
   * previous file's properties with the next request. Returns null once [generation] is superseded.
   */
  internal fun <T> readLoadedMedia(
    generation: Long,
    block: (PropertyReader) -> T?,
  ): T? = withReadyCore(null) {
    if (generation <= 0L || loadedGeneration != generation || _state.value.generation != generation) {
      return@withReadyCore null
    }
    runCatching { block(LockedPropertyReader) }.getOrNull()
  }

  internal interface PropertyReader {
    fun int(property: String): Int?

    fun double(property: String): Double?

    fun string(property: String): String?

    fun node(property: String): `is`.xyz.mpv.MPVNode?
  }

  private object LockedPropertyReader : PropertyReader {
    override fun int(property: String): Int? = runCatching { MPVLib.getPropertyInt(property) }.getOrNull()

    override fun double(property: String): Double? = runCatching { MPVLib.getPropertyDouble(property) }.getOrNull()

    override fun string(property: String): String? = runCatching { MPVLib.getPropertyString(property) }.getOrNull()

    override fun node(property: String): `is`.xyz.mpv.MPVNode? = runCatching { MPVLib.getPropertyNode(property) }.getOrNull()
  }

  /** The session owns this filter so toggles and track changes also work without a player screen. */
  private fun startSpatialAudioObserverLocked() {
    if (spatialAudioObserverStarted) return
    spatialAudioObserverStarted = true
    nativeEvents.launch {
      combine<Any?, Unit>(
        listOf(
          audioPreferences.spatialAudio.changes(),
          audioPreferences.spatialAudioMode.changes(),
          audioPreferences.audioChannels.changes(),
          audioPreferences.crossfeedEnabled.changes(),
          audioPreferences.channelBalance.changes(),
          audioPreferences.autoEqEnabled.changes(),
          audioPreferences.autoEqCustomPeq.changes(),
          audioPreferences.bitPerfectAudio.changes(),
        ),
      ) { }
        .collect {
          nativeLifecycleLock.read {
            stateLock.withLock {
              applySpatialAudioLocked()
            }
          }
        }
    }
  }

  private fun shouldApplySpatialAudioLocked(): Boolean {
    if (!nativeCoreReady || !audioPreferences.spatialAudio.get() ||
      audioPreferences.audioChannels.get() == AudioChannels.Mono ||
      MpvConfigOverridePolicy.isOwnedByMpvConf("af")
    ) return false
    val current = _state.value
    if (current.currentItem == null || loadedGeneration != current.generation ||
      current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
    ) return false
    val channels = MPVLib.getPropertyInt("audio-params/channel-count") ?: return false
    if (channels != 2) return false
    if (MPVLib.getPropertyString("audio-channels") == "mono") return false
    // Encoded passthrough must reach the receiver unchanged.
    return MPVLib.getPropertyString("audio-params/format")?.startsWith("spdif") != true &&
      MPVLib.getPropertyString("audio-out-params/format")?.startsWith("spdif") != true
  }

  private fun desiredSpatialFilterLocked(): String? {
    if (!shouldApplySpatialAudioLocked()) return null
    return SPATIAL_AUDIO_FILTER
  }

  private fun desiredBalanceFilterLocked(): String? {
    if (!nativeCoreReady ||
      MpvConfigOverridePolicy.isOwnedByMpvConf("af") ||
      audioPreferences.bitPerfectAudio.get()
    ) return null
    val current = _state.value
    if (current.currentItem == null || loadedGeneration != current.generation ||
      current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
    ) return null
    if (MPVLib.getPropertyString("audio-params/format")?.startsWith("spdif") == true ||
      MPVLib.getPropertyString("audio-out-params/format")?.startsWith("spdif") == true
    ) return null

    val crossfeed = audioPreferences.crossfeedEnabled.get()
    val balance = audioPreferences.channelBalance.get().coerceIn(-1f, 1f)
    if (!crossfeed && kotlin.math.abs(balance) < 0.03f) return null

    val channels = MPVLib.getPropertyInt("audio-params/channel-count") ?: 2
    val leftGain = (1f - balance.coerceAtLeast(0f)).coerceIn(0f, 1f)
    val rightGain = (1f + balance.coerceAtMost(0f)).coerceIn(0f, 1f)
    fun fmt(v: Float): String = String.format(java.util.Locale.US, "%.2f", v)

    val panArgs =
      if (channels <= 1) {
        "pan=stereo|c0=${fmt(leftGain)}*c0|c1=${fmt(rightGain)}*c0"
      } else if (crossfeed) {
        "pan=stereo|c0=${fmt(0.82f * leftGain)}*c0+${fmt(0.18f * leftGain)}*c1|c1=${fmt(0.82f * rightGain)}*c1+${fmt(0.18f * rightGain)}*c0"
      } else {
        "pan=stereo|c0=${fmt(leftGain)}*c0|c1=${fmt(rightGain)}*c1"
      }
    return "@$BALANCE_AUDIO_LABEL:lavfi=[$panArgs]"
  }

  private fun desiredAutoEqFilterLocked(): String? {
    if (!nativeCoreReady ||
      MpvConfigOverridePolicy.isOwnedByMpvConf("af") ||
      audioPreferences.bitPerfectAudio.get() ||
      !audioPreferences.autoEqEnabled.get()
    ) return null
    val current = _state.value
    if (current.currentItem == null || loadedGeneration != current.generation ||
      current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
    ) return null
    if (MPVLib.getPropertyString("audio-params/format")?.startsWith("spdif") == true ||
      MPVLib.getPropertyString("audio-out-params/format")?.startsWith("spdif") == true
    ) return null
    val rawPeq = audioPreferences.autoEqCustomPeq.get()
    if (rawPeq.isBlank()) return null
    val peq = app.video.player.audio.autoeq.ParametricEqText.parse(rawPeq) ?: return null
    fun fmtNum(value: Double): String =
      String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    val lavfiNodes = buildList {
      // Fold preamp gain directly inside lavfi=[...] so modern libmpv never rejects deprecated standalone volume=.
      if (kotlin.math.abs(peq.preampDb) >= 0.01) {
        add("volume=${fmtNum(peq.preampDb)}dB")
      }
      peq.filters.forEach { f ->
        if (!f.enabled) return@forEach
        if (f.type.hasGain && kotlin.math.abs(f.gainDb) < 0.01) return@forEach
        val freq = fmtNum(f.frequencyHz)
        val q = fmtNum(f.q.coerceAtLeast(0.05))
        val gain = fmtNum(f.gainDb)
        when (f.type) {
          app.video.player.audio.autoeq.PeqFilterType.PEAKING -> add("equalizer=f=$freq:t=q:w=$q:g=$gain")
          app.video.player.audio.autoeq.PeqFilterType.LOW_SHELF -> add("bass=f=$freq:t=q:w=$q:g=$gain")
          app.video.player.audio.autoeq.PeqFilterType.HIGH_SHELF -> add("treble=f=$freq:t=q:w=$q:g=$gain")
          app.video.player.audio.autoeq.PeqFilterType.LOW_PASS -> add("lowpass=f=$freq")
          app.video.player.audio.autoeq.PeqFilterType.HIGH_PASS -> add("highpass=f=$freq")
        }
      }
    }
    if (lavfiNodes.isEmpty()) return null
    return "@$AUTO_EQ_LABEL:lavfi=[${lavfiNodes.joinToString(",")}]"
  }

  private fun applySpatialAudioLocked() {
    if (!nativeCoreReady || MpvConfigOverridePolicy.isOwnedByMpvConf("af")) return
    runCatching {
      val desired = desiredSpatialFilterLocked()
      val desiredLabel = desired?.substringBefore(':')?.removePrefix("@")
      val filters = MPVLib.getPropertyNode("af")?.toObject<List<JsonObject>>(Json).orEmpty()
      if (desiredLabel != SPATIAL_AUDIO_LABEL && filters.any { (it["label"] as? JsonPrimitive)?.content == SPATIAL_AUDIO_LABEL }) {
        MPVLib.command("af", "remove", "@$SPATIAL_AUDIO_LABEL")
      }
      val present = filters.any { (it["label"] as? JsonPrimitive)?.content == desiredLabel }
      if (desired != null && (!present || appliedSpatialFilter != desired)) {
        MPVLib.command("af", "add", desired)
      }
      appliedSpatialFilter = desired
    }.onFailure { error ->
      appliedSpatialFilter = null
      Log.w(TAG, "Unable to update spatial audio", error)
    }

    runCatching {
      val desiredBalance = desiredBalanceFilterLocked()
      val filters = MPVLib.getPropertyNode("af")?.toObject<List<JsonObject>>(Json).orEmpty()
      val balancePresent = filters.any { (it["label"] as? JsonPrimitive)?.content == BALANCE_AUDIO_LABEL }
      if (desiredBalance == null) {
        if (balancePresent) {
          MPVLib.command("af", "remove", "@$BALANCE_AUDIO_LABEL")
        }
        appliedBalanceFilter = null
      } else if (!balancePresent || appliedBalanceFilter != desiredBalance) {
        if (balancePresent) {
          MPVLib.command("af", "remove", "@$BALANCE_AUDIO_LABEL")
        }
        MPVLib.command("af", "add", desiredBalance)
        appliedBalanceFilter = desiredBalance
      }
    }.onFailure { error ->
      appliedBalanceFilter = null
      Log.w(TAG, "Unable to update channel balance / crossfeed", error)
    }

    runCatching {
      val desiredAutoEq = desiredAutoEqFilterLocked()
      val filters = MPVLib.getPropertyNode("af")?.toObject<List<JsonObject>>(Json).orEmpty()
      val autoEqPresent = filters.any { (it["label"] as? JsonPrimitive)?.content == AUTO_EQ_LABEL }
      if (desiredAutoEq == null) {
        if (autoEqPresent) {
          MPVLib.command("af", "remove", "@$AUTO_EQ_LABEL")
          Log.i(TAG, "AutoEQ filter removed")
        }
        appliedAutoEqFilter = null
      } else if (!autoEqPresent || appliedAutoEqFilter != desiredAutoEq) {
        if (autoEqPresent) {
          MPVLib.command("af", "remove", "@$AUTO_EQ_LABEL")
        }
        MPVLib.command("af", "add", desiredAutoEq)
        appliedAutoEqFilter = desiredAutoEq
        Log.i(TAG, "AutoEQ filter applied: $desiredAutoEq")
      }
    }.onFailure { error ->
      appliedAutoEqFilter = null
      Log.w(TAG, "Unable to update AutoEQ filter", error)
    }
  }

  fun setPropertyString(
    property: String,
    value: String,
  ) {
    if (MpvConfigOverridePolicy.isOwnedByMpvConf(property)) return
    withCore(Unit) {
      if (property in AUDIO_SUBTITLE_TRACK_PROPERTIES && MPVLib.getPropertyString(property) == value) {
        return@withCore
      }
      if (property == "vid") {
        // Explicit selections supersede a lifecycle suspension. In particular, a user choosing
        // no video must not have the previously suspended track silently restored on return.
        suspendedVideoTrack = null
        deferredVideoSelectionGeneration = null
        if (!rendererOutputReady) {
          val selected = value.toIntOrNull()
          if (selected != null && selected > 0 && loadedGeneration == _state.value.generation) {
            suspendedVideoTrack = SuspendedVideoTrack(selected, _state.value.generation)
            return@withCore
          }
          if (value == "auto") {
            deferredVideoSelectionGeneration = _state.value.generation
            return@withCore
          }
        }
      }

      // Some shader-stack managers replace the whole list instead of using change-list/remove.
      // If that replacement drops Ambient, restore the base video scale before the next frame.
      if (property == "glsl-shaders" && activeAmbientShaderPaths.isNotEmpty() && !value.contains(AMBIENT_SHADER_PREFIX)) {
        applyAmbientRenderStateLocked(listOf("glsl-shaders" to value))
        activeAmbientShaderPaths.clear()
        return@withCore
      }
      // A preference update can race with a shader install. Enforce the composition boundary
      // under the same native lock, rather than trusting a blend value calculated before it.
      val spatialFilter = if (property == "af") desiredSpatialFilterLocked() else null
      val balanceFilter = if (property == "af") desiredBalanceFilterLocked() else null
      val autoEqFilter = if (property == "af") desiredAutoEqFilterLocked() else null
      val spatialLabel = spatialFilter?.substringBefore(':')
      val balanceLabel = balanceFilter?.substringBefore(':')
      val autoEqLabel = autoEqFilter?.substringBefore(':')
      val valueWithSessionFilters =
        if (property == "blend-subtitles" && isAmbientShaderActive) {
          "no"
        } else if (property == "af") {
          buildList {
            if (value.isNotBlank()) add(value)
            if (spatialFilter != null && !value.contains("$spatialLabel:")) add(spatialFilter)
            if (balanceFilter != null && !value.contains("$balanceLabel:")) add(balanceFilter)
            if (autoEqFilter != null && !value.contains("$autoEqLabel:")) add(autoEqFilter)
          }.joinToString(",")
        } else {
          value
        }
      MPVLib.setPropertyString(property, valueWithSessionFilters)
      if (property == "af") {
        appliedSpatialFilter = spatialFilter
        appliedBalanceFilter = balanceFilter
        appliedAutoEqFilter = autoEqFilter
        applySpatialAudioLocked()
      }
      when (property) {
        "user-agent" -> appliedUserAgent = value
        "http-header-fields" -> appliedHttpHeaderFields = value
      }
    }
  }

  fun grabThumbnail(dimension: Int): Bitmap? = withNativeRead(null) { MPVLib.grabThumbnail(dimension) }

  fun grabThumbnailFast(
    path: String,
    position: Double = 0.0,
    dimension: Int,
    useHwDec: Boolean = true,
  ): Bitmap? {
    // Fast thumbnails use their own native player. Holding stateLock while they decode a
    // network/keyframe-heavy source blocks every command sent to the active player, including
    // seek, pause and surface updates. Only snapshot core availability under the lock.
    if (!stateLock.withLock { initialized }) return null
    return MPVLib.grabThumbnailFast(path, position, dimension, useHwDec)
  }

  fun setThumbnailJavaVM(context: Context) {
    withNativeRead(Unit) { MPVLib.setThumbnailJavaVM(context.applicationContext) }
  }

  /**
   * Registers a network sidecar (for example an external subtitle) under this media generation.
   * Sidecars are released automatically on the next load, stop, shutdown, or core destruction.
   */
  fun registerAuxiliaryNetworkStream(
    connectionId: Long,
    filePath: String,
    fileSize: Long = -1L,
    mimeType: String = "application/octet-stream",
    expectedGeneration: Long? = null,
  ): String? =
    stateLock.withLock {
      if (!initialized || (expectedGeneration != null && _state.value.generation != expectedGeneration)) {
        return@withLock null
      }

      val proxy = NetworkStreamingProxy.getInstance()
      val streamId = "sidecar-${streamSequence.incrementAndGet()}"
      val uri =
        proxy.registerStream(
          streamId = streamId,
          connectionId = connectionId,
          filePath = filePath,
          fileSize = fileSize,
          mimeType = mimeType,
        )
      auxiliaryNetworkStreams[uri] = NetworkStreamRegistration(proxy = proxy, streamId = streamId)
      uri
    }

  fun unregisterAuxiliaryNetworkStream(uri: String) {
    val registration = stateLock.withLock { auxiliaryNetworkStreams.remove(uri) }
    registration?.let(::releaseNetworkStream)
  }

  override fun eventProperty(property: String) {
    propBoolean.emit(property, null)
    propString.emit(property, null)
    propDouble.emit(property, null)
    propFloat.emit(property, null)
    propLong.emit(property, null)
    propInt.emit(property, null)
    propNode.emit(property, null)
    if (property == "audio-params" || property == "audio-out-params") applySpatialAudioLocked()
    if (property in BUFFERING_STATUS_PROPERTIES) refreshBufferingState()
    observerSnapshot().forEach { observer -> runCatching { observer.eventProperty(property) } }
  }

  override fun eventProperty(
    property: String,
    value: Long,
  ) {
    if (shouldSuppressTimelineUpdate(property)) {
      propLong.emit(property, null)
      propInt.emit(property, null)
      return
    }
    if (property == "time-pos" && _state.value.paused == false && _state.value.phase.let { it == PlaybackPhase.READY || it == PlaybackPhase.BACKGROUND }) {
      val isAudio = _state.value.currentItem?.isDefinitelyAudioOnly() == true
      val isSeeking = propBoolean["seeking"].value == true
      if (isAudio && !isSeeking) {
        val lastPos = propLong["time-pos"].value
        if (lastPos != null && value < lastPos && (lastPos - value) <= 1L) {
          return
        }
      }
    }
    propLong.emit(property, value)
    propInt.emit(property, value.toInt())
    observerSnapshot().forEach { observer -> runCatching { observer.eventProperty(property, value) } }
  }

  override fun eventProperty(
    property: String,
    value: Boolean,
  ) {
    val effectiveValue =
      if (property == "pause" && _state.value.phase == PlaybackPhase.LOADING) _state.value.paused else value
    if (property == "pause") updateState { it.copy(paused = effectiveValue) }
    propBoolean.emit(property, effectiveValue)
    if (property in BUFFERING_STATUS_PROPERTIES) refreshBufferingState()
    observerSnapshot().forEach { observer -> runCatching { observer.eventProperty(property, effectiveValue) } }
  }

  override fun eventProperty(
    property: String,
    value: String,
  ) {
    propString.emit(property, value)
    observerSnapshot().forEach { observer -> runCatching { observer.eventProperty(property, value) } }
  }

  override fun eventProperty(
    property: String,
    value: Double,
  ) {
    if (shouldSuppressTimelineUpdate(property)) {
      propDouble.emit(property, null)
      propFloat.emit(property, null)
      return
    }
    if (property == "time-pos" && _state.value.paused == false && _state.value.phase.let { it == PlaybackPhase.READY || it == PlaybackPhase.BACKGROUND }) {
      val isAudio = _state.value.currentItem?.isDefinitelyAudioOnly() == true
      val isSeeking = propBoolean["seeking"].value == true
      if (isAudio && !isSeeking) {
        val lastPos = propDouble["time-pos"].value
        if (lastPos != null && value < lastPos && (lastPos - value) < 0.25) {
          return
        }
      }
    }
    propDouble.emit(property, value)
    propFloat.emit(property, value.toFloat())
    observerSnapshot().forEach { observer -> runCatching { observer.eventProperty(property, value) } }
  }

  override fun eventProperty(
    property: String,
    value: MPVNode,
  ) {
    propNode.emit(property, value)
    if (property == "audio-params" || property == "audio-out-params") applySpatialAudioLocked()
    observerSnapshot().forEach { observer -> runCatching { observer.eventProperty(property, value) } }
  }

  override fun event(
    eventId: Int,
    data: MPVNode,
  ) {
    var sendStopCommand = false
    val shouldForward =
      nativeLifecycleLock.read {
        stateLock.withLock {
          when (eventId) {
            MPVLib.MpvEvent.MPV_EVENT_START_FILE -> {
              // loadfile 'replace' commands can coalesce inside one mpv dispatch batch, in which case
              // mpv only ever starts the newest target and emits a single START_FILE for it. Any
              // per-load FIFO desyncs permanently on that skip, so the started file is always
              // attributed to the latest requested generation.
              if (_state.value.phase != PlaybackPhase.STOPPING) {
                updateState { it.copy(phase = PlaybackPhase.LOADING, activeGeneration = it.generation) }
                applySpatialAudioLocked()
              }
              if (supersededStopGeneration != 0L && _state.value.generation > supersededStopGeneration) {
                // libmpv normally delivers the old STOP END_FILE before START_FILE for the replacement.
                // Once the new file has started, do not let this marker affect a later genuine stop.
                supersededStopGeneration = 0L
              }
              true
            }
            MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
              val current = _state.value
              if (current.phase == PlaybackPhase.STOPPING) {
                sendStopCommand = true
                return@withLock true
              }
              if (bitPerfectActive) {
                // Never let a stale libmpv load unpause or hijack audio while Bit-Perfect owns output.
                runCatching { MPVLib.setPropertyBoolean("pause", true) }
                sendStopCommand = true
                return@withLock false
              }
            supersededStopGeneration = 0L
            loadedGeneration = current.generation
            pendingEofSeekGeneration = null
            loadedPlaybackItem = current.currentItem
            loadedAudiobookEnded = false
            loadedAudiobookDurationMs = ((MPVLib.getPropertyDouble("duration") ?: 0.0) * 1000).toLong().coerceAtLeast(0)
            current.currentItem?.let { item ->
              AudiobookPlayback.onFileLoaded(item, current.generation)
              val rawPath = item.originalUri.ifBlank { item.playableUri }
              val path = if (rawPath.startsWith("file://")) rawPath.removePrefix("file://") else rawPath
              if (path.isNotBlank() && !path.contains("secure_media")) {
                val title = item.title?.takeIf { it.isNotBlank() } ?: path.substringAfterLast('/')
                val durationMs = loadedAudiobookDurationMs.takeIf { it > 0 } ?: ((item.durationSeconds ?: 0) * 1000L)
                nativeEvents.launch(Dispatchers.IO) {
                  runCatching {
                    app.video.player.utils.history.RecentlyPlayedOps.addRecentlyPlayed(
                      filePath = path,
                      fileName = title,
                      videoTitle = item.title,
                      duration = durationMs,
                      width = item.videoWidth,
                      height = item.videoHeight,
                      launchSource = "session",
                      artworkUrl = item.artworkUri,
                    )
                  }
                }
              }
            }
            val restoringPosition = pendingPositionRestoreGeneration == current.generation
            val appliedPaused = restoringPosition || desiredPaused
            // Track/decoder replacement is now complete. Apply the latest user/service intent
            // once instead of allowing pause writes to race the load operation. Saved-position
            // loads stay paused until PlayerActivity finishes the database lookup and seek.
            MPVLib.setPropertyBoolean("pause", appliedPaused)
            // A Surface can disappear while loadfile/yt-dlp is still selecting tracks. Keep the
            // new file audio-only until a renderer exists; never reuse the outgoing file's id.
            if (!rendererOutputReady || !current.surfaceAttached) suspendVideoTrackLocked()
            // FILE_LOADED and native renderer activation can arrive in either order. JNI surface
            // attachment alone is not readiness: selecting video before wid/vo are active can
            // make MediaCodec drop the track. Also cover a Surface lost during an in-flight load.
            if (current.currentItem?.videoSelection() == PlaybackVideoSelection.IMMEDIATE &&
              suspendedVideoTrack == null
            ) {
              val selectedVideoTrack = MPVLib.getPropertyString("vid")?.toIntOrNull()
              if (selectedVideoTrack == null || selectedVideoTrack <= 0) {
                deferredVideoSelectionGeneration = current.generation
              }
            }
            updateState {
              it.copy(
                phase =
                  if (restoringPosition) {
                    PlaybackPhase.LOADING
                  } else if (it.phase == PlaybackPhase.BACKGROUND) {
                    PlaybackPhase.BACKGROUND
                  } else {
                    PlaybackPhase.READY
                  },
                activeGeneration = it.generation,
                paused = appliedPaused,
                error = null,
              )
            }
            propBoolean.emit("pause", appliedPaused)
            restoreSuspendedVideoTrackLocked()
            applyDeferredVideoSelectionLocked()
            applySpatialAudioLocked()
            refreshBufferingState()
            true
          }
          MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
            if (bitPerfectActive) {
              runCatching { MPVLib.setPropertyBoolean("pause", true) }
              return@withLock false
            }
            val current = _state.value
            if (pendingEofSeekGeneration == current.generation && loadedGeneration == current.generation &&
              (current.phase == PlaybackPhase.READY || current.phase == PlaybackPhase.BACKGROUND)
            ) {
              MPVLib.setPropertyBoolean("pause", desiredPaused)
              updateState { it.copy(paused = desiredPaused) }
              propBoolean.emit("pause", desiredPaused)
            }
            pendingEofSeekGeneration = null
            applySpatialAudioLocked()
            if (_state.value.phase != PlaybackPhase.STOPPING) {
              schedulePlaybackTransitionAudioGuardRestoreLocked(PLAYBACK_TRANSITION_AUDIO_RESTORE_DELAY_MS)
            }
            refreshBufferingState()
            true
          }
          MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
            if (bitPerfectActive) {
              return@withLock false
            }
            pendingEofSeekGeneration = null
            val current = _state.value
            val reason = parseEndFileReason(data)
            if (
              supersededStopGeneration != 0L &&
              current.activeGeneration == 0L &&
              reason in setOf(EndFileReason.STOP, EndFileReason.QUIT)
            ) {
              PlaybackPerformanceTrace.mark(
                "SUPERSEDED_STOP_END_FILE",
                "generation=$supersededStopGeneration,reason=${reason.name}",
              )
              supersededStopGeneration = 0L
              return@withLock false
            }
            if (current.phase == PlaybackPhase.STOPPING) {
              if (reason == EndFileReason.REDIRECT) {
                sendStopCommand = true
              } else {
                finalizeStopLocked()
              }
              return@withLock true
            }
            if (current.activeGeneration == current.generation) {
              if (reason == EndFileReason.EOF) AudiobookPlayback.capture(reachedEnd = true)
              if (reason == EndFileReason.REDIRECT && loadedGeneration != current.generation) {
                // Redirects emit END_FILE before mpv starts the resolved target. Preserve LOADING;
                // the following START_FILE belongs to the same app-level generation.
                updateState { it.copy(activeGeneration = 0L) }
              } else {
                val failedBeforeReady = loadedGeneration != current.generation
                val isFailure =
                  reason == EndFileReason.ERROR ||
                    (failedBeforeReady && reason !in setOf(EndFileReason.STOP, EndFileReason.QUIT))
                val error =
                  if (isFailure) {
                    parseEndFileError(data)
                      ?: "Playback ended before the media became ready (${reason.name.lowercase()})"
                  } else {
                    null
                  }
                if (isFailure) {
                  Log.w(
                    TAG,
                    "Load generation ${current.generation} failed before FILE_LOADED: $error; " +
                      "event=${runCatching { data.toJson() }.getOrDefault("unavailable")}",
                  )
                }
                app.video.player.audio.BitPerfectFlightRecorder.record(
                  "session:end_file gen=${current.generation} reason=${reason.name.lowercase()} fail=$isFailure err=${error.orEmpty().take(80)}",
                  syncToDisk = false,
                )
                updateState {
                  it.copy(
                    phase = if (isFailure) PlaybackPhase.ERROR else PlaybackPhase.IDLE,
                    activeGeneration = 0L,
                    paused = true,
                    error = error,
                  )
                }
                propBoolean.emit("pause", true)
                clearTimelinePropertiesLocked()
              }
            }
            true
          }
          MPVLib.MpvEvent.MPV_EVENT_SHUTDOWN -> {
            activeUserScriptsKey = null
            loadedPlaybackItem = null
            releaseActiveNetworkStream()
            releaseAuxiliaryNetworkStreams()
            suspendedVideoTrack = null
            rendererOutputReady = false
            deferredVideoSelectionGeneration = null
            desiredPaused = true
            loadedGeneration = 0L
            pendingEofSeekGeneration = null
            defaultUserAgent = null
            defaultRequestHeaders = emptyMap()
            appliedUserAgent = null
            pendingPositionRestoreGeneration = 0L
            pendingPositionRestoreOverride = null
            initialPositionGeneration = 0L
            pendingStopClearQueue = false
            supersededStopGeneration = 0L
            clearPlaybackTransitionAudioGuardLocked(restoreMute = false)
            resetAmbientShaderTrackingLocked()
            initialized = false
            nativeCoreReady = false
            clearTimelinePropertiesLocked()
            updateState { it.copy(phase = PlaybackPhase.UNINITIALIZED, surfaceAttached = false, paused = true) }
            true
          }
          else -> true
        }
        }.also {
          if (sendStopCommand && nativeCoreReady) {
            runCatching { MPVLib.command("stop") }
          }
        }
      }

    if (shouldForward) {
      observerSnapshot().forEach { observer -> runCatching { observer.event(eventId, data) } }
    }
  }

  /**
   * Sample the active native file under the session lock instead of combining cached properties
   * from different loads in Compose. core-idle/seeking also cover decoder and renderer restarts;
   * only paused-for-cache establishes that playback is actually waiting for buffered media.
   */
  private fun refreshBufferingState() {
    if (bitPerfectActive) {
      updateState { it.copy(bufferingReason = null) }
      return
    }
    nativeLifecycleLock.read {
      stateLock.withLock {
      val current = _state.value
      val loadedItem = loadedPlaybackItem
      val canBuffer =
        initialized &&
          current.phase in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND) &&
          current.activeGeneration == current.generation &&
          loadedGeneration == current.generation &&
          loadedItem != null &&
          loadedItem.stableId == current.currentItem?.stableId &&
          loadedItem.playableUri == current.currentItem.playableUri &&
          !current.paused
      // Cheap flag reads first; the network check only runs while something is actually waiting.
      val waiting =
        when {
          !canBuffer -> null
          MPVLib.getPropertyBoolean("paused-for-cache") == true -> BufferingReason.CACHE
          MPVLib.getPropertyBoolean("seeking") == true -> BufferingReason.SEEKING
          else -> null
        }
      val reason =
        waiting?.takeIf { MPVLib.getPropertyBoolean("eof-reached") != true && activeFileUsesNetworkLocked() }
      if (reason == BufferingReason.CACHE) {
        // Never label a new stall with a previous file's cached fill values.
        propInt.emit("cache-buffering-state", MPVLib.getPropertyInt("cache-buffering-state"))
        propDouble.emit("demuxer-cache-duration", MPVLib.getPropertyDouble("demuxer-cache-duration"))
      }
      updateState { it.copy(bufferingReason = reason) }
    }
    }
  }

  internal fun isActiveItemNetworkStream(): Boolean {
    val item = _state.value.currentItem
    if (item?.stableId?.startsWith("youtube:") == true || item?.networkSource != null) return true
    if (item?.originalUri?.requiresStreamingOptions() == true) return true
    return withReadyCore(false) { activeFileUsesNetworkLocked() }
  }

  private fun activeFileUsesNetworkLocked(): Boolean {
    // Inspect the source mpv is actually playing: a downloaded URL is local, while SMB and HLS
    // streams can arrive through an HTTP loopback proxy. Do not infer this from the
    // original URL or an external network subtitle/audio track.
    val path = MPVLib.getPropertyString("path") ?: return false
    val scheme = path.substringBefore("://", missingDelimiterValue = "").lowercase()
    if (scheme.isEmpty() || scheme in setOf("file", "content", "fd", "archive", "memory", "hex")) return false
    return path.requiresStreamingOptions() || MPVLib.getPropertyBoolean("demuxer-via-network") == true
  }

  private fun shouldSuppressTimelineUpdate(property: String): Boolean =
    property in TIMELINE_PROPERTIES && _state.value.phase == PlaybackPhase.LOADING

  private fun clearTimelinePropertiesLocked() {
    TIMELINE_PROPERTIES.forEach { property ->
      propInt.emit(property, null)
      propLong.emit(property, null)
      propDouble.emit(property, null)
      propFloat.emit(property, null)
    }
  }

  private fun publishTimelinePropertiesLocked() {
    TIMELINE_PROPERTIES.forEach { property ->
      val value =
        if (bitPerfectActive) {
          when (property) {
            "time-pos" -> bitPerfectPositionSec
            "duration" -> bitPerfectDurationSec
            "time-remaining" -> bitPerfectDurationSec?.let { (it - bitPerfectPositionSec).coerceAtLeast(0.0) }
            else -> null
          }
        } else {
          MPVLib.getPropertyDouble(property)
        }
      propInt.emit(property, value?.toInt())
      propLong.emit(property, value?.toLong())
      propDouble.emit(property, value)
      propFloat.emit(property, value?.toFloat())
      observerSnapshot().forEach { observer ->
        runCatching {
          if (value == null) observer.eventProperty(property) else observer.eventProperty(property, value)
        }
      }
    }
  }

  private fun parseEndFileReason(data: MPVNode): EndFileReason {
    val reasonNode = data["reason"]
    return reasonNode?.asString()?.lowercase()?.let { reason ->
      when (reason) {
        "eof" -> EndFileReason.EOF
        "stop" -> EndFileReason.STOP
        "quit" -> EndFileReason.QUIT
        "error" -> EndFileReason.ERROR
        "redirect" -> EndFileReason.REDIRECT
        else -> EndFileReason.UNKNOWN
      }
    } ?: when (reasonNode?.asInt()?.toInt()) {
      0 -> EndFileReason.EOF
      2 -> EndFileReason.STOP
      3 -> EndFileReason.QUIT
      4 -> EndFileReason.ERROR
      5 -> EndFileReason.REDIRECT
      else -> EndFileReason.UNKNOWN
    }
  }

  /** Only a matching END_FILE reason=eof may drive repeat, queue advance, or close-after-end. */
  internal fun isNaturalEndFile(data: MPVNode): Boolean = parseEndFileReason(data) == EndFileReason.EOF

  internal fun isErrorEndFile(data: MPVNode): Boolean = parseEndFileReason(data) == EndFileReason.ERROR

  private fun parseEndFileError(data: MPVNode): String? =
    sequenceOf(data["error"], data["file_error"])
      .mapNotNull { node -> node?.asString() ?: node?.asInt()?.toString() }
      .firstOrNull { value -> value.isNotBlank() && value != "0" }

  /**
   * Mutes only decoder/output transitions. This can span stop -> next load, which guarantees
   * that an Android AudioTrack cannot drain a stale tail after quit and that the
   * first audible samples of a new file are from its settled timeline/track state.
   */
  private fun beginPlaybackTransitionAudioGuardLocked(canRestore: Boolean) {
    if (playbackTransitionAudioGuardPreviousMute == null) {
      playbackTransitionAudioGuardPreviousMute = MPVLib.getPropertyBoolean("mute") ?: false
    }
    runCatching { MPVLib.setPropertyBoolean("mute", true) }
    playbackTransitionAudioGuardCanRestore = canRestore
    playbackTransitionAudioGuardToken++
  }

  private fun schedulePlaybackTransitionAudioGuardRestoreLocked(delayMs: Long) {
    if (playbackTransitionAudioGuardPreviousMute == null || !playbackTransitionAudioGuardCanRestore) return
    val token = ++playbackTransitionAudioGuardToken
    playbackTransitionAudioGuardHandler.postDelayed(
      {
        nativeLifecycleLock.read {
          stateLock.withLock {
            if (!initialized || token != playbackTransitionAudioGuardToken) return@withLock
            clearPlaybackTransitionAudioGuardLocked(restoreMute = true)
          }
        }
      },
      delayMs,
    )
  }

  private fun clearPlaybackTransitionAudioGuardLocked(restoreMute: Boolean) {
    val previousMute = playbackTransitionAudioGuardPreviousMute
    playbackTransitionAudioGuardPreviousMute = null
    playbackTransitionAudioGuardCanRestore = false
    playbackTransitionAudioGuardToken++
    if (restoreMute && initialized && previousMute != null) {
      runCatching { MPVLib.setPropertyBoolean("mute", previousMute) }
    }
  }

  /** Read one coherent geometry snapshot; never guess a 16:9 frame during a file transition. */
  internal fun ambientGeometry(): AmbientGeometry? = withReadyCore(null) {
    if ((MPVLib.getPropertyInt("video-params/w") ?: 0) <= 0) return@withReadyCore null
    val aspect = VideoAspectGeometry.currentEffectiveDisplayAspect() ?: return@withReadyCore null
    AmbientGeometry.calculate(
      width = MPVLib.getPropertyInt("osd-width") ?: 0,
      height = MPVLib.getPropertyInt("osd-height") ?: 0,
      aspect = aspect,
      panscan = MPVLib.getPropertyDouble("panscan") ?: 0.0,
      zoom = getPropertyDouble("video-zoom") ?: 0.0,
      panX = getPropertyDouble("video-pan-x") ?: 0.0,
      panY = getPropertyDouble("video-pan-y") ?: 0.0,
      alignX = MPVLib.getPropertyDouble("video-align-x") ?: 0.0,
      alignY = MPVLib.getPropertyDouble("video-align-y") ?: 0.0,
      recenter = MPVLib.getPropertyBoolean("video-recenter") ?: false,
    )
  }

  /** Shader, canvas and subtitle policy change together, without an intermediate stretched frame. */
  internal fun installAmbientShader(path: String, geometry: AmbientGeometry, generation: Long): Boolean =
    withReadyCore(false) {
      if (_state.value.generation != generation || !geometry.hasBars ||
        MpvConfigOverridePolicy.ownsAny(MpvConfigControlledFeatures.AMBIENT) ||
        ambientGeometry() != geometry
      ) return@withReadyCore false
      val shaderOptions = activeAmbientShaderPaths.map { "glsl-shaders-remove" to it } +
        ("glsl-shaders-append" to path)
      applyAmbientRenderStateLocked(shaderOptions, geometry.canvasScaleX, geometry.canvasScaleY, true)
      desiredAmbientScaleX = geometry.canvasScaleX
      desiredAmbientScaleY = geometry.canvasScaleY
      activeAmbientShaderPaths.clear()
      activeAmbientShaderPaths += path
      true
    }

  internal fun clearAmbientShader(): Boolean = withCore(true) {
    clearAmbientShadersLocked(resetDesired = true)
  }

  private fun handleAmbientShaderCommandLocked(command: Array<out String>): Boolean {
    if (command.size < 3 || command[0] != "change-list" || command[1] != "glsl-shaders") return false

    val action = command[2]
    if (action == "clr") {
      if (activeAmbientShaderPaths.isEmpty()) {
        MPVLib.command(*command)
      } else {
        applyAmbientRenderStateLocked(listOf("glsl-shaders-clr" to ""))
      }
      activeAmbientShaderPaths.clear()
      return true
    }

    val path = command.getOrNull(3) ?: return false
    val isAmbient = isAmbientShaderPath(path)

    if (action == "set" && !isAmbient && activeAmbientShaderPaths.isNotEmpty()) {
      applyAmbientRenderStateLocked(listOf("glsl-shaders" to path))
      activeAmbientShaderPaths.clear()
      return true
    }
    if (!isAmbient) return false

    when (action) {
      "remove" -> {
        if (path !in activeAmbientShaderPaths) {
          MPVLib.command(*command)
          return true
        }
        applyAmbientRenderStateLocked(listOf("glsl-shaders-remove" to path))
        activeAmbientShaderPaths.remove(path)
      }
      "append", "add", "pre", "set" -> {
        // New installs use installAmbientShader with a media generation and geometry snapshot.
        // Generic stack reordering may only move the currently installed program.
        if (path !in activeAmbientShaderPaths) return true

        val shaderOptions = buildList {
          activeAmbientShaderPaths.forEach { oldPath -> add("glsl-shaders-remove" to oldPath) }
          add((if (action == "set") "glsl-shaders" else "glsl-shaders-$action") to path)
        }
        applyAmbientRenderStateLocked(shaderOptions, desiredAmbientScaleX, desiredAmbientScaleY, true)
        activeAmbientShaderPaths.clear()
        activeAmbientShaderPaths += path
      }
      else -> return false
    }
    return true
  }

  private fun isAmbientShaderPath(path: String): Boolean {
    val fileName = path.substringAfterLast('/').substringAfterLast('\\')
    return fileName.startsWith(AMBIENT_SHADER_PREFIX) && fileName.endsWith(AMBIENT_SHADER_SUFFIX)
  }

  private fun clearAmbientShadersLocked(resetDesired: Boolean): Boolean {
    if (activeAmbientShaderPaths.isNotEmpty() || isAmbientShaderActive) {
      try {
        applyAmbientRenderStateLocked(activeAmbientShaderPaths.map { path -> "glsl-shaders-remove" to path })
      } catch (error: Exception) {
        Log.w(TAG, "Failed to clear Ambient render state", error)
        return false
      }
    }
    activeAmbientShaderPaths.clear()
    if (resetDesired) {
      desiredAmbientScaleX = 1.0
      desiredAmbientScaleY = 1.0
    }
    return true
  }

  private fun applyAmbientRenderStateLocked(
    shaderOptions: List<Pair<String, String>>,
    scaleX: Double = 1.0,
    scaleY: Double = 1.0,
    ambientActive: Boolean = false,
  ) {
    val transform = ambientVideoTransform ?: if (ambientActive) {
      ambientTransformProperties.associateWith { MPVLib.getPropertyDouble(it) ?: 0.0 }.toMutableMap()
    } else null
    val options = buildList {
      if (!MpvConfigOverridePolicy.isOwnedByMpvConf("glsl-shaders")) addAll(shaderOptions)
      if (!MpvConfigOverridePolicy.isOwnedByMpvConf("video-scale-x")) add("video-scale-x" to scaleX.toString())
      if (!MpvConfigOverridePolicy.isOwnedByMpvConf("video-scale-y")) add("video-scale-y" to scaleY.toString())
      transform?.forEach { (name, value) ->
        if (!MpvConfigOverridePolicy.isOwnedByMpvConf(name)) {
          add(name to if (ambientActive) "0" else value.toString())
        }
      }
      if (!MpvConfigOverridePolicy.isOwnedByMpvConf("blend-subtitles")) {
        add("blend-subtitles" to subtitleBlendMode(ambientActive))
      }
    }
    if (options.isEmpty()) return
    val config = options.joinToString("\n") { (name, value) ->
      require(value.none { it == '\n' || it == '\r' || it == '\u0000' })
      "$name=%${value.toByteArray(Charsets.UTF_8).size}%$value"
    }
    MPVLib.command("load-config-file", "memory://$config")
    ambientVideoTransform = transform.takeIf { ambientActive }
    isAmbientShaderActive = ambientActive
  }

  private fun resetAmbientShaderTrackingLocked() {
    ambientVideoTransform = null
    isAmbientShaderActive = false
    activeAmbientShaderPaths.clear()
    desiredAmbientScaleX = 1.0
    desiredAmbientScaleY = 1.0
  }

  /**
   * Selects video for a load that started before its Surface existed, once the file has loaded and
   * the renderer is ready. These can arrive in either order, including while a saved-position
   * restore keeps the phase at LOADING; missing one leaves audio playing over a black screen.
   */
  private fun applyDeferredVideoSelectionLocked() {
    val current = _state.value
    if (deferredVideoSelectionGeneration != current.generation) return
    if (current.currentItem?.preferAudioMode == true) return
    if (!rendererOutputReady || !current.surfaceAttached || loadedGeneration != current.generation) return
    restoreVideoTrackFromAudioModeLocked(current.generation)
    deferredVideoSelectionGeneration = null
  }

  private fun syncVideoKeyframeAfterTrackEnableLocked() {
    val current = _state.value
    val pos = MPVLib.getPropertyDouble("time-pos") ?: return
    val duration = MPVLib.getPropertyDouble("duration") ?: return
    if (!pos.isFinite() || pos <= 0.5 || !duration.isFinite() || duration <= 0.0) return
    val hasExternalAudio = !current.currentItem?.externalAudioUrl.isNullOrBlank()
    val flags = if (hasExternalAudio) "absolute+exact" else "absolute+keyframes"
    MPVLib.command("seek", String.format(java.util.Locale.US, "%.3f", pos), flags)
  }

  private fun restoreVideoTrackFromAudioModeLocked(expectedGeneration: Long) {
    val restoreVid = audioModeSuspendedVideoTrack
    audioModeSuspendedVideoTrack = null
    if (restoreVid != null && restoreVid > 0) {
      MPVLib.setPropertyInt("vid", restoreVid)
    } else {
      MPVLib.setPropertyString("vid", "auto")
    }
    if (pendingAudioToVideoKeyframeSyncGeneration == expectedGeneration ||
      loadedGeneration == expectedGeneration
    ) {
      pendingAudioToVideoKeyframeSyncGeneration = null
      syncVideoKeyframeAfterTrackEnableLocked()
    }
  }

  /** Synchronous property writes plus readback confirm deselection before any vo/wid update. */
  private fun suspendVideoTrackLocked() {
    val current = _state.value
    val selected = MPVLib.getPropertyString("vid")?.toIntOrNull()
    if (selected != null && selected > 0) {
      if (loadedGeneration == current.generation) {
        suspendedVideoTrack = SuspendedVideoTrack(selected, current.generation)
      } else if (current.currentItem?.videoSelection() == PlaybackVideoSelection.IMMEDIATE) {
        deferredVideoSelectionGeneration = current.generation
      }
    }
    MPVLib.setPropertyString("vid", "no")
    check(MPVLib.getPropertyString("vid") == "no") {
      "Video must be disabled before changing the Android output"
    }
    Log.d(TAG, "Video suspended before Surface change: generation=${current.generation}, " +
      "savedVid=${suspendedVideoTrack?.id}, vid=no")
  }

  private fun restoreSuspendedVideoTrackLocked() {
    val suspended = suspendedVideoTrack ?: return
    val current = _state.value
    if (current.currentItem?.preferAudioMode == true) return
    if (suspended.generation != current.generation) {
      suspendedVideoTrack = null
      return
    }
    if (!rendererOutputReady || !current.surfaceAttached || loadedGeneration != current.generation ||
      current.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
    ) return

    runCatching {
      MPVLib.setPropertyInt("vid", suspended.id)
      // The JNI setter logs native failures rather than throwing; do not discard the saved
      // selection until the core confirms it. A later renderer/foreground callback can retry.
      check(MPVLib.getPropertyString("vid")?.toIntOrNull() == suspended.id)
    }
      .onSuccess {
        suspendedVideoTrack = null
        deferredVideoSelectionGeneration = null
        // Re-enabling vid mid-GOP leaves inter-frame decoders (VP9/H264) black until the next
        // keyframe (~5s). Sync cleanly to a keyframe so the video frame draws immediately.
        syncVideoKeyframeAfterTrackEnableLocked()
        Log.d(TAG, "Restored video track ${suspended.id} after Surface reattachment")
      }.onFailure { error ->
        Log.w(TAG, "Failed to restore video track ${suspended.id} after Surface reattachment", error)
      }
  }

  /**
   * Cookie, TLS, cache and reconnect settings. Only libmpv's network protocols read them, and they
   * are all runtime properties, so they are applied on the first item that actually opens over the
   * network instead of on every core init. A local file never pays for them.
   */
  private fun applyStreamingOptionsLocked(playableUri: String) {
    if (!playableUri.requiresStreamingOptions()) return
    val context = applicationContext ?: return
    val viaLoopbackProxy = playableUri.startsWith("http://127.0.0.1:")

    if (!streamingOptionsApplied) {
      streamingOptionsApplied = true

      // Use adaptive HLS bitrate selection to avoid forcing the heaviest stream profile.
      // This reduces thermal load and helps prevent jitter/rebuffering on long sessions.
      setPropertyString("hls-bitrate", "no")
      setPropertyString("cookies", "yes")
      setPropertyString("cookies-file", AndroidCookieJar.playbackCookieFile(context).absolutePath)
      setPropertyString("cache", "auto")
      setPropertyString("cache-pause", "yes")
      setPropertyString("demuxer-seekable-cache", "yes")
      val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
      val isLowRam = am?.isLowRamDevice == true
      val demuxerCache = if (isLowRam) "32MiB" else "64MiB"
      val demuxerBackCache = if (isLowRam) "16MiB" else "32MiB"
      setPropertyString("demuxer-max-bytes", demuxerCache)
      setPropertyString("demuxer-max-back-bytes", demuxerBackCache)
      setPropertyString("tls-verify", "yes")
      ensureCaCertificateBundle(context)?.let { caBundle ->
        setPropertyString("tls-ca-file", caBundle.absolutePath)
      }
      // Recover boundedly from transient HTTP/TLS disconnects, including non-seekable live inputs.
      // Do not use reconnect_at_eof globally: a legitimate VOD EOF must still finish normally.
      setPropertyString(
        "demuxer-lavf-o",
        "http_persistent=0,reconnect=1,reconnect_on_network_error=1,reconnect_streamed=1," +
          "reconnect_delay_max=5,reconnect_max_retries=5,reconnect_delay_total_max=20",
      )
      Log.d(TAG, "Applied streaming options for the first network item of this core")
    }

    // demuxer-lavf-o only reaches demuxer-internal opens (HLS/DASH segments). The primary http(s)
    // URL is opened by stream_lavf, which reads stream-lavf-o; without it a dropped connection or
    // one failed seek-reopen permanently stalls network playback (endless buffering). Persistent
    // connections are pointless against the loopback proxies, which close every response.
    if (appliedStreamLavfLoopback != viaLoopbackProxy) {
      appliedStreamLavfLoopback = viaLoopbackProxy
      setPropertyString(
        "stream-lavf-o",
        (if (viaLoopbackProxy) "http_persistent=0," else "") +
          "reconnect=1,reconnect_on_network_error=1,reconnect_on_http_error=5xx," +
          "reconnect_streamed=1,reconnect_delay_max=5,reconnect_max_retries=5,reconnect_delay_total_max=20",
      )
    }
  }

  private fun ensureCaCertificateBundle(context: Context): File? {
    val bundleFile = File(context.filesDir, "cacert.pem")
    if (bundleFile.isFile && bundleFile.length() > 4_096L) return bundleFile
    return runCatching {
      val tmf =
        javax.net.ssl.TrustManagerFactory.getInstance(
          javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm(),
        )
      tmf.init(null as java.security.KeyStore?)
      val x509 = tmf.trustManagers.filterIsInstance<javax.net.ssl.X509TrustManager>().firstOrNull()
        ?: return@runCatching null
      val tmpFile = File(context.filesDir, "cacert.pem.tmp")
      tmpFile.bufferedWriter(Charsets.US_ASCII).use { writer ->
        for (cert in x509.acceptedIssuers) {
          val encoded = android.util.Base64.encodeToString(cert.encoded, android.util.Base64.NO_WRAP)
          writer.appendLine("-----BEGIN CERTIFICATE-----")
          var i = 0
          while (i < encoded.length) {
            val end = minOf(i + 64, encoded.length)
            writer.appendLine(encoded.substring(i, end))
            i = end
          }
          writer.appendLine("-----END CERTIFICATE-----")
        }
      }
      if (tmpFile.length() > 0L) {
        tmpFile.renameTo(bundleFile)
        bundleFile
      } else {
        tmpFile.delete()
        null
      }
    }.onFailure { error ->
      Log.w(TAG, "Failed to export Android CA certificates for libmpv TLS", error)
    }.getOrNull()
  }

  private fun String.requiresStreamingOptions(): Boolean {
    val scheme = substringBefore("://", missingDelimiterValue = "").lowercase()
    if (scheme.isEmpty()) return false
    return scheme in STREAMING_OPTION_SCHEMES
  }

  private fun resolvePlayableUri(item: PlaybackItem): ResolvedPlayable {
    if (app.video.player.domain.archive.ZipArchiveMedia.isPlaybackUri(item.originalUri)) {
      val context = applicationContext ?: error("Application context is unavailable for ZIP playback")
      val archive = app.video.player.domain.archive.ZipArchiveMedia.openPlayback(context, item.originalUri)
      return ResolvedPlayable(
        archive.uri,
        archive.descriptor?.let { descriptor ->
          NetworkStreamRegistration(streamId = "archive-${streamSequence.incrementAndGet()}", archiveDescriptor = descriptor)
        },
      )
    }
    val xtreamReference = XtreamPlaybackUri.parse(item.playableUri)
    if (xtreamReference != null) {
      val proxy = XtreamStreamingProxy.getInstance()
      val streamId = "xtream-${streamSequence.incrementAndGet()}"
      val uri =
        proxy.registerStream(
          streamId = streamId,
          reference = xtreamReference,
          headers = item.headers,
          mimeType = item.mimeType ?: "application/octet-stream",
        )
      return ResolvedPlayable(uri, NetworkStreamRegistration(xtreamProxy = proxy, streamId = streamId))
    }

    val reference =
      NetworkPlaybackUri.parse(item.playableUri)
        ?: item.networkSource?.let { source ->
          NetworkPlaybackUri.parse(NetworkPlaybackUri.create(source.connectionId, source.relativePath))
        }
    if (reference != null) {
      val proxy = NetworkStreamingProxy.getInstance()
      val streamId = "playback-${streamSequence.incrementAndGet()}"
      val listedSource = item.networkSource?.takeIf {
        it.connectionId == reference.connectionId && it.relativePath == reference.path.value
      }
      val uri =
        proxy.registerStream(
          streamId = streamId,
          connectionId = reference.connectionId,
          filePath = reference.path.value,
          fileSize = listedSource?.fileSize ?: -1L,
          mimeType = item.mimeType ?: "application/octet-stream",
        )
      return ResolvedPlayable(uri, NetworkStreamRegistration(proxy = proxy, streamId = streamId))
    }

    // fd:// descriptors are single-use: mpv consumes and closes them on their first load. Replays
    // of queue items or persisted sessions must re-open a fresh descriptor from the content URI.
    if (item.playableUri.startsWith("fd://") && item.originalUri.startsWith("content://")) {
      val context = applicationContext ?: error("Application context is unavailable for content URI playback")
      val refreshedUri =
        Uri.parse(item.originalUri).openContentFd(context)
          ?: error("Unable to reopen content URI for playback")
      return ResolvedPlayable(refreshedUri)
    }

    if (!item.playableUri.startsWith("content://")) return ResolvedPlayable(item.playableUri)
    val context = applicationContext ?: return ResolvedPlayable(item.playableUri)
    return ResolvedPlayable(Uri.parse(item.playableUri).openContentFd(context) ?: item.playableUri)
  }

  private fun releaseActiveNetworkStream() {
    val registration = stateLock.withLock { activeNetworkStream.also { activeNetworkStream = null } }
    registration?.let(::releaseNetworkStream)
  }

  private fun releaseActiveNetworkStreamLocked() {
    val registration = activeNetworkStream
    activeNetworkStream = null
    registration?.let(::releaseNetworkStream)
  }

  private fun releaseAuxiliaryNetworkStreams() {
    val registrations =
      stateLock.withLock {
        auxiliaryNetworkStreams.values.toList().also { auxiliaryNetworkStreams.clear() }
      }
    registrations.forEach(::releaseNetworkStream)
  }

  private fun releaseAuxiliaryNetworkStreamsLocked() {
    val registrations = auxiliaryNetworkStreams.values.toList()
    auxiliaryNetworkStreams.clear()
    registrations.forEach(::releaseNetworkStream)
  }

  private fun releaseNetworkStream(registration: NetworkStreamRegistration) {
    runCatching {
      registration.archiveDescriptor?.close()
      registration.proxy?.unregisterStream(registration.streamId)
      registration.xtreamProxy?.unregisterStream(registration.streamId)
    }.onFailure { error -> Log.w(TAG, "Failed to release network stream", error) }
  }

  private fun observerSnapshot(): List<MPVLib.EventObserver> = observers.toList()

  /** Re-register property flows when a previously destroyed native core is recreated. */
  private fun reobserveTrackedProperties() {
    propBoolean.reobserve()
    propString.reobserve()
    propDouble.reobserve()
    propFloat.reobserve()
    propLong.reobserve()
    propInt.reobserve()
    propNode.reobserve()
  }

  private inline fun <T> withNativeRead(
    default: T,
    allowInitializing: Boolean = false,
    block: () -> T,
  ): T =
    nativeLifecycleLock.read {
      if (!nativeCoreReady && !(allowInitializing && _state.value.phase == PlaybackPhase.INITIALIZING)) {
        return@read default
      }
      block()
    }

  private inline fun <T> withReadyNativeRead(
    default: T,
    block: () -> T,
  ): T =
    nativeLifecycleLock.read {
      if (!nativeCoreReady) return@read default
      block()
    }

  private inline fun <T> withCore(
    default: T,
    allowInitializing: Boolean = false,
    block: () -> T,
  ): T =
    nativeLifecycleLock.read {
      stateLock.withLock {
        if (!nativeCoreReady && !(allowInitializing && _state.value.phase == PlaybackPhase.INITIALIZING)) {
          return@withLock default
        }
        block()
      }
    }

  private inline fun <T> withReadyCore(
    default: T,
    block: () -> T,
  ): T =
    nativeLifecycleLock.read {
      stateLock.withLock {
        if (!nativeCoreReady) return@withLock default
        block()
      }
    }

  private inline fun updateState(transform: (PlaybackSessionState) -> PlaybackSessionState) {
    _state.update { previous ->
      val next = transform(previous)
      // Every pause, stop, error, shutdown and source/generation change invalidates the old stall
      // synchronously, including transitions that do not produce another cache-property event.
      if (next.isBuffering &&
        (next.paused || next.phase !in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND) ||
          next.activeGeneration != next.generation || next.generation != previous.generation ||
          next.currentItem?.stableId != previous.currentItem?.stableId ||
          next.currentItem?.playableUri != previous.currentItem?.playableUri)
      ) {
        next.copy(bufferingReason = null)
      } else {
        next
      }
    }
  }
}

