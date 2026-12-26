/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import app.video.player.preferences.AppearancePreferences
import app.video.player.ui.theme.DarkMode
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.ui.browser.NavigationGlassSurface
import app.video.player.ui.browser.navigationGlassRim
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.drawShapeTint
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.appPressFeedback
import app.video.player.ui.utils.rememberAppHaptics
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import dev.chrisbanes.haze.HazeState
import org.koin.compose.koinInject

/**
 * Circular floating search button matching the fluid glass aesthetics of the floating navigation pill.
 */
@Composable
fun FloatingSearchButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  hazeBackdrop: HazeState? = null,
  kyantBackdrop: Backdrop? = null,
  liquidGlassEnabled: Boolean = false,
  glowStrength: Float = 0f,
  size: Dp = 52.dp,
) {
  val haptics = rememberAppHaptics()
  val preferences = koinInject<AppearancePreferences>()
  val interfaceStyle by preferences.surfaceInterfaceStyle.collectAsState()
  val darkMode by preferences.darkMode.collectAsState()
  val systemDark = isSystemInDarkTheme()
  val isDark = when (darkMode) {
    DarkMode.System -> systemDark
    DarkMode.Dark -> true
    DarkMode.Light -> false
  }
  val wallpaperActive = LocalAppWallpaperActive.current
  val borderScale = rememberSurfaceBorderScale()
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val glassSettings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val interactionSource = remember { MutableInteractionSource() }

  Box(
    modifier =
      modifier
        .size(size)
        .tvFocusHighlight(CircleShape, focusedScale = 1.08f)
        .appPressFeedback(interactionSource, reduceMotion = reducedMotion)
        .clip(CircleShape)
        .clickable(
          role = Role.Button,
          interactionSource = interactionSource,
          indication = ripple(bounded = true, radius = size / 2),
        ) {
          haptics.selection(true)
          onClick()
        },
    contentAlignment = Alignment.Center,
  ) {
    if (!interfaceStyle.usesBlurBackdrop) {
      val styledBg = interfaceStyle.styledSolidBackground(isDark, surfaceColor, wallpaperActive)
      val styledBorder = interfaceStyle.styledBorderStroke(isDark, borderScale)
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .clip(CircleShape)
            .background(styledBg, CircleShape)
            .then(if (styledBorder != null) Modifier.border(styledBorder, CircleShape) else Modifier),
      )
    } else if (liquidGlassEnabled && kyantBackdrop != null) {
      val tint = if (isSatin) {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (wallpaperActive) 0.56f else 0.74f)
      } else {
        surfaceColor.copy(alpha = 0.34f)
      }
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .drawBackdrop(
              backdrop = kyantBackdrop,
              shape = { CircleShape },
              effects = {
                liquidGlassEffects(
                  glassSettings,
                  if (isSatin) 24.dp.toPx() else 8.dp.toPx(),
                  24.dp.toPx(),
                  24.dp.toPx(),
                  vibrant = !isSatin,
                  refractionEnabled = !reducedMotion,
                )
              },
              highlight = {
                glassSettings.highlight(Highlight.Ambient.copy(alpha = if (isSatin) 0.14f else 0.58f * glowStrength))
              },
              shadow = {
                Shadow(
                  radius = if (isSatin) 4.dp else 8.dp,
                  color = Color.Black.copy(alpha = (if (isSatin) 0.08f else 0.14f) * glowStrength),
                )
              },
              onDrawSurface = {
                drawShapeTint(CircleShape, glassSettings.surfaceColor(tint))
              },
            )
            .then(
              if (isSatin) {
                if (borderScale > 0f) Modifier.border(0.75.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.14f * borderScale), CircleShape) else Modifier
              } else {
                Modifier.navigationGlassRim(glowStrength * glassSettings.highlightStrength.coerceAtMost(1f), CircleShape, 0f)
              },
            ),
      )
    } else {
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .clip(CircleShape),
      ) {
        NavigationGlassSurface(
          backdrop = hazeBackdrop,
          surfaceColor = surfaceColor,
          glowStrength = if (isSatin) 0f else glowStrength,
          modifier = Modifier.matchParentSize(),
          shape = CircleShape,
          connectionProgress = 0f,
        )
      }
    }

    val iconSize = (22.dp * (size / 48.dp)).coerceIn(22.dp, 28.dp)
    Icon(
      imageVector = Icons.RoundedFilled.Search,
      contentDescription = stringResource(R.string.settings_search_title),
      tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
      modifier = Modifier.size(iconSize),
    )
  }
}

