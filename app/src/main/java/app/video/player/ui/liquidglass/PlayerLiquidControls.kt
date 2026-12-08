/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.liquidglass

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.video.player.ui.components.AppActionTooltipBox
import app.video.player.ui.components.actionTooltipDescription
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import com.kyant.backdrop.Backdrop

object PlayerLiquidTokens {
  val ButtonSize: Dp = 44.dp
  val CenterButtonSize: Dp = 72.dp
  val IconSize: Dp = 24.dp
  val CenterIconSize: Dp = 34.dp
  val PillHeight: Dp = 40.dp

  val contentColor: Color
    @Composable get() = LiquidControlColors.content

  val disabledContentColor: Color
    @Composable get() = LiquidControlColors.disabledContent

  val selectedContentColor: Color
    @Composable get() = LiquidControlColors.accent

  val surfaceColor: Color
    @Composable get() = LiquidControlColors.surface

  val selectedSurfaceColor: Color
    @Composable get() = LiquidControlColors.selectedSurface
}

@Composable
fun LiquidIconButton(
  icon: AppIcon,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onLongClick: (() -> Unit)? = null,
  title: String? = null,
  tint: Color = Color.Unspecified,
  surfaceColor: Color = Color.Unspecified,
  size: Dp = PlayerLiquidTokens.ButtonSize,
  iconSize: Dp = PlayerLiquidTokens.IconSize,
  spacing: Dp = 8.dp,
  useGlass: Boolean = true,
  backdrop: Backdrop? = LocalKyantPlayerBackdrop.current,
  tooltipDescription: String? = null,
  onLongClickLabel: String? = null,
  tooltipAnchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
) {
  val resolvedDesc =
    when {
      tooltipDescription != null && !onLongClickLabel.isNullOrBlank() ->
        actionTooltipDescription(tooltipDescription, onLongClickLabel)
      tooltipDescription != null -> tooltipDescription
      !onLongClickLabel.isNullOrBlank() && !title.isNullOrBlank() ->
        actionTooltipDescription(title, onLongClickLabel)
      else -> null
    }
  AppActionTooltipBox(
    title = title.orEmpty(),
    description = resolvedDesc,
    enabled = !title.isNullOrBlank(),
    anchorPosition = tooltipAnchorPosition,
  ) {
    LiquidPillButton(
      onClick = onClick,
      onLongClick = onLongClick,
      modifier = modifier.requiredSize(size),
      tint = tint,
      surfaceColor = surfaceColor,
      height = size,
      spacing = spacing,
      horizontalPadding = 0.dp,
      useGlass = useGlass,
      backdrop = backdrop,
      onLongClickLabel = onLongClickLabel,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = title,
        tint = LocalContentColor.current,
        modifier = Modifier.size(iconSize),
      )
    }
  }
}

@Composable
fun LiquidPillButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  onLongClick: (() -> Unit)? = null,
  isInteractive: Boolean = true,
  tint: Color = Color.Unspecified,
  surfaceColor: Color = Color.Unspecified,
  height: Dp = PlayerLiquidTokens.PillHeight,
  spacing: Dp = 8.dp,
  horizontalPadding: Dp = 16.dp,
  useGlass: Boolean = true,
  backdrop: Backdrop? = LocalKyantPlayerBackdrop.current,
  onLongClickLabel: String? = null,
  tooltipTitle: String? = null,
  tooltipDescription: String? = null,
  tooltipAnchorPosition: TooltipAnchorPosition = TooltipAnchorPosition.Above,
  content: @Composable RowScope.() -> Unit,
) {
  AdaptiveControlsContainer(
    onClick = onClick,
    modifier = modifier.height(height),
    onLongClick = onLongClick,
    color = tint,
    surfaceColor = surfaceColor,
    isInteractive = isInteractive,
    useGlass = useGlass,
    buttonSize = height,
    spacing = spacing,
    horizontalPadding = horizontalPadding,
    backdrop = backdrop,
    onLongClickLabel = onLongClickLabel,
    tooltipTitle = tooltipTitle,
    tooltipDescription = tooltipDescription,
    tooltipAnchorPosition = tooltipAnchorPosition,
    content = content,
  )
}
