/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import app.video.player.ui.components.AppTooltipIconButton

import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.R
import app.video.player.preferences.AudioPreferences
import app.video.player.preferences.MusicPlayingIndicatorStyle
import app.video.player.preferences.BrowserPreferences
import app.video.player.preferences.VideoSwipeAction
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.components.RemoteImage
import app.video.player.ui.browser.cards.SelectionIndicator
import app.video.player.ui.browser.cards.VideoSwipeSurface
import app.video.player.ui.browser.cards.animatedSelectionColor
import app.video.player.ui.browser.cards.MediaSelectionNeighbors
import app.video.player.ui.browser.cards.rememberMediaSelectionShape
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.AnimatedIcon
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.browser.cards.mediaCardClickable
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.player.controls.components.tvContextMenu
import app.video.player.ui.player.controls.components.tvFocusGroup
import app.video.player.ui.tv.tvFocusMemory
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.player.controls.components.MiniAudioVisualizer
import app.video.player.ui.player.controls.components.MusicPlayingArtworkIndicator
import app.video.player.ui.player.controls.components.MusicPlayingStatusRow
import app.video.player.domain.media.model.Video
import app.video.player.domain.thumbnail.ThumbnailRepository
import app.video.player.domain.thumbnail.getArtwork
import app.video.player.ui.theme.AppShapeScale
import org.koin.compose.koinInject

private val SoundtrackSuffixRegex = Regex(
  """\s*(?:[-–—|]\s*from\b.*|\(\s*from\b[^)]*\)?)\s*$""",
  RegexOption.IGNORE_CASE,
)

/** Strips noisy trailing soundtrack tags for display only without altering stored metadata. */
internal fun cleanDisplayMusicTitle(raw: String): String {
  val cleaned = raw.replace(SoundtrackSuffixRegex, "").trim()
  return cleaned.ifEmpty { raw }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SharedMusicTrackListItem(
  title: String,
  subtitle: String? = null,
  artworkUrl: String? = null,
  albumArtUri: Uri? = null,
  durationSeconds: Long? = null,
  trailingText: String? = null,
  isPlaying: Boolean = false,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  fallbackIcon: AppIcon = Icons.RoundedFilled.Audiotrack,
  isCircular: Boolean = false,
  coverArtSizeDp: Int = 48,
  isFavorite: Boolean = false,
  onFavoriteClick: (() -> Unit)? = null,
  trailingContent: (@Composable () -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  swipeIdentity: String = title,
  isWatched: Boolean? = null,
  onSwipeAction: ((VideoSwipeAction) -> Unit)? = null,
  audioSong: MusicSong? = null,
  shape: Shape? = null,
  containerColor: Color? = null,
  showFormatBadge: Boolean = true,
) {
  val selectionShape = rememberMediaSelectionShape(isSelected, false, selectionNeighbors)
  val trackStyle = rememberSurfaceInterfaceStyle()
  val trackRetro = trackStyle.retroPaletteOrNull()
  val trackSig = trackStyle.signaturePaletteOrNull()
  val cardShape =
    when {
      trackRetro != null -> RoundedCornerShape(0.dp)
      !isSelected && shape != null -> shape
      trackSig != null -> RoundedCornerShape(trackSig.cardCornerRadius)
      else -> RoundedCornerShape(18.dp)
    }
  val preferences = koinInject<BrowserPreferences>()
  val leftAction by preferences.videoSwipeLeft.collectAsState()
  val rightAction by preferences.videoSwipeRight.collectAsState()
  val borderScale = rememberSurfaceBorderScale()
  val dashedSig = trackSig?.takeIf { it.useDashedBorders }
  VideoSwipeSurface(
    identity = swipeIdentity,
    leftAction = leftAction,
    rightAction = rightAction,
    isWatched = isWatched,
    enabled = !isSelected && onSwipeAction != null,
    onAction = onSwipeAction,
    modifier = modifier
      .fillMaxWidth()
      .then(
        when {
          trackRetro != null ->
            Modifier
              .padding(end = 2.dp, bottom = 2.dp)
              .retroHardShadow(trackStyle, offset = 2.dp)
          trackSig?.hardShadowColor != null ->
            Modifier
              .padding(end = 2.dp, bottom = 2.dp)
              .neoBrutalShadow(trackStyle, offset = 2.dp, cornerRadius = trackSig.cardCornerRadius)
          else -> Modifier
        },
      )
      .tvFocusHighlight(cardShape, focusedScale = 1.03f)
      .clip(cardShape)
      .then(Modifier.softClayHighlight(trackStyle, cornerRadius = trackSig?.cardCornerRadius ?: 0.dp))
      .then(
        when {
          dashedSig != null && !isSelected ->
            Modifier.voidDashedBorder(
              enabled = true,
              color = if (isPlaying) dashedSig.primary else dashedSig.border.copy(
                alpha = if (dashedSig.borderRespectsScale) (dashedSig.border.alpha * borderScale).coerceIn(0f, 1f) else dashedSig.border.alpha,
              ),
              cornerRadius = dashedSig.cardCornerRadius,
              strokeWidth = if (isPlaying) dashedSig.borderWidth.coerceAtLeast(1.5.dp) else dashedSig.borderWidth,
            )
          trackRetro != null && isPlaying && !isSelected ->
            Modifier.border(2.dp, trackRetro.primary, cardShape)
          trackRetro != null && !isSelected ->
            Modifier.border(1.5.dp, trackRetro.border, cardShape)
          trackSig != null && isPlaying && !isSelected ->
            Modifier.border(trackSig.borderWidth.coerceAtLeast(1.5.dp), trackSig.primary, cardShape)
          trackSig != null && !isSelected ->
            trackSig.toBorderStroke(borderScale)?.let { Modifier.border(it, cardShape) } ?: Modifier
          borderScale <= 0f -> Modifier
          isPlaying && !isSelected ->
            Modifier.border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f * borderScale), cardShape)
          !isSelected ->
            Modifier.border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f * borderScale), cardShape)
          else -> Modifier
        }
      )
      .tvContextMenu(onLongClick)
      .semantics { selected = isSelected }
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick),
    shape = cardShape,
    colors = CardDefaults.cardColors(
      containerColor = animatedSelectionColor(
        selected = isSelected,
        unselectedColor =
          when {
            trackRetro != null && isPlaying -> trackRetro.surfaceAlt
            trackRetro != null -> trackRetro.surface
            trackSig != null && isPlaying -> trackSig.surfaceAlt
            trackSig != null -> trackSig.surface
            isPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
            else -> containerColor ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
          },
      ),
      contentColor = trackRetro?.ink ?: trackSig?.ink ?: MaterialTheme.colorScheme.onSurface,
    ),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .padding(horizontal = 10.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val itemArtSize = if (isCircular) (coverArtSizeDp * 1.3f).toInt().coerceAtLeast(48).dp else coverArtSizeDp.dp
      val artCorner = when {
        isCircular -> 999.dp
        trackRetro != null -> 0.dp
        trackSig != null -> (trackSig.controlCornerRadius * 0.75f).coerceAtLeast(2.dp)
        else -> 12.dp
      }
      val artShape =
        when {
          isCircular -> CircleShape
          trackRetro != null -> RoundedCornerShape(0.dp)
          trackSig != null -> RoundedCornerShape(artCorner)
          else -> AppShapeScale.medium
        }
      Box(
        modifier = Modifier
          .size(itemArtSize)
          .clip(artShape)
          .then(
            when {
              trackRetro != null -> Modifier.border(1.5.dp, trackRetro.border, artShape)
              dashedSig != null ->
                Modifier.voidDashedBorder(
                  enabled = true,
                  color = dashedSig.border.copy(alpha = (dashedSig.border.alpha * 0.85f).coerceIn(0f, 1f)),
                  cornerRadius = artCorner,
                  strokeWidth = 1.dp,
                  dashLength = 3.dp,
                  gapLength = 2.5.dp,
                )
              trackSig != null && (!trackSig.borderRespectsScale || borderScale > 0f) -> {
                val thumbWidth = if (!trackSig.borderRespectsScale) 1.5.dp else 1.dp
                val alphaScale = if (trackSig.borderRespectsScale) borderScale else 1f
                Modifier.border(
                  thumbWidth,
                  trackSig.border.copy(alpha = (trackSig.border.alpha * alphaScale).coerceIn(0f, 1f)),
                  artShape,
                )
              }
              trackSig == null && borderScale > 0f ->
                Modifier.border(
                  width = if (trackStyle == SurfaceInterfaceStyle.MinimalOutline) 1.dp else 0.75.dp,
                  color = MaterialTheme.colorScheme.onSurface.copy(
                    alpha = (if (trackStyle == SurfaceInterfaceStyle.MinimalOutline) 0.28f else 0.14f) * borderScale,
                  ),
                  shape = artShape,
                )
              else -> Modifier
            },
          )
          .background(trackRetro?.surfaceHighest ?: trackSig?.surfaceHighest ?: MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
      ) {
        when {
          !artworkUrl.isNullOrBlank() -> {
            RemoteImage(
              maxDimensionPx = with(androidx.compose.ui.platform.LocalDensity.current) {
                itemArtSize.roundToPx() * if (isCircular) 2 else 1
              },
              url = artworkUrl,
              contentDescription = title,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          }
          albumArtUri != null || audioSong != null -> {
            LocalAlbumArtImage(
              uri = albumArtUri,
              audioSong = audioSong,
              contentDescription = title,
              modifier = Modifier.fillMaxSize(),
            )
          }
          else -> {
            Icon(
              imageVector = fallbackIcon,
              contentDescription = null,
              tint = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(if (isCircular) 28.dp else 20.dp),
            )
          }
        }

        if (isPlaying && !isSelected) {
          val audioPreferences = koinInject<AudioPreferences>()
          val indicatorStyle by audioPreferences.musicPlayingIndicatorStyle.collectAsState()
          val paused by PlaybackSession.propBoolean["pause"].collectAsState()
          val isPlaybackActive = paused != true
          MusicPlayingArtworkIndicator(
            style = indicatorStyle,
            isPlaybackActive = isPlaybackActive,
            compact = true,
          )
        }
        SelectionIndicator(
          selected = isSelected,
          modifier = Modifier.align(if (isCircular) Alignment.Center else Alignment.TopEnd).padding(4.dp),
        )
      }

      Spacer(modifier = Modifier.width(12.dp))

      val displayTitle = remember(title) { cleanDisplayMusicTitle(title) }
      val playingTextColor = when {
        trackRetro != null -> trackRetro.primary
        trackSig != null && !trackSig.isDark -> trackSig.ink
        trackSig != null -> trackSig.primary
        else -> MaterialTheme.colorScheme.primary
      }
      val playingSubtitleColor = when {
        trackRetro != null -> trackRetro.muted
        trackSig != null && !trackSig.isDark -> trackSig.muted
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = displayTitle,
            style = if (isPlaying) MaterialTheme.typography.bodyLargeEmphasized else MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (isPlaying) playingTextColor else (trackRetro?.ink ?: trackSig?.ink ?: MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.weight(1f, fill = false),
          )
          if (isPlaying) {
            val playingCorner = when {
              trackRetro != null -> 0.dp
              trackSig != null -> (trackSig.controlCornerRadius * 0.45f).coerceAtLeast(2.dp)
              else -> 4.dp
            }
            val playingShape = RoundedCornerShape(playingCorner)
            Surface(
              shape = playingShape,
              color = when {
                trackRetro != null -> trackRetro.primary
                trackSig != null -> trackSig.primary
                else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
              },
              border = when {
                trackRetro != null -> BorderStroke(1.dp, trackRetro.border)
                dashedSig != null -> null
                trackSig != null -> BorderStroke(
                  if (!trackSig.borderRespectsScale) 1.dp else 0.75.dp,
                  if (trackSig.isDark) trackSig.primary else trackSig.border,
                )
                else -> null
              },
              modifier = if (dashedSig != null) {
                Modifier.voidDashedBorder(
                  enabled = true,
                  color = dashedSig.primary,
                  cornerRadius = playingCorner,
                  strokeWidth = 0.9.dp,
                  dashLength = 2.5.dp,
                  gapLength = 2.dp,
                )
              } else {
                Modifier
              },
            ) {
              Text(
                text = "PLAYING",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = trackRetro?.onPrimary ?: trackSig?.onPrimary ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
              )
            }
          }
        }
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = if (isPlaying) playingSubtitleColor else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      val audioFormatBadge = remember(audioSong?.path) {
        val ext = audioSong?.path?.substringAfterLast('.', "")?.uppercase().orEmpty()
        when (ext) {
          "FLAC", "WAV", "ALAC" -> "FLAC"
          "OPUS", "OGG" -> "OPUS"
          "M4A", "AAC" -> "AAC"
          "MP3" -> "320K"
          else -> ext.takeIf { it.length in 2..4 }
        }
      }
      val hasDurationText = durationSeconds != null && durationSeconds > 0
      val rightTimeText =
        if (hasDurationText) DateUtils.formatElapsedTime(durationSeconds)
        else trailingText?.takeIf { it.isNotBlank() }
      val hasRightFormatBadge = showFormatBadge && audioFormatBadge != null
      if (rightTimeText != null || hasRightFormatBadge) {
        Spacer(modifier = Modifier.width(8.dp))
        Column(
          horizontalAlignment = Alignment.End,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          if (rightTimeText != null) {
            Text(
              text = rightTimeText,
              style = MaterialTheme.typography.labelMedium,
              color = if (isPlaying) playingTextColor else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (hasRightFormatBadge) {
            val isLosslessBadge = audioFormatBadge == "FLAC" || audioFormatBadge == "WAV" || audioFormatBadge == "ALAC"
            val badgeCorner = when {
              trackRetro != null -> 0.dp
              trackSig != null -> (trackSig.controlCornerRadius * 0.45f).coerceAtLeast(2.dp)
              else -> 999.dp
            }
            val badgeShape = when {
              trackRetro != null -> RoundedCornerShape(0.dp)
              trackSig != null -> RoundedCornerShape(badgeCorner)
              else -> CircleShape
            }
            val badgeBorderColor = when {
              trackRetro != null -> if (isLosslessBadge) trackRetro.primary else trackRetro.border
              trackSig != null && isLosslessBadge -> trackSig.primary
              trackSig != null -> trackSig.border.copy(
                alpha = if (trackSig.borderRespectsScale) (trackSig.border.alpha * borderScale).coerceIn(0f, 1f) else trackSig.border.alpha,
              )
              isLosslessBadge -> MaterialTheme.colorScheme.primary.copy(alpha = 0.50f * borderScale)
              else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f * borderScale)
            }
            Surface(
              shape = badgeShape,
              color = when {
                trackRetro != null && isLosslessBadge -> trackRetro.primary.copy(alpha = 0.22f)
                trackRetro != null -> trackRetro.surfaceHighest
                trackSig != null && isLosslessBadge -> trackSig.primary.copy(alpha = if (trackSig.isDark) 0.20f else 0.16f)
                trackSig != null -> trackSig.surfaceAlt
                isLosslessBadge -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
              },
              border = when {
                trackRetro != null -> BorderStroke(1.dp, badgeBorderColor)
                dashedSig != null -> null
                trackSig != null && (!trackSig.borderRespectsScale || borderScale > 0f) ->
                  BorderStroke(if (!trackSig.borderRespectsScale) 1.dp else 0.75.dp, badgeBorderColor)
                trackSig == null && borderScale > 0f -> BorderStroke(0.75.dp, badgeBorderColor)
                else -> null
              },
              modifier = if (dashedSig != null) {
                Modifier.voidDashedBorder(
                  enabled = true,
                  color = badgeBorderColor,
                  cornerRadius = badgeCorner,
                  strokeWidth = 0.8.dp,
                  dashLength = 2.5.dp,
                  gapLength = 2.dp,
                )
              } else {
                Modifier
              },
            ) {
              Text(
                text = audioFormatBadge,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp, letterSpacing = 0.3.sp),
                fontWeight = FontWeight.Bold,
                color = when {
                  trackRetro != null && isLosslessBadge -> trackRetro.ink
                  trackRetro != null -> trackRetro.muted
                  trackSig != null && isLosslessBadge -> if (trackSig.isDark) trackSig.primary else trackSig.ink
                  trackSig != null -> trackSig.ink.copy(alpha = if (trackSig.isDark) 0.88f else 0.82f)
                  isLosslessBadge -> MaterialTheme.colorScheme.primary
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
        }
      }

      if (onFavoriteClick != null) {
        val favTitle =
          stringResource(
            if (isFavorite) R.string.generic_remove_from_favorites else R.string.notification_add_to_favorites,
          )
        Spacer(modifier = Modifier.width(4.dp))
        AppTooltipIconButton(
          tooltipTitle = favTitle,
          tooltipDescription = if (isFavorite) "Remove track from Favorites" else "Add track to Favorites",
          onClick = onFavoriteClick,
          modifier = Modifier.size(48.dp).tvFocusHighlight(CircleShape, clipToShape = false),
        ) {
          AnimatedIcon(
            imageVector = if (isFavorite) Icons.RoundedFilled.Favorite else Icons.RoundedFilled.FavoriteBorder,
            contentDescription = stringResource(
              if (isFavorite) R.string.generic_remove_from_favorites else R.string.notification_add_to_favorites,
            ),
            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      if (trailingContent != null) {
        Spacer(modifier = Modifier.width(4.dp))
        trailingContent()
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SharedMusicGridCard(
  title: String,
  subtitle: String? = null,
  thirdLine: String? = null,
  artworkUrl: String? = null,
  albumArtUri: Uri? = null,
  fallbackIcon: AppIcon = Icons.RoundedFilled.Audiotrack,
  isCircular: Boolean = false,
  cardWidth: Dp? = null,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  isPlaying: Boolean = false,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val cardShape = rememberMediaSelectionShape(isSelected, true, selectionNeighbors)
  val cardPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette(isPlaying = isPlaying)
  Card(
    modifier = modifier
      .then(if (cardWidth != null) Modifier.width(cardWidth) else Modifier.fillMaxWidth())
      .tvFocusHighlight(cardShape, focusedScale = 1.03f)
      .clip(cardShape)
      .semantics { selected = isSelected }
      .tvContextMenu(onLongClick)
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick),
    shape = cardShape,
    border = if (isSelected) null else cardPalette.border,
    colors = CardDefaults.cardColors(
      containerColor = animatedSelectionColor(
        selected = isSelected,
        unselectedColor = cardPalette.containerColor,
      ),
    )
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = if (isCircular) Alignment.CenterHorizontally else Alignment.Start,
    ) {
      val audioPreferences = koinInject<AudioPreferences>()
      val indicatorStyle by audioPreferences.musicPlayingIndicatorStyle.collectAsState()
      val paused by PlaybackSession.propBoolean["pause"].collectAsState()
      val isPlaybackActive = paused != true

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .then(if (isCircular) Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp) else Modifier)
          .aspectRatio(1f)
          .then(if (isCircular) Modifier.clip(CircleShape) else Modifier)
          .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
      ) {
        when {
          !artworkUrl.isNullOrBlank() -> {
            RemoteImage(
              url = artworkUrl,
              contentDescription = title,
              contentScale = ContentScale.Crop,
              maxDimensionPx = 384,
              modifier = Modifier.fillMaxSize(),
            )
          }
          albumArtUri != null -> {
            LocalAlbumArtImage(
              uri = albumArtUri,
              contentDescription = title,
              modifier = Modifier.fillMaxSize(),
            )
          }
          else -> {
            Icon(
              imageVector = fallbackIcon,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(if (isCircular) 48.dp else 36.dp),
            )
          }
        }

        SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))
        if (isPlaying && !isSelected) {
          MusicPlayingArtworkIndicator(
            style = indicatorStyle,
            isPlaybackActive = isPlaybackActive,
          )
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = if (isCircular) Alignment.CenterHorizontally else Alignment.Start,
      ) {
        Text(
          text = title,
          style = if (isCircular) MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
          else MaterialTheme.typography.bodyLarge.copy(
            fontWeight = if (isPlaying) FontWeight.ExtraBold else FontWeight.Bold
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = cardPalette.titleColor,
          textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
          modifier = Modifier.fillMaxWidth(),
        )

        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = cardPalette.subtitleColor,
            textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        if (!thirdLine.isNullOrBlank()) {
          Text(
            text = thirdLine,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            textAlign = if (isCircular) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SharedMusicSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  onSeeAllClick: (() -> Unit)? = null,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = title,
      modifier = Modifier.weight(1f),
      style = MaterialTheme.typography.titleLargeEmphasized,
      color = MaterialTheme.colorScheme.onSurface,
    )
    if (onSeeAllClick != null) {
      TextButton(modifier = Modifier.tvFocusHighlight(CircleShape, clipToShape = false), onClick = onSeeAllClick) {
        Text(stringResource(R.string.profile_view_all))
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> SharedCompactTrackGridSection(
  title: String,
  tracks: List<T>,
  getId: (T) -> String,
  getTitle: (T) -> String,
  getSubtitle: (T) -> String,
  getArtworkUrl: (T) -> String?,
  onTrackClick: (T) -> Unit,
  modifier: Modifier = Modifier,
  onSeeAllClick: (() -> Unit)? = null,
) {
  val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
  val rowsCount = when {
    tracks.size >= 6 -> 3
    tracks.size >= 3 -> 2
    else -> 1
  }
  val textHeight = with(LocalDensity.current) {
    MaterialTheme.typography.bodyMedium.lineHeight.toDp() + MaterialTheme.typography.bodySmall.lineHeight.toDp()
  }
  val rowHeight = maxOf(if (isLandscape) 70.dp else 64.dp, textHeight + 16.dp)
  val itemWidth = if (isLandscape) 320.dp else 280.dp
  val gridHeight = rowHeight * rowsCount + 12.dp * (rowsCount - 1)

  Column(modifier = modifier) {
    SharedMusicSectionHeader(
      title = title,
      onSeeAllClick = onSeeAllClick,
    )
    LazyHorizontalGrid(
      rows = GridCells.Fixed(rowsCount),
      modifier = Modifier
        .tvFocusGroup()
        .height(gridHeight)
        .padding(horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      items(tracks, key = { getId(it) }) { track ->
        val artworkUrl = getArtworkUrl(track)
        Row(
          modifier = Modifier
            .width(itemWidth)
            .tvFocusMemory(listOf(title, getId(track)))
            .tvFocusHighlight(MaterialTheme.shapes.medium, clipToShape = false)
            .clip(MaterialTheme.shapes.medium)
            .mediaCardClickable(onClick = { onTrackClick(track) }),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(56.dp)
              .clip(MaterialTheme.shapes.small)
              .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
          ) {
            if (!artworkUrl.isNullOrBlank()) {
              RemoteImage(
                maxDimensionPx = 256,
                url = artworkUrl,
                contentDescription = getTitle(track),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
              )
            } else {
              Icon(
                imageVector = Icons.RoundedFilled.Audiotrack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
              )
            }
          }
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = getTitle(track),
              style = MaterialTheme.typography.bodyMediumEmphasized,
              color = MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            val subtitle = getSubtitle(track)
            if (subtitle.isNotBlank()) {
              Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
fun <T> SharedMusicCarouselSection(
  title: String,
  items: List<T>,
  getId: (T) -> String,
  getTitle: (T) -> String,
  getSubtitle: (T) -> String,
  getArtworkUrl: (T) -> String?,
  onClick: (T) -> Unit,
  modifier: Modifier = Modifier,
  onLongClick: ((T) -> Unit)? = null,
  onSeeAllClick: (() -> Unit)? = null,
  isCircular: Boolean = false,
  cardWidth: Dp = if (isCircular) 130.dp else 140.dp,
  fallbackIcon: AppIcon = if (isCircular) Icons.RoundedFilled.Person else Icons.RoundedFilled.Audiotrack,
  getFallbackIcon: ((T) -> AppIcon)? = null,
) {
  Column(modifier = modifier) {
    SharedMusicSectionHeader(
      title = title,
      onSeeAllClick = onSeeAllClick,
    )
    LazyRow(
      modifier = Modifier.tvFocusGroup(),
      horizontalArrangement = Arrangement.spacedBy(if (isCircular) 16.dp else 12.dp),
      contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
      items(items, key = { getId(it) }) { item ->
        SharedMusicGridCard(
          modifier = Modifier.tvFocusMemory(listOf(title, getId(item))),
          title = getTitle(item),
          subtitle = getSubtitle(item),
          artworkUrl = getArtworkUrl(item),
          fallbackIcon = getFallbackIcon?.invoke(item) ?: fallbackIcon,
          isCircular = isCircular,
          cardWidth = cardWidth,
          onClick = { onClick(item) },
          onLongClick = onLongClick?.let { { it(item) } },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SharedMusicDetailHeader(
  title: String,
  subtitle: String? = null,
  itemCountText: String? = null,
  artworkUrl: String? = null,
  fallbackIcon: AppIcon = Icons.RoundedFilled.Audiotrack,
  isCircular: Boolean = false,
  onPlayAll: (() -> Unit)? = null,
  onShuffle: (() -> Unit)? = null,
  trailingAction: (@Composable () -> Unit)? = null,
  playButtonText: String = stringResource(R.string.ui_play),
  modifier: Modifier = Modifier,
  playbackEnabled: Boolean = true,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier
          .size(88.dp)
          .clip(if (isCircular) CircleShape else MaterialTheme.shapes.large)
          .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
      ) {
        if (!artworkUrl.isNullOrBlank()) {
          RemoteImage(
            maxDimensionPx = 512,
            url = artworkUrl,
            contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = fallbackIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(32.dp),
          )
        }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmallEmphasized,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (!itemCountText.isNullOrBlank()) {
          Text(
            text = itemCountText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }

      if (trailingAction != null) {
        trailingAction()
      }
    }

    if (onPlayAll != null || onShuffle != null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (onPlayAll != null) {
          Button(
            onClick = onPlayAll,
            enabled = playbackEnabled,
            modifier = (if (onShuffle != null) Modifier.weight(1f) else Modifier.fillMaxWidth()).tvFocusHighlight(CircleShape, clipToShape = false),
            shapes = ButtonDefaults.shapes(),
          ) {
            Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(playButtonText, maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        }

        if (onShuffle != null) {
          FilledTonalButton(
            onClick = onShuffle,
            enabled = playbackEnabled,
            modifier = (if (onPlayAll != null) Modifier.weight(1f) else Modifier.fillMaxWidth()).tvFocusHighlight(CircleShape, clipToShape = false),
            shapes = ButtonDefaults.shapes(),
          ) {
            Icon(Icons.RoundedFilled.Shuffle, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.btn_label_shuffle), maxLines = 2, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

@Composable
fun LocalAlbumArtImage(
  uri: Uri?,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  audioSong: MusicSong? = null,
) {
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val revision by thumbnailRepository.cacheRevision.collectAsState()
  val generator by koinInject<BrowserPreferences>().thumbnailGenerator.collectAsState()
  val video = remember(audioSong) { audioSong?.toVideo() }
  val density = LocalDensity.current
  BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
    val widthPx = with(density) { if (maxWidth.value.isFinite()) maxWidth.roundToPx().coerceAtLeast(1) else 256 }
    val heightPx = with(density) { if (maxHeight.value.isFinite()) maxHeight.roundToPx().coerceAtLeast(1) else 256 }
    var retainedBitmap by remember(video, uri, generator, revision) {
      mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    var bitmap by remember(video, uri, widthPx, heightPx, generator, revision) {
      mutableStateOf(video?.let { thumbnailRepository.peekThumbnailFromMemory(it, widthPx, heightPx) }?.asImageBitmap() ?: retainedBitmap)
    }
    LaunchedEffect(video, uri, widthPx, heightPx, generator, revision) {
      val loaded = if (video != null) {
        thumbnailRepository.getThumbnail(video, widthPx, heightPx)
      } else {
        thumbnailRepository.getArtwork(uri?.toString(), widthPx = widthPx, heightPx = heightPx)
      }
      bitmap = loaded?.asImageBitmap()
      retainedBitmap = bitmap
    }

    val loaded = bitmap
    if (loaded != null) {
      val bmpAspect = loaded.width.toFloat() / loaded.height.toFloat()
      val aspectMismatch = kotlin.math.abs(bmpAspect - 1f) > 0.18f
      if (aspectMismatch) {
        Image(
          bitmap = loaded,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().blur(14.dp).alpha(0.55f),
        )
        Image(
          bitmap = loaded,
          contentDescription = contentDescription,
          contentScale = ContentScale.Fit,
          modifier = Modifier.fillMaxSize(),
        )
      } else {
        Image(
          bitmap = loaded,
          contentDescription = contentDescription,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }
    } else {
      Icon(
        imageVector = Icons.RoundedFilled.Audiotrack,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(24.dp),
      )
    }
  }
}

internal fun MusicSong.toVideo(): Video {
  return Video(
    id = id,
    title = title,
    displayName = title,
    path = path,
    uri = uri,
    duration = durationMs,
    durationFormatted = DateUtils.formatElapsedTime(durationMs / 1000),
    size = size,
    sizeFormatted = "",
    dateModified = dateModified,
    dateAdded = dateAdded,
    mimeType = "audio/*",
    bucketId = "",
    bucketDisplayName = "",
    width = 0,
    height = 0,
    fps = 0f,
    resolution = "",
    isAudio = true,
    artist = artist,
  )
}
