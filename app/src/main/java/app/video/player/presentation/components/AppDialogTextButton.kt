/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.retroPaletteOrNull

/** Filled, morphing actions inside app dialogs; ordinary text buttons elsewhere. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppDialogTextButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = ButtonDefaults.textShape,
  colors: ButtonColors? = null,
  elevation: ButtonElevation? = null,
  border: BorderStroke? = null,
  contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
  interactionSource: MutableInteractionSource? = null,
  shapes: ButtonShapes? = null,
  content: @Composable RowScope.() -> Unit,
) {
  val retro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val resolvedShape = if (retro != null) androidx.compose.foundation.shape.RoundedCornerShape(0.dp) else shape
  val focusModifier = modifier.tvFocusHighlight(resolvedShape, clipToShape = false)
  val emphasis = LocalDialogActionEmphasis.current
  val scheme = MaterialTheme.colorScheme
  val resolvedColors = colors ?: when (emphasis) {
    DialogActionEmphasis.Primary -> ButtonDefaults.textButtonColors(
      containerColor = retro?.primary ?: scheme.primary,
      contentColor = retro?.onPrimary ?: scheme.onPrimary,
    )
    DialogActionEmphasis.Secondary -> ButtonDefaults.textButtonColors(
      containerColor = retro?.surfaceAlt ?: scheme.secondaryContainer,
      contentColor = retro?.ink ?: scheme.onSecondaryContainer,
    )
    DialogActionEmphasis.None -> ButtonDefaults.textButtonColors(
      contentColor = retro?.primary ?: scheme.primary,
    )
  }
  val resolvedBorder = border ?: if (retro != null && emphasis != DialogActionEmphasis.None) {
    BorderStroke(1.5.dp, retro.border)
  } else null
  val resolvedShapes = if (retro != null) null else (shapes ?: if (emphasis != DialogActionEmphasis.None) ButtonDefaults.shapes() else null)
  if (resolvedShapes != null) {
    androidx.compose.material3.TextButton(
      onClick = onClick, modifier = focusModifier, enabled = enabled, shapes = resolvedShapes,
      colors = resolvedColors, elevation = elevation, border = resolvedBorder,
      contentPadding = contentPadding, interactionSource = interactionSource, content = content,
    )
  } else {
    androidx.compose.material3.TextButton(
      onClick = onClick, modifier = focusModifier, enabled = enabled, shape = resolvedShape,
      colors = resolvedColors, elevation = elevation, border = resolvedBorder,
      contentPadding = contentPadding, interactionSource = interactionSource, content = content,
    )
  }
}
