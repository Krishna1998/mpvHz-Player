/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player.controls.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun SeekbarScrubThumbnailPreview(
  mediaUri: String?,
  positionSeconds: Float,
  durationSeconds: Float,
  modifier: Modifier = Modifier,
) {
  if (mediaUri.isNullOrBlank() || durationSeconds <= 0f) return
  val isLocal =
    mediaUri.startsWith("/") ||
      mediaUri.startsWith("file://") ||
      mediaUri.startsWith("content://")
  if (!isLocal) return

  val context = LocalContext.current
  val cache = remember(mediaUri) { LruCache<Long, Bitmap>(24) }
  var previewBitmap by remember(mediaUri) { mutableStateOf<Bitmap?>(null) }

  val retriever = remember(mediaUri) { MediaMetadataRetriever() }
  var retrieverReady by remember(mediaUri) { mutableStateOf(false) }

  DisposableEffect(mediaUri) {
    val prepared =
      runCatching {
        when {
          mediaUri.startsWith("content://") -> retriever.setDataSource(context, Uri.parse(mediaUri))
          mediaUri.startsWith("file://") -> retriever.setDataSource(Uri.parse(mediaUri).path ?: mediaUri)
          else -> retriever.setDataSource(mediaUri)
        }
        true
      }.getOrDefault(false)
    retrieverReady = prepared
    onDispose {
      runCatching { retriever.release() }
    }
  }

  val bucketSec = ((positionSeconds.toLong().coerceAtLeast(0L)) / 2L) * 2L
  LaunchedEffect(mediaUri, bucketSec, retrieverReady) {
    if (!retrieverReady) return@LaunchedEffect
    cache.get(bucketSec)?.let { cached ->
      previewBitmap = cached
      return@LaunchedEffect
    }
    delay(70L)
    val extracted =
      withContext(Dispatchers.IO) {
        runCatching {
          val timeUs = bucketSec * 1_000_000L
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            retriever.getScaledFrameAtTime(
              timeUs,
              MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
              288,
              162,
            )
          } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
              val scaled = Bitmap.createScaledBitmap(raw, 288, 162, true)
              if (scaled !== raw) raw.recycle()
              scaled
            }
          }
        }.getOrNull()
      }
    if (extracted != null) {
      cache.put(bucketSec, extracted)
      previewBitmap = extracted
    }
  }

  val bmp = previewBitmap ?: return
  Box(
    modifier = modifier.fillMaxWidth().padding(bottom = 8.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = Color.Black.copy(alpha = 0.85f),
      shadowElevation = 6.dp,
      modifier =
        Modifier
          .width(152.dp)
          .height(92.dp)
          .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(12.dp)),
    ) {
      Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))) {
        Image(
          bitmap = bmp.asImageBitmap(),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
        Box(
          modifier =
            Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .background(Color.Black.copy(alpha = 0.55f))
              .padding(vertical = 2.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = formatScrubTime(positionSeconds.toLong().coerceAtLeast(0L)),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

private fun formatScrubTime(totalSeconds: Long): String {
  val hours = totalSeconds / 3600
  val minutes = (totalSeconds % 3600) / 60
  val seconds = totalSeconds % 60
  return if (hours > 0) {
    String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
  } else {
    String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
  }
}
