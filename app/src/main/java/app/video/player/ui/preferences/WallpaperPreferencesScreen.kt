/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.preferences

import app.video.player.ui.theme.wallpaperAwareBackgroundColor
import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.rememberLowEndDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.R
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.ui.components.AppSlider
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.preferences.ExpressivePreferenceGroup
import app.video.player.ui.preferences.ExpressivePreferenceTile
import app.video.player.ui.preferences.PreferenceCard
import app.video.player.ui.preferences.PreferenceDivider
import app.video.player.ui.preferences.PreferenceSectionHeader
import app.video.player.ui.preferences.PreferenceSectionPosition
import app.video.player.ui.preferences.SettingsTopAppBar
import app.video.player.ui.preferences.components.RestartRequiredDialog
import app.video.player.ui.theme.WallpaperPreset
import app.video.player.ui.theme.WallpaperScaleMode
import app.video.player.ui.theme.saveWallpaperCopy
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.popSafely
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt

@Serializable
object WallpaperPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = koinInject<AppearancePreferences>()

    val wallpaperUri by preferences.customWallpaperUri.collectAsState()
    val wallpaperBlur by preferences.customWallpaperBlur.collectAsState()
    val wallpaperAlpha by preferences.customWallpaperAlpha.collectAsState()
    val wallpaperScaleMode by preferences.customWallpaperScaleMode.collectAsState()
    val dailyWallpaperSource by preferences.dailyWallpaperSource.collectAsState()
    val dailyWallpaperCategory by preferences.dailyWallpaperCategory.collectAsState()
    val dailyWallpaperCredit by preferences.dailyWallpaperCredit.collectAsState()
    val dailyWallpaperLastDate by preferences.dailyWallpaperLastDate.collectAsState()
    var isRefreshingDailyWallpaper by remember { mutableStateOf(false) }

    var showRestartDialog by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
      if (uri != null) {
        scope.launch {
          val savedPath = saveWallpaperCopy(context, uri.toString())
          preferences.customWallpaperUri.set(savedPath)
          showRestartDialog = true
        }
      }
    }

    if (showRestartDialog) {
      RestartRequiredDialog(
        title = stringResource(R.string.pref_appearance_interface_restart_title),
        message = stringResource(R.string.pref_appearance_interface_restart_message),
        confirmLabel = stringResource(R.string.pref_appearance_ui_scale_restart_now),
        onDismiss = { showRestartDialog = false },
        onConfirm = {
          showRestartDialog = false
          (context as? Activity)?.recreate()
        },
      )
    }

    SettingsScaffold(
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_appearance_custom_wallpaper_title),
          onBack = { backstack.popSafely() },
        )
      },
    ) { innerPadding ->
      ProvideExpressivePreferenceLocals {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding),
          contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        ) {
        // 1. Presets Selector Section
        item {
          PreferenceSectionHeader(
            position = PreferenceSectionPosition.First,
            title = stringResource(R.string.wallpaper_presets_label),
          )
        }

        item {
          PreferenceCard {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Text(
                text = "Choose an atmospheric backdrop or upload your own image:",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )

              LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                // Preset Items
                items(WallpaperPreset.entries) { preset ->
                  val isSelected = if (preset == WallpaperPreset.None) {
                    wallpaperUri.isBlank() || wallpaperUri == "preset:none"
                  } else {
                    wallpaperUri == "preset:${preset.id}"
                  }

                  Surface(
                    modifier = Modifier
                      .size(width = 104.dp, height = 136.dp)
                      .clip(RoundedCornerShape(18.dp))
                      .clickable {
                        val target = if (preset == WallpaperPreset.None) "" else "preset:${preset.id}"
                        if (target != wallpaperUri) {
                          preferences.customWallpaperUri.set(target)
                          showRestartDialog = true
                        }
                      },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                      if (isSelected) 2.dp else 1.dp,
                      if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                  ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                      if (preset.gradientColors.isNotEmpty()) {
                        Box(
                          modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(preset.gradientColors)),
                        )
                      } else {
                        Box(
                          modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                          contentAlignment = Alignment.Center,
                        ) {
                          Text("🚫", fontSize = 24.sp)
                        }
                      }

                      if (isSelected) {
                        Surface(
                          modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(22.dp),
                          shape = CircleShape,
                          color = MaterialTheme.colorScheme.primary,
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(
                              imageVector = Icons.RoundedFilled.Check,
                              contentDescription = null,
                              tint = MaterialTheme.colorScheme.onPrimary,
                              modifier = Modifier.size(14.dp),
                            )
                          }
                        }
                      }

                      Box(
                        modifier = Modifier
                          .align(Alignment.BottomCenter)
                          .fillMaxWidth()
                          .background(
                            Brush.verticalGradient(
                              colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            ),
                          ),
                      ) {
                        Text(
                          text = preset.displayName,
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                          color = Color.White,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                          modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                        )
                      }
                    }
                  }
                }

                // Custom Image Tile
                item {
                  val isCustomActive = wallpaperUri.isNotBlank() && !wallpaperUri.startsWith("preset:")
                  Surface(
                    modifier = Modifier
                      .size(width = 104.dp, height = 136.dp)
                      .clip(RoundedCornerShape(18.dp))
                      .clickable { imagePicker.launch("image/*") },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(
                      if (isCustomActive) 2.dp else 1.dp,
                      if (isCustomActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                  ) {
                    Box(
                      modifier = Modifier.fillMaxSize(),
                      contentAlignment = Alignment.Center,
                    ) {
                      Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        Text("📁", fontSize = 24.sp)
                        Text(
                          text = stringResource(R.string.wallpaper_preset_custom),
                          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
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

        // 1b. Daily Online Wallpaper (Free, no API key — Bing Daily & Random Picsum)
        item {
          val lowEndWp = rememberLowEndDevice()
          val reduceMotionWp = AppMotion.shouldReduceMotion()
          PreferenceCard {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Text(
                text = stringResource(R.string.pref_daily_wallpaper_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(
                text = if (dailyWallpaperSource != app.video.player.preferences.DailyWallpaperSource.Off && dailyWallpaperCredit.isNotBlank()) {
                  if (dailyWallpaperLastDate.isNotBlank()) "$dailyWallpaperCredit • $dailyWallpaperLastDate" else dailyWallpaperCredit
                } else {
                  stringResource(R.string.pref_daily_wallpaper_summary)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                app.video.player.preferences.DailyWallpaperSource.entries.forEach { src ->
                  val isSelected = dailyWallpaperSource == src
                  val srcBg by animateColorAsState(
                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                    animationSpec = if (lowEndWp || reduceMotionWp) snap() else tween(180),
                    label = "dailyWpSrcBg",
                  )
                  Surface(
                    onClick = {
                      preferences.dailyWallpaperSource.set(src)
                      if (src != app.video.player.preferences.DailyWallpaperSource.Off) {
                        isRefreshingDailyWallpaper = true
                        scope.launch {
                          val res = app.video.player.ui.theme.DailyWallpaperHelper.refreshIfNeeded(
                            context = context,
                            preferences = preferences,
                            force = true,
                          )
                          isRefreshingDailyWallpaper = false
                          if (res.isSuccess) {
                            android.widget.Toast.makeText(context, "Wallpaper updated!", android.widget.Toast.LENGTH_SHORT).show()
                          } else {
                            val err = res.exceptionOrNull()?.message ?: "Check internet."
                            android.widget.Toast.makeText(context, "Wallpaper error: $err", android.widget.Toast.LENGTH_LONG).show()
                          }
                        }
                      }
                    },
                    shape = CircleShape,
                    color = srcBg,
                    modifier = Modifier.weight(1f),
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                    ) {
                      Text(
                        text = stringResource(src.titleRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
              if (dailyWallpaperSource != app.video.player.preferences.DailyWallpaperSource.Off) {
                Text(
                  text = stringResource(R.string.pref_daily_wallpaper_category_title),
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.SemiBold,
                )
                LazyRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  items(app.video.player.preferences.DailyWallpaperCategory.entries) { cat ->
                    val isCatSelected = dailyWallpaperCategory == cat
                    Surface(
                      onClick = {
                        preferences.dailyWallpaperCategory.set(cat)
                        isRefreshingDailyWallpaper = true
                        scope.launch {
                          val res = app.video.player.ui.theme.DailyWallpaperHelper.refreshIfNeeded(
                            context = context,
                            preferences = preferences,
                            force = true,
                          )
                          isRefreshingDailyWallpaper = false
                          if (res.isSuccess) {
                            android.widget.Toast.makeText(context, "Wallpaper updated!", android.widget.Toast.LENGTH_SHORT).show()
                          } else {
                            val err = res.exceptionOrNull()?.message ?: "Check internet."
                            android.widget.Toast.makeText(context, "Wallpaper error: $err", android.widget.Toast.LENGTH_LONG).show()
                          }
                        }
                      },
                      shape = CircleShape,
                      color = if (isCatSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    ) {
                      Text(
                        text = stringResource(cat.titleRes),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isCatSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isCatSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                      )
                    }
                  }
                }
                androidx.compose.material3.OutlinedButton(
                  enabled = !isRefreshingDailyWallpaper,
                  onClick = {
                    isRefreshingDailyWallpaper = true
                    scope.launch {
                      val res = app.video.player.ui.theme.DailyWallpaperHelper.refreshIfNeeded(
                        context = context,
                        preferences = preferences,
                        force = true,
                      )
                      isRefreshingDailyWallpaper = false
                      if (res.isSuccess) {
                        android.widget.Toast.makeText(context, "Wallpaper updated!", android.widget.Toast.LENGTH_SHORT).show()
                      } else {
                        val err = res.exceptionOrNull()?.message ?: "Check internet."
                        android.widget.Toast.makeText(context, "Wallpaper error: $err", android.widget.Toast.LENGTH_LONG).show()
                      }
                    }
                  },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = if (isRefreshingDailyWallpaper) "Updating..." else stringResource(R.string.pref_daily_wallpaper_refresh),
                  )
                }
              }
            }
          }
        }

        // 2. Adjustments & Tuning (Active when any wallpaper is chosen)
        val isAnyWallpaperChosen = wallpaperUri.isNotBlank() && wallpaperUri != "preset:none"
        if (isAnyWallpaperChosen) {
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = stringResource(R.string.pref_appearance_custom_wallpaper_crop_title),
            )
          }

          item {
            ExpressivePreferenceGroup {
              val itemCount = 3

              // Blur Slider
              ExpressivePreferenceTile(index = 0, itemCount = itemCount) {
                Column(modifier = Modifier.padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = stringResource(R.string.pref_appearance_custom_wallpaper_blur),
                      style = MaterialTheme.typography.titleMedium,
                      modifier = Modifier.weight(1f),
                    )
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                      Text(
                        text = "${wallpaperBlur.roundToInt()} dp",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                  }
                  AppSlider(
                    value = wallpaperBlur,
                    onValueChange = { preferences.customWallpaperBlur.set(it) },
                    valueRange = 0f..25f,
                    modifier = Modifier.padding(top = 8.dp),
                  )
                }
              }

              // Dimming / Darkness (Transparency)
              ExpressivePreferenceTile(index = 1, itemCount = itemCount) {
                Column(modifier = Modifier.padding(16.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "Wallpaper brightness / opacity",
                      style = MaterialTheme.typography.titleMedium,
                      modifier = Modifier.weight(1f),
                    )
                    Surface(
                      shape = RoundedCornerShape(8.dp),
                      color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                      Text(
                        text = "${(wallpaperAlpha * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                      )
                    }
                  }
                  AppSlider(
                    value = wallpaperAlpha,
                    onValueChange = { preferences.customWallpaperAlpha.set(it) },
                    valueRange = 0.2f..1f,
                    modifier = Modifier.padding(top = 8.dp),
                  )
                }
              }

              // Scale Mode (Fit / Fill)
              ExpressivePreferenceTile(index = 2, itemCount = itemCount) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Text(
                    text = "Scale mode",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                  )

                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = if (wallpaperScaleMode == WallpaperScaleMode.Fill) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                      modifier = Modifier.clickable { preferences.customWallpaperScaleMode.set(WallpaperScaleMode.Fill) },
                    ) {
                      Text(
                        text = stringResource(R.string.pref_appearance_custom_wallpaper_fill),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (wallpaperScaleMode == WallpaperScaleMode.Fill) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                      )
                    }

                    Surface(
                      shape = RoundedCornerShape(12.dp),
                      color = if (wallpaperScaleMode == WallpaperScaleMode.Fit) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
                      modifier = Modifier.clickable { preferences.customWallpaperScaleMode.set(WallpaperScaleMode.Fit) },
                    ) {
                      Text(
                        text = stringResource(R.string.pref_appearance_custom_wallpaper_fit),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (wallpaperScaleMode == WallpaperScaleMode.Fit) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
  }
}

