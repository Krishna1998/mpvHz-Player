/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.SignatureTypographyStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.foundation.layout.RowScope
import app.video.player.ui.liquidglass.liquidGlassActive
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LiquidPillButton
import app.video.player.ui.player.PlayerViewModel
import app.video.player.ui.player.Sheets
import app.video.player.ui.player.controls.components.ControlsButton
import app.video.player.ui.player.controls.components.LocalPlayerButtonScale
import app.video.player.ui.player.controls.components.LocalBorderlessPlayerControls
import app.video.player.ui.player.controls.components.playerButtonBorderColor
import app.video.player.ui.player.controls.components.playerButtonContainerColor
import app.video.player.ui.player.controls.components.playerButtonContentColor
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.theme.spacing

@Composable
fun TopLeftPlayerControlsLandscape(
  mediaTitle: String?,
  onBackPress: () -> Unit,
  onOpenSheet: (Sheets) -> Unit,
  viewModel: PlayerViewModel,
  hideTitle: Boolean = false,
) {
  PlayerButtonTheme {
    val playlistModeEnabled = viewModel.hasPlaylistSupport()
    val clickEvent = LocalPlayerButtonsClickEvent.current
    val enableLiquidGlass = liquidGlassActive()
    val titleHeight = playerTitleHeight(45.dp, MaterialTheme.typography.titleMedium.lineHeight)
    val playerPreferences = org.koin.compose.koinInject<app.video.player.preferences.PlayerPreferences>()
    val showFormatBadges by playerPreferences.showFormatBadges.collectAsState()

    Column(
      modifier = Modifier.fillMaxWidth(),
    ) {
      val activeButtonStyle = LocalVideoPlayerButtonStyle.current
      val isDockActive = activeButtonStyle.usesClearCenterDock()
      val dockPalette = rememberVideoDockPalette(activeButtonStyle)
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (isDockActive) 8.dp else MaterialTheme.spacing.extraSmall),
      ) {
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.layout { measurable, constraints ->
              if (mediaTitle.isNullOrBlank() || constraints.maxWidth < 80.dp.roundToPx()) {
                layout(0, 0) {}
              } else {
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
              }
            },
          ) {
            val isClearCenterDock = LocalVideoPlayerButtonStyle.current.usesClearCenterDock()
            val titleSurfaceStyle = rememberSurfaceInterfaceStyle()
            val titleRetroPalette = titleSurfaceStyle.retroPaletteOrNull()
            val titleSigPalette = titleSurfaceStyle.signaturePaletteOrNull()
            val titleBorderScale = rememberSurfaceBorderScale()
            val useStyledSolidTitle = !isClearCenterDock && (titleRetroPalette != null || titleSigPalette != null)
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
            } else if (enableLiquidGlass && !useStyledSolidTitle) {
                LiquidPillButton(
                  onClick = {
                    if (playlistModeEnabled) {
                      clickEvent()
                      onOpenSheet(Sheets.Playlist)
                    }
                  },
                  isInteractive = playlistModeEnabled,
                  height = titleHeight,
                  horizontalPadding = MaterialTheme.spacing.medium,
                ) {
                  AnimatedVideoTitleRow(
                    mediaTitle = mediaTitle,
                    playlistInfo = viewModel.getPlaylistInfo(),
                    playlistColor = MaterialTheme.colorScheme.onSurface,
                  )
                }
              } else {
              val titleInteractionSource = remember { MutableInteractionSource() }
              val titleShape = when {
                titleRetroPalette != null -> RoundedCornerShape(0.dp)
                titleSigPalette != null -> RoundedCornerShape(titleSigPalette.controlCornerRadius)
                else -> CircleShape
              }
              val titleInk = titleRetroPalette?.ink ?: titleSigPalette?.ink ?: playerButtonContentColor()

              Box(
                modifier =
                  Modifier
                    .heightIn(min = titleHeight)
                    .then(
                      when {
                        LocalBorderlessPlayerControls.current -> Modifier
                        titleRetroPalette != null -> Modifier.retroHardShadow(titleSurfaceStyle, offset = 2.5.dp)
                        titleSigPalette?.hardShadowColor != null ->
                          Modifier.neoBrutalShadow(titleSurfaceStyle, offset = 2.5.dp, cornerRadius = titleSigPalette.controlCornerRadius)
                        else -> Modifier
                      },
                    )
                    .clip(titleShape)
                    .clickable(
                      interactionSource = titleInteractionSource,
                      indication = ripple(bounded = true),
                      enabled = playlistModeEnabled,
                      onClick = {
                        clickEvent()
                        onOpenSheet(Sheets.Playlist)
                      },
                    ),
              ) {
                Surface(
                  shape = titleShape,
                  color =
                    when {
                      LocalBorderlessPlayerControls.current -> Color.Transparent
                      titleRetroPalette != null -> titleRetroPalette.surfaceAlt.copy(alpha = 0.94f)
                      titleSigPalette != null -> titleSigPalette.surfaceAlt.copy(alpha = 0.94f)
                      else -> playerButtonContainerColor()
                    },
                  contentColor = titleInk,
                  tonalElevation = 0.dp,
                  shadowElevation = 0.dp,
                  border =
                    when {
                      LocalBorderlessPlayerControls.current -> null
                      titleRetroPalette != null -> BorderStroke(2.5.dp, titleRetroPalette.border)
                      titleSigPalette != null -> titleSigPalette.toBorderStroke(titleBorderScale)
                      else -> BorderStroke(1.dp, playerButtonBorderColor())
                    },
                  modifier =
                    if (!LocalBorderlessPlayerControls.current && titleSigPalette != null) {
                      Modifier.softClayHighlight(titleSurfaceStyle, cornerRadius = titleSigPalette.controlCornerRadius)
                    } else {
                      Modifier
                    },
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                      Modifier
                        .heightIn(min = titleHeight)
                        .padding(
                          horizontal = MaterialTheme.spacing.medium,
                          vertical = 4.dp,
                        ),
                  ) {
                    AnimatedVideoTitleRow(
                      mediaTitle = mediaTitle,
                      playlistInfo = viewModel.getPlaylistInfo(),
                      playlistColor = titleInk,
                    )
                  }
                }
              }
            }
            if (showFormatBadges) {
              app.video.player.ui.player.controls.components.PlaybackFormatBadgeRow(logoHeight = 16.dp)
            }
          }
        } else if (showFormatBadges) {
          app.video.player.ui.player.controls.components.PlaybackFormatBadgeRow(logoHeight = 16.dp)
        }
      }

    }
  }
}

@Composable
internal fun RowScope.AnimatedVideoTitleRow(
  mediaTitle: String?,
  playlistInfo: String?,
  playlistColor: Color,
) {
  val reduceMotion = app.video.player.ui.theme.AppMotion.playerReducedMotion()
  val titleStyle = rememberSurfaceInterfaceStyle()
  val titleRetro = titleStyle.retroPaletteOrNull()
  val titleSig = titleStyle.signaturePaletteOrNull()
  val titleDashed = titleSig?.takeIf { it.useDashedBorders }
  val titleBorderScale = rememberSurfaceBorderScale()
  val titleFontFamily = when {
    titleRetro != null -> androidx.compose.ui.text.font.FontFamily.Monospace
    titleSig?.typographyStyle == SignatureTypographyStyle.Mono -> androidx.compose.ui.text.font.FontFamily.Monospace
    titleSig?.typographyStyle == SignatureTypographyStyle.Serif -> androidx.compose.ui.text.font.FontFamily.Serif
    else -> null
  }
  val displayTitle = remember(mediaTitle) { cleanDisplayVideoTitle(mediaTitle.orEmpty()) }
  val visiblePlaylistInfo = remember(playlistInfo) {
    playlistInfo?.trim()?.takeIf { it.isNotEmpty() && it != "1/1" }
  }
  AnimatedContent(
    targetState = displayTitle to visiblePlaylistInfo,
    contentKey = { it.first },
    transitionSpec = {
      if (reduceMotion) {
        EnterTransition.None togetherWith ExitTransition.None
      } else {
        (fadeIn(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
          slideInVertically(animationSpec = tween(260, easing = FastOutSlowInEasing)) { h -> (h * 0.3f).toInt() })
          .togetherWith(
            fadeOut(animationSpec = tween(160, easing = FastOutSlowInEasing)) +
              slideOutVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)) { h -> -(h * 0.3f).toInt() },
          )
      }
    },
    label = "videoTitleTransition",
    modifier = Modifier.weight(1f, fill = false),
  ) { (titleText, infoText) ->
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Text(
        titleText,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.titleMedium.let { if (titleFontFamily != null) it.copy(fontFamily = titleFontFamily) else it },
        modifier = Modifier.weight(1f, fill = false).playerTitleMarquee(),
      )
      infoText?.let { info ->
        val chipCorner = when {
          titleRetro != null -> 0.dp
          titleSig != null -> (titleSig.controlCornerRadius * 0.55f).coerceAtLeast(2.dp)
          else -> 6.dp
        }
        val chipShape = RoundedCornerShape(chipCorner)
        val chipBg =
          titleRetro?.surfaceHighest
            ?: titleSig?.surfaceAlt
            ?: playlistColor.copy(alpha = 0.16f)
        val chipBorderColor = when {
          titleRetro != null -> titleRetro.border
          titleSig != null -> titleSig.border.copy(
            alpha = if (titleSig.borderRespectsScale) (titleSig.border.alpha * titleBorderScale).coerceIn(0f, 1f) else titleSig.border.alpha,
          )
          else -> playlistColor.copy(alpha = 0.32f)
        }
        Box(
          modifier = Modifier
            .clip(chipShape)
            .background(chipBg, chipShape)
            .then(
              when {
                titleRetro != null -> Modifier.border(1.dp, chipBorderColor, chipShape)
                titleDashed != null -> Modifier.voidDashedBorder(
                  enabled = true,
                  color = chipBorderColor,
                  cornerRadius = chipCorner,
                  strokeWidth = 0.8.dp,
                  dashLength = 2.5.dp,
                  gapLength = 2.dp,
                )
                titleSig != null && (!titleSig.borderRespectsScale || titleBorderScale > 0f) ->
                  Modifier.border(0.9.dp, chipBorderColor, chipShape)
                else -> Modifier.border(0.75.dp, chipBorderColor, chipShape)
              },
            )
            .padding(horizontal = 6.dp, vertical = 1.5.dp),
        ) {
          Text(
            info,
            maxLines = 1,
            overflow = TextOverflow.Visible,
            style = MaterialTheme.typography.labelSmall.let {
              if (titleFontFamily != null) it.copy(fontFamily = titleFontFamily, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
              else it.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            },
            color = titleRetro?.ink ?: titleSig?.ink ?: playlistColor,
          )
        }
      }
    }
  }
}
