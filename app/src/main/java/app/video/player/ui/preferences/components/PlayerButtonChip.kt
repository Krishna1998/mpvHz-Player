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
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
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
  val style = rememberSurfaceInterfaceStyle()
  val chipRetro = style.retroPaletteOrNull()
  val chipSig = style.signaturePaletteOrNull()
  val borderScale = rememberSurfaceBorderScale()
  val chipCorner = when {
    chipRetro != null -> 0.dp
    chipSig != null -> chipSig.controlCornerRadius
    else -> 12.dp
  }
  val chipShape = if (chipRetro != null || chipSig != null) RoundedCornerShape(chipCorner) else MaterialTheme.shapes.medium
  val dashedSig = chipSig?.takeIf { it.useDashedBorders }
  val chipBorder = when {
    dashedSig != null -> null
    chipRetro != null -> BorderStroke(1.5.dp, chipRetro.border)
    chipSig != null -> chipSig.toBorderStroke(borderScale)
    enabled -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    else -> null
  }
  val previewOnly = onClick == null

  Box(
    modifier = Modifier.padding(if (previewOnly) 2.dp else 4.dp), // Tighter spacing in overview rows
  ) {
    Card(
      modifier = Modifier.voidDashedBorder(
        enabled = dashedSig != null,
        color = dashedSig?.border ?: MaterialTheme.colorScheme.outlineVariant,
        cornerRadius = chipCorner,
        strokeWidth = dashedSig?.borderWidth ?: 1.dp,
      ),
      shape = chipShape,
      border = chipBorder,
      elevation = CardDefaults.cardElevation(defaultElevation = if (chipRetro != null || chipSig != null || !enabled || previewOnly) 0.dp else 1.dp),
      colors =
        CardDefaults.cardColors(
          containerColor =
            when {
              chipRetro != null && enabled -> chipRetro.surfaceAlt
              chipRetro != null -> chipRetro.surface
              chipSig != null && enabled -> chipSig.surfaceAlt
              chipSig != null -> chipSig.surface
              enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
              else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            },
          contentColor =
            when {
              !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
              chipRetro != null -> chipRetro.ink
              chipSig != null -> chipSig.ink
              else -> MaterialTheme.colorScheme.onSurface
            },
          disabledContainerColor =
            when {
              chipRetro != null && enabled -> chipRetro.surfaceAlt
              chipRetro != null -> chipRetro.surface
              chipSig != null && enabled -> chipSig.surfaceAlt
              chipSig != null -> chipSig.surface
              enabled -> MaterialTheme.colorScheme.surfaceContainerHigh
              else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            },
          disabledContentColor =
            when {
              !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
              chipRetro != null -> chipRetro.ink
              chipSig != null -> chipSig.ink
              else -> MaterialTheme.colorScheme.onSurface
            },
        ),
      onClick = { onClick?.invoke() },
      enabled = enabled && onClick != null,
    ) {
      // Use a Box to center content and set size constraints
      Box(
        modifier =
          Modifier
            .defaultMinSize(
              minWidth = if (previewOnly) 48.dp else 56.dp,
              minHeight = if (previewOnly) 48.dp else 56.dp,
            )
            .padding(horizontal = if (previewOnly) 8.dp else 12.dp, vertical = 8.dp),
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
