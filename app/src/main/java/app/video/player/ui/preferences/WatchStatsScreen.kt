@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.video.player.ui.preferences

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.presentation.components.AppAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.video.player.presentation.components.AppDialogTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.R
import app.video.player.domain.media.model.Video
import app.video.player.domain.thumbnail.ThumbnailRepository
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.presentation.components.RemoteImage
import app.video.player.repository.WatchMediaStats
import app.video.player.repository.WatchStatsRepository
import app.video.player.repository.WatchStatsSnapshot
import app.video.player.ui.browser.music.cleanDisplayMusicTitle
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.appGlassSurface
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.player.controls.cleanDisplayVideoTitle
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.RetroThemePalette
import app.video.player.ui.theme.SignatureThemePalette
import app.video.player.ui.theme.expressiveDisplayFontForText
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.utils.media.HttpUtils
import app.video.player.utils.media.MediaUtils
import app.video.player.utils.media.fileExtension
import app.video.player.utils.storage.FileTypeUtils
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private data class StatsThemeTokens(
  val style: SurfaceInterfaceStyle,
  val retro: RetroThemePalette?,
  val sig: SignatureThemePalette?,
  val borderScale: Float,
  val isDark: Boolean,
  val cardCornerRadius: Dp,
  val controlCornerRadius: Dp,
  val cardShape: RoundedCornerShape,
  val badgeShape: RoundedCornerShape,
  val chipShape: RoundedCornerShape,
  val barShape: RoundedCornerShape,
  val thumbShape: RoundedCornerShape,
  val tileShape: RoundedCornerShape,
  val useDashed: Boolean,
  val useHardShadow: Boolean,
  val dividerColor: Color,
) {
  fun controlBorder(fallbackColor: Color): BorderStroke? = when {
    useDashed -> null
    retro != null -> BorderStroke(1.5.dp, retro.border)
    sig != null -> sig.toBorderStroke(borderScale)
    style == SurfaceInterfaceStyle.MinimalOutline && borderScale > 0f ->
      BorderStroke(1.dp, fallbackColor.copy(alpha = 0.45f * borderScale))
    else -> null
  }
}

@Composable
private fun rememberStatsThemeTokens(): StatsThemeTokens {
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  val cardCornerRadius = when {
    retro != null -> 0.dp
    sig != null -> sig.cardCornerRadius
    else -> 20.dp
  }
  val controlCornerRadius = when {
    retro != null -> 0.dp
    sig != null -> sig.controlCornerRadius
    else -> 999.dp
  }
  val thumbCorner = when {
    retro != null -> 0.dp
    sig != null -> sig.controlCornerRadius
    else -> 10.dp
  }
  val tileCorner = when {
    retro != null -> 0.dp
    sig != null -> sig.controlCornerRadius
    else -> 14.dp
  }
  val barCorner = when {
    retro != null -> 0.dp
    sig != null -> (sig.controlCornerRadius / 2f).coerceAtLeast(2.dp)
    else -> 999.dp
  }
  val dividerColor = when {
    retro != null -> retro.border.copy(alpha = 0.45f)
    sig != null -> sig.border.copy(alpha = if (sig.useDashedBorders) 0.50f else 0.40f)
    else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f)
  }
  return StatsThemeTokens(
    style = style,
    retro = retro,
    sig = sig,
    borderScale = borderScale,
    isDark = isDark,
    cardCornerRadius = cardCornerRadius,
    controlCornerRadius = controlCornerRadius,
    cardShape = RoundedCornerShape(cardCornerRadius),
    badgeShape = RoundedCornerShape(controlCornerRadius),
    chipShape = RoundedCornerShape(controlCornerRadius),
    barShape = RoundedCornerShape(barCorner),
    thumbShape = RoundedCornerShape(thumbCorner),
    tileShape = RoundedCornerShape(tileCorner),
    useDashed = sig?.useDashedBorders == true,
    useHardShadow = retro != null || sig?.hardShadowColor != null,
    dividerColor = dividerColor,
  )
}

@Composable
private fun StatsDivider(
  tokens: StatsThemeTokens,
  modifier: Modifier = Modifier,
) {
  if (tokens.useDashed) {
    val color = tokens.dividerColor
    Canvas(modifier = modifier.fillMaxWidth().height(1.dp)) {
      drawLine(
        color = color,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 1.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
      )
    }
  } else {
    Box(
      modifier = modifier
        .fillMaxWidth()
        .height(1.dp)
        .background(tokens.dividerColor),
    )
  }
}

private data class WatchLeaderboardItem(
  val media: WatchMediaStats,
  val displayTitle: String,
)

private val NonTitleKeyRegex = Regex("[^\\p{L}\\p{N}]+")

private fun cleanStatsTitle(raw: String, isAudio: Boolean): String {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return raw
  val ext = trimmed.substringAfterLast('.', missingDelimiterValue = "").lowercase(Locale.ROOT)
  val knownExtensions = if (isAudio) FileTypeUtils.AUDIO_EXTENSIONS else FileTypeUtils.VIDEO_EXTENSIONS
  val noExt =
    if (ext.isNotEmpty() && ext in knownExtensions && trimmed.length > ext.length + 1) {
      trimmed.dropLast(ext.length + 1).trim()
    } else {
      trimmed
    }
  val cleaned = if (isAudio) cleanDisplayMusicTitle(noExt) else cleanDisplayVideoTitle(noExt)
  return cleaned.ifBlank { noExt }.ifBlank { trimmed }
}

private fun aggregateWatchMediaEntries(
  entries: Map<String, WatchMediaStats>,
  isAudio: Boolean,
): List<WatchLeaderboardItem> {
  val filtered =
    entries.entries.filter { (key, media) ->
      media.seconds > 0 && isWatchMediaAudio(key, media) == isAudio
    }
  if (filtered.isEmpty()) return emptyList()

  return filtered
    .groupBy { (key, media) ->
      val cleaned = cleanStatsTitle(media.title, isAudio)
      val normalized = cleaned.lowercase(Locale.ROOT).replace(NonTitleKeyRegex, " ").trim()
      normalized.ifEmpty { key.lowercase(Locale.ROOT) }
    }
    .values
    .map { group ->
      val ordered = group.sortedWith(compareByDescending<Map.Entry<String, WatchMediaStats>> { it.value.lastWatchedAt }.thenByDescending { it.value.seconds })
      val best = ordered.first().value
      val displayTitle =
        ordered
          .map { cleanStatsTitle(it.value.title, isAudio) }
          .filter { it.isNotBlank() }
          .minByOrNull { it.length }
          ?: cleanStatsTitle(best.title, isAudio)
      val artworkUri = ordered.firstNotNullOfOrNull { it.value.artworkUri?.takeIf(String::isNotBlank) }
      val sourceUri = ordered.firstNotNullOfOrNull { it.value.sourceUri?.takeIf(String::isNotBlank) }
      val totalSeconds = group.sumOf { it.value.seconds }
      val totalSessions = group.sumOf { it.value.sessions }
      val latestAt = group.maxOf { it.value.lastWatchedAt }
      WatchLeaderboardItem(
        media = best.copy(
          artworkUri = artworkUri,
          sourceUri = sourceUri,
          seconds = totalSeconds,
          sessions = totalSessions,
          isAudio = isAudio,
          lastWatchedAt = latestAt,
        ),
        displayTitle = displayTitle,
      )
    }
    .sortedByDescending { it.media.seconds }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfileWatchStatistics() {
  val configuration = androidx.compose.ui.platform.LocalConfiguration.current
  val isTablet = configuration.smallestScreenWidthDp >= 600
  val repository = koinInject<WatchStatsRepository>()
  val scope = rememberCoroutineScope()
  val revision by repository.revision.collectAsStateWithLifecycle()
  val stats by produceState(WatchStatsSnapshot(), repository, revision) { value = repository.snapshot() }
  var confirmReset by rememberSaveable { mutableStateOf(false) }
  val tokens = rememberStatsThemeTokens()

  val horizontalPadding = if (isTablet) 24.dp else 16.dp
  val topVideos = remember(stats.media) { aggregateWatchMediaEntries(stats.media, isAudio = false).take(8) }
  val allAudioItems = remember(stats.media) { aggregateWatchMediaEntries(stats.media, isAudio = true) }
  val topAudios = remember(allAudioItems) { allAudioItems.take(8) }

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 0.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(R.string.watch_stats_title).uppercase(Locale.getDefault()),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = tokens.retro?.primary ?: tokens.sig?.primary ?: MaterialTheme.colorScheme.primary,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        enabled = stats.totalSeconds > 0 || stats.sessions > 0 || stats.media.isNotEmpty(),
        onClick = { confirmReset = true },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = stringResource(R.string.watch_stats_reset),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }

    WatchTimeBentoCard(stats = stats, tokens = tokens)
    WeeklyActivityBentoCard(days = stats.days, tokens = tokens)

    MediaLeaderboardBentoCard(
      title = stringResource(R.string.watch_stats_top_media),
      emptyText = stringResource(R.string.watch_stats_empty_video),
      icon = Icons.RoundedFilled.Videocam,
      badgeColor = MaterialTheme.colorScheme.primaryContainer,
      badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      mediaList = topVideos,
      tokens = tokens,
      revealKey = "video",
    )

    MediaLeaderboardBentoCard(
      title = stringResource(R.string.watch_stats_top_media_audio),
      emptyText = stringResource(R.string.watch_stats_empty_audio),
      icon = Icons.RoundedFilled.Audiotrack,
      badgeColor = MaterialTheme.colorScheme.tertiaryContainer,
      badgeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      mediaList = topAudios,
      tokens = tokens,
      revealKey = "audio",
    )

    MusicListeningInsightsBentoCard(audioItems = allAudioItems, tokens = tokens)
  }

  if (confirmReset) {
    AlertDialog(
      onDismissRequest = { confirmReset = false },
      title = { Text(stringResource(R.string.watch_stats_reset)) },
      text = { Text(stringResource(R.string.watch_stats_reset_confirm)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmReset = false
            scope.launch { repository.clear() }
          },
        ) {
          Text(
            stringResource(R.string.watch_stats_reset),
            color = MaterialTheme.colorScheme.error,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmReset = false }) {
          Text(stringResource(R.string.generic_cancel))
        }
      },
    )
  }
}

@Composable
private fun BentoCard(
  tokens: StatsThemeTokens,
  modifier: Modifier = Modifier,
  containerColor: Color = settingsFrostedCardColor(),
  content: @Composable () -> Unit,
) {
  val glassActive = liquidGlassActive()
  val shadowPad = if (tokens.useHardShadow) 3.dp else 0.dp
  val dashedColor = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant
  val dashedStroke = tokens.sig?.borderWidth ?: 1.dp
  val border = if (glassActive || tokens.useDashed) null else settingsFrostedCardBorder()

  Box(
    modifier = modifier
      .padding(end = shadowPad, bottom = shadowPad)
      .retroHardShadow(tokens.style, offset = 3.dp)
      .neoBrutalShadow(tokens.style, offset = 3.dp, cornerRadius = tokens.cardCornerRadius),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .appGlassSurface(
          shape = tokens.cardShape,
          containerColor = containerColor,
          enabled = glassActive,
        )
        .softClayHighlight(tokens.style, cornerRadius = tokens.cardCornerRadius)
        .voidDashedBorder(
          enabled = tokens.useDashed,
          color = dashedColor,
          cornerRadius = tokens.cardCornerRadius,
          strokeWidth = dashedStroke,
        ),
      shape = tokens.cardShape,
      color = if (glassActive) Color.Transparent else containerColor,
      border = border,
      content = content,
    )
  }
}

@Composable
private fun WatchTimeBentoCard(
  stats: WatchStatsSnapshot,
  tokens: StatsThemeTokens,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val revealProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
  var hasAnimated by rememberSaveable { mutableStateOf(reduceMotion) }

  LaunchedEffect(stats.totalSeconds, stats.sessions, reduceMotion) {
    if (reduceMotion) {
      revealProgress.snapTo(1f)
      hasAnimated = true
    } else if (!hasAnimated && (stats.totalSeconds > 0L || stats.sessions > 0L)) {
      hasAnimated = true
      revealProgress.snapTo(0f)
      revealProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
      )
    } else if (hasAnimated && revealProgress.value < 1f) {
      revealProgress.snapTo(1f)
    }
  }

  val progress = if (stats.totalSeconds == 0L && stats.sessions == 0L) 1f else revealProgress.value
  val displayedSeconds = (stats.totalSeconds * progress).toLong()
  val displayedSessions = (stats.sessions * progress).toLong()
  val durationText = formatHumanDuration(displayedSeconds)
  val sessionsLabel = if (displayedSessions == 1L) "1 session" else "$displayedSessions sessions"
  val chipBorder = tokens.controlBorder(MaterialTheme.colorScheme.outlineVariant)

  BentoCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = tokens.badgeShape,
          color = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
          border = tokens.controlBorder(MaterialTheme.colorScheme.primary),
          modifier = Modifier
            .size(36.dp)
            .voidDashedBorder(
              enabled = tokens.useDashed,
              color = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant,
              cornerRadius = tokens.controlCornerRadius,
              strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
            ),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.AutoAwesome,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.watch_stats_total_time).uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(R.string.watch_stats_overall_playback),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        Text(
          text = durationText,
          style = MaterialTheme.typography.displaySmallEmphasized.copy(fontFeatureSettings = "tnum"),
          fontFamily = expressiveDisplayFontForText(durationText),
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false).padding(end = 10.dp),
        )

        Surface(
          shape = tokens.chipShape,
          color = tokens.retro?.surfaceAlt ?: tokens.sig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest,
          contentColor = tokens.retro?.ink ?: tokens.sig?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
          border = chipBorder,
          modifier = Modifier.voidDashedBorder(
            enabled = tokens.useDashed,
            color = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant,
            cornerRadius = tokens.controlCornerRadius,
            strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
          ),
        ) {
          Text(
            text = sessionsLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun WeeklyActivityBentoCard(
  days: Map<String, Long>,
  tokens: StatsThemeTokens,
) {
  val today = LocalDate.now()
  val dates = remember(today) { (6 downTo 0).map { today.minusDays(it.toLong()) } }
  val values = dates.map { days[it.toString()] ?: 0L }
  val max = values.maxOrNull() ?: 0L
  val chartMax = max.coerceAtLeast(1L)

  var selectedDateIndex by rememberSaveable { mutableStateOf(6) }
  val safeIndex = selectedDateIndex.coerceIn(0, dates.lastIndex)
  val selectedDate = dates[safeIndex]
  val selectedWatchTime = values[safeIndex]

  val primaryColor = MaterialTheme.colorScheme.primary
  val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (tokens.isDark) 0.42f else 0.56f)
  val reduceMotion = AppMotion.shouldReduceMotion()
  val waveProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
  var hasAnimatedBars by rememberSaveable { mutableStateOf(reduceMotion) }

  LaunchedEffect(max, reduceMotion) {
    if (reduceMotion) {
      waveProgress.snapTo(1f)
      hasAnimatedBars = true
    } else if (!hasAnimatedBars && max > 0L) {
      hasAnimatedBars = true
      waveProgress.snapTo(0f)
      waveProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 780, easing = LinearEasing),
      )
    } else if (hasAnimatedBars && waveProgress.value < 1f) {
      waveProgress.snapTo(1f)
    }
  }

  BentoCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = tokens.badgeShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            border = tokens.controlBorder(MaterialTheme.colorScheme.tertiary),
            modifier = Modifier
              .size(36.dp)
              .voidDashedBorder(
                enabled = tokens.useDashed,
                color = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant,
                cornerRadius = tokens.controlCornerRadius,
                strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
              ),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.AccessTime,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          Text(
            text = stringResource(R.string.watch_stats_last_seven_days),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        val durationText = formatHumanDuration(selectedWatchTime)
        val headerLabel = when (safeIndex) {
          6 -> stringResource(R.string.watch_stats_today, durationText)
          5 -> "Yesterday: $durationText"
          else -> "${selectedDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}: $durationText"
        }

        Surface(
          shape = tokens.chipShape,
          color = if (safeIndex == 6) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
          contentColor = if (safeIndex == 6) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
          border = tokens.controlBorder(MaterialTheme.colorScheme.primary),
          modifier = Modifier
            .clip(tokens.chipShape)
            .voidDashedBorder(
              enabled = tokens.useDashed,
              color = if (safeIndex == 6) MaterialTheme.colorScheme.primary else (tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant),
              cornerRadius = tokens.controlCornerRadius,
              strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
            )
            .clickable { selectedDateIndex = 6 },
        ) {
          Text(
            text = headerLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          )
        }
      }

      // Slim, readable 7-day bar chart with staggered left-to-right Calm rise.
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(148.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        dates.forEachIndexed { index, date ->
          val value = values[index]
          val isToday = index == 6
          val isSelected = index == safeIndex
          val targetFraction =
            if (value > 0L && max > 0L) {
              (value.toFloat() / chartMax.toFloat()).coerceIn(0.18f, 1f)
            } else {
              0f
            }
          val barStart = index * 0.07f
          val barLocalRaw = ((waveProgress.value - barStart) / 0.58f).coerceIn(0f, 1f)
          val barEased = if (reduceMotion || max == 0L) 1f else FastOutSlowInEasing.transform(barLocalRaw)
          val animatedFraction = targetFraction * barEased

          val animatedBarWidth by animateDpAsState(
            targetValue = if (isSelected) 16.dp else 12.dp,
            animationSpec = if (reduceMotion) snap() else tween(durationMillis = 180, easing = FastOutSlowInEasing),
            label = "weeklyBarWidth$index",
          )
          val dayShortLabel =
            date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2)

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
              .weight(1f)
              .clip(tokens.tileShape)
              .clickable { selectedDateIndex = index }
              .padding(vertical = 2.dp),
          ) {
            Box(
              modifier = Modifier.height(16.dp),
              contentAlignment = Alignment.Center,
            ) {
              if (value > 0L && barEased > 0.25f) {
                Text(
                  text = formatCompactDuration(value),
                  style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontFeatureSettings = "tnum",
                  ),
                  fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                  color = if (isSelected || isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }

            Box(
              modifier = Modifier
                .width(animatedBarWidth)
                .height(90.dp)
                .clip(tokens.barShape)
                .background(trackColor)
                .then(
                  if (isSelected && tokens.useDashed) {
                    Modifier.voidDashedBorder(
                      enabled = true,
                      color = primaryColor,
                      cornerRadius = if (tokens.barShape == RoundedCornerShape(999.dp)) 8.dp else 2.dp,
                      strokeWidth = 1.dp,
                      dashLength = 3.dp,
                      gapLength = 2.dp,
                    )
                  } else if (isSelected) {
                    Modifier.border(
                      width = 1.25.dp,
                      color = primaryColor.copy(alpha = 0.85f),
                      shape = tokens.barShape,
                    )
                  } else if (tokens.retro != null) {
                    Modifier.border(
                      width = 1.dp,
                      color = tokens.retro.border.copy(alpha = 0.35f),
                      shape = tokens.barShape,
                    )
                  } else {
                    Modifier
                  },
                ),
              contentAlignment = Alignment.BottomCenter,
            ) {
              if (value > 0L && animatedFraction > 0.01f) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animatedFraction.coerceIn(0.01f, 1f))
                    .clip(tokens.barShape)
                    .background(
                      if (isSelected || isToday) {
                        Brush.verticalGradient(
                          listOf(
                            MaterialTheme.colorScheme.tertiary,
                            primaryColor,
                          ),
                        )
                      } else {
                        Brush.verticalGradient(
                          listOf(
                            primaryColor.copy(alpha = 0.78f),
                            primaryColor,
                          ),
                        )
                      },
                    ),
                )
              }
            }

            when {
              isSelected -> {
                Surface(
                  shape = tokens.badgeShape,
                  color = primaryColor,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.height(22.dp).width(28.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = dayShortLabel,
                      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                    )
                  }
                }
              }
              isToday -> {
                Surface(
                  shape = tokens.badgeShape,
                  color = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  border = BorderStroke(1.dp, primaryColor.copy(alpha = 0.6f)),
                  modifier = Modifier.height(22.dp).width(28.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = dayShortLabel,
                      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                    )
                  }
                }
              }
              else -> {
                Box(
                  modifier = Modifier.height(22.dp).width(28.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = dayShortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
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

@Composable
private fun MediaLeaderboardBentoCard(
  title: String,
  emptyText: String,
  icon: AppIcon,
  badgeColor: Color,
  badgeContentColor: Color,
  mediaList: List<WatchLeaderboardItem>,
  tokens: StatsThemeTokens,
  revealKey: String,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val rowReveal = remember(revealKey) { Animatable(if (reduceMotion) 1f else 0f) }
  var hasAnimatedRows by rememberSaveable(revealKey) { mutableStateOf(reduceMotion) }

  LaunchedEffect(mediaList.isNotEmpty(), reduceMotion) {
    if (reduceMotion) {
      rowReveal.snapTo(1f)
      hasAnimatedRows = true
    } else if (!hasAnimatedRows && mediaList.isNotEmpty()) {
      hasAnimatedRows = true
      rowReveal.snapTo(0f)
      rowReveal.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 720, easing = LinearEasing),
      )
    } else if (hasAnimatedRows && rowReveal.value < 1f) {
      rowReveal.snapTo(1f)
    }
  }

  BentoCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = tokens.badgeShape,
            color = badgeColor,
            contentColor = badgeContentColor,
            border = tokens.controlBorder(badgeContentColor),
            modifier = Modifier
              .size(36.dp)
              .voidDashedBorder(
                enabled = tokens.useDashed,
                color = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant,
                cornerRadius = tokens.controlCornerRadius,
                strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
              ),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (mediaList.isNotEmpty()) {
          Surface(
            shape = tokens.chipShape,
            color = tokens.retro?.surfaceAlt ?: tokens.sig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
            border = tokens.controlBorder(MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.voidDashedBorder(
              enabled = tokens.useDashed,
              color = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant,
              cornerRadius = tokens.controlCornerRadius,
              strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
            ),
          ) {
            Text(
              text = "${mediaList.size}",
              style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
              fontWeight = FontWeight.Bold,
              color = tokens.retro?.ink ?: tokens.sig?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            )
          }
        }
      }

      if (mediaList.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val maxSeconds = mediaList.firstOrNull()?.media?.seconds?.coerceAtLeast(1L) ?: 1L
        Column(modifier = Modifier.fillMaxWidth()) {
          mediaList.forEachIndexed { index, item ->
            val rowStart = index * 0.05f
            val rowRaw = ((rowReveal.value - rowStart) / 0.60f).coerceIn(0f, 1f)
            val rowProgressFactor = if (reduceMotion) 1f else FastOutSlowInEasing.transform(rowRaw)
            LeaderboardMediaRow(
              rank = index + 1,
              item = item,
              maxSeconds = maxSeconds,
              progressFactor = rowProgressFactor,
              tokens = tokens,
            )
            if (index < mediaList.lastIndex) {
              StatsDivider(
                tokens = tokens,
                modifier = Modifier.padding(start = 38.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LeaderboardMediaRow(
  rank: Int,
  item: WatchLeaderboardItem,
  maxSeconds: Long,
  progressFactor: Float,
  tokens: StatsThemeTokens,
) {
  val media = item.media
  val rankAccent = when (rank) {
    1 -> Color(0xFFFFB300)
    2 -> Color(0xFF90A4AE)
    3 -> Color(0xFFCD7F32)
    else -> MaterialTheme.colorScheme.onSurfaceVariant
  }
  val rankContainerColor = when (rank) {
    1 -> Color(0xFFFFB300).copy(alpha = if (tokens.isDark) 0.18f else 0.24f)
    2 -> Color(0xFF90A4AE).copy(alpha = if (tokens.isDark) 0.18f else 0.22f)
    3 -> Color(0xFFCD7F32).copy(alpha = if (tokens.isDark) 0.18f else 0.22f)
    else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.60f)
  }
  val barFillColor = if (rank == 1) Color(0xFFFFB300) else MaterialTheme.colorScheme.primary
  val context = LocalContext.current
  val rawProgress = (media.seconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)
  val animatedProgress = (rawProgress * progressFactor).coerceIn(0f, 1f)

  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(tokens.tileShape)
      .clickable {
        val video = resolveWatchStatsVideo(context, media)
        if (video != null) {
          MediaUtils.playFile(
            source = video,
            context = context,
            launchSource = "watch_stats",
            title = item.displayTitle,
            isAudio = media.isAudio,
          )
        }
      }
      .padding(vertical = 8.dp, horizontal = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      shape = tokens.badgeShape,
      color = rankContainerColor,
      contentColor = rankAccent,
      border = if (rank <= 3 || tokens.retro != null) BorderStroke(1.dp, rankAccent.copy(alpha = if (rank <= 3) 0.55f else 0.35f)) else null,
      modifier = Modifier.size(26.dp),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = "$rank",
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
          fontWeight = FontWeight.ExtraBold,
        )
      }
    }

    WatchMediaArtwork(media = media, tokens = tokens)

    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Text(
        text = item.displayTitle,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(4.dp)
          .clip(tokens.barShape)
          .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (tokens.isDark) 0.55f else 0.72f)),
      ) {
        if (animatedProgress > 0.005f) {
          Box(
            modifier = Modifier
              .fillMaxHeight()
              .fillMaxWidth(animatedProgress.coerceAtLeast(0.03f))
              .clip(tokens.barShape)
              .background(barFillColor),
          )
        }
      }
    }

    Text(
      text = formatHumanDuration(media.seconds),
      style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
private fun WatchMediaArtwork(
  media: WatchMediaStats,
  tokens: StatsThemeTokens,
) {
  val context = LocalContext.current
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val density = LocalDensity.current
  val widthPx = with(density) { 60.dp.roundToPx() }
  val heightPx = with(density) { 42.dp.roundToPx() }

  val generatedThumbnail by
    produceState<Bitmap?>(
      initialValue = null,
      media.sourceUri,
      media.title,
      media.artworkUri,
      widthPx,
      heightPx,
    ) {
      if (!media.artworkUri.isNullOrBlank()) return@produceState
      val video =
        withContext(Dispatchers.IO) {
          resolveWatchStatsVideo(context, media)
        } ?: return@produceState
      val raw = thumbnailRepository.getThumbnail(video, widthPx, heightPx) ?: return@produceState
      val usable = withContext(Dispatchers.Default) { !raw.isNearlySolidBlack() }
      value = if (usable) raw else null
    }

  val fallbackTint =
    if (media.isAudio) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
  val fallbackBg =
    if (media.isAudio) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.40f)
  val thumbBorder = tokens.controlBorder(MaterialTheme.colorScheme.outlineVariant)

  Box(
    modifier = Modifier
      .size(width = 60.dp, height = 42.dp)
      .clip(tokens.thumbShape)
      .background(fallbackBg)
      .then(if (thumbBorder != null) Modifier.border(thumbBorder, tokens.thumbShape) else Modifier),
    contentAlignment = Alignment.Center,
  ) {
    // Always paint the crisp fallback icon underneath so failed/pending RemoteImage never leaves a blank box.
    Icon(
      imageVector = if (media.isAudio) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.Videocam,
      contentDescription = null,
      tint = fallbackTint.copy(alpha = 0.85f),
      modifier = Modifier.size(20.dp),
    )

    when {
      !media.artworkUri.isNullOrBlank() -> {
        RemoteImage(
          url = media.artworkUri,
          contentDescription = null,
          maxDimensionPx = 200,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      }

      generatedThumbnail != null -> {
        Image(
          bitmap = generatedThumbnail!!.asImageBitmap(),
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      }
    }
  }
}

private fun Bitmap.isNearlySolidBlack(): Boolean {
  if (width <= 0 || height <= 0) return true
  if (config == Bitmap.Config.HARDWARE) return false
  val cols = 8
  val rows = 6
  var brightCount = 0
  for (y in 0 until rows) {
    val py = ((y + 0.5f) * height / rows).toInt().coerceIn(0, height - 1)
    for (x in 0 until cols) {
      val px = ((x + 0.5f) * width / cols).toInt().coerceIn(0, width - 1)
      val c = getPixel(px, py)
      val r = (c shr 16) and 0xFF
      val g = (c shr 8) and 0xFF
      val b = c and 0xFF
      val luma = (r * 299 + g * 587 + b * 114) / 1000
      if (luma > 18) {
        brightCount++
        if (brightCount >= 3) return false
      }
    }
  }
  return true
}

private fun resolveWatchStatsVideo(
  context: Context,
  media: WatchMediaStats,
): Video? {
  val source =
    media.sourceUri
      ?.takeIf(String::isNotBlank)
      ?: findLegacyMediaUri(context, media.title, isAudio = media.isAudio)?.toString()
      ?: return null

  val parsed = runCatching { Uri.parse(source) }.getOrNull()
  val uri =
    if (parsed == null || parsed.scheme.isNullOrBlank()) {
      Uri.fromFile(File(source))
    } else {
      parsed
    }

  return Video(
    id = source.hashCode().toLong(),
    title = media.title,
    displayName = media.title,
    path = source,
    uri = uri,
    duration = 0L,
    durationFormatted = "",
    size = 0L,
    sizeFormatted = "",
    dateModified = 0L,
    dateAdded = 0L,
    mimeType = if (media.isAudio) "audio/*" else "video/*",
    bucketId = "",
    bucketDisplayName = "",
    width = 0,
    height = 0,
    fps = 0f,
    resolution = "",
    isAudio = media.isAudio,
  )
}

internal fun isWatchMediaAudio(key: String, media: WatchMediaStats): Boolean {
  val rawCandidates = listOfNotNull(media.sourceUri, key, media.title)
  val candidates =
    rawCandidates.flatMap { raw ->
      val decoded = runCatching { Uri.decode(raw) }.getOrDefault(raw)
      if (decoded != raw) listOf(raw, decoded) else listOf(raw)
    }
  if (candidates.any { it.fileExtension() in FileTypeUtils.AUDIO_EXTENSIONS }) return true
  if (candidates.any { s ->
      s.fileExtension() in FileTypeUtils.VIDEO_EXTENSIONS ||
        s.contains("/video/", ignoreCase = true) ||
        s.contains("/video%2f", ignoreCase = true) ||
        s.contains("video:", ignoreCase = true) ||
        s.contains("video%3a", ignoreCase = true) ||
        s.contains("includeItemTypes=Movie", ignoreCase = true) ||
        s.contains("includeItemTypes=Episode", ignoreCase = true) ||
        s.contains("includeItemTypes=Video", ignoreCase = true) ||
        (s.contains("/movies/", ignoreCase = true) && !HttpUtils.isMusicStreamingUrl(s))
    }) return false
  if (media.isAudio) return true
  if (candidates.any { s ->
      s.contains("/audio/", ignoreCase = true) ||
        s.contains("audio%3A", ignoreCase = true) ||
        s.contains("/music/", ignoreCase = true) ||
        s.contains("includeItemTypes=Audio", ignoreCase = true) ||
        HttpUtils.isMusicStreamingUrl(s)
    }) return true
  return false
}

/**
 * Older watch_stats.json entries predate sourceUri. Recover a local video/audio by its display name so
 * those rows can get thumbnails immediately instead of waiting for the item to be played again.
 */
private fun findLegacyMediaUri(
  context: Context,
  title: String,
  isAudio: Boolean = false,
): Uri? {
  val displayName = title.substringAfterLast('/').substringAfterLast('\\').trim()
  if (displayName.isBlank()) return null

  val resolver = context.contentResolver
  val contentUri = if (isAudio) MediaStore.Audio.Media.EXTERNAL_CONTENT_URI else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
  val projection =
    arrayOf(
      MediaStore.MediaColumns._ID,
      MediaStore.MediaColumns.DISPLAY_NAME,
    )

  fun query(selection: String, argument: String): Uri? =
    runCatching {
      resolver.query(
        contentUri,
        projection,
        selection,
        arrayOf(argument),
        null,
      )?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val id = cursor.getLong(0)
        ContentUris.withAppendedId(contentUri, id)
      }
    }.getOrNull()

  query("${projection[1]} = ?", displayName)?.let { return it }

  val stem = displayName.substringBeforeLast('.', displayName)
  if (stem.isNotBlank()) {
    query("${projection[1]} LIKE ?", "$stem.%")?.let { return it }
  }
  return null
}

@Composable
private fun MusicListeningInsightsBentoCard(
  audioItems: List<WatchLeaderboardItem>,
  tokens: StatsThemeTokens,
) {
  val context = LocalContext.current
  val playStats by app.video.player.ui.browser.music.SongPlayCountTracker.stats.collectAsStateWithLifecycle()
  val totalAudioSeconds = remember(audioItems) { audioItems.sumOf { it.media.seconds } }
  val totalTrackPlays = remember(playStats, audioItems) {
    val tracked = playStats.values.sumOf { it.playCount.toLong() }
    if (tracked > 0L) tracked else audioItems.sumOf { it.media.sessions }
  }
  val losslessPlayed = remember(audioItems) {
    audioItems.count { app.video.player.ui.browser.music.isLosslessAudioPath(it.media.sourceUri ?: it.media.title) }
  }
  val lossyPlayed = (audioItems.size - losslessPlayed).coerceAtLeast(0)
  val highlightLossless = losslessPlayed > 0 && losslessPlayed >= lossyPlayed
  val highlightStandard = lossyPlayed > 0 && lossyPlayed > losslessPlayed

  val topArtists by produceState<List<Pair<String, Int>>>(
    initialValue = emptyList(),
    playStats,
    audioItems,
  ) {
    value =
      withContext(Dispatchers.IO) {
        if (playStats.isEmpty()) return@withContext emptyList()
        val songs = runCatching { app.video.player.ui.browser.music.MusicLibraryScanner.scanSongs(context) }.getOrDefault(emptyList())
        if (songs.isEmpty()) return@withContext emptyList()
        songs
          .mapNotNull { song ->
            val count = playStats[song.path]?.playCount ?: 0
            if (count > 0 && song.artist.isNotBlank()) song.artist to count else null
          }
          .groupBy({ it.first }, { it.second })
          .mapValues { (_, counts) -> counts.sum() }
          .entries
          .sortedByDescending { it.value }
          .take(5)
          .map { it.key to it.value }
      }
  }

  BentoCard(tokens = tokens, modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = tokens.badgeShape,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          border = tokens.controlBorder(MaterialTheme.colorScheme.secondary),
          modifier = Modifier
            .size(36.dp)
            .voidDashedBorder(
              enabled = tokens.useDashed,
              color = tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant,
              cornerRadius = tokens.controlCornerRadius,
              strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
            ),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.Audiotrack,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Music Listening Insights",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val totalPlaysLabel = if (totalTrackPlays == 1L) "1 play" else "$totalTrackPlays plays"
          Text(
            text = "${formatHumanDuration(totalAudioSeconds)} listened • $totalPlaysLabel",
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      if (audioItems.isNotEmpty()) {
        val neutralTileColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (tokens.isDark) 0.42f else 0.56f)
        val accentTileColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (tokens.isDark) 0.55f else 0.72f)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = tokens.tileShape,
            color = if (highlightLossless) accentTileColor else neutralTileColor,
            border = if (tokens.useDashed) null else if (highlightLossless) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else tokens.controlBorder(MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .weight(1f)
              .voidDashedBorder(
                enabled = tokens.useDashed,
                color = if (highlightLossless) MaterialTheme.colorScheme.primary else (tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant),
                cornerRadius = if (tokens.sig != null) tokens.sig.controlCornerRadius else 14.dp,
                strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
              ),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
              Text(
                text = "$losslessPlayed",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = if (highlightLossless) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "Lossless / Hi-Res",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Surface(
            shape = tokens.tileShape,
            color = if (highlightStandard) accentTileColor else neutralTileColor,
            border = if (tokens.useDashed) null else if (highlightStandard) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else tokens.controlBorder(MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
              .weight(1f)
              .voidDashedBorder(
                enabled = tokens.useDashed,
                color = if (highlightStandard) MaterialTheme.colorScheme.primary else (tokens.sig?.border ?: MaterialTheme.colorScheme.outlineVariant),
                cornerRadius = if (tokens.sig != null) tokens.sig.controlCornerRadius else 14.dp,
                strokeWidth = tokens.sig?.borderWidth ?: 1.dp,
              ),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
              Text(
                text = "$lossyPlayed",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
                color = if (highlightStandard) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Standard Audio",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }

      if (topArtists.isNotEmpty()) {
        Text(
          text = "TOP ARTISTS",
          style = MaterialTheme.typography.labelSmall,
          letterSpacing = 0.8.sp,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
        )
        Column(modifier = Modifier.fillMaxWidth()) {
          topArtists.forEachIndexed { idx, (artist, plays) ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${idx + 1}. $artist",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              Text(
                text = if (plays == 1) "1 play" else "$plays plays",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
              )
            }
            if (idx < topArtists.lastIndex) {
              StatsDivider(tokens = tokens)
            }
          }
        }
      } else if (audioItems.isEmpty()) {
        Text(
          text = "Play some music to see artist, lossless, and listening time insights.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

private fun formatCompactDuration(seconds: Long): String {
  if (seconds <= 0L) return ""
  val hours = seconds / 3600
  val minutes = (seconds % 3600) / 60
  return when {
    hours > 0 && minutes >= 30 -> "${hours}h+"
    hours > 0 -> "${hours}h"
    minutes > 0 -> "${minutes}m"
    else -> "${seconds}s"
  }
}

private fun formatHumanDuration(seconds: Long): String {
  if (seconds <= 0L) return "0m"
  val hours = seconds / 3600
  val minutes = (seconds % 3600) / 60
  val remainingSeconds = seconds % 60

  return when {
    hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
    hours > 0 -> "${hours}h"
    minutes > 0 -> "${minutes}m"
    else -> "${remainingSeconds}s"
  }
}
