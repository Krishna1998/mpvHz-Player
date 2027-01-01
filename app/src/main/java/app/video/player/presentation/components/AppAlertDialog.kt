/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.appDialogEnter
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.liquidglass.appGlassSurface
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.material3.HorizontalDivider

internal enum class DialogActionEmphasis { None, Primary, Secondary }
internal val LocalDialogActionEmphasis = staticCompositionLocalOf { DialogActionEmphasis.None }

/** Shared expressive shell; callers retain their dismissal, input, focus and action behavior. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppAlertDialog(
  onDismissRequest: () -> Unit,
  confirmButton: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  dismissButton: (@Composable () -> Unit)? = null,
  icon: (@Composable () -> Unit)? = null,
  title: (@Composable () -> Unit)? = null,
  text: (@Composable () -> Unit)? = null,
  shape: Shape = MaterialTheme.shapes.extraLargeIncreased,
  containerColor: Color = AlertDialogDefaults.containerColor,
  iconContentColor: Color = AlertDialogDefaults.iconContentColor,
  titleContentColor: Color = AlertDialogDefaults.titleContentColor,
  textContentColor: Color = AlertDialogDefaults.textContentColor,
  tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
  properties: DialogProperties = DialogProperties(),
  singleRowActions: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  val glassActive = liquidGlassActive()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retro = interfaceStyle.retroPaletteOrNull()
  val sig = interfaceStyle.signaturePaletteOrNull()
  val isDark = rememberSurfaceIsDark()
  val borderScale = rememberSurfaceBorderScale()
  val resolvedShape = when {
    retro != null -> androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
    sig != null -> androidx.compose.foundation.shape.RoundedCornerShape(sig.cardCornerRadius)
    else -> shape
  }
  val rawStyledBg = retro?.surface ?: sig?.surface ?: interfaceStyle.styledSolidBackground(isDark, containerColor)
  // Dialog windows sit directly over live content without a dedicated backdrop blur,
  // so composite translucent styles (e.g. FrostedSatin) over surface to avoid text bleed.
  val styledBg = if (rawStyledBg.alpha < 0.99f) rawStyledBg.compositeOver(colors.surfaceContainerHigh) else rawStyledBg
  val styledBorder = if (glassActive || sig?.useDashedBorders == true) null else {
    retro?.let { BorderStroke(2.dp, it.border) }
      ?: interfaceStyle.styledBorderStroke(isDark, borderScale)
      ?: if (interfaceStyle != app.video.player.preferences.SurfaceInterfaceStyle.MaterialExpressive) {
        BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
      } else {
        null
      }
  }
  val maximumHeight = (LocalConfiguration.current.screenHeightDp.dp - 48.dp).coerceAtLeast(120.dp)
  val hasHeader = title != null || icon != null
  val sections = (if (hasHeader) 1 else 0) + (if (text != null) 1 else 0) + 1
  val bodyIndex = if (hasHeader) 1 else 0
  val flatSectionBg = true
  val sectionDividerColor = retro?.border?.copy(alpha = 0.30f) ?: sig?.border?.copy(alpha = 0.35f)
  BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = modifier, properties = properties) {
    Surface(
      modifier = Modifier
        .appDialogEnter()
        .then(
          when {
            retro != null -> Modifier.retroHardShadow(interfaceStyle, offset = 4.dp)
            sig?.hardShadowColor != null ->
              Modifier.neoBrutalShadow(interfaceStyle, offset = 4.dp, cornerRadius = sig.cardCornerRadius)
            else -> Modifier
          },
        )
        .softClayHighlight(interfaceStyle, cornerRadius = sig?.cardCornerRadius ?: 24.dp)
        .voidDashedBorder(
          enabled = sig?.useDashedBorders == true && (!sig.borderRespectsScale || borderScale > 0f),
          color = sig?.border?.copy(alpha = (sig.border.alpha * if (sig.borderRespectsScale) borderScale else 1f).coerceIn(0f, 1f)) ?: Color.White,
          cornerRadius = sig?.cardCornerRadius ?: 14.dp,
          strokeWidth = sig?.borderWidth ?: 1.dp,
        )
        .appGlassSurface(
          shape = resolvedShape,
          containerColor = containerColor,
          enabled = glassActive,
        ),
      shape = resolvedShape,
      color = if (glassActive) Color.Transparent else styledBg,
      contentColor = retro?.ink ?: sig?.ink ?: textContentColor,
      border = styledBorder,
      tonalElevation = if (flatSectionBg) 0.dp else tonalElevation,
    ) {
      Column(
        modifier = Modifier.widthIn(min = 280.dp, max = 560.dp).heightIn(max = maximumHeight).padding(if (retro != null || sig != null) 4.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (retro != null || sig != null) 0.dp else AppConnectedShapeTokens.spacing),
      ) {
        if (hasHeader) {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = rememberConnectedShape(0, sections, ConnectedLayout.Vertical),
            color = if (flatSectionBg) Color.Transparent else containerColor,
            contentColor = retro?.ink ?: sig?.ink ?: titleContentColor,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 18.dp, vertical = if (retro != null || sig != null) 14.dp else 20.dp),
              horizontalArrangement = Arrangement.spacedBy(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (icon != null) {
                Surface(shape = MaterialTheme.shapes.largeIncreased, color = Color.Transparent, contentColor = iconContentColor) {
                  Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { icon() }
                }
              }
              if (title != null) {
                Box(Modifier.weight(1f).semantics { heading() }) {
                  ProvideTextStyle(MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)) { title() }
                }
              }
            }
          }
          if (sectionDividerColor != null && text != null) {
            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = sectionDividerColor)
          }
        }
        if (text != null) {
          Surface(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            shape = rememberConnectedShape(bodyIndex, sections, ConnectedLayout.Vertical),
            color = if (flatSectionBg) Color.Transparent else containerColor,
            contentColor = retro?.ink ?: sig?.ink ?: textContentColor,
          ) {
            Box(Modifier.padding(horizontal = 18.dp, vertical = if (retro != null || sig != null) 14.dp else 20.dp)) {
              ProvideTextStyle(MaterialTheme.typography.bodyLarge) { text() }
            }
          }
          if (sectionDividerColor != null) {
            HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp), color = sectionDividerColor)
          }
        }
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = rememberConnectedShape(sections - 1, sections, ConnectedLayout.Vertical),
          color = if (flatSectionBg) Color.Transparent else containerColor,
        ) {
          if (singleRowActions) {
            // Keep Cancel beside split confirmations while their status label changes width.
            Row(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (dismissButton != null) {
                CompositionLocalProvider(LocalDialogActionEmphasis provides DialogActionEmphasis.Secondary) { dismissButton() }
              }
              // Wrap the confirmation so unused width does not become a gap after Cancel.
              Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.CenterEnd) {
                CompositionLocalProvider(LocalDialogActionEmphasis provides DialogActionEmphasis.Primary) { confirmButton() }
              }
            }
          } else {
            FlowRow(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (dismissButton != null) {
                CompositionLocalProvider(LocalDialogActionEmphasis provides DialogActionEmphasis.Secondary) { dismissButton() }
              }
              CompositionLocalProvider(LocalDialogActionEmphasis provides DialogActionEmphasis.Primary) { confirmButton() }
            }
          }
        }
      }
    }
  }
}
