/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import app.video.player.ui.liquidglass.liquidGlassActive
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.preferences.PlayerButton
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LiquidPillButton
import app.video.player.ui.player.controls.components.LocalPlayerButtonScale
import app.video.player.ui.player.Panels
import app.video.player.ui.player.PlayerActivity
import app.video.player.ui.player.PlayerViewModel
import app.video.player.ui.player.Sheets
import app.video.player.ui.player.VideoAspect
import app.video.player.ui.player.controls.components.ControlsButton
import app.video.player.ui.player.controls.components.ControlsGroup
import app.video.player.ui.player.controls.components.fadingHorizontalScroll
import app.video.player.ui.player.controls.components.LocalBorderlessPlayerControls
import app.video.player.ui.player.controls.components.playerButtonBorderColor
import app.video.player.ui.player.controls.components.playerButtonContainerColor
import app.video.player.ui.player.controls.components.playerButtonContentColor
import app.video.player.ui.theme.spacing
import dev.vivvvek.seeker.Segment
import org.koin.compose.koinInject

@Composable
fun TopPlayerControlsPortrait(
  mediaTitle: String?,
  onBackPress: () -> Unit,
  onOpenSheet: (Sheets) -> Unit,
  viewModel: PlayerViewModel,
  hideTitle: Boolean = false,
) {
  PlayerButtonTheme {
    val playlistModeEnabled = viewModel.hasPlaylistSupport()
    val clickEvent = LocalPlayerButtonsClickEvent.current
    val titleHeight = playerTitleHeight(45.dp, MaterialTheme.typography.titleMedium.lineHeight)
    val playerPreferences = koinInject<app.video.player.preferences.PlayerPreferences>()
    val showFormatBadges by playerPreferences.showFormatBadges.collectAsState()

    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(top = MaterialTheme.spacing.medium),
    ) {
      val activeButtonStyle = LocalVideoPlayerButtonStyle.current
      val isDockActive = activeButtonStyle.usesClearCenterDock()
      val dockPalette = rememberVideoDockPalette(activeButtonStyle)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isDockActive) 8.dp else 0.dp),
      ) {
        ControlsGroup {
          val backSize = (if (isDockActive) 42.dp else 48.dp) * LocalPlayerButtonScale.current.coerceIn(0.7f, 1.4f)
          ControlsButton(
            icon = Icons.RoundedFilled.ArrowBack,
            onClick = onBackPress,
            color = if (isDockActive) dockPalette.ink else playerButtonContentColor(),
            modifier =
              Modifier
                .size(backSize)
                .then(if (isDockActive) Modifier.videoDockTopBackSurface(activeButtonStyle) else Modifier),
          )

          if (!hideTitle) {
            Column(
              modifier = Modifier.padding(start = 4.dp),
            ) {
              val enableLiquidGlass = liquidGlassActive()
              val isClearCenterDock = LocalVideoPlayerButtonStyle.current.usesClearCenterDock()

              if (isClearCenterDock) {
                val hasTitleBorder = videoDockTopTitleHasBorder(activeButtonStyle)
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier =
                    Modifier
                      .then(if (hasTitleBorder) Modifier.height(backSize) else Modifier.heightIn(min = titleHeight))
                      .videoDockTopTitleSurface(activeButtonStyle)
                      .clickable(
                        enabled = playlistModeEnabled,
                        onClick = {
                          clickEvent()
                          onOpenSheet(Sheets.Playlist)
                        },
                      )
                      .padding(horizontal = if (hasTitleBorder) 12.dp else 4.dp, vertical = 4.dp),
                ) {
                  androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalContentColor provides
                      if (hasTitleBorder) dockPalette.ink else Color.White,
                  ) {
                    AnimatedVideoTitleRow(
                      mediaTitle = mediaTitle,
                      playlistInfo = viewModel.getPlaylistInfo(),
                      playlistColor =
                        if (hasTitleBorder) dockPalette.mutedInk
                        else Color.White.copy(alpha = 0.72f),
                    )
                  }
                }
              } else if (enableLiquidGlass) {
                LiquidPillButton(
                  onClick = {
                    if (playlistModeEnabled) {
                      clickEvent()
                      onOpenSheet(Sheets.Playlist)
                    }
                  },
                  isInteractive = playlistModeEnabled,
                  height = titleHeight,
                  horizontalPadding = 14.dp,
                ) {
                  AnimatedVideoTitleRow(
                    mediaTitle = mediaTitle,
                    playlistInfo = viewModel.getPlaylistInfo(),
                    playlistColor = LocalContentColor.current.copy(alpha = 0.7f),
                  )
                }
              } else {
                val titleInteractionSource =
                  remember {
                    androidx.compose.foundation.interaction
                      .MutableInteractionSource()
                  }

                Surface(
                  shape = CircleShape,
                  color = if (LocalBorderlessPlayerControls.current) Color.Transparent else playerButtonContainerColor(),
                  contentColor = playerButtonContentColor(),
                  onClick = {
                    clickEvent()
                    onOpenSheet(Sheets.Playlist)
                  },
                  enabled = playlistModeEnabled,
                  border = if (LocalBorderlessPlayerControls.current) null else BorderStroke(1.dp, playerButtonBorderColor()),
                  modifier = Modifier.heightIn(min = titleHeight),
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.heightIn(min = titleHeight).padding(horizontal = 14.dp, vertical = 4.dp),
                  ) {
                    AnimatedVideoTitleRow(
                      mediaTitle = mediaTitle,
                      playlistInfo = viewModel.getPlaylistInfo(),
                      playlistColor = LocalContentColor.current.copy(alpha = 0.7f),
                    )
                  }
                }
              }
            }
          }
        }
      }
      if (!hideTitle && showFormatBadges) {
        app.video.player.ui.player.controls.components.PlaybackFormatBadgeRow(
          modifier = Modifier.padding(start = 14.dp, top = 4.dp),
          logoHeight = 16.dp,
        )
      } else if (hideTitle && showFormatBadges) {
        app.video.player.ui.player.controls.components.PlaybackFormatBadgeRow(
          modifier = Modifier.padding(start = 14.dp, top = 4.dp),
          logoHeight = 16.dp,
        )
      }
    }
  }
}

@Composable
fun BottomPlayerControlsPortrait(
  buttons: List<PlayerButton>,
  showVideoQualitySelector: Boolean,
  chapters: List<Segment>,
  currentChapter: Int?,
  isSpeedNonOne: Boolean,
  currentZoom: Float,
  aspect: VideoAspect,
  mediaTitle: String?,
  decoder: app.video.player.ui.player.Decoder,
  playbackSpeed: Float,
  onBackPress: () -> Unit,
  onOpenSheet: (Sheets) -> Unit,
  onOpenPanel: (Panels) -> Unit,
  viewModel: PlayerViewModel,
  activity: PlayerActivity,
  alignToEnd: Boolean = false,
  horizontalArrangement: Arrangement.Horizontal =
    Arrangement.spacedBy(
      MaterialTheme.spacing.medium,
      Alignment.CenterHorizontally,
    ),
  modifier: Modifier = Modifier,
) {
  PlayerButtonTheme {
    val enableLiquidGlass = liquidGlassActive()
    // fillMaxWidth hands the scroll content a minimum width, so a short row still centers.
    Row(
      modifier =
        modifier
          .fillMaxWidth()
          .fadingHorizontalScroll(
            rememberScrollState(),
            shadowRoom = if (enableLiquidGlass) PortraitActionShadowRoom else 0.dp,
          )
          .padding(horizontal = if (enableLiquidGlass) 8.dp else 0.dp),
      horizontalArrangement = if (alignToEnd) {
        Arrangement.spacedBy(MaterialTheme.spacing.small, Alignment.End)
      } else horizontalArrangement,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      buttons.forEach { button ->
        val renderButton: @Composable () -> Unit = {
          RenderPlayerButton(
            button = button,
            chapters = chapters,
            currentChapter = currentChapter,
            isPortrait = true,
            isSpeedNonOne = isSpeedNonOne,
            currentZoom = currentZoom,
            aspect = aspect,
            mediaTitle = mediaTitle,
            onBackPress = onBackPress,
            onOpenSheet = onOpenSheet,
            onOpenPanel = onOpenPanel,
            viewModel = viewModel,
            activity = activity,
            decoder = decoder,
            playbackSpeed = playbackSpeed,
            buttonSize = LandscapeActionSize * LocalPlayerButtonScale.current.coerceIn(0.7f, 1.4f),
          )
        }
        // Unbounded scroll width would stretch a long title pill across the whole row.
        if (button == PlayerButton.VIDEO_TITLE) Box(Modifier.widthIn(max = 220.dp)) { renderButton() } else renderButton()
      }
      if (showVideoQualitySelector) {
        ControlsButton(
          icon = Icons.RoundedFilled.Hd,
          onClick = { onOpenSheet(Sheets.VideoQuality) },
          title = stringResource(R.string.player_video_quality_button),
          modifier = Modifier.size(LandscapeActionSize * LocalPlayerButtonScale.current.coerceIn(0.7f, 1.4f)),
        )
      }
    }
  }
}
