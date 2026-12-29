/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.networkstreaming

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.video.player.domain.download.AppDownload
import app.video.player.domain.download.AppDownloadManager
import app.video.player.domain.download.AppDownloadStatus
import app.video.player.preferences.DownloadPreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.components.AppAlertDialog
import app.video.player.presentation.components.AppDialogTextButton
import app.video.player.presentation.components.AppTextField as OutlinedTextField
import app.video.player.ui.browser.components.LocalBrowserTopBarContentPadding
import app.video.player.ui.components.AppToast
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroKeycapPress
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.utils.media.MediaUtils
import java.io.File
import java.util.Locale
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

private enum class StreamDownloadFilter(val label: String) {
  ALL("All"),
  ACTIVE("Active"),
  DONE("Done"),
  FAILED("Failed"),
}

@Composable
internal fun StreamDownloadsContent(
  onAutoRefreshLink: (AppDownload) -> Unit,
  onOpenPageToRefresh: (AppDownload) -> Unit,
  onManualReplaceLink: (AppDownload, String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val downloadManager = koinInject<AppDownloadManager>()
  val downloadPreferences = koinInject<DownloadPreferences>()
  val youTubeDownloadHelper = koinInject<app.video.player.data.youtube.YouTubeDownloadHelper>()
  val downloads by downloadManager.downloads.collectAsState()
  val activeSnapshots by downloadManager.activeSnapshots.collectAsState()
  val wifiOnly by downloadPreferences.downloadWifiOnly.collectAsState()
  val ytLiveProgress by youTubeDownloadHelper.liveProgress.collectAsState()
  val nonResumableIds by downloadManager.nonResumableIds.collectAsState()
  val topClearance = LocalBrowserTopBarContentPadding.current
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val retro = surfaceStyle.retroPaletteOrNull()
  val isMinimalOutline = surfaceStyle == SurfaceInterfaceStyle.MinimalOutline
  val cardPalette = rememberUnifiedMediaCardPalette()
  val wallpaperActive = LocalAppWallpaperActive.current
  val reduceMotion = AppMotion.shouldReduceMotion()
  val pillOrSquareShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  val cardShape: Shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)
  val effectiveCardBorder: BorderStroke? =
    when {
      retro != null -> BorderStroke(1.5.dp, retro.border)
      isMinimalOutline -> BorderStroke(1.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.24f))
      else -> cardPalette.border
    }

  var filter by remember { mutableStateOf(StreamDownloadFilter.ALL) }
  var replaceTarget by remember { mutableStateOf<AppDownload?>(null) }
  var replaceUrlDraft by remember { mutableStateOf("") }
  var renameTarget by remember { mutableStateOf<AppDownload?>(null) }
  var renameDraft by remember { mutableStateOf("") }

  val statusCounts =
    remember(downloads) {
      var runningOrQueued = false
      var queued = false
      var paused = false
      downloads.forEach { d ->
        when (d.status) {
          AppDownloadStatus.RUNNING -> runningOrQueued = true
          AppDownloadStatus.QUEUED -> {
            runningOrQueued = true
            queued = true
          }
          AppDownloadStatus.PAUSED -> paused = true
          else -> Unit
        }
      }
      Triple(runningOrQueued, queued, paused)
    }
  val hasRunningOrQueued = statusCounts.first
  val hasQueued = statusCounts.second
  val hasPaused = statusCounts.third

  val filtered =
    remember(downloads, filter) {
      when (filter) {
        StreamDownloadFilter.ALL -> downloads
        StreamDownloadFilter.ACTIVE ->
          downloads.filter {
            it.status == AppDownloadStatus.RUNNING || it.status == AppDownloadStatus.QUEUED || it.status == AppDownloadStatus.PAUSED
          }
        StreamDownloadFilter.DONE -> downloads.filter { it.status == AppDownloadStatus.SUCCESS }
        StreamDownloadFilter.FAILED ->
          downloads.filter { it.status == AppDownloadStatus.FAILED || it.status == AppDownloadStatus.CANCELLED }
      }
    }

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    contentPadding =
      PaddingValues(
        start = 14.dp,
        end = 14.dp,
        top = topClearance + 10.dp,
        bottom = 120.dp,
      ),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Status Filters + slim IDM live controls (only shown when active/paused tasks exist)
    item(key = "dl_filters", contentType = "download_filters") {
      val totalSpeedBytes = remember(activeSnapshots) { activeSnapshots.values.sumOf { it.speedBytesPerSec } }
      val waitingWifi = wifiOnly && hasQueued && !downloadManager.isWifiConnected()

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(StreamDownloadFilter.entries, key = { it.name }) { chip ->
            val selected = filter == chip
            val chipInteraction = remember { MutableInteractionSource() }
            val chipBg by animateColorAsState(
              targetValue =
                when {
                  retro != null && selected -> retro.primary
                  retro != null -> retro.surfaceAlt
                  selected -> MaterialTheme.colorScheme.primary
                  isMinimalOutline -> Color.Transparent
                  else -> cardPalette.containerColor
                },
              animationSpec = if (reduceMotion) snap() else tween(160),
              label = "dl_filter_bg",
            )
            val chipFg by animateColorAsState(
              targetValue =
                when {
                  retro != null && selected -> retro.onPrimary
                  retro != null -> retro.ink
                  selected -> MaterialTheme.colorScheme.onPrimary
                  else -> cardPalette.titleColor
                },
              animationSpec = if (reduceMotion) snap() else tween(160),
              label = "dl_filter_fg",
            )
            val chipBorder =
              when {
                retro != null -> BorderStroke(1.5.dp, retro.border)
                selected -> null
                isMinimalOutline -> BorderStroke(1.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.28f))
                else -> BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
              }
            Box(
              modifier = Modifier
                .then(
                  if (retro != null) {
                    Modifier.padding(end = 2.dp, bottom = 2.dp)
                      .retroKeycapPress(chipInteraction, enabled = true, offset = 1.dp)
                      .retroHardShadow(surfaceStyle, offset = 2.dp)
                  } else {
                    Modifier
                  },
                )
                .clip(pillOrSquareShape)
                .background(chipBg, pillOrSquareShape)
                .then(if (chipBorder != null) Modifier.border(chipBorder, pillOrSquareShape) else Modifier)
                .clickable(interactionSource = chipInteraction, indication = null) { filter = chip }
                .padding(horizontal = 14.dp, vertical = 7.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = chip.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = chipFg,
              )
            }
          }
        }
        AnimatedVisibility(
          visible = hasRunningOrQueued || hasPaused,
          enter = if (reduceMotion) fadeIn(snap()) else fadeIn(tween(180)) + expandVertically(tween(200)),
          exit = if (reduceMotion) fadeOut(snap()) else fadeOut(tween(140)) + shrinkVertically(tween(160)),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (totalSpeedBytes > 0L) {
              Surface(
                shape = pillOrSquareShape,
                color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                border = BorderStroke(
                  if (retro != null) 1.5.dp else 0.75.dp,
                  retro?.border ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                ),
              ) {
                Text(
                  text = "↓ ${formatBytes(totalSpeedBytes)}/s",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = retro?.primary ?: MaterialTheme.colorScheme.primary,
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
              }
            }
            if (waitingWifi) {
              Surface(
                shape = pillOrSquareShape,
                color = retro?.surfaceAlt ?: Color(0xFFF59E0B).copy(alpha = 0.16f),
                border = BorderStroke(
                  if (retro != null) 1.5.dp else 0.75.dp,
                  retro?.border ?: Color(0xFFF59E0B).copy(alpha = 0.45f),
                ),
              ) {
                Text(
                  text = "Waiting for Wi-Fi",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = retro?.ink ?: Color(0xFFF59E0B),
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
              }
            }
            if (hasRunningOrQueued) {
              Surface(
                onClick = { downloadManager.pauseAll() },
                shape = pillOrSquareShape,
                color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else if (isMinimalOutline) effectiveCardBorder else null,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    Icons.RoundedFilled.Pause,
                    contentDescription = null,
                    tint = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(13.dp),
                  )
                  Text(
                    "Pause all",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = retro?.ink ?: MaterialTheme.colorScheme.onSurface,
                  )
                }
              }
            }
            if (hasPaused) {
              Surface(
                onClick = { downloadManager.resumeAll() },
                shape = pillOrSquareShape,
                color = retro?.primary ?: MaterialTheme.colorScheme.primary,
                border = if (retro != null) BorderStroke(1.5.dp, retro.border) else null,
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  Icon(
                    Icons.RoundedFilled.PlayArrow,
                    contentDescription = null,
                    tint = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(13.dp),
                  )
                  Text(
                    "Resume all",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
                  )
                }
              }
            }
          }
        }
      }
    }

    if (filtered.isEmpty()) {
      item(key = "dl_empty", contentType = "download_empty") {
        Surface(
          shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(18.dp),
          color = retro?.surface ?: cardPalette.containerColor,
          border = effectiveCardBorder,
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .then(
              if (reduceMotion) Modifier else Modifier.animateItem(),
            )
            .then(
              if (retro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(surfaceStyle, offset = 2.dp)
              else Modifier,
            ),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Download,
              contentDescription = null,
              tint = retro?.primary ?: MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(36.dp),
            )
            Text(
              text = "No downloads yet",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = retro?.ink ?: cardPalette.titleColor,
            )
            Text(
              text = "Paste a YouTube, Pinterest, Instagram, Facebook or direct video link in Streaming — progress and segments appear here.",
              style = MaterialTheme.typography.bodySmall,
              color = retro?.muted ?: cardPalette.subtitleColor,
            )
          }
        }
      }
    } else {
      items(filtered, key = { it.entity.id }, contentType = { "download_card" }) { download ->
        val isYtManaged = youTubeDownloadHelper.handlesDownload(download.entity.id)
        val snap = activeSnapshots[download.entity.id]
        val ytSnap = ytLiveProgress[download.entity.id]
        val nonResumable = !isYtManaged && (download.entity.id in nonResumableIds || (snap != null && !snap.resumable))
        val qualityBadge =
          remember(download.entity.fileName, download.entity.isAudio) {
            extractDownloadQualityLabel(download.entity.fileName, download.entity.isAudio)
          }
        DownloadQueueCard(
          modifier = if (reduceMotion) Modifier else Modifier.animateItem(),
          download = download,
          snapshot = snap,
          ytLive = ytSnap,
          qualityBadge = qualityBadge,
          resumable = !nonResumable,
          surfaceStyle = surfaceStyle,
          cardShape = cardShape,
          pillOrSquareShape = pillOrSquareShape,
          cardBg = retro?.surface ?: cardPalette.containerColor,
          cardBorder = effectiveCardBorder,
          titleColor = retro?.ink ?: cardPalette.titleColor,
          subtitleColor = retro?.muted ?: cardPalette.subtitleColor,
          wallpaperActive = wallpaperActive,
          reduceMotion = reduceMotion,
          onPause = {
            if (isYtManaged) {
              youTubeDownloadHelper.pause(download.entity.id)
            } else {
              downloadManager.pause(download.entity.id)
              if (nonResumable) {
                AppToast.makeText(
                  context,
                  "Paused (non-resumable link — Resume restarts from 0%)",
                  AppToast.LENGTH_SHORT,
                ).show()
              }
            }
          },
          onResume = {
            if (isYtManaged) {
              youTubeDownloadHelper.resume(download.entity.id)
            } else {
              downloadManager.resume(download.entity.id)
            }
          },
          onCancel = {
            if (isYtManaged) {
              youTubeDownloadHelper.cancel(download.entity.id)
            } else {
              downloadManager.cancel(download.entity.id)
            }
          },
          onRefresh = { onAutoRefreshLink(download) },
          onReplace = {
            replaceTarget = download
            replaceUrlDraft = download.entity.sourceUrl ?: download.entity.url
          },
          onOpenPage = { onOpenPageToRefresh(download) },
          onPlay = {
            val isMedia = isPlayableMediaFile(download.entity.fileName, download.entity.isAudio)
            if (isMedia) {
              val contentUri = download.entity.stagingPath?.takeIf { it.startsWith("content://") }
              val source =
                when {
                  download.file.isFile -> download.file.absolutePath
                  contentUri != null -> contentUri
                  else -> null
                }
              if (source != null) {
                MediaUtils.playFile(
                  source = source,
                  context = context,
                  launchSource = "stream_downloads",
                  title = download.entity.title.ifBlank { download.entity.fileName },
                  isAudio = download.entity.isAudio,
                )
              } else {
                AppToast.makeText(context, "Downloaded file not found", AppToast.LENGTH_SHORT).show()
              }
            } else {
              openDownloadedFileExternally(context, download)
            }
          },
          onShare = { shareDownloadedFile(context, download) },
          onRename = {
            val currentName = download.entity.title.ifBlank {
              download.entity.fileName.substringBeforeLast('.')
            }
            renameDraft = currentName
            renameTarget = download
          },
          onDelete = {
            if (isYtManaged) {
              youTubeDownloadHelper.cancel(download.entity.id)
            }
            downloadManager.remove(download, deleteFile = true)
          },
        )
      }
    }
  }

  renameTarget?.let { target ->
    val ext = remember(target.entity.fileName) {
      target.entity.fileName.substringAfterLast('.', "").takeIf { it.isNotBlank() && target.entity.fileName.contains('.') }
    }
    AppAlertDialog(
      onDismissRequest = { renameTarget = null },
      title = { Text("Rename download") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = renameDraft,
            onValueChange = { renameDraft = it },
            singleLine = true,
            label = { Text("File name") },
            placeholder = { Text("Enter new name") },
            modifier = Modifier.fillMaxWidth(),
          )
          if (ext != null) {
            Text(
              text = "Extension .$ext will be kept automatically.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            val candidate = renameDraft.trim()
            if (candidate.isNotBlank()) {
              renameTarget = null
              scope.launch {
                val res = downloadManager.rename(target, candidate)
                val msg = res.fold(
                  onSuccess = { newName -> "Renamed to $newName" },
                  onFailure = { err -> err.message ?: "Could not rename file" },
                )
                AppToast.makeText(context, msg, AppToast.LENGTH_SHORT).show()
              }
            }
          },
        ) {
          Text("Rename")
        }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { renameTarget = null }) {
          Text("Cancel")
        }
      },
    )
  }

  replaceTarget?.let { target ->
    AppAlertDialog(
      onDismissRequest = { replaceTarget = null },
      title = { Text("Replace download link") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Paste a fresh link for \"${target.entity.title.ifBlank { target.entity.fileName }}\". Already downloaded bytes will be preserved when supported.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          OutlinedTextField(
            value = replaceUrlDraft,
            onValueChange = { replaceUrlDraft = it },
            singleLine = true,
            placeholder = { Text("https://...") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      },
      confirmButton = {
        AppDialogTextButton(
          onClick = {
            val fresh = replaceUrlDraft.trim()
            if (fresh.startsWith("http", ignoreCase = true)) {
              onManualReplaceLink(target, fresh)
              replaceTarget = null
            }
          },
        ) {
          Text("Update & Resume")
        }
      },
      dismissButton = {
        AppDialogTextButton(onClick = { replaceTarget = null }) {
          Text("Cancel")
        }
      },
    )
  }
}

@Composable
private fun DownloadQueueCard(
  download: AppDownload,
  snapshot: AppDownloadManager.ActiveSnapshot?,
  ytLive: app.video.player.data.youtube.YouTubeDownloadHelper.LiveProgress?,
  qualityBadge: String?,
  resumable: Boolean,
  surfaceStyle: SurfaceInterfaceStyle,
  cardShape: Shape,
  pillOrSquareShape: Shape,
  cardBg: Color,
  cardBorder: BorderStroke?,
  titleColor: Color,
  subtitleColor: Color,
  wallpaperActive: Boolean,
  reduceMotion: Boolean,
  onPause: () -> Unit,
  onResume: () -> Unit,
  onCancel: () -> Unit,
  onRefresh: () -> Unit,
  onReplace: () -> Unit,
  onOpenPage: () -> Unit,
  onPlay: () -> Unit,
  onShare: () -> Unit,
  onRename: () -> Unit,
  onDelete: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val retro = surfaceStyle.retroPaletteOrNull()
  val status = download.status
  val progress = ytLive?.progress ?: snapshot?.progress ?: download.entity.progress
  val totalBytes =
    ytLive?.totalBytes?.takeIf { it > 0L }
      ?: snapshot?.totalBytes?.takeIf { it > 0L }
      ?: download.entity.totalBytes
  val downloadedBytes =
    ytLive?.downloadedBytes
      ?: snapshot?.downloadedBytes
      ?: if (totalBytes > 0L) (totalBytes * progress) / 100L else 0L
  val speed = ytLive?.speedBytesPerSec ?: snapshot?.speedBytesPerSec ?: 0L
  val etaText =
    if (status == AppDownloadStatus.RUNNING) {
      snapshot?.etaText?.takeIf { it.isNotBlank() }
        ?: if (speed > 0L && totalBytes > downloadedBytes) {
          val sec = (totalBytes - downloadedBytes) / speed
          when {
            sec >= 3600L -> "${sec / 3600L}h ${(sec % 3600L) / 60L}m left"
            sec >= 60L -> "${sec / 60L}m ${sec % 60L}s left"
            else -> "${sec}s left"
          }
        } else if (progress <= 0) {
          "Starting"
        } else {
          ""
        }
    } else ""
  val badge =
    remember(download.entity.sourceUrl, download.entity.url, download.entity.source, download.entity.fileName, download.entity.isAudio) {
      platformBadge(
        url = download.entity.sourceUrl ?: download.entity.url,
        source = download.entity.source,
        fileName = download.entity.fileName,
        isAudio = download.entity.isAudio,
      )
    }
  val isPlayableMedia =
    remember(download.entity.fileName, download.entity.isAudio) {
      isPlayableMediaFile(download.entity.fileName, download.entity.isAudio)
    }

  val btnBorder = retro?.let { BorderStroke(1.5.dp, it.border) }
  Surface(
    shape = cardShape,
    color = cardBg,
    border = cardBorder,
    modifier = modifier
      .fillMaxWidth()
      .then(
        if (retro != null) Modifier.padding(end = 2.dp, bottom = 2.dp).retroHardShadow(surfaceStyle, offset = 2.dp)
        else Modifier,
      )
      .animateContentSize(if (reduceMotion) snap() else AppMotion.IntSizeSpring),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val badgeShape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(10.dp)
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(badgeShape)
            .background(badge.second)
            .then(if (retro != null) Modifier.border(BorderStroke(1.5.dp, retro.border), badgeShape) else Modifier),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = badge.first,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
          )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = download.entity.title.ifBlank { download.entity.fileName },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          val meta =
            when (status) {
              AppDownloadStatus.RUNNING ->
                buildList {
                  if (totalBytes > 0L) add("${formatBytes(downloadedBytes)} / ${formatBytes(totalBytes)}")
                  if (speed > 0L) add("${formatBytes(speed)}/s")
                  else snapshot?.statusText?.takeIf { it.isNotBlank() }?.let(::add)
                }.joinToString(" • ").ifBlank {
                  snapshot?.statusText?.takeIf { it.isNotBlank() } ?: "Connecting…"
                }
              AppDownloadStatus.QUEUED -> "Queued…"
              AppDownloadStatus.PAUSED -> "Paused • $progress%"
              AppDownloadStatus.SUCCESS -> if (totalBytes > 0L) "${formatBytes(totalBytes)} • Completed" else "Completed"
              AppDownloadStatus.FAILED -> download.entity.failureReason ?: "Download failed"
              AppDownloadStatus.CANCELLED -> "Cancelled"
            }
          Text(
            text = meta,
            style = MaterialTheme.typography.labelSmall,
            color = if (status == AppDownloadStatus.FAILED) MaterialTheme.colorScheme.error else subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (status == AppDownloadStatus.RUNNING || status == AppDownloadStatus.PAUSED) {
          Column(horizontalAlignment = Alignment.End) {
            Text(
              text = "$progress%",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.ExtraBold,
              color = retro?.primary ?: MaterialTheme.colorScheme.primary,
            )
            if (status == AppDownloadStatus.RUNNING && etaText.isNotBlank()) {
              Text(
                text = etaText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = retro?.primary ?: Color(0xFF4ADE80),
                maxLines = 1,
              )
            }
          }
        }
      }

      // Quality + Resume badge row (hidden while RUNNING for ultra-compact layout; moved to action row)
      if ((status != AppDownloadStatus.RUNNING && status != AppDownloadStatus.SUCCESS) ||
        (status == AppDownloadStatus.SUCCESS && qualityBadge != null)
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          if (!qualityBadge.isNullOrBlank()) {
            Surface(
              shape = pillOrSquareShape,
              color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f),
              border = BorderStroke(
                if (retro != null) 1.dp else 0.5.dp,
                retro?.border ?: MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
              ),
            ) {
              Text(
                text = qualityBadge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = when {
                  retro != null -> retro.ink
                  wallpaperActive -> Color.White
                  else -> MaterialTheme.colorScheme.secondary
                },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
          if (status != AppDownloadStatus.SUCCESS && status != AppDownloadStatus.RUNNING) {
            val resumeColor = if (resumable) Color(0xFF10B981) else Color(0xFFF59E0B)
            Surface(
              shape = pillOrSquareShape,
              color = retro?.surfaceAlt ?: resumeColor.copy(alpha = 0.16f),
              border = BorderStroke(
                if (retro != null) 1.dp else 0.5.dp,
                retro?.border ?: resumeColor.copy(alpha = 0.55f),
              ),
            ) {
              Text(
                text = if (resumable) "Resume: Yes" else "Resume: No",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = when {
                  retro != null -> retro.ink
                  wallpaperActive -> Color.White
                  else -> resumeColor
                },
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      // Progress + 1DM-style segment mini bars
      if (status == AppDownloadStatus.RUNNING || status == AppDownloadStatus.PAUSED) {
        LinearProgressIndicator(
          progress = { (progress / 100f).coerceIn(0f, 1f) },
          modifier = Modifier
            .fillMaxWidth()
            .height(if (retro != null) 8.dp else 6.dp)
            .clip(pillOrSquareShape)
            .then(if (retro != null) Modifier.border(BorderStroke(1.dp, retro.border), pillOrSquareShape) else Modifier),
          color = retro?.primary ?: MaterialTheme.colorScheme.primary,
          trackColor = retro?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest,
          drawStopIndicator = {},
          gapSize = 0.dp,
        )
        val segs = snapshot?.segmentProgress.orEmpty()
        if (segs.size > 1) {
          val segShape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(3.dp)
          Row(
            modifier = Modifier.fillMaxWidth().height(7.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            segs.forEach { frac ->
              Box(
                modifier =
                  Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(segShape)
                    .background(retro?.surfaceAlt ?: Color.White.copy(alpha = 0.12f))
                    .then(if (retro != null) Modifier.border(BorderStroke(1.dp, retro.border), segShape) else Modifier),
              ) {
                Box(
                  modifier =
                    Modifier
                      .fillMaxWidth(frac.coerceIn(0f, 1f))
                      .height(7.dp)
                      .background(retro?.primary ?: MaterialTheme.colorScheme.primary),
                )
              }
            }
          }
        }
      }

      // Actions row
      val retroPrimaryColors = ButtonDefaults.buttonColors(
        containerColor = retro?.primary ?: MaterialTheme.colorScheme.primary,
        contentColor = retro?.onPrimary ?: MaterialTheme.colorScheme.onPrimary,
      )
      val retroTonalColors = if (retro != null) {
        ButtonDefaults.filledTonalButtonColors(
          containerColor = retro.surfaceAlt,
          contentColor = retro.ink,
        )
      } else {
        ButtonDefaults.filledTonalButtonColors()
      }
      val retroOutlinedColors = if (retro != null) {
        ButtonDefaults.outlinedButtonColors(
          containerColor = retro.surfaceAlt,
          contentColor = retro.ink,
        )
      } else {
        ButtonDefaults.outlinedButtonColors()
      }
      val retroDangerOutlinedColors = if (retro != null) {
        ButtonDefaults.outlinedButtonColors(
          containerColor = retro.surfaceAlt,
          contentColor = MaterialTheme.colorScheme.error,
        )
      } else {
        ButtonDefaults.outlinedButtonColors()
      }
      @Composable
      fun retroBtnModifier(interaction: MutableInteractionSource): Modifier =
        if (retro != null) {
          Modifier.padding(end = 2.dp, bottom = 2.dp)
            .retroKeycapPress(interaction, enabled = true, offset = 1.dp)
            .retroHardShadow(surfaceStyle, offset = 2.dp)
        } else {
          Modifier
        }

      if (status == AppDownloadStatus.RUNNING || status == AppDownloadStatus.QUEUED) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val pauseInteraction = remember { MutableInteractionSource() }
          FilledTonalButton(
            onClick = onPause,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = pillOrSquareShape,
            border = btnBorder,
            interactionSource = pauseInteraction,
            colors = retroTonalColors,
            modifier = retroBtnModifier(pauseInteraction),
          ) {
            Icon(Icons.RoundedFilled.Pause, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Pause", style = MaterialTheme.typography.labelMedium)
          }
          val cancelInteraction = remember { MutableInteractionSource() }
          OutlinedButton(
            onClick = onCancel,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            shape = pillOrSquareShape,
            border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
            interactionSource = cancelInteraction,
            colors = retroOutlinedColors,
            modifier = retroBtnModifier(cancelInteraction),
          ) {
            Text("Cancel", style = MaterialTheme.typography.labelMedium)
          }
          Spacer(Modifier.weight(1f))
          val activeSegs = snapshot?.segmentProgress.orEmpty()
          val activeParts = snapshot?.partsCount ?: 1
          // Only show the parallel parts badge when live multi-part segments are actually running
          // (never for sequential yt-dlp or single-stream downloads).
          if (status == AppDownloadStatus.RUNNING && activeSegs.size > 1 && activeParts > 1) {
            Surface(
              shape = pillOrSquareShape,
              color = retro?.surfaceAlt ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
              border = if (retro != null) BorderStroke(1.dp, retro.border) else null,
            ) {
              Text(
                text = "$activeParts parts",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = retro?.primary ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
          } else if (!resumable) {
            val amber = Color(0xFFF5B942)
            Surface(
              shape = pillOrSquareShape,
              color = retro?.surfaceAlt ?: amber.copy(alpha = 0.15f),
              border = BorderStroke(if (retro != null) 1.dp else 0.5.dp, retro?.border ?: amber.copy(alpha = 0.4f)),
            ) {
              Text(
                text = "No resume",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = when {
                  retro != null -> retro.ink
                  wallpaperActive -> Color.White
                  else -> amber
                },
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
              )
            }
          }
        }
      } else {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        when (status) {
          AppDownloadStatus.RUNNING, AppDownloadStatus.QUEUED -> Unit
          AppDownloadStatus.PAUSED -> {
            val resumeInteraction = remember { MutableInteractionSource() }
            Button(
              onClick = onResume,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder,
              interactionSource = resumeInteraction,
              colors = retroPrimaryColors,
              modifier = retroBtnModifier(resumeInteraction),
            ) {
              Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Resume", style = MaterialTheme.typography.labelMedium)
            }
            val replaceInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
              onClick = onReplace,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              interactionSource = replaceInteraction,
              colors = retroOutlinedColors,
              modifier = retroBtnModifier(replaceInteraction),
            ) {
              Text("Replace", style = MaterialTheme.typography.labelMedium)
            }
            val cancelInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
              onClick = onCancel,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              interactionSource = cancelInteraction,
              colors = retroOutlinedColors,
              modifier = retroBtnModifier(cancelInteraction),
            ) {
              Text("Cancel", style = MaterialTheme.typography.labelMedium)
            }
          }
          AppDownloadStatus.FAILED, AppDownloadStatus.CANCELLED -> {
            val refreshInteraction = remember { MutableInteractionSource() }
            Button(
              onClick = onRefresh,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder,
              interactionSource = refreshInteraction,
              colors = retroPrimaryColors,
              modifier = retroBtnModifier(refreshInteraction),
            ) {
              Icon(Icons.RoundedFilled.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Refresh", style = MaterialTheme.typography.labelMedium)
            }
            val replaceInteraction = remember { MutableInteractionSource() }
            FilledTonalButton(
              onClick = onReplace,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder,
              interactionSource = replaceInteraction,
              colors = retroTonalColors,
              modifier = retroBtnModifier(replaceInteraction),
            ) {
              Text("Paste link", style = MaterialTheme.typography.labelMedium)
            }
            val pageInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
              onClick = onOpenPage,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              interactionSource = pageInteraction,
              colors = retroOutlinedColors,
              modifier = retroBtnModifier(pageInteraction),
            ) {
              Icon(Icons.RoundedFilled.Language, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Page", style = MaterialTheme.typography.labelMedium)
            }
            val deleteInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
              onClick = onDelete,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              interactionSource = deleteInteraction,
              colors = retroDangerOutlinedColors,
              modifier = retroBtnModifier(deleteInteraction),
            ) {
              Icon(Icons.RoundedFilled.Delete, contentDescription = "Remove failed download", modifier = Modifier.size(15.dp))
            }
          }
          AppDownloadStatus.SUCCESS -> {
            val playInteraction = remember { MutableInteractionSource() }
            Button(
              onClick = onPlay,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder,
              interactionSource = playInteraction,
              colors = retroPrimaryColors,
              modifier = retroBtnModifier(playInteraction),
            ) {
              Icon(
                if (isPlayableMedia) Icons.RoundedFilled.PlayArrow else Icons.RoundedFilled.FileOpen,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(4.dp))
              Text(
                if (isPlayableMedia) "Play" else "Open",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
              )
            }
            val shareInteraction = remember { MutableInteractionSource() }
            FilledTonalButton(
              onClick = onShare,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder,
              interactionSource = shareInteraction,
              colors = retroTonalColors,
              modifier = retroBtnModifier(shareInteraction),
            ) {
              Icon(Icons.RoundedFilled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Share", style = MaterialTheme.typography.labelMedium)
            }
            val renameInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
              onClick = onRename,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              interactionSource = renameInteraction,
              colors = retroOutlinedColors,
              modifier = retroBtnModifier(renameInteraction),
            ) {
              Icon(Icons.RoundedFilled.Edit, contentDescription = "Rename download", modifier = Modifier.size(15.dp))
              Spacer(Modifier.width(4.dp))
              Text("Rename", style = MaterialTheme.typography.labelMedium)
            }
            val deleteInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
              onClick = onDelete,
              contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
              shape = pillOrSquareShape,
              border = btnBorder ?: ButtonDefaults.outlinedButtonBorder(enabled = true),
              interactionSource = deleteInteraction,
              colors = retroDangerOutlinedColors,
              modifier = retroBtnModifier(deleteInteraction),
            ) {
              Icon(Icons.RoundedFilled.Delete, contentDescription = "Delete download", modifier = Modifier.size(15.dp))
            }
          }
        }
      }
      }
    }
  }
}

private val PLAYABLE_VIDEO_EXTS =
  setOf("mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "wmv", "3gp", "ts", "m2ts", "mts", "mpg", "mpeg", "ogv", "rmvb")

private val PLAYABLE_AUDIO_EXTS =
  setOf("mp3", "m4a", "aac", "opus", "ogg", "oga", "flac", "wav", "wma", "mka", "amr")

private fun fileExtensionOf(fileName: String): String =
  fileName.substringAfterLast('.', "").lowercase(Locale.US)

private fun isPlayableMediaFile(fileName: String, isAudio: Boolean): Boolean {
  val ext = fileExtensionOf(fileName)
  if (ext in PLAYABLE_VIDEO_EXTS || ext in PLAYABLE_AUDIO_EXTS) return true
  if (ext.isBlank()) return isAudio
  return false
}

private fun resolveMimeTypeForFile(fileName: String, isAudio: Boolean): String {
  val ext = fileExtensionOf(fileName)
  return when (ext) {
    "zip" -> "application/zip"
    "rar" -> "application/vnd.rar"
    "7z" -> "application/x-7z-compressed"
    "tar" -> "application/x-tar"
    "gz", "tgz" -> "application/gzip"
    "apk", "xapk", "apkm" -> "application/vnd.android.package-archive"
    "pdf" -> "application/pdf"
    "doc" -> "application/msword"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "xls" -> "application/vnd.ms-excel"
    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    "ppt" -> "application/vnd.ms-powerpoint"
    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    "txt", "log", "md" -> "text/plain"
    "csv" -> "text/csv"
    "json" -> "application/json"
    "xml" -> "application/xml"
    "html", "htm" -> "text/html"
    "epub" -> "application/epub+zip"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "svg" -> "image/svg+xml"
    "heic" -> "image/heic"
    "iso" -> "application/x-iso9660-image"
    "mkv" -> "video/x-matroska"
    "webm" -> "video/webm"
    "opus" -> "audio/opus"
    "m4a" -> "audio/mp4"
    "flac" -> "audio/flac"
    else ->
      MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        ?: when {
          ext in PLAYABLE_VIDEO_EXTS -> "video/*"
          ext in PLAYABLE_AUDIO_EXTS || isAudio -> "audio/*"
          else -> "*/*"
        }
  }
}

private fun resolveFileUri(
  context: android.content.Context,
  download: AppDownload,
): Uri? {
  val contentUriFallback =
    download.entity.stagingPath
      ?.takeIf { it.startsWith("content://") }
      ?.let { runCatching { Uri.parse(it) }.getOrNull() }
  return when {
    download.file.isFile ->
      runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.provider", download.file)
      }.getOrElse { err ->
        AppToast.makeText(context, err.message ?: "Unable to access file", AppToast.LENGTH_SHORT).show()
        null
      }
    contentUriFallback != null -> contentUriFallback
    else -> {
      AppToast.makeText(context, "Downloaded file not found", AppToast.LENGTH_SHORT).show()
      null
    }
  }
}

private fun openDownloadedFileExternally(
  context: android.content.Context,
  download: AppDownload,
) {
  val uri = resolveFileUri(context, download) ?: return
  val fileName = download.entity.fileName.ifBlank { download.file.name }
  val mimeType = resolveMimeTypeForFile(fileName, download.entity.isAudio)

  val viewIntent =
    Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, mimeType)
      clipData = ClipData.newRawUri(download.entity.title.ifBlank { fileName }, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      if (context !is android.app.Activity) {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }

  val opened =
    runCatching {
      val chooser =
        Intent.createChooser(viewIntent, "Open with").apply {
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }
      context.startActivity(chooser)
      true
    }.getOrDefault(false)

  if (!opened) {
    // Fallback to wildcard MIME so file managers / archive apps can still pick it up.
    runCatching {
      val fallback =
        Intent(Intent.ACTION_VIEW).apply {
          setDataAndType(uri, "*/*")
          clipData = ClipData.newRawUri(download.entity.title.ifBlank { fileName }, uri)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      val chooser =
        Intent.createChooser(fallback, "Open with").apply {
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
          }
        }
      context.startActivity(chooser)
    }.onFailure {
      AppToast.makeText(context, "No app installed to open $fileName — try Share", AppToast.LENGTH_LONG).show()
    }
  }
}

private fun platformBadge(
  url: String,
  source: String,
  fileName: String = "",
  isAudio: Boolean = false,
): Pair<String, Color> {
  val lower = url.lowercase()
  when {
    lower.contains("youtu") || source.equals("youtube", true) -> return "YT" to Color(0xFFDC2626)
    lower.contains("instagram") || lower.contains("instagr.am") -> return "IG" to Color(0xFFC026D3)
    lower.contains("pinterest") || lower.contains("pin.it") -> return "PIN" to Color(0xFFE11D48)
    lower.contains("facebook") || lower.contains("fb.watch") -> return "FB" to Color(0xFF2563EB)
    lower.contains("tiktok") -> return "TT" to Color(0xFF0F172A)
    lower.contains("twitter") || lower.contains("x.com") -> return "X" to Color(0xFF18181B)
    lower.contains("reddit") || lower.contains("v.redd.it") -> return "RD" to Color(0xFFEA580C)
  }
  val ext = fileExtensionOf(fileName)
  return when (ext) {
    "zip", "rar", "7z", "tar", "gz", "tgz" -> ext.uppercase(Locale.US) to Color(0xFFD97706)
    "apk", "xapk", "apkm" -> "APK" to Color(0xFF059669)
    "pdf" -> "PDF" to Color(0xFFDC2626)
    "doc", "docx", "txt", "log", "md", "csv", "epub", "json", "xml", "html", "htm" ->
      ext.uppercase(Locale.US).take(4) to Color(0xFF4F46E5)
    "xls", "xlsx" -> "XLS" to Color(0xFF16A34A)
    "ppt", "pptx" -> "PPT" to Color(0xFFEA580C)
    "jpg", "jpeg", "png", "webp", "gif", "svg", "heic" -> "IMG" to Color(0xFF0D9488)
    "iso", "bin" -> ext.uppercase(Locale.US) to Color(0xFF475569)
    in PLAYABLE_AUDIO_EXTS -> ext.uppercase(Locale.US).take(4) to Color(0xFF7C3AED)
    in PLAYABLE_VIDEO_EXTS -> ext.uppercase(Locale.US).take(4) to Color(0xFF0284C7)
    else -> if (isAudio) "AUD" to Color(0xFF7C3AED) else "FILE" to Color(0xFF475569)
  }
}

private fun shareDownloadedFile(
  context: android.content.Context,
  download: AppDownload,
) {
  val shareUri = resolveFileUri(context, download) ?: return
  val fileName = download.entity.fileName.ifBlank { download.file.name }
  val mimeType = resolveMimeTypeForFile(fileName, download.entity.isAudio)

  runCatching {
    val sendIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, shareUri)
        clipData = ClipData.newRawUri(download.entity.title.ifBlank { fileName }, shareUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    val chooserTitle =
      when {
        isPlayableMediaFile(fileName, download.entity.isAudio) && download.entity.isAudio -> "Share audio"
        isPlayableMediaFile(fileName, download.entity.isAudio) -> "Share video"
        else -> "Share file"
      }
    val chooser =
      Intent.createChooser(sendIntent, chooserTitle).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is android.app.Activity) {
          addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
      }
    context.startActivity(chooser)
  }.onFailure { err ->
    AppToast.makeText(context, err.message ?: "Unable to open share sheet", AppToast.LENGTH_SHORT).show()
  }
}

internal fun extractDownloadQualityLabel(fileName: String, isAudio: Boolean): String? {
  val base = fileName.substringBeforeLast('.')
  Regex("""(\d{3,4}p(?:60|50|30)?|4K|2K|8K)""", RegexOption.IGNORE_CASE).find(base)?.let {
    return it.groupValues[1].uppercase(Locale.US).replace("P", "p")
  }
  Regex("""(\d{2,3}\s*kbps)""", RegexOption.IGNORE_CASE).find(base)?.let {
    return it.groupValues[1].replace(" ", "")
  }
  if (isAudio || base.contains("audio", ignoreCase = true) ||
    fileName.endsWith(".m4a", ignoreCase = true) ||
    fileName.endsWith(".mp3", ignoreCase = true) ||
    fileName.endsWith(".opus", ignoreCase = true)
  ) {
    return "Audio"
  }
  return null
}

private fun formatBytes(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  val kb = bytes / 1024.0
  val mb = kb / 1024.0
  val gb = mb / 1024.0
  return when {
    gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
    mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
    kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
    else -> "$bytes B"
  }
}
