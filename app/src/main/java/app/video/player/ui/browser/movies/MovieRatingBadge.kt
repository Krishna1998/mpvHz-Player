/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.movies

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.voidDashedBorder
import java.util.Locale

private val ImdbYellow = Color(0xFFF5C518)
private val ImdbInk = Color(0xFF111111)
private val TmdbCyan = Color(0xFF01B4E4)
private val TmdbInk = Color(0xFF032541)

@Composable
internal fun MovieRatingBadge(
  imdbRating: Double?,
  tmdbRating: Double?,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
  onPoster: Boolean = false,
) {
  val isImdb = imdbRating != null && imdbRating > 0.0
  val score = if (isImdb) imdbRating else tmdbRating?.takeIf { it > 0.0 } ?: return

  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val useDashed = sig?.useDashedBorders == true

  val tagLabel = if (isImdb) "IMDb" else "TMDB"
  val tagBg = if (isImdb) ImdbYellow else TmdbCyan
  val tagInk = if (isImdb) ImdbInk else TmdbInk

  val corner = when {
    retro != null -> 0.dp
    sig != null -> (sig.controlCornerRadius * 0.45f).coerceIn(2.dp, if (compact) 4.dp else 7.dp)
    compact -> 4.dp
    else -> 7.dp
  }
  val shape = RoundedCornerShape(corner)
  val borderColor = when {
    retro != null -> retro.border
    sig != null -> sig.border
    onPoster -> tagBg.copy(alpha = 0.72f)
    else -> tagBg.copy(alpha = 0.65f)
  }
  val borderStroke = when {
    useDashed -> null
    retro != null -> BorderStroke(1.5.dp, borderColor)
    sig != null -> BorderStroke(sig.borderWidth.coerceAtMost(1.5.dp), borderColor)
    else -> BorderStroke(0.9.dp, borderColor)
  }

  val valueBg = when {
    retro != null -> retro.surfaceAlt
    onPoster -> Color.Black.copy(alpha = 0.84f)
    sig != null -> sig.surfaceAlt
    else -> MaterialTheme.colorScheme.surfaceContainerHigh
  }
  val valueInk = when {
    retro != null -> retro.ink
    onPoster -> Color.White
    sig != null -> sig.ink
    else -> MaterialTheme.colorScheme.onSurface
  }
  val height = if (compact) 18.dp else 24.dp
  val scoreText = String.format(Locale.US, "%.1f", score)
  val noPadding = PlatformTextStyle(includeFontPadding = false)

  Surface(
    shape = shape,
    color = valueBg,
    border = borderStroke,
    modifier = modifier
      .height(height)
      .then(
        if (useDashed) {
          Modifier.voidDashedBorder(
            enabled = true,
            color = borderColor,
            cornerRadius = corner,
            strokeWidth = 1.dp,
          )
        } else {
          Modifier
        },
      )
      .then(
        when {
          retro != null -> Modifier.retroHardShadow(style, offset = if (compact) 1.dp else 1.5.dp)
          sig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(style, offset = if (compact) 1.dp else 1.5.dp, cornerRadius = corner)
          else -> Modifier
        },
      ),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .background(tagBg)
          .padding(horizontal = if (compact) 4.dp else 6.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = tagLabel,
          style = TextStyle(
            fontSize = if (compact) 8.sp else 10.sp,
            lineHeight = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.2).sp,
            platformStyle = noPadding,
          ),
          color = tagInk,
          maxLines = 1,
          softWrap = false,
        )
      }

      Row(
        modifier = Modifier
          .fillMaxHeight()
          .padding(horizontal = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 2.5.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Star,
          contentDescription = null,
          tint = tagBg,
          modifier = Modifier.size(if (compact) 9.dp else 11.dp),
        )
        Text(
          text = scoreText,
          style = TextStyle(
            fontSize = if (compact) 9.sp else 11.sp,
            lineHeight = if (compact) 10.sp else 12.sp,
            fontWeight = FontWeight.ExtraBold,
            platformStyle = noPadding,
          ),
          color = valueInk,
          maxLines = 1,
          softWrap = false,
        )
        if (!compact) {
          Text(
            text = "/10",
            style = TextStyle(
              fontSize = 8.5.sp,
              lineHeight = 10.sp,
              fontWeight = FontWeight.SemiBold,
              platformStyle = noPadding,
            ),
            color = valueInk.copy(alpha = 0.62f),
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    }
  }
}
