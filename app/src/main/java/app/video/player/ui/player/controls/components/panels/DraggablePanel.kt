/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

@file:Suppress("ktlint:standard:no-wildcard-imports")

package app.video.player.ui.player.controls.components.panels

import app.video.player.ui.components.AppTooltipFilledTonalIconButton

import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.video.player.R
import app.video.player.presentation.components.PlayerSheetDragHandle
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LocalKyantPlayerBackdrop
import app.video.player.ui.liquidglass.playerGlassSurface
import app.video.player.ui.liquidglass.LocalPlayerGlassSurfaceActive
import app.video.player.ui.player.controls.panelCardsColors
import kotlin.math.roundToInt

/**
 * A draggable panel with an optional fixed header and scrollable content.
 *
 * @param modifier Modifier for the panel
 * @param header Optional composable for the fixed header that stays constant during scroll
 * @param content The scrollable content of the panel
 */
@Composable
fun DraggablePanel(
  modifier: Modifier = Modifier,
  header: (@Composable () -> Unit)? = null,
  shape: Shape? = null,
  containerColor: Color? = null,
  tonalElevation: Dp = 0.dp,
  shadowElevation: Dp = 0.dp,
  border: BorderStroke? = null,
  alignment: Alignment = AbsoluteAlignment.CenterRight,
  scrollContent: Boolean = true,
  portraitHeightFraction: Float = 0.62f,
  maxPanelWidth: Dp = 420.dp,
  content: @Composable () -> Unit,
) {
  var offsetX by rememberSaveable { mutableFloatStateOf(0f) }
  var panelWidth by remember { mutableIntStateOf(0) }
  val liquidGlassEnabled = liquidGlassActive()

  val panelAlignment = alignment
  val layoutDirection = LocalLayoutDirection.current

  BoxWithConstraints(
    modifier = modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
    contentAlignment = panelAlignment,
  ) {
    val isPortrait = constraints.maxHeight > constraints.maxWidth
    val freeSpace = (constraints.maxWidth - panelWidth).coerceAtLeast(0)
    val initialLeft =
      panelAlignment.align(
        size = IntSize(panelWidth, 0),
        space = IntSize(constraints.maxWidth, 0),
        layoutDirection = layoutDirection,
      ).x
    val minOffset = -initialLeft.toFloat()
    val maxOffset = (freeSpace - initialLeft).toFloat()
    val panelHeight = if (isPortrait) maxHeight * portraitHeightFraction.coerceIn(0.4f, 1f) else maxHeight

    val colors = panelCardsColors()
    val backdrop = LocalKyantPlayerBackdrop.current
    val panelShape = shape ?: MaterialTheme.shapes.extraLargeIncreased
    val panelColor = containerColor ?: colors.containerColor
    // Translucent over video in normal mode; keep any more-transparent caller override.
    val expressivePanelColor = panelColor.copy(alpha = panelColor.alpha.coerceAtMost(0.78f))
    val panelStyle = rememberSurfaceInterfaceStyle()
    val panelRetro = panelStyle.retroPaletteOrNull()
    val panelSig = panelStyle.signaturePaletteOrNull()
    val panelBorderScale = rememberSurfaceBorderScale()
    val resolvedPanelShape = when {
      panelRetro != null -> androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
      panelSig != null -> androidx.compose.foundation.shape.RoundedCornerShape(panelSig.cardCornerRadius)
      else -> panelShape
    }
    val useGlass = liquidGlassEnabled && panelRetro == null && panelSig == null
    Surface(
      modifier =
        Modifier
          .graphicsLayer()
          .absoluteOffset {
            IntOffset(
              offsetX.coerceIn(minOffset, maxOffset).roundToInt(),
              0,
            )
          }
          .onSizeChanged {
            panelWidth = it.width
          }
          .widthIn(max = maxPanelWidth)
          .height(panelHeight)
          // A hit-test boundary, not a gesture consumer: child lists and sliders own their events.
          .pointerInput(Unit) {}
          .then(
            if (panelSig?.hardShadowColor != null) {
              Modifier.neoBrutalShadow(panelStyle, offset = 3.dp, cornerRadius = panelSig.cardCornerRadius)
            } else {
              Modifier
            },
          )
          .then(Modifier.softClayHighlight(panelStyle, cornerRadius = panelSig?.cardCornerRadius ?: 0.dp))
          .voidDashedBorder(
            enabled = panelSig?.useDashedBorders == true,
            color = panelSig?.border ?: Color.White.copy(alpha = 0.48f),
            cornerRadius = panelSig?.cardCornerRadius ?: 14.dp,
          )
          .playerGlassSurface(backdrop, resolvedPanelShape, panelColor, enabled = useGlass),
      shape = resolvedPanelShape,
      color = when {
        useGlass -> Color.Transparent
        panelRetro != null -> panelRetro.surface
        panelSig != null -> panelSig.surface
        else -> expressivePanelColor
      },
      contentColor = when {
        panelRetro != null -> panelRetro.ink
        panelSig != null -> panelSig.ink
        else -> colors.contentColor
      },
      tonalElevation = if (useGlass || panelRetro != null || panelSig != null) 0.dp else tonalElevation,
      shadowElevation = if (useGlass || panelRetro != null || panelSig != null) 0.dp else shadowElevation,
      border =
        when {
          useGlass -> null
          panelRetro != null -> BorderStroke(2.dp, panelRetro.border)
          panelSig?.useDashedBorders == true -> null
          panelSig != null -> panelSig.toBorderStroke(panelBorderScale)
          else -> border ?: BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
          )
        },
    ) {
      Column(Modifier.fillMaxWidth()) {
        // Drag Handle & Indicator
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .pointerInput(maxOffset, minOffset) {
                detectDragGestures { change, dragAmount ->
                  change.consume()
                  val newOffset = offsetX.coerceIn(minOffset, maxOffset) + dragAmount.x
                  offsetX = newOffset.coerceIn(minOffset, maxOffset)
                }
              },
          contentAlignment = Alignment.Center,
        ) {
          PlayerSheetDragHandle()
        }

        // Fixed header (if provided) - stays constant
        if (header != null) {
          Box(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            header()
          }
        }

        // Scrollable content
        if (scrollContent) {
          Column(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
          ) {
            CompositionLocalProvider(LocalPlayerGlassSurfaceActive provides liquidGlassEnabled) {
              content()
            }
          }
        } else {
          // Embedded settings own their LazyColumn. Giving it a finite viewport avoids nested
          // vertical scrolling and keeps search, sliders and remembered list positions reliable.
          Box(Modifier.fillMaxWidth().weight(1f)) {
            CompositionLocalProvider(LocalPlayerGlassSurfaceActive provides liquidGlassEnabled) {
              content()
            }
          }
        }
      }
    }
  }
}

@Composable
fun DraggablePanelHeader(
  title: String,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  leadingContent: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    leadingContent?.invoke()
    Text(
      text = title,
      style = MaterialTheme.typography.titleLargeEmphasized,
      modifier = Modifier.weight(1f),
      maxLines = 2,
    )
    val closeRetro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
    AppTooltipFilledTonalIconButton(
      tooltipTitle = stringResource(R.string.generic_cancel),
      tooltipDescription = "Close this panel",
      onClick = onDismissRequest,
      shapes = if (closeRetro != null) {
        androidx.compose.material3.IconButtonDefaults.shapes(
          shape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
          pressedShape = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
        )
      } else {
        androidx.compose.material3.IconButtonDefaults.shapes()
      },
      modifier = if (closeRetro != null) {
        Modifier.border(BorderStroke(1.5.dp, closeRetro.border), androidx.compose.foundation.shape.RoundedCornerShape(0.dp))
      } else {
        Modifier
      },
    ) {
      Icon(Icons.RoundedFilled.Close, contentDescription = stringResource(R.string.generic_cancel))
    }
  }
}
