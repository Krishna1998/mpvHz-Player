/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.youtube

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.data.youtube.YouTubePlaylist
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.presentation.components.PlayerSheet
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons

/**
 * Shared YouTube custom-playlist picker sheet used both in the YouTube tab and inside the
 * player when saving a YouTube track or queue.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YouTubePlaylistPickerSheet(
  videos: List<YouTubeVideoItem>,
  playlists: List<YouTubePlaylist>,
  onDismiss: () -> Unit,
  onSelectPlaylist: (YouTubePlaylist) -> Unit,
  onCreateWithVideos: (String) -> Unit,
  usePlayerSheet: Boolean = false,
) {
  var showCreateDialog by remember { mutableStateOf(false) }

  val sheetBody: @Composable () -> Unit = {
    YouTubePlaylistPickerSheetBody(
      videos = videos,
      playlists = playlists,
      onShowCreateDialog = { showCreateDialog = true },
      onSelectPlaylist = onSelectPlaylist,
    )
  }

  if (usePlayerSheet) {
    PlayerSheet(
      onDismissRequest = onDismiss,
      modifier = Modifier.fillMaxWidth(),
      useFrostedGlass = true,
    ) {
      sheetBody()
    }
  } else {
    ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState =
        rememberBottomSheetState(
          initialValue = SheetValue.Hidden,
          enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        ),
    ) {
      sheetBody()
    }
  }

  if (showCreateDialog) {
    YouTubeCreatePlaylistDialog(
      onDismiss = { showCreateDialog = false },
      onCreate = { title ->
        showCreateDialog = false
        onCreateWithVideos(title)
      },
    )
  }
}

@Composable
private fun YouTubePlaylistPickerSheetBody(
  videos: List<YouTubeVideoItem>,
  playlists: List<YouTubePlaylist>,
  onShowCreateDialog: () -> Unit,
  onSelectPlaylist: (YouTubePlaylist) -> Unit,
) {
  val targetIds = remember(videos) { videos.mapTo(HashSet()) { it.videoId } }
  val subtitle =
    remember(videos) {
      when {
        videos.size == 1 -> videos.first().title
        videos.isNotEmpty() -> "${videos.size} YouTube items"
        else -> ""
      }
    }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Save to YouTube Playlist",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      MeeTubeGlassPillButton(
        text = "New Playlist",
        icon = Icons.RoundedFilled.Add,
        highlighted = true,
        onClick = onShowCreateDialog,
      )
    }
    if (subtitle.isNotBlank()) {
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (playlists.isEmpty()) {
      Text(
        text = "No custom playlists yet. Tap New Playlist to create one.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 16.dp),
      )
    } else {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        items(items = playlists, key = { it.playlistId }) { playlist ->
          val containsAll =
            targetIds.isNotEmpty() &&
              targetIds.all { vid -> playlist.videos.any { it.videoId == vid } }
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelectPlaylist(playlist) }
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Checkbox(
              checked = containsAll,
              onCheckedChange = null,
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = playlist.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
              )
              Text(
                text = if (playlist.videos.size == 1) "1 video" else "${playlist.videos.size} videos",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
    Spacer(modifier = Modifier.height(8.dp))
  }
}

@Composable
internal fun YouTubeCreatePlaylistDialog(
  onDismiss: () -> Unit,
  onCreate: (String) -> Unit,
) {
  var title by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Playlist") },
    text = {
      OutlinedTextField(
        value = title,
        onValueChange = { title = it },
        placeholder = { Text("Playlist name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      Button(
        onClick = { onCreate(title) },
        enabled = title.trim().isNotBlank(),
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(android.R.string.cancel))
      }
    },
  )
}

@Composable
internal fun YouTubeImportPlaylistDialog(
  onDismiss: () -> Unit,
  onImportUrl: (String) -> Unit,
  onChooseFile: () -> Unit,
) {
  var urlInput by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Import YouTube Playlist") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = urlInput,
          onValueChange = { urlInput = it },
          label = { Text("YouTube playlist URL or ID") },
          placeholder = { Text("https://youtube.com/playlist?list=PL...") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Text(
          text = "Or restore from a backup file (.json, Google Takeout .csv, .m3u, .txt)",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
          onClick = {
            onDismiss()
            onChooseFile()
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.FileUpload,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Choose Backup File")
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onImportUrl(urlInput)
          onDismiss()
        },
        enabled = urlInput.trim().isNotBlank(),
      ) {
        Text("Import URL")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(android.R.string.cancel))
      }
    },
  )
}
