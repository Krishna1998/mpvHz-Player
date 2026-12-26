@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package app.video.player.ui.preferences

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import app.video.player.presentation.components.AppDialogTextButton as TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import app.video.player.ui.liquidglass.appGlassSurface
import app.video.player.ui.liquidglass.liquidGlassActive
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.R
import app.video.player.domain.media.model.Video
import app.video.player.domain.thumbnail.ThumbnailRepository
import app.video.player.presentation.components.RemoteImage
import app.video.player.repository.WatchMediaStats
import app.video.player.repository.WatchStatsRepository
import app.video.player.repository.WatchStatsSnapshot
import app.video.player.utils.media.HttpUtils
import app.video.player.utils.media.MediaUtils
import app.video.player.utils.media.fileExtension
import app.video.player.utils.storage.FileTypeUtils
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.AppShapeScale
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.expressiveDisplayFontForText
import app.video.player.ui.theme.rememberConnectedShape
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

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

  val horizontalPadding = if (isTablet) 24.dp else 16.dp

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Text(
          text = stringResource(R.string.watch_stats_title),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      TextButton(
        enabled = stats.totalSeconds > 0 || stats.sessions > 0 || stats.media.isNotEmpty(),
        onClick = { confirmReset = true },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          text = stringResource(R.string.watch_stats_reset),
          style = MaterialTheme.typography.labelMedium,
        )
      }
    }

    // Bento Grid Section
    WatchTimeBentoCard(stats)
    WeeklyActivityBentoCard(stats.days)

    val topVideos =
      remember(stats.media) {
        stats.media.entries
          .filter { it.value.seconds > 0 && !isWatchMediaAudio(it.key, it.value) }
          .sortedByDescending { it.value.seconds }
          .take(8)
          .map { it.value }
      }

    val topAudios =
      remember(stats.media) {
        stats.media.entries
          .filter { it.value.seconds > 0 && isWatchMediaAudio(it.key, it.value) }
          .sortedByDescending { it.value.seconds }
          .take(8)
          .map { it.value.copy(isAudio = true) }
      }

    // Separate Glass UI Cards for Most Watched (Video) and Most Listened (Audio)
    MediaLeaderboardBentoCard(
      title = stringResource(R.string.watch_stats_top_media),
      emptyText = stringResource(R.string.watch_stats_empty_video),
      icon = Icons.RoundedFilled.Videocam,
      badgeColor = MaterialTheme.colorScheme.primaryContainer,
      badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
      mediaList = topVideos,
    )

    MediaLeaderboardBentoCard(
      title = stringResource(R.string.watch_stats_top_media_audio),
      emptyText = stringResource(R.string.watch_stats_empty_audio),
      icon = Icons.RoundedFilled.Audiotrack,
      badgeColor = MaterialTheme.colorScheme.tertiaryContainer,
      badgeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
      mediaList = topAudios,
    )

    MusicListeningInsightsBentoCard(stats = stats)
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
  modifier: Modifier = Modifier,
  shape: RoundedCornerShape = AppShapeScale.large,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
  border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
  content: @Composable () -> Unit,
) {
  val glassActive = liquidGlassActive()
  Surface(
    modifier = modifier.appGlassSurface(
      shape = shape,
      containerColor = containerColor,
      enabled = glassActive,
    ),
    shape = shape,
    color = if (glassActive) Color.Transparent else containerColor,
    border = if (glassActive) null else border,
    content = content,
  )
}

@Composable
private fun WatchTimeBentoCard(stats: WatchStatsSnapshot) {
  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(36.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
            }
          }
          Column {
            Text(
              text = stringResource(R.string.watch_stats_total_time).uppercase(Locale.getDefault()),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
              letterSpacing = 1.sp,
            )
            Text(
              text = stringResource(R.string.watch_stats_overall_playback),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.surfaceContainerHighest,
          contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
          Text(
            text = stringResource(R.string.watch_stats_sessions, stats.sessions),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      Text(
        text = formatHumanDuration(stats.totalSeconds),
        style = MaterialTheme.typography.displaySmallEmphasized,
        fontFamily = expressiveDisplayFontForText(formatHumanDuration(stats.totalSeconds)),
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}


@Composable
private fun WeeklyActivityBentoCard(days: Map<String, Long>) {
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
  val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.size(36.dp),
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
          )
        }

        val durationText = formatHumanDuration(selectedWatchTime)
        val headerLabel = when (safeIndex) {
          6 -> stringResource(R.string.watch_stats_today, durationText)
          5 -> "Yesterday: $durationText"
          else -> "${selectedDate.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())}: $durationText"
        }

        Surface(
          shape = MaterialTheme.shapes.medium,
          color = if (safeIndex == 6) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
          contentColor = if (safeIndex == 6) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable { selectedDateIndex = 6 },
        ) {
          Text(
            text = headerLabel,
            style = MaterialTheme.typography.labelLargeEmphasized,
            fontFamily = expressiveDisplayFontForText(durationText),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
          )
        }
      }

      // Bar Chart
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .height(134.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
      ) {
        dates.forEachIndexed { index, date ->
          val value = values[index]
          val isToday = index == 6
          val isSelected = index == safeIndex
          val fraction = if (max > 0L) (value.toFloat() / chartMax.toFloat()).coerceIn(0f, 1f) else 0f
          val animatedFraction by animateFloatAsState(
            targetValue = fraction,
            animationSpec = if (AppMotion.shouldReduceMotion()) snap() else AppMotion.Spatial.Expressive,
            label = "weeklyWatchBar$index",
          )

          val animatedBarWidth by animateDpAsState(
            targetValue = if (isSelected) 22.dp else 18.dp,
            animationSpec = if (AppMotion.shouldReduceMotion()) snap() else AppMotion.Spatial.ExpressiveDp,
            label = "weeklyBarWidth$index",
          )

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(8.dp))
              .clickable { selectedDateIndex = index }
              .padding(vertical = 2.dp),
          ) {
            // Track & Fill bar
            Box(
              modifier = Modifier
                .width(animatedBarWidth)
                .height(96.dp)
                .clip(CircleShape)
                .background(
                  if (isSelected) trackColor.copy(alpha = 0.95f) else trackColor,
                )
                .then(
                  if (isSelected) {
                    Modifier.border(
                      1.5.dp,
                      MaterialTheme.colorScheme.primary,
                      CircleShape,
                    )
                  } else {
                    Modifier
                  }
                ),
              contentAlignment = Alignment.BottomCenter,
            ) {
              if (value > 0L) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(animatedFraction.coerceAtLeast(0.12f))
                    .clip(CircleShape)
                    .background(
                      if (isSelected || isToday) {
                        Brush.verticalGradient(
                          listOf(
                            MaterialTheme.colorScheme.tertiary,
                            MaterialTheme.colorScheme.primary,
                          ),
                        )
                      } else {
                        Brush.verticalGradient(
                          listOf(
                            primaryColor.copy(alpha = 0.85f),
                            primaryColor,
                          ),
                        )
                      },
                    ),
                )
              }
            }

            // Day label
            when {
              isSelected -> {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primary,
                  contentColor = MaterialTheme.colorScheme.onPrimary,
                  modifier = Modifier.size(22.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
              isToday -> {
                Surface(
                  shape = CircleShape,
                  color = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(20.dp),
                ) {
                  Box(contentAlignment = Alignment.Center) {
                    Text(
                      text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                      style = MaterialTheme.typography.labelSmall,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }
              }
              else -> {
                Box(
                  modifier = Modifier.size(20.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
  icon: app.video.player.ui.icons.AppIcon,
  badgeColor: Color,
  badgeContentColor: Color,
  mediaList: List<WatchMediaStats>,
) {
  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f, fill = false),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = CircleShape,
            color = badgeColor,
            contentColor = badgeContentColor,
            modifier = Modifier.size(36.dp),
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
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
          ) {
            Text(
              text = "${mediaList.size}",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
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
        val maxSeconds = mediaList.firstOrNull()?.seconds?.coerceAtLeast(1L) ?: 1L
        Column(verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing)) {
          mediaList.forEachIndexed { index, media ->
            LeaderboardMediaRow(
              rank = index + 1,
              media = media,
              maxSeconds = maxSeconds,
              index = index,
              itemCount = mediaList.size,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun LeaderboardMediaRow(
  rank: Int,
  media: WatchMediaStats,
  maxSeconds: Long,
  index: Int,
  itemCount: Int,
) {
  val rankColor = when (rank) {
    1 -> Color(0xFFFFB300) // Gold
    2 -> Color(0xFF90A4AE) // Silver
    3 -> Color(0xFFCD7F32) // Bronze
    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
  }

  val rankContainerColor = when (rank) {
    1 -> Color(0xFFFFB300).copy(alpha = 0.18f)
    2 -> Color(0xFF90A4AE).copy(alpha = 0.18f)
    3 -> Color(0xFFCD7F32).copy(alpha = 0.18f)
    else -> MaterialTheme.colorScheme.surfaceContainerHighest
  }

  val context = LocalContext.current
  Surface(
    onClick = {
      val video = resolveWatchStatsVideo(context, media)
      if (video != null) {
        MediaUtils.playFile(
          source = video,
          context = context,
          launchSource = "watch_stats",
          title = media.title,
          isAudio = media.isAudio,
        )
      }
    },
    shape = rememberConnectedShape(index, itemCount, ConnectedLayout.Vertical),
    color = settingsFrostedCardColor(isAndroid17 = true),
    border = settingsFrostedCardBorder(isAndroid17 = true),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Rank Pill
      Surface(
        shape = CircleShape,
        color = rankContainerColor,
        contentColor = rankColor,
        modifier = Modifier.size(28.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = "$rank",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }

      // Thumbnail
      WatchMediaArtwork(media)

      // Title and Progress
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = media.title,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
        )

        // Mini relative progress bar
        val progress = (media.seconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape),
          color = if (rank == 1) Color(0xFFFFB300) else MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
      }

      // Duration
      Text(
        text = formatHumanDuration(media.seconds),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
      )
    }
  }
}

@Composable
private fun WatchMediaArtwork(media: WatchMediaStats) {
  val context = LocalContext.current
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val density = LocalDensity.current
  val widthPx = with(density) { 68.dp.roundToPx() }
  val heightPx = with(density) { 48.dp.roundToPx() }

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
      value = thumbnailRepository.getThumbnail(video, widthPx, heightPx)
    }

  Box(
    modifier =
      Modifier
        .size(width = 68.dp, height = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    contentAlignment = Alignment.Center,
  ) {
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

      else -> {
        Icon(
          imageVector = if (media.isAudio) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.PlayArrow,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(24.dp),
        )
      }
    }
  }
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
  if (media.isAudio) return true
  val candidates = sequenceOf(media.sourceUri, key, media.title).filterNotNull()
  if (candidates.any { s ->
      val ext = s.fileExtension()
      ext in FileTypeUtils.AUDIO_EXTENSIONS ||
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
private fun MusicListeningInsightsBentoCard(stats: WatchStatsSnapshot) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val playStats by app.video.player.ui.browser.music.SongPlayCountTracker.stats.collectAsStateWithLifecycle()
  val audioEntries =
    remember(stats.media) {
      stats.media.entries.filter { it.value.seconds > 0 && isWatchMediaAudio(it.key, it.value) }
    }
  val totalAudioSeconds = remember(audioEntries) { audioEntries.sumOf { it.value.seconds } }
  val totalTrackPlays = remember(playStats, audioEntries) {
    val tracked = playStats.values.sumOf { it.playCount.toLong() }
    if (tracked > 0L) tracked else audioEntries.sumOf { it.value.sessions }
  }
  val losslessPlayed = remember(audioEntries) {
    audioEntries.count { app.video.player.ui.browser.music.isLosslessAudioPath(it.value.sourceUri ?: it.key) }
  }
  val lossyPlayed = (audioEntries.size - losslessPlayed).coerceAtLeast(0)

  val topArtists by produceState<List<Pair<String, Int>>>(
    initialValue = emptyList(),
    playStats,
    audioEntries,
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

  BentoCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Surface(
          shape = AppShapeScale.small,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.size(32.dp),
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
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
          )
          Text(
            text = "${formatHumanDuration(totalAudioSeconds)} listened • $totalTrackPlays plays",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      if (audioEntries.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = AppShapeScale.small,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.weight(1f),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
              Text(
                text = "$losslessPlayed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Text(
                text = "Lossless / Hi-Res",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Surface(
            shape = AppShapeScale.small,
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
            modifier = Modifier.weight(1f),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
              Text(
                text = "$lossyPlayed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Standard Audio",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      if (topArtists.isNotEmpty()) {
        Text(
          text = "Top Artists",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          topArtists.forEachIndexed { idx, (artist, plays) ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "${idx + 1}. $artist",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
              )
              Text(
                text = "$plays plays",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else if (audioEntries.isEmpty()) {
        Text(
          text = "Play some music to see artist, lossless, and listening time insights.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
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
