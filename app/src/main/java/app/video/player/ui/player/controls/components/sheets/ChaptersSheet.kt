/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.MaterialTheme
import app.video.player.presentation.components.AppTextField as OutlinedTextField
import app.video.player.presentation.components.RemoteImage
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.video.player.R
import app.video.player.data.youtube.YouTubeChapter
import app.video.player.presentation.components.PlayerSheet
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.PlayerViewModel
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.spacing
import app.video.player.ui.utils.rememberAppHaptics
import dev.vivvvek.seeker.Segment
import `is`.xyz.mpv.Utils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun ChaptersSheet(
  chapters: ImmutableList<Segment>,
  currentChapter: Segment?,
  onClick: (Segment) -> Unit,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  hasSourceChapters: Boolean = false,
  youtubeChapters: List<YouTubeChapter> = emptyList(),
  youtubeFallbackThumbnailUrl: String = "",
  itemActions: @Composable (Segment) -> Unit = {},
) {
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val currentIndex = remember(currentChapter, chapters) {
    if (currentChapter != null) chapters.indexOf(currentChapter) else -1
  }

  LaunchedEffect(currentIndex, chapters) {
    if (currentIndex >= 0) {
      listState.scrollToItem(currentIndex)
    }
  }

  val isYouTubeMode = youtubeChapters.isNotEmpty()
  val showSyncToVideoTime by remember(isYouTubeMode, currentIndex) {
    derivedStateOf {
      if (!isYouTubeMode || currentIndex < 0) {
        false
      } else {
        listState.layoutInfo.visibleItemsInfo.none { it.index == currentIndex }
      }
    }
  }

  val isAudiobook = app.video.player.ui.player.PlaybackSession.state.collectAsStateWithLifecycle().value.currentItem?.audiobook != null
  PlayerSheet(
    onDismissRequest,
    title = stringResource(if (isAudiobook || hasSourceChapters || isYouTubeMode) R.string.audiobook_chapters else R.string.btn_label_bookmarks),
  ) {
    Box(modifier = modifier.fillMaxWidth()) {
      LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        state = listState,
        contentPadding =
          PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = if (isYouTubeMode) 64.dp else 8.dp,
          ),
        verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
      ) {
        if (chapters.isEmpty()) {
          item {
            Text(
              stringResource(R.string.playback_bookmarks_empty),
              Modifier.padding(MaterialTheme.spacing.medium),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        itemsIndexed(
          chapters,
          key = { index, chapter -> "${chapter.start}_${chapter.name}_$index" },
        ) { index, chapter ->
          val matchedYouTubeChapter =
            remember(youtubeChapters, chapter.start) {
              if (!isYouTubeMode) {
                null
              } else {
                youtubeChapters
                  .minByOrNull { abs(it.startMs / 1000f - chapter.start) }
                  ?.takeIf { abs(it.startMs / 1000f - chapter.start) < 1.5f }
              }
            }
          if (isYouTubeMode && matchedYouTubeChapter != null) {
            YouTubeChapterTrack(
              chapter = chapter,
              thumbnailUrl = matchedYouTubeChapter.thumbnailUrl.ifBlank { youtubeFallbackThumbnailUrl },
              index = index,
              chapterCount = chapters.size,
              selected = currentChapter == chapter,
              onClick = { onClick(chapter) },
              trailingContent = { itemActions(chapter) },
            )
          } else {
            ChapterTrack(
              chapter = chapter,
              index = index,
              chapterCount = chapters.size,
              selected = currentChapter == chapter,
              onClick = { onClick(chapter) },
              trailingContent = { itemActions(chapter) },
            )
          }
        }
      }

      AnimatedVisibility(
        visible = showSyncToVideoTime,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
      ) {
        ElevatedButton(
          onClick = {
            if (currentIndex >= 0) {
              coroutineScope.launch { listState.animateScrollToItem(currentIndex) }
            }
          },
          shape = CircleShape,
          colors =
            ButtonDefaults.elevatedButtonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) {
          Text(
            text = "Sync to video time",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
private fun YouTubeChapterTrack(
  chapter: Segment,
  thumbnailUrl: String,
  index: Int,
  chapterCount: Int,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailingContent: @Composable () -> Unit = {},
) {
  val shape =
    rememberConnectedShape(
      index = index,
      itemCount = chapterCount,
      layout = ConnectedLayout.Vertical,
    )
  val containerColor by
    animateColorAsState(
      targetValue = playerSheetSelectionColor(selected),
      animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
      label = "ytChapterSelection",
    )
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = containerColor,
    tonalElevation = if (selected) 1.dp else 0.dp,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 68.dp)
          .clickable(onClick = onClick)
          .padding(vertical = 8.dp, horizontal = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val thumbShape = RoundedCornerShape(8.dp)
      Box(
        modifier =
          Modifier
            .width(96.dp)
            .height(54.dp)
            .clip(thumbShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(
              if (selected) {
                Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, thumbShape)
              } else {
                Modifier
              },
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (thumbnailUrl.isNotBlank()) {
          RemoteImage(
            url = thumbnailUrl,
            contentDescription = chapter.name,
            contentScale = ContentScale.Crop,
            maxDimensionPx = 280,
            modifier = Modifier.fillMaxSize(),
          )
        } else {
          Icon(
            imageVector = Icons.RoundedFilled.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
          text = chapter.name,
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Surface(
          shape = RoundedCornerShape(6.dp),
          color =
            if (selected) {
              MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
            } else {
              MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.85f)
            },
        ) {
          Text(
            text = Utils.prettyTime(chapter.start.toInt()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color =
              if (selected) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
          )
        }
      }
      trailingContent()
    }
  }
}

@Composable
fun ChapterTrack(
  chapter: Segment,
  index: Int,
  chapterCount: Int,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailingContent: @Composable () -> Unit = {},
) {
  val shape =
    rememberConnectedShape(
      index = index,
      itemCount = chapterCount,
      layout = ConnectedLayout.Vertical,
    )
  val containerColor by
    animateColorAsState(
      targetValue =
        playerSheetSelectionColor(selected),
      animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
      label = "chapterSelection",
    )
  Surface(
    modifier =
      modifier
        .fillMaxWidth(),
    shape = shape,
    color = containerColor,
    tonalElevation = if (selected) 1.dp else 0.dp,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 64.dp)
          .clickable(onClick = onClick)
          .padding(vertical = 10.dp, horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          stringResource(R.string.player_sheets_track_title_wo_lang, index + 1, chapter.name),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(Utils.prettyTime(chapter.start.toInt()), style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      trailingContent()
    }
  }
}

@Composable
internal fun PlaybackBookmarkEditor(viewModel: PlayerViewModel, onSaved: () -> Unit, onDismiss: () -> Unit) {
  val draft by viewModel.bookmarkDraft.collectAsStateWithLifecycle()
  val mediaId by viewModel.bookmarkMediaId.collectAsStateWithLifecycle()
  val bookmark = draft?.takeIf { it.mediaId == mediaId }
  if (bookmark == null) {
    LaunchedEffect(draft, mediaId) { onDismiss() }
    return
  }
  var name by rememberSaveable(bookmark.mediaId, bookmark.id, bookmark.positionMs) { mutableStateOf(bookmark.title) }
  var saving by remember(bookmark) { mutableStateOf(false) }
  var failed by remember(bookmark) { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val haptics = rememberAppHaptics()
  PlayerSheet(onDismissRequest = { if (!saving) onDismiss() }, title = stringResource(R.string.audiobook_bookmark_name)) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Text(Utils.prettyTime((viewModel.bookmarkPositionMs(bookmark) / 1000).toInt()),
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
      OutlinedTextField(name, { name = it }, modifier = Modifier.fillMaxWidth(), enabled = !saving, maxLines = 3,
        label = { Text(stringResource(R.string.audiobook_bookmark_name)) })
      if (failed) Text(stringResource(R.string.playback_bookmark_update_failed), color = MaterialTheme.colorScheme.error)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.generic_cancel)) }
        TextButton(enabled = name.isNotBlank() && !saving, onClick = {
          saving = true
          failed = false
          scope.launch {
            try {
              viewModel.savePlaybackBookmark(bookmark, name)
              haptics.confirm()
              onSaved()
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (_: Exception) {
              failed = true
            } finally {
              saving = false
            }
          }
        }) { Text(stringResource(R.string.audiobook_save)) }
      }
    }
  }
}
