/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.components

import android.os.Build
import app.video.player.ui.components.AppToast as Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.ContentScale
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.browser.profile.rememberProfileAvatar
import app.video.player.presentation.components.AppDropdownMenu as DropdownMenu
import app.video.player.presentation.components.AppDropdownMenuItem as DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import app.video.player.ui.background.SeasonalEvent
import app.video.player.ui.background.rememberSeasonalEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.sp
import app.video.player.R
import app.video.player.ui.components.AppTooltipIconButton
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.presentation.components.captureLiquidGlassBackdrop
import app.video.player.presentation.components.rememberLiquidGlassBackdrop
import app.video.player.presentation.components.rememberSceneGlassBackdrop
import app.video.player.ui.liquidglass.appGlassSurface
import app.video.player.ui.liquidglass.drawShapeTint
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.theme.DarkMode
import app.video.player.ui.theme.AppMotion
import app.video.player.ui.theme.appPressFeedback
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroKeycapPress
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.utils.rememberAppHaptics
import app.video.player.ui.theme.LocalThemeTransitionState
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.onWallpaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import app.video.player.ui.browser.NavigationBarState

private fun Modifier.browserTopBarFocus(enabled: Boolean = true): Modifier =
  tvFocusHighlight(CircleShape, enabled = enabled, focusedScale = 1.06f)

@Composable
private fun SeasonalTitleIcon(event: SeasonalEvent, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val greeting = stringResource(event.greetingRes)
  val toast = remember(context) { Toast.makeText(context.applicationContext, "", Toast.LENGTH_SHORT) }
  DisposableEffect(toast) {
    onDispose { toast.cancel() }
  }
  AppTooltipIconButton(
    tooltipTitle = greeting,
    tooltipDescription = "Tap to view seasonal greeting",
    onClick = {
      toast.setText(greeting)
      toast.withIcon(event.icon)
      toast.show()
    },
    anchorPosition = TooltipAnchorPosition.Below,
    modifier = modifier.size(32.dp).browserTopBarFocus().semantics { contentDescription = greeting },
  ) {
    Text(
      text = event.icon,
      fontSize = 24.sp,
      lineHeight = 28.sp,
      modifier = Modifier.clearAndSetSemantics { },
    )
  }
}

private val OutlinedSettingsIcon: app.video.player.ui.icons.AppIcon by lazy(LazyThreadSafetyMode.NONE) {
  app.video.player.ui.icons.AppIcon(
    ImageVector.Builder(
      name = "OutlinedSettingsGear",
      defaultWidth = 24.dp,
      defaultHeight = 24.dp,
      viewportWidth = 24f,
      viewportHeight = 24f,
    ).apply {
      addPath(
        pathData = PathParser()
          .parsePathString("M12,9 A3,3 0 1,0 12,15 A3,3 0 1,0 12,9 Z")
          .toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      )
      addPath(
        pathData = PathParser()
          .parsePathString(
            "M19.4,15 a1.65,1.65 0 0,0 0.33,1.82 l0.06,0.06 a2,2 0 0,1 -2.83,2.83 l-0.06,-0.06 " +
              "a1.65,1.65 0 0,0 -1.82,-0.33 a1.65,1.65 0 0,0 -1,1.51 V21 a2,2 0 0,1 -4,0 v-0.09 " +
              "a1.65,1.65 0 0,0 -1,-1.51 a1.65,1.65 0 0,0 -1.82,0.33 l-0.06,0.06 a2,2 0 0,1 -2.83,-2.83 " +
              "l0.06,-0.06 a1.65,1.65 0 0,0 0.33,-1.82 a1.65,1.65 0 0,0 -1.51,-1 H3 a2,2 0 0,1 0,-4 h0.09 " +
              "a1.65,1.65 0 0,0 1.51,-1 a1.65,1.65 0 0,0 -0.33,-1.82 l-0.06,-0.06 a2,2 0 0,1 2.83,-2.83 " +
              "l0.06,0.06 a1.65,1.65 0 0,0 1.82,0.33 h0.01 a1.65,1.65 0 0,0 1,-1.51 V3 a2,2 0 0,1 4,0 v0.09 " +
              "a1.65,1.65 0 0,0 1,1.51 a1.65,1.65 0 0,0 1.82,-0.33 l0.06,-0.06 a2,2 0 0,1 2.83,2.83 " +
              "l-0.06,0.06 a1.65,1.65 0 0,0 -0.33,1.82 v0.01 a1.65,1.65 0 0,0 1.51,1 H21 a2,2 0 0,1 0,4 " +
              "h-0.09 a1.65,1.65 0 0,0 -1.51,1 z",
          )
          .toNodes(),
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
      )
    }.build(),
  )
}

@Composable
fun TopBarIslandDivider(modifier: Modifier = Modifier) {
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val isDark = rememberSurfaceIsDark()
  val isBoldStyled = retro != null || sig != null
  val color = when {
    retro != null -> retro.border.copy(alpha = 0.92f)
    sig != null -> sig.border.copy(alpha = 0.92f)
    isDark -> Color.White.copy(alpha = 0.18f)
    else -> Color.Black.copy(alpha = 0.14f)
  }
  Box(
    modifier = modifier
      .padding(horizontal = 2.dp)
      .width(if (isBoldStyled) 1.5.dp else 1.dp)
      .height(if (isBoldStyled) 22.dp else 20.dp)
      .background(color),
  )
}

private val LocalInsideSplitIsland = compositionLocalOf { false }

/**
 * Top-bar action matching the built-in [BrowserTopBar] actions (touch target, spacing, 24dp icon,
 * TV focus), for screens that add their own actions via `additionalActions`.
 */
@Composable
private fun Modifier.retroTopBarButtonChrome(): Modifier {
  if (LocalInsideSplitIsland.current) return this.size(38.dp)
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull() ?: return this
  val square = RoundedCornerShape(0.dp)
  return this
    .padding(horizontal = 3.dp)
    .padding(end = 2.dp, bottom = 2.dp)
    .retroHardShadow(style, offset = 2.dp)
    .size(36.dp)
    .background(retro.surfaceAlt, square)
    .border(1.5.dp, retro.border, square)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTopBarActionButton(
  icon: app.video.player.ui.icons.AppIcon,
  contentDescription: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color = Color.Unspecified,
  tooltipDescription: String? = null,
) {
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val effectiveTint =
    when {
      retro != null -> retro.ink
      tint != Color.Unspecified -> tint
      sig != null -> sig.ink
      else -> MaterialTheme.colorScheme.secondary.onWallpaper()
    }
  val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val insideIsland = LocalInsideSplitIsland.current
  AppTooltipIconButton(
    tooltipTitle = contentDescription ?: "",
    tooltipDescription = tooltipDescription,
    onClick = onClick,
    anchorPosition = TooltipAnchorPosition.Below,
    interactionSource = interactionSource,
    modifier = modifier
      .padding(horizontal = if (insideIsland) 0.dp else 2.dp)
      .retroKeycapPress(interactionSource, enabled = retro != null && !insideIsland)
      .retroTopBarButtonChrome()
      .browserTopBarFocus(),
  ) {
    Icon(
      icon,
      contentDescription = contentDescription,
      modifier = Modifier.size(if (insideIsland) 21.dp else if (retro != null) 20.dp else 24.dp),
      tint = effectiveTint,
    )
  }
}

/**
 * Unified top bar for browser screens that switches between normal and selection modes
 */
@androidx.compose.runtime.Immutable
data class TopBarSubCategoryOption(
  val label: String,
  val icon: app.video.player.ui.icons.AppIcon,
  val selected: Boolean,
  val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTopBar(
  title: String,
  isInSelectionMode: Boolean,
  selectedCount: Int,
  totalCount: Int,
  onCancelSelection: () -> Unit,
  modifier: Modifier = Modifier,
  onBackClick: (() -> Unit)? = null,
  onSortClick: (() -> Unit)? = null,
  onSearchClick: (() -> Unit)? = null,
  onSettingsClick: (() -> Unit)? = null,
  onDeleteClick: (() -> Unit)? = null,
  onRenameClick: (() -> Unit)? = null,
  isSingleSelection: Boolean = false,
  onInfoClick: (() -> Unit)? = null,
  onShareClick: (() -> Unit)? = null,
  onPlayClick: (() -> Unit)? = null,
  onBlacklistClick: (() -> Unit)? = null,
  onSelectAll: (() -> Unit)? = null,
  onInvertSelection: (() -> Unit)? = null,
  onDeselectAll: (() -> Unit)? = null,
  preSearchActions: @Composable RowScope.() -> Unit = { },
  postSearchActions: @Composable RowScope.() -> Unit = { },
  additionalActions: @Composable RowScope.() -> Unit = { },
  titleTrailing: (@Composable RowScope.() -> Unit)? = null,
  onTitleLongPress: (() -> Unit)? = null,
  onTitleDoubleTap: (() -> Unit)? = null,
  onMoveToSecureClick: (() -> Unit)? = null,
  useRemoveIcon: Boolean = false,
  onRestoreClick: (() -> Unit)? = null,
  colors: TopAppBarColors? = null,
  forceHeadlineSmall: Boolean = false,
  showBetaBadge: Boolean = false,
  customTitle: (@Composable () -> Unit)? = null,
  subCategoryContent: (@Composable () -> Unit)? = null,
  subCategoryVisible: Boolean = true,
  subCategoryDropdownOptions: List<TopBarSubCategoryOption>? = null,
  showActionsIsland: Boolean = true,
  topBarScrimProgress: Float? = null,
) {
  val reducedMotion = AppMotion.shouldReduceMotion()
  val haptics = rememberAppHaptics()
  AnimatedContent(
    targetState = isInSelectionMode,
    modifier = modifier,
    transitionSpec = {
      val enter = fadeIn(tween(if (reducedMotion) 0 else 180))
      val exit = fadeOut(tween(if (reducedMotion) 0 else 100))
      if (reducedMotion) {
        (enter togetherWith exit).using(null)
      } else {
        ((enter + slideInVertically(tween(180)) { it / 10 }) togetherWith exit).using(null)
      }
    },
    label = "browserToolbarMode",
  ) { selectionMode ->
    val outgoing = selectionMode != isInSelectionMode
    val toolbarModifier =
      if (outgoing) {
        Modifier.clearAndSetSemantics { }
          .onPreviewKeyEvent { true }
          .pointerInput(Unit) {
            awaitPointerEventScope {
              while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
          }
      } else {
        Modifier
      }
    if (selectionMode) {
      SelectionTopBar(
        selectedCount = selectedCount,
        totalCount = totalCount,
        onCancel = {
          onCancelSelection()
          if (selectedCount > 0) haptics.selection(false)
        },
        onDelete = onDeleteClick,
        onRename = onRenameClick,
        isSingleSelection = isSingleSelection,
        onInfo = onInfoClick,
        onShare = onShareClick,
        onPlay = onPlayClick,
        onBlacklist = onBlacklistClick,
        onSelectAll = onSelectAll,
        onInvertSelection = onInvertSelection,
        onDeselectAll = onDeselectAll,
        onMoveToSecure = onMoveToSecureClick,
        onRestore = onRestoreClick,
        modifier = toolbarModifier,
        useRemoveIcon = useRemoveIcon,
        colors = colors,
        additionalActions = additionalActions,
      )
    } else {
      NormalTopBar(
        title = title,
        onBackClick = onBackClick,
        onSortClick = onSortClick,
        onSearchClick = onSearchClick,
        onSettingsClick = onSettingsClick,
        preSearchActions = preSearchActions,
        postSearchActions = postSearchActions,
        additionalActions = additionalActions,
        titleTrailing = titleTrailing,
        modifier = toolbarModifier,
        onTitleLongPress = onTitleLongPress,
        onTitleDoubleTap = onTitleDoubleTap,
        colors = colors,
        forceHeadlineSmall = forceHeadlineSmall,
        showBetaBadge = showBetaBadge,
        customTitle = customTitle,
        subCategoryContent = subCategoryContent,
        subCategoryVisible = subCategoryVisible,
        subCategoryDropdownOptions = subCategoryDropdownOptions,
        showActionsIsland = showActionsIsland,
        topBarScrimProgress = topBarScrimProgress,
      )
    }
  }
}

/**
 * CompositionLocals wiring real Haze / Liquid Glass backdrop blur and top scroll clearance
 * between a browser [Scaffold] body and [BrowserTopBar].
 */
val LocalBrowserTopBarHazeState = compositionLocalOf<HazeState?> { null }
val LocalBrowserTopBarKyantBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalBrowserTopBarContentPadding = compositionLocalOf { 0.dp }

/** Strips top padding from [Scaffold] insets so lists scroll underneath [BrowserTopBar] while preserving side/bottom insets. */
@Composable
fun PaddingValues.withoutTop(): PaddingValues {
  val dir = LocalLayoutDirection.current
  return PaddingValues(
    start = calculateStartPadding(dir),
    top = 0.dp,
    end = calculateEndPadding(dir),
    bottom = calculateBottomPadding(),
  )
}

/**
 * Provides a dedicated [HazeState] and [Backdrop] scoped to a screen's scrollable body so
 * [BrowserTopBar] can blur scrolling content behind it without creating a cyclic RenderNode.
 */
@Composable
fun ProvideBrowserTopBarBackdrop(
  content: @Composable (sourceModifier: Modifier) -> Unit,
) {
  val glassActive = liquidGlassActive()
  val satinActive = app.video.player.ui.liquidglass.frostedSatinActive()
  val hazeState = rememberHazeState()
  val liquidBackdrop = rememberLiquidGlassBackdrop().takeIf { glassActive || satinActive }
  val sourceModifier =
    Modifier
      .captureLiquidGlassBackdrop(liquidBackdrop)
      .then(
        if (!glassActive && !satinActive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          Modifier.hazeSource(hazeState)
        } else {
          Modifier
        },
      )
  CompositionLocalProvider(
    LocalBrowserTopBarHazeState provides hazeState,
    LocalBrowserTopBarKyantBackdrop provides liquidBackdrop,
  ) {
    content(sourceModifier)
  }
}

/**
 * Full Navigation Bar style frosted blur surface + curved bottom hairline divider for the browser
 * top bar, mirroring [BottomNavigationBarStyle.HorizonColorBeamDock] / [NavigationGlassSurface].
 */
@Composable
internal fun Modifier.fullDockedTopBarSurface(
  bottomCornerRadius: Dp = 24.dp,
): Modifier {
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = interfaceStyle.retroPaletteOrNull()
  val sigPalette = interfaceStyle.signaturePaletteOrNull()
  val effectiveBottomRadius = when {
    retroPalette != null -> 0.dp
    sigPalette != null -> sigPalette.cardCornerRadius
    else -> bottomCornerRadius
  }
  val shape = RoundedCornerShape(
    topStart = 0.dp,
    topEnd = 0.dp,
    bottomStart = effectiveBottomRadius,
    bottomEnd = effectiveBottomRadius,
  )
  val wallpaperActive = LocalAppWallpaperActive.current
  val glassActive = liquidGlassActive()
  val hazeState = LocalBrowserTopBarHazeState.current
  val kyantBackdrop = LocalBrowserTopBarKyantBackdrop.current
  val sceneBackdrop = rememberSceneGlassBackdrop(kyantBackdrop)
  val glassSettings = rememberLiquidGlassSettings()
  val borderScale = rememberSurfaceBorderScale()
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val usesBlur = interfaceStyle.usesBlurBackdrop
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val isDark = rememberSurfaceIsDark()
  val isAmoledBlack = MaterialTheme.colorScheme.background == Color.Black
  val preferences = koinInject<AppearancePreferences>()
  val navGlowPref by preferences.navigationBarGlow.collectAsState()
  val primaryColor = MaterialTheme.colorScheme.primary

  val canRealBlur =
    usesBlur && ((glassActive && sceneBackdrop != null) ||
      (!glassActive && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S))

  // Translucent frosted glass tint so scrolling content visibly blurs through the top bar,
  // even over custom wallpapers and AMOLED pure-black mode (matching the bottom FullDocked bar).
  val frostedTint = when {
    !usesBlur -> interfaceStyle.styledSolidBackground(isDark, MaterialTheme.colorScheme.surfaceContainer, wallpaperActive)
    isSatin ->
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (wallpaperActive) 0.50f else if (isDark) 0.68f else 0.80f,
      )
    wallpaperActive -> Color.Black.copy(alpha = if (canRealBlur) 0.24f else 0.42f)
    isAmoledBlack -> Color(0xFF14171E).copy(alpha = if (canRealBlur) 0.52f else 0.84f)
    isDark -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (canRealBlur) 0.56f else 0.86f)
    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (canRealBlur) 0.68f else 0.88f)
  }
  val blurFallbackBg = when {
    wallpaperActive -> Color.Transparent
    isDark -> Color(0xFF0D0F14).copy(alpha = if (isSatin) 0.80f else 0.68f)
    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isSatin) 0.86f else 0.78f)
  }
  val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
  val blurStyle = remember(blurFallbackBg, isTablet, isSatin) {
    HazeBlurStyle {
      blurRadius(if (isSatin) 26.dp else if (isTablet) 16.dp else 28.dp)
      backgroundColor(blurFallbackBg)
      colorEffects(listOf(HazeColorEffect.tint(Color.Transparent)))
      noiseFactor(0f)
    }
  }
  val styledSolidBorder = interfaceStyle.styledBorderStroke(isDark, borderScale)

  if (retroPalette != null) {
    // Option A — Cartridge Deck: edge-to-edge 0dp bar with 2dp bottom border and 3dp hard shadow.
    return this
      .padding(bottom = 3.dp)
      .drawWithContent {
        val shadowPx = 3.dp.toPx()
        drawRect(
          color = retroPalette.shadow,
          topLeft = Offset(0f, size.height),
          size = androidx.compose.ui.geometry.Size(size.width, shadowPx),
        )
        drawContent()
        val borderPx = 2.dp.toPx()
        drawRect(
          color = retroPalette.border,
          topLeft = Offset(0f, size.height - borderPx),
          size = androidx.compose.ui.geometry.Size(size.width, borderPx),
        )
      }
      .background(retroPalette.surface)
  }

  if (sigPalette != null) {
    val barShape = RoundedCornerShape(
      topStart = 0.dp,
      topEnd = 0.dp,
      bottomStart = effectiveBottomRadius,
      bottomEnd = effectiveBottomRadius,
    )
    return this
      .then(if (sigPalette.hardShadowColor != null) Modifier.padding(bottom = 3.dp) else Modifier)
      .clip(barShape)
      .background(sigPalette.surface, barShape)
      .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = effectiveBottomRadius))
      .drawWithCache {
        val r = effectiveBottomRadius.toPx().coerceIn(0f, minOf(size.width / 2f, size.height))
        val strokeW = sigPalette.borderWidth.toPx().coerceAtLeast(1f)
        val half = strokeW / 2f
        val edgePath = Path().apply {
          if (r > half) {
            moveTo(half, size.height - r)
            arcTo(
              rect = Rect(half, size.height - 2f * r + half, 2f * r - half, size.height - half),
              startAngleDegrees = 180f,
              sweepAngleDegrees = -90f,
              forceMoveTo = false,
            )
            lineTo(size.width - r, size.height - half)
            arcTo(
              rect = Rect(size.width - 2f * r + half, size.height - 2f * r + half, size.width - half, size.height - half),
              startAngleDegrees = 90f,
              sweepAngleDegrees = -90f,
              forceMoveTo = false,
            )
          } else {
            moveTo(0f, size.height - half)
            lineTo(size.width, size.height - half)
          }
        }
        val edgeStroke = Stroke(width = strokeW, cap = StrokeCap.Butt)
        onDrawWithContent {
          drawContent()
          drawPath(path = edgePath, color = sigPalette.border, style = edgeStroke)
        }
      }
  }

  return this
    .clip(shape)
    .then(
      when {
        !usesBlur -> {
          Modifier
            .background(frostedTint, shape)
            .then(if (styledSolidBorder != null) Modifier.border(styledSolidBorder, shape) else Modifier)
        }
        (glassActive || isSatin) && sceneBackdrop != null -> {
          Modifier.drawBackdrop(
            backdrop = sceneBackdrop,
            shape = { shape },
            effects = {
              liquidGlassEffects(
                glassSettings,
                blurRadius = if (isSatin) 26.dp.toPx() else 14.dp.toPx(),
                refractionHeight = 16.dp.toPx(),
                refractionAmount = 20.dp.toPx(),
                vibrant = !isSatin,
                refractionEnabled = !reducedMotion,
              )
            },
            highlight = { glassSettings.highlight(Highlight.Ambient.copy(alpha = 0f)) },
            shadow = { Shadow(radius = 0.dp, color = Color.Transparent) },
            onDrawSurface = { drawShapeTint(shape, glassSettings.surfaceColor(frostedTint)) },
          )
        }
        glassActive -> {
          Modifier.appGlassSurface(
            shape = shape,
            containerColor = frostedTint,
            enabled = true,
          )
        }
        hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
          Modifier
            .hazeBlur(input = HazeInput.Sources(hazeState), style = blurStyle)
            .background(frostedTint, shape)
        }
        else -> Modifier.background(frostedTint, shape)
      },
    )
    .drawWithCache {
      if (size.width <= 0f || size.height <= 0f) {
        return@drawWithCache onDrawWithContent { drawContent() }
      }
      val r = bottomCornerRadius.toPx().coerceIn(0f, minOf(size.width / 2f, size.height))
      val strokeHalf = 0.4.dp.toPx()
      val hairlineColor = if (isDark || wallpaperActive) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
      val bottomEdgePath = Path().apply {
        if (r > strokeHalf) {
          moveTo(strokeHalf, size.height - r)
          arcTo(
            rect = Rect(strokeHalf, size.height - 2f * r + strokeHalf, 2f * r - strokeHalf, size.height - strokeHalf),
            startAngleDegrees = 180f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
          )
          lineTo(size.width - r, size.height - strokeHalf)
          arcTo(
            rect = Rect(size.width - 2f * r + strokeHalf, size.height - 2f * r + strokeHalf, size.width - strokeHalf, size.height - strokeHalf),
            startAngleDegrees = 90f,
            sweepAngleDegrees = -90f,
            forceMoveTo = false,
          )
        } else {
          moveTo(0f, size.height - strokeHalf)
          lineTo(size.width, size.height - strokeHalf)
        }
      }
      val hairlineStroke = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round)
      val glowStroke = if (navGlowPref) Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round) else null
      val glowBrush =
        if (navGlowPref) {
          Brush.horizontalGradient(
            0.0f to Color.Transparent,
            0.15f to primaryColor.copy(alpha = 0.10f),
            0.5f to primaryColor.copy(alpha = 0.24f),
            0.85f to primaryColor.copy(alpha = 0.10f),
            1.0f to Color.Transparent,
          )
        } else {
          null
        }
      onDrawWithContent {
        drawContent()
        drawPath(
          path = bottomEdgePath,
          color = hairlineColor,
          style = hairlineStroke,
        )
        if (glowBrush != null && glowStroke != null) {
          drawPath(
            path = bottomEdgePath,
            brush = glowBrush,
            style = glowStroke,
          )
        }
      }
    }
}

/**
 * Separate floating glass blur / Liquid Glass capsule surface for browser sub-category strips
 * (Movies, Music, YouTube) rendered below the unified [fullDockedTopBarSurface] top bar.
 */
@Composable
internal fun Modifier.subCategoryGlassSurface(
  shape: Shape = CircleShape,
): Modifier {
  val wallpaperActive = LocalAppWallpaperActive.current
  val glassActive = liquidGlassActive()
  val hazeState = LocalBrowserTopBarHazeState.current
  val kyantBackdrop = LocalBrowserTopBarKyantBackdrop.current
  val sceneBackdrop = rememberSceneGlassBackdrop(kyantBackdrop)
  val glassSettings = rememberLiquidGlassSettings()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val borderScale = rememberSurfaceBorderScale()
  val isSatin = interfaceStyle == SurfaceInterfaceStyle.FrostedSatin
  val usesBlur = interfaceStyle.usesBlurBackdrop
  val reducedMotion = AppMotion.shouldReduceMotion() || isSatin
  val isDark = rememberSurfaceIsDark()
  val isAmoledBlack = MaterialTheme.colorScheme.background == Color.Black

  val canRealBlur =
    usesBlur && ((glassActive && sceneBackdrop != null) ||
      (!glassActive && hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S))

  val frostedTint = when {
    !usesBlur -> interfaceStyle.styledSolidBackground(isDark, MaterialTheme.colorScheme.surfaceContainer, wallpaperActive)
    isSatin ->
      MaterialTheme.colorScheme.surfaceContainerHigh.copy(
        alpha = if (wallpaperActive) 0.50f else if (isDark) 0.68f else 0.80f,
      )
    wallpaperActive -> Color.Black.copy(alpha = if (canRealBlur) 0.24f else 0.42f)
    isAmoledBlack -> Color(0xFF14171E).copy(alpha = if (canRealBlur) 0.50f else 0.84f)
    isDark -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (canRealBlur) 0.52f else 0.86f)
    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (canRealBlur) 0.64f else 0.88f)
  }
  val blurFallbackBg = when {
    wallpaperActive -> Color.Transparent
    isDark -> Color(0xFF0D0F14).copy(alpha = if (isSatin) 0.80f else 0.64f)
    else -> MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isSatin) 0.86f else 0.76f)
  }
  val isTablet = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
  val blurStyle = remember(blurFallbackBg, isTablet, isSatin) {
    HazeBlurStyle {
      blurRadius(if (isSatin) 26.dp else if (isTablet) 16.dp else 26.dp)
      backgroundColor(blurFallbackBg)
      colorEffects(listOf(HazeColorEffect.tint(Color.Transparent)))
      noiseFactor(0f)
    }
  }
  val styledSolidBorder = interfaceStyle.styledBorderStroke(isDark, borderScale)
  val hairlineColor =
    if (isDark || wallpaperActive) {
      Color.White.copy(alpha = 0.14f)
    } else {
      Color.Black.copy(alpha = 0.09f)
    }
  val glassShape = remember { Capsule() }

  return when {
    !usesBlur -> {
      val retroPal = interfaceStyle.retroPaletteOrNull()
      val sigPal = interfaceStyle.signaturePaletteOrNull()
      val effectiveShape = when {
        retroPal != null -> RoundedCornerShape(0.dp)
        sigPal != null -> RoundedCornerShape(sigPal.controlCornerRadius)
        else -> shape
      }
      val effectiveBg = retroPal?.surfaceAlt ?: sigPal?.surfaceAlt ?: frostedTint
      val effectiveBorder = if (retroPal != null) BorderStroke(2.dp, retroPal.border) else styledSolidBorder
      val useDashed = sigPal?.useDashedBorders == true
      this
        .then(
          when {
            retroPal != null -> Modifier.retroHardShadow(interfaceStyle, offset = 2.dp)
            sigPal?.hardShadowColor != null ->
              Modifier.neoBrutalShadow(interfaceStyle, offset = 2.dp, cornerRadius = sigPal.controlCornerRadius)
            else -> Modifier
          },
        )
        .clip(effectiveShape)
        .background(effectiveBg, effectiveShape)
        .then(Modifier.softClayHighlight(interfaceStyle, cornerRadius = sigPal?.controlCornerRadius ?: 0.dp))
        .then(
          when {
            useDashed ->
              Modifier.voidDashedBorder(
                enabled = true,
                color = sigPal.border,
                cornerRadius = sigPal.controlCornerRadius,
                strokeWidth = sigPal.borderWidth,
              )
            effectiveBorder != null -> Modifier.border(effectiveBorder, effectiveShape)
            else -> Modifier
          },
        )
    }
    (glassActive || isSatin) && sceneBackdrop != null -> {
      this.drawBackdrop(
        backdrop = sceneBackdrop,
        shape = { glassShape },
        effects = {
          liquidGlassEffects(
            glassSettings,
            blurRadius = if (isSatin) 26.dp.toPx() else 12.dp.toPx(),
            refractionHeight = 14.dp.toPx(),
            refractionAmount = 20.dp.toPx(),
            vibrant = !isSatin,
            refractionEnabled = !reducedMotion,
          )
        },
        highlight = {
          glassSettings.highlight(
            Highlight.Ambient.copy(alpha = if (isSatin) 0.08f else if (reducedMotion) 0.28f else 0.52f),
          )
        },
        shadow = {
          Shadow(
            radius = if (isSatin) 2.dp else 8.dp,
            color = Color.Black.copy(alpha = if (isSatin) 0.06f else 0.16f),
          )
        },
        innerShadow = {
          InnerShadow(
            radius = 2.dp,
            color = Color.White.copy(alpha = if (isSatin) 0.0f else 0.14f),
          )
        },
        onDrawSurface = {
          drawShapeTint(glassShape, glassSettings.surfaceColor(frostedTint))
        },
      )
    }
    glassActive -> {
      this.appGlassSurface(
        shape = shape,
        containerColor = frostedTint,
        enabled = true,
      )
    }
    hazeState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
      this
        .clip(shape)
        .hazeBlur(input = HazeInput.Sources(hazeState), style = blurStyle)
        .background(frostedTint, shape)
        .border(0.8.dp, hairlineColor, shape)
    }
    else -> {
      this
        .clip(shape)
        .background(frostedTint, shape)
        .border(0.8.dp, hairlineColor, shape)
    }
  }
}

/**
 * Option A soft vertical fade painted directly behind [BrowserTopBar] islands so scrolled feeds
 * dissolve smoothly from the status bar through the top bar without tinting the islands themselves.
 */
@Composable
private fun Modifier.topBarSoftFadeScrim(
  tailExtension: Dp = 28.dp,
  scrimProgress: Float? = null,
): Modifier {
  val wallpaperActive = LocalAppWallpaperActive.current
  val isDark = rememberSurfaceIsDark()
  val baseColor =
    when {
      wallpaperActive && isDark -> Color.Black
      wallpaperActive -> Color.White
      else -> MaterialTheme.colorScheme.background
    }
  val progress = scrimProgress?.coerceIn(0f, 1f) ?: 1f
  val isControlled = scrimProgress != null
  // Keep scrim strong across the entire floating pill row & inter-pill gap so scrolled text never peeks through.
  val peakAlpha = (if (wallpaperActive) if (isControlled) 0.92f else 0.96f else 1.0f) * progress
  val midAlpha = (if (wallpaperActive) if (isControlled) 0.86f else 0.92f else if (isControlled) 0.98f else 0.99f) * progress
  val lowAlpha = (if (wallpaperActive) if (isControlled) 0.48f else 0.56f else 0.65f) * progress
  return drawWithCache {
    val totalHeight = size.height + tailExtension.toPx()
    val brush =
      if (totalHeight > 0f && progress > 0.001f) {
        if (isControlled) {
          Brush.verticalGradient(
            0.0f to baseColor.copy(alpha = peakAlpha),
            0.62f to baseColor.copy(alpha = midAlpha),
            0.84f to baseColor.copy(alpha = lowAlpha),
            1.0f to Color.Transparent,
            startY = 0f,
            endY = totalHeight,
          )
        } else {
          Brush.verticalGradient(
            0.0f to baseColor.copy(alpha = peakAlpha),
            0.66f to baseColor.copy(alpha = midAlpha),
            0.85f to baseColor.copy(alpha = lowAlpha),
            1.0f to Color.Transparent,
            startY = 0f,
            endY = totalHeight,
          )
        }
      } else {
        null
      }
    onDrawBehind {
      if (brush != null) {
        drawRect(
          brush = brush,
          topLeft = Offset.Zero,
          size = androidx.compose.ui.geometry.Size(size.width, totalHeight),
        )
      }
    }
  }
}

/**
 * Normal mode top bar
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NormalTopBar(
  title: String,
  onBackClick: (() -> Unit)?,
  onSortClick: (() -> Unit)?,
  onSearchClick: (() -> Unit)?,
  onRequestClick: (() -> Unit)? = null,
  onSettingsClick: (() -> Unit)?,
  preSearchActions: @Composable RowScope.() -> Unit = { },
  postSearchActions: @Composable RowScope.() -> Unit = { },
  additionalActions: @Composable RowScope.() -> Unit,
  titleTrailing: (@Composable RowScope.() -> Unit)? = null,
  modifier: Modifier = Modifier,
  onTitleLongPress: (() -> Unit)?,
  onTitleDoubleTap: (() -> Unit)? = null,
  colors: TopAppBarColors? = null,
  forceHeadlineSmall: Boolean = false,
  showBetaBadge: Boolean = false,
  customTitle: (@Composable () -> Unit)? = null,
  subCategoryContent: (@Composable () -> Unit)? = null,
  subCategoryVisible: Boolean = true,
  subCategoryDropdownOptions: List<TopBarSubCategoryOption>? = null,
  showActionsIsland: Boolean = true,
  topBarScrimProgress: Float? = null,
) {
  val preferences = koinInject<AppearancePreferences>()
  val isMainTabPage = app.video.player.ui.browser.LocalIsMainTabPage.current
  val showProfileTab by preferences.showProfileTab.collectAsState()
  val showNetworkTab by preferences.showNetworkTab.collectAsState()
  val isOnlyHomeFilesTab = !showProfileTab && !showNetworkTab
  val showTopBarSearch = true
  val profileName by preferences.profileName.collectAsState()
  val profileImagePath by preferences.profileImagePath.collectAsState()
  val profileAvatar = rememberProfileAvatar(profileImagePath)
  val isProfileActiveInNavBar = showProfileTab
  val showProfilePictureInSettings = profileAvatar != null && !isProfileActiveInNavBar
  val appName = stringResource(R.string.app_name)
  val effectiveTitle = if (title == appName && profileName.isNotBlank()) profileName else title
  val wallpaperActive = LocalAppWallpaperActive.current
  val darkMode by preferences.darkMode.collectAsState()
  val darkTheme = isSystemInDarkTheme()
  val themeTransition = LocalThemeTransitionState.current
  val coroutineScope = rememberCoroutineScope()
  val seasonalEvent = rememberSeasonalEvent()

  // Track title bounds for animation position
  val titleBounds = remember { mutableStateOf(Rect.Zero) }

  // Helper function to toggle dark mode
  fun toggleDarkMode() {
    when (darkMode) {
      DarkMode.System ->
        if (darkTheme) {
          preferences.darkMode.set(DarkMode.Light)
        } else {
          preferences.darkMode.set(DarkMode.Dark)
        }
      DarkMode.Light ->
        if (darkTheme) {
          preferences.darkMode.set(DarkMode.System)
        } else {
          preferences.darkMode.set(DarkMode.Dark)
        }
      DarkMode.Dark ->
        if (darkTheme) {
          preferences.darkMode.set(DarkMode.Light)
        } else {
          preferences.darkMode.set(DarkMode.System)
        }
    }
  }

  val currentOnTitleLongPress by rememberUpdatedState(onTitleLongPress)
  val currentOnTitleDoubleTap by rememberUpdatedState(onTitleDoubleTap)
  val currentOnTitleTap by rememberUpdatedState(
    newValue = { localOffset: Offset ->
      if (themeTransition?.isAnimating != true) {
        val windowOffset =
          Offset(
            titleBounds.value.left + localOffset.x,
            titleBounds.value.top + localOffset.y,
          )
        themeTransition?.startTransition(windowOffset)
        coroutineScope.launch {
          delay(50)
          toggleDarkMode()
        }
      }
    },
  )

  val reducedIslandMotion = AppMotion.shouldReduceMotion()
  val islandHeight = 46.dp
  val barInsets = TopAppBarDefaults.windowInsets
  val hasSubCategoryDropdown = !subCategoryDropdownOptions.isNullOrEmpty()
  var subCategoryMenuExpanded by remember { mutableStateOf(false) }
  val selectedSubCategoryOption = remember(subCategoryDropdownOptions) {
    subCategoryDropdownOptions?.firstOrNull { it.selected }
  }
  val titleDisplayText = selectedSubCategoryOption?.label ?: effectiveTitle
  val dropdownChevronRotation by animateFloatAsState(
    targetValue = if (subCategoryMenuExpanded) 180f else 0f,
    animationSpec = tween(durationMillis = if (reducedIslandMotion) 0 else 180),
    label = "sub_cat_dropdown_chevron",
  )

  val topBarContent: @Composable (Modifier) -> Unit = { rowModifier ->
    val actionStyle = rememberSurfaceInterfaceStyle()
    val actionRetro = actionStyle.retroPaletteOrNull()
    val actionSig = actionStyle.signaturePaletteOrNull()
    val actionIconTint = actionRetro?.ink ?: actionSig?.ink
    val actionTitleTint = actionRetro?.ink ?: actionSig?.let { if (!it.isDark) it.ink else it.primary }
    val islandShape = when {
      actionRetro != null -> RoundedCornerShape(0.dp)
      actionSig != null -> RoundedCornerShape(actionSig.controlCornerRadius)
      else -> CircleShape
    }
    Row(
      modifier = rowModifier
        .fillMaxWidth()
        .topBarSoftFadeScrim(tailExtension = 28.dp, scrimProgress = topBarScrimProgress)
        .windowInsetsPadding(barInsets)
        .padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Left Island: Optional Back + Expressive Title (or interactive Sub-Category Dropdown)
      Box(modifier = Modifier.weight(1f, fill = false)) {
        Box(
          modifier = Modifier
            .height(islandHeight)
            .subCategoryGlassSurface(islandShape)
            .clip(islandShape)
            .then(
              if (hasSubCategoryDropdown && customTitle == null) {
                Modifier.clickable { subCategoryMenuExpanded = true }
              } else {
                Modifier
              },
            ),
          contentAlignment = Alignment.CenterStart,
        ) {
          CompositionLocalProvider(LocalInsideSplitIsland provides true) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier.padding(
                start = if (onBackClick != null) 4.dp else 16.dp,
                end = when {
                  customTitle != null -> 12.dp
                  hasSubCategoryDropdown -> 10.dp
                  else -> 16.dp
                },
              ),
            ) {
              if (onBackClick != null) {
                val navInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                AppTooltipIconButton(
                  tooltipTitle = stringResource(R.string.back),
                  tooltipDescription = "Return to previous view",
                  onClick = onBackClick,
                  anchorPosition = TooltipAnchorPosition.Below,
                  interactionSource = navInteraction,
                  modifier = Modifier
                    .size(36.dp)
                    .browserTopBarFocus(),
                ) {
                  Icon(
                    Icons.RoundedFilled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier.size(20.dp),
                    tint = actionIconTint ?: MaterialTheme.colorScheme.secondary.onWallpaper(),
                  )
                }
                Spacer(modifier = Modifier.width(2.dp))
                TopBarIslandDivider()
                Spacer(modifier = Modifier.width(6.dp))
              }
              if (customTitle != null) {
                customTitle()
              } else {
                val betaBadgeSuffix =
                  if (showBetaBadge && selectedSubCategoryOption == null) {
                    stringResource(R.string.ui_beta_badge_suffix)
                  } else {
                    ""
                  }
                val titleModifier =
                  if (hasSubCategoryDropdown) {
                    Modifier.pointerInput(onTitleLongPress != null, onTitleDoubleTap != null) {
                      detectTapGestures(
                        onTap = { subCategoryMenuExpanded = true },
                        onDoubleTap =
                          if (onTitleDoubleTap != null) {
                            { currentOnTitleDoubleTap?.invoke() }
                          } else {
                            null
                          },
                        onLongPress =
                          if (onTitleLongPress != null) {
                            { currentOnTitleLongPress?.invoke() }
                          } else {
                            null
                          },
                      )
                    }
                  } else {
                    Modifier
                      .onGloballyPositioned { coordinates ->
                        titleBounds.value = coordinates.boundsInWindow()
                      }.pointerInput(onTitleLongPress != null, onTitleDoubleTap != null) {
                        detectTapGestures(
                          onTap = { currentOnTitleTap(it) },
                          onDoubleTap =
                            if (onTitleDoubleTap != null) {
                              { currentOnTitleDoubleTap?.invoke() }
                            } else {
                              null
                            },
                          onLongPress =
                            if (onTitleLongPress != null) {
                              { currentOnTitleLongPress?.invoke() }
                            } else {
                              null
                            },
                        )
                      }
                  }

                Box(
                  modifier = Modifier
                    .weight(1f, fill = false)
                    .heightIn(min = 38.dp)
                    .then(titleModifier),
                  contentAlignment = Alignment.CenterStart,
                ) {
                  Text(
                    buildAnnotatedString {
                      append(titleDisplayText)
                      if (betaBadgeSuffix.isNotEmpty()) {
                        withStyle(
                          SpanStyle(
                            fontSize = MaterialTheme.typography.labelSmall.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            baselineShift = BaselineShift.Superscript,
                          ),
                        ) {
                          append(betaBadgeSuffix)
                        }
                      }
                    },
                    style =
                      if (forceHeadlineSmall) {
                        MaterialTheme.typography.titleMediumEmphasized.copy(fontWeight = FontWeight.ExtraBold)
                      } else {
                        MaterialTheme.typography.titleLargeEmphasized.copy(fontWeight = FontWeight.ExtraBold)
                      },
                    color = actionTitleTint ?: MaterialTheme.colorScheme.primary.onWallpaper(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                if (hasSubCategoryDropdown) {
                  Spacer(modifier = Modifier.width(2.dp))
                  Icon(
                    imageVector = Icons.RoundedFilled.ArrowDropDown,
                    contentDescription = "Switch section",
                    tint = actionTitleTint ?: MaterialTheme.colorScheme.primary.onWallpaper(),
                    modifier = Modifier
                      .size(22.dp)
                      .graphicsLayer { rotationZ = dropdownChevronRotation },
                  )
                }
                if (seasonalEvent != null && onBackClick == null && !hasSubCategoryDropdown) {
                  SeasonalTitleIcon(event = seasonalEvent, modifier = Modifier.padding(start = 4.dp))
                }
                if (titleTrailing != null) {
                  titleTrailing()
                }
              }
            }
          }
        }

        if (hasSubCategoryDropdown && customTitle == null) {
          val options = subCategoryDropdownOptions.orEmpty()
          DropdownMenu(
            expanded = subCategoryMenuExpanded,
            onDismissRequest = { subCategoryMenuExpanded = false },
            offset = DpOffset(0.dp, 8.dp),
          ) {
            options.forEachIndexed { idx, opt ->
              DropdownMenuItem(
                text = {
                  Text(
                    text = opt.label,
                    fontWeight = if (opt.selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                },
                selected = opt.selected,
                index = idx,
                itemCount = options.size,
                leadingIcon = {
                  Icon(
                    imageVector = opt.icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                  )
                },
                trailingIcon = if (opt.selected) {
                  {
                    Icon(
                      imageVector = Icons.RoundedFilled.Check,
                      contentDescription = null,
                      tint = actionRetro?.primary ?: MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                } else null,
                onClick = {
                  subCategoryMenuExpanded = false
                  opt.onClick()
                },
              )
            }
          }
        }
      }

      if (showActionsIsland) {
        Spacer(modifier = Modifier.width(10.dp))

        // Right Island: Actions + Avatar/Settings grouped cleanly in one floating pill.
        // Apply subCategoryGlassSurface OUTSIDE animateContentSize so clipToBounds never slices Neo-Brutal/Retro hard shadows.
        Box(
          modifier = Modifier
            .height(islandHeight)
            .subCategoryGlassSurface(islandShape),
          contentAlignment = Alignment.Center,
        ) {
          CompositionLocalProvider(LocalInsideSplitIsland provides true) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier = Modifier
                .animateContentSize(
                  animationSpec = if (reducedIslandMotion) tween(0) else spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                  ),
                )
                .padding(horizontal = 5.dp),
            ) {
              val hasSearch = onSearchClick != null && showTopBarSearch
              val hasSort = onSortClick != null
              val hasSettings = onSettingsClick != null
              preSearchActions()
              if (hasSearch) {
                val searchLabel = stringResource(R.string.settings_search_title)
                val searchInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                AppTooltipIconButton(
                  tooltipTitle = searchLabel,
                  tooltipDescription = "Search titles in this view",
                  onClick = onSearchClick,
                  anchorPosition = TooltipAnchorPosition.Below,
                  interactionSource = searchInteraction,
                  modifier = Modifier
                    .size(38.dp)
                    .browserTopBarFocus(),
                ) {
                  Icon(
                    Icons.RoundedFilled.Search,
                    contentDescription = searchLabel,
                    modifier = Modifier.size(21.dp),
                    tint = actionIconTint ?: MaterialTheme.colorScheme.secondary.onWallpaper(),
                  )
                }
                if (hasSort || hasSettings) {
                  TopBarIslandDivider()
                }
              }
              postSearchActions()
              if (hasSort) {
                val sortInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                AppTooltipIconButton(
                  tooltipTitle = stringResource(R.string.sort),
                  tooltipDescription = "Change sorting and layout options",
                  onClick = onSortClick,
                  anchorPosition = TooltipAnchorPosition.Below,
                  interactionSource = sortInteraction,
                  modifier = Modifier
                    .size(38.dp)
                    .browserTopBarFocus(),
                ) {
                  Icon(
                    Icons.RoundedFilled.SortByAlpha,
                    contentDescription = stringResource(R.string.sort),
                    modifier = Modifier.size(21.dp),
                    tint = actionIconTint ?: MaterialTheme.colorScheme.secondary.onWallpaper(),
                  )
                }
                if (hasSettings) {
                  TopBarIslandDivider()
                }
              }
              additionalActions()
              if (hasSettings) {
                val settingsTitle = if (showProfilePictureInSettings) profileName.ifBlank { stringResource(R.string.ui_settings) } else stringResource(R.string.ui_settings)
                val settingsInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                AppTooltipIconButton(
                  tooltipTitle = settingsTitle,
                  tooltipDescription = "Open settings and preferences",
                  onClick = onSettingsClick,
                  anchorPosition = TooltipAnchorPosition.Below,
                  interactionSource = settingsInteraction,
                  modifier = Modifier
                    .size(38.dp)
                    .browserTopBarFocus(),
                ) {
                  if (showProfilePictureInSettings) {
                    val avatarShape = if (actionRetro != null) RoundedCornerShape(0.dp) else CircleShape
                    Image(
                      bitmap = profileAvatar,
                      contentDescription = profileName.ifBlank { stringResource(R.string.ui_settings) },
                      contentScale = ContentScale.Crop,
                      modifier = Modifier
                        .size(if (actionRetro != null) 30.dp else 32.dp)
                        .clip(avatarShape)
                        .border(
                          width = 1.5.dp,
                          color = actionRetro?.border ?: actionSig?.border ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                          shape = avatarShape,
                        ),
                    )
                  } else {
                    Icon(
                      imageVector = OutlinedSettingsIcon,
                      contentDescription = stringResource(R.string.ui_settings),
                      modifier = Modifier.size(20.dp),
                      tint = actionIconTint ?: MaterialTheme.colorScheme.onSurface.onWallpaper(),
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (subCategoryContent != null && !hasSubCategoryDropdown) {
    val reducedMotion = AppMotion.shouldReduceMotion()
    Column(
      modifier = modifier.fillMaxWidth(),
    ) {
      topBarContent(Modifier)
      AnimatedVisibility(
        visible = subCategoryVisible,
        enter = if (reducedMotion) {
          fadeIn(tween(0))
        } else {
          fadeIn(tween(180)) +
            expandVertically(tween(220), expandFrom = Alignment.Top) +
            slideInVertically(tween(220)) { -it / 2 }
        },
        exit = if (reducedMotion) {
          fadeOut(tween(0))
        } else {
          fadeOut(tween(140)) +
            shrinkVertically(tween(190), shrinkTowards = Alignment.Top) +
            slideOutVertically(tween(190)) { -it / 2 }
        },
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier = Modifier
              .wrapContentWidth()
              .animateContentSize(
                animationSpec = if (reducedMotion) {
                  tween(0)
                } else {
                  spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow,
                  )
                },
              )
              .subCategoryGlassSurface(CircleShape),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 3.dp),
              contentAlignment = Alignment.Center,
            ) {
              subCategoryContent()
            }
          }
        }
      }
    }
  } else {
    topBarContent(modifier)
  }
}

class SubCategoryAutoHideState internal constructor() {
  var visible by mutableStateOf(true)
    private set

  private var accumulatedDelta = 0f
  private val toggleThresholdPx = 28f

  fun show() {
    accumulatedDelta = 0f
    visible = true
  }

  val nestedScrollConnection: NestedScrollConnection =
    object : NestedScrollConnection {
      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        val dy = consumed.y
        when {
          dy < -1f -> {
            accumulatedDelta = if (accumulatedDelta < 0f) accumulatedDelta + dy else dy
            if (accumulatedDelta <= -toggleThresholdPx) {
              visible = false
              accumulatedDelta = 0f
            }
          }
          dy > 1f -> {
            accumulatedDelta = if (accumulatedDelta > 0f) accumulatedDelta + dy else dy
            if (accumulatedDelta >= toggleThresholdPx) {
              visible = true
              accumulatedDelta = 0f
            }
          }
        }
        return Offset.Zero
      }
    }
}

@Composable
fun rememberSubCategoryAutoHideState(): SubCategoryAutoHideState =
  remember { SubCategoryAutoHideState() }

/**
 * Compact shared sub-category chip used exclusively by the Music, Movies/Videos, and YouTube
 * top bar sub-category strips (expanding icon pill for the active tab).
 */
@Composable
fun SubCategoryTabChip(
  label: String,
  icon: app.video.player.ui.icons.AppIcon,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val surfaceStyle = rememberSurfaceInterfaceStyle()
  val isDark = rememberSurfaceIsDark()
  val borderScale = rememberSurfaceBorderScale()
  val primary = MaterialTheme.colorScheme.primary
  val onPrimary = MaterialTheme.colorScheme.onPrimary
  val onSurface = MaterialTheme.colorScheme.onSurface
  val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
  val reduceMotion = AppMotion.shouldReduceMotion()
  val chipInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  val chipScale by animateFloatAsState(
    targetValue = if (selected) 1.04f else 0.96f,
    animationSpec = if (reduceMotion) {
      tween(0)
    } else {
      spring(dampingRatio = 0.48f, stiffness = 620f)
    },
    label = "sub_cat_chip_scale",
  )
  val iconPop by animateFloatAsState(
    targetValue = if (selected) 1.10f else 1f,
    animationSpec = if (reduceMotion) {
      tween(0)
    } else {
      spring(dampingRatio = 0.45f, stiffness = 640f)
    },
    label = "sub_cat_icon_pop",
  )

  val retroPalette = surfaceStyle.retroPaletteOrNull()
  val unselectedChipBg = when (surfaceStyle) {
    SurfaceInterfaceStyle.MinimalOutline -> if (isDark) Color(0xFF060608) else Color(0xFFFFFFFF)
    SurfaceInterfaceStyle.AmoledMatte -> if (isDark) Color(0xFF1D1F24) else Color(0xFFDFE2E7)
    SurfaceInterfaceStyle.MaterialExpressive -> MaterialTheme.colorScheme.surfaceContainerHighest
    SurfaceInterfaceStyle.FrostedSatin -> onSurface.copy(alpha = 0.09f)
    SurfaceInterfaceStyle.LiquidGlass -> onSurface.copy(alpha = 0.065f)
    SurfaceInterfaceStyle.Retro,
    SurfaceInterfaceStyle.RetroArcade,
    SurfaceInterfaceStyle.RetroGameBoy,
    SurfaceInterfaceStyle.RetroSnes,
    -> retroPalette?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest
    SurfaceInterfaceStyle.NeoBrutalPop,
    SurfaceInterfaceStyle.VoidDotRed,
    SurfaceInterfaceStyle.SwissStudio,
    SurfaceInterfaceStyle.CozySepiaPaper,
    SurfaceInterfaceStyle.NordicAurora,
    SurfaceInterfaceStyle.BlueprintHud,
    SurfaceInterfaceStyle.SoftClay3D,
    -> surfaceStyle.signaturePaletteOrNull()?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHighest
  }
  val chipBorder: BorderStroke? = when (surfaceStyle) {
    SurfaceInterfaceStyle.MinimalOutline ->
      if (selected) BorderStroke(0.9.dp, primary.copy(alpha = 0.65f)) else null
    SurfaceInterfaceStyle.AmoledMatte,
    SurfaceInterfaceStyle.FrostedSatin,
    SurfaceInterfaceStyle.MaterialExpressive,
    SurfaceInterfaceStyle.LiquidGlass,
    SurfaceInterfaceStyle.Retro,
    SurfaceInterfaceStyle.RetroArcade,
    SurfaceInterfaceStyle.RetroGameBoy,
    SurfaceInterfaceStyle.RetroSnes,
    SurfaceInterfaceStyle.VoidDotRed,
    -> null
    SurfaceInterfaceStyle.NeoBrutalPop,
    SurfaceInterfaceStyle.SwissStudio,
    SurfaceInterfaceStyle.CozySepiaPaper,
    SurfaceInterfaceStyle.NordicAurora,
    SurfaceInterfaceStyle.BlueprintHud,
    SurfaceInterfaceStyle.SoftClay3D,
    -> if (selected) surfaceStyle.styledBorderStroke(isDark, borderScale) else null
  }
  val bg by animateColorAsState(
    targetValue = if (selected) primary else unselectedChipBg,
    animationSpec = AppMotion.Effect.Color,
    label = "sub_cat_exp_bg",
  )
  val fg by animateColorAsState(
    targetValue = if (selected) onPrimary else onSurfaceVariant,
    animationSpec = AppMotion.Effect.Color,
    label = "sub_cat_exp_fg",
  )
  val chipSig = surfaceStyle.signaturePaletteOrNull()
  val chipShape = when {
    retroPalette != null -> RoundedCornerShape(0.dp)
    chipSig != null -> RoundedCornerShape(chipSig.controlCornerRadius)
    else -> CircleShape
  }
  Row(
    modifier = modifier
      .graphicsLayer {
        scaleX = chipScale
        scaleY = chipScale
      }
      .appPressFeedback(chipInteraction, pressedScale = 0.90f, reduceMotion = reduceMotion)
      .height(34.dp)
      .widthIn(min = 36.dp)
      .clip(chipShape)
      .background(bg)
      .then(if (chipBorder != null) Modifier.border(chipBorder, chipShape) else Modifier)
      .voidDashedBorder(
        enabled = surfaceStyle == SurfaceInterfaceStyle.VoidDotRed && !selected,
        color = Color.White.copy(alpha = 0.25f),
        cornerRadius = chipSig?.controlCornerRadius ?: 8.dp,
      )
      .clickable(
        interactionSource = chipInteraction,
        indication = androidx.compose.material3.ripple(bounded = true),
        onClick = onClick,
      )
      .padding(horizontal = if (selected) 13.dp else 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.Center,
  ) {
    app.video.player.ui.icons.Icon(
      imageVector = icon,
      contentDescription = label,
      tint = fg,
      modifier = Modifier
        .size(16.dp)
        .graphicsLayer {
          scaleX = iconPop
          scaleY = iconPop
        },
    )
    AnimatedVisibility(
      visible = selected,
      enter = if (reduceMotion) EnterTransition.None else fadeIn(tween(140)) + expandHorizontally(spring(dampingRatio = 0.72f, stiffness = 480f)),
      exit = if (reduceMotion) ExitTransition.None else fadeOut(tween(100)) + shrinkHorizontally(spring(dampingRatio = 0.85f, stiffness = 560f)),
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = fg,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier.padding(start = 6.dp),
      )
    }
  }
}

/**
 * Selection mode top bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
  selectedCount: Int,
  totalCount: Int,
  onCancel: () -> Unit,
  onDelete: (() -> Unit)?,
  onRename: (() -> Unit)?,
  isSingleSelection: Boolean,
  onInfo: (() -> Unit)?,
  onShare: (() -> Unit)?,
  onPlay: (() -> Unit)?,
  onBlacklist: (() -> Unit)?,
  onSelectAll: (() -> Unit)?,
  onInvertSelection: (() -> Unit)?,
  onDeselectAll: (() -> Unit)?,
  modifier: Modifier = Modifier,
  useRemoveIcon: Boolean = false,
  onMoveToSecure: (() -> Unit)? = null,
  onRestore: (() -> Unit)? = null,
  colors: TopAppBarColors? = null,
  additionalActions: @Composable RowScope.() -> Unit = { },
) {
  var showDropdown by remember { mutableStateOf(false) }
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retro = interfaceStyle.retroPaletteOrNull()
  val sig = interfaceStyle.signaturePaletteOrNull()
  val haptics = rememberAppHaptics()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val selectionShape: Shape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.controlCornerRadius)
    else -> CircleShape
  }
  val countInk = when {
    retro != null -> retro.ink
    sig != null && !sig.isDark -> sig.ink
    sig != null -> sig.primary
    else -> MaterialTheme.colorScheme.primary.onWallpaper()
  }
  val playInk = retro?.primary ?: sig?.primary ?: MaterialTheme.colorScheme.primary.onWallpaper()
  val actionInk = retro?.ink ?: sig?.ink ?: MaterialTheme.colorScheme.secondary.onWallpaper()
  val disabledInk = (retro?.muted ?: sig?.muted ?: MaterialTheme.colorScheme.onSurface).copy(alpha = 0.38f)
  val errorInk = MaterialTheme.colorScheme.error
  val hardShadowPad = if (retro != null || sig?.hardShadowColor != null) 2.dp else 0.dp
  val selectionActionCount = listOfNotNull(onSelectAll, onInvertSelection).size + 1

  TopAppBar(
    colors =
      colors ?: TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        titleContentColor = actionInk,
        navigationIconContentColor = actionInk,
        actionIconContentColor = actionInk,
      ),
    title = {
      Box(modifier = Modifier.padding(end = hardShadowPad, bottom = hardShadowPad)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .subCategoryGlassSurface(selectionShape)
              .clip(selectionShape)
              .tvFocusHighlight(selectionShape, focusedScale = 1.02f)
              .clickable { showDropdown = true }
              .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
          Box(Modifier.weight(1f, fill = false)) {
            Text(
              "$totalCount / $totalCount",
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.alpha(0f).clearAndSetSemantics { },
            )
            AnimatedContent(
              targetState = selectedCount,
              transitionSpec = {
                if (reducedMotion) {
                  (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(null)
                } else {
                  val direction = if (targetState > initialState) 1 else -1
                  ((fadeIn(tween(160)) + slideInVertically(tween(160)) { it * direction / 3 }) togetherWith
                    (fadeOut(tween(100)) + slideOutVertically(tween(100)) { -it * direction / 3 })).using(null)
                }
              },
              label = "selectionCount",
            ) { count ->
              Text(
                "$count / $totalCount",
                style = MaterialTheme.typography.titleMedium,
                color = countInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Icon(
            Icons.RoundedFilled.ArrowDropDown,
            contentDescription = stringResource(R.string.selection_options),
            modifier = Modifier.size(22.dp),
            tint = countInk,
          )
        }
        DropdownMenu(
          expanded = showDropdown,
          onDismissRequest = { showDropdown = false },
          offset = DpOffset(0.dp, 8.dp),
          modifier = Modifier.widthIn(min = 208.dp, max = 300.dp),
        ) {
          if (onSelectAll != null) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.select_all)) },
              index = 0,
              itemCount = selectionActionCount,
              onClick = {
                onSelectAll()
                if (selectedCount != totalCount) haptics.selection(true)
                showDropdown = false
              },
            )
          }
          if (onInvertSelection != null) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.invert_selection)) },
              index = if (onSelectAll != null) 1 else 0,
              itemCount = selectionActionCount,
              onClick = {
                onInvertSelection()
                if (totalCount > 0) haptics.confirm()
                showDropdown = false
              },
            )
          }
          DropdownMenuItem(
            text = { Text(stringResource(R.string.deselect_all)) },
            index = (if (onSelectAll != null) 1 else 0) + (if (onInvertSelection != null) 1 else 0),
            itemCount = selectionActionCount,
            onClick = {
              if (onDeselectAll != null) {
                onDeselectAll()
                if (selectedCount > 0) haptics.selection(false)
              } else {
                // onCancel already plays the deselect haptic.
                onCancel()
              }
              showDropdown = false
            },
          )
        }
      }
    },
    actions = {
      Box(
        modifier =
          Modifier
            .padding(end = 6.dp + hardShadowPad, bottom = hardShadowPad)
            .height(42.dp)
            .subCategoryGlassSurface(selectionShape)
            .clip(selectionShape),
        contentAlignment = Alignment.Center,
      ) {
        CompositionLocalProvider(LocalInsideSplitIsland provides true) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 4.dp),
          ) {
            additionalActions()
            if (onRestore != null) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.secure_folder_restore),
                tooltipDescription = "Restore selected items from secure folder",
                onClick = onRestore,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(),
              ) {
                Icon(
                  Icons.RoundedFilled.Restore,
                  contentDescription = stringResource(R.string.secure_folder_restore),
                  modifier = Modifier.size(20.dp),
                  tint = actionInk,
                )
              }
            }
            if (onPlay != null) {
              val playLabel = stringResource(R.string.ui_play)
              AppTooltipIconButton(
                tooltipTitle = playLabel,
                tooltipDescription = "Play selected items",
                onClick = onPlay,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(),
              ) {
                Icon(
                  Icons.RoundedFilled.PlayArrow,
                  contentDescription = playLabel,
                  modifier = Modifier.size(22.dp),
                  tint = playInk,
                )
              }
            }
            if (onRename != null) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.rename),
                tooltipDescription = "Rename selected item",
                onClick = onRename,
                enabled = isSingleSelection,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(enabled = isSingleSelection),
              ) {
                Icon(
                  Icons.RoundedFilled.DriveFileRenameOutline,
                  contentDescription = stringResource(R.string.rename),
                  modifier = Modifier.size(20.dp),
                  tint = if (isSingleSelection) actionInk else disabledInk,
                )
              }
            }
            if (onInfo != null) {
              val infoEnabled = selectedCount > 0
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.info),
                tooltipDescription = "View details and media info",
                onClick = onInfo,
                enabled = infoEnabled,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(enabled = infoEnabled),
              ) {
                Icon(
                  Icons.RoundedFilled.Info,
                  contentDescription = stringResource(R.string.info),
                  modifier = Modifier.size(20.dp),
                  tint = if (infoEnabled) actionInk else disabledInk,
                )
              }
            }
            if (onShare != null) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.generic_share),
                tooltipDescription = "Share selected items",
                onClick = onShare,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(),
              ) {
                Icon(
                  Icons.RoundedFilled.Share,
                  contentDescription = stringResource(R.string.generic_share),
                  modifier = Modifier.size(20.dp),
                  tint = actionInk,
                )
              }
            }
            if (onMoveToSecure != null) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.secure_folder_move_to),
                tooltipDescription = "Move selected items to protected Secure Folder",
                onClick = onMoveToSecure,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(),
              ) {
                Icon(
                  Icons.RoundedFilled.Lock,
                  contentDescription = stringResource(R.string.secure_folder_move_to),
                  modifier = Modifier.size(20.dp),
                  tint = actionInk,
                )
              }
            }
            if (onBlacklist != null) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.pref_folders_blacklist),
                tooltipDescription = "Hide selected folders from library scans",
                onClick = onBlacklist,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(),
              ) {
                Icon(
                  Icons.RoundedFilled.Block,
                  contentDescription = stringResource(R.string.pref_folders_blacklist),
                  modifier = Modifier.size(20.dp),
                  tint = actionInk,
                )
              }
            }
            if (onDelete != null) {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.delete),
                tooltipDescription = if (useRemoveIcon) "Remove selected items from list" else "Delete selected items",
                onClick = onDelete,
                anchorPosition = TooltipAnchorPosition.Below,
                modifier = Modifier.size(36.dp).browserTopBarFocus(),
              ) {
                Icon(
                  imageVector = if (useRemoveIcon) Icons.RoundedFilled.RemoveCircle else Icons.RoundedFilled.Delete,
                  contentDescription = stringResource(R.string.delete),
                  modifier = Modifier.size(20.dp),
                  tint = errorInk,
                )
              }
            }
          }
        }
      }
    },
    modifier = modifier.fullDockedTopBarSurface(),
  )
}
