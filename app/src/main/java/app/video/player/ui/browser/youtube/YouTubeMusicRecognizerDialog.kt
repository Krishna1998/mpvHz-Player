/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.youtube

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.video.player.data.youtube.RecognizedMusicTrack
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.presentation.components.RemoteImage
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppMotion

@Composable
internal fun YouTubeMusicRecognizerDialog(
  state: MusicRecognitionUiState,
  onRetry: () -> Unit,
  onPlayTrack: (tracks: List<YouTubeVideoItem>, index: Int) -> Unit,
  onSearchInMusic: (RecognizedMusicTrack) -> Unit,
  onDismiss: () -> Unit,
) {
  if (state is MusicRecognitionUiState.Hidden) return

  val reduceMotion = AppMotion.shouldReduceMotion()
  AlertDialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
    modifier = Modifier.fillMaxWidth(0.92f).widthIn(max = 520.dp),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.GraphicEq,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
        AnimatedContent(
          targetState =
            when (state) {
              is MusicRecognitionUiState.Listening -> "Identify Song"
              is MusicRecognitionUiState.Matched -> "Song Recognized"
              is MusicRecognitionUiState.Failed -> "No Match Found"
              MusicRecognitionUiState.Hidden -> ""
            },
          transitionSpec = {
            if (reduceMotion) {
              fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
              fadeIn(tween(180)) togetherWith fadeOut(tween(120))
            }
          },
          label = "music_rec_title",
        ) { titleText ->
          Text(text = titleText)
        }
      }
    },
    text = {
      AnimatedContent(
        targetState = state,
        contentKey = { it::class },
        transitionSpec = {
          if (reduceMotion) {
            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
          } else {
            (fadeIn(tween(220)) + expandVertically(tween(240)))
              .togetherWith(fadeOut(tween(140)) + shrinkVertically(tween(180)))
          }
        },
        label = "music_rec_body",
      ) { currentState ->
      when (currentState) {
        is MusicRecognitionUiState.Listening -> {
          val pulseTransition = rememberInfiniteTransition(label = "music_rec_pulse")
          val basePulse by
            pulseTransition.animateFloat(
              initialValue = 1.0f,
              targetValue = if (reduceMotion) 1.0f else 1.24f,
              animationSpec =
                infiniteRepeatable(
                  animation = tween(900, easing = LinearEasing),
                  repeatMode = RepeatMode.Reverse,
                ),
              label = "music_rec_ring_scale",
            )
          val outerWaveScale by
            pulseTransition.animateFloat(
              initialValue = 1.0f,
              targetValue = if (reduceMotion) 1.0f else 1.55f,
              animationSpec =
                infiniteRepeatable(
                  animation = tween(1400, easing = LinearEasing),
                  repeatMode = RepeatMode.Restart,
                  initialStartOffset = StartOffset(250),
                ),
              label = "music_rec_outer_wave_scale",
            )
          val outerWaveAlpha by
            pulseTransition.animateFloat(
              initialValue = if (reduceMotion) 0f else 0.30f,
              targetValue = 0f,
              animationSpec =
                infiniteRepeatable(
                  animation = tween(1400, easing = LinearEasing),
                  repeatMode = RepeatMode.Restart,
                  initialStartOffset = StartOffset(250),
                ),
              label = "music_rec_outer_wave_alpha",
            )
          val reactiveScale by
            animateFloatAsState(
              targetValue = if (reduceMotion) 1f else (1f + currentState.level * 0.35f),
              animationSpec = tween(110),
              label = "music_rec_amp_scale",
            )

          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            Box(
              modifier = Modifier.size(124.dp),
              contentAlignment = Alignment.Center,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(76.dp)
                    .graphicsLayer {
                      scaleX = outerWaveScale * reactiveScale
                      scaleY = outerWaveScale * reactiveScale
                      alpha = outerWaveAlpha
                    }.clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
              )
              Box(
                modifier =
                  Modifier
                    .size(92.dp)
                    .graphicsLayer {
                      scaleX = basePulse * reactiveScale
                      scaleY = basePulse * reactiveScale
                    }.clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
              )
              Box(
                modifier =
                  Modifier
                    .size(72.dp)
                    .graphicsLayer {
                      scaleX = reactiveScale
                      scaleY = reactiveScale
                    }.clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.24f))
                    .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.GraphicEq,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(34.dp),
                )
              }
            }
            Column(
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              AnimatedContent(
                targetState = currentState.statusText,
                transitionSpec = {
                  if (reduceMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                  } else {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                  }
                },
                label = "music_rec_status",
              ) { status ->
                Text(
                  text = status,
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.SemiBold,
                  textAlign = TextAlign.Center,
                )
              }
              Text(
                text = "Hold your device near playing music (${currentState.elapsedSec}s / 10s)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }
          }
        }

        is MusicRecognitionUiState.Matched -> {
          val recognized = currentState.recognized
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.surfaceContainerHigh,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                  modifier =
                    Modifier
                      .size(60.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                  contentAlignment = Alignment.Center,
                ) {
                  if (recognized.coverArtUrl.isNotBlank()) {
                    RemoteImage(
                      url = recognized.coverArtUrl,
                      contentDescription = recognized.title,
                      contentScale = ContentScale.Crop,
                      maxDimensionPx = 256,
                      modifier = Modifier.size(60.dp),
                    )
                  } else {
                    Icon(
                      imageVector = Icons.RoundedFilled.Audiotrack,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(28.dp),
                    )
                  }
                }
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = recognized.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (recognized.artist.isNotBlank()) {
                    Text(
                      text = recognized.artist,
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  val subMeta = listOf(recognized.album, recognized.releaseYear).filter { it.isNotBlank() }.joinToString(" • ")
                  if (subMeta.isNotBlank()) {
                    Text(
                      text = subMeta,
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            when {
              currentState.isSearchingYouTube -> {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                  horizontalArrangement = Arrangement.Center,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "Finding tracks on YouTube Music…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              currentState.youtubeMatches.isNotEmpty() -> {
                Text(
                  text = "YouTube Music Matches",
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
                LazyColumn(
                  modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  itemsIndexed(
                    items = currentState.youtubeMatches,
                    key = { idx, item -> "rec_${item.videoId}_$idx" },
                  ) { index, item ->
                    Row(
                      modifier =
                        Modifier
                          .fillMaxWidth()
                          .clip(RoundedCornerShape(12.dp))
                          .background(MaterialTheme.colorScheme.surfaceContainerLow)
                          .clickable {
                            onPlayTrack(currentState.youtubeMatches, index)
                            onDismiss()
                          }
                          .padding(horizontal = 8.dp, vertical = 6.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      RemoteImage(
                        url = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        maxDimensionPx = 192,
                        modifier =
                          Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                      )
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = item.title,
                          style = MaterialTheme.typography.bodyMedium,
                          fontWeight = FontWeight.Medium,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          text =
                            listOf(item.channelName, item.durationText)
                              .filter { it.isNotBlank() }
                              .joinToString(" • "),
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                      Icon(
                        imageVector = Icons.RoundedFilled.PlayArrow,
                        contentDescription = "Play",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                      )
                    }
                  }
                }
              }
              else -> {
                Text(
                  text = "Tap Search to find this song in YouTube Music.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }

        is MusicRecognitionUiState.Failed -> {
          Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.GraphicEq,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(42.dp),
            )
            Text(
              text = currentState.message,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }

        MusicRecognitionUiState.Hidden -> Unit
      }
      }
    },
    confirmButton = {
      when (state) {
        is MusicRecognitionUiState.Matched -> {
          Button(onClick = { onSearchInMusic(state.recognized) }) {
            Icon(
              imageVector = Icons.RoundedFilled.Search,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Search in Music")
          }
        }
        is MusicRecognitionUiState.Failed -> {
          Button(onClick = onRetry) {
            Text("Try Again")
          }
        }
        is MusicRecognitionUiState.Listening,
        MusicRecognitionUiState.Hidden,
        -> Unit
      }
    },
    dismissButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (state is MusicRecognitionUiState.Matched) {
          OutlinedButton(onClick = onRetry) {
            Text("Identify Again")
          }
        }
        TextButton(onClick = onDismiss) {
          Text(
            if (state is MusicRecognitionUiState.Listening) {
              stringResource(android.R.string.cancel)
            } else {
              "Close"
            },
          )
        }
      }
    },
  )
}
