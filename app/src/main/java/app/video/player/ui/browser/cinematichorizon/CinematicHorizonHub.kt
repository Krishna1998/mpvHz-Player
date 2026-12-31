/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.cinematichorizon

import androidx.compose.ui.graphics.graphicsLayer

import android.content.Intent
import app.video.player.ui.mediainfo.overviewBadges
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import app.video.player.ui.browser.components.mediaItemMotion
import app.video.player.ui.theme.AppMotion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import app.video.player.R
import app.video.player.preferences.FoldersPreferences
import app.video.player.preferences.BlacklistScope
import app.video.player.ui.browser.dialogs.RenameDialog
import app.video.player.ui.browser.dialogs.DeleteConfirmationDialog
import app.video.player.ui.components.AppToast as Toast
import app.video.player.utils.permission.PermissionUtils
import app.video.player.ui.icons.AppIcon
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import app.video.player.preferences.AppearancePreferences
import app.video.player.ui.player.visualizer.resolveWaveformColors
import app.video.player.ui.theme.AppTheme
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledSolidBackground
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.domain.media.model.Video
import app.video.player.domain.movies.MovieClassifier
import app.video.player.domain.movies.MovieMetadataRepository
import app.video.player.domain.recentlyplayed.repository.RecentlyPlayedRepository
import android.net.Uri
import app.video.player.preferences.AudioPreferences
import app.video.player.preferences.MusicPlayingIndicatorStyle
import app.video.player.preferences.DualHorizonHeaderStyle
import app.video.player.ui.player.controls.components.MusicPlayingArtworkIndicator
import app.video.player.ui.player.controls.components.MusicPlayingStatusRow
import app.video.player.preferences.HeroSpotlightSeekbarStyle
import app.video.player.preferences.BrowserPreferences
import app.video.player.preferences.MediaLibraryType
import app.video.player.preferences.preference.collectAsState
import app.video.player.domain.thumbnail.ThumbnailRepository
import app.video.player.domain.thumbnail.OnlineMusicArtworkRepository
import app.video.player.ui.browser.videolist.VideoWithPlaybackInfo
import app.video.player.ui.browser.videolist.videoPlaybackIdentifiers
import app.video.player.ui.player.PlaybackIdentity
import app.video.player.ui.player.PlaybackItem
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.player.isDefinitelyAudioOnly
import app.video.player.ui.player.MediaPlaybackService
import app.video.player.ui.player.PlayerActivity
import app.video.player.utils.media.MediaUtils
import app.video.player.ui.icons.Icons
import app.video.player.ui.icons.Icon
import app.video.player.utils.history.RecentlyPlayedOps
import app.video.player.utils.sort.SortUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import app.video.player.utils.storage.FileTypeUtils
import app.video.player.utils.storage.VideoScanUtils
import org.koin.compose.koinInject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private fun isAudioPlaybackItem(item: PlaybackItem?): Boolean {
  if (item == null) return false
  if (item.audiobook != null) return true
  if (item.isDefinitelyAudioOnly()) return true
  if (item.mimeType?.startsWith("audio/", ignoreCase = true) == true) return true
  val candidates = sequenceOf(item.originalUri, item.playableUri, item.title, item.stableId).filterNotNull()
  return candidates.any { s ->
    val ext = s.substringAfterLast('.', "").lowercase()
    ext in FileTypeUtils.AUDIO_EXTENSIONS ||
      s.contains("/audio/", ignoreCase = true) ||
      s.contains("audio%3A", ignoreCase = true)
  }
}

private fun matchesPlaybackItem(video: Video, item: PlaybackItem?): Boolean {
  if (item == null) return false
  val itemUri = item.originalUri.trim()
  val playable = item.playableUri.trim()
  val stableId = item.stableId.trim()
  val videoUriStr = video.uri.toString().trim()
  val videoPath = video.path.trim()

  if (videoPlaybackIdentifiers(video).any { id -> id == stableId || id == itemUri || id == playable }) {
    return true
  }

  fun matchesRef(ref: String): Boolean {
    if (ref.isBlank()) return false
    if (videoUriStr.isNotBlank() && ref == videoUriStr) return true
    if (videoPath.isNotBlank() && ref == videoPath) return true
    val cleanRef = ref.removePrefix("file://")
    val cleanVideoPath = videoPath.removePrefix("file://")
    if (cleanRef.isNotBlank() && cleanVideoPath.isNotBlank() && cleanRef == cleanVideoPath) return true
    return false
  }

  if (matchesRef(itemUri) || matchesRef(playable)) {
    return true
  }
  if (stableId.isNotBlank()) {
    if (matchesRef(stableId)) return true
  }
  // Only fall back to title matching when the PlaybackItem carries no URI or stable ID;
  // otherwise a stale/mismatched title can highlight a second, unrelated card simultaneously.
  if (stableId.isBlank() && itemUri.isBlank() && playable.isBlank() && !item.title.isNullOrBlank()) {
    val cleanName = FileTypeUtils.stripExtension(video.displayName)
    if (item.title.equals(video.displayName, ignoreCase = true) ||
        item.title.equals(video.title, ignoreCase = true) ||
        item.title.equals(cleanName, ignoreCase = true)) {
      return true
    }
  }
  return false
}

/**
 * Resolves the original audio codec tag (e.g. FLAC, MP3, M4A, WAV, AAC, OPUS)
 * from file extension, mimeType, or embedded audio codec metadata.
 */
fun getAudioCodec(video: Video): String {
  val ext = video.path.substringAfterLast('.', "").uppercase()
  val mime = video.mimeType.lowercase()
  return when {
    ext == "M4A" || ext == "AAC" -> "AAC"
    ext in listOf("FLAC", "WAV", "MP3", "OPUS", "OGG", "ALAC", "WMA", "AIFF", "APE", "DSD", "DSF", "DFF", "AMR") -> ext
    mime.contains("flac") -> "FLAC"
    mime.contains("wav") || mime.contains("wave") -> "WAV"
    mime.contains("mp3") || mime.contains("mpeg") -> "MP3"
    mime.contains("aac") || mime.contains("m4a") -> "AAC"
    mime.contains("opus") -> "OPUS"
    mime.contains("ogg") || mime.contains("vorbis") -> "OGG"
    mime.contains("alac") -> "ALAC"
    mime.contains("wma") -> "WMA"
    mime.contains("aiff") -> "AIFF"
    mime.contains("ape") -> "APE"
    video.videoCodec.isNotBlank() -> video.videoCodec.uppercase()
    else -> "AUDIO"
  }
}

private val HOME_RELEASE_TAG_REGEX = Regex(
  """(?i)\b(2160p|1080p|720p|480p|4k|uhd|fhd|hd|bluray|blu-ray|bdrip|brrip|web-dl|webdl|webrip|hdtv|remux|hdr10\+?|hdr|dv|dolby\.?vision|x265|x264|h\.?265|h\.?264|hevc|av1|10bit|10-bit|8bit|aac|ac3|eac3|dts(?:-hd)?|truehd|atmos|flac|mp3|opus|yts|rarbg|amzn|nf)\b.*$""",
)
private val HOME_YEAR_REGEX = Regex("""\b(19\d{2}|20\d{2})\b""")
private val HOME_SERIES_EP_SUFFIX_REGEX =
  Regex("""(?i)[\s._-]*(?:(?:season|series|s)[\s._-]*\d{1,2}[\s._-]*)?(?:S\d{1,2}[\s._-]*E\d{1,4}|\d{1,2}[xX]\d{1,4}|(?:EP?|Episode)[\s._-]*\d{1,4})(?![\p{L}\p{N}]).*$""")

private fun filterMovieSubCategoryItems(
  items: List<VideoWithPlaybackInfo>,
  movieMetadataRepo: MovieMetadataRepository,
  movieExcludedFolders: Set<String>,
): List<VideoWithPlaybackInfo> =
  items.filter {
    val parentPath = java.io.File(it.video.path).parent.orEmpty()
    parentPath !in movieExcludedFolders &&
      MovieClassifier.isActualMovie(it.video, movieMetadataRepo.getMemoryCachedMetadata(it.video))
  }

private fun groupHomeVideoItemsForRail(
  items: List<VideoWithPlaybackInfo>,
): Pair<List<VideoWithPlaybackInfo>, Map<String, List<VideoWithPlaybackInfo>>> {
  val indexByPath = items.withIndex().associate { (i, it) -> it.video.path to i }
  val episodesByRep = mutableMapOf<String, List<VideoWithPlaybackInfo>>()
  val grouped = MovieClassifier.groupSeriesForDisplay(
    items = items,
    videoSelector = { it.video },
    mergeGroup = { rep, eps ->
      if (eps.size > 1) {
        episodesByRep[rep.video.path] = eps
      }
      val allWatched = eps.isNotEmpty() && eps.all { it.isWatched }
      val anyStarted = eps.any { (it.progressPercentage ?: 0f) > 0f || it.isWatched }
      val combinedProgress = when {
        allWatched -> 1f
        anyStarted -> eps.count { it.isWatched }.toFloat() / eps.size.toFloat()
        else -> 0f
      }
      rep.copy(
        isWatched = allWatched,
        progressPercentage = if (anyStarted) combinedProgress.coerceAtLeast(0.01f) else null,
      )
    },
  )
  val ordered = grouped.sortedBy { item ->
    val group = episodesByRep[item.video.path]
    if (!group.isNullOrEmpty()) {
      group.minOf { indexByPath[it.video.path] ?: Int.MAX_VALUE }
    } else {
      indexByPath[item.video.path] ?: Int.MAX_VALUE
    }
  }
  return ordered to episodesByRep.toMap()
}

private fun buildHomeSeriesSeasonBadge(
  mergedSeriesEpisodes: List<VideoWithPlaybackInfo>,
): String? {
  val seasons = mergedSeriesEpisodes
    .mapNotNull { MovieClassifier.extractSeriesEpisodeInfo(it.video)?.season }
    .distinct()
  return when {
    seasons.size > 1 -> "${seasons.size}S"
    seasons.size == 1 -> "S${seasons.first().toString().padStart(2, '0')}"
    else -> null
  }
}

private fun extractYearToken(raw: String): String? =
  HOME_YEAR_REGEX.find(raw)?.groupValues?.get(1)

private fun extractEpisodeTag(raw: String): String? {
  val parsed = app.video.player.utils.media.MediaInfoParser.parse(raw)
  return when {
    parsed.season != null && parsed.episode != null ->
      "S${parsed.season.toString().padStart(2, '0')}E${parsed.episode.toString().padStart(2, '0')}"
    parsed.episode != null ->
      "E${parsed.episode.toString().padStart(2, '0')}"
    else -> null
  }
}

private fun cleanHomeMediaTitle(raw: String): String {
  var cleaned = raw
    .replace('_', ' ')
    .replace(Regex("""\s+"""), " ")
    .trim()
  // Preserve dotted version numbers like "2.22" while cleaning filename dots between words
  cleaned = cleaned.replace(Regex("""(?<!\d)\.(?!\d)"""), " ")
  cleaned = cleaned.replace(HOME_RELEASE_TAG_REGEX, "")
  cleaned = cleaned.replace(Regex("""\[[^\]]*\]$"""), "")
  cleaned = cleaned.replace(Regex("""[\s\-–—\.\(]+$"""), "").trim()
  // Balance unclosed parenthesis left behind by truncated release tags
  if (cleaned.count { it == '(' } > cleaned.count { it == ')' }) {
    cleaned = cleaned.substringBeforeLast('(').trim()
  }
  return cleaned.ifBlank { raw.replace('_', ' ').trim() }
}

@Composable
private fun HomeAudioSpectrumBars(
  isPlaying: Boolean,
  colorStart: Color,
  colorEnd: Color,
  modifier: Modifier = Modifier,
  barCount: Int = 22,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val animPhase by if (isPlaying && !reduceMotion) {
    val transition = rememberInfiniteTransition(label = "homeSpectrum")
    transition.animateFloat(
      initialValue = 0f,
      targetValue = (2.0 * PI).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 1500, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "homeSpectrumPhase",
    )
  } else {
    remember { mutableFloatStateOf(0.8f) }
  }
  val ampScale by animateFloatAsState(
    targetValue = if (isPlaying) 1f else 0.34f,
    animationSpec = if (reduceMotion) snap() else spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow),
    label = "homeSpectrumAmp",
  )

  Canvas(modifier = modifier) {
    val count = barCount.coerceAtLeast(6)
    val gap = 3.dp.toPx()
    val totalGap = gap * (count - 1)
    val barW = ((size.width - totalGap) / count).coerceAtLeast(2f)
    val corner = androidx.compose.ui.geometry.CornerRadius(barW / 2f, barW / 2f)
    val brush = androidx.compose.ui.graphics.SolidColor(colorStart)

    for (i in 0 until count) {
      val norm = i.toFloat() / (count - 1).coerceAtLeast(1)
      val waveA = 0.5f + 0.5f * sin(animPhase * 1.0f + i * 0.62f)
      val waveB = 0.5f + 0.5f * sin(animPhase * 2.0f - i * 0.95f)
      val envelope = 0.45f + 0.55f * sin(norm * PI.toFloat())
      val heightFrac = (0.18f + (waveA * 0.58f + waveB * 0.42f) * 0.78f * envelope) * ampScale
      val barH = (size.height * heightFrac.coerceIn(0.14f, 0.96f))
      val x = i * (barW + gap)
      val y = size.height - barH
      drawRoundRect(
        brush = brush,
        topLeft = Offset(x, y),
        size = androidx.compose.ui.geometry.Size(barW, barH),
        cornerRadius = corner,
        alpha = if (isPlaying) 0.94f else 0.55f,
      )
    }
  }
}

@Composable
private fun MiniEqualizerBadge(
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val phase by if (isPlaying && !reduceMotion) {
    rememberInfiniteTransition(label = "miniEq").animateFloat(
      initialValue = 0f,
      targetValue = (2.0 * PI).toFloat(),
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 900, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "miniEqPhase",
    )
  } else {
    remember { mutableFloatStateOf(1f) }
  }
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(6.dp),
    color = Color.Black.copy(alpha = 0.68f),
    border = BorderStroke(0.6.dp, Color(0xFFFFD54F).copy(alpha = 0.45f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp).height(11.dp),
      horizontalArrangement = Arrangement.spacedBy(2.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      for (i in 0 until 3) {
        val hFrac = if (isPlaying) (0.35f + 0.65f * (0.5f + 0.5f * sin(phase + i * 1.9f))) else 0.35f
        Box(
          modifier = Modifier
            .width(2.5.dp)
            .fillMaxHeight(hFrac)
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFFFFD54F)),
        )
      }
    }
  }
}

/**
 * Dual Horizon Hub Header
 * Integrates a liquid-glass Hero Spotlight Card (with dynamic audio visualizer / video resume)
 * and synchronized horizon rails for Cinema, Hi-Res Audio, and Recently Played.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DualHorizonHeader(
  videosWithInfo: List<VideoWithPlaybackInfo>,
  recentlyPlayedFilePath: String?,
  onPlayMedia: (Video, Double?, List<Video>?) -> Unit,
  onFilterSelected: ((MediaLibraryType) -> Unit)? = null,
  onRenameMedia: ((Video, String) -> Unit)? = null,
  onHideMedia: ((Video) -> Unit)? = null,
  onDeleteMedia: ((Video) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  if (videosWithInfo.isEmpty()) return

  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()
  val foldersPreferences = koinInject<FoldersPreferences>()

  var actionTargetVideo by remember { mutableStateOf<Video?>(null) }
  var isRenameOpen by remember { mutableStateOf(false) }
  var isDeleteOpen by remember { mutableStateOf(false) }
  var videoToRename by remember { mutableStateOf<Video?>(null) }
  var videoToDelete by remember { mutableStateOf<Video?>(null) }

  val recentlyPlayedRepo = koinInject<RecentlyPlayedRepository>()
  val recentEntities by recentlyPlayedRepo.observeRecentlyPlayed(limit = 50).collectAsState(initial = emptyList())
  val browserPreferences = koinInject<BrowserPreferences>()
  val showVideoRail by browserPreferences.dualHorizonShowVideoRail.collectAsState()
  val showAudioPulsing by browserPreferences.dualHorizonShowAudioPulsing.collectAsState()
  val showCinematicSpotlight by browserPreferences.cinematicShowHeroSpotlight.collectAsState()
  val cinematicSpotlightScale by browserPreferences.cinematicSpotlightScale.collectAsState()
  val heroSpotlightSeekbarStyle by browserPreferences.heroSpotlightSeekbarStyle.collectAsState()
  val audioPulsingScale by browserPreferences.dualHorizonAudioPulsingScale.collectAsState()
  val videoRailScale by browserPreferences.dualHorizonVideoRailScale.collectAsState()
  val musicRailScale by browserPreferences.dualHorizonMusicRailScale.collectAsState()
  val dualHorizonHeaderStyle by browserPreferences.dualHorizonHeaderStyle.collectAsState()
  val showMusicRail by browserPreferences.dualHorizonShowMusicRail.collectAsState()
  val sectionOrder by browserPreferences.dualHorizonSectionOrder.collectAsState()
  val onlineMusicArtworkRepository = koinInject<OnlineMusicArtworkRepository>()
  val minVideoMinutes by browserPreferences.minimumVideoHorizonDurationMinutes.collectAsState()
  val minVideoDurationMs = remember(minVideoMinutes) { (minVideoMinutes * 60 * 1000L).coerceAtLeast(0L) }
  val movieMetadataRepo = koinInject<MovieMetadataRepository>()
  val movieMetadataRevision by movieMetadataRepo.metadataRevision.collectAsState()
  val movieExcludedFolders by browserPreferences.movieExcludedFolders.collectAsState()

  // 1. Separate video items and audio items (applying video duration cut-out)
  val videoItems = remember(videosWithInfo, minVideoDurationMs) {
    videosWithInfo.filter { !it.video.isAudio && (minVideoDurationMs <= 0L || it.video.duration >= minVideoDurationMs) }
  }
  val movieRailItems = remember(videosWithInfo, movieMetadataRevision, movieExcludedFolders) {
    filterMovieSubCategoryItems(videosWithInfo, movieMetadataRepo, movieExcludedFolders)
  }
  val allAudioItems = remember(videosWithInfo) {
    videosWithInfo.filter { it.video.isAudio }
  }

  // 2. Sonic Soundstage Horizon: Show ALL songs sorted by title
  val sortedAudioByTitle = remember(allAudioItems) {
    allAudioItems.sortedWith { a, b ->
      val titleA = if (a.video.title.isNotBlank()) a.video.title else FileTypeUtils.stripExtension(a.video.displayName)
      val titleB = if (b.video.title.isNotBlank()) b.video.title else FileTypeUtils.stripExtension(b.video.displayName)
      SortUtils.NaturalOrderComparator.DEFAULT.compare(titleA, titleB)
    }
  }

  // Live session tracking (active/auto-changed song or video)
  val playbackSessionState by PlaybackSession.state.collectAsState()
  val currentSessionItem = playbackSessionState.currentItem
  val isSessionPlayingAudio = remember(currentSessionItem) {
    isAudioPlaybackItem(currentSessionItem)
  }

  val activeAudioFromSession = remember(currentSessionItem, isSessionPlayingAudio, sortedAudioByTitle, allAudioItems, videosWithInfo) {
    if (currentSessionItem != null && isSessionPlayingAudio) {
      sortedAudioByTitle.firstOrNull { matchesPlaybackItem(it.video, currentSessionItem) }
        ?: allAudioItems.firstOrNull { matchesPlaybackItem(it.video, currentSessionItem) }
        ?: videosWithInfo.firstOrNull { it.video.isAudio && matchesPlaybackItem(it.video, currentSessionItem) }
    } else null
  }

  val activeVideoFromSession = remember(currentSessionItem, isSessionPlayingAudio, videoItems, videosWithInfo) {
    if (currentSessionItem != null && !isSessionPlayingAudio) {
      videoItems.firstOrNull { matchesPlaybackItem(it.video, currentSessionItem) }
        ?: videosWithInfo.firstOrNull { !it.video.isAudio && matchesPlaybackItem(it.video, currentSessionItem) }
    } else null
  }

  val syntheticAudioItem = remember(currentSessionItem, isSessionPlayingAudio, activeAudioFromSession) {
    if (currentSessionItem != null && isSessionPlayingAudio && activeAudioFromSession == null) {
      val uri = runCatching { Uri.parse(currentSessionItem.playableUri.ifBlank { currentSessionItem.originalUri }) }.getOrNull() ?: Uri.EMPTY
      val displayTitle = currentSessionItem.title?.takeIf { it.isNotBlank() } ?: currentSessionItem.originalUri.substringAfterLast('/')
      val durSec = currentSessionItem.durationSeconds?.toLong() ?: 0L
      val syntheticVideo = Video(
        id = currentSessionItem.queueEntryId,
        title = displayTitle,
        displayName = displayTitle,
        path = currentSessionItem.originalUri,
        uri = uri,
        duration = durSec * 1000L,
        durationFormatted = if (durSec > 0) VideoScanUtils.formatDuration(durSec * 1000L) else "",
        size = 0L,
        sizeFormatted = "",
        dateModified = 0L,
        dateAdded = 0L,
        mimeType = currentSessionItem.mimeType ?: "audio/*",
        bucketId = "current_session",
        bucketDisplayName = "Now Playing",
        width = currentSessionItem.videoWidth,
        height = currentSessionItem.videoHeight,
        fps = 0f,
        resolution = "",
        isAudio = true,
        artworkUrl = currentSessionItem.artworkUri,
        artist = currentSessionItem.artist ?: "",
      )
      VideoWithPlaybackInfo(syntheticVideo)
    } else null
  }

  // Live played file (automatically updates whenever a track is played or auto-advances to next)
  val livePlayingMediaItem = activeAudioFromSession ?: syntheticAudioItem ?: activeVideoFromSession

  val lastPlayedAudioPathPref by browserPreferences.lastPlayedAudioPath.collectAsState()
  var rememberedAudioPath by remember { mutableStateOf<String?>(null) }

  // Automatically save live played file to RecentlyPlayed repository whenever song changes (only for audio!)
  LaunchedEffect(currentSessionItem?.stableId, currentSessionItem?.originalUri, isSessionPlayingAudio) {
    val item = currentSessionItem ?: return@LaunchedEffect
    if (!isSessionPlayingAudio) return@LaunchedEffect
    val path = item.originalUri.takeIf { it.isNotBlank() } ?: item.playableUri
    if (path.isNotBlank()) {
      val cleanPath = if (path.startsWith("file://")) path.removePrefix("file://") else path
      rememberedAudioPath = cleanPath
      if (browserPreferences.lastPlayedAudioPath.get() != cleanPath) {
        browserPreferences.lastPlayedAudioPath.set(cleanPath)
      }
      val title = item.title?.takeIf { it.isNotBlank() } ?: cleanPath.substringAfterLast('/')
      val durationMs = (item.durationSeconds ?: 0) * 1000L
      withContext(Dispatchers.IO) {
        runCatching {
          RecentlyPlayedOps.addRecentlyPlayed(
            filePath = cleanPath,
            fileName = title,
            videoTitle = item.title,
            duration = durationMs,
            width = item.videoWidth,
            height = item.videoHeight,
            launchSource = "live_playback",
            artworkUrl = item.artworkUri,
          )
        }
      }
    }
  }

  // 3. Recently Played: Show recent 10 files (audio + video combined, applying video duration cut-out)
  val recentlyPlayedItems = remember(
    videosWithInfo,
    recentEntities,
    recentlyPlayedFilePath,
    livePlayingMediaItem,
    minVideoDurationMs,
  ) {
    val itemsByPath = videosWithInfo.associateBy { it.video.path }
    val result = mutableListOf<VideoWithPlaybackInfo>()
    val addedPaths = mutableSetOf<String>()

    fun canInclude(item: VideoWithPlaybackInfo): Boolean {
      return item.video.isAudio || minVideoDurationMs <= 0L || item.video.duration >= minVideoDurationMs
    }

    // Priority 1: LIVE currently played file (e.g. when track starts or automatically changes song!)
    if (livePlayingMediaItem != null && canInclude(livePlayingMediaItem)) {
      result.add(livePlayingMediaItem)
      addedPaths.add(livePlayingMediaItem.video.path)
    }

    // Priority 2: Files from RecentlyPlayed database in exact order of recency
    for (entity in recentEntities) {
      val item = itemsByPath[entity.filePath]
      if (item != null && canInclude(item) && addedPaths.add(item.video.path)) {
        result.add(item)
        if (result.size >= 10) break
      }
    }

    // Priority 3: Actively played file path if not already added
    if (result.size < 10 && recentlyPlayedFilePath != null) {
      val lastPlayed = itemsByPath[recentlyPlayedFilePath]
      if (lastPlayed != null && canInclude(lastPlayed) && addedPaths.add(lastPlayed.video.path)) {
        result.add(lastPlayed)
      }
    }

    // Priority 4: Media with recorded playback progress
    if (result.size < 10) {
      for (item in videosWithInfo) {
        if ((item.progressPercentage ?: 0f) > 0f && canInclude(item) && addedPaths.add(item.video.path)) {
          result.add(item)
          if (result.size >= 10) break
        }
      }
    }

    result.take(10)
  }

  // 4. Identify hero candidates: prioritizing active/recently played audio track for Audio Pulsing
  // Persistent tracking guarantees Audio Pulsing does NOT reset to the first song when playing a video!
  val heroAudio = activeAudioFromSession
    ?: syntheticAudioItem
    ?: rememberedAudioPath?.let { path ->
      sortedAudioByTitle.firstOrNull { it.video.path == path || it.video.uri.toString() == path }
        ?: allAudioItems.firstOrNull { it.video.path == path || it.video.uri.toString() == path }
    }
    ?: lastPlayedAudioPathPref.takeIf { it.isNotBlank() }?.let { path ->
      sortedAudioByTitle.firstOrNull { it.video.path == path || it.video.uri.toString() == path }
        ?: allAudioItems.firstOrNull { it.video.path == path || it.video.uri.toString() == path }
    }
    ?: (if (recentlyPlayedFilePath != null) {
      sortedAudioByTitle.firstOrNull { it.video.path == recentlyPlayedFilePath || it.video.uri.toString() == recentlyPlayedFilePath }
    } else null)
    ?: recentEntities.firstNotNullOfOrNull { entity ->
      val p = entity.filePath
      sortedAudioByTitle.firstOrNull { it.video.path == p || it.video.uri.toString() == p }
    }
    ?: recentlyPlayedItems.firstOrNull { it.video.isAudio }
    ?: sortedAudioByTitle.firstOrNull { (it.progressPercentage ?: 0f) > 0f }
    ?: sortedAudioByTitle.firstOrNull()

  fun playAudioInBackground(targetVideo: Video, startPos: Double?) {
    rememberedAudioPath = targetVideo.path
    browserPreferences.lastPlayedAudioPath.set(targetVideo.path)
    if (MediaUtils.shouldPlayInMiniPlayerOnly(isAudio = true) && PlaybackSession.isInitialized) {
      val audioQueue = sortedAudioByTitle.map { item ->
        val v = item.video
        val cachedArt = v.artworkUrl ?: onlineMusicArtworkRepository.getCachedArtworkFile(v)?.let { Uri.fromFile(it).toString() }
        PlaybackItem.fromUri(
          uri = v.uri.toString(),
          stableId = if (app.video.player.BuildConfig.SCOPED_STORAGE_ONLY && v.uri.scheme == "content") {
            videoPlaybackIdentifiers(v).first()
          } else PlaybackIdentity.forLocalPath(v.path),
          title = if (v.title.isNotBlank()) v.title else FileTypeUtils.stripExtension(v.displayName),
          artist = v.artist,
          mimeType = v.mimeType.ifBlank { "audio/*" },
          artworkUri = cachedArt,
          durationSeconds = (v.duration / 1000L).toInt().takeIf { it > 0 },
          videoWidth = v.width,
          videoHeight = v.height,
        )
      }
      val targetIdx = sortedAudioByTitle.indexOfFirst { it.video.path == targetVideo.path }.coerceAtLeast(0)
      MediaUtils.playInMiniPlayer(context, audioQueue, targetIdx, startPositionSeconds = startPos?.takeIf { it > 0.0 })
    } else {
      onPlayMedia(targetVideo, startPos, sortedAudioByTitle.map { it.video })
    }
  }

  val heroVideo = activeVideoFromSession
    ?: (if (recentlyPlayedFilePath != null) {
      videoItems.firstOrNull { it.video.path == recentlyPlayedFilePath }
    } else null)
    ?: videoItems.firstOrNull { it.progressPercentage != null && it.progressPercentage > 0f && !it.isWatched }
    ?: videoItems.firstOrNull()

  CinematicHorizonContent(
    modifier = modifier,
    videoItems = videoItems,
    movieRailItems = movieRailItems,
    sortedAudioByTitle = sortedAudioByTitle,
    heroAudio = heroAudio,
    heroVideo = heroVideo,
    currentSessionItem = currentSessionItem,
    sectionOrder = sectionOrder,
    showVideoRail = showVideoRail,
    showAudioPulsing = showAudioPulsing,
    showMusicRail = showMusicRail,
    showSpotlight = showCinematicSpotlight,
    spotlightScale = cinematicSpotlightScale,
    audioPulsingScale = audioPulsingScale,
    videoRailScale = videoRailScale,
    musicRailScale = musicRailScale,
    dualHorizonHeaderStyle = dualHorizonHeaderStyle,
    heroSpotlightSeekbarStyle = heroSpotlightSeekbarStyle,
    onPlayMedia = onPlayMedia,
    onFilterSelected = onFilterSelected,
    playAudioInBackground = { targetVideo, pos -> playAudioInBackground(targetVideo, pos) },
    onVideoAction = { actionTargetVideo = it },
  )

  // Bottom Sheet for Bento Media Long-Press Actions (Rename, Hide, Delete)
  actionTargetVideo?.let { targetVideo ->
    BentoMediaActionSheet(
      video = targetVideo,
      onDismiss = { actionTargetVideo = null },
      onRename = {
        videoToRename = targetVideo
        actionTargetVideo = null
        isRenameOpen = true
      },
      onHide = {
        actionTargetVideo = null
        val scope = if (targetVideo.isAudio) BlacklistScope.AUDIO_ONLY else BlacklistScope.VIDEO_ONLY
        foldersPreferences.addBlacklistedFolders(setOf(targetVideo.path), scope)
        onHideMedia?.invoke(targetVideo)
        Toast.makeText(context, context.getString(R.string.bento_action_hidden_msg), Toast.LENGTH_SHORT).show()
      },
      onDelete = {
        videoToDelete = targetVideo
        actionTargetVideo = null
        isDeleteOpen = true
      },
    )
  }

  // Rename Dialog
  val renameTarget = videoToRename
  if (isRenameOpen && renameTarget != null) {
    val target = renameTarget
    RenameDialog(
      isOpen = isRenameOpen,
      currentName = target.displayName,
      itemType = if (target.isAudio) "audio file" else "video",
      onDismiss = {
        isRenameOpen = false
        videoToRename = null
      },
      onConfirm = { newName ->
        if (onRenameMedia != null) {
          onRenameMedia(target, newName)
        } else {
          coroutineScope.launch(Dispatchers.IO) {
            val oldPath = target.path
            PermissionUtils.StorageOps.renameVideo(context, target, newName)
            // Migrate thumbnail/poster cache so renamed item keeps its artwork
            if (oldPath.isNotBlank()) {
              val newFile = java.io.File(java.io.File(oldPath).parentFile, newName)
              val thumbnailRepo = org.koin.core.context.GlobalContext.get()
                .get<ThumbnailRepository>(ThumbnailRepository::class)
              thumbnailRepo.onMediaRenamed(oldPath, newFile.absolutePath)
            }
          }
        }
        isRenameOpen = false
        videoToRename = null
      },
    )
  }

  // Delete Dialog
  val deleteTarget = videoToDelete
  if (isDeleteOpen && deleteTarget != null) {
    val target = deleteTarget
    DeleteConfirmationDialog(
      isOpen = isDeleteOpen,
      itemCount = 1,
      itemType = if (target.isAudio) "audio file" else "video",
      itemPaths = listOf(target.uri.toString()),
      totalSizeBytes = target.size.takeIf { it > 0L },
      onDismiss = {
        isDeleteOpen = false
        videoToDelete = null
      },
      onConfirm = {
        if (onDeleteMedia != null) {
          onDeleteMedia(target)
        } else {
          coroutineScope.launch(Dispatchers.IO) {
            PermissionUtils.StorageOps.deleteVideos(context, listOf(target))
          }
        }
        isDeleteOpen = false
        videoToDelete = null
      },
    )
  }
}

/**
 * Concept 1: Cinematic Horizon
 * Full-bleed panoramic hero card with dynamic action buttons and horizontal media rails
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CinematicHorizonContent(
  modifier: Modifier = Modifier,
  videoItems: List<VideoWithPlaybackInfo>,
  movieRailItems: List<VideoWithPlaybackInfo> = videoItems,
  sortedAudioByTitle: List<VideoWithPlaybackInfo>,
  heroAudio: VideoWithPlaybackInfo?,
  heroVideo: VideoWithPlaybackInfo?,
  currentSessionItem: PlaybackItem?,
  sectionOrder: List<String> = emptyList(),
  showVideoRail: Boolean = true,
  showAudioPulsing: Boolean = true,
  showMusicRail: Boolean = true,
  showSpotlight: Boolean = true,
  spotlightScale: Float = 0.7f,
  audioPulsingScale: Float = 1.0f,
  videoRailScale: Float = 1.0f,
  musicRailScale: Float = 1.0f,
  dualHorizonHeaderStyle: DualHorizonHeaderStyle = DualHorizonHeaderStyle.LiquidCapsule,
  heroSpotlightSeekbarStyle: HeroSpotlightSeekbarStyle = HeroSpotlightSeekbarStyle.TimestampPill,
  onPlayMedia: (Video, Double?, List<Video>) -> Unit,
  onFilterSelected: ((MediaLibraryType) -> Unit)? = null,
  playAudioInBackground: (Video, Double?) -> Unit,
  onVideoAction: (Video) -> Unit,
) {
  val context = LocalContext.current
  val inAppMusicSheet = app.video.player.ui.player.LocalInAppMusicSheet.current

  val spotlightItem = heroVideo ?: videoItems.firstOrNull() ?: heroAudio ?: sortedAudioByTitle.firstOrNull()
  val heroToDisplay = heroAudio ?: (if (videoItems.isEmpty()) heroVideo else null)

  val configuration = LocalConfiguration.current
  val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
  val isTablet = configuration.smallestScreenWidthDp >= 600

  val landscapeHeroHeight = if (isTablet) (250f * spotlightScale.coerceIn(0.7f, 1.3f)).dp else (236f * spotlightScale.coerceIn(0.7f, 1.3f)).dp
  val portraitHeroHeight = (290f * spotlightScale.coerceIn(0.7f, 1.3f)).dp

  val hasDualHeroLandscape = isLandscape && showSpotlight && spotlightItem != null && showAudioPulsing && heroToDisplay != null
  val (groupedVideoItems, seriesEpisodesByRepPath) = remember(movieRailItems) {
    groupHomeVideoItemsForRail(movieRailItems)
  }

  @Composable
  fun RenderAudioPulsingCard(
    modifier: Modifier = Modifier,
    cardHeight: androidx.compose.ui.unit.Dp? = null,
    includeHorizontalPadding: Boolean = true,
  ) {
    if (heroToDisplay == null) return
    val isCurrentlyInSession = remember(currentSessionItem, heroToDisplay.video) {
      matchesPlaybackItem(heroToDisplay.video, currentSessionItem)
    }
    val savedPos = heroToDisplay.timeRemaining?.let { rem ->
      ((heroToDisplay.video.duration / 1000L) - rem).coerceAtLeast(0L).toDouble()
    } ?: run {
      val pct = heroToDisplay.progressPercentage ?: 0f
      if (pct > 0f && heroToDisplay.video.duration > 0L) {
        (((pct * heroToDisplay.video.duration) / 1000L).toLong()).toDouble()
      } else 0.0
    }

    val audioResumePos = savedPos
    fun resolveAudioResumePos(): Double {
      val live = if (isCurrentlyInSession) PlaybackSession.propInt["time-pos"].value?.toDouble() else null
      return if (live != null && live > 0.0) live else audioResumePos
    }

    val nextTrackTitle = remember(sortedAudioByTitle, currentSessionItem, heroToDisplay.video) {
      if (sortedAudioByTitle.isEmpty()) {
        null
      } else {
        val currIdx = if (isCurrentlyInSession) {
          sortedAudioByTitle.indexOfFirst { matchesPlaybackItem(it.video, currentSessionItem) }
        } else {
          sortedAudioByTitle.indexOfFirst { it.video.path == heroToDisplay.video.path }
        }
        if (currIdx >= 0 && sortedAudioByTitle.size > 1) {
          val nextIdx = (currIdx + 1) % sortedAudioByTitle.size
          val nextVideo = sortedAudioByTitle[nextIdx].video
          nextVideo.title.ifBlank { FileTypeUtils.stripExtension(nextVideo.displayName) }
        } else {
          null
        }
      }
    }

    HeroSpotlightCard(
      item = heroToDisplay,
      scale = if (hasDualHeroLandscape) spotlightScale else audioPulsingScale,
      cardHeight = cardHeight,
      includeHorizontalPadding = includeHorizontalPadding,
      modifier = modifier,
      nextTrackTitle = nextTrackTitle,
      onClick = {
        if (heroToDisplay.video.isAudio) {
          if (isCurrentlyInSession) {
            if (inAppMusicSheet?.expand() == true) return@HeroSpotlightCard
            if (PlaybackSession.isInitialized) {
              val intent = Intent(context, PlayerActivity::class.java).apply {
                action = MediaPlaybackService.ACTION_OPEN_PLAYER
                putExtra("is_audio", true)
                putExtra("internal_launch", true)
                putExtra("launch_source", "audio_pulsing")
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
              }
              runCatching { context.startActivity(intent) }
              return@HeroSpotlightCard
            }
          }
          onPlayMedia(heroToDisplay.video, audioResumePos.takeIf { it > 0.0 }, sortedAudioByTitle.map { it.video })
        } else {
          onPlayMedia(heroToDisplay.video, audioResumePos.takeIf { it > 0.0 }, videoItems.map { it.video })
        }
      },
      onLongClick = {
        if (heroToDisplay.video.isAudio) {
          if (PlaybackSession.isInitialized) {
            val intent = Intent(context, PlayerActivity::class.java).apply {
              action = MediaPlaybackService.ACTION_OPEN_PLAYER
              putExtra("is_audio", true)
              putExtra("internal_launch", true)
              putExtra("launch_source", "audio_pulsing")
              flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            try {
              context.startActivity(intent)
            } catch (_: Exception) {}
          } else {
            onPlayMedia(heroToDisplay.video, audioResumePos.takeIf { it > 0.0 }, sortedAudioByTitle.map { it.video })
          }
        } else {
          onVideoAction(heroToDisplay.video)
        }
      },
      onPrevious = {
        if (isCurrentlyInSession) {
          val prev = PlaybackSession.playPrevious()
          if (prev == null && sortedAudioByTitle.isNotEmpty()) {
            val currIdx = sortedAudioByTitle.indexOfFirst { matchesPlaybackItem(it.video, currentSessionItem) }
            if (currIdx >= 0) {
              val prevIdx = (currIdx - 1 + sortedAudioByTitle.size) % sortedAudioByTitle.size
              playAudioInBackground(sortedAudioByTitle[prevIdx].video, null)
            }
          }
        } else if (sortedAudioByTitle.isNotEmpty()) {
          val currIdx = sortedAudioByTitle.indexOfFirst { it.video.path == heroToDisplay.video.path }
          val prevIdx = if (currIdx >= 0) (currIdx - 1 + sortedAudioByTitle.size) % sortedAudioByTitle.size else 0
          playAudioInBackground(sortedAudioByTitle[prevIdx].video, null)
        }
      },
      onPlayPause = {
        if (isCurrentlyInSession) {
          val currentPaused = PlaybackSession.propBoolean["pause"].value ?: false
          PlaybackSession.setPropertyBoolean("pause", !currentPaused)
        } else {
          playAudioInBackground(heroToDisplay.video, resolveAudioResumePos().takeIf { it > 0.0 })
        }
      },
      onNext = {
        if (isCurrentlyInSession) {
          val next = PlaybackSession.playNext()
          if (next == null && sortedAudioByTitle.isNotEmpty()) {
            val currIdx = sortedAudioByTitle.indexOfFirst { matchesPlaybackItem(it.video, currentSessionItem) }
            if (currIdx >= 0) {
              val nextIdx = (currIdx + 1) % sortedAudioByTitle.size
              playAudioInBackground(sortedAudioByTitle[nextIdx].video, null)
            }
          }
        } else if (sortedAudioByTitle.isNotEmpty()) {
          val currIdx = sortedAudioByTitle.indexOfFirst { it.video.path == heroToDisplay.video.path }
          val nextIdx = if (currIdx >= 0) (currIdx + 1) % sortedAudioByTitle.size else 0
          playAudioInBackground(sortedAudioByTitle[nextIdx].video, null)
        }
      },
    )
  }

  Box(
    modifier = modifier.fillMaxWidth(),
  ) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(bottom = 14.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    HomeGreetingBanner(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    )

    // 0. Panoramic Spotlight Hero Box / Landscape Dual Hero Single Row
    if (hasDualHeroLandscape) {
      val video = spotlightItem.video
      val resumePos =
        spotlightItem.timeRemaining?.let { rem ->
          ((video.duration / 1000L) - rem).coerceAtLeast(0L).toDouble()
        } ?: run {
          val pct = spotlightItem.progressPercentage ?: 0f
          if (pct > 0f && video.duration > 0L) {
            (((pct * video.duration) / 1000L).toLong()).toDouble()
          } else 0.0
        }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Left: Hero Spotlight Card
        HeroSpotlightBox(
          spotlightItem = spotlightItem,
          resumePos = resumePos,
          heroSpotlightSeekbarStyle = heroSpotlightSeekbarStyle,
          onPlayMedia = onPlayMedia,
          onVideoAction = onVideoAction,
          videoItems = videoItems,
          cardHeight = landscapeHeroHeight,
          modifier = Modifier.weight(1f),
        )

        // Right: Audio Pulsing Hero Spotlight Card
        RenderAudioPulsingCard(
          modifier = Modifier.weight(1f),
          cardHeight = landscapeHeroHeight,
          includeHorizontalPadding = false,
        )
      }
    } else if (showSpotlight && spotlightItem != null) {
      val video = spotlightItem.video
      val resumePos =
        spotlightItem.timeRemaining?.let { rem ->
          ((video.duration / 1000L) - rem).coerceAtLeast(0L).toDouble()
        } ?: run {
          val pct = spotlightItem.progressPercentage ?: 0f
          if (pct > 0f && video.duration > 0L) {
            (((pct * video.duration) / 1000L).toLong()).toDouble()
          } else 0.0
        }

      Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
      ) {
        HeroSpotlightBox(
          spotlightItem = spotlightItem,
          resumePos = resumePos,
          heroSpotlightSeekbarStyle = heroSpotlightSeekbarStyle,
          onPlayMedia = onPlayMedia,
          onVideoAction = onVideoAction,
          videoItems = videoItems,
          cardHeight = portraitHeroHeight,
          modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 800.dp)
            .padding(horizontal = 16.dp),
        )
      }
    }

    // Reorderable sections identical to BentoFusion
    val defaults = listOf("VIDEO", "PULSING", "MUSIC")
    val orderedSections = remember(sectionOrder) {
      (sectionOrder.filter { it in defaults } + defaults).distinct()
    }

    orderedSections.forEach { sectionId ->
      when (sectionId) {
        "VIDEO" -> {
          // Movies / Videos Carousel Rail (series episodes merged to match Movies tab)
          if (showVideoRail && groupedVideoItems.isNotEmpty()) {
            HorizonRailSection(
              title = "Movies / Videos",
              icon = "🎬",
              accentColor = MaterialTheme.colorScheme.primary,
              count = groupedVideoItems.size,
              style = dualHorizonHeaderStyle,
              onSeeAllClick = onFilterSelected?.let { cb -> { cb(MediaLibraryType.Video) } },
            ) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                itemsIndexed(items = groupedVideoItems, key = { idx, item -> "${item.video.path}#$idx" }, contentType = { _, _ -> "bento_video" }) { _, item ->
                  val mergedEpisodes = seriesEpisodesByRepPath[item.video.path]
                  BentoHorizonVideoCard(
                    item = item,
                    mergedSeriesEpisodes = mergedEpisodes,
                    scale = videoRailScale,
                    onClick = {
                      val queue = mergedEpisodes?.map { it.video } ?: groupedVideoItems.map { it.video }
                      onPlayMedia(item.video, null, queue)
                    },
                    onLongClick = { onVideoAction(item.video) },
                    modifier = mediaItemMotion(),
                  )
                }
              }
            }
          }
        }
        "PULSING" -> {
          // Audio Pulsing Hero Spotlight Card (skipped in landscape if already shown in dual hero row)
          if (!hasDualHeroLandscape && showAudioPulsing && heroToDisplay != null) {
            RenderAudioPulsingCard(
              cardHeight = if (isLandscape) landscapeHeroHeight else null,
            )
          }
        }
        "MUSIC" -> {
          // Music Rail (ALL songs sorted by title)
          if (showMusicRail && sortedAudioByTitle.isNotEmpty()) {
            HorizonRailSection(
              title = "Music",
              icon = "🎵",
              accentColor = MaterialTheme.colorScheme.tertiary,
              count = sortedAudioByTitle.size,
              style = dualHorizonHeaderStyle,
              onSeeAllClick = onFilterSelected?.let { cb -> { cb(MediaLibraryType.Audio) } },
            ) {
              LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                itemsIndexed(items = sortedAudioByTitle, key = { idx, item -> "${item.video.path}#$idx" }, contentType = { _, _ -> "bento_audio" }) { _, item ->
                  BentoHorizonAudioCard(
                    item = item,
                    scale = musicRailScale,
                    onClick = { playAudioInBackground(item.video, null) },
                    onLongClick = { onVideoAction(item.video) },
                    modifier = mediaItemMotion(),
                  )
                }
              }
            }
          }
        }
      }
    }
  }
  }
}

/**
 * Dual-Horizon Rails component
 * Provides synchronized horizontal media rails:
 * 1. Upper Rail: Music (ALL songs sorted by title)
 * 2. Lower Rail: Movies / Videos
 * 3. Bottom Rail: Recently Played (recent 10 files audio + video combined)
 */
@Composable
fun DualHorizonRails(
  videosWithInfo: List<VideoWithPlaybackInfo>,
  onPlayMedia: (Video, Double?, List<Video>?) -> Unit = { _, _, _ -> },
  onItemLongClick: ((Video) -> Unit)? = null,
  onFilterSelected: ((MediaLibraryType) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val browserPreferences = koinInject<BrowserPreferences>()
  val showVideoRail by browserPreferences.dualHorizonShowVideoRail.collectAsState()
  val dualHorizonHeaderStyle by browserPreferences.dualHorizonHeaderStyle.collectAsState()
  val showMusicRail by browserPreferences.dualHorizonShowMusicRail.collectAsState()
  val movieMetadataRepo = koinInject<MovieMetadataRepository>()
  val movieMetadataRevision by movieMetadataRepo.metadataRevision.collectAsState()
  val movieExcludedFolders by browserPreferences.movieExcludedFolders.collectAsState()

  val movieRailItems = remember(videosWithInfo, movieMetadataRevision, movieExcludedFolders) {
    filterMovieSubCategoryItems(videosWithInfo, movieMetadataRepo, movieExcludedFolders)
  }
  val (groupedVideoItems, seriesEpisodesByRepPath) = remember(movieRailItems) {
    groupHomeVideoItemsForRail(movieRailItems)
  }
  val allAudioItems = remember(videosWithInfo) {
    videosWithInfo.filter { it.video.isAudio }
  }

  // Music Rail: ALL songs sorted by title
  val sortedAudioByTitle = remember(allAudioItems) {
    allAudioItems.sortedWith { a, b ->
      val titleA = if (a.video.title.isNotBlank()) a.video.title else FileTypeUtils.stripExtension(a.video.displayName)
      val titleB = if (b.video.title.isNotBlank()) b.video.title else FileTypeUtils.stripExtension(b.video.displayName)
      SortUtils.NaturalOrderComparator.DEFAULT.compare(titleA, titleB)
    }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    // 1. Movies / Videos (series episodes merged to match Movies tab)
    if (showVideoRail && groupedVideoItems.isNotEmpty()) {
      HorizonRailSection(
        title = "Movies / Videos",
        icon = "🎬",
        accentColor = MaterialTheme.colorScheme.primary,
        count = groupedVideoItems.size,
        style = dualHorizonHeaderStyle,
      ) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          itemsIndexed(
            items = groupedVideoItems,
            key = { idx, item -> "${item.video.path}#$idx" },
            contentType = { _, _ -> "bento_video" },
          ) { _, item ->
            val mergedEpisodes = seriesEpisodesByRepPath[item.video.path]
            BentoHorizonVideoCard(
              item = item,
              mergedSeriesEpisodes = mergedEpisodes,
              onClick = {
                val queue = mergedEpisodes?.map { it.video } ?: groupedVideoItems.map { it.video }
                onPlayMedia(item.video, null, queue)
              },
              onLongClick = onItemLongClick?.let { { it(item.video) } },
              modifier = mediaItemMotion(),
            )
          }
        }
      }
    }

    // 2. Music (ALL songs sorted by title)
    if (showMusicRail && sortedAudioByTitle.isNotEmpty()) {
      HorizonRailSection(
        title = "Music",
        icon = "🎵",
        accentColor = MaterialTheme.colorScheme.tertiary,
        count = sortedAudioByTitle.size,
        style = dualHorizonHeaderStyle,
      ) {
        LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          itemsIndexed(
            items = sortedAudioByTitle,
            key = { idx, item -> "${item.video.path}#$idx" },
            contentType = { _, _ -> "bento_audio" },
          ) { _, item ->
            BentoHorizonAudioCard(
              item = item,
              onClick = { onPlayMedia(item.video, null, sortedAudioByTitle.map { it.video }) },
              onLongClick = onItemLongClick?.let { { it(item.video) } },
              modifier = mediaItemMotion(),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HorizonRailSection(
  title: String,
  icon: String,
  accentColor: Color,
  count: Int,
  style: DualHorizonHeaderStyle = DualHorizonHeaderStyle.LiquidCapsule,
  onSeeAllClick: (() -> Unit)? = null,
  content: @Composable () -> Unit,
) {
  val isMusic = title.contains("Music", ignoreCase = true)
  val subtitleLabel = if (isMusic) "Lossless soundstage" else "Cinema collection"
  val wallpaperActive = LocalAppWallpaperActive.current
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val borderScale = rememberSurfaceBorderScale()
  val headerBaseColor = surfaceStyle.styledSolidBackground(
    isDark = isDark,
    fallbackColor = Color.Black.copy(alpha = if (wallpaperActive) 0.64f else 0.16f),
    wallpaperActive = wallpaperActive,
  )
  val capsuleBg = if (wallpaperActive) {
    lerp(headerBaseColor, accentColor, 0.18f)
  } else {
    accentColor.copy(alpha = 0.16f)
  }
  val seeAllBg = if (wallpaperActive) {
    lerp(headerBaseColor, accentColor, 0.14f)
  } else {
    accentColor.copy(alpha = 0.12f)
  }
  val headingShadow = if (wallpaperActive) {
    androidx.compose.ui.graphics.Shadow(
      color = Color.Black.copy(alpha = 0.88f),
      offset = androidx.compose.ui.geometry.Offset(0f, 1.5f),
      blurRadius = 6f,
    )
  } else null
  val headerTextColor = if (wallpaperActive) Color.White else MaterialTheme.colorScheme.onSurface
  val safeAccentForText =
    if (!isDark && !wallpaperActive && accentColor.luminance() > 0.50f) Color(0xFF141414) else accentColor
  val seeAllTextColor = if (wallpaperActive) Color.White else safeAccentForText
  val badgeTextColor = if (wallpaperActive) Color.White else safeAccentForText

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.weight(1f)) {
      when (style) {
        // 1. Liquid Glass Aura Capsule (Adapts cleanly to Retro 0dp hard-bordered style)
        DualHorizonHeaderStyle.LiquidCapsule -> {
          val capRetro = surfaceStyle.retroPaletteOrNull()
          val capSig = surfaceStyle.signaturePaletteOrNull()
          val capDashed = capSig?.takeIf { it.useDashedBorders }
          val capCorner = capSig?.controlCornerRadius ?: 999.dp
          val capShape = when {
            capRetro != null -> RoundedCornerShape(0.dp)
            capSig != null -> RoundedCornerShape(capCorner)
            else -> RoundedCornerShape(999.dp)
          }
          val countShape = when {
            capRetro != null -> RoundedCornerShape(0.dp)
            capSig != null -> RoundedCornerShape((capCorner / 2f).coerceAtLeast(2.dp))
            else -> RoundedCornerShape(999.dp)
          }
          Surface(
            shape = capShape,
            color = capRetro?.surfaceAlt ?: capSig?.surfaceAlt ?: capsuleBg,
            border =
              when {
                capDashed != null -> null
                capRetro != null -> BorderStroke(width = 2.dp, color = capRetro.border)
                capSig != null -> capSig.toBorderStroke(borderScale)
                else -> BorderStroke(
                  width = 1.dp,
                  color = Color.White.copy(alpha = if (wallpaperActive) 0.22f else 0.14f),
                )
              },
            shadowElevation = if (capRetro != null || capSig != null || !isDark || surfaceStyle == app.video.player.preferences.SurfaceInterfaceStyle.MinimalOutline) 0.dp else 4.dp,
            modifier =
              Modifier
                .then(
                  if (capRetro != null || capSig?.hardShadowColor != null) Modifier.padding(end = 2.dp, bottom = 2.dp)
                  else Modifier,
                )
                .then(
                  when {
                    capRetro != null -> Modifier.retroHardShadow(surfaceStyle, offset = 2.dp)
                    capSig?.hardShadowColor != null ->
                      Modifier.neoBrutalShadow(surfaceStyle, offset = 2.dp, cornerRadius = capCorner)
                    else -> Modifier
                  },
                )
                .softClayHighlight(surfaceStyle, cornerRadius = if (capSig != null) capCorner else 20.dp)
                .then(
                  if (capDashed != null) {
                    Modifier.voidDashedBorder(
                      enabled = true,
                      color = capDashed.border.copy(
                        alpha = if (capDashed.borderRespectsScale) (capDashed.border.alpha * borderScale).coerceIn(0f, 1f) else capDashed.border.alpha,
                      ),
                      cornerRadius = capCorner,
                      strokeWidth = capDashed.borderWidth,
                    )
                  } else {
                    Modifier
                  },
                ),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              Text(
                text = icon,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
              )
              Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 15.sp,
                  letterSpacing = 0.4.sp,
                  shadow = if (capRetro != null || capSig != null) null else headingShadow,
                ),
                color = capRetro?.ink ?: capSig?.ink ?: headerTextColor,
              )
            }
          }
        }

        // 2. Cyber Glow Pillar
        DualHorizonHeaderStyle.CyberPillar -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Box(
              modifier = Modifier
                .width(4.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accentColor),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 16.sp,
                  letterSpacing = (-0.2).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = subtitleLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 10.sp,
                  letterSpacing = 1.sp,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
              )
            }
          }
        }

        // 3. Frosted Bento Strip
        DualHorizonHeaderStyle.BentoStrip -> {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Surface(
                  shape = RoundedCornerShape(10.dp),
                  color = accentColor.copy(alpha = 0.20f),
                  border = BorderStroke(1.dp, accentColor.copy(alpha = 0.40f)),
                  modifier = Modifier.size(30.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(text = icon, fontSize = 14.sp)
                  }
                }
                Text(
                  text = title,
                  style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                  ),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }

              if (onSeeAllClick != null) {
                Text(
                  text = "See all ›",
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  color = accentColor,
                  modifier = Modifier
                    .clickable { onSeeAllClick() }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                )
              }
            }
          }
        }

        // 4. Fluid Pulse Dot
        DualHorizonHeaderStyle.FluidPulse -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Box(
              modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(accentColor),
            )
            Text(
              text = title,
              style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp,
                letterSpacing = (-0.3).sp,
              ),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        // 5. Studio Luxury Aperture
        DualHorizonHeaderStyle.StudioLuxury -> {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = subtitleLabel.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 9.sp,
                  letterSpacing = 1.4.sp,
                ),
                color = accentColor,
              )
              Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(
                  fontWeight = FontWeight.Black,
                  fontSize = 18.sp,
                  letterSpacing = (-0.4).sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
      }
      if (onSeeAllClick != null && style != DualHorizonHeaderStyle.BentoStrip) {
        val seeRetro = surfaceStyle.retroPaletteOrNull()
        val seeSig = surfaceStyle.signaturePaletteOrNull()
        val seeDashed = seeSig?.takeIf { it.useDashedBorders }
        val seeCorner = when {
          seeRetro != null -> 0.dp
          seeSig != null -> (seeSig.controlCornerRadius * 0.55f).coerceAtLeast(2.dp)
          else -> 999.dp
        }
        val seeShape = when {
          seeRetro != null -> RoundedCornerShape(0.dp)
          seeSig != null -> RoundedCornerShape(seeCorner)
          else -> CircleShape
        }
        val hasSeeShadow = seeRetro != null || seeSig?.hardShadowColor != null
        val seeInk = when {
          wallpaperActive -> Color.White
          seeRetro != null -> seeRetro.ink
          seeSig != null -> seeSig.ink
          else -> MaterialTheme.colorScheme.onSurface
        }
        val seeBg = when {
          seeRetro != null -> seeRetro.surface
          seeSig != null -> seeSig.surface
          wallpaperActive -> Color.Black.copy(alpha = 0.45f)
          else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val seeBorderColor = when {
          seeRetro != null -> seeRetro.border
          seeSig != null -> seeSig.border.copy(
            alpha = if (seeSig.borderRespectsScale) (seeSig.border.alpha * borderScale).coerceIn(0f, 1f) else seeSig.border.alpha,
          )
          wallpaperActive -> Color.White.copy(alpha = 0.24f)
          else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f * borderScale)
        }
        Box(
          modifier = Modifier
            .then(if (hasSeeShadow) Modifier.padding(end = 1.5.dp, bottom = 1.5.dp) else Modifier)
            .then(
              when {
                seeRetro != null -> Modifier.retroHardShadow(surfaceStyle, offset = 1.5.dp)
                seeSig?.hardShadowColor != null ->
                  Modifier.neoBrutalShadow(surfaceStyle, offset = 1.5.dp, cornerRadius = seeCorner)
                else -> Modifier
              },
            )
            .clip(seeShape)
            .background(seeBg, seeShape)
            .then(Modifier.softClayHighlight(surfaceStyle, cornerRadius = seeCorner))
            .then(
              when {
                seeRetro != null -> Modifier.border(1.5.dp, seeBorderColor, seeShape)
                seeDashed != null -> Modifier.voidDashedBorder(
                  enabled = true,
                  color = seeBorderColor,
                  cornerRadius = seeCorner,
                  strokeWidth = 0.85.dp,
                  dashLength = 2.5.dp,
                  gapLength = 2.dp,
                )
                seeSig != null && (!seeSig.borderRespectsScale || borderScale > 0f) ->
                  Modifier.border(if (!seeSig.borderRespectsScale) 1.25.dp else 0.9.dp, seeBorderColor, seeShape)
                seeSig == null && (wallpaperActive || borderScale > 0f) ->
                  Modifier.border(0.75.dp, seeBorderColor, seeShape)
                else -> Modifier
              },
            )
            .clickable(onClick = onSeeAllClick)
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "See all ›",
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              fontSize = 11.sp,
            ),
            color = seeInk,
            maxLines = 1,
          )
        }
      }
    }

    content()
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BentoHorizonVideoCard(
  item: VideoWithPlaybackInfo,
  mergedSeriesEpisodes: List<VideoWithPlaybackInfo>? = null,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  scale: Float = 1.0f,
  modifier: Modifier = Modifier,
) {
  val video = item.video
  val progress = item.progressPercentage

  val playbackSessionState by PlaybackSession.state.collectAsState()
  val livePositionSec by PlaybackSession.propInt["time-pos"].collectAsState()
  val liveDurationSec by PlaybackSession.propInt["duration"].collectAsState()

  val isCurrentlyInSession = remember(playbackSessionState.currentItem, video) {
    matchesPlaybackItem(video, playbackSessionState.currentItem)
  }

  val effectiveProgress = if (isCurrentlyInSession && livePositionSec != null && livePositionSec!! >= 0) {
    val totalSec = if (liveDurationSec != null && liveDurationSec!! > 0) liveDurationSec!!.toLong() else (video.duration / 1000L).coerceAtLeast(0L)
    if (totalSec > 0L) (livePositionSec!!.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f) else progress
  } else {
    progress
  }

  val haptics = LocalHapticFeedback.current
  val cardSurfaceStyle = rememberSurfaceInterfaceStyle()
  val cardRetro = cardSurfaceStyle.retroPaletteOrNull()
  val cardSig = cardSurfaceStyle.signaturePaletteOrNull()
  val cardIsDark = rememberSurfaceIsDark()
  val cardRadius = cardSig?.cardCornerRadius ?: 18.dp
  val cardShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(cardRadius)
  val cardWidth = (216f * scale.coerceIn(0.7f, 1.3f)).dp
  val thumbHeight = (122f * scale.coerceIn(0.7f, 1.3f)).dp

  Card(
    modifier = modifier
      .width(cardWidth)
      .then(
        when {
          cardRetro != null -> Modifier.retroHardShadow(cardSurfaceStyle, offset = 2.dp)
          cardSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(cardSurfaceStyle, offset = 2.dp, cornerRadius = cardRadius)
          else -> Modifier
        },
      )
      .clip(cardShape)
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick?.let { action ->
          {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            action()
          }
        },
      ),
    shape = cardShape,
    colors = CardDefaults.cardColors(
      containerColor =
        when {
          cardRetro != null -> cardRetro.surfaceAlt
          cardSig != null -> cardSig.surface
          cardIsDark -> Color(0xFF0D0D10)
          else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
    ),
    border = when {
      cardRetro != null -> BorderStroke(2.dp, cardRetro.border)
      cardSig != null -> cardSig.toBorderStroke(rememberSurfaceBorderScale())
      else -> BorderStroke(
        1.dp,
        if (cardIsDark) Color.White.copy(alpha = 0.10f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
      )
    },
  ) {
    Column(modifier = Modifier.fillMaxWidth().softClayHighlight(cardSurfaceStyle, cornerRadius = cardRadius)) {
      val videoArtShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = cardRadius, topEnd = cardRadius)
      val videoBadgeShape = when {
        cardRetro != null -> RoundedCornerShape(0.dp)
        cardSig != null -> RoundedCornerShape((cardSig.controlCornerRadius / 2f).coerceAtLeast(2.dp))
        else -> RoundedCornerShape(6.dp)
      }
      // 16:9 Thumbnail Area
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(thumbHeight)
          .clip(videoArtShape),
      ) {
        BentoMediaThumbnail(
          video = video,
          modifier = Modifier.fillMaxSize(),
          showPlayOverlay = false,
        )

        // Bottom seek/progress indicator
        if (effectiveProgress != null && effectiveProgress > 0f) {
          LinearProgressIndicator(
            progress = { effectiveProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(3.5.dp)
              .align(Alignment.BottomCenter),
            color = if (isCurrentlyInSession) Color(0xFF00E5FF) else MaterialTheme.colorScheme.primary,
            trackColor = Color.Black.copy(alpha = 0.4f),
          )
        }
      }

      // Metadata Area (flat, no decorative gradient)
      val movieMetadataRepo = koinInject<MovieMetadataRepository>()
      val metadataRevision by movieMetadataRepo.metadataRevision.collectAsState()
      val isMergedSeries = !mergedSeriesEpisodes.isNullOrEmpty()
      val episodeTag = remember(video.displayName, mergedSeriesEpisodes) {
        if (!mergedSeriesEpisodes.isNullOrEmpty()) {
          buildHomeSeriesSeasonBadge(mergedSeriesEpisodes)
        } else {
          extractEpisodeTag(video.displayName)
        }
      }
      val cleanTitle = remember(video.path, video.displayName, isMergedSeries, metadataRevision) {
        val baseTitle = cleanHomeMediaTitle(FileTypeUtils.stripExtension(video.displayName))
        if (isMergedSeries) {
          val cachedTitle = movieMetadataRepo.getMemoryCachedMetadata(video)?.title?.takeIf { it.isNotBlank() }
          cachedTitle ?: baseTitle
            .replace(HOME_SERIES_EP_SUFFIX_REGEX, "")
            .trim(' ', '-', '–', '—', '.', '_')
            .ifBlank { baseTitle }
        } else {
          baseTitle
        }
      }
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = cleanTitle,
            style = MaterialTheme.typography.titleSmall.copy(
              fontSize = 14.5.sp,
              fontWeight = FontWeight.Bold,
              lineHeight = 19.sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (episodeTag != null && !cleanTitle.contains(episodeTag, ignoreCase = true)) {
            Text(
              text = episodeTag,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
              ),
              color = MaterialTheme.colorScheme.primary,
              maxLines = 1,
            )
          }
          if (progress != null && progress > 0f && item.isWatched) {
            val checkCorner = when {
              cardRetro != null -> 0.dp
              cardSig != null -> (cardSig.controlCornerRadius * 0.45f).coerceIn(2.dp, 6.dp)
              else -> 6.dp
            }
            val checkShape = RoundedCornerShape(checkCorner)
            val hasHardShadow = cardRetro != null || cardSig?.hardShadowColor != null
            val checkBg = if (cardIsDark) Color(0xFF16A34A) else Color(0xFF2E7D32)
            val checkBorder = when {
              cardRetro != null -> BorderStroke(1.5.dp, cardRetro.border)
              cardSig != null -> BorderStroke(cardSig.borderWidth.coerceAtMost(1.5.dp), cardSig.border)
              else -> null
            }
            Box(
              modifier = Modifier
                .padding(
                  end = if (hasHardShadow) 1.5.dp else 0.dp,
                  bottom = if (hasHardShadow) 1.5.dp else 0.dp,
                )
                .then(
                  when {
                    cardRetro != null -> Modifier.retroHardShadow(cardSurfaceStyle, offset = 1.5.dp)
                    cardSig?.hardShadowColor != null ->
                      Modifier.neoBrutalShadow(cardSurfaceStyle, offset = 1.5.dp, cornerRadius = checkCorner)
                    else -> Modifier
                  },
                )
                .size(if (hasHardShadow) 17.dp else 18.dp)
                .clip(checkShape)
                .background(checkBg, checkShape)
                .then(if (checkBorder != null) Modifier.border(checkBorder, checkShape) else Modifier),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Check,
                contentDescription = "Completed",
                tint = Color.White,
                modifier = Modifier.size(12.dp),
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BentoHorizonAudioCard(
  item: VideoWithPlaybackInfo,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  scale: Float = 1.0f,
  modifier: Modifier = Modifier,
) {
  val video = item.video
  val progress = item.progressPercentage
  val originalCodec = remember(video) { getAudioCodec(video) }
  val displayTime = remember(video.durationFormatted) {
    video.durationFormatted.ifBlank { "00:00" }
  }
  val playbackSessionState by PlaybackSession.state.collectAsState()
  val livePositionSec by PlaybackSession.propInt["time-pos"].collectAsState()
  val liveDurationSec by PlaybackSession.propInt["duration"].collectAsState()
  val isCurrentlyInSession = remember(playbackSessionState.currentItem, video) {
    matchesPlaybackItem(video, playbackSessionState.currentItem)
  }
  val effectiveProgress = if (isCurrentlyInSession && livePositionSec != null && livePositionSec!! >= 0) {
    val totalSec = if (liveDurationSec != null && liveDurationSec!! > 0) liveDurationSec!!.toLong() else (video.duration / 1000L).coerceAtLeast(0L)
    if (totalSec > 0L) (livePositionSec!!.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f) else progress
  } else {
    progress
  }
  val haptics = LocalHapticFeedback.current
  val audioPreferences = koinInject<app.video.player.preferences.AudioPreferences>()
  val indicatorStyle by audioPreferences.musicPlayingIndicatorStyle.collectAsState()
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val isPlaybackActive = paused != true
  val cardSurfaceStyle = rememberSurfaceInterfaceStyle()
  val cardRetro = cardSurfaceStyle.retroPaletteOrNull()
  val cardSig = cardSurfaceStyle.signaturePaletteOrNull()
  val cardDashed = cardSig?.takeIf { it.useDashedBorders }
  val cardBorderScale = rememberSurfaceBorderScale()
  val cardIsDark = rememberSurfaceIsDark()
  val audioRadius = cardSig?.cardCornerRadius ?: 18.dp
  val audioCardShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(audioRadius)
  val audioArtShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = audioRadius, topEnd = audioRadius)
  val audioBadgeShape = when {
    cardRetro != null -> RoundedCornerShape(0.dp)
    cardSig != null -> RoundedCornerShape((cardSig.controlCornerRadius / 2f).coerceAtLeast(2.dp))
    else -> RoundedCornerShape(6.dp)
  }
  val cardWidth = (164f * scale.coerceIn(0.7f, 1.3f)).dp
  val thumbHeight = (186f * scale.coerceIn(0.7f, 1.3f)).dp

  Card(
    modifier = modifier
      .width(cardWidth)
      .then(
        if (cardRetro != null || cardSig?.hardShadowColor != null) Modifier.padding(end = 2.dp, bottom = 2.dp)
        else Modifier,
      )
      .then(
        when {
          cardRetro != null -> Modifier.retroHardShadow(cardSurfaceStyle, offset = 2.dp)
          cardSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(cardSurfaceStyle, offset = 2.dp, cornerRadius = audioRadius)
          else -> Modifier
        },
      )
      .clip(audioCardShape)
      .then(
        if (cardDashed != null) {
          Modifier.voidDashedBorder(
            enabled = true,
            color = if (isCurrentlyInSession) cardDashed.primary else cardDashed.border.copy(
              alpha = if (cardDashed.borderRespectsScale) (cardDashed.border.alpha * cardBorderScale).coerceIn(0f, 1f) else cardDashed.border.alpha,
            ),
            cornerRadius = audioRadius,
            strokeWidth = if (isCurrentlyInSession) 1.5.dp else cardDashed.borderWidth,
          )
        } else {
          Modifier
        },
      )
      .combinedClickable(
        onClick = onClick,
        onLongClick = onLongClick?.let { action ->
          {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            action()
          }
        },
      ),
    shape = audioCardShape,
    colors = CardDefaults.cardColors(
      containerColor =
        when {
          cardRetro != null -> if (isCurrentlyInSession) cardRetro.surfaceHighest else cardRetro.surfaceAlt
          cardSig != null -> if (isCurrentlyInSession) cardSig.surfaceHighest else cardSig.surface
          isCurrentlyInSession -> if (cardIsDark) Color(0xFF151920) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
          cardIsDark -> Color(0xFF0D0D10)
          else -> MaterialTheme.colorScheme.surfaceContainerLow
        },
    ),
    border = when {
      cardDashed != null -> null
      cardRetro != null -> BorderStroke(if (isCurrentlyInSession) 2.5.dp else 2.dp, if (isCurrentlyInSession) cardRetro.primary else cardRetro.border)
      cardSig != null -> if (isCurrentlyInSession) BorderStroke(cardSig.borderWidth.coerceAtLeast(1.5.dp), cardSig.primary) else cardSig.toBorderStroke(cardBorderScale)
      else -> BorderStroke(
        width = if (isCurrentlyInSession) 1.5.dp else 1.dp,
        color = when {
          isCurrentlyInSession -> MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
          cardIsDark -> Color.White.copy(alpha = 0.10f)
          else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        },
      )
    },
  ) {
    Column(modifier = Modifier.fillMaxWidth().softClayHighlight(cardSurfaceStyle, cornerRadius = audioRadius)) {
      // Artwork Area - Wider Portrait Music Poster
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(thumbHeight)
          .clip(audioArtShape),
      ) {
        BentoMediaThumbnail(
          video = video,
          modifier = Modifier.fillMaxSize(),
          showPlayOverlay = false,
        )

        if (isCurrentlyInSession) {
          MiniEqualizerBadge(
            isPlaying = isPlaybackActive,
            modifier = Modifier
              .align(Alignment.TopEnd)
              .padding(7.dp),
          )
        }

        // Top-left Lossless / Original Audio Codec Badge
        Surface(
          modifier = Modifier
            .padding(7.dp)
            .align(Alignment.TopStart),
          shape = audioBadgeShape,
          color = cardRetro?.surfaceAlt ?: Color.Black.copy(alpha = 0.78f),
          border =
            if (cardRetro != null) {
              BorderStroke(1.5.dp, cardRetro.border)
            } else {
              BorderStroke(0.6.dp, Color.White.copy(alpha = 0.28f))
            },
        ) {
          Text(
            text = originalCodec,
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 9.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = cardRetro?.ink ?: Color.White,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
          )
        }

        // Mini progress indicator on thumbnail if track is playing or in progress
        if (effectiveProgress != null && effectiveProgress > 0f && (!item.isWatched || isCurrentlyInSession)) {
          LinearProgressIndicator(
            progress = { effectiveProgress },
            modifier = Modifier
              .fillMaxWidth()
              .height(3.5.dp)
              .align(Alignment.BottomCenter),
            color = if (isCurrentlyInSession) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
            trackColor = Color.Transparent,
          )
        }
      }

      // Metadata Area (flat, no decorative gradient)
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        val (artist, rawTitle) = SortUtils.getAudioArtistAndTitle(video)
        val cleanAudioTitle = remember(rawTitle) {
          app.video.player.ui.browser.music.cleanDisplayMusicTitle(
            rawTitle.trimEnd { it in "-–—|:,( " }.ifBlank { rawTitle },
          )
        }
        val audioSubtitle = listOfNotNull(
          artist.takeIf { it.isNotBlank() },
          displayTime.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        Text(
          text = cleanAudioTitle,
          style = MaterialTheme.typography.titleSmall.copy(
            fontSize = 14.sp,
            fontWeight = if (isCurrentlyInSession) FontWeight.ExtraBold else FontWeight.Bold,
            lineHeight = 18.sp,
          ),
          color = if (isCurrentlyInSession) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (audioSubtitle.isNotBlank()) {
          Text(
            text = audioSubtitle,
            style = MaterialTheme.typography.bodySmall.copy(
              fontSize = 12.sp,
            ),
            color = if (isCurrentlyInSession) MaterialTheme.colorScheme.primary.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

private enum class BentoCardGesture {
  None,
  Tap,
  VerticalScroll,
  Drag,
  Cancelled,
}

@Composable
private fun HeroSpotlightBox(
  spotlightItem: VideoWithPlaybackInfo,
  resumePos: Double,
  heroSpotlightSeekbarStyle: HeroSpotlightSeekbarStyle,
  onPlayMedia: (Video, Double?, List<Video>) -> Unit,
  onVideoAction: (Video) -> Unit,
  videoItems: List<VideoWithPlaybackInfo>,
  cardHeight: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  val video = spotlightItem.video

  val playbackSessionState by PlaybackSession.state.collectAsState()
  val livePositionSec by PlaybackSession.propInt["time-pos"].collectAsState()
  val liveDurationSec by PlaybackSession.propInt["duration"].collectAsState()
  val isPaused by PlaybackSession.propBoolean["pause"].collectAsState()

  val isCurrentlyInSession = remember(playbackSessionState.currentItem, video) {
    matchesPlaybackItem(video, playbackSessionState.currentItem)
  }

  val totalSec = if (isCurrentlyInSession && liveDurationSec != null && liveDurationSec!! > 0) {
    liveDurationSec!!.toLong()
  } else {
    (video.duration / 1000L).coerceAtLeast(0L)
  }
  val durationMs = if (totalSec > 0L) totalSec * 1000L else video.duration.coerceAtLeast(0L)

  val currentPosSec = if (isCurrentlyInSession && livePositionSec != null && livePositionSec!! >= 0) {
    livePositionSec!!.toDouble()
  } else if (isCurrentlyInSession && resumePos > 0.0) {
    resumePos
  } else {
    null
  }

  val elapsedMs = currentPosSec?.let { (it * 1000.0).toLong().coerceIn(0L, durationMs.coerceAtLeast(1L)) }
    ?: (spotlightItem.progressPercentage?.let { (it * durationMs).toLong() }
    ?: spotlightItem.timeRemaining?.let { ((durationMs / 1000L) - it).coerceAtLeast(0L) * 1000L }
    ?: 0L)

  val progress = if (durationMs > 0L) (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
  val remainingMs = (durationMs - elapsedMs).coerceAtLeast(0L)
  val elapsedFormatted = VideoScanUtils.formatDuration(elapsedMs)
  val totalFormatted = if (totalSec > 0L) VideoScanUtils.formatDuration(totalSec * 1000L) else video.durationFormatted.ifBlank { VideoScanUtils.formatDuration(durationMs) }
  val remainingFormatted = VideoScanUtils.formatDuration(remainingMs)
  val progressPercent = (progress * 100f).roundToInt()

  val qualityBadge = remember(video.width, video.height, video.resolution, video.isAudio) {
    if (video.isAudio) {
      val ext = video.displayName.substringAfterLast('.', "").trim().uppercase()
      if (ext in listOf("FLAC", "ALAC", "WAV", "AIFF", "DSD")) "LOSSLESS" else null
    } else {
      val maxDim = maxOf(video.width, video.height)
      val minDim = minOf(video.width, video.height)
      val resUpper = video.resolution.uppercase()
      when {
        maxDim >= 3800 || minDim >= 2100 || resUpper.contains("4K") || resUpper.contains("2160") -> "4K ULTRA HD"
        maxDim >= 1900 || minDim >= 1000 || resUpper.contains("1080") || resUpper.contains("FHD") -> "1080P FHD"
        maxDim >= 1200 || minDim >= 700 || resUpper.contains("720") || resUpper.contains("HD") -> "720P HD"
        video.resolution.isNotBlank() -> video.resolution.uppercase()
        else -> null
      }
    }
  }

  val extensionBadge = remember(video.displayName) {
    val ext = video.displayName.substringAfterLast('.', "").trim().uppercase()
    if (ext.length in 2..5 && ext.all { it.isLetterOrDigit() }) ext else null
  }

  val runtimeFormatted = remember(totalSec, durationMs) {
    val sec = if (totalSec > 0L) totalSec else durationMs / 1000L
    if (sec <= 0L) ""
    else {
      val h = sec / 3600
      val m = (sec % 3600) / 60
      when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        m > 0 -> "${m}m"
        else -> "${sec}s"
      }
    }
  }

  val heroSurfaceStyle = rememberSurfaceInterfaceStyle()
  val heroRetro = heroSurfaceStyle.retroPaletteOrNull()
  val heroSig = heroSurfaceStyle.signaturePaletteOrNull()
  val heroDashed = heroSig?.takeIf { it.useDashedBorders }
  val heroBorderScale = rememberSurfaceBorderScale()
  val heroCorner = when {
    heroRetro != null -> 0.dp
    heroSig != null -> heroSig.cardCornerRadius
    else -> 22.dp
  }
  val heroShape = RoundedCornerShape(heroCorner)
  val hasHeroShadow = heroRetro != null || heroSig?.hardShadowColor != null
  Box(
    modifier = modifier
      .height(cardHeight)
      .then(if (hasHeroShadow) Modifier.padding(end = 2.5.dp, bottom = 2.5.dp) else Modifier)
      .then(
        when {
          heroRetro != null -> Modifier.retroHardShadow(heroSurfaceStyle, offset = 2.5.dp)
          heroSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(heroSurfaceStyle, offset = 2.5.dp, cornerRadius = heroCorner)
          else -> Modifier
        },
      )
      .clip(heroShape)
      .combinedClickable(
        onClick = {
          if (isCurrentlyInSession && PlaybackSession.isInitialized) {
            val intent = Intent(context, PlayerActivity::class.java).apply {
              flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            try {
              context.startActivity(intent)
            } catch (_: Exception) {
              onPlayMedia(video, resumePos.takeIf { it > 0.0 }, videoItems.map { it.video })
            }
          } else {
            onPlayMedia(video, resumePos.takeIf { it > 0.0 }, videoItems.map { it.video })
          }
        },
        onLongClick = {
          haptics.performHapticFeedback(HapticFeedbackType.LongPress)
          onVideoAction(video)
        },
      )
      .background(heroRetro?.surfaceAlt ?: heroSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest)
      .then(Modifier.softClayHighlight(heroSurfaceStyle, cornerRadius = heroCorner))
      .then(
        when {
          heroRetro != null -> Modifier.border(2.5.dp, heroRetro.border, heroShape)
          heroDashed != null -> Modifier.voidDashedBorder(
            enabled = true,
            color = heroDashed.border.copy(
              alpha = if (heroDashed.borderRespectsScale) (heroDashed.border.alpha * heroBorderScale).coerceIn(0f, 1f) else heroDashed.border.alpha,
            ),
            cornerRadius = heroCorner,
            strokeWidth = heroDashed.borderWidth,
          )
          heroSig != null ->
            heroSig.toBorderStroke(heroBorderScale)?.let { Modifier.border(it, heroShape) } ?: Modifier
          heroBorderScale > 0f ->
            Modifier.border(1.dp, Color.White.copy(alpha = 0.14f * heroBorderScale), heroShape)
          else -> Modifier
        },
      ),
  ) {
    // Backdrop Media Thumbnail (High definition for hero spotlight banner)
    BentoMediaThumbnail(
      video = video,
      modifier = Modifier.fillMaxSize(),
      showPlayOverlay = false,
      highDefinition = true,
    )

    // Gradient Shade Overlays
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(
              Color.Black.copy(alpha = 0.20f),
              Color.Black.copy(alpha = 0.62f),
              Color.Black.copy(alpha = 0.95f),
            ),
          ),
        ),
    )

    // Top Glass Tag
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Top status pill removed; only movie title, badges, and seekbar are shown.
    }

    // Bottom Hero Info & Seekbar (Concept 1: Premier Cinema with Smart Media Badges & Depth Typography)
    Column(
      modifier = Modifier
        .align(Alignment.BottomStart)
        .fillMaxWidth()
        .padding(
          horizontal = 16.dp,
          vertical = 12.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      val context = LocalContext.current
      var formatBadges by remember(video.path) {
        mutableStateOf(if (video.isAudio) emptyList() else app.video.player.ui.player.videoToFormatBadges(video))
      }
      if (!video.isAudio) {
        LaunchedEffect(video.path) {
          kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            app.video.player.utils.media.MediaInfoOps
              .getMediaInfoReport(context, video.uri, video.displayName)
              .onSuccess { report ->
                val overview = report.data.overviewBadges(video.displayName)
                if (overview.isNotEmpty()) {
                  formatBadges = overview
                }
              }
          }
        }
      }
      if (formatBadges.isNotEmpty()) {
      val appearancePreferences: app.video.player.preferences.AppearancePreferences = org.koin.compose.koinInject()
      val showContinueWatchingBadges by appearancePreferences.showContinueWatchingBadges.collectAsState()
      if (showContinueWatchingBadges) {
        app.video.player.ui.player.controls.components.MediaFormatBadges(
          badges = formatBadges,
          logoHeight = 14.dp,
          foreground = Color.White,
          background = Color.Black.copy(alpha = 0.6f),
        )
        }
      }

      // Smart Media Badges Row
      if (video.hasEmbeddedSubtitles) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (video.hasEmbeddedSubtitles) {
            Surface(
              shape = RoundedCornerShape(5.dp),
              color = Color.White.copy(alpha = 0.12f),
              border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.25f)),
            ) {
              Text(
                text = "CC",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 9.sp,
                  letterSpacing = 0.6.sp,
                ),
                color = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      val rawHeroTitle = if (video.title.isNotBlank()) video.title else FileTypeUtils.stripExtension(video.displayName)
      val heroEpisodeMatch = Regex("""(?i)^(.*?\bS\d{1,2}E\d{1,2})\b""").find(rawHeroTitle)
      val heroDisplayTitle = remember(rawHeroTitle) {
        val baseTitle = (if (heroEpisodeMatch != null) {
          heroEpisodeMatch.groupValues[1].replace('.', ' ').replace('_', ' ').trim()
        } else {
          rawHeroTitle.replace('_', ' ').replace(Regex("""\s{2,}"""), " ").trim()
        }).trimEnd { it in "-–—|:,( " }
        app.video.player.ui.player.controls.cleanDisplayVideoTitle(baseTitle)
      }

      Text(
        text = heroDisplayTitle,
        style = MaterialTheme.typography.titleLarge.copy(
          fontWeight = FontWeight.Black,
          fontSize = 21.sp,
          letterSpacing = (-0.4).sp,
          shadow = Shadow(
            color = Color.Black.copy(alpha = 0.90f),
            offset = Offset(0f, 2f),
            blurRadius = 8f,
          ),
        ),
        color = Color.White,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      // Seekbar Placed Directly Below Media Title (theme-adaptive shape & borders)
      if (progress > 0f) {
        when (heroSpotlightSeekbarStyle) {
          HeroSpotlightSeekbarStyle.TimestampPill -> {
            val heroStyle = rememberSurfaceInterfaceStyle()
            val heroRetro = heroStyle.retroPaletteOrNull()
            val heroSig = heroStyle.signaturePaletteOrNull()
            val heroPillShape = when {
              heroRetro != null -> RoundedCornerShape(0.dp)
              heroSig != null -> RoundedCornerShape(heroSig.controlCornerRadius)
              else -> CircleShape
            }
            val heroTrackShape = when {
              heroRetro != null -> RoundedCornerShape(0.dp)
              heroSig != null -> RoundedCornerShape((heroSig.controlCornerRadius * 0.5f).coerceAtLeast(1.dp))
              else -> CircleShape
            }
            val heroPillBg = when {
              heroRetro != null -> heroRetro.surface.copy(alpha = 0.94f)
              heroSig != null -> heroSig.surface.copy(alpha = if (heroSig.isDark) 0.90f else 0.94f)
              else -> Color.Black.copy(alpha = 0.55f)
            }
            val heroDashed = heroSig?.takeIf { it.useDashedBorders }
            val heroPillBorder = when {
              heroDashed != null -> null
              heroRetro != null -> BorderStroke(1.5.dp, heroRetro.border)
              heroSig != null -> BorderStroke(heroSig.borderWidth.coerceAtMost(1.5.dp), heroSig.border)
              else -> BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
            }
            val heroInk = heroRetro?.ink ?: heroSig?.ink ?: Color.White
            val heroMuted = heroRetro?.muted ?: heroSig?.muted ?: Color.White.copy(alpha = 0.65f)
            val heroTrackBg = heroRetro?.surfaceHighest ?: heroSig?.surfaceAlt ?: Color.White.copy(alpha = 0.2f)
            val heroAccent = heroRetro?.primary ?: heroSig?.primary ?: MaterialTheme.colorScheme.primary
            val heroOnAccent = heroRetro?.onPrimary ?: heroSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
            Surface(
              modifier = Modifier
                .padding(top = 4.dp)
                .then(if (heroRetro != null || heroSig?.hardShadowColor != null) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
                .then(
                  when {
                    heroRetro != null -> Modifier.retroHardShadow(heroStyle, offset = 2.dp)
                    heroSig?.hardShadowColor != null ->
                      Modifier.neoBrutalShadow(heroStyle, offset = 2.dp, cornerRadius = heroSig.controlCornerRadius)
                    else -> Modifier
                  },
                )
                .then(
                  if (heroDashed != null) {
                    Modifier.voidDashedBorder(
                      enabled = true,
                      color = heroDashed.border,
                      cornerRadius = heroSig.controlCornerRadius,
                      strokeWidth = 0.9.dp,
                      dashLength = 3.dp,
                      gapLength = 2.dp,
                    )
                  } else {
                    Modifier
                  },
                ),
              shape = heroPillShape,
              color = heroPillBg,
              border = heroPillBorder,
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Surface(
                  shape = heroPillShape,
                  color = heroAccent,
                  border = if (heroRetro != null) BorderStroke(1.dp, heroRetro.border) else if (heroSig?.hardShadowColor != null) BorderStroke(1.dp, heroSig.border) else null,
                  modifier = Modifier.size(18.dp),
                ) {
                  Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize(),
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.PlayArrow,
                      contentDescription = null,
                      modifier = Modifier
                        .size(12.dp)
                        .padding(start = 0.75.dp),
                      tint = heroOnAccent,
                    )
                  }
                }
                Text(
                  text = elapsedFormatted,
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = heroInk,
                )
                Box(
                  modifier = Modifier
                    .width(80.dp)
                    .height(4.dp)
                    .clip(heroTrackShape)
                    .background(heroTrackBg),
                ) {
                  Box(
                    modifier = Modifier
                      .fillMaxWidth(progress)
                      .fillMaxHeight()
                      .background(heroAccent),
                  )
                }
                if (remainingFormatted.isNotBlank() && remainingMs > 0L) {
                  Text(
                    text = "-$remainingFormatted",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = heroMuted,
                  )
                }
              }
            }
          }

          HeroSpotlightSeekbarStyle.Disabled -> {
            // Seekbar disabled by user preference
          }
        }
      }
    }
  }
}

/**
 * Hero Spotlight Card displaying active/resuming video or pulsing audio track
 * with dynamic visualizer waves, specular highlights, and touch gestures.
 */
@Composable
private fun HeroSpotlightCard(
  item: VideoWithPlaybackInfo,
  onClick: () -> Unit,
  onLongClick: () -> Unit = {},
  onPrevious: () -> Unit = {},
  onPlayPause: () -> Unit = {},
  onNext: () -> Unit = {},
  scale: Float = 1.0f,
  modifier: Modifier = Modifier,
  cardHeight: androidx.compose.ui.unit.Dp? = null,
  includeHorizontalPadding: Boolean = true,
  nextTrackTitle: String? = null,
) {
  val appearancePreferences = koinInject<AppearancePreferences>()
  val browserPreferences = koinInject<BrowserPreferences>()
  val audioPulsingProgressStyle by browserPreferences.audioPulsingProgressStyle.collectAsState()
  val currentAppTheme by appearancePreferences.appTheme.collectAsState()
  val colorScheme = MaterialTheme.colorScheme
  val (wave1Color, wave2Color, wave3Color) = remember(currentAppTheme, colorScheme) {
    resolveWaveformColors(currentAppTheme, colorScheme)
  }

  val isAudio = item.video.isAudio
  val progress = item.progressPercentage ?: 0f

  val playbackSessionState by PlaybackSession.state.collectAsState()
  val livePositionSec by PlaybackSession.propInt["time-pos"].collectAsState()
  val liveDurationSec by PlaybackSession.propInt["duration"].collectAsState()

  val isCurrentlyPlayingInSession = remember(playbackSessionState.currentItem, item.video) {
    matchesPlaybackItem(item.video, playbackSessionState.currentItem)
  }

  val originalCodec = remember(item.video) {
    if (isAudio) getAudioCodec(item.video) else item.video.resolution.ifBlank { "HD" }
  }

  // Total duration:
  val totalSec = if (isCurrentlyPlayingInSession && liveDurationSec != null && liveDurationSec!! > 0) {
    liveDurationSec!!.toLong()
  } else {
    (item.video.duration / 1000L).coerceAtLeast(0L)
  }
  val totalFormatted = if (totalSec > 0L) {
    VideoScanUtils.formatDuration(totalSec * 1000L)
  } else {
    item.video.durationFormatted.ifBlank { "00:00" }
  }

  // Real-time synced remaining time:
  val remainingSec = if (isCurrentlyPlayingInSession && livePositionSec != null) {
    (totalSec - livePositionSec!!).coerceAtLeast(0L)
  } else {
    item.timeRemaining ?: if (progress > 0f && totalSec > 0L) {
      (((1f - progress) * totalSec)).toLong().coerceAtLeast(0L)
    } else {
      totalSec
    }
  }

  val remainingFormatted = "${VideoScanUtils.formatDuration(remainingSec * 1000L)} left"


  val infiniteTransition = rememberInfiniteTransition(label = "bentoPulse")
  val pulseScaleState = infiniteTransition.animateFloat(
    initialValue = 0.85f,
    targetValue = 1.25f,
    animationSpec = infiniteRepeatable(
      animation = tween(1200, easing = FastOutSlowInEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "pulseScale",
  )

  val haptics = LocalHapticFeedback.current
  val density = LocalDensity.current
  val coroutineScope = rememberCoroutineScope()
  val swipeOffset = remember { Animatable(0f) }

  val onClickState by rememberUpdatedState(onClick)
  val onLongClickState by rememberUpdatedState(onLongClick)
  val onPlayPauseState by rememberUpdatedState(onPlayPause)
  val onPreviousState by rememberUpdatedState(onPrevious)
  val onNextState by rememberUpdatedState(onNext)

  val thresholdPx = with(density) { 56.dp.toPx() }
  val maxDragPx = with(density) { 120.dp.toPx() }

  // Remove the card-wide tap/drag gesture on audio cards so the dedicated Play/Pause
  // and Next buttons never get double-toggled or swallowed by pointerInput.
  val gestureModifier = if (isAudio) Modifier else Modifier.pointerInput(Unit) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis

    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      val pointerId = down.id
      val downPosition = down.position
      var initialDeltaX = 0f

      val gesture = withTimeoutOrNull(longPressTimeout) {
        while (true) {
          val event = awaitPointerEvent()
          val change = event.changes.firstOrNull { it.id == pointerId } ?: return@withTimeoutOrNull BentoCardGesture.Cancelled
          if (!change.pressed) {
            return@withTimeoutOrNull BentoCardGesture.Tap
          }
          val diff = change.position - downPosition
          if (abs(diff.y) > touchSlop && abs(diff.y) > abs(diff.x)) {
            return@withTimeoutOrNull BentoCardGesture.VerticalScroll
          }
          if (!isAudio && abs(diff.x) > touchSlop) {
            initialDeltaX = diff.x
            return@withTimeoutOrNull BentoCardGesture.Drag
          }
        }
        BentoCardGesture.None
      }

      when (gesture) {
        BentoCardGesture.VerticalScroll -> {
          // Allow parent to scroll vertically naturally
        }
        BentoCardGesture.Tap -> {
          if (isAudio) {
            onPlayPauseState()
          } else {
            onClickState()
          }
        }
        null -> {
          // Long press triggered
          if (!isAudio) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onLongClickState()
          }
          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
            if (!change.pressed) break
          }
        }
        BentoCardGesture.Drag -> {
          var currentDeltaX = initialDeltaX
          var thresholdHapticGiven = false
          coroutineScope.launch { swipeOffset.snapTo(currentDeltaX.coerceIn(-maxDragPx, maxDragPx)) }

          while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
            if (!change.pressed) {
              if (currentDeltaX <= -thresholdPx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNextState()
              } else if (currentDeltaX >= thresholdPx) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPreviousState()
              }
              break
            }
            change.consume()
            val deltaX = change.position.x - change.previousPosition.x
            currentDeltaX += deltaX

            if (abs(currentDeltaX) >= thresholdPx && !thresholdHapticGiven) {
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              thresholdHapticGiven = true
            } else if (abs(currentDeltaX) < thresholdPx) {
              thresholdHapticGiven = false
            }

            coroutineScope.launch { swipeOffset.snapTo(currentDeltaX.coerceIn(-maxDragPx, maxDragPx)) }
          }

          coroutineScope.launch {
            swipeOffset.animateTo(
              targetValue = 0f,
              animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
              ),
            )
          }
        }
        else -> {}
      }
    }
  }

  Box(
    modifier = modifier
      .fillMaxWidth()
      .then(if (includeHorizontalPadding) Modifier.padding(horizontal = 16.dp) else Modifier),
    contentAlignment = Alignment.Center,
  ) {
    // Gesture Hint Icons (revealed behind card while swiping horizontally)
    if (isAudio && abs(swipeOffset.value) > 8f) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.tertiary.copy(
            alpha = (abs(swipeOffset.value) / thresholdPx).coerceIn(0.2f, 0.95f),
          ),
          modifier = Modifier.size(36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.SkipPrevious,
              contentDescription = "Previous Song",
              modifier = Modifier.size(20.dp),
              tint = MaterialTheme.colorScheme.onTertiary,
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.tertiary.copy(
            alpha = (abs(swipeOffset.value) / thresholdPx).coerceIn(0.2f, 0.95f),
          ),
          modifier = Modifier.size(36.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.SkipNext,
              contentDescription = "Next Song",
              modifier = Modifier.size(20.dp),
              tint = MaterialTheme.colorScheme.onTertiary,
            )
          }
        }
      }
    }

    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isLandscapeCard = cardHeight != null || isLandscape

    val cardStyle = rememberSurfaceInterfaceStyle()
    val cardRetro = cardStyle.retroPaletteOrNull()
    val cardSig = cardStyle.signaturePaletteOrNull()
    val cardIsDark = rememberSurfaceIsDark()
    val spotlightRadius = cardSig?.cardCornerRadius ?: 24.dp
    val spotlightShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(spotlightRadius)
    val spotlightBg = when {
      cardRetro != null -> cardRetro.surface
      cardSig != null -> cardSig.surface
      cardIsDark -> Color(0xFF0D0D10)
      else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    Card(
      modifier = Modifier
        .fillMaxWidth()
        .then(if (cardHeight != null) Modifier.height(cardHeight) else if (isLandscapeCard) Modifier.height(236.dp) else Modifier)
        .graphicsLayer { translationX = swipeOffset.value }
        .then(
          when {
            cardRetro != null -> Modifier.retroHardShadow(cardStyle, offset = 3.dp)
            cardSig?.hardShadowColor != null ->
              Modifier.neoBrutalShadow(cardStyle, offset = 3.dp, cornerRadius = spotlightRadius)
            else -> Modifier
          },
        )
        .clip(spotlightShape)
        .then(gestureModifier),
      shape = spotlightShape,
      colors = CardDefaults.cardColors(containerColor = spotlightBg),
      border = when {
        cardRetro != null -> BorderStroke(2.5.dp, cardRetro.border)
        cardSig != null -> cardSig.toBorderStroke(rememberSurfaceBorderScale())
        else -> BorderStroke(
          width = 1.dp,
          color = if (cardIsDark) Color.White.copy(alpha = 0.10f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        )
      },
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .then(if (cardHeight != null) Modifier.fillMaxHeight() else if (isLandscapeCard) Modifier.height(236.dp) else Modifier)
          .then(
            if (isLandscapeCard && cardRetro == null) {
              Modifier.clip(spotlightShape)
            } else {
              Modifier.background(spotlightBg)
            }
          ),
      ) {
        if (isLandscapeCard && isAudio) {
          // Concept 3: Cyberpunk DeX Console (Landscape Exclusive, NO BUTTONS)
          LandscapeAudioPulsingConcept3(
            item = item,
            isCurrentlyPlayingInSession = isCurrentlyPlayingInSession,
            originalCodec = originalCodec,
            totalSec = totalSec,
            totalFormatted = totalFormatted,
            remainingSec = remainingSec,
            remainingFormatted = remainingFormatted,
            pulseScale = { pulseScaleState.value },
            wave1Color = wave1Color,
            wave2Color = wave2Color,
            wave3Color = wave3Color,
            scale = scale,
            nextTrackTitle = nextTrackTitle,
            onPlayPause = onPlayPause,
            onNext = onNext,
          )
        } else {
          // Clean original portrait mode Audio Pulsing OR Video Spotlight Card
          if (isLandscapeCard) {
            // Full-bleed Blurred Backdrop Thumbnail for Landscape Video Spotlight ONLY
            BentoMediaThumbnail(
              video = item.video,
              modifier = Modifier
                .fillMaxSize()
                .scale(1.25f)
                .blur(25.dp)
                .alpha(0.85f),
              showPlayOverlay = false,
              highDefinition = true,
            )

            // Dark Atmospheric Gradient Vignettes (Landscape only)
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    colors = listOf(
                      Color.Black.copy(alpha = 0.50f),
                      Color.Black.copy(alpha = 0.65f),
                      Color.Black.copy(alpha = 0.94f),
                    ),
                  ),
                ),
            )
            Box(
              modifier = Modifier
                .fillMaxSize()
                .background(
                  Brush.horizontalGradient(
                    colors = listOf(
                      Color.Black.copy(alpha = 0.85f),
                      Color.Black.copy(alpha = 0.45f),
                      Color.Black.copy(alpha = 0.75f),
                    ),
                  ),
                ),
            )
          }

          Column(
            modifier = Modifier
              .fillMaxWidth()
              .then(if (cardHeight != null) Modifier.fillMaxHeight() else Modifier)
              .padding(
                horizontal = 14.dp,
                vertical = (12f * scale.coerceIn(0.7f, 1.3f)).dp,
              ),
            verticalArrangement = if (cardHeight != null) Arrangement.SpaceBetween else Arrangement.spacedBy((7f * scale.coerceIn(0.7f, 1.3f)).dp),
          ) {
            // Top Header Row: Status Badge & Format Chip
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = when {
                  cardRetro != null -> RoundedCornerShape(0.dp)
                  cardSig != null -> RoundedCornerShape((cardSig.controlCornerRadius / 2f).coerceAtLeast(2.dp))
                  else -> RoundedCornerShape(999.dp)
                },
                color = when {
                  cardRetro != null -> cardRetro.surfaceAlt
                  cardSig != null && !isLandscapeCard -> cardSig.surfaceAlt
                  isLandscapeCard -> Color.Black.copy(alpha = 0.50f)
                  else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                },
                border = when {
                  cardRetro != null -> BorderStroke(2.dp, cardRetro.border)
                  cardSig != null && !isLandscapeCard -> BorderStroke(1.dp, cardSig.border)
                  else -> BorderStroke(
                    width = 1.dp,
                    color = (if (isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary).copy(alpha = 0.35f),
                  )
                },
                shadowElevation = if (cardRetro != null || cardSig != null) 0.dp else 2.dp,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Box(
                    modifier = Modifier
                      .size(7.dp)
                      .graphicsLayer {
                        val s = pulseScaleState.value
                        scaleX = s
                        scaleY = s
                      }
                      .clip(if (cardRetro != null) RoundedCornerShape(0.dp) else CircleShape)
                      .background(
                        when {
                          cardRetro != null -> cardRetro.primary
                          cardSig != null -> cardSig.primary
                          isAudio -> MaterialTheme.colorScheme.tertiary
                          else -> MaterialTheme.colorScheme.primary
                        },
                      ),
                  )
                  Text(
                    text = if (isAudio) "AUDIO PULSING" else if (progress > 0f) "RESUME PLAYING" else "SPOTLIGHT",
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      letterSpacing = 1.sp,
                    ),
                    color =
                      when {
                        cardRetro != null -> cardRetro.ink
                        cardSig != null && !isLandscapeCard -> cardSig.ink
                        isLandscapeCard -> Color.White
                        isAudio && !cardIsDark && MaterialTheme.colorScheme.tertiary.luminance() > 0.5f -> Color(0xFF141414)
                        isAudio -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                      },
                  )
                }
              }

              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Surface(
                  shape = when {
                    cardRetro != null -> RoundedCornerShape(0.dp)
                    cardSig != null -> RoundedCornerShape((cardSig.controlCornerRadius / 2f).coerceAtLeast(2.dp))
                    else -> RoundedCornerShape(999.dp)
                  },
                  color =
                    when {
                      cardRetro != null -> cardRetro.surfaceAlt
                      cardSig != null && !isLandscapeCard -> cardSig.surfaceAlt
                      isLandscapeCard -> Color.Black.copy(alpha = 0.45f)
                      else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                    },
                  border =
                    when {
                      cardRetro != null -> BorderStroke(1.5.dp, cardRetro.border)
                      cardSig != null && !isLandscapeCard -> BorderStroke(1.dp, cardSig.border)
                      else -> BorderStroke(
                        width = 0.8.dp,
                        color = (if (isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary).copy(alpha = 0.35f),
                      )
                    },
                ) {
                  Text(
                    text = if (isAudio) {
                      "$originalCodec • $remainingFormatted"
                    } else {
                      "$originalCodec • ${item.video.durationFormatted}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                      fontWeight = if (cardRetro != null) FontWeight.Bold else FontWeight.SemiBold,
                      fontSize = 11.sp,
                    ),
                    color =
                      when {
                        cardRetro != null -> cardRetro.ink
                        isLandscapeCard -> Color.White.copy(alpha = 0.90f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.90f)
                      },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }

            // Middle Row: Thumbnail Preview & Metadata
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              // Media Thumbnail Box
              Box {
                val thumbW = if (isLandscapeCard) (145f * scale.coerceIn(0.7f, 1.3f)).dp else if (isAudio) (70f * scale.coerceIn(0.7f, 1.3f)).dp else (108f * scale.coerceIn(0.7f, 1.3f)).dp
                val thumbH = if (isLandscapeCard) (145f * scale.coerceIn(0.7f, 1.3f)).dp else (66f * scale.coerceIn(0.7f, 1.3f)).dp
                val thumbShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(if (isLandscapeCard) 20.dp else 16.dp)
                BentoMediaThumbnail(
                  video = item.video,
                  modifier = Modifier
                    .size(width = thumbW, height = thumbH)
                    .clip(thumbShape)
                    .then(
                      if (cardRetro != null) Modifier.border(1.5.dp, cardRetro.border, thumbShape)
                      else Modifier,
                    ),
                  showPlayOverlay = !isAudio,
                )
              }

              // Information & Visualizer
              Column(
                modifier = Modifier
                  .weight(1f)
                  .then(if (cardHeight != null) Modifier.fillMaxHeight() else Modifier),
                verticalArrangement = if (cardHeight != null) Arrangement.SpaceBetween else Arrangement.spacedBy(4.dp),
              ) {
                val currentItemSnapshot = playbackSessionState.currentItem
                val (artist, title) = if (isCurrentlyPlayingInSession && currentItemSnapshot != null) {
                  val displayTitle = currentItemSnapshot.title?.takeIf { it.isNotBlank() }
                    ?: (if (item.video.title.isNotBlank()) item.video.title else FileTypeUtils.stripExtension(item.video.displayName))
                  val displayArtist = currentItemSnapshot.artist?.takeIf { it.isNotBlank() } ?: item.video.artist
                  Pair(displayArtist, displayTitle)
                } else if (isAudio) {
                  SortUtils.getAudioArtistAndTitle(item.video)
                } else {
                  Pair("", if (item.video.title.isNotBlank()) item.video.title else FileTypeUtils.stripExtension(item.video.displayName))
                }

                Text(
                  text = title,
                  style = if (isLandscapeCard) MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = when {
                    cardRetro != null -> cardRetro.ink
                    isLandscapeCard -> Color.White
                    else -> MaterialTheme.colorScheme.onSurface
                  },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )

                Text(
                  text = if (isAudio) {
                    if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
                      "$artist • ${item.video.bucketDisplayName.ifBlank { "Lossless Audio" }}"
                    } else {
                      item.video.bucketDisplayName.ifBlank { "Lossless Audio" }
                    }
                  } else {
                    "${item.video.sizeFormatted} • ${item.video.bucketDisplayName}"
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = when {
                    cardRetro != null -> cardRetro.muted
                    isLandscapeCard -> Color.White.copy(alpha = 0.80f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                  },
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )

                if (isAudio) {
                  val isPaused by PlaybackSession.propBoolean["pause"].collectAsState()
                  val isPlaying = isCurrentlyPlayingInSession && (isPaused == false)
                  val livePos = livePositionSec
                  val targetProgress = if (isCurrentlyPlayingInSession && totalSec > 0L && livePos != null) {
                    (livePos.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
                  } else if (progress > 0f) {
                    progress
                  } else {
                    0f
                  }

                  val animatedProgress by animateFloatAsState(
                    targetValue = targetProgress,
                    animationSpec = if (isPlaying) tween(durationMillis = 1000, easing = LinearEasing) else spring(),
                    label = "audioPulsingProgress",
                  )
                  val currentProgress = if (isPlaying) animatedProgress else targetProgress

                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    val controlHeight = if (isLandscapeCard) 34.dp else 32.dp
                    val waveShape = when {
                      cardRetro != null -> RoundedCornerShape(0.dp)
                      cardSig != null -> RoundedCornerShape(cardSig.controlCornerRadius)
                      else -> RoundedCornerShape(10.dp)
                    }
                    val waveBg = when {
                      cardRetro != null -> cardRetro.surfaceHighest
                      cardSig != null && !cardSig.isDark -> cardSig.surfaceAlt
                      cardSig != null -> cardSig.surfaceHighest
                      else -> Color.Black.copy(alpha = 0.28f)
                    }
                    val waveStartColor = when {
                      cardRetro != null -> cardRetro.primary
                      cardSig != null && !cardSig.isDark -> cardSig.primary
                      else -> Color(0xFFFFE08A)
                    }
                    val waveEndColor = when {
                      cardRetro != null -> cardRetro.secondary
                      cardSig != null -> cardSig.secondary
                      else -> MaterialTheme.colorScheme.primary
                    }
                    Box(
                      modifier = Modifier
                        .weight(1f)
                        .height(controlHeight)
                        .clip(waveShape)
                        .background(waveBg)
                        .then(
                          when {
                            cardRetro != null -> Modifier.border(1.5.dp, cardRetro.border, waveShape)
                            cardSig != null -> Modifier.border(cardSig.borderWidth.coerceAtMost(1.5.dp), cardSig.border, waveShape)
                            else -> Modifier
                          },
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                      contentAlignment = Alignment.Center,
                    ) {
                      HomeAudioSpectrumBars(
                        isPlaying = isPlaying,
                        colorStart = waveStartColor,
                        colorEnd = waveEndColor,
                        modifier = Modifier.fillMaxSize(),
                      )
                    }
                    val playShape = if (cardRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(12.dp)
                    if (cardRetro != null) {
                      // Use Box instead of Surface(onClick) so M3's 48dp minimum touch box
                      // never inflates the hard shadow beyond the crisp button frame.
                      Box(
                        modifier = Modifier
                          .padding(end = 2.dp, bottom = 2.dp)
                          .size(controlHeight)
                          .retroHardShadow(cardStyle, offset = 2.dp)
                          .background(cardRetro.primary, playShape)
                          .border(2.dp, cardRetro.border, playShape)
                          .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center,
                      ) {
                        Icon(
                          imageVector = if (isPlaying) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
                          contentDescription = if (isPlaying) "Pause" else "Play",
                          tint = cardRetro.onPrimary,
                          modifier = Modifier.size(18.dp),
                        )
                      }
                    } else {
                      Surface(
                        onClick = onPlayPause,
                        shape = playShape,
                        color = MaterialTheme.colorScheme.primary,
                        shadowElevation = 4.dp,
                        modifier = Modifier.size(36.dp),
                      ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                          Icon(
                            imageVector = if (isPlaying) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                          )
                        }
                      }
                    }
                  }
                }

                if (!isAudio && progress > 0f) {
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    LinearProgressIndicator(
                      progress = { progress },
                      modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(999.dp)),
                      color = MaterialTheme.colorScheme.primary,
                      trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
                    )
                    Text(
                      text = "${(progress * 100).toInt()}%",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

/**
 * Concept 3: Cyberpunk DeX Console (Audio Pulsing Landscape Exclusive)
 * Information-rich, 3-column audio command stage with live VU meters,
 * technical telemetry, upcoming queue preview, and touch gestures (NO on-card buttons).
 */
@Composable
private fun LandscapeAudioPulsingConcept3(
  item: VideoWithPlaybackInfo,
  isCurrentlyPlayingInSession: Boolean,
  originalCodec: String,
  totalSec: Long,
  totalFormatted: String,
  remainingSec: Long,
  remainingFormatted: String,
  pulseScale: () -> Float,
  wave1Color: Color,
  wave2Color: Color,
  wave3Color: Color,
  scale: Float = 1.0f,
  nextTrackTitle: String? = null,
  onPlayPause: () -> Unit = {},
  onNext: () -> Unit = {},
) {
  val playbackSessionState by PlaybackSession.state.collectAsState()
  val isPaused by PlaybackSession.propBoolean["pause"].collectAsState()
  val livePositionSec by PlaybackSession.propInt["time-pos"].collectAsState()
  val progress = item.progressPercentage ?: 0f

  val isPlaying = isCurrentlyPlayingInSession && (isPaused == false)

  val currentItemSnapshot = playbackSessionState.currentItem
  val (artist, title) = if (isCurrentlyPlayingInSession && currentItemSnapshot != null) {
    val displayTitle = currentItemSnapshot.title?.takeIf { it.isNotBlank() }
      ?: (if (item.video.title.isNotBlank()) item.video.title else FileTypeUtils.stripExtension(item.video.displayName))
    val displayArtist = currentItemSnapshot.artist?.takeIf { it.isNotBlank() } ?: item.video.artist
    Pair(displayArtist, displayTitle)
  } else {
    SortUtils.getAudioArtistAndTitle(item.video)
  }

  val livePos = livePositionSec
  val targetProgress = if (isCurrentlyPlayingInSession && totalSec > 0L && livePos != null) {
    (livePos.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
  } else if (progress > 0f) {
    progress
  } else {
    0f
  }

  val reduceMotion = AppMotion.shouldReduceMotion()
  val animatedProgress by animateFloatAsState(
    targetValue = targetProgress,
    animationSpec = when {
      reduceMotion -> snap()
      isPlaying -> tween(durationMillis = 1000, easing = LinearEasing)
      else -> spring()
    },
    label = "audioPulsingConcept3Progress",
  )
  val currentProgress = if (isPlaying && !reduceMotion) animatedProgress else targetProgress

  val elapsedSec = if (isCurrentlyPlayingInSession && livePos != null) {
    livePos.toLong().coerceAtLeast(0L)
  } else if (progress > 0f && totalSec > 0L) {
    (progress * totalSec).toLong().coerceAtLeast(0L)
  } else {
    0L
  }
  val elapsedFormatted = VideoScanUtils.formatDuration(elapsedSec * 1000L)

  val calculatedBitrateKbps = remember(item.video.size, item.video.duration) {
    if (item.video.duration > 0L && item.video.size > 0L) {
      val durSec = item.video.duration / 1000.0
      val bits = item.video.size * 8.0
      val kbps = (bits / durSec / 1000.0).roundToInt()
      if (kbps > 0) "${kbps}k" else "Lossless"
    } else {
      "Lossless"
    }
  }

  val vuLeftState: androidx.compose.runtime.State<Float>
  val vuRightState: androidx.compose.runtime.State<Float>
  if (isPlaying && !reduceMotion) {
    val vuTransition = rememberInfiniteTransition(label = "vuMeterTransition")
    vuLeftState = vuTransition.animateFloat(
      initialValue = 0.22f,
      targetValue = 0.94f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "vuLeftAnim",
    )
    vuRightState = vuTransition.animateFloat(
      initialValue = 0.18f,
      targetValue = 0.88f,
      animationSpec = infiniteRepeatable(
        animation = tween(durationMillis = 440, easing = LinearOutSlowInEasing),
        repeatMode = RepeatMode.Reverse,
      ),
      label = "vuRightAnim",
    )
  } else {
    val staticLevel = if (isPlaying) 0.55f else 0.04f
    vuLeftState = remember(staticLevel) { androidx.compose.runtime.mutableFloatStateOf(staticLevel) }
    vuRightState = remember(staticLevel) { androidx.compose.runtime.mutableFloatStateOf(staticLevel) }
  }

  // Backdrop: Full-bleed blurred thumbnail + Cyberpunk atmospheric gradients
  BentoMediaThumbnail(
    video = item.video,
    modifier = Modifier
      .fillMaxSize()
      .scale(1.25f)
      .blur(25.dp)
      .alpha(0.38f),
    showPlayOverlay = false,
    highDefinition = true,
  )

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.horizontalGradient(
          colors = listOf(
            Color.Black.copy(alpha = 0.94f),
            Color.Black.copy(alpha = 0.80f),
            Color(0xFF061410).copy(alpha = 0.55f),
          ),
        ),
      ),
  )
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(
        Brush.verticalGradient(
          colors = listOf(
            Color.Black.copy(alpha = 0.55f),
            Color.Transparent,
            Color.Black.copy(alpha = 0.88f),
          ),
        ),
      ),
  )

  BoxWithConstraints(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 14.dp, vertical = (12f * scale.coerceIn(0.7f, 1.3f)).dp),
  ) {
    val showColumn3 = maxWidth >= 460.dp

    Row(
      modifier = Modifier.fillMaxSize(),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // =========================================================================
      // COLUMN 1: Artwork & Spec Telemetry
      // =========================================================================
      val artSize = if (showColumn3) 124.dp else 105.dp
      Column(
        modifier = Modifier
          .width(artSize)
          .fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Squircle Artwork with Specular Glass Border & Pinned Badge
        Box(
          modifier = Modifier
            .size(artSize)
            .clip(RoundedCornerShape(20.dp))
            .border(
              width = 1.dp,
              color = Color.White.copy(alpha = 0.18f),
              shape = RoundedCornerShape(20.dp),
            ),
        ) {
          BentoMediaThumbnail(
            video = item.video,
            modifier = Modifier.fillMaxSize(),
            showPlayOverlay = false,
            highDefinition = true,
          )

          // Pinned bottom codec badge inside artwork
          Row(
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                ),
              )
              .padding(horizontal = 7.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (originalCodec in listOf("FLAC", "DSD", "WAV", "AIFF", "ALAC")) "HI-RES" else "STUDIO",
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 7.5.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Black,
              ),
              color = Color(0xFFFFD54F),
            )
            Text(
              text = originalCodec,
              style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 8.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
              ),
              color = Color.White,
            )
          }
        }

        // Tech Spec Box below Artwork
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = Color.Black.copy(alpha = 0.70f),
          border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "BITRATE",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 7.5.sp,
                  fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f),
              )
              Text(
                text = calculatedBitrateKbps,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 7.5.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "CHANNELS",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 7.5.sp,
                  fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.85f),
              )
              Text(
                text = "2.0 CH",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 7.5.sp,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                ),
                color = Color.White,
              )
            }
          }
        }
      }

      // =========================================================================
      // COLUMN 2: Command Core (Title, Artist, Waveform, Scrubber)
      // =========================================================================
      Column(
        modifier = Modifier
          .weight(1f)
          .fillMaxHeight(),
        verticalArrangement = Arrangement.SpaceBetween,
      ) {
        // Top Header Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Status capsule
          Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.Black.copy(alpha = 0.60f),
            border = BorderStroke(
              width = 1.dp,
              color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f),
            ),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .graphicsLayer {
                    val s = pulseScale()
                    scaleX = s
                    scaleY = s
                  }
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.tertiary),
              )
              Text(
                text = "AUDIO PULSING • LIVE",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.ExtraBold,
                  fontSize = 9.sp,
                  letterSpacing = 0.8.sp,
                ),
                color = MaterialTheme.colorScheme.tertiary,
              )
            }
          }

          if (!showColumn3 && !nextTrackTitle.isNullOrBlank()) {
            // In compact width, show next track pill in top header row
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color.Black.copy(alpha = 0.50f),
              border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.15f)),
              modifier = Modifier.widthIn(max = 160.dp),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Text(
                  text = "NEXT:",
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                  ),
                  color = MaterialTheme.colorScheme.tertiary,
                )
                Text(
                  text = nextTrackTitle,
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.SemiBold,
                  ),
                  color = Color.White.copy(alpha = 0.90f),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          } else {
            // Codec spec pill
            Surface(
              shape = RoundedCornerShape(999.dp),
              color = Color.Black.copy(alpha = 0.50f),
              border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
            ) {
              Text(
                text = if (originalCodec in listOf("FLAC", "DSD", "WAV", "AIFF", "ALAC")) "$originalCodec • 24-BIT LOSSLESS" else "$originalCodec STREAM",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 9.sp,
                ),
                color = Color.White.copy(alpha = 0.90f),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          }
        }

        // Title and Artist Block
        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
              fontWeight = FontWeight.ExtraBold,
              fontSize = 17.sp,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          Text(
            text = if (artist.isNotBlank() && !artist.equals("Unknown Artist", ignoreCase = true)) {
              "$artist • ${item.video.bucketDisplayName.ifBlank { "Lossless Audio" }}"
            } else {
              item.video.bucketDisplayName.ifBlank { "Lossless Audio" }
            },
            style = MaterialTheme.typography.bodySmall.copy(
              fontWeight = FontWeight.SemiBold,
              fontSize = 11.5.sp,
            ),
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.90f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        // Live Animated Spectrum Bars + Quick Play/Pause CTA
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Box(
            modifier = Modifier
              .weight(1f)
              .height(40.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(Color.Black.copy(alpha = 0.42f))
              .border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
              .padding(horizontal = 8.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
          ) {
            HomeAudioSpectrumBars(
              isPlaying = isPlaying,
              colorStart = Color(0xFFFFE08A),
              colorEnd = MaterialTheme.colorScheme.primary,
              modifier = Modifier.fillMaxSize(),
              barCount = 26,
            )
          }
          Surface(
            onClick = onPlayPause,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 6.dp,
            modifier = Modifier.size(40.dp),
          ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
              Icon(
                imageVector = if (isPlaying) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(22.dp),
              )
            }
          }
        }

        // Progress Scrubber Bar Row
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = elapsedFormatted,
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 10.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.tertiary,
          )

          Box(
            modifier = Modifier
              .weight(1f)
              .height(4.dp)
              .clip(RoundedCornerShape(999.dp))
              .background(Color.White.copy(alpha = 0.15f)),
          ) {
            Box(
              modifier = Modifier
                .fillMaxWidth(currentProgress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.tertiary),
            )
          }

          Text(
            text = remainingFormatted,
            style = MaterialTheme.typography.labelSmall.copy(
              fontSize = 10.sp,
              fontFamily = FontFamily.Monospace,
              fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White.copy(alpha = 0.70f),
          )
        }
      }

      // =========================================================================
      // COLUMN 3: Soundstage Telemetry & Gesture Context (NO BUTTONS!)
      // =========================================================================
      if (showColumn3) {
        Column(
          modifier = Modifier
            .width(115.dp)
            .fillMaxHeight(),
          verticalArrangement = Arrangement.SpaceBetween,
        ) {
          // Stereo VU Meters
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color.Black.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "VU METERS",
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                  ),
                  color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.90f),
                )
                Text(
                  text = if (isPlaying) "+3 dB" else "-∞ dB",
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 8.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                  ),
                  color = if (isPlaying) Color(0xFF00E5FF) else Color.White.copy(alpha = 0.40f),
                )
              }

              // Left Channel Bar
              VuChannelBar(
                label = "L",
                levelState = vuLeftState,
                accentColor = MaterialTheme.colorScheme.tertiary,
              )

              // Right Channel Bar
              VuChannelBar(
                label = "R",
                levelState = vuRightState,
                accentColor = Color(0xFF00E5FF),
              )
            }
          }

          // Upcoming Track Preview Pill (tappable to skip!)
          Surface(
            onClick = onNext,
            shape = RoundedCornerShape(12.dp),
            color = Color.Black.copy(alpha = 0.55f),
            border = BorderStroke(0.8.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Text(
                text = "NEXT UP ❯",
                style = MaterialTheme.typography.labelSmall.copy(
                  fontSize = 7.5.sp,
                  fontWeight = FontWeight.Black,
                  letterSpacing = 0.6.sp,
                ),
                color = MaterialTheme.colorScheme.tertiary,
              )
              Text(
                text = nextTrackTitle ?: "End of Queue",
                style = MaterialTheme.typography.bodySmall.copy(
                  fontSize = 9.5.sp,
                  fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White.copy(alpha = 0.90f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun VuChannelBar(
  label: String,
  levelState: androidx.compose.runtime.State<Float>,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val barBrushNormal = remember(accentColor) {
    androidx.compose.ui.graphics.SolidColor(accentColor)
  }
  val barBrushPeak = remember {
    androidx.compose.ui.graphics.SolidColor(Color(0xFFFF5252))
  }
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(
        fontSize = 7.5.sp,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
      ),
      color = Color.White.copy(alpha = 0.60f),
    )
    Canvas(
      modifier = Modifier
        .weight(1f)
        .height(5.dp)
        .clip(RoundedCornerShape(999.dp))
        .background(Color.White.copy(alpha = 0.10f)),
    ) {
      val lvl = levelState.value.coerceIn(0f, 1f)
      val barWidth = size.width * lvl
      if (barWidth > 0f) {
        drawRoundRect(
          brush = if (lvl > 0.82f) barBrushPeak else barBrushNormal,
          size = androidx.compose.ui.geometry.Size(barWidth, size.height),
          cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f, size.height / 2f),
        )
      }
    }
  }
}

/**
 * Samsung One UI 9 / 9.5 style fluid wavy waveform visualizer
 * Features 3-tier multi-depth aurora liquid glass ribbons:
 * 1. Ambient Deep Bass Veil (soft background rolling harmonic wave)
 * 2. Harmonic Mid Veil (vibrant gradient curtain down to baseline)
 * 3. Lead Luminous Crest with Specular Highlight Core (crisp foreground wave with white liquid reflection)
 */
@Composable
fun OneUi9WaveformVisualizer(
  modifier: Modifier = Modifier,
  wave1Color: Color = Color(0xFF4338CA), // One UI 9 Liquid Aura: Luminous Royal Indigo (1st wave: bass veil)
  wave2Color: Color = Color(0xFF8B5CF6), // One UI 9 Liquid Aura: Electric Violet (2nd wave: mid veil)
  wave3Color: Color = Color(0xFF38BDF8), // One UI 9 Liquid Aura: Galaxy Sky Cyan (Last wave: lead crest)
  isPlaying: Boolean = true,
  progress: Float = 0f,
) {
  var frameNanos by remember { mutableLongStateOf(0L) }
  var phase1 by remember { mutableFloatStateOf(0f) }
  var phase2 by remember { mutableFloatStateOf(1.2f) }
  var phase3 by remember { mutableFloatStateOf(2.4f) }

  val twoPi = (2.0 * PI).toFloat()

  LaunchedEffect(isPlaying) {
    if (!isPlaying) return@LaunchedEffect
    var previous = 0L
    while (true) {
      withFrameNanos { now ->
        val dt = if (previous == 0L) 0f else ((now - previous) / 1_000_000_000f).coerceIn(0f, 0.1f)
        previous = now
        phase1 = (phase1 + dt * 1.5f) % twoPi
        phase2 = (phase2 + dt * 2.3f) % twoPi
        phase3 = (phase3 + dt * 3.4f) % twoPi
        frameNanos = now
      }
    }
  }

  // Smoothly damp amplitude from flat (0f) to active wave height (1f) with a spring spec for fluid startup and flatline on pause
  val animatedAmpScale by animateFloatAsState(
    targetValue = if (isPlaying) 1f else 0f,
    animationSpec = spring(
      dampingRatio = 0.82f,
      stiffness = Spring.StiffnessLow,
    ),
    label = "waveAmpScale",
  )

  val minWaveActiveWidth = with(LocalDensity.current) { 2.dp.toPx() }
  val filledPath = remember { Path() }
  val contourPath = remember { Path() }

  Canvas(modifier = modifier) {
    @Suppress("UNUSED_VARIABLE")
    val frame = frameNanos // Subscribes Canvas draw phase to hardware vsync frames without recomposing
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return@Canvas

    val baselineY = height - 1.5.dp.toPx()
    val availableLift = (baselineY - 1.dp.toPx()).coerceAtLeast(0f) * animatedAmpScale
    val step = 2.dp.toPx().coerceAtLeast(1f)
    val clampedProgress = progress.coerceIn(0f, 1f)
    if (clampedProgress <= 0f && !isPlaying) return@Canvas
    val waveActiveWidth = (width * (if (isPlaying) clampedProgress.coerceAtLeast(0.01f) else clampedProgress)).coerceIn(minWaveActiveWidth, width)

    val taperInset = 12.dp.toPx().coerceAtMost(waveActiveWidth / 4f)

    fun smoothstep(v: Float): Float {
      val c = v.coerceIn(0f, 1f)
      return c * c * (3f - 2f * c)
    }

    fun drawWaveRibbon(
      wavelength: Float,
      lift: Float,
      phaseOffset: Float,
      fillTopColor: Color,
      fillBottomColor: Color,
      strokeColor: Color,
      strokeWidth: Float,
      glowColor: Color? = null,
      glowWidth: Float = 0f,
      hasSpecularHighlight: Boolean = false,
    ) {
      filledPath.reset()
      contourPath.reset()

      if (lift <= 0.5f) {
        // Flat wave line across the elapsed progress at baseline (when music is paused/stopped)
        contourPath.moveTo(0f, baselineY)
        contourPath.lineTo(waveActiveWidth, baselineY)
      } else {
        fun ribbonY(x: Float): Float {
          val edgeIn = if (taperInset > 0f) smoothstep(x / taperInset) else 1f
          val edgeOut = if (taperInset > 0f) smoothstep((waveActiveWidth - x) / taperInset) else 1f
          val envelope = edgeIn * edgeOut
          val undulation = 0.50f + 0.50f * sin((x / wavelength) * twoPi - phaseOffset)
          return baselineY - lift * undulation * envelope
        }

        val startY = ribbonY(0f)
        filledPath.moveTo(0f, baselineY)
        filledPath.lineTo(0f, startY)
        contourPath.moveTo(0f, startY)

        var x = 0f
        while (x < waveActiveWidth) {
          x = min(x + step, waveActiveWidth)
          val y = ribbonY(x)
          filledPath.lineTo(x, y)
          contourPath.lineTo(x, y)
        }
        filledPath.lineTo(waveActiveWidth, baselineY)
        filledPath.close()

        // Flat translucent waveform body fill (no gradient)
        drawPath(
          path = filledPath,
          color = fillTopColor.copy(alpha = (fillTopColor.alpha * 0.45f).coerceIn(0f, 1f)),
        )
      }

      // 2. Diffused Luminous Glow Halo along wave crests / flat wave
      if (glowColor != null && glowWidth > 0f) {
        drawPath(
          path = contourPath,
          color = glowColor,
          style = Stroke(
            width = glowWidth,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
          ),
        )
      }

      // 3. Crisp Luminous Crest / Flat Wave Contour Stroke
      drawPath(
        path = contourPath,
        color = strokeColor,
        style = Stroke(
          width = strokeWidth,
          cap = StrokeCap.Round,
          join = StrokeJoin.Round,
        ),
      )

      // 4. Foreground White Specular Highlight Core for crisp liquid glass reflection
      if (hasSpecularHighlight) {
        drawPath(
          path = contourPath,
          color = Color.White.copy(alpha = 0.75f),
          style = Stroke(
            width = 1.0.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
          ),
        )
      }
    }

    // Layer 1: Ambient Luminous Bass Veil (Back wave - goes highest at the top)
    drawWaveRibbon(
      wavelength = 92.dp.toPx(),
      lift = availableLift * 0.96f,
      phaseOffset = phase1,
      fillTopColor = wave1Color.copy(alpha = 0.38f),
      fillBottomColor = wave1Color.copy(alpha = 0.08f),
      strokeColor = wave1Color.copy(alpha = 0.78f),
      strokeWidth = 1.4.dp.toPx(),
      glowColor = wave1Color.copy(alpha = 0.40f),
      glowWidth = 5.dp.toPx(),
    )

    // Layer 2: Harmonic Mid Veil (Mid wave - slightly down from back wave)
    drawWaveRibbon(
      wavelength = 62.dp.toPx(),
      lift = availableLift * 0.78f,
      phaseOffset = phase2,
      fillTopColor = wave2Color.copy(alpha = 0.42f),
      fillBottomColor = wave1Color.copy(alpha = 0.10f),
      strokeColor = wave2Color.copy(alpha = 0.88f),
      strokeWidth = 1.6.dp.toPx(),
      glowColor = wave2Color.copy(alpha = 0.38f),
      glowWidth = 5.5.dp.toPx(),
    )

    // Layer 3: Vibrant Lead Luminous Wave with Specular Core (Front wave - slightly down from mid wave)
    drawWaveRibbon(
      wavelength = 42.dp.toPx(),
      lift = availableLift * 0.62f,
      phaseOffset = phase3,
      fillTopColor = wave3Color.copy(alpha = 0.62f),
      fillBottomColor = wave2Color.copy(alpha = 0.12f),
      strokeColor = wave3Color.copy(alpha = 0.98f),
      strokeWidth = 2.0.dp.toPx(),
      glowColor = wave3Color.copy(alpha = 0.50f),
      glowWidth = 7.dp.toPx(),
      hasSpecularHighlight = true,
    )
  }
}

/**
 * Compact Bento quick-action card for Cinema and Hi-Res Audio
 */
@Composable
private fun BentoQuickTile(
  title: String,
  subtitle: String,
  badgeText: String,
  badgeIcon: String,
  badgeColor: Color,
  modifier: Modifier = Modifier,
  progress: Float? = null,
  isAudio: Boolean = false,
  onClick: () -> Unit,
) {
  Card(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ),
    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.2f)),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "$badgeIcon $badgeText",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = badgeColor,
        )
        if (isAudio) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = badgeColor.copy(alpha = 0.15f),
          ) {
            Text(
              text = "FLAC",
              style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
              color = badgeColor,
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
      }

      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (progress != null && progress > 0f) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(999.dp)),
          color = badgeColor,
          trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        )
      }
    }
  }
}

/**
 * Bento Media Action Bottom Sheet
 * Triggered on long-pressing movie and music cards in BentoFusion rails.
 * Provides Rename, Hide, and Delete options.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BentoMediaActionSheet(
  video: Video,
  onDismiss: () -> Unit,
  onRename: () -> Unit,
  onHide: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  @Suppress("DEPRECATION")
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val isAudio = video.isAudio
  val (artist, title) = if (isAudio) {
    SortUtils.getAudioArtistAndTitle(video)
  } else {
    "" to FileTypeUtils.stripExtension(video.displayName)
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)
        .padding(bottom = 32.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Header preview card
      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          // Thumbnail
          Box(
            modifier = Modifier
              .size(60.dp)
              .clip(RoundedCornerShape(14.dp)),
          ) {
            BentoMediaThumbnail(
              video = video,
              modifier = Modifier.fillMaxSize(),
              showPlayOverlay = false,
            )
          }

          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              if (artist.isNotBlank()) {
                Text(
                  text = artist,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "•",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.outline,
                )
              }
              val durationText = video.durationFormatted.ifBlank { "00:00" }
              Text(
                text = durationText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              val badge = if (isAudio) getAudioCodec(video) else video.resolution.ifBlank { "VIDEO" }
              Surface(
                shape = RoundedCornerShape(4.dp),
                color = (if (isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary).copy(alpha = 0.15f),
              ) {
                Text(
                  text = badge,
                  style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                  color = if (isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                )
              }
            }
          }
        }
      }

      // Actions Section
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // 1. Rename
        BentoActionItemRow(
          icon = Icons.RoundedFilled.DriveFileRenameOutline,
          title = stringResource(R.string.rename),
          subtitle = "Change file name",
          iconTint = MaterialTheme.colorScheme.primary,
          onClick = onRename,
        )

        // 2. Hide
        BentoActionItemRow(
          icon = Icons.RoundedFilled.VisibilityOff,
          title = stringResource(R.string.bento_action_hide),
          subtitle = "Hide from library (accessible in Folder Blacklist)",
          iconTint = MaterialTheme.colorScheme.tertiary,
          onClick = onHide,
        )

        // 3. Delete
        BentoActionItemRow(
          icon = Icons.RoundedFilled.Delete,
          title = stringResource(R.string.delete),
          subtitle = "Permanently remove from device storage",
          iconTint = MaterialTheme.colorScheme.error,
          textColor = MaterialTheme.colorScheme.error,
          onClick = onDelete,
        )
      }
    }
  }
}

@Composable
private fun BentoActionItemRow(
  icon: AppIcon,
  title: String,
  subtitle: String,
  iconTint: Color,
  textColor: Color = MaterialTheme.colorScheme.onSurface,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = iconTint.copy(alpha = 0.12f),
        modifier = Modifier.size(42.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = title,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
          color = textColor,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

/**
 * Thumbnail loader for Bento cards
 */
@Composable
private fun BentoMediaThumbnail(
  video: Video,
  modifier: Modifier = Modifier,
  showPlayOverlay: Boolean = true,
  highDefinition: Boolean = false,
) {
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val context = LocalContext.current
  val density = LocalDensity.current
  val isAudio = video.isAudio
  val thumbWidthPx = with(density) {
    if (highDefinition) {
      if (isAudio) 640.dp.roundToPx() else 960.dp.roundToPx()
    } else {
      (if (isAudio) 328.dp else 432.dp).roundToPx()
    }
  }
  val thumbHeightPx = with(density) {
    if (highDefinition) {
      if (isAudio) 640.dp.roundToPx() else 540.dp.roundToPx()
    } else {
      (if (isAudio) 372.dp else 244.dp).roundToPx()
    }
  }

  val artworkUrl = video.artworkUrl
  var thumbnail by remember(video.path, artworkUrl, highDefinition) {
    val cachedRemote =
      artworkUrl
        ?.takeIf { it.isNotBlank() }
        ?.let { app.video.player.presentation.components.RemoteImageLoader.getFromMemory(it) }
    mutableStateOf(
      cachedRemote ?: thumbnailRepository.peekThumbnailFromMemory(video, thumbWidthPx, thumbHeightPx),
    )
  }

  LaunchedEffect(video.path, artworkUrl, highDefinition) {
    if (thumbnail == null) {
      val resolved =
        if (!artworkUrl.isNullOrBlank()) {
          withContext(Dispatchers.IO) {
            app.video.player.domain.thumbnail.EmbeddedArtworkResolver.decodeArtworkUri(
              context = context,
              artworkUri = artworkUrl,
              maxSize = maxOf(thumbWidthPx, thumbHeightPx).coerceAtLeast(320),
            )
          }
        } else {
          null
        }
      val loaded = resolved ?: thumbnailRepository.getThumbnail(video, thumbWidthPx, thumbHeightPx)
      if (loaded != null) thumbnail = loaded
    }
  }

  val reduceThumbMotion = AppMotion.shouldReduceMotion()
  Box(
    modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
    contentAlignment = Alignment.Center,
  ) {
    Crossfade(
      targetState = thumbnail,
      animationSpec = tween(durationMillis = if (reduceThumbMotion) 0 else 220),
      label = "bento_media_thumbnail_fade",
    ) { bmp ->
    if (bmp != null) {
      val targetAspect = if (video.isAudio) (164f / 186f) else 16f / 9f
      val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
      val aspectMismatch = kotlin.math.abs(bmpAspect - targetAspect) > 0.20f || (!video.isAudio && bmp.height > bmp.width * 1.05f)
      if (aspectMismatch) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.fillMaxSize().blur(16.dp).alpha(0.55f),
          contentScale = ContentScale.Crop,
        )
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = if (video.isAudio) ContentScale.Crop else ContentScale.Fit,
        )
      } else {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      }
    } else {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = if (video.isAudio) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(28.dp),
          tint = if (video.isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        )
      }
    }
    }

    // Play button specular overlay (can be hidden, e.g. for audio pulsing)
    if (showPlayOverlay) {
      Box(
        modifier = Modifier
          .size(28.dp)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = Color.White,
        )
      }
    }
  }
}

