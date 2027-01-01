/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.ui.theme.AppMotion

/**
 * Defers heavy sheet body composition past the opening frame so modal bottom sheets
 * start sliding smoothly from the first pixel, then fades the body in without frame drops.
 */
@Composable
fun SmoothSheetContent(
  modifier: Modifier = Modifier,
  placeholderMinHeight: Dp = 280.dp,
  fadeMillis: Int = 140,
  content: @Composable () -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  var ready by remember { mutableStateOf(reduceMotion) }
  LaunchedEffect(Unit) {
    if (!ready) {
      withFrameNanos { }
      ready = true
    }
  }
  val contentAlpha by animateFloatAsState(
    targetValue = if (ready) 1f else 0f,
    animationSpec = if (reduceMotion) snap() else tween(durationMillis = fadeMillis, easing = FastOutSlowInEasing),
    label = "smoothSheetContentAlpha",
  )
  if (ready) {
    Box(
      modifier =
        modifier
          .fillMaxWidth()
          .graphicsLayer { alpha = contentAlpha },
    ) {
      content()
    }
  } else {
    Box(
      modifier =
        modifier
          .fillMaxWidth()
          .heightIn(min = placeholderMinHeight),
    )
  }
}
