/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls.components.sheets

import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.components.AppSlider as Slider
import kotlin.math.roundToInt

import android.content.res.Configuration
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import app.video.player.presentation.components.AppDialogTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.presentation.components.AppAlertDialog
import androidx.compose.ui.window.DialogProperties
import app.video.player.R
import app.video.player.preferences.AdvancedPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.components.PlayerSheet
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.spacing
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun MoreSheet(
  remainingTime: Int,
  onStartTimer: (Int, Boolean) -> Unit,
  onDismissRequest: () -> Unit,
  onEnterFiltersPanel: () -> Unit,
  onEnterLuaScriptsPanel: (() -> Unit)? = null,
  onEnterEqualizerSheet: (() -> Unit)? = null,
  onEnterChaptersSheet: (() -> Unit)? = null,
  onEnterSettingsPanel: (() -> Unit)? = null,
  filtersEnabled: Boolean = true,
  equalizerEnabled: Boolean = true,
  fadeOutEnabled: Boolean = true,
  onToggleFadeOut: (Boolean) -> Unit = {},
  fadeOutDurationSeconds: Int = 10,
  onChangeFadeOutDuration: (Int) -> Unit = {},
  onCancelTimer: () -> Unit = { onStartTimer(0, false) },
  onExtendTimer: (Int) -> Unit = {},
  remainingTrackSeconds: Int = 0,
  onSaveFolderRule: (() -> Unit)? = null,
  onClearFolderRule: (() -> Unit)? = null,
  hasFolderRule: Boolean = false,
  onOpenCastDialog: (() -> Unit)? = null,
  isCasting: Boolean = false,
  motionInterpolationEnabled: Boolean = false,
  onToggleMotionInterpolation: ((Boolean) -> Unit)? = null,
  clearVoiceEnabled: Boolean = false,
  onToggleClearVoice: ((Boolean) -> Unit)? = null,
  skipSilenceEnabled: Boolean = false,
  onToggleSkipSilence: ((Boolean) -> Unit)? = null,
  skipSilenceSpeed: Float = 2.0f,
  onChangeSkipSilenceSpeed: ((Float) -> Unit)? = null,
  monoAudioEnabled: Boolean = false,
  onToggleMonoAudio: ((Boolean) -> Unit)? = null,
  nightWarmTintEnabled: Boolean = false,
  onToggleNightWarmTint: ((Boolean) -> Unit)? = null,
  dimOnLongPauseEnabled: Boolean = false,
  onToggleDimOnLongPause: ((Boolean) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val advancedPreferences = koinInject<AdvancedPreferences>()
  val statisticsPage by advancedPreferences.enabledStatisticsPage.collectAsState()
  val showActionLabels = LocalConfiguration.current.orientation != Configuration.ORIENTATION_PORTRAIT

  PlayerSheet(
    onDismissRequest,
    modifier,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .animateContentSize(
            if (app.video.player.ui.theme.AppMotion.playerReducedMotion()) {
              androidx.compose.animation.core.snap()
            } else {
              app.video.player.ui.theme.AppMotion.IntSizeSpring
            },
          )
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.player_sheets_more_title),
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.widthIn(max = 140.dp).padding(end = 8.dp),
        )
        Row(
          modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState(), reverseScrolling = true),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.End,
        ) {
          var isSleepTimerDialogShown by remember { mutableStateOf(false) }
          TextButton(onClick = { isSleepTimerDialogShown = true }) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Timer,
                contentDescription = stringResource(R.string.timer_title),
                tint = if (remainingTime > 0) MaterialTheme.colorScheme.primary else LocalContentColor.current,
              )
              if (showActionLabels) {
                Text(
                  text =
                    if (remainingTime == 0) {
                      stringResource(R.string.timer_title)
                    } else {
                      stringResource(
                        R.string.timer_remaining,
                        DateUtils.formatElapsedTime(remainingTime.toLong()),
                      )
                    },
                  color = if (remainingTime > 0) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                )
              }
              if (isSleepTimerDialogShown) {
                TimePickerDialog(
                  remainingTime = remainingTime,
                  onDismissRequest = { isSleepTimerDialogShown = false },
                  onTimeSelect = onStartTimer,
                  fadeOutEnabled = fadeOutEnabled,
                  onToggleFadeOut = onToggleFadeOut,
                  fadeOutDurationSeconds = fadeOutDurationSeconds,
                  onChangeFadeOutDuration = onChangeFadeOutDuration,
                  onCancelTimer = onCancelTimer,
                  onExtendTimer = onExtendTimer,
                  remainingTrackSeconds = remainingTrackSeconds,
                )
              }
            }
          }
          if (onEnterChaptersSheet != null) {
            TextButton(onClick = onEnterChaptersSheet) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Bookmarks,
                  contentDescription = stringResource(id = R.string.audiobook_chapters),
                )
                if (showActionLabels) {
                  Text(text = stringResource(id = R.string.audiobook_chapters))
                }
              }
            }
          }
          if (onEnterEqualizerSheet != null) {
            TextButton(onClick = onEnterEqualizerSheet, enabled = equalizerEnabled) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Equalizer,
                  contentDescription = stringResource(id = R.string.btn_label_equalizer),
                )
                if (showActionLabels) {
                  Text(text = stringResource(id = R.string.btn_label_equalizer))
                }
              }
            }
          }
          TextButton(onClick = onEnterFiltersPanel, enabled = filtersEnabled) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Tune,
                contentDescription = stringResource(id = R.string.player_sheets_filters_title),
              )
              if (showActionLabels) {
                Text(text = stringResource(id = R.string.player_sheets_filters_title))
              }
            }
          }
          if (onEnterSettingsPanel != null) {
            TextButton(onClick = onEnterSettingsPanel) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.extraSmall),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Settings,
                  contentDescription = stringResource(R.string.player_settings_open),
                )
                if (showActionLabels) Text(stringResource(R.string.ui_settings))
              }
            }
          }
        }
      }
      if (onToggleClearVoice != null) {
        FilterChip(
          selected = clearVoiceEnabled,
          enabled = equalizerEnabled,
          onClick = { onToggleClearVoice(!clearVoiceEnabled) },
          label = {
            Text(
              if (clearVoiceEnabled) {
                "Clear Voice (Dialogue Focus): ON"
              } else {
                "Clear Voice (Dialogue Focus)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (onToggleSkipSilence != null) {
        val speedLabel =
          if (skipSilenceSpeed % 1f == 0f) {
            "${skipSilenceSpeed.toInt()}x"
          } else {
            "${String.format(java.util.Locale.US, "%.2f", skipSilenceSpeed).trimEnd('0').trimEnd('.')}x"
          }
        FilterChip(
          selected = skipSilenceEnabled,
          enabled = equalizerEnabled,
          onClick = { onToggleSkipSilence(!skipSilenceEnabled) },
          label = {
            Text(
              if (skipSilenceEnabled) {
                "Skip Silence ($speedLabel): ON"
              } else {
                "Skip Silence ($speedLabel Silent Parts)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(),
        )
        if (onChangeSkipSilenceSpeed != null) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(1.5f, 2.0f, 2.5f, 3.0f, 4.0f).forEach { speedOption ->
              val isSelected = kotlin.math.abs(skipSilenceSpeed - speedOption) < 0.05f
              val optionLabel =
                if (speedOption % 1f == 0f) "${speedOption.toInt()}x" else "${speedOption}x"
              FilterChip(
                selected = isSelected,
                onClick = { onChangeSkipSilenceSpeed(speedOption) },
                label = { Text(optionLabel) },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
      if (onToggleMonoAudio != null) {
        FilterChip(
          selected = monoAudioEnabled,
          onClick = { onToggleMonoAudio(!monoAudioEnabled) },
          label = {
            Text(
              if (monoAudioEnabled) {
                "Mono Audio (Single Earphone): ON"
              } else {
                "Mono Audio (Single Earphone)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (onToggleNightWarmTint != null) {
        FilterChip(
          selected = nightWarmTintEnabled,
          onClick = { onToggleNightWarmTint(!nightWarmTintEnabled) },
          label = {
            Text(
              if (nightWarmTintEnabled) {
                "Night Warm Tint (Eye Comfort): ON"
              } else {
                "Night Warm Tint (Eye Comfort)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (onToggleDimOnLongPause != null) {
        FilterChip(
          selected = dimOnLongPauseEnabled,
          onClick = { onToggleDimOnLongPause(!dimOnLongPauseEnabled) },
          label = {
            Text(
              if (dimOnLongPauseEnabled) {
                "Dim Screen on Long Pause: ON"
              } else {
                "Dim Screen on Long Pause"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (onToggleMotionInterpolation != null) {
        FilterChip(
          selected = motionInterpolationEnabled,
          onClick = { onToggleMotionInterpolation(!motionInterpolationEnabled) },
          label = {
            Text(
              if (motionInterpolationEnabled) {
                "Motion Smoothing: ON"
              } else {
                "Motion Smoothing (Experimental)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (onOpenCastDialog != null) {
        androidx.compose.material3.OutlinedButton(
          onClick = onOpenCastDialog,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(if (isCasting) "Casting to TV / DLNA (Manage)" else "Cast to TV / DLNA")
        }
      }
      if (onSaveFolderRule != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
        ) {
          androidx.compose.material3.OutlinedButton(
            onClick = onSaveFolderRule,
            modifier = Modifier.weight(1f),
          ) {
            Text(if (hasFolderRule) "Update Folder Rule" else "Save Folder Rule")
          }
          if (hasFolderRule && onClearFolderRule != null) {
            androidx.compose.material3.TextButton(onClick = onClearFolderRule) {
              Text("Clear Rule")
            }
          }
        }
      }
      Text(
        text = stringResource(R.string.player_sheets_stats_page_title),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
      )
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
      ) {
        items(8, key = { it }) { page ->
          FilterChip(
            label = {
              Text(
                if (page == 7) {
                  "Console"
                } else {
                  stringResource(
                    if (page == 0) {
                      R.string.player_sheets_tracks_off
                    } else {
                      R.string.player_sheets_stats_page_chip
                    },
                    page,
                  )
                },
              )
            },
            onClick = {
              val isConsoleOpen = PlaybackSession.getPropertyBoolean("user-data/mpv/console/open") == true

              // If we are choosing any page OTHER than Console, close the console if it's currently open
              if (page != 7 && isConsoleOpen) {
                PlaybackSession.command("script-message-to", "console", "disable")
              }

              when (page) {
                0 -> {
                  if (statisticsPage in 1..5) PlaybackSession.command("script-binding", "stats/display-stats-toggle")
                }
                6 -> {
                  if (statisticsPage in 1..5) PlaybackSession.command("script-binding", "stats/display-stats-toggle")
                }
                7 -> {
                  if (statisticsPage in 1..5) PlaybackSession.command("script-binding", "stats/display-stats-toggle")
                  // Enable console only if it is not already open
                  if (!isConsoleOpen) {
                    PlaybackSession.command("script-binding", "console/enable")
                  }
                }
                else -> {
                  if (statisticsPage == 0 || statisticsPage == 6 || statisticsPage == 7) {
                    PlaybackSession.command("script-binding", "stats/display-stats-toggle")
                  }
                  PlaybackSession.command("script-binding", "stats/display-page-$page")
                }
              }
              advancedPreferences.enabledStatisticsPage.set(page)
            },
            selected = statisticsPage == page,
            leadingIcon = null,
            colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                  containerColor = playerSheetSelectionColor(false),
                  selectedContainerColor = playerSheetSelectionColor(true),
                  selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
          )
        }
      }


    }
  }
}

private val sleepTimerPresets = listOf(15, 30, 45, 60)

@Composable
private fun HmsInputBox(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  imeAction: ImeAction,
  modifier: Modifier = Modifier,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
      modifier = Modifier.size(width = 72.dp, height = 64.dp),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(horizontal = 8.dp),
      ) {
        BasicTextField(
          value = value,
          onValueChange = { input ->
            val digits = input.filter { it.isDigit() }.take(2)
            onValueChange(digits)
          },
          textStyle = MaterialTheme.typography.headlineMedium.copy(
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
          ),
          cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
          keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = imeAction,
          ),
          singleLine = true,
        )
      }
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimePickerDialog(
  onDismissRequest: () -> Unit,
  onTimeSelect: (Int, Boolean) -> Unit,
  modifier: Modifier = Modifier,
  remainingTime: Int = 0,
  fadeOutEnabled: Boolean = true,
  onToggleFadeOut: (Boolean) -> Unit = {},
  fadeOutDurationSeconds: Int = 10,
  onChangeFadeOutDuration: (Int) -> Unit = {},
  onCancelTimer: () -> Unit = { onTimeSelect(0, false) },
  onExtendTimer: (Int) -> Unit = {},
  remainingTrackSeconds: Int = 0,
) {
  var hours by remember(remainingTime) {
    mutableStateOf(if (remainingTime > 0) "%02d".format(remainingTime / 3600) else "00")
  }
  var minutes by remember(remainingTime) {
    mutableStateOf(if (remainingTime > 0) "%02d".format((remainingTime % 3600) / 60) else "00")
  }
  var seconds by remember(remainingTime) {
    mutableStateOf(if (remainingTime > 0) "%02d".format(remainingTime % 60) else "00")
  }

  val stopTimeString = remember(remainingTime) {
    if (remainingTime > 0) {
      val stopMillis = System.currentTimeMillis() + (remainingTime * 1000L)
      val timeFormat = SimpleDateFormat.getTimeInstance(SimpleDateFormat.SHORT, Locale.getDefault())
      timeFormat.format(Date(stopMillis))
    } else null
  }

  AppAlertDialog(
    onDismissRequest = onDismissRequest,
    modifier = modifier.widthIn(max = 380.dp),
    properties = DialogProperties(usePlatformDefaultWidth = false),
    title = {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Timer,
          contentDescription = null,
          tint = if (remainingTime > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = stringResource(R.string.timer_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (stopTimeString != null) {
          Text(
            text = stringResource(R.string.sleep_timer_stops_at, stopTimeString),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Active Timer Banner (if running)
        if (remainingTime > 0) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(14.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = stringResource(
                  R.string.timer_remaining,
                  DateUtils.formatElapsedTime(remainingTime.toLong()),
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                FilterChip(
                  selected = false,
                  onClick = { onExtendTimer(300) },
                  label = { Text(stringResource(R.string.sleep_timer_extend_5)) },
                )
                FilterChip(
                  selected = false,
                  onClick = { onExtendTimer(900) },
                  label = { Text(stringResource(R.string.sleep_timer_extend_15)) },
                )
                FilterChip(
                  selected = false,
                  onClick = {
                    onCancelTimer()
                    onDismissRequest()
                  },
                  label = { Text(stringResource(R.string.sleep_timer_turn_off)) },
                  colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                    labelColor = MaterialTheme.colorScheme.error,
                  ),
                )
              }
            }
          }
        }

        // Quick Presets
        Column(
          horizontalAlignment = Alignment.Start,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            text = stringResource(R.string.ui_quick_presets),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(bottom = 8.dp),
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            sleepTimerPresets.forEach { minutes ->
              FilterChip(
                selected = false,
                onClick = {
                  onTimeSelect(minutes * 60, false)
                  onDismissRequest()
                },
                label = { Text(stringResource(R.string.generic_minutes_short, minutes)) },
                leadingIcon = null,
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                  containerColor = playerSheetSelectionColor(false),
                  selectedContainerColor = playerSheetSelectionColor(true),
                  selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
              )
            }
            if (remainingTrackSeconds > 10) {
              FilterChip(
                selected = false,
                onClick = {
                  onTimeSelect(remainingTrackSeconds, true)
                  onDismissRequest()
                },
                label = {
                  Text(
                    stringResource(
                      R.string.sleep_timer_end_of_track
                    ) + " (${DateUtils.formatElapsedTime(remainingTrackSeconds.toLong())})"
                  )
                },
                colors = androidx.compose.material3.FilterChipDefaults.filterChipColors(
                  containerColor = playerSheetSelectionColor(false),
                  selectedContainerColor = playerSheetSelectionColor(true),
                  selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
              )
            }
          }
        }

        // Hour : Minute : Second Input
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          HmsInputBox(
            value = hours,
            onValueChange = { hours = it },
            label = stringResource(R.string.time_picker_hours),
            imeAction = ImeAction.Next,
          )
          Text(
            text = ":",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp).padding(bottom = 16.dp),
          )
          HmsInputBox(
            value = minutes,
            onValueChange = { minutes = it },
            label = stringResource(R.string.time_picker_minutes),
            imeAction = ImeAction.Next,
          )
          Text(
            text = ":",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp).padding(bottom = 16.dp),
          )
          HmsInputBox(
            value = seconds,
            onValueChange = { seconds = it },
            label = stringResource(R.string.time_picker_seconds),
            imeAction = ImeAction.Done,
          )
        }

        // Gentle Audio Fade-out Toggle & Duration Slider
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleFadeOut(!fadeOutEnabled) },
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                  text = stringResource(R.string.sleep_timer_fade_out),
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = stringResource(R.string.sleep_timer_fade_out_summary),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Switch(
                checked = fadeOutEnabled,
                onCheckedChange = onToggleFadeOut,
              )
            }

            if (fadeOutEnabled) {
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = stringResource(R.string.sleep_timer_fade_out_duration),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = stringResource(R.string.sleep_timer_fade_out_duration_summary, fadeOutDurationSeconds),
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Slider(
                value = fadeOutDurationSeconds.toFloat(),
                onValueChange = { onChangeFadeOutDuration(it.roundToInt().coerceIn(3, 30)) },
                valueRange = 3f..30f,
                steps = 26,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
      }
    },
    dismissButton = {
      if (remainingTime > 0) {
        TextButton(onClick = {
          onCancelTimer()
          onDismissRequest()
        }) {
          Text(stringResource(id = R.string.sleep_timer_turn_off))
        }
      }
      TextButton(onClick = onDismissRequest) {
        Text(stringResource(id = R.string.generic_cancel))
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val h = hours.toIntOrNull() ?: 0
          val m = minutes.toIntOrNull() ?: 0
          val s = seconds.toIntOrNull() ?: 0
          val customSeconds = h * 3600 + m * 60 + s
          if (customSeconds > 0) {
            onTimeSelect(customSeconds, false)
          }
          onDismissRequest()
        },
      ) {
        Text(stringResource(id = R.string.generic_ok))
      }
    },
  )
}
