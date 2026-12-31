/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CardElevation
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.spacing
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.foundation.shape.RoundedCornerShape

@Composable
fun ExpandableCard(
  isExpanded: Boolean,
  title: @Composable (Boolean) -> Unit,
  onExpand: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  colors: CardColors = CardDefaults.cardColors(),
  shape: Shape = MaterialTheme.shapes.large,
  border: BorderStroke? =
    BorderStroke(
      1.dp,
      MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
    ),
  elevation: CardElevation =
    CardDefaults.cardElevation(
      defaultElevation = 0.dp,
      pressedElevation = 0.dp,
      focusedElevation = 0.dp,
      hoveredElevation = 0.dp,
      draggedElevation = 0.dp,
      disabledElevation = 0.dp,
    ),
  content: @Composable () -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val cardStyle = rememberSurfaceInterfaceStyle()
  val cardBorderScale = rememberSurfaceBorderScale()
  val cardRetro = cardStyle.retroPaletteOrNull()
  val cardSig = cardStyle.signaturePaletteOrNull()
  val resolvedShape = when {
    cardRetro != null -> RoundedCornerShape(0.dp)
    cardSig != null -> RoundedCornerShape(cardSig.cardCornerRadius)
    else -> shape
  }
  val resolvedBorder = when {
    cardRetro != null -> BorderStroke(1.5.dp, cardRetro.border)
    cardSig != null && cardSig.useDashedBorders -> null
    cardSig != null -> cardSig.toBorderStroke(cardBorderScale)
    else -> border
  }
  val resolvedColors = when {
    cardRetro != null -> CardDefaults.cardColors(containerColor = cardRetro.surface, contentColor = cardRetro.ink)
    cardSig != null -> CardDefaults.cardColors(containerColor = cardSig.surface, contentColor = cardSig.ink)
    else -> colors
  }
  val dashedCardSig = cardSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || cardBorderScale > 0f) }
  val interactionSource = remember { MutableInteractionSource() }
  val actionLabel = stringResource(if (isExpanded) R.string.generic_collapse else R.string.generic_expand)
  val rotationState by animateFloatAsState(
    targetValue = if (isExpanded) 0f else 180f,
    animationSpec = if (reduceMotion) snap() else AppMotion.Spatial.ExpressiveFast,
    label = "card_rotation",
  )
  Card(
    modifier =
      modifier
        .animateContentSize(if (reduceMotion) snap() else AppMotion.IntSizeSpring)
        .softClayHighlight(cardStyle, cornerRadius = cardSig?.cardCornerRadius ?: 20.dp)
        .then(
          if (dashedCardSig != null) {
            Modifier.voidDashedBorder(
              enabled = true,
              color = dashedCardSig.border.copy(alpha = (dashedCardSig.border.alpha * if (dashedCardSig.borderRespectsScale) cardBorderScale else 1f).coerceIn(0f, 1f)),
              cornerRadius = dashedCardSig.cardCornerRadius,
              strokeWidth = dashedCardSig.borderWidth,
            )
          } else {
            Modifier
          },
        ),
    colors = resolvedColors,
    shape = resolvedShape,
    border = resolvedBorder,
    elevation = elevation,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable(
            interactionSource = interactionSource,
            indication = androidx.compose.material3.ripple(),
            role = Role.Button,
            onClickLabel = actionLabel,
            onClick = { onExpand(!isExpanded) },
          )
          .padding(
            horizontal = MaterialTheme.spacing.medium,
            vertical = MaterialTheme.spacing.smaller,
          ),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(Modifier.weight(1f)) {
        ProvideTextStyle(MaterialTheme.typography.titleMedium) {
          title(isExpanded)
        }
      }
      Icon(
        Icons.RoundedFilled.ArrowDropDown,
        contentDescription = null,
        modifier = Modifier.padding(start = MaterialTheme.spacing.small).size(24.dp).rotate(rotationState),
      )
    }
    AnimatedVisibility(
      visible = isExpanded,
      enter = if (reduceMotion) EnterTransition.None else fadeIn(AppMotion.Effect.Alpha) + expandVertically(AppMotion.IntSizeSpring),
      exit = if (reduceMotion) ExitTransition.None else fadeOut(AppMotion.Effect.Alpha) + shrinkVertically(AppMotion.IntSizeSpring),
    ) {
      Box(
        Modifier
          .padding(
            start = MaterialTheme.spacing.medium,
            end = MaterialTheme.spacing.medium,
            bottom = MaterialTheme.spacing.medium,
          ),
      ) {
        content()
      }
    }
  }
}

@Composable
@Preview
private fun PreviewExpandableCard() {
  var isExpanded by remember { mutableStateOf(true) }

  ExpandableCard(
    isExpanded,
    title = {
      Text(
        androidx.compose.ui.res
          .stringResource(app.video.player.R.string.pref_preferences),
      )
    },
    content = {
      Text(
        androidx.compose.ui.res
          .stringResource(app.video.player.R.string.pref_appearance_summary),
      )
    },
    onExpand = { isExpanded = it },
  )
}
