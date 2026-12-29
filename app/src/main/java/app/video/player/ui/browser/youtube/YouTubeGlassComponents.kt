/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.youtube

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.DarkMode
import org.koin.compose.koinInject
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.R
import app.video.player.ui.components.AppActionTooltipBox
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.data.youtube.YouTubeChannelSubscription
import app.video.player.data.youtube.YouTubeComment
import app.video.player.data.youtube.YouTubeFeedCategory
import app.video.player.data.youtube.YouTubePlaylist
import app.video.player.data.youtube.YouTubeQualityOption
import app.video.player.data.youtube.YouTubeStreamResult
import app.video.player.data.youtube.YouTubeTabConfig
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.data.youtube.YouTubeViewMode
import app.video.player.data.youtube.YouTubeWatchProgress
import app.video.player.domain.download.AppDownload
import app.video.player.domain.download.AppDownloadStatus
import app.video.player.presentation.components.RemoteImage
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.playerGlassSurface
import app.video.player.ui.player.controls.sharePlaybackItem
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import kotlin.math.absoluteValue

private val AvatarGradients =
  listOf(
    listOf(Color(0xFF4F8BFF), Color(0xFF1A46A0)),
    listOf(Color(0xFF3F8CFF), Color(0xFF1A46A0)),
    listOf(Color(0xFF9C42F4), Color(0xFF512DA8)),
    listOf(Color(0xFF00BFA5), Color(0xFF00695C)),
    listOf(Color(0xFFFF8F00), Color(0xFFE65100)),
    listOf(Color(0xFFE91E63), Color(0xFF880E4F)),
  )

@Composable
internal fun rememberIsDarkForSurface(): Boolean = rememberSurfaceIsDark()

@Composable
internal fun Modifier.youtubeCardSurface(
  shape: Shape,
  alpha: Float = 0.56f,
  accentBorder: Color? = null,
): Modifier {
  val style = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  val fallback = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = alpha)
  val bg = style.styledSolidBackground(isDark, fallback)
  val border = when {
    style == SurfaceInterfaceStyle.MinimalOutline ->
      BorderStroke(1.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.28f))
    style == SurfaceInterfaceStyle.MaterialExpressive -> null
    accentBorder != null && style == SurfaceInterfaceStyle.LiquidGlass ->
      if (borderScale > 0f) BorderStroke(0.75.dp, accentBorder.copy(alpha = 0.26f * borderScale)) else null
    style == SurfaceInterfaceStyle.LiquidGlass ->
      if (borderScale > 0f) BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f * borderScale)) else null
    else -> style.styledBorderStroke(isDark, borderScale)
  }
  val retroPal = style.retroPaletteOrNull()
  val sigPal = style.signaturePaletteOrNull()
  val effectiveShape = when {
    retroPal != null -> RoundedCornerShape(0.dp)
    sigPal != null -> RoundedCornerShape(sigPal.cardCornerRadius)
    else -> shape
  }
  return this
    .then(
      if (sigPal?.hardShadowColor != null) {
        Modifier.neoBrutalShadow(style, offset = 3.dp, cornerRadius = sigPal.cardCornerRadius)
      } else {
        Modifier
      },
    )
    .clip(effectiveShape)
    .background(bg, effectiveShape)
    .then(if (border != null) Modifier.border(border, effectiveShape) else Modifier)
}

@Composable
internal fun YouTubeSubscriptionsStrip(
  subscriptions: List<YouTubeChannelSubscription>,
  channelAvatars: Map<String, String>,
  selectedChannelId: String?,
  listState: LazyListState = rememberLazyListState(),
  onSelectChannel: (String?) -> Unit,
  onRemoveChannel: (String) -> Unit,
) {
  if (subscriptions.isEmpty()) return
  val isCompactPhone = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600

  // Keep the strip where the user scrolled; only nudge if the selected channel is off-screen or clipped.
  LaunchedEffect(selectedChannelId) {
    val targetId = selectedChannelId ?: return@LaunchedEffect
    val targetIndex =
      subscriptions.indexOfFirst { it.channelId == targetId }.takeIf { it >= 0 }
        ?: return@LaunchedEffect
    val layoutInfo =
      if (listState.layoutInfo.visibleItemsInfo.isNotEmpty()) {
        listState.layoutInfo
      } else {
        snapshotFlow { listState.layoutInfo }.first { it.visibleItemsInfo.isNotEmpty() }
      }
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
    val visibleStart = layoutInfo.viewportStartOffset + layoutInfo.beforeContentPadding
    val visibleEnd = layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding
    when {
      visibleItem == null -> {
        runCatching { listState.animateScrollToItem((targetIndex - 1).coerceAtLeast(0)) }
      }
      visibleItem.offset < visibleStart -> {
        val delta = (visibleItem.offset - visibleStart).toFloat()
        runCatching { listState.animateScrollBy(delta) }
      }
      visibleItem.offset + visibleItem.size > visibleEnd -> {
        val delta = ((visibleItem.offset + visibleItem.size) - visibleEnd).toFloat()
        runCatching { listState.animateScrollBy(delta) }
      }
    }
  }

  val allSelected = selectedChannelId == null
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Surface(
      shape = CircleShape,
      color =
        if (allSelected) {
          MaterialTheme.colorScheme.primary
        } else {
          MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.56f)
        },
      border =
        BorderStroke(
          width = if (allSelected) 1.dp else 0.75.dp,
          color =
            if (allSelected) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
            },
        ),
      modifier =
        Modifier
          .height(42.dp)
          .clip(CircleShape)
          .clickable { onSelectChannel(null) },
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "All (${subscriptions.size})",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
          color =
            if (allSelected) {
              MaterialTheme.colorScheme.onPrimary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          maxLines = 1,
        )
      }
    }

    LazyRow(
      state = listState,
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(end = if (isCompactPhone) 4.dp else 8.dp),
      horizontalArrangement = Arrangement.spacedBy(7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      items(subscriptions, key = { it.channelId }, contentType = { "yt_sub_channel" }) { sub ->
        val selected = selectedChannelId == sub.channelId
        Surface(
          shape = CircleShape,
          color =
            if (selected) {
              MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            } else {
              MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.48f)
            },
          border =
            BorderStroke(
              width = if (selected) 1.dp else 0.75.dp,
              color =
                if (selected) {
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                } else {
                  MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                },
            ),
          modifier =
            Modifier
              .height(42.dp)
              .clip(CircleShape)
              .clickable { onSelectChannel(sub.channelId) },
        ) {
          Row(
            modifier =
              Modifier.padding(
                start = 6.dp,
                end = if (selected) 8.dp else 14.dp,
              ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            YouTubeChannelAvatar(
              name = sub.name,
              channelId = sub.channelId,
              avatarUrl = channelAvatars[sub.channelId] ?: sub.avatarUrl,
              size = 30.dp,
              highlighted = selected,
            )
            Text(
              text = sub.name,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
              color =
                if (selected) {
                  MaterialTheme.colorScheme.onSurface
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant
                },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.widthIn(max = if (isCompactPhone) 144.dp else 188.dp),
            )
            if (selected) {
              Box(
                modifier =
                  Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                    .clickable { onRemoveChannel(sub.channelId) },
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Close,
                  contentDescription = "Unsubscribe",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(14.dp),
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun YouTubeChannelAvatar(
  name: String,
  channelId: String,
  avatarUrl: String? = null,
  size: Dp = 38.dp,
  highlighted: Boolean = false,
) {
  val palette =
    remember(channelId, name) {
      val seed = (channelId.ifBlank { name }).hashCode().absoluteValue
      AvatarGradients[seed % AvatarGradients.size]
    }
  val gradientBrush = remember(palette) { Brush.linearGradient(palette) }
  val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Y"
  val avatarRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val avatarShape = if (avatarRetro != null) RoundedCornerShape(0.dp) else CircleShape
  Box(
    modifier =
      Modifier
        .size(size)
        .clip(avatarShape)
        .background(gradientBrush)
        .then(
          when {
            avatarRetro != null ->
              Modifier.border(2.dp, if (highlighted) MaterialTheme.colorScheme.primary else avatarRetro.border, avatarShape)
            highlighted ->
              Modifier.border(2.dp, MaterialTheme.colorScheme.primary, avatarShape)
            else ->
              Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), avatarShape)
          },
        ),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = initial,
      color = Color.White,
      fontWeight = FontWeight.Bold,
      fontSize = (size.value * 0.42f).sp,
    )
    if (!avatarUrl.isNullOrBlank()) {
      RemoteImage(
        url = avatarUrl,
        contentDescription = name,
        contentScale = ContentScale.Crop,
        maxDimensionPx = 256,
        modifier = Modifier.fillMaxSize().clip(CircleShape),
      )
    }
  }
}

private val CompactVideoCardShape = RoundedCornerShape(16.dp)
private val RegularVideoCardShape = RoundedCornerShape(18.dp)

@Composable
internal fun YouTubeVideoCard(
  video: YouTubeVideoItem,
  isSaved: Boolean,
  compact: Boolean,
  channelAvatarUrl: String? = null,
  watchProgress: YouTubeWatchProgress? = null,
  onClick: () -> Unit,
  onMoreClick: () -> Unit,
  onToggleSave: () -> Unit,
  onDownloadClick: (() -> Unit)? = null,
  onAudioClick: (() -> Unit)? = null,
) {
  // Official YouTube-style borderless video card: edge-to-edge 16:9 poster in feed mode,
  // clean rounded borderless poster in compact 2-col grid, no boxy container or 4-button row.
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clickable(onClick = onClick),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(16f / 9f)
          .then(if (compact) Modifier.clip(RoundedCornerShape(10.dp)) else Modifier),
    ) {
      RemoteImage(
        url = video.thumbnailUrl,
        contentDescription = video.title,
        contentScale = ContentScale.Crop,
        maxDimensionPx = if (compact) 512 else 960,
        modifier = Modifier.fillMaxSize(),
      )

      if (video.isMembersOnly) {
        YouTubeMembersOnlyBadge(
          modifier = Modifier.align(Alignment.TopStart).padding(if (compact) 6.dp else 8.dp),
        )
      }

      if (video.badgeLabel().isNotBlank()) {
        YouTubeDurationBadge(
          durationText = video.badgeLabel(),
          isLive = video.isLive,
          isUpcoming = video.isUpcoming,
          modifier = Modifier.align(Alignment.BottomEnd).padding(if (compact) 6.dp else 8.dp),
        )
      }

      YouTubeThumbnailProgressBar(
        watchProgress = watchProgress,
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
      )
    }

    val wallpaperActive = app.video.player.ui.theme.LocalAppWallpaperActive.current
    val metaModifier = if (wallpaperActive) {
      val style = rememberSurfaceInterfaceStyle()
      val isDark = rememberSurfaceIsDark()
      val borderScale = rememberSurfaceBorderScale()
      val metaBg = style.styledSolidBackground(
        isDark = isDark,
        fallbackColor = Color.Black.copy(alpha = 0.56f),
        wallpaperActive = true,
      )
      val metaShape = if (compact) RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp) else androidx.compose.ui.graphics.RectangleShape
      val metaBorder = when {
        compact && style == SurfaceInterfaceStyle.MinimalOutline ->
          BorderStroke(0.8.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.22f))
        style == SurfaceInterfaceStyle.MinimalOutline && borderScale > 0f ->
          null
        else -> null
      }
      Modifier
        .fillMaxWidth()
        .clip(metaShape)
        .background(metaBg)
        .then(if (metaBorder != null) Modifier.border(metaBorder, metaShape) else Modifier)
        .padding(
          start = if (compact) 6.dp else 12.dp,
          end = if (compact) 2.dp else 4.dp,
          top = if (compact) 7.dp else 10.dp,
          bottom = if (compact) 7.dp else 10.dp,
        )
    } else {
      Modifier
        .fillMaxWidth()
        .padding(
          start = if (compact) 2.dp else 12.dp,
          end = if (compact) 0.dp else 4.dp,
          top = if (compact) 8.dp else 10.dp,
          bottom = if (compact) 4.dp else 2.dp,
        )
    }
    Row(
      modifier = metaModifier,
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp),
    ) {
      YouTubeChannelAvatar(
        name = video.channelName,
        channelId = video.channelId,
        avatarUrl = channelAvatarUrl ?: video.channelAvatarUrl,
        size = if (compact) 26.dp else 36.dp,
      )
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = video.title,
          style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val timeOrStatus = if (video.isUpcoming && video.upcomingText.isNotBlank()) video.upcomingText else video.uploadedText
        val meta =
          listOf(video.channelName, video.viewCountText, timeOrStatus)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" • ")
        if (meta.isNotBlank()) {
          Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (compact) 1 else 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Box(
        modifier =
          Modifier
            .size(if (compact) 28.dp else 36.dp)
            .clip(CircleShape)
            .clickable(onClick = onMoreClick),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.MoreVert,
          contentDescription = "Watch details & quality",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(if (compact) 16.dp else 20.dp),
        )
      }
    }
  }
}

@Composable
internal fun YouTubeCardActionPill(
  icon: AppIcon,
  label: String? = null,
  contentDescription: String,
  accentTint: Color = MaterialTheme.colorScheme.primary,
  active: Boolean = false,
  compact: Boolean = true,
  tooltipDescription: String? = null,
  onClick: () -> Unit,
) {
  val pillHeight = if (compact) 28.dp else 30.dp
  AppActionTooltipBox(
    title = label?.takeIf { it.isNotBlank() } ?: contentDescription,
    description = tooltipDescription ?: if (!label.isNullOrBlank()) contentDescription else null,
  ) {
    Surface(
      onClick = onClick,
      shape = CircleShape,
      color =
        if (active) {
          accentTint.copy(alpha = 0.22f)
        } else {
          val style = rememberSurfaceInterfaceStyle()
          val isDark = rememberSurfaceIsDark()
          style.styledSolidBackground(isDark, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        },
      border =
        if (active) {
          BorderStroke(0.75.dp, accentTint.copy(alpha = 0.55f))
        } else {
          val style = rememberSurfaceInterfaceStyle()
          val isDark = rememberSurfaceIsDark()
          val borderScale = rememberSurfaceBorderScale()
          when (style) {
            SurfaceInterfaceStyle.LiquidGlass ->
              if (borderScale > 0f) BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f * borderScale)) else null
            else -> style.styledBorderStroke(isDark, borderScale)
          }
        },
      modifier = Modifier.heightIn(min = pillHeight),
    ) {
      Row(
        modifier =
          Modifier.padding(
            horizontal = if (label != null) 9.dp else if (compact) 10.dp else 9.dp,
            vertical = 4.dp,
          ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Icon(
          imageVector = icon,
          contentDescription = contentDescription,
          tint = if (active) accentTint else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(if (compact) 14.dp else 15.dp),
        )
        if (!label.isNullOrBlank()) {
          Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = if (active) accentTint else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
internal fun YouTubePlaylistGridCard(
  playlist: YouTubePlaylist,
  onClick: () -> Unit,
  onPlayClick: (() -> Unit)? = null,
  onDeleteClick: (() -> Unit)? = null,
  compact: Boolean = true,
) {
  val shape = if (compact) RoundedCornerShape(18.dp) else RoundedCornerShape(22.dp)
  val cardAccent =
    if (playlist.isFromAccount) {
      MaterialTheme.colorScheme.primary
    } else {
      MaterialTheme.colorScheme.secondary
    }
  Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    // Subtle stacked deck silhouette to distinguish playlists from single videos
    Box(
      modifier =
        Modifier
          .fillMaxWidth(if (compact) 0.86f else 0.90f)
          .height(if (compact) 5.dp else 6.dp)
          .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
          .background(cardAccent.copy(alpha = 0.28f)),
    )
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .youtubeCardSurface(
            shape = shape,
            alpha = if (compact) 0.58f else 0.62f,
            accentBorder = cardAccent,
          ).clickable(onClick = onClick),
    ) {
      Box(
        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
      ) {
        val cover = playlist.thumbnailUrl.ifBlank { playlist.videos.firstOrNull()?.thumbnailUrl.orEmpty() }
        if (cover.isNotBlank()) {
          RemoteImage(
            url = cover,
            contentDescription = playlist.title,
            contentScale = ContentScale.Crop,
            maxDimensionPx = if (compact) 512 else 720,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(
                  Brush.linearGradient(
                    listOf(
                      cardAccent.copy(alpha = 0.28f),
                      MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                  ),
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.PlaylistPlay,
              contentDescription = null,
              tint = cardAccent,
              modifier = Modifier.size(if (compact) 36.dp else 44.dp),
            )
          }
        }
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                ),
              ),
        )
        Box(
          modifier =
            Modifier
              .align(Alignment.TopStart)
              .padding(8.dp)
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.62f))
              .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
          Text(
            text = if (playlist.isFromAccount) "YOUTUBE" else "CUSTOM",
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
          )
        }
        if (compact && onPlayClick != null && playlist.videos.isNotEmpty()) {
          Surface(
            onClick = onPlayClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.92f),
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).size(30.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Icon(
                imageVector = Icons.RoundedFilled.PlayArrow,
                contentDescription = "Play playlist",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomEnd)
              .padding(8.dp)
              .clip(RoundedCornerShape(8.dp))
              .background(Color.Black.copy(alpha = 0.72f))
              .padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.PlaylistPlay,
              contentDescription = null,
              tint = Color.White,
              modifier = Modifier.size(14.dp),
            )
            Text(
              text = playlist.videoCountText.ifBlank { "${playlist.videos.size} videos" },
              color = Color.White,
              fontSize = 11.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }
      }

      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 10.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 8.dp),
      ) {
        Text(
          text = playlist.title,
          style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
          fontWeight = if (compact) FontWeight.SemiBold else FontWeight.Bold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        val countText =
          playlist.videoCountText.ifBlank {
            if (playlist.videos.size == 1) "1 video" else "${playlist.videos.size} videos"
          }
        val sourceText =
          if (playlist.channelName.isNotBlank()) playlist.channelName else if (playlist.isFromAccount) "YouTube" else "Custom"
        Text(
          text = "$sourceText • $countText",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (!compact) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (onPlayClick != null && playlist.videos.isNotEmpty()) {
                YouTubeCardActionPill(
                  icon = Icons.RoundedFilled.PlayArrow,
                  label = "Play All",
                  contentDescription = "Play All",
                  accentTint = MaterialTheme.colorScheme.primary,
                  active = true,
                  compact = false,
                  onClick = onPlayClick,
                )
              }
              YouTubeCardActionPill(
                icon = Icons.RoundedFilled.PlaylistPlay,
                label = "Open Playlist",
                contentDescription = "Open Playlist",
                accentTint = MaterialTheme.colorScheme.secondary,
                active = false,
                compact = false,
                onClick = onClick,
              )
            }
            if (onDeleteClick != null) {
              YouTubeCardActionPill(
                icon = Icons.RoundedFilled.Delete,
                label = "Delete",
                contentDescription = "Delete playlist",
                accentTint = MaterialTheme.colorScheme.error,
                active = false,
                compact = false,
                onClick = onDeleteClick,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun YouTubeVideoListRow(
  video: YouTubeVideoItem,
  isSaved: Boolean,
  channelAvatarUrl: String? = null,
  watchProgress: YouTubeWatchProgress? = null,
  onClick: () -> Unit,
  onMoreClick: () -> Unit,
  onToggleSave: () -> Unit,
  onDownloadClick: (() -> Unit)? = null,
) {
  val shape = RoundedCornerShape(16.dp)
  val isNarrowPhone = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .youtubeCardSurface(shape = shape, alpha = 0.52f)
        .clickable(onClick = onClick)
        .padding(8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(if (isNarrowPhone) 8.dp else 10.dp),
  ) {
    Box(
      modifier =
        Modifier
          .width(if (isNarrowPhone) 124.dp else 146.dp)
          .aspectRatio(16f / 9f)
          .clip(RoundedCornerShape(12.dp)),
    ) {
      RemoteImage(
        url = video.thumbnailUrl,
        contentDescription = video.title,
        contentScale = ContentScale.Crop,
        maxDimensionPx = 512,
        modifier = Modifier.fillMaxSize(),
      )
      if (video.isMembersOnly) {
        YouTubeMembersOnlyBadge(
          modifier = Modifier.align(Alignment.TopStart).padding(5.dp),
        )
      }
      if (video.badgeLabel().isNotBlank()) {
        YouTubeDurationBadge(
          durationText = video.badgeLabel(),
          isLive = video.isLive,
          isUpcoming = video.isUpcoming,
          modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
        )
      }
      YouTubeThumbnailProgressBar(
        watchProgress = watchProgress,
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = video.title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        YouTubeChannelAvatar(
          name = video.channelName,
          channelId = video.channelId,
          avatarUrl = channelAvatarUrl ?: video.channelAvatarUrl,
          size = 20.dp,
        )
        Text(
          text = video.channelName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      val timeOrStatus = if (video.isUpcoming && video.upcomingText.isNotBlank()) video.upcomingText else video.uploadedText
      val meta =
        listOf(video.viewCountText, timeOrStatus)
          .filter { it.isNotBlank() }
          .distinct()
          .joinToString(" • ")
      if (meta.isNotBlank()) {
        Text(
          text = meta,
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      if (onDownloadClick != null) {
        AppTooltipIconButton(
          tooltipTitle = "Download",
          tooltipDescription = "Choose resolution or audio format to save offline",
          onClick = onDownloadClick,
          modifier = Modifier.size(32.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Download,
            contentDescription = "Download",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(17.dp),
          )
        }
      }
      AppTooltipIconButton(
        tooltipTitle = if (isSaved) "Remove from Saved" else "Save video",
        tooltipDescription = "Bookmark video in your Saved list",
        onClick = onToggleSave,
        modifier = Modifier.size(32.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Bookmark,
          contentDescription = "Save",
          tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(17.dp),
        )
      }
      AppTooltipIconButton(
        tooltipTitle = "Watch details & quality",
        tooltipDescription = "Open description, chapters, comments, or stream quality",
        onClick = onMoreClick,
        modifier = Modifier.size(32.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.MoreVert,
          contentDescription = "Watch details & quality",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
internal fun YouTubeThumbnailProgressBar(
  watchProgress: YouTubeWatchProgress?,
  modifier: Modifier = Modifier,
) {
  val fraction =
    when {
      watchProgress == null -> 0f
      watchProgress.isWatched -> 1f
      watchProgress.durationSeconds > 0 && watchProgress.positionSeconds > 3 ->
        (watchProgress.positionSeconds.toFloat() / watchProgress.durationSeconds.toFloat()).coerceIn(0.04f, 1f)
      watchProgress.positionSeconds > 5 -> 0.12f
      else -> 0f
    }
  if (fraction <= 0f) return
  Box(
    modifier =
      modifier
        .height(3.dp)
        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)),
  ) {
    Box(
      modifier =
        Modifier
          .fillMaxWidth(fraction)
          .height(3.dp)
          .background(MaterialTheme.colorScheme.primary),
    )
  }
}

private fun formatWatchTimestamp(seconds: Int): String {
  val safe = seconds.coerceAtLeast(0)
  val hrs = safe / 3600
  val mins = (safe % 3600) / 60
  val secs = safe % 60
  return if (hrs > 0) {
    String.format(java.util.Locale.US, "%d:%02d:%02d", hrs, mins, secs)
  } else {
    String.format(java.util.Locale.US, "%d:%02d", mins, secs)
  }
}

private fun YouTubeVideoItem.badgeLabel(): String =
  when {
    isUpcoming -> "UPCOMING"
    isLive -> "LIVE"
    else -> durationText
  }

@Composable
internal fun YouTubeMembersOnlyBadge(
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0xFF0F9D58).copy(alpha = 0.92f))
        .border(0.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(8.dp))
        .padding(horizontal = 7.dp, vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Icon(
      imageVector = Icons.RoundedFilled.Star,
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(11.dp),
    )
    Text(
      text = "Members only",
      color = Color.White,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.Bold,
    )
  }
}

@Composable
internal fun YouTubeDurationBadge(
  durationText: String,
  isLive: Boolean,
  modifier: Modifier = Modifier,
  isUpcoming: Boolean = false,
) {
  val backgroundColor =
    when {
      isLive -> MaterialTheme.colorScheme.error
      isUpcoming -> Color(0xFF6D28D9)
      else -> Color.Black.copy(alpha = 0.72f)
    }
  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(8.dp))
        .background(backgroundColor)
        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
        .padding(horizontal = 7.dp, vertical = 3.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (isLive) {
      Box(
        modifier = Modifier.size(6.dp).clip(CircleShape).background(Color.White),
      )
    } else if (isUpcoming) {
      Icon(
        imageVector = Icons.RoundedFilled.AccessTime,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(11.dp),
      )
    }
    Text(
      text = durationText,
      color = Color.White,
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
internal fun YouTubeGlassPillButton(
  text: String,
  icon: AppIcon? = null,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  highlighted: Boolean = false,
  accentColor: Color? = null,
) {
  val style = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  val bg =
    when {
      highlighted && accentColor != null -> accentColor
      highlighted -> MaterialTheme.colorScheme.primaryContainer
      else -> style.styledSolidBackground(isDark, MaterialTheme.colorScheme.surfaceContainerHigh)
    }
  val fg =
    when {
      highlighted && accentColor != null -> MaterialTheme.colorScheme.onPrimary
      highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
      !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
      else -> MaterialTheme.colorScheme.onSurface
    }
  val retroPal = style.retroPaletteOrNull()
  val sigPal = style.signaturePaletteOrNull()
  val pillShape = when {
    retroPal != null -> RoundedCornerShape(0.dp)
    sigPal != null -> RoundedCornerShape(sigPal.controlCornerRadius)
    else -> Capsule()
  }
  val border = when {
    retroPal != null -> BorderStroke(2.dp, retroPal.border)
    highlighted -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
    style == SurfaceInterfaceStyle.LiquidGlass ->
      if (borderScale > 0f) BorderStroke(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f * borderScale)) else null
    else -> style.styledBorderStroke(isDark, borderScale)
  }
  Row(
    modifier =
      modifier
        .height(38.dp)
        .clip(pillShape)
        .background(bg)
        .then(if (border != null) Modifier.border(border, pillShape) else Modifier)
        .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(6.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = fg,
      maxLines = 1,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun YouTubeWatchSheet(
  selected: YouTubeVideoItem,
  channelAvatarUrl: String? = null,
  description: String = "",
  chapters: List<app.video.player.data.youtube.YouTubeChapter> = emptyList(),
  isLoadingDescription: Boolean = false,
  watchProgress: YouTubeWatchProgress? = null,
  comments: List<YouTubeComment> = emptyList(),
  commentsContinuationToken: String? = null,
  isLoadingComments: Boolean = false,
  commentsError: String? = null,
  isSaved: Boolean,
  isSubscribed: Boolean,
  isResolvingStream: Boolean,
  resolveError: String?,
  requiresBotVerification: Boolean,
  resolvedStream: YouTubeStreamResult?,
  config: YouTubeTabConfig,
  resolveAutoQualityOption: (List<YouTubeQualityOption>) -> YouTubeQualityOption?,
  onDismiss: () -> Unit,
  onRetry: () -> Unit,
  onVerifyClick: () -> Unit,
  onPlayQuality: (YouTubeVideoItem, YouTubeQualityOption) -> Unit,
  onPlayChapter: ((YouTubeVideoItem, YouTubeQualityOption, Long) -> Unit)? = null,
  onDownloadQuality: (YouTubeVideoItem, YouTubeQualityOption) -> Unit,
  onLoadComments: () -> Unit,
  onToggleSave: () -> Unit,
  onToggleSubscribe: () -> Unit,
  onAddToPlaylist: (() -> Unit)? = null,
  onStartEndlessRadio: (() -> Unit)? = null,
  onPlayNext: (() -> Unit)? = null,
  onAddToQueue: (() -> Unit)? = null,
  onOpenRelated: (YouTubeVideoItem) -> Unit,
) {
  var showDownloadPicker by remember(selected.videoId) { mutableStateOf(false) }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val context = LocalContext.current

  val isCompactPhone = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 600
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
  ) {
    val activeStreamForList = resolvedStream
    LazyColumn(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = if (isCompactPhone) 14.dp else 18.dp),
      contentPadding = PaddingValues(top = 6.dp, bottom = 22.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "watch_hero", contentType = "watch_hero") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          // Video Header Preview (YouTube watch card look)
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp))
                .border(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f), RoundedCornerShape(16.dp)),
          ) {
            Crossfade(
              targetState = selected.thumbnailUrl,
              animationSpec = tween(if (reduceMotion) 0 else 240),
              label = "watchSheetHeroThumbnail",
            ) { thumbUrl ->
              RemoteImage(
                url = thumbUrl,
                contentDescription = selected.title,
                contentScale = ContentScale.Crop,
                maxDimensionPx = 720,
                modifier = Modifier.fillMaxSize(),
              )
            }
            if (selected.isMembersOnly) {
              YouTubeMembersOnlyBadge(
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
              )
            }
            if (watchProgress?.isWatched == true) {
              YouTubeDurationBadge(
                durationText = "Watched",
                isLive = false,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
              )
            }
            if (selected.badgeLabel().isNotBlank()) {
              YouTubeDurationBadge(
                durationText = selected.badgeLabel(),
                isLive = selected.isLive,
                isUpcoming = selected.isUpcoming,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
              )
            }
            YouTubeThumbnailProgressBar(
              watchProgress = watchProgress,
              modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            )
          }

          Text(
            text = selected.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          val selectedTimeOrStatus =
            if (selected.isUpcoming && selected.upcomingText.isNotBlank()) selected.upcomingText else selected.uploadedText
          val statsText =
            listOf(selected.viewCountText, selectedTimeOrStatus).filter { it.isNotBlank() }.distinct().joinToString(" • ")
          if (statsText.isNotBlank()) {
            Text(
              text = statsText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      item(key = "watch_channel_row", contentType = "watch_channel_row") {
        // Channel & High-Contrast Subscribe Pill Row (YouTube watch.jpg)
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          YouTubeChannelAvatar(
            name = selected.channelName,
            channelId = selected.channelId,
            avatarUrl = channelAvatarUrl ?: selected.channelAvatarUrl,
            size = 38.dp,
          )
          Text(
            text = selected.channelName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          if (selected.channelId.isNotBlank()) {
            YouTubeGlassPillButton(
              text = if (isSubscribed) "Subscribed" else "Subscribe",
              icon = if (isSubscribed) Icons.RoundedFilled.Check else null,
              highlighted = !isSubscribed,
              onClick = onToggleSubscribe,
            )
          }
        }
      }

      item(key = "watch_action_pills", contentType = "watch_action_pills") {
        val downloadableQualities =
          remember(resolvedStream) {
            resolvedStream
              ?.qualities
              .orEmpty()
              .filterNot { it.isHls }
              .map { opt ->
                val totalBytes =
                  listOf(opt.videoContentLength, opt.audioContentLength)
                    .filter { it > 0L }
                    .sum()
                val sizeSuffix =
                  if (totalBytes > 0L) {
                    val mb = totalBytes / (1024.0 * 1024.0)
                    if (mb >= 1.0) " (${mb.toInt()} MB)" else " (<1 MB)"
                  } else {
                    ""
                  }
                "${opt.label}$sizeSuffix" to opt
              }
          }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            YouTubeGlassPillButton(
              text = if (isSaved) "Saved" else "Save",
              icon = Icons.RoundedFilled.Bookmark,
              highlighted = isSaved,
              onClick = onToggleSave,
            )
            if (onStartEndlessRadio != null) {
              YouTubeGlassPillButton(
                text = "Radio Mix",
                icon = Icons.RoundedFilled.QueueMusic,
                highlighted = false,
                onClick = onStartEndlessRadio,
              )
            }
            if (onPlayNext != null) {
              YouTubeGlassPillButton(
                text = "Play Next",
                icon = Icons.RoundedFilled.SkipNext,
                highlighted = false,
                onClick = onPlayNext,
              )
            }
            if (onAddToQueue != null) {
              YouTubeGlassPillButton(
                text = "Queue",
                icon = Icons.RoundedFilled.AddToQueue,
                highlighted = false,
                onClick = onAddToQueue,
              )
            }
            if (onAddToPlaylist != null) {
              YouTubeGlassPillButton(
                text = "Playlist",
                icon = Icons.RoundedFilled.PlaylistAdd,
                highlighted = false,
                onClick = onAddToPlaylist,
              )
            }
            AnimatedVisibility(
              visible = downloadableQualities.isNotEmpty(),
              enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(180)) + expandHorizontally(),
              exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(140)) + shrinkHorizontally(),
            ) {
              YouTubeGlassPillButton(
                text = "Download",
                icon = Icons.RoundedFilled.Download,
                highlighted = showDownloadPicker,
                onClick = { showDownloadPicker = !showDownloadPicker },
              )
            }
            YouTubeGlassPillButton(
              text = "Share",
              icon = Icons.RoundedFilled.Share,
              highlighted = false,
              onClick = {
                sharePlaybackItem(
                  context = context,
                  item = null,
                  fallbackUri = "https://www.youtube.com/watch?v=${selected.videoId}",
                  fallbackTitle = selected.title,
                )
              },
            )
          }

          AnimatedVisibility(
            visible = showDownloadPicker && downloadableQualities.isNotEmpty() && resolvedStream != null,
            enter = if (reduceMotion) EnterTransition.None else expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = if (reduceMotion) ExitTransition.None else shrinkVertically(tween(180)) + fadeOut(tween(140)),
          ) {
            val activeResolved = resolvedStream
            if (activeResolved != null) {
              Column(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f))
                    .border(0.75.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  text = "Save offline to Downloads",
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  downloadableQualities.forEach { (presetLabel, option) ->
                    YouTubeGlassPillButton(
                      text = presetLabel,
                      icon = Icons.RoundedFilled.Download,
                      onClick = {
                        onDownloadQuality(activeResolved.video, option)
                        showDownloadPicker = false
                      },
                    )
                  }
                }
              }
            }
          }
        }
      }

      val cleanDesc = description.trim()
      if (config.showDescription && (cleanDesc.isNotEmpty() || isLoadingDescription)) {
        item(key = "watch_description", contentType = "watch_description") {
          YouTubeDescriptionCard(
            videoId = selected.videoId,
            description = cleanDesc,
            isLoading = isLoadingDescription,
          )
        }
      }

      item(key = "watch_stream_stage", contentType = "watch_stream_stage") {
        AnimatedContent(
          targetState = Triple(isResolvingStream, resolveError, resolvedStream),
          contentKey = { (loading, err, res) ->
            when {
              loading -> "loading:${selected.videoId}"
              err != null -> "error:${selected.videoId}:$err"
              res != null -> "ready:${res.video.videoId}"
              else -> "idle"
            }
          },
          transitionSpec = {
            if (reduceMotion) {
              EnterTransition.None togetherWith ExitTransition.None
            } else {
              (fadeIn(tween(220)) + expandVertically(tween(220)))
                .togetherWith(fadeOut(tween(140)) + shrinkVertically(tween(140)))
                .using(SizeTransform(clip = false))
            }
          },
          label = "watchSheetStreamStage",
        ) { (stageLoading, stageError, stageResolved) ->
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
              stageLoading -> {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                  Text(stringResource(R.string.youtube_resolving_stream))
                }
              }
              stageError != null -> {
                Text(
                  text = stageError,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.error,
                )
                val sheetRetro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
                val sheetBtnShape = if (sheetRetro != null) RoundedCornerShape(0.dp) else Capsule()
                if (requiresBotVerification) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Button(
                      onClick = onVerifyClick,
                      shape = sheetBtnShape,
                      colors =
                        ButtonDefaults.buttonColors(
                          containerColor = MaterialTheme.colorScheme.primary,
                          contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                      modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                      Icon(imageVector = Icons.RoundedFilled.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(Modifier.width(6.dp))
                      Text("Verify / Sign in", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                      onClick = onRetry,
                      shape = sheetBtnShape,
                      modifier = Modifier.height(44.dp),
                    ) {
                      Text(stringResource(R.string.youtube_retry))
                    }
                  }
                } else {
                  Button(
                    onClick = onRetry,
                    shape = sheetBtnShape,
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Text(stringResource(R.string.youtube_retry))
                  }
                }
              }
              stageResolved != null -> {
                val activeStream = resolvedStream?.takeIf { it.video.videoId == stageResolved.video.videoId } ?: stageResolved
                val autoOption =
                  remember(activeStream, config.preferredQualityHeight) {
                    resolveAutoQualityOption(activeStream.qualities)
                  }
                if (autoOption != null) {
                  val playRetro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
                  Button(
                    onClick = { onPlayQuality(activeStream.video, autoOption) },
                    shape = if (playRetro != null) RoundedCornerShape(0.dp) else Capsule(),
                    border = playRetro?.let { BorderStroke(2.dp, it.border) },
                    colors =
                      ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                      ),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                  ) {
                    Icon(imageVector = Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    val primaryPlayText =
                      if (watchProgress != null && !watchProgress.isWatched && watchProgress.positionSeconds > 5) {
                        "Resume ${formatWatchTimestamp(watchProgress.positionSeconds)} (${autoOption.label})"
                      } else if (config.qualityLabel().equals(autoOption.label, ignoreCase = true)) {
                        "Play ${autoOption.label}"
                      } else {
                        "Play ${config.qualityLabel()} (${autoOption.label})"
                      }
                    Text(
                      text = primaryPlayText,
                      fontWeight = FontWeight.Bold,
                    )
                  }
                }

                Text(
                  text = stringResource(R.string.youtube_choose_quality),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  activeStream.qualities.forEach { option ->
                    YouTubeGlassPillButton(
                      text = option.label,
                      highlighted = option == autoOption,
                      accentColor = MaterialTheme.colorScheme.primary,
                      onClick = { onPlayQuality(activeStream.video, option) },
                    )
                  }
                }
              }
            }
          }
        }
      }

      if (!isResolvingStream && resolveError == null && activeStreamForList != null && activeStreamForList.relatedVideos.isNotEmpty()) {
        item(key = "watch_up_next_header", contentType = "watch_up_next_header") {
          Text(
            text = "Up next",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp),
          )
        }
        items(
          items = activeStreamForList.relatedVideos.take(10),
          key = { "rel_${it.videoId}" },
          contentType = { "watch_related_video" },
        ) { nextVideo ->
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                .border(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                .clickable { onOpenRelated(nextVideo) }
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier = Modifier.width(124.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)),
            ) {
              RemoteImage(
                url = nextVideo.thumbnailUrl,
                contentDescription = nextVideo.title,
                contentScale = ContentScale.Crop,
                maxDimensionPx = 320,
                modifier = Modifier.fillMaxSize(),
              )
              if (nextVideo.badgeLabel().isNotBlank()) {
                YouTubeDurationBadge(
                  durationText = nextVideo.badgeLabel(),
                  isLive = nextVideo.isLive,
                  isUpcoming = nextVideo.isUpcoming,
                  modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
                )
              }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(
                text = nextVideo.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = listOf(nextVideo.channelName, nextVideo.viewCountText).filter { it.isNotBlank() }.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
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
private fun YouTubeChaptersCard(
  chapters: List<app.video.player.data.youtube.YouTubeChapter>,
  fallbackThumbnailUrl: String,
  canJumpDirectly: Boolean,
  onChapterClick: (app.video.player.data.youtube.YouTubeChapter) -> Unit,
) {
  val shape = RoundedCornerShape(14.dp)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .youtubeCardSurface(shape = shape, alpha = 0.56f)
        .padding(vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Chapters (${chapters.size})",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (canJumpDirectly) {
        Text(
          text = "Tap to play",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Medium,
        )
      }
    }
    LazyRow(
      contentPadding = PaddingValues(horizontal = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(chapters, key = { "${it.startMs}_${it.title}" }) { chapter ->
        Column(
          modifier =
            Modifier
              .width(148.dp)
              .clip(RoundedCornerShape(10.dp))
              .then(
                if (canJumpDirectly) {
                  Modifier.clickable { onChapterClick(chapter) }
                } else {
                  Modifier
                },
              ),
          verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
          ) {
            val thumb = chapter.thumbnailUrl.ifBlank { fallbackThumbnailUrl }
            if (thumb.isNotBlank()) {
              RemoteImage(
                url = thumb,
                contentDescription = chapter.title,
                contentScale = ContentScale.Crop,
                maxDimensionPx = 320,
                modifier = Modifier.fillMaxSize(),
              )
            }
            YouTubeDurationBadge(
              durationText = formatWatchTimestamp((chapter.startMs / 1000L).toInt().coerceAtLeast(0)),
              isLive = false,
              modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
            )
          }
          Text(
            text = chapter.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }
  }
}

@Composable
private fun YouTubeDescriptionCard(
  videoId: String,
  description: String,
  isLoading: Boolean,
) {
  var expanded by remember(videoId) { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .youtubeCardSurface(shape = shape, alpha = 0.56f)
        .animateContentSize()
        .then(if (description.isNotEmpty()) Modifier.clickable { expanded = !expanded } else Modifier)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Description",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      if (description.isNotEmpty()) {
        Text(
          text = if (expanded) "Show less" else "Show more",
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.SemiBold,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    if (description.isEmpty() && isLoading) {
      Text(
        text = "Loading description...",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    } else if (expanded) {
      SelectionContainer {
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else if (description.isNotEmpty()) {
      Text(
        text = description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun YouTubeCommentsCard(
  videoId: String,
  comments: List<YouTubeComment>,
  hasMore: Boolean,
  isLoading: Boolean,
  error: String?,
  onLoadComments: () -> Unit,
) {
  var expanded by remember(videoId) { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .youtubeCardSurface(shape = shape, alpha = 0.56f)
        .animateContentSize()
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .clickable {
            val nextExpanded = !expanded
            expanded = nextExpanded
            if (nextExpanded && comments.isEmpty() && !isLoading) {
              onLoadComments()
            }
          },
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (comments.isNotEmpty()) "Comments (${comments.size})" else "Comments",
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = if (expanded) "Hide" else "Show",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    if (expanded) {
      if (comments.isEmpty() && isLoading) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Text(
            text = "Loading comments...",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else if (error != null && comments.isEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(onClick = onLoadComments) {
            Text("Retry")
          }
        }
      } else if (comments.isEmpty()) {
        Text(
          text = "No comments loaded for this video.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          comments.forEach { comment ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              YouTubeChannelAvatar(
                name = comment.author,
                channelId = comment.author,
                avatarUrl = comment.avatarUrl.takeIf { it.isNotBlank() },
                size = 28.dp,
              )
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                val headerMeta =
                  listOf(comment.author, comment.publishedText)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                Text(
                  text = headerMeta,
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = comment.text,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                val footerMeta =
                  listOfNotNull(
                    comment.likeCount.takeIf { it.isNotBlank() }?.let { "$it likes" },
                    comment.replyCount.takeIf { it.isNotBlank() },
                  ).joinToString(" • ")
                if (footerMeta.isNotBlank()) {
                  Text(
                    text = footerMeta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
          if (isLoading) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
              horizontalArrangement = Arrangement.Center,
            ) {
              CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
          } else if (hasMore) {
            OutlinedButton(
              onClick = onLoadComments,
              shape = Capsule(),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Load more comments")
            }
          }
        }
      }
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YouTubeVerifyWebViewDialog(
  url: String,
  onDoneAndRetry: () -> Unit,
  onDismiss: () -> Unit,
) {
  val webViewRef = remember { arrayOfNulls<WebView>(1) }

  DisposableEffect(Unit) {
    onDispose {
      webViewRef[0]?.let { wv ->
        runCatching {
          wv.stopLoading()
          wv.destroy()
        }
        webViewRef[0] = null
      }
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier.fillMaxSize().padding(12.dp),
      shape = RoundedCornerShape(22.dp),
      color = MaterialTheme.colorScheme.surface,
      tonalElevation = 6.dp,
    ) {
      Column(modifier = Modifier.fillMaxSize()) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceContainerHigh)
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppTooltipIconButton(
            tooltipTitle = stringResource(R.string.generic_cancel),
            tooltipDescription = "Close verification window",
            onClick = onDismiss,
          ) {
            Icon(imageVector = Icons.RoundedFilled.Close, contentDescription = stringResource(R.string.generic_cancel))
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "YouTube Verification",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
            )
            Text(
              text = "Sign in or pass check, then tap Done & Retry",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Button(
            onClick = {
              runCatching { CookieManager.getInstance().flush() }
              val wv = webViewRef[0]
              if (wv != null) {
                wv.evaluateJavascript(
                  "(function(){try{if(window.ytcfg&&ytcfg.get){return JSON.stringify({authUser:ytcfg.get('SESSION_INDEX'),delegatedSessionId:ytcfg.get('DELEGATED_SESSION_ID'),datasyncId:ytcfg.get('DATASYNC_ID'),visitorData:ytcfg.get('VISITOR_DATA')});}}catch(e){}return '{}';})()",
                ) { rawJson ->
                  runCatching {
                    val unquoted =
                      if (rawJson != null && rawJson.startsWith("\"") && rawJson.endsWith("\"")) {
                        org.json.JSONTokener(rawJson).nextValue() as? String ?: rawJson
                      } else {
                        rawJson.orEmpty()
                      }
                    val obj = org.json.JSONObject(unquoted)
                    app.video.player.data.youtube.YouTubeAuthHelper.updateSessionMetadata(
                      authUser = obj.opt("authUser")?.toString()?.takeUnless { it == "null" },
                      delegatedSessionId = obj.optString("delegatedSessionId").takeIf { it.isNotBlank() && it != "null" },
                      datasyncId = obj.optString("datasyncId").takeIf { it.isNotBlank() && it != "null" },
                      visitorData = obj.optString("visitorData").takeIf { it.isNotBlank() && it != "null" },
                    )
                  }
                  onDoneAndRetry()
                }
              } else {
                onDoneAndRetry()
              }
            },
            shape = Capsule(),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Icon(imageVector = Icons.RoundedFilled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Done & Retry", fontWeight = FontWeight.SemiBold)
          }
        }

        AndroidView(
          modifier = Modifier.fillMaxSize(),
          factory = { context ->
            WebView(context).apply {
              val cm = runCatching { CookieManager.getInstance() }.getOrNull()
              cm?.setAcceptCookie(true)
              cm?.setAcceptThirdPartyCookies(this, true)
              settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
              }
              webChromeClient = WebChromeClient()
              webViewClient = WebViewClient()
              loadUrl(url)
              webViewRef[0] = this
            }
          },
        )
      }
    }
  }
}

@Composable
internal fun YouTubeDownloadingRow(
  download: AppDownload,
  onPlay: () -> Unit,
  onDelete: () -> Unit,
  onPause: (() -> Unit)? = null,
  onResume: (() -> Unit)? = null,
  onRetry: (() -> Unit)? = null,
  onCancel: (() -> Unit)? = null,
) {
  val shape = RoundedCornerShape(18.dp)
  val canPlay =
    download.isPlayable ||
      download.entity.stagingPath?.startsWith("content://") == true
  val qualityLabel =
    remember(download.entity.fileName, download.entity.isAudio) {
      val base = download.entity.fileName.substringBeforeLast('.')
      Regex("""(\d{3,4}p(?:60|50|30)?|4K|2K|8K)""", RegexOption.IGNORE_CASE).find(base)?.groupValues?.get(1)
        ?.uppercase(java.util.Locale.US)?.replace("P", "p")
        ?: Regex("""(\d{2,3}\s*kbps)""", RegexOption.IGNORE_CASE).find(base)?.groupValues?.get(1)?.replace(" ", "")
        ?: if (download.entity.isAudio) "Audio" else null
    }
  val sizeText =
    download.entity.totalBytes.takeIf { it > 0L }?.let { bytes ->
      val mb = bytes / (1024.0 * 1024.0)
      if (mb >= 1024.0) {
        String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
      } else {
        String.format(java.util.Locale.US, "%.1f MB", mb)
      }
    }
  val isPaused = download.status == AppDownloadStatus.PAUSED
  val isFailed = download.status == AppDownloadStatus.FAILED || download.status == AppDownloadStatus.CANCELLED
  val accentColor =
    when {
      isFailed -> MaterialTheme.colorScheme.error
      isPaused -> MaterialTheme.colorScheme.tertiary
      download.isActive -> MaterialTheme.colorScheme.secondary
      else -> MaterialTheme.colorScheme.primary
    }
  val statusLabel =
    when (download.status) {
      AppDownloadStatus.QUEUED -> "Queued"
      AppDownloadStatus.RUNNING -> "Downloading ${download.entity.progress.coerceIn(0, 100)}%"
      AppDownloadStatus.PAUSED -> "Paused ${download.entity.progress.coerceIn(0, 100)}%"
      AppDownloadStatus.SUCCESS -> if (canPlay) "Offline Ready" else "File Missing"
      AppDownloadStatus.FAILED -> download.entity.failureReason ?: "Download Failed"
      AppDownloadStatus.CANCELLED -> "Cancelled"
    }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f))
        .border(0.75.dp, accentColor.copy(alpha = 0.28f), shape)
        .then(if (canPlay) Modifier.clickable(onClick = onPlay) else Modifier)
        .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .width(126.dp)
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
      ) {
        val poster = download.entity.posterUrl
        if (!poster.isNullOrBlank()) {
          RemoteImage(
            url = poster,
            contentDescription = download.displayTitle,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 512,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = if (download.entity.isAudio) Icons.RoundedFilled.Headset else Icons.RoundedFilled.Download,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.align(Alignment.Center).size(28.dp),
          )
        }
        val badgeText =
          when {
            download.isActive && !qualityLabel.isNullOrBlank() -> "$qualityLabel • ${download.entity.progress.coerceIn(0, 100)}%"
            download.isActive -> "${download.entity.progress.coerceIn(0, 100)}%"
            !qualityLabel.isNullOrBlank() -> qualityLabel
            download.entity.isAudio -> "Audio"
            else -> "Video"
          }
        YouTubeDurationBadge(
          durationText = badgeText,
          isLive = false,
          modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          text = download.displayTitle,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = accentColor.copy(alpha = 0.16f),
          ) {
            Text(
              text = statusLabel,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = accentColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
          }
          if (!qualityLabel.isNullOrBlank()) {
            Surface(
              shape = CircleShape,
              color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
            ) {
              Text(
                text = qualityLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
              )
            }
          }
          if (!sizeText.isNullOrBlank()) {
            Text(
              text = sizeText,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        }
        Text(
          text = download.entity.fileName,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (download.isActive || isPaused) {
      LinearProgressIndicator(
        progress = { (download.entity.progress.coerceIn(0, 100) / 100f) },
        color = accentColor,
        trackColor = accentColor.copy(alpha = 0.18f),
        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (canPlay) {
          YouTubeCardActionPill(
            icon = Icons.RoundedFilled.PlayArrow,
            label = if (download.entity.isAudio) "Listen" else "Play",
            contentDescription = "Play offline file",
            accentTint = MaterialTheme.colorScheme.primary,
            active = true,
            compact = false,
            onClick = onPlay,
          )
        }
        if (download.isActive && onPause != null) {
          YouTubeCardActionPill(
            icon = Icons.RoundedFilled.Pause,
            label = "Pause",
            contentDescription = "Pause download",
            accentTint = MaterialTheme.colorScheme.secondary,
            active = true,
            compact = false,
            onClick = onPause,
          )
        }
        if (isPaused && onResume != null) {
          YouTubeCardActionPill(
            icon = Icons.RoundedFilled.PlayArrow,
            label = "Resume",
            contentDescription = "Resume download",
            accentTint = MaterialTheme.colorScheme.primary,
            active = true,
            compact = false,
            onClick = onResume,
          )
        }
        if (isFailed && onRetry != null) {
          YouTubeCardActionPill(
            icon = Icons.RoundedFilled.Refresh,
            label = "Retry",
            contentDescription = "Retry download",
            accentTint = MaterialTheme.colorScheme.secondary,
            active = true,
            compact = false,
            onClick = onRetry,
          )
        }
        if ((download.isActive || isPaused) && onCancel != null) {
          YouTubeCardActionPill(
            icon = Icons.RoundedFilled.Close,
            label = "Cancel",
            contentDescription = "Cancel download",
            accentTint = MaterialTheme.colorScheme.error,
            active = false,
            compact = false,
            onClick = onCancel,
          )
        }
      }
      YouTubeCardActionPill(
        icon = Icons.RoundedFilled.Delete,
        label = if (download.isActive || isPaused) null else "Delete",
        contentDescription = "Delete download",
        accentTint = MaterialTheme.colorScheme.error,
        active = false,
        compact = false,
        onClick = onDelete,
      )
    }
  }
}

@Composable
internal fun YouTubeDownloadQualityDialog(
  video: YouTubeVideoItem,
  qualities: List<YouTubeQualityOption>,
  isLoading: Boolean,
  errorMessage: String?,
  onSelectQuality: (YouTubeQualityOption) -> Unit,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Download,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(22.dp),
        )
        Text(
          text = "Download Quality",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
        )
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = video.title,
          style = MaterialTheme.typography.bodyMedium,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        when {
          isLoading -> {
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
              horizontalArrangement = Arrangement.Center,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
              Spacer(Modifier.width(10.dp))
              Text(
                text = "Loading resolution options…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          errorMessage != null -> {
            Column(
              modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
              )
              OutlinedButton(onClick = onRetry, shape = CircleShape) {
                Text("Retry")
              }
            }
          }
          qualities.isEmpty() -> {
            Text(
              text = "No downloadable resolutions found for this video.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          else -> {
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(max = 320.dp)
                  .verticalScroll(rememberScrollState()),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              qualities.forEach { option ->
                val totalBytes =
                  option.videoContentLength.coerceAtLeast(0L) +
                    if (option.audioUrl.isNullOrBlank()) 0L else option.audioContentLength.coerceAtLeast(0L)
                val sizeLabel =
                  totalBytes.takeIf { it > 0L }?.let { bytes ->
                    val mb = bytes / (1024.0 * 1024.0)
                    if (mb >= 1024.0) String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
                    else String.format(java.util.Locale.US, "%.1f MB", mb)
                  }
                val accent =
                  if (option.isAudioOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                Surface(
                  onClick = { onSelectQuality(option) },
                  shape = RoundedCornerShape(14.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                  border = BorderStroke(0.75.dp, accent.copy(alpha = 0.3f)),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Surface(
                      shape = CircleShape,
                      color = accent.copy(alpha = 0.16f),
                      modifier = Modifier.size(32.dp),
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = if (option.isAudioOnly) Icons.RoundedFilled.Headset else Icons.RoundedFilled.Download,
                          contentDescription = null,
                          tint = accent,
                          modifier = Modifier.size(16.dp),
                        )
                      }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        text = option.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                      )
                      val formatLabel =
                        when {
                          option.isHls -> "HLS"
                          option.mimeType?.contains("webm", ignoreCase = true) == true -> "WEBM"
                          option.isAudioOnly -> "M4A"
                          else -> "MP4"
                        }
                      val kindLabel =
                        when {
                          option.isHls -> "Segment download"
                          option.isAudioOnly -> "Audio"
                          option.audioUrl != null -> "Adaptive"
                          else -> "Muxed"
                        }
                      val details =
                        listOfNotNull(
                          "$formatLabel • $kindLabel",
                          sizeLabel,
                        ).joinToString(" • ")
                      Text(
                        text = details,
                        style = MaterialTheme.typography.labelSmall,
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
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.generic_cancel))
      }
    },
  )
}
