/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull

/**
 * Theme-aware colors for [androidx.compose.material3.SegmentedButton], used across all
 * Video/Audio-style segmented tab rows in the app (Recently Played, Media Library, Sort
 * Dialog, Ambient Sheet, About screen, Jellyfin auth selector).
 *
 * Design intent:
 * - No solid/grey pill for the selected segment. Instead a subtle tint of the current
 *   theme's accent color ([activeContainerAlpha]) is used as the selected background.
 * - Selected text/icons use the surface content color for contrast against the tint.
 * - Unselected segments are transparent and use the secondary surface content color.
 * - The outer border uses the theme's outline color at low opacity so it stays subtle
 *   across all dynamic themes (Aurora, Nord, Dracula, Catppuccin, etc.).
 */
@Composable
fun themedSegmentedButtonColors(
  activeContainerAlpha: Float = 0.22f,
  borderAlpha: Float = 0.35f,
): SegmentedButtonColors {
  val colorScheme = MaterialTheme.colorScheme
  val style = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  if (retro != null) {
    return SegmentedButtonDefaults.colors(
      activeContainerColor = retro.primary,
      activeContentColor = retro.onPrimary,
      activeBorderColor = retro.border,
      inactiveContainerColor = retro.surfaceAlt,
      inactiveContentColor = retro.ink,
      inactiveBorderColor = retro.border,
      disabledActiveContainerColor = retro.primary.copy(alpha = 0.45f),
      disabledActiveContentColor = retro.onPrimary.copy(alpha = 0.7f),
      disabledActiveBorderColor = retro.border.copy(alpha = 0.45f),
      disabledInactiveContainerColor = retro.surfaceAlt.copy(alpha = 0.5f),
      disabledInactiveContentColor = retro.muted,
      disabledInactiveBorderColor = retro.border.copy(alpha = 0.35f),
    )
  }
  if (sig != null) {
    return SegmentedButtonDefaults.colors(
      activeContainerColor = sig.primary.copy(alpha = if (sig.isDark) 0.24f else 0.18f),
      activeContentColor = if (sig.isDark) sig.primary else sig.ink,
      activeBorderColor = sig.primary,
      inactiveContainerColor = sig.surfaceAlt,
      inactiveContentColor = sig.muted,
      inactiveBorderColor = sig.border,
      disabledActiveContainerColor = sig.primary.copy(alpha = 0.12f),
      disabledActiveContentColor = sig.muted,
      disabledActiveBorderColor = sig.border.copy(alpha = 0.4f),
      disabledInactiveContainerColor = sig.surfaceAlt.copy(alpha = 0.5f),
      disabledInactiveContentColor = sig.muted.copy(alpha = 0.5f),
      disabledInactiveBorderColor = sig.border.copy(alpha = 0.3f),
    )
  }
  val activeContentColor = if (colorScheme.onSurface.luminance() > colorScheme.surface.luminance()) Color.White else Color.Black
  return SegmentedButtonDefaults.colors(
    activeContainerColor = colorScheme.primary.copy(alpha = activeContainerAlpha),
    activeContentColor = activeContentColor,
    activeBorderColor = colorScheme.primary.copy(alpha = 0.55f),
    inactiveContainerColor = Color.Transparent,
    inactiveContentColor = colorScheme.onSurfaceVariant,
    inactiveBorderColor = colorScheme.outline.copy(alpha = borderAlpha),
  )
}
