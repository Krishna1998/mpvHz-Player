/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.sheets

import app.video.player.preferences.preference.collectAsState
import androidx.compose.runtime.getValue

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.audio.AudioAnalysisResult
import app.video.player.audio.AudioSpectrogramAnalyzer
import app.video.player.presentation.components.PlayerSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.video.player.R
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.fontFamilyForText

data class AudioPropertyItem(
  val label: String,
  val value: String,
)

@Composable
fun AudioPropertiesSheet(
  properties: List<AudioPropertyItem>,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  isLoading: Boolean = false,
  artwork: Bitmap? = null,
  mediaTitle: String? = null,
  artistName: String? = null,
  mediaUri: String? = null,
) {
  val image = remember(artwork) { artwork?.asImageBitmap() }
  val showHeader = image != null || !mediaTitle.isNullOrBlank() || !artistName.isNullOrBlank()
  val headerRows = if (showHeader) 1 else 0
  val rowCount = headerRows + if (isLoading || properties.isEmpty()) 1 else properties.size
  PlayerSheet(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    title = stringResource(R.string.audio_information_title),
  ) {
    SelectionContainer {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .animateContentSize(
              animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
              ),
            )
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
      ) {
        if (showHeader) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = rememberConnectedShape(0, rowCount, ConnectedLayout.Vertical),
            color = playerSheetSelectionColor(false),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier.size(72.dp).clip(MaterialTheme.shapes.medium)
                  .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
              ) {
                if (image != null) {
                  Image(
                    bitmap = image,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(72.dp),
                  )
                } else {
                  Icon(
                    Icons.RoundedFilled.Audiotrack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                  )
                }
              }
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                mediaTitle?.takeIf(String::isNotBlank)?.let {
                  Text(
                    it,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = fontFamilyForText(it),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                artistName?.takeIf(String::isNotBlank)?.let {
                  Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = fontFamilyForText(it),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }
        if (isLoading || properties.isEmpty()) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = rememberConnectedShape(headerRows, rowCount, ConnectedLayout.Vertical),
            color = playerSheetSelectionColor(false),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (isLoading) CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
              Text(
                stringResource(if (isLoading) R.string.audio_info_loading else R.string.audio_info_unavailable),
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
        } else {
          properties.forEachIndexed { index, prop ->
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = rememberConnectedShape(index + headerRows, rowCount, ConnectedLayout.Vertical),
              color = playerSheetSelectionColor(false),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              ) {
                Text(
                  text = prop.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = prop.value,
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                  fontFamily = fontFamilyForText(prop.value),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
          val dacContext = androidx.compose.ui.platform.LocalContext.current
          val audioPrefs: app.video.player.preferences.AudioPreferences = org.koin.compose.koinInject()
          val bitPerfectEnabled by audioPrefs.bitPerfectAudio.collectAsState()
          val outputInfo by produceState<Pair<String?, String>?>(
            initialValue = null,
            dacContext,
            bitPerfectEnabled,
          ) {
            value = withContext(Dispatchers.IO) {
              val dac = app.video.player.audio.UsbDacMonitor.getConnectedDacName(dacContext)
              val p = app.video.player.audio.InternalDirectStream.probe(2)
              val suffix = if (p != null && p.usable) " • Exclusive${if (p.mmap) " MMAP" else ""}" else ""
              dac to suffix
            }
          }
          val dacName = outputInfo?.first
          val exclusiveSuffix = outputInfo?.second.orEmpty()
          val signalPathText = remember(bitPerfectEnabled, dacName, exclusiveSuffix) {
            buildString {
              appendLine("1. Source: Local Lossless Decoder")
              appendLine("2. Processing: ${if (bitPerfectEnabled) "Bypassed (Bit-Perfect)" else "Android Mixer / DSP"}")
              append("3. Output: ${dacName ?: "Internal Speaker"}$exclusiveSuffix")
            }
          }
          val volumeMode = app.video.player.ui.player.PlaybackSession.currentBitPerfectVolumeMode
          val extraProps = remember(dacName, bitPerfectEnabled, signalPathText, volumeMode) {
            buildList {
              add("Output Device" to (dacName ?: "Internal Speaker (No USB DAC)"))
              add("Bit-Perfect Mode" to if (bitPerfectEnabled) "ON" else "OFF")
              if (bitPerfectEnabled && volumeMode.isNotBlank()) {
                add("Volume Control" to volumeMode)
              }
              add("Signal Path" to signalPathText)
            }
          }
          extraProps.forEach { (label, value) ->
            Surface(
              modifier = Modifier.fillMaxWidth(),
              shape = MaterialTheme.shapes.medium,
              color = playerSheetSelectionColor(false),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              ) {
                Text(
                  text = label,
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = value,
                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                  fontFamily = fontFamilyForText(value),
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }

          val activeMediaUri = mediaUri
          if (activeMediaUri != null && AudioSpectrogramAnalyzer.isSupportedUri(activeMediaUri)) {
            AudioAnalysisSection(
              mediaUri = activeMediaUri,
              mediaTitle = mediaTitle ?: "audio",
            )
          }
        }
      }
    }
  }
}

@Composable
private fun AudioAnalysisSection(
  mediaUri: String,
  mediaTitle: String,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  var analysisJob by remember { mutableStateOf<Job?>(null) }
  var isAnalyzing by remember { mutableStateOf(false) }
  var analysisError by remember { mutableStateOf<String?>(null) }
  var primaryResult by remember { mutableStateOf<AudioAnalysisResult?>(null) }
  var compareResult by remember { mutableStateOf<AudioAnalysisResult?>(null) }
  var selectedChannel by remember { mutableIntStateOf(0) }

  DisposableEffect(mediaUri) {
    onDispose {
      analysisJob?.cancel()
      primaryResult?.channelSpectrograms?.forEach { if (!it.isRecycled) it.recycle() }
      compareResult?.channelSpectrograms?.forEach { if (!it.isRecycled) it.recycle() }
    }
  }

  val intFormatter = remember { java.text.NumberFormat.getIntegerInstance() }

  fun startAnalysis(targetUri: String, label: String, asCompare: Boolean) {
    analysisJob?.cancel()
    isAnalyzing = true
    analysisError = null
    analysisJob = scope.launch {
      val res = AudioSpectrogramAnalyzer.analyze(context, targetUri, label)
      isAnalyzing = false
      res.onSuccess { result ->
        if (asCompare) {
          compareResult?.channelSpectrograms?.forEach { if (!it.isRecycled) it.recycle() }
          compareResult = result
        } else {
          primaryResult?.channelSpectrograms?.forEach { if (!it.isRecycled) it.recycle() }
          primaryResult = result
          selectedChannel = 0
        }
      }.onFailure { err ->
        if (err !is kotlinx.coroutines.CancellationException) {
          analysisError = err.message ?: "Unable to analyze audio"
        }
      }
    }
  }

  val comparePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      startAnalysis(uri.toString(), uri.lastPathSegment ?: "Comparison file", asCompare = true)
    }
  }

  Spacer(modifier = Modifier.height(6.dp))
  Text(
    text = "Analysis",
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(vertical = 4.dp),
  )

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = playerSheetSelectionColor(false),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .animateContentSize(
          animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
          ),
        )
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Audio analysis",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "Measure levels and view the frequency content of the decoded audio.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      val actionState = when {
        isAnalyzing -> 1
        primaryResult == null -> 0
        else -> 2
      }
      AnimatedContent(
        targetState = actionState,
        transitionSpec = {
          fadeIn(tween(200)) togetherWith fadeOut(tween(150))
        },
        label = "AudioAnalysisActionState",
      ) { state ->
        when (state) {
          1 -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("Analyzing audio...", style = MaterialTheme.typography.bodyMedium)
              }
              TextButton(
                onClick = {
                  analysisJob?.cancel()
                  isAnalyzing = false
                },
              ) {
                Text("Cancel")
              }
            }
          }
          0 -> {
            Button(
              onClick = { startAnalysis(mediaUri, mediaTitle, asCompare = false) },
            ) {
              Text("Analyze audio")
            }
          }
          else -> {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { startAnalysis(mediaUri, mediaTitle, asCompare = false) },
              ) {
                Text("Analyze again")
              }
              OutlinedButton(
                onClick = { comparePicker.launch(arrayOf("audio/*", "video/*")) },
              ) {
                Text("Compare a file")
              }
            }
          }
        }
      }

      AnimatedVisibility(
        visible = analysisError != null,
        enter = expandVertically(tween(200)) + fadeIn(tween(200)),
        exit = shrinkVertically(tween(160)) + fadeOut(tween(160)),
      ) {
        analysisError?.let { err ->
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }

      AnimatedVisibility(
        visible = primaryResult != null,
        enter = expandVertically(tween(260)) + fadeIn(tween(260)),
        exit = shrinkVertically(tween(200)) + fadeOut(tween(200)),
      ) {
        primaryResult?.let { res ->
          val rows = remember(res, intFormatter) {
            listOf(
              "Sample rate" to formatSampleRateKhz(res.sampleRateHz),
              "Decoded PCM format" to res.pcmFormat,
              "Channels" to "${res.channels} ${if (res.channels == 1) "channel" else "channels"}",
              "Sample peak" to String.format(java.util.Locale.US, "%.1f dBFS", res.samplePeakDbfs),
              "RMS level" to String.format(java.util.Locale.US, "%.1f dBFS", res.rmsLevelDbfs),
              "Peak-to-RMS range" to String.format(java.util.Locale.US, "%.1f dB", res.peakToRmsDb),
              "Samples at full scale" to intFormatter.format(res.samplesAtFullScale),
              "Decoded samples" to intFormatter.format(res.decodedSamples),
            )
          }
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { (k, v) ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = k,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = v,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
              }
            }

            AnimatedVisibility(
              visible = compareResult != null,
              enter = expandVertically(tween(220)) + fadeIn(tween(220)),
              exit = shrinkVertically(tween(180)) + fadeOut(tween(180)),
            ) {
              compareResult?.let { cmp ->
                val cmpRows = remember(cmp) {
                  listOf(
                    "Sample rate" to formatSampleRateKhz(cmp.sampleRateHz),
                    "Sample peak" to String.format(java.util.Locale.US, "%.1f dBFS", cmp.samplePeakDbfs),
                    "RMS level" to String.format(java.util.Locale.US, "%.1f dBFS", cmp.rmsLevelDbfs),
                    "Peak-to-RMS range" to String.format(java.util.Locale.US, "%.1f dB", cmp.peakToRmsDb),
                  )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "Comparison (${cmp.sourceLabel})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                  )
                  cmpRows.forEach { (k, v) ->
                    Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(
                        text = k,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      Text(
                        text = v,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                      )
                    }
                  }
                }
              }
            }

            if (res.channelSpectrograms.isNotEmpty()) {
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = "Spectrogram",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                res.channelSpectrograms.indices.forEach { chIdx ->
                  FilterChip(
                    selected = selectedChannel == chIdx,
                    onClick = { selectedChannel = chIdx },
                    label = { Text("Channel ${chIdx + 1}") },
                  )
                }
              }
              val nyquistKhz = remember(res.sampleRateHz) { formatSampleRateKhz(res.sampleRateHz / 2) }
              val durationLabel = remember(res.durationMs) { formatDurationMmSs(res.durationMs) }
              Text(
                text = nyquistKhz,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              AnimatedContent(
                targetState = selectedChannel,
                transitionSpec = {
                  fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                },
                label = "SpectrogramChannelSwitch",
              ) { ch ->
                val activeBitmap = res.channelSpectrograms.getOrNull(ch) ?: res.channelSpectrograms.first()
                val imageBitmap = remember(activeBitmap) { activeBitmap.asImageBitmap() }
                Image(
                  bitmap = imageBitmap,
                  contentDescription = "Audio spectrogram",
                  contentScale = ContentScale.FillBounds,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(10.dp)),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "0 Hz",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = durationLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              OutlinedButton(
                onClick = {
                  val activeBitmap = res.channelSpectrograms.getOrNull(selectedChannel) ?: res.channelSpectrograms.first()
                  AudioSpectrogramAnalyzer.saveSpectrogramBitmap(
                    context = context,
                    bitmap = activeBitmap,
                    fileNameBase = "${mediaTitle}_ch${selectedChannel + 1}",
                  ).onSuccess { savedPath ->
                    Toast.makeText(context, "Saved spectrogram: $savedPath", Toast.LENGTH_SHORT).show()
                  }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to save spectrogram", Toast.LENGTH_SHORT).show()
                  }
                },
              ) {
                Icon(
                  Icons.RoundedFilled.Download,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Save spectrogram")
              }
            }
          }
        }
      }
    }
  }
}

private fun formatSampleRateKhz(hz: Int): String {
  val khz = hz / 1000.0
  return if (khz % 1.0 == 0.0) "${khz.toInt()} kHz" else String.format(java.util.Locale.US, "%.1f kHz", khz)
}

private fun formatDurationMmSs(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val hrs = totalSec / 3600L
  val mins = (totalSec % 3600L) / 60L
  val secs = totalSec % 60L
  return if (hrs > 0) {
    String.format(java.util.Locale.US, "%d:%02d:%02d", hrs, mins, secs)
  } else {
    String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
  }
}
