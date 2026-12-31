package app.video.player.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.liquidglass.drawCapsuleTint
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.outsideShadow
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import org.koin.compose.koinInject

/** The selection action bar's themed surface across all [SurfaceInterfaceStyle] presets. */
@Composable
fun LiquidGlassEditingBarSurface(
  backdrop: Backdrop?,
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  val preferences = koinInject<AppearancePreferences>()
  val glassEnabled by preferences.liquidGlassEnabled.collectAsState()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retro = interfaceStyle.retroPaletteOrNull()
  val sig = interfaceStyle.signaturePaletteOrNull()
  val isVoid = sig?.useDashedBorders == true
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  val wallpaperActive = LocalAppWallpaperActive.current
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val sceneBackdrop = rememberSceneGlassBackdrop(backdrop)
  val settings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val shape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.cardCornerRadius)
    else -> CircleShape
  }
  val glassColor = if (isSatin) {
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (wallpaperActive) 0.50f else if (isDark) 0.68f else 0.80f)
  } else {
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.30f)
  }
  val fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)

  val surfaceModifier =
    when {
      retro != null ->
        Modifier
          .retroHardShadow(interfaceStyle, offset = 3.dp)
          .clip(shape)
          .background(retro.surface, shape)
          .border(BorderStroke(2.dp, retro.border), shape)

      sig != null ->
        Modifier
          .then(
            if (sig.hardShadowColor != null) {
              Modifier.neoBrutalShadow(interfaceStyle, offset = 3.dp, cornerRadius = sig.cardCornerRadius)
            } else {
              Modifier
            },
          )
          .clip(shape)
          .background(sig.surface, shape)
          .softClayHighlight(interfaceStyle, cornerRadius = sig.cardCornerRadius)
          .then(
            if (isVoid) {
              Modifier.voidDashedBorder(
                enabled = true,
                color = sig.border,
                cornerRadius = sig.cardCornerRadius,
                strokeWidth = sig.borderWidth,
              )
            } else {
              sig.toBorderStroke(borderScale)?.let { Modifier.border(it, shape) } ?: Modifier
            },
          )

      ((glassEnabled && interfaceStyle.usesLiquidGlass) || isSatin) && sceneBackdrop != null ->
        Modifier.drawBackdrop(
          backdrop = sceneBackdrop,
          shape = { Capsule() },
          effects = {
            liquidGlassEffects(
              settings,
              blurRadius = if (isSatin) 24.dp.toPx() else 10.dp.toPx(),
              refractionHeight = 18.dp.toPx(),
              refractionAmount = 26.dp.toPx(),
              vibrant = !isSatin,
              refractionEnabled = !reducedMotion,
            )
          },
          highlight = {
            settings.highlight(Highlight.Ambient.copy(alpha = if (isSatin) 0.14f else if (reducedMotion) 0.24f else 0.48f))
          },
          shadow = {
            Shadow(radius = if (isSatin) 4.dp else 10.dp, color = Color.Black.copy(alpha = if (isSatin) 0.10f else 0.17f))
          },
          innerShadow = {
            InnerShadow(radius = 3.dp, color = Color.White.copy(alpha = if (isSatin) 0.05f else 0.16f))
          },
          onDrawSurface = { drawCapsuleTint(settings.surfaceColor(glassColor)) },
        )

      else -> {
        val styledBg = interfaceStyle.styledSolidBackground(isDark, fallbackColor, wallpaperActive)
        val styledBorder =
          interfaceStyle.styledBorderStroke(isDark, borderScale)
            ?: when (interfaceStyle) {
              SurfaceInterfaceStyle.MaterialExpressive,
              SurfaceInterfaceStyle.LiquidGlass,
              -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f))
              else -> null
            }
        val flatNoShadow =
          interfaceStyle == SurfaceInterfaceStyle.MinimalOutline ||
            interfaceStyle == SurfaceInterfaceStyle.AmoledMatte
        Modifier
          .then(if (!flatNoShadow) Modifier.outsideShadow(shape, radius = 8.dp) else Modifier)
          .clip(shape)
          .background(styledBg, shape)
          .then(if (styledBorder != null) Modifier.border(styledBorder, shape) else Modifier)
      }
    }

  Box(modifier = modifier.then(surfaceModifier), content = content)
}