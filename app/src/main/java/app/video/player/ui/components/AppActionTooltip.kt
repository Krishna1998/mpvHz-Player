/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.IconToggleButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.appPressFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border

/** Controls whether press-and-hold tooltip wrappers are active in the current composition tree. */
val LocalAppTooltipsEnabled = staticCompositionLocalOf { true }

/**
 * Formats a concise explanation for controls that support both tap and long-press actions.
 */
fun actionTooltipDescription(
  tapAction: String,
  holdAction: String? = null,
): String =
  if (holdAction.isNullOrBlank()) {
    tapAction
  } else {
    "Tap: $tapAction • Hold: $holdAction"
  }

/**
 * Wraps any clickable control with a press-and-hold tooltip bubble explaining its name and function.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionTooltipBox(
  title: String,
  description: String? = null,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  anchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  content: @Composable () -> Unit,
) {
  val cleanTitle = title.trim()
  val cleanDesc =
    description?.trim()?.takeIf { it.isNotBlank() && !it.equals(cleanTitle, ignoreCase = true) }
  if (!enabled || !LocalAppTooltipsEnabled.current || cleanTitle.isBlank()) {
    if (modifier !== Modifier) {
      Box(modifier = modifier, propagateMinConstraints = true) {
        content()
      }
    } else {
      content()
    }
    return
  }
  // Apply layout modifiers (such as Row/Column weight or Box alignment) outside TooltipBox because
  // Material3 BasicTooltipBox forwards its modifier parameter to an inner anchor Box instead of its root node.
  Box(modifier = modifier, propagateMinConstraints = true) {
    TooltipBox(
      positionProvider = TooltipDefaults.rememberTooltipPositionProvider(anchorPosition),
      state = rememberTooltipState(),
      tooltip = {
        val tooltipRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
        PlainTooltip(
          shape = if (tooltipRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(14.dp),
          containerColor = tooltipRetro?.surface ?: MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.96f),
          contentColor = tooltipRetro?.ink ?: MaterialTheme.colorScheme.inverseOnSurface,
          shadowElevation = if (tooltipRetro != null) 0.dp else 6.dp,
          modifier = if (tooltipRetro != null) {
            Modifier.border(BorderStroke(1.5.dp, tooltipRetro.border), RoundedCornerShape(0.dp))
          } else {
            Modifier
          },
        ) {
          Column(
            modifier = Modifier.widthIn(max = 260.dp).padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = cleanTitle,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (cleanDesc != null) {
              Text(
                text = cleanDesc,
                style = MaterialTheme.typography.bodySmall,
                color = (tooltipRetro?.muted ?: MaterialTheme.colorScheme.inverseOnSurface).copy(alpha = if (tooltipRetro != null) 1f else 0.88f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      },
    ) {
      content()
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun retroIconButtonShapes(fallback: IconButtonShapes): IconButtonShapes =
  if (rememberSurfaceInterfaceStyle().isRetro) {
    val square = RoundedCornerShape(0.dp)
    IconButtonDefaults.shapes(shape = square, pressedShape = square)
  } else {
    fallback
  }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTooltipIconButton(
  tooltipTitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tooltipDescription: String? = null,
  boxModifier: Modifier = Modifier,
  enabled: Boolean = true,
  tooltipEnabled: Boolean = true,
  anchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
  shapes: IconButtonShapes = IconButtonDefaults.shapes(),
  interactionSource: MutableInteractionSource? = null,
  content: @Composable () -> Unit,
) {
  val resolvedShapes = retroIconButtonShapes(shapes)
  val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
  val pressMod = Modifier.appPressFeedback(resolvedInteraction, enabled = enabled, pressedScale = 0.86f, reduceMotion = AppMotion.shouldReduceMotion())
  AppActionTooltipBox(
    title = tooltipTitle,
    description = tooltipDescription,
    modifier = boxModifier,
    enabled = tooltipEnabled,
    anchorPosition = anchorPosition,
  ) {
    IconButton(
      onClick = onClick,
      modifier = modifier.then(pressMod),
      enabled = enabled,
      colors = colors,
      shapes = resolvedShapes,
      interactionSource = resolvedInteraction,
      content = content,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTooltipFilledTonalIconButton(
  tooltipTitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tooltipDescription: String? = null,
  boxModifier: Modifier = Modifier,
  enabled: Boolean = true,
  tooltipEnabled: Boolean = true,
  anchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  colors: IconButtonColors = IconButtonDefaults.filledTonalIconButtonColors(),
  shapes: IconButtonShapes = IconButtonDefaults.shapes(),
  interactionSource: MutableInteractionSource? = null,
  content: @Composable () -> Unit,
) {
  val resolvedShapes = retroIconButtonShapes(shapes)
  val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
  val pressMod = Modifier.appPressFeedback(resolvedInteraction, enabled = enabled, pressedScale = 0.86f, reduceMotion = AppMotion.shouldReduceMotion())
  AppActionTooltipBox(
    title = tooltipTitle,
    description = tooltipDescription,
    modifier = boxModifier,
    enabled = tooltipEnabled,
    anchorPosition = anchorPosition,
  ) {
    FilledTonalIconButton(
      onClick = onClick,
      modifier = modifier.then(pressMod),
      enabled = enabled,
      colors = colors,
      shapes = resolvedShapes,
      interactionSource = resolvedInteraction,
      content = content,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTooltipFilledIconButton(
  tooltipTitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tooltipDescription: String? = null,
  boxModifier: Modifier = Modifier,
  enabled: Boolean = true,
  tooltipEnabled: Boolean = true,
  anchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  colors: IconButtonColors = IconButtonDefaults.filledIconButtonColors(),
  shapes: IconButtonShapes = IconButtonDefaults.shapes(),
  interactionSource: MutableInteractionSource? = null,
  content: @Composable () -> Unit,
) {
  val resolvedShapes = retroIconButtonShapes(shapes)
  val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
  val pressMod = Modifier.appPressFeedback(resolvedInteraction, enabled = enabled, pressedScale = 0.86f, reduceMotion = AppMotion.shouldReduceMotion())
  AppActionTooltipBox(
    title = tooltipTitle,
    description = tooltipDescription,
    modifier = boxModifier,
    enabled = tooltipEnabled,
    anchorPosition = anchorPosition,
  ) {
    FilledIconButton(
      onClick = onClick,
      modifier = modifier.then(pressMod),
      enabled = enabled,
      colors = colors,
      shapes = resolvedShapes,
      interactionSource = resolvedInteraction,
      content = content,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTooltipOutlinedIconButton(
  tooltipTitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tooltipDescription: String? = null,
  boxModifier: Modifier = Modifier,
  enabled: Boolean = true,
  tooltipEnabled: Boolean = true,
  anchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  colors: IconButtonColors = IconButtonDefaults.outlinedIconButtonColors(),
  shapes: IconButtonShapes = IconButtonDefaults.shapes(),
  interactionSource: MutableInteractionSource? = null,
  content: @Composable () -> Unit,
) {
  val resolvedShapes = retroIconButtonShapes(shapes)
  val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
  val pressMod = Modifier.appPressFeedback(resolvedInteraction, enabled = enabled, pressedScale = 0.86f, reduceMotion = AppMotion.shouldReduceMotion())
  AppActionTooltipBox(
    title = tooltipTitle,
    description = tooltipDescription,
    modifier = boxModifier,
    enabled = tooltipEnabled,
    anchorPosition = anchorPosition,
  ) {
    OutlinedIconButton(
      onClick = onClick,
      modifier = modifier.then(pressMod),
      enabled = enabled,
      colors = colors,
      shapes = resolvedShapes,
      interactionSource = resolvedInteraction,
      content = content,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTooltipIconToggleButton(
  tooltipTitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  tooltipDescription: String? = null,
  boxModifier: Modifier = Modifier,
  enabled: Boolean = true,
  tooltipEnabled: Boolean = true,
  anchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  colors: IconToggleButtonColors = IconButtonDefaults.iconToggleButtonColors(),
  interactionSource: MutableInteractionSource? = null,
  content: @Composable () -> Unit,
) {
  val resolvedInteraction = interactionSource ?: remember { MutableInteractionSource() }
  val pressMod = Modifier.appPressFeedback(resolvedInteraction, enabled = enabled, pressedScale = 0.86f, reduceMotion = AppMotion.shouldReduceMotion())
  AppActionTooltipBox(
    title = tooltipTitle,
    description = tooltipDescription,
    modifier = boxModifier,
    enabled = tooltipEnabled,
    anchorPosition = anchorPosition,
  ) {
    IconToggleButton(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = modifier.then(pressMod),
      enabled = enabled,
      colors = colors,
      interactionSource = resolvedInteraction,
      content = content,
    )
  }
}
