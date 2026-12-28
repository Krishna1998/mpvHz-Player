/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.preferences.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.preferences.PlayerButton
import app.video.player.preferences.getPlayerButtonLabel
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.player.controls.components.AbLoopIcon

/**
 * A simple "Quick Settings" style chip for a player button.
 * Renders text or icons based on the button type.
 */
@Composable
fun PlayerButtonChip(
  button: PlayerButton,
  enabled: Boolean,
  onClick: (() -> Unit)? = null,
  badgeIcon: AppIcon? = null,
  badgeColor: Color? = null,
) {
  val label = getPlayerButtonLabel(button) // Kept for accessibility
  val chipRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()

  Box(
    modifier = Modifier.padding(4.dp), // Padding for the badge
  ) {
    Card(
      modifier = Modifier, // Let the card wrap its content
      shape = if (chipRetro != null) RoundedCornerShape(0.dp) else MaterialTheme.shapes.medium,
      border = chipRetro?.let { BorderStroke(1.5.dp, it.border) },
      elevation = CardDefaults.cardElevation(defaultElevation = if (chipRetro != null || !enabled) 0.dp else 1.dp),
      colors =
        CardDefaults.cardColors(
          containerColor =
            when {
              chipRetro != null && enabled -> chipRetro.surfaceAlt
              chipRetro != null -> chipRetro.surface
              enabled -> MaterialTheme.colorScheme.surfaceVariant
              else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            },
          contentColor =
            if (enabled) {
              MaterialTheme.colorScheme.onSurfaceVariant
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
            },
        ),
      onClick = { onClick?.invoke() },
      enabled = enabled && onClick != null,
    ) {
      // Use a Box to center content and set size constraints
      Box(
        modifier =
          Modifier
            .defaultMinSize(minWidth = 56.dp, minHeight = 56.dp) // Smaller min size
            .padding(horizontal = 12.dp, vertical = 8.dp),
        // Padding inside the card
        contentAlignment = Alignment.Center,
      ) {
        when (button) {
          PlayerButton.VIDEO_TITLE -> {
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(app.video.player.R.string.ui_video_title),
              // TODO: strings
              fontSize = 15.sp, // Increased font size
              textAlign = TextAlign.Center,
              lineHeight = 14.sp,
            )
          }
          PlayerButton.CURRENT_CHAPTER -> {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.Center,
            ) {
              Icon(
                imageVector = button.icon,
                contentDescription = label,
                modifier = Modifier.size(24.dp),
              )
              Text(
                text =
                  androidx.compose.ui.res
                    .stringResource(app.video.player.R.string.ui_1_06_chapter_1),
                // TODO: strings
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                lineHeight = 14.sp,
                modifier = Modifier.padding(start = 8.dp),
              )
            }
          }
          PlayerButton.AB_LOOP -> {
            AbLoopIcon(
              modifier = Modifier.size(36.dp),
            )
          }
          else -> {
            // Default: Icon only
            Icon(
              imageVector = button.icon,
              contentDescription = label,
              modifier =
                Modifier.size(24.dp).then(
                  if (button == PlayerButton.VERTICAL_FLIP) Modifier.rotate(90f) else Modifier,
                ),
            )
          }
        }
      }
    }

    // Badge Icon Overlay
    if (badgeIcon != null && badgeColor != null) {
      Icon(
        imageVector = badgeIcon,
        contentDescription = null, // Decorative
        tint = badgeColor,
        modifier =
          Modifier
            .size(20.dp)
            .align(Alignment.BottomEnd)
            .background(
              chipRetro?.surface ?: MaterialTheme.colorScheme.surface,
              if (chipRetro != null) RoundedCornerShape(0.dp) else CircleShape,
            ),
      )
    }
  }
}
