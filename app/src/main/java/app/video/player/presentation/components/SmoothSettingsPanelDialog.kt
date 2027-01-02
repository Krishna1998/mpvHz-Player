/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull

private val SmoothSettingsEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Lightweight scale + fade settings overlay replacing heavy bottom-to-top ModalBottomSheets.
 * Animates both open and close smoothly while disabling competing platform window animations.
 */
@Composable
internal fun SmoothSettingsPanelDialog(
  visible: Boolean,
  onDismissRequest: () -> Unit,
  floatingCard: Boolean = true,
  containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
  content: @Composable () -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val transitionState = remember { MutableTransitionState(false) }
  transitionState.targetState = visible

  if (!transitionState.currentState && !transitionState.targetState) {
    return
  }

  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val cardShape = when {
    !floatingCard -> RoundedCornerShape(0.dp)
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.cardCornerRadius)
    else -> RoundedCornerShape(24.dp)
  }
  val cardBorder = when {
    !floatingCard -> null
    retro != null -> BorderStroke(1.5.dp, retro.border)
    sig != null -> BorderStroke(sig.borderWidth.coerceAtMost(1.5.dp), sig.border.copy(alpha = 0.72f))
    else -> BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
  }

  Dialog(
    onDismissRequest = onDismissRequest,
    properties =
      DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
        dismissOnBackPress = true,
        dismissOnClickOutside = floatingCard,
      ),
  ) {
    val view = LocalView.current
    SideEffect {
      (view.parent as? DialogWindowProvider)?.window?.setWindowAnimations(0)
    }

    Box(
      modifier = Modifier.fillMaxSize(),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedVisibility(
        visibleState = transitionState,
        enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(220, easing = SmoothSettingsEaseOut)),
        exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(180, easing = SmoothSettingsEaseOut)),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = if (floatingCard) 0.56f else 0.36f))
              .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = { if (floatingCard) onDismissRequest() },
              ),
        )
      }

      AnimatedVisibility(
        visibleState = transitionState,
        enter =
          if (reduceMotion) {
            EnterTransition.None
          } else {
            scaleIn(
              initialScale = if (floatingCard) 0.94f else 0.97f,
              animationSpec = tween(durationMillis = 260, easing = SmoothSettingsEaseOut),
            ) + fadeIn(tween(durationMillis = 220, easing = SmoothSettingsEaseOut))
          },
        exit =
          if (reduceMotion) {
            ExitTransition.None
          } else {
            scaleOut(
              targetScale = if (floatingCard) 0.96f else 0.985f,
              animationSpec = tween(durationMillis = 180, easing = SmoothSettingsEaseOut),
            ) + fadeOut(tween(durationMillis = 160, easing = SmoothSettingsEaseOut))
          },
      ) {
        Surface(
          shape = cardShape,
          color = containerColor,
          border = cardBorder,
          tonalElevation = if (floatingCard) 6.dp else 0.dp,
          shadowElevation = if (floatingCard) 12.dp else 0.dp,
          modifier =
            Modifier
              .then(
                if (floatingCard) {
                  Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 20.dp)
                } else {
                  Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
                },
              )
              .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {},
              ),
        ) {
          content()
        }
      }
    }
  }
}
