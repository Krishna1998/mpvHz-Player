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
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.components.AppSlider as Slider
import app.video.player.ui.components.IconSwitch
import app.video.player.presentation.components.PlayerSheetCloseButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

import android.content.res.Configuration
import android.text.format.DateUtils
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
  onOpenCastDialog: (() -> Unit)? = null,
  isCasting: Boolean = false,
  clearVoiceEnabled: Boolean = false,
  onToggleClearVoice: ((Boolean) -> Unit)? = null,
  nightWarmTintEnabled: Boolean = false,
  onToggleNightWarmTint: ((Boolean) -> Unit)? = null,
  dimOnLongPauseEnabled: Boolean = false,
  onToggleDimOnLongPause: ((Boolean) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val advancedPreferences = koinInject<AdvancedPreferences>()
  val statisticsPage by advancedPreferences.enabledStatisticsPage.collectAsState()
  val moreStyle = rememberSurfaceInterfaceStyle()
  val moreRetro = moreStyle.retroPaletteOrNull()
  val moreSig = moreStyle.signaturePaletteOrNull()
  val moreBorderScale = rememberSurfaceBorderScale()
  val moreCtrlShape = when {
    moreRetro != null -> RoundedCornerShape(0.dp)
    moreSig != null -> RoundedCornerShape(moreSig.controlCornerRadius)
    else -> RoundedCornerShape(12.dp)
  }
  val moreChipShape = when {
    moreRetro != null -> RoundedCornerShape(0.dp)
    moreSig != null -> RoundedCornerShape(moreSig.controlCornerRadius)
    else -> RoundedCornerShape(10.dp)
  }
  val moreBorderWidth = if (moreRetro != null) 1.5.dp else 1.dp
  val moreDashedSig = moreSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || moreBorderScale > 0f) }
  var isSleepTimerDialogShown by remember { mutableStateOf(false) }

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

  PlayerSheet(
    onDismissRequest,
    modifier,
    title = stringResource(R.string.player_sheets_more_title),
    actions = { PlayerSheetCloseButton(onClick = onDismissRequest) },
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
          .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // Quick actions grid (2nd row below clean header — never clips or overlaps title!)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        @Composable
        fun QuickActionTile(
          icon: app.video.player.ui.icons.AppIcon,
          label: String,
          active: Boolean = false,
          enabled: Boolean = true,
          onClick: () -> Unit,
        ) {
          val tint = when {
            active -> moreRetro?.onPrimary ?: moreSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimaryContainer
            else -> moreRetro?.primary ?: moreSig?.primary ?: MaterialTheme.colorScheme.primary
          }
          Surface(
            onClick = onClick,
            enabled = enabled,
            shape = moreCtrlShape,
            color = when {
              active -> moreRetro?.primary ?: moreSig?.primary ?: MaterialTheme.colorScheme.primaryContainer
              else -> moreRetro?.surfaceAlt ?: moreSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh
            },
            contentColor = tint,
            border = when {
              moreRetro != null -> BorderStroke(1.5.dp, moreRetro.border)
              moreSig?.useDashedBorders == true -> null
              moreSig != null -> moreSig.toBorderStroke(moreBorderScale)
              else -> null
            },
            modifier =
              Modifier
                .weight(1f)
                .softClayHighlight(moreStyle, cornerRadius = moreSig?.controlCornerRadius ?: 12.dp)
                .then(
                  if (moreDashedSig != null) {
                    Modifier.voidDashedBorder(
                      enabled = true,
                      color = if (active) moreDashedSig.primary else moreDashedSig.border.copy(alpha = (moreDashedSig.border.alpha * if (moreDashedSig.borderRespectsScale) moreBorderScale else 1f).coerceIn(0f, 1f)),
                      cornerRadius = moreDashedSig.controlCornerRadius,
                      strokeWidth = moreDashedSig.borderWidth,
                    )
                  } else {
                    Modifier
                  },
                ),
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
              Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                color = if (active) tint else (moreRetro?.ink ?: moreSig?.ink ?: MaterialTheme.colorScheme.onSurface),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }

        QuickActionTile(
          icon = Icons.RoundedFilled.Timer,
          label = if (remainingTime > 0) DateUtils.formatElapsedTime(remainingTime.toLong()) else "Timer",
          active = remainingTime > 0,
          onClick = { isSleepTimerDialogShown = true },
        )
        if (onEnterChaptersSheet != null) {
          QuickActionTile(
            icon = Icons.RoundedFilled.Bookmarks,
            label = stringResource(id = R.string.audiobook_chapters),
            onClick = onEnterChaptersSheet,
          )
        }
        if (onEnterEqualizerSheet != null) {
          QuickActionTile(
            icon = Icons.RoundedFilled.Equalizer,
            label = "EQ",
            enabled = equalizerEnabled,
            onClick = onEnterEqualizerSheet,
          )
        }
        QuickActionTile(
          icon = Icons.RoundedFilled.Tune,
          label = stringResource(id = R.string.player_sheets_filters_title),
          enabled = filtersEnabled,
          onClick = onEnterFiltersPanel,
        )
        if (onEnterSettingsPanel != null) {
          QuickActionTile(
            icon = Icons.RoundedFilled.Settings,
            label = stringResource(R.string.ui_settings),
            onClick = onEnterSettingsPanel,
          )
        }
      }

      @Composable
      fun MoreToggleRow(
        icon: app.video.player.ui.icons.AppIcon,
        label: String,
        checked: Boolean,
        enabled: Boolean = true,
        onToggle: (Boolean) -> Unit,
      ) {
        val activeBorderColor = moreRetro?.primary ?: moreSig?.primary ?: MaterialTheme.colorScheme.primary
        Surface(
          onClick = { if (enabled) onToggle(!checked) },
          enabled = enabled,
          shape = moreCtrlShape,
          color = when {
            checked && moreRetro != null -> moreRetro.primary.copy(alpha = if (moreRetro.isDark) 0.22f else 0.14f)
            checked && moreSig != null -> moreSig.primary.copy(alpha = if (moreSig.isDark) 0.20f else 0.14f)
            checked -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            else -> moreRetro?.surfaceAlt ?: moreSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh
          },
          contentColor = moreRetro?.ink ?: moreSig?.ink ?: MaterialTheme.colorScheme.onSurface,
          border = when {
            moreRetro != null -> BorderStroke(1.5.dp, if (checked) moreRetro.primary else moreRetro.border)
            moreSig?.useDashedBorders == true -> null
            moreSig != null -> BorderStroke(moreSig.borderWidth, if (checked) moreSig.primary else moreSig.border)
            else -> null
          },
          modifier =
            Modifier
              .fillMaxWidth()
              .softClayHighlight(moreStyle, cornerRadius = moreSig?.controlCornerRadius ?: 12.dp)
              .then(
                if (moreDashedSig != null) {
                  Modifier.voidDashedBorder(
                    enabled = true,
                    color = if (checked) activeBorderColor else moreDashedSig.border.copy(alpha = (moreDashedSig.border.alpha * if (moreDashedSig.borderRespectsScale) moreBorderScale else 1f).coerceIn(0f, 1f)),
                    cornerRadius = moreDashedSig.controlCornerRadius,
                    strokeWidth = moreDashedSig.borderWidth,
                  )
                } else {
                  Modifier
                },
              ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = if (checked) activeBorderColor else (moreRetro?.muted ?: moreSig?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant),
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = label,
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              modifier = Modifier.weight(1f),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            IconSwitch(
              checked = checked,
              onCheckedChange = null,
              enabled = enabled,
            )
          }
        }
      }

      if (onToggleClearVoice != null) {
        MoreToggleRow(
          icon = Icons.RoundedFilled.GraphicEq,
          label = "Clear Voice (Dialogue Focus)",
          checked = clearVoiceEnabled,
          enabled = equalizerEnabled,
          onToggle = onToggleClearVoice,
        )
      }
      if (onToggleNightWarmTint != null) {
        MoreToggleRow(
          icon = Icons.RoundedFilled.BrightnessLow,
          label = "Night Warm Tint (Eye Comfort)",
          checked = nightWarmTintEnabled,
          onToggle = onToggleNightWarmTint,
        )
      }
      if (onToggleDimOnLongPause != null) {
        MoreToggleRow(
          icon = Icons.RoundedFilled.VisibilityOff,
          label = "Dim Screen on Long Pause",
          checked = dimOnLongPauseEnabled,
          onToggle = onToggleDimOnLongPause,
        )
      }
      if (onOpenCastDialog != null) {
        Surface(
          onClick = onOpenCastDialog,
          shape = moreCtrlShape,
          color = moreRetro?.surfaceAlt ?: moreSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
          contentColor = moreRetro?.ink ?: moreSig?.ink ?: MaterialTheme.colorScheme.onSurface,
          border = when {
            moreRetro != null -> BorderStroke(1.5.dp, moreRetro.border)
            moreSig?.useDashedBorders == true -> null
            moreSig != null -> moreSig.toBorderStroke(moreBorderScale)
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
          },
          modifier =
            Modifier
              .fillMaxWidth()
              .softClayHighlight(moreStyle, cornerRadius = moreSig?.controlCornerRadius ?: 12.dp)
              .then(
                if (moreDashedSig != null) {
                  Modifier.voidDashedBorder(
                    enabled = true,
                    color = moreDashedSig.border.copy(alpha = (moreDashedSig.border.alpha * if (moreDashedSig.borderRespectsScale) moreBorderScale else 1f).coerceIn(0f, 1f)),
                    cornerRadius = moreDashedSig.controlCornerRadius,
                    strokeWidth = moreDashedSig.borderWidth,
                  )
                } else {
                  Modifier
                },
              ),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Cast,
              contentDescription = null,
              tint = if (isCasting) (moreRetro?.primary ?: moreSig?.primary ?: MaterialTheme.colorScheme.primary)
              else (moreRetro?.muted ?: moreSig?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant),
              modifier = Modifier.size(20.dp),
            )
            Text(
              text = if (isCasting) "Casting to TV / DLNA (Manage)" else "Cast to TV / DLNA",
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              modifier = Modifier.weight(1f),
            )
            Icon(
              imageVector = Icons.RoundedFilled.ChevronRight,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }
      Text(
        text = stringResource(R.string.player_sheets_stats_page_title),
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = moreRetro?.muted ?: moreSig?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
      )
      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        items(8, key = { it }) { page ->
          val isPageSelected = statisticsPage == page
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
            shape = moreChipShape,
            border = FilterChipDefaults.filterChipBorder(
              enabled = true,
              selected = isPageSelected,
              borderColor = moreRetro?.border ?: moreSig?.border ?: MaterialTheme.colorScheme.outlineVariant,
              selectedBorderColor = moreRetro?.border ?: moreSig?.primary ?: MaterialTheme.colorScheme.primary,
              borderWidth = moreBorderWidth,
              selectedBorderWidth = moreBorderWidth,
            ),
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
            selected = isPageSelected,
            leadingIcon = null,
            colors = FilterChipDefaults.filterChipColors(
              containerColor = moreRetro?.surfaceAlt ?: moreSig?.surfaceAlt ?: playerSheetSelectionColor(false),
              labelColor = moreRetro?.ink ?: moreSig?.ink ?: MaterialTheme.colorScheme.onSurface,
              selectedContainerColor = moreRetro?.primary ?: moreSig?.primary ?: MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = moreRetro?.onPrimary ?: moreSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimaryContainer,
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
  val hmsStyle = rememberSurfaceInterfaceStyle()
  val hmsRetro = hmsStyle.retroPaletteOrNull()
  val hmsSig = hmsStyle.signaturePaletteOrNull()
  val hmsShape = when {
    hmsRetro != null -> RoundedCornerShape(0.dp)
    hmsSig != null -> RoundedCornerShape(hmsSig.controlCornerRadius)
    else -> RoundedCornerShape(12.dp)
  }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = modifier,
  ) {
    Surface(
      shape = hmsShape,
      color = hmsRetro?.surfaceAlt ?: hmsSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f),
      border = when {
        hmsRetro != null -> BorderStroke(1.5.dp, hmsRetro.border)
        hmsSig != null && !hmsSig.useDashedBorders -> BorderStroke(hmsSig.borderWidth, hmsSig.border)
        else -> null
      },
      modifier =
        Modifier
          .size(width = 68.dp, height = 56.dp)
          .softClayHighlight(hmsStyle, cornerRadius = hmsSig?.controlCornerRadius ?: 12.dp)
          .then(
            if (hmsSig?.useDashedBorders == true) {
              Modifier.voidDashedBorder(
                enabled = true,
                color = hmsSig.border,
                cornerRadius = hmsSig.controlCornerRadius,
                strokeWidth = hmsSig.borderWidth,
              )
            } else {
              Modifier
            },
          ),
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

  val dlgStyle = rememberSurfaceInterfaceStyle()
  val dlgRetro = dlgStyle.retroPaletteOrNull()
  val dlgSig = dlgStyle.signaturePaletteOrNull()
  val dlgChipShape = when {
    dlgRetro != null -> RoundedCornerShape(0.dp)
    dlgSig != null -> RoundedCornerShape(dlgSig.controlCornerRadius)
    else -> RoundedCornerShape(10.dp)
  }
  val dlgBorderWidth = if (dlgRetro != null) 1.5.dp else 1.dp

  AppAlertDialog(
    onDismissRequest = onDismissRequest,
    modifier = modifier.widthIn(max = 380.dp),
    properties = DialogProperties(usePlatformDefaultWidth = false),
    title = {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Timer,
          contentDescription = null,
          tint = if (remainingTime > 0) (dlgRetro?.primary ?: dlgSig?.primary ?: MaterialTheme.colorScheme.primary)
          else (dlgRetro?.muted ?: dlgSig?.muted ?: MaterialTheme.colorScheme.onSurfaceVariant),
          modifier = Modifier.size(22.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.timer_title),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = dlgRetro?.ink ?: dlgSig?.ink ?: MaterialTheme.colorScheme.onSurface,
          )
          if (stopTimeString != null) {
            Text(
              text = stringResource(R.string.sleep_timer_stops_at, stopTimeString),
              style = MaterialTheme.typography.bodySmall,
              color = dlgRetro?.primary ?: dlgSig?.primary ?: MaterialTheme.colorScheme.primary,
            )
          }
        }
        PlayerSheetCloseButton(onClick = onDismissRequest)
      }
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Active Timer Banner (if running)
        if (remainingTime > 0) {
          val bannerRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
          Surface(
            shape = if (bannerRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
            border = bannerRetro?.let { BorderStroke(1.5.dp, it.border) },
            color = bannerRetro?.surfaceAlt ?: MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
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

        // Quick Presets (even 4-column row + full-width centered End of track!)
        Column(
          horizontalAlignment = Alignment.Start,
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = stringResource(R.string.ui_quick_presets),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = dlgRetro?.muted ?: dlgSig?.muted ?: MaterialTheme.colorScheme.primary,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            sleepTimerPresets.forEach { presetMinutes ->
              val isPresetActive = remainingTime > 0 && kotlin.math.abs(remainingTime - presetMinutes * 60) < 30
              Surface(
                onClick = {
                  onTimeSelect(presetMinutes * 60, false)
                  onDismissRequest()
                },
                shape = dlgChipShape,
                color = when {
                  isPresetActive -> dlgRetro?.primary ?: dlgSig?.primary ?: MaterialTheme.colorScheme.primaryContainer
                  else -> dlgRetro?.surfaceAlt ?: dlgSig?.surfaceAlt ?: playerSheetSelectionColor(false)
                },
                contentColor = when {
                  isPresetActive -> dlgRetro?.onPrimary ?: dlgSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimaryContainer
                  else -> dlgRetro?.ink ?: dlgSig?.ink ?: MaterialTheme.colorScheme.onSurface
                },
                border = BorderStroke(
                  dlgBorderWidth,
                  if (isPresetActive) (dlgRetro?.border ?: dlgSig?.primary ?: MaterialTheme.colorScheme.primary)
                  else (dlgRetro?.border ?: dlgSig?.border ?: MaterialTheme.colorScheme.outlineVariant),
                ),
                modifier = Modifier.weight(1f),
              ) {
                Text(
                  text = stringResource(R.string.generic_minutes_short, presetMinutes),
                  style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                  textAlign = TextAlign.Center,
                  modifier = Modifier.padding(vertical = 8.dp),
                )
              }
            }
          }
          if (remainingTrackSeconds > 10) {
            Surface(
              onClick = {
                onTimeSelect(remainingTrackSeconds, true)
                onDismissRequest()
              },
              shape = dlgChipShape,
              color = dlgRetro?.surfaceAlt ?: dlgSig?.surfaceAlt ?: playerSheetSelectionColor(false),
              contentColor = dlgRetro?.ink ?: dlgSig?.ink ?: MaterialTheme.colorScheme.onSurface,
              border = BorderStroke(
                dlgBorderWidth,
                dlgRetro?.border ?: dlgSig?.border ?: MaterialTheme.colorScheme.outlineVariant,
              ),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text =
                  stringResource(R.string.sleep_timer_end_of_track) +
                    " (${DateUtils.formatElapsedTime(remainingTrackSeconds.toLong())})",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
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

        // Gentle Audio Fade-out Toggle & Duration Slider (no clipping!)
        Surface(
          shape = dlgChipShape,
          color = dlgRetro?.surfaceAlt ?: dlgSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.4f),
          border = when {
            dlgRetro != null -> BorderStroke(1.5.dp, dlgRetro.border)
            dlgSig != null && !dlgSig.useDashedBorders -> BorderStroke(dlgSig.borderWidth, dlgSig.border)
            else -> null
          },
          modifier =
            Modifier
              .fillMaxWidth()
              .softClayHighlight(dlgStyle, cornerRadius = dlgSig?.controlCornerRadius ?: 12.dp)
              .then(
                if (dlgSig?.useDashedBorders == true) {
                  Modifier.voidDashedBorder(
                    enabled = true,
                    color = dlgSig.border,
                    cornerRadius = dlgSig.controlCornerRadius,
                    strokeWidth = dlgSig.borderWidth,
                  )
                } else {
                  Modifier
                },
              ),
        ) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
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
              app.video.player.ui.components.IconSwitch(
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
