package app.video.player.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.video.player.preferences.AppearancePreferences
import app.video.player.ui.theme.DarkMode
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.liquidglass.drawCapsuleTint
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.outsideShadow
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.LocalAppWallpaperActive
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import org.koin.compose.koinInject

/** The selection action bar's glass. It refracts [backdrop] over the app background. */
@Composable
fun LiquidGlassEditingBarSurface(
  backdrop: Backdrop?,
  content: @Composable BoxScope.() -> Unit,
) {
  val preferences = koinInject<AppearancePreferences>()
  val glassEnabled by preferences.liquidGlassEnabled.collectAsState()
  val interfaceStyle by preferences.surfaceInterfaceStyle.collectAsState()
  val borderScale = rememberSurfaceBorderScale()
  val darkMode by preferences.darkMode.collectAsState()
  val systemDark = isSystemInDarkTheme()
  val isDark = when (darkMode) {
    DarkMode.System -> systemDark
    DarkMode.Dark -> true
    DarkMode.Light -> false
  }
  val wallpaperActive = LocalAppWallpaperActive.current
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val sceneBackdrop = rememberSceneGlassBackdrop(backdrop)
  val settings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val shape = CircleShape
  val glassColor = if (isSatin) {
    MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (wallpaperActive) 0.56f else 0.74f)
  } else {
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.30f)
  }
  val fallbackColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)

  val surfaceModifier =
    if (glassEnabled && interfaceStyle.usesBlurBackdrop && sceneBackdrop != null) {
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
    } else {
      val styledBg = interfaceStyle.styledSolidBackground(isDark, fallbackColor, wallpaperActive)
      val styledBorder = interfaceStyle.styledBorderStroke(isDark, borderScale)
      Modifier
        .then(if (interfaceStyle != SurfaceInterfaceStyle.MinimalOutline && interfaceStyle != SurfaceInterfaceStyle.AmoledMatte) Modifier.outsideShadow(shape, radius = 8.dp) else Modifier)
        .clip(shape)
        .background(styledBg, shape)
        .then(if (styledBorder != null) Modifier.border(styledBorder, shape) else Modifier)
    }

  Box(modifier = surfaceModifier, content = content)
}