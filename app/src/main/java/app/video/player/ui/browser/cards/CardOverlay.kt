/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.AppShapeScale
import app.video.player.ui.theme.retroPaletteOrNull

private val CardOverlayBorderBrush =
  Brush.verticalGradient(
    listOf(
      Color.White.copy(alpha = 0.25f),
      Color.White.copy(alpha = 0.08f),
    ),
  )

@Composable
internal fun Modifier.cardOverlay(
  shape: Shape = AppShapeScale.small,
  containerColor: Color = Color.Black.copy(alpha = 0.62f),
): Modifier {
  val retroPalette = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  if (retroPalette != null) {
    val retroShape = RoundedCornerShape(0.dp)
    val effectiveBg = if (containerColor.alpha >= 0.95f) containerColor else retroPalette.surfaceAlt
    return this
      .clip(retroShape)
      .background(effectiveBg)
      .border(width = 1.5.dp, color = retroPalette.border, shape = retroShape)
  }
  return (if (containerColor.alpha >= 1f) shadow(elevation = 3.dp, shape = shape, clip = false) else this)
    .clip(shape)
    .background(containerColor)
    .border(
      width = 0.75.dp,
      brush = CardOverlayBorderBrush,
      shape = shape,
    )
}
