/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.preferences

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FabPosition
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import app.video.player.ui.liquidglass.appGlassSurface
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.LocalLightTextOnWallpaper
import app.video.player.ui.theme.wallpaperAwareBackgroundColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.unit.dp
import app.video.player.ui.theme.AppConnectedShapeTokens
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.theme.rememberLowEndDevice
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.tv.isTelevision

/**
 * A connected Material 3 Expressive group for legacy Compose Preference rows.
 *
 * Draws each measured row separately with a small transparent gap, and only rounds
 * the exposed group corners. This is shared by the Appearance, Player, Audio,
 * Subtitle, Advanced, AI, About and other preference pages.
 */
internal val LocalInsidePreferenceCard = staticCompositionLocalOf { false }
private const val ConnectedPreferenceGap = "horizonplayer-settings-connected-gap"
internal const val SelectedPreferenceTile = "horizonplayer-settings-selected-tile"

private data class ConnectedPreferenceFrame(val top: Int, val bottom: Int, val selected: Boolean)

/**
 * Full-screen settings pages always use Android 17 Frosted Depth styling;
 * only the floating in-player panel opts out.
 */
@Composable
internal fun isAndroid17SettingsStyle(): Boolean = !LocalPlayerSettingsPanel.current

@Composable
internal fun settingsFrostedCardColor(
  selected: Boolean = false,
  isAndroid17: Boolean = isAndroid17SettingsStyle(),
): Color {
  val colors = MaterialTheme.colorScheme
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val wallpaperActive = LocalAppWallpaperActive.current
  if (selected) {
    return when (interfaceStyle) {
      app.video.player.preferences.SurfaceInterfaceStyle.MinimalOutline -> {
        val base = if (isDark) Color(0xFF060608) else Color(0xFFFFFFFF)
        lerp(base, colors.primary, if (isDark) 0.12f else 0.08f)
      }
      app.video.player.preferences.SurfaceInterfaceStyle.AmoledMatte -> {
        val base = if (isDark) Color(0xFF141518) else Color(0xFFE8EAED)
        lerp(base, colors.primary, if (isDark) 0.14f else 0.10f)
      }
      app.video.player.preferences.SurfaceInterfaceStyle.MaterialExpressive ->
        lerp(colors.surfaceContainerLow, colors.primary, if (isDark) 0.14f else 0.10f)
      app.video.player.preferences.SurfaceInterfaceStyle.FrostedSatin ->
        lerp(colors.surfaceContainerHigh, colors.primary, if (isDark) 0.16f else 0.10f).copy(
          alpha = if (wallpaperActive) 0.56f else if (isDark) 0.72f else 0.84f,
        )
      app.video.player.preferences.SurfaceInterfaceStyle.LiquidGlass ->
        lerp(colors.surfaceContainerHigh, colors.primary, if (isDark) 0.18f else 0.12f).copy(
          alpha = if (wallpaperActive) 0.42f else 0.54f,
        )
      app.video.player.preferences.SurfaceInterfaceStyle.Retro,
      app.video.player.preferences.SurfaceInterfaceStyle.RetroArcade,
      app.video.player.preferences.SurfaceInterfaceStyle.RetroGameBoy,
      app.video.player.preferences.SurfaceInterfaceStyle.RetroSnes,
      -> lerp(colors.surfaceContainerHigh, colors.primary, 0.14f)
      app.video.player.preferences.SurfaceInterfaceStyle.NeoBrutalPop,
      app.video.player.preferences.SurfaceInterfaceStyle.VoidDotRed,
      app.video.player.preferences.SurfaceInterfaceStyle.SwissStudio,
      app.video.player.preferences.SurfaceInterfaceStyle.CozySepiaPaper,
      app.video.player.preferences.SurfaceInterfaceStyle.NordicAurora,
      app.video.player.preferences.SurfaceInterfaceStyle.BlueprintHud,
      app.video.player.preferences.SurfaceInterfaceStyle.SoftClay3D,
      -> lerp(colors.surfaceContainerLow, colors.primary, if (isDark) 0.11f else 0.08f)
    }
  }
  val liquidFallback = if (isAndroid17) {
    colors.surfaceContainerHigh.copy(alpha = if (wallpaperActive) 0.44f else 0.56f)
  } else {
    colors.surfaceContainerLow
  }
  return interfaceStyle.styledSolidBackground(isDark, liquidFallback, wallpaperActive)
}

@Composable
internal fun settingsFrostedCardBorder(
  isAndroid17: Boolean = isAndroid17SettingsStyle(),
): BorderStroke? {
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = rememberSurfaceIsDark()
  return when (interfaceStyle) {
    app.video.player.preferences.SurfaceInterfaceStyle.LiquidGlass ->
      if (isAndroid17 && borderScale > 0f) {
        BorderStroke(0.75.dp, (if (isDark) Color.White else Color.Black).copy(alpha = 0.12f * borderScale))
      } else {
        null
      }
    else -> interfaceStyle.styledBorderStroke(isDark, borderScale)
  }
}

@Composable
internal fun Modifier.settingsScreenBackdrop(): Modifier {
  val effectiveAndroid17 = !LocalPlayerSettingsPanel.current
  val wallpaperActive = LocalAppWallpaperActive.current
  if (!effectiveAndroid17 || wallpaperActive) return this
  val colorScheme = MaterialTheme.colorScheme
  val containerBg = wallpaperAwareBackgroundColor()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val suppressGlow =
    interfaceStyle.isRetro ||
      interfaceStyle.signaturePaletteOrNull() != null ||
      interfaceStyle == app.video.player.preferences.SurfaceInterfaceStyle.MinimalOutline
  if (suppressGlow) {
    return this.background(containerBg)
  }
  return this.background(
    Brush.radialGradient(
      colors = listOf(
        colorScheme.primary.copy(alpha = 0.16f),
        colorScheme.tertiary.copy(alpha = 0.06f),
        containerBg,
      ),
      center = Offset(480f, 120f),
      radius = 1250f,
    ),
  )
}

@Composable
internal fun SettingsScaffold(
  modifier: Modifier = Modifier,
  topBar: @Composable () -> Unit = {},
  bottomBar: @Composable () -> Unit = {},
  snackbarHost: @Composable () -> Unit = {},
  floatingActionButton: @Composable () -> Unit = {},
  floatingActionButtonPosition: FabPosition = FabPosition.End,
  contentWindowInsets: WindowInsets = settingsContentWindowInsets(),
  content: @Composable (PaddingValues) -> Unit,
) {
  val isAndroid17 = isAndroid17SettingsStyle()
  val wallpaperActive = LocalAppWallpaperActive.current
  val containerBg = wallpaperAwareBackgroundColor()
  Box(
    modifier = Modifier
      .fillMaxSize()
      .settingsScreenBackdrop(),
  ) {
    Scaffold(
      modifier = modifier,
      containerColor = if (isAndroid17 && !wallpaperActive) Color.Transparent else containerBg,
      topBar = topBar,
      bottomBar = bottomBar,
      snackbarHost = snackbarHost,
      floatingActionButton = floatingActionButton,
      floatingActionButtonPosition = floatingActionButtonPosition,
      contentWindowInsets = contentWindowInsets,
      content = content,
    )
  }
}

@Composable
fun PreferenceCard(
  modifier: Modifier = Modifier,
  horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
  verticalPadding: androidx.compose.ui.unit.Dp? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val isAndroid17 = isAndroid17SettingsStyle()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val cardRetroPalette = interfaceStyle.retroPaletteOrNull()
  val cardSigPalette = interfaceStyle.signaturePaletteOrNull()
  val spacingPx = with(LocalDensity.current) { AppConnectedShapeTokens.spacing.roundToPx() }
  val outerRadius =
    when {
      cardRetroPalette != null -> 0.dp
      cardSigPalette != null -> cardSigPalette.cardCornerRadius
      isAndroid17 -> 22.dp
      else -> AppConnectedShapeTokens.outerCorner
    }
  val innerRadius =
    when {
      cardRetroPalette != null -> 0.dp
      cardSigPalette != null -> cardSigPalette.controlCornerRadius.coerceAtLeast(2.dp)
      else -> AppConnectedShapeTokens.innerCorner
    }
  var tileFrames by remember { mutableStateOf(emptyList<ConnectedPreferenceFrame>()) }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val playerPanel = LocalPlayerSettingsPanel.current
  val lowEnd = rememberLowEndDevice()
  val frames = tileFrames
  val tileColors = frames.map { frame ->
    animateColorAsState(
      targetValue =
        if (cardRetroPalette != null) {
          if (frame.selected) cardRetroPalette.surfaceHighest else cardRetroPalette.surfaceAlt
        } else {
          settingsFrostedCardColor(selected = frame.selected, isAndroid17 = isAndroid17)
        },
      animationSpec = if (reduceMotion || lowEnd) snap() else AppMotion.Effect.Color,
      label = "connectedPreferenceSelection",
    )
  }
  val cardBorder = settingsFrostedCardBorder(isAndroid17 = isAndroid17)
  val isMinimalOutline = interfaceStyle == app.video.player.preferences.SurfaceInterfaceStyle.MinimalOutline
  val isVoidDashed = cardSigPalette?.useDashedBorders == true
  val selectedOutlineColor = if (isVoidDashed) colors.primary else colors.primary.copy(alpha = 0.55f)
  val borderStrokePx =
    with(LocalDensity.current) {
      if (cardRetroPalette != null) 1.5.dp.toPx() else (cardBorder?.width ?: 0.dp).toPx()
    }
  val dashPathEffect =
    with(LocalDensity.current) {
      if (isVoidDashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f) else null
    }
  val borderBrush = cardBorder?.brush

  // The outer mask keeps highlight/ripple surfaces within the expressive group boundary.
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = horizontalPadding, vertical = verticalPadding ?: if (playerPanel) 0.dp else 6.dp)
      .then(if (lowEnd || reduceMotion) Modifier else Modifier.animateContentSize(AppMotion.IntSizeSpring)),
  ) {
    val columnScope = this
    Layout(
      modifier = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(outerRadius))
        .drawWithCache {
          val halfStroke = if (cardRetroPalette != null || isVoidDashed) borderStrokePx / 2f else 0f
          val connectedPaths = frames.mapIndexedNotNull { index, frame ->
            val top = frame.top.toFloat()
            val bottom = frame.bottom.toFloat()
            if (bottom <= top) return@mapIndexedNotNull null
            val topRadius = ((if (index == 0) outerRadius.toPx() else innerRadius.toPx()) - halfStroke).coerceAtLeast(0f)
            val bottomRadius =
              ((if (index == frames.lastIndex) outerRadius.toPx() else innerRadius.toPx()) - halfStroke).coerceAtLeast(0f)
            val path = Path().apply {
              addRoundRect(
                RoundRect(
                  left = halfStroke, top = top + halfStroke,
                  right = size.width - halfStroke, bottom = bottom - halfStroke,
                  topLeftCornerRadius = CornerRadius(topRadius),
                  topRightCornerRadius = CornerRadius(topRadius),
                  bottomRightCornerRadius = CornerRadius(bottomRadius),
                  bottomLeftCornerRadius = CornerRadius(bottomRadius),
                ),
              )
            }
            path to index
          }
          onDrawBehind {
            connectedPaths.forEach { (path, index) ->
              drawPath(path, color = tileColors[index].value)
              val isTileSelected = frames.getOrNull(index)?.selected == true
              if (cardRetroPalette != null) {
                drawPath(path, color = cardRetroPalette.border, style = Stroke(width = borderStrokePx))
              } else if ((isMinimalOutline || isVoidDashed) && isTileSelected && borderStrokePx > 0f) {
                drawPath(path, color = selectedOutlineColor, style = Stroke(width = if (isVoidDashed) maxOf(borderStrokePx, 1.25.dp.toPx()) else borderStrokePx))
              } else if (borderBrush != null && borderStrokePx > 0f) {
                drawPath(path, brush = borderBrush, style = Stroke(width = borderStrokePx, pathEffect = dashPathEffect))
              }
            }
          }
        },
      content = {
        CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
          content(columnScope)
        }
      },
    ) { measurables, constraints ->
      val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
      val placeables = measurables.map { it.measure(childConstraints) }
      val positions = IntArray(placeables.size)
      val frames = ArrayList<ConnectedPreferenceFrame>(placeables.size)
      var y = 0
      var precedingTile = false
      placeables.forEachIndexed { index, placeable ->
        if (placeable.height == 0) return@forEachIndexed
        val isDivider = measurables[index].layoutId == ConnectedPreferenceGap
        // Adjacent rows without an explicit PreferenceDivider still get a small connected gap.
        if (!isDivider && precedingTile) y += spacingPx
        positions[index] = y
        if (!isDivider && placeable.height > 0) {
          frames.add(ConnectedPreferenceFrame(y, y + placeable.height, measurables[index].layoutId == SelectedPreferenceTile))
          precedingTile = true
        } else if (isDivider) {
          precedingTile = false
        }
        y += placeable.height
      }
      if (tileFrames != frames) tileFrames = frames
      layout(
        constraints.maxWidth,
        y.coerceIn(constraints.minHeight, constraints.maxHeight),
      ) {
        placeables.forEachIndexed { index, placeable ->
          placeable.placeRelative(0, positions[index])
        }
      }
    }
  }
}

/**
 * A Material 3 Expressive preference section made from individually connected tiles.
 *
 * Unlike [PreferenceCard], this does not draw one large container behind every setting. Each
 * child owns its complete row and uses [ExpressivePreferenceTile] or the connected parameters on
 * a preference component. This keeps selected states full-width while preserving a clear visual
 * relationship between adjacent settings.
 */
@Composable
fun ExpressivePreferenceGroup(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val lowEnd = rememberLowEndDevice()
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (lowEnd || reduceMotion) Modifier else Modifier.animateContentSize(AppMotion.IntSizeSpring))
        .padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
    content = content,
  )
}

/** A full-width tile whose outer and inner corners follow its position in a vertical group. */
@Composable
fun ExpressivePreferenceTile(
  index: Int,
  itemCount: Int,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  shape: Shape? = null,
  content: @Composable () -> Unit,
) {
  val isAndroid17 = isAndroid17SettingsStyle()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val tileRetro = interfaceStyle.retroPaletteOrNull()
  val glassEnabled = isAndroid17 && liquidGlassActive()
  val containerColor by animateColorAsState(
    targetValue =
      if (tileRetro != null) {
        if (selected) tileRetro.surfaceHighest else tileRetro.surfaceAlt
      } else {
        settingsFrostedCardColor(selected = selected, isAndroid17 = isAndroid17)
      },
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "expressivePreferenceTileColor",
  )
  val tileShape =
    when {
      tileRetro != null -> RoundedCornerShape(0.dp)
      shape != null -> shape
      else -> rememberConnectedShape(
        index = index,
        itemCount = itemCount,
        layout = ConnectedLayout.Vertical,
      )
    }
  val tileBorder = when {
    tileRetro != null -> BorderStroke(1.5.dp, if (selected) tileRetro.primary else tileRetro.border)
    selected && interfaceStyle == app.video.player.preferences.SurfaceInterfaceStyle.MinimalOutline ->
      BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
    else -> settingsFrostedCardBorder(isAndroid17 = isAndroid17)
  }
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .appGlassSurface(shape = tileShape, containerColor = containerColor, enabled = glassEnabled),
    shape = tileShape,
    color = if (glassEnabled) Color.Transparent else containerColor,
    border = tileBorder,
  ) {
    // The tile already owns the row surface and the 16dp group inset. Nested
    // ComposePreference rows (especially sliders) must not add another inset.
    CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
      content()
    }
  }
}

/**
 * A neutral per-preference Material 3 container for ComposePreference-backed rows.
 *
 * The external preference library renders interactive content without its own surface;
 * wrapping its existing interaction preserves the click/slider callbacks while matching
 * SwitchPreference and the other Expressive tiles. The parent section stays transparent.
 */
@Composable
fun ExpressivePreferenceItem(
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  // Standalone keeps its content shape; grouped selection is drawn by PreferenceCard.
  standalone: Boolean = false,
  content: @Composable () -> Unit,
) {
  val isAndroid17 = isAndroid17SettingsStyle()
  val itemRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val insideGroup = LocalInsidePreferenceCard.current
  val glassEnabled = isAndroid17 && !insideGroup && liquidGlassActive()
  val shape = when {
    itemRetro != null -> RoundedCornerShape(0.dp)
    insideGroup && !standalone -> MaterialTheme.shapes.small
    isAndroid17 -> RoundedCornerShape(22.dp)
    else -> MaterialTheme.shapes.large
  }
  val television = isTelevision()
  val color by animateColorAsState(
    // PreferenceCard paints both selected and unselected tiles at their measured connected
    // corners; a child surface must not override that geometry.
    targetValue = when {
      insideGroup -> Color.Transparent
      itemRetro != null -> if (selected) itemRetro.surfaceHighest else itemRetro.surfaceAlt
      else -> settingsFrostedCardColor(selected = selected, isAndroid17 = isAndroid17)
    },
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "preferenceItemColor",
  )
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .then(if (television) Modifier.tvFocusHighlight(shape, clipToShape = false) else Modifier)
      .then(if (insideGroup && selected) Modifier.layoutId(SelectedPreferenceTile) else Modifier)
      .then(if (insideGroup) Modifier else Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
      .appGlassSurface(shape = shape, containerColor = color, enabled = glassEnabled),
    shape = shape,
    color = if (glassEnabled) Color.Transparent else color,
    border = when {
      insideGroup -> null
      itemRetro != null -> BorderStroke(1.5.dp, if (selected) itemRetro.primary else itemRetro.border)
      else -> settingsFrostedCardBorder(isAndroid17 = isAndroid17)
    },
  ) {
    content()
  }
}

/**
 * A divider to separate preferences within a card.
 */
@Composable
fun PreferenceDivider(modifier: Modifier = Modifier) {
  if (LocalPlayerSettingsPanel.current) return
  if (LocalInsidePreferenceCard.current) {
    Spacer(modifier = modifier.fillMaxWidth().height(AppConnectedShapeTokens.spacing).layoutId(ConnectedPreferenceGap))
  } else {
    HorizontalDivider(
      modifier = modifier.padding(horizontal = 16.dp),
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
  }
}

/**
 * Controls which ends of the narrow section marker are exposed in a connected sequence.
 * A single section deliberately rounds both ends.
 */
enum class PreferenceSectionPosition { First, Middle, Last, Single }

/**
 * A section header for preferences, displayed outside cards.
 */
@Composable
fun PreferenceSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  topPadding: Dp = 30.dp,
  position: PreferenceSectionPosition = PreferenceSectionPosition.Single,
) {
  val isAndroid17 = isAndroid17SettingsStyle()
  val isWallpaperActive = LocalAppWallpaperActive.current
  val useLightText = LocalLightTextOnWallpaper.current
  if (isAndroid17) {
    val resolvedTop = if (position == PreferenceSectionPosition.First || topPadding <= 12.dp) 12.dp else 22.dp
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge.copy(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
      ),
      color = when {
        useLightText -> Color.White
        isWallpaperActive -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.primary
      },
      modifier = modifier
        .fillMaxWidth()
        .padding(start = 24.dp, end = 24.dp, top = resolvedTop, bottom = 6.dp),
    )
    return
  }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(start = 20.dp, end = 20.dp, top = topPadding, bottom = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      modifier = Modifier.width(5.dp).height(25.dp),
      color = MaterialTheme.colorScheme.primary,
      shape = RoundedCornerShape(
        topStart = if (position == PreferenceSectionPosition.First || position == PreferenceSectionPosition.Single) 7.dp else 2.dp,
        topEnd = if (position == PreferenceSectionPosition.First || position == PreferenceSectionPosition.Single) 7.dp else 2.dp,
        bottomStart = if (position == PreferenceSectionPosition.Last || position == PreferenceSectionPosition.Single) 7.dp else 2.dp,
        bottomEnd = if (position == PreferenceSectionPosition.Last || position == PreferenceSectionPosition.Single) 7.dp else 2.dp,
      ),
      content = {},
    )
    Spacer(modifier = Modifier.width(10.dp))
    val useLightText = LocalLightTextOnWallpaper.current
    val headerTextColor = if (useLightText) Color.White else MaterialTheme.colorScheme.onSurface
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = headerTextColor,
    )
  }
}
