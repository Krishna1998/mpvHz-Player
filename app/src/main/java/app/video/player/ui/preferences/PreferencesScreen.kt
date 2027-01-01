/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.preferences

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TooltipAnchorPosition
import app.video.player.ui.components.AppTooltipIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.rememberNavBackStack
import app.video.player.R
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.BottomNavigationBarStyle
import app.video.player.preferences.DecoderPreferences
import app.video.player.preferences.SecureFolderPreferences
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.browser.profile.ProfileAvatar
import app.video.player.ui.browser.profile.ProfileScreen
import app.video.player.ui.components.IconSwitch
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.appGlassSurface
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.player.controls.components.tvFocusGroup
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.securefolder.SecureFolderSettingsScreen
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.LocalAppWallpaperActive
import app.video.player.ui.theme.LocalEmphasizedTypography
import app.video.player.ui.theme.rememberConnectedShape
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.PathEffect
import app.video.player.BuildConfig
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.ui.theme.RetroColorPalette
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.theme.wallpaperAwareBackgroundColor
import app.video.player.ui.tv.TvFocusMemory
import app.video.player.ui.tv.isTelevision
import app.video.player.ui.tv.tryRequestFocus
import app.video.player.ui.tv.tvContentFocus
import app.video.player.ui.tv.tvFocusMemory
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.LocalShowSettingsBackArrow
import app.video.player.ui.utils.ScreenNavDisplay
import app.video.player.ui.utils.navigateTo
import app.video.player.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private data class SettingsDestination(
  val title: String,
  val summary: String,
  val icon: AppIcon,
  val screen: Screen,
  val gradient: List<Color> = listOf(Color(0xFF00E5FF), Color(0xFF0091EA)),
  val pastelColor: Color = Color(0xFFD9C2FF),
  val experimental: Boolean = false,
  val naTag: Boolean = false,
  val dimmed: Boolean = false,
  val toggleChecked: Boolean? = null,
  val onToggleChange: ((Boolean) -> Unit)? = null,
  val onCustomClick: (() -> Unit)? = null,
  val footerContent: (@Composable () -> Unit)? = null,
)

private data class SettingsSection(
  val title: String,
  val tint: Color,
  val items: List<SettingsDestination>,
)

@Serializable
object PreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val colorScheme = MaterialTheme.colorScheme
    val television = isTelevision()
    val appearancePreferences = koinInject<AppearancePreferences>()
    val decoderPreferences = koinInject<DecoderPreferences>()
    val secureFolderPreferences = koinInject<SecureFolderPreferences>()
    val bottomNavStyle by appearancePreferences.bottomNavigationBarStyle.collectAsState()
    val surfaceInterfaceStyle by appearancePreferences.surfaceInterfaceStyle.collectAsState()
    var showNavBarStyleDialog by remember { mutableStateOf(false) }
    var showSurfaceStyleDialog by remember { mutableStateOf(false) }

    if (showNavBarStyleDialog) {
      app.video.player.presentation.components.AppSingleChoiceDialog(
        value = bottomNavStyle,
        values = BottomNavigationBarStyle.entries,
        onValueChange = { style ->
          appearancePreferences.bottomNavigationBarStyle.set(style)
        },
        onDismissRequest = { showNavBarStyleDialog = false },
        title = { Text(stringResource(R.string.pref_nav_bar_style_title)) },
        valueToText = {
          androidx.compose.ui.text.AnnotatedString(stringResource(it.titleRes))
        },
        trailingContent = { style ->
          val accent = MaterialTheme.colorScheme.primary
          val outline = MaterialTheme.colorScheme.outlineVariant
          val bg = MaterialTheme.colorScheme.surfaceContainerHighest
          when (style) {
            BottomNavigationBarStyle.SlimHairlineMultiGlow ->
              Box(
                Modifier
                  .size(width = 38.dp, height = 12.dp)
                  .background(bg, CircleShape)
                  .border(1.dp, accent.copy(alpha = 0.65f), CircleShape),
                contentAlignment = Alignment.BottomCenter,
              ) {
                Box(Modifier.padding(bottom = 2.dp).size(width = 14.dp, height = 2.dp).background(accent, CircleShape))
              }
            BottomNavigationBarStyle.HairlineLabeledAurora ->
              Box(
                Modifier
                  .size(width = 38.dp, height = 14.dp)
                  .background(bg, CircleShape)
                  .border(1.dp, accent.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.BottomCenter,
              ) {
                Box(Modifier.fillMaxWidth(0.55f).height(7.dp).background(accent.copy(alpha = 0.25f), CircleShape))
                Box(Modifier.padding(bottom = 1.dp).size(width = 16.dp, height = 2.dp).background(accent, CircleShape))
              }
            BottomNavigationBarStyle.ChromaticHairlineDots ->
              Box(
                Modifier
                  .size(width = 38.dp, height = 12.dp)
                  .background(bg, CircleShape)
                  .border(1.dp, outline, CircleShape)
                  .padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
              ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                  Box(Modifier.size(4.dp).background(Color(0xFFFF9F43), CircleShape))
                  Box(Modifier.size(5.dp).background(Color(0xFF38BDF8), CircleShape))
                  Box(Modifier.size(4.dp).background(Color(0xFFFF4D8D), CircleShape))
                  Box(Modifier.size(4.dp).background(Color(0xFF2DD4BF), CircleShape))
                }
              }
            BottomNavigationBarStyle.PrismExpandPill ->
              Box(
                Modifier
                  .size(width = 38.dp, height = 13.dp)
                  .background(bg, CircleShape)
                  .border(1.dp, outline, CircleShape)
                  .padding(horizontal = 3.dp),
                contentAlignment = Alignment.CenterStart,
              ) {
                Box(
                  Modifier
                    .size(width = 16.dp, height = 7.dp)
                    .background(accent.copy(alpha = 0.26f), CircleShape)
                    .border(1.dp, accent, CircleShape),
                )
              }
            BottomNavigationBarStyle.HorizonColorBeamDock ->
              Box(
                Modifier
                  .size(width = 40.dp, height = 12.dp)
                  .background(bg, RoundedCornerShape(3.dp))
                  .border(1.dp, outline.copy(alpha = 0.6f), RoundedCornerShape(3.dp)),
                contentAlignment = Alignment.TopCenter,
              ) {
                Box(Modifier.size(width = 18.dp, height = 2.5.dp).background(accent, RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp)))
              }
            BottomNavigationBarStyle.FloatingGlowOrb ->
              Box(
                Modifier
                  .size(width = 38.dp, height = 13.dp)
                  .background(bg, CircleShape)
                  .border(1.dp, outline.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Box(
                  Modifier
                    .size(width = 11.dp, height = 9.dp)
                    .background(accent.copy(alpha = 0.20f), RoundedCornerShape(4.dp))
                    .border(1.dp, accent, RoundedCornerShape(4.dp)),
                )
              }
          }
        },
      )
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    if (showSurfaceStyleDialog) {
      SurfaceInterfaceStylePickerDialog(
        currentStyle = surfaceInterfaceStyle,
        onSelect = { style ->
          val wasBlur = surfaceInterfaceStyle.usesBlurBackdrop
          appearancePreferences.surfaceInterfaceStyle.set(style)
          if (style == SurfaceInterfaceStyle.RetroArcade) {
            appearancePreferences.setRetroColorPalette(RetroColorPalette.Arcade)
          } else if (style == SurfaceInterfaceStyle.RetroSnes) {
            appearancePreferences.setRetroColorPalette(RetroColorPalette.Snes)
          }
          // Only Liquid Glass activates optical Liquid Glass mode; Frosted Satin is fully separate.
          appearancePreferences.liquidGlassEnabled.set(style.usesLiquidGlass)
          if (!wasBlur && style.usesBlurBackdrop && decoderPreferences.alwaysCoolThermalMode.get()) {
            android.widget.Toast.makeText(
              context,
              "Thermal Cool ON: player stays blur-free",
              android.widget.Toast.LENGTH_SHORT,
            ).show()
          }
          showSurfaceStyleDialog = false
        },
        onDismiss = { showSurfaceStyleDialog = false },
      )
    }

    val sections = settingsSections(
      appearancePreferences = appearancePreferences,
      decoderPreferences = decoderPreferences,
      secureFolderPreferences = secureFolderPreferences,
      onNavBarStyleClick = { showNavBarStyleDialog = true },
      onSurfaceStyleClick = { showSurfaceStyleDialog = true },
    ).mapNotNull { section ->
      val items = section.items.filter { !television || TvSettingsPolicy.supportsScreen(it.screen) }
      section.copy(items = items).takeIf { items.isNotEmpty() }
    }

    val configuration = LocalConfiguration.current
    val useTwoPane = television || configuration.screenWidthDp >= 600
    val categoryPaneFraction = if (!television && configuration.screenWidthDp < 840) 0.5f else 0.4f

    if (useTwoPane) {
      @Suppress("UNCHECKED_CAST")
      val detailBackstack = rememberNavBackStack(AppearancePreferencesScreen) as NavBackStack<Screen>
      val selectedScreen = detailBackstack.first()
      val categoryFocusRequester = remember { FocusRequester() }
      var detailFocusRequested by remember { mutableIntStateOf(0) }
      var detailPaneFocused by remember { mutableStateOf(false) }
      var detailPaneActivated by remember { mutableStateOf(false) }
      BackHandler(enabled = television && detailPaneFocused && detailBackstack.size == 1) {
        if (!TvFocusMemory.restore(PreferencesScreen)) categoryFocusRequester.tryRequestFocus()
      }
      Row(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(categoryPaneFraction).tvFocusGroup()) {
          SettingsPane(
            sections = sections,
            selectedScreen = selectedScreen,
            modifier = Modifier.focusRequester(categoryFocusRequester),
            onScreenSelected = { screen ->
              if (screen != selectedScreen || (television && detailBackstack.size > 1)) {
                Snapshot.withMutableSnapshot {
                  detailBackstack[0] = screen
                  while (detailBackstack.size > 1) detailBackstack.removeAt(detailBackstack.lastIndex)
                }
              }
              if (television) {
                detailPaneActivated = true
                detailFocusRequested++
              }
            },
          )
        }
        VerticalDivider(
          modifier = Modifier.fillMaxHeight(),
          color = colorScheme.outlineVariant.copy(alpha = 0.5f),
          thickness = 1.dp,
        )
        Box(
          modifier = Modifier
            .weight(1f - categoryPaneFraction)
            .onFocusChanged { focus ->
              detailPaneFocused = focus.hasFocus
              if (focus.hasFocus) detailPaneActivated = true
            }
            .tvFocusGroup(),
        ) {
          CompositionLocalProvider(LocalBackStack provides detailBackstack) {
            ScreenNavDisplay(
              backStack = detailBackstack,
              modifier = Modifier.fillMaxSize(),
              tvAutoFocus = !television || detailPaneActivated,
              tvFocusRequestKey = detailFocusRequested,
            ) { screen ->
              CompositionLocalProvider(LocalShowSettingsBackArrow provides (screen != selectedScreen)) {
                screen.Content()
              }
            }
          }
        }
      }
    } else {
      SettingsPane(
        sections = sections,
        selectedScreen = null,
        onScreenSelected = { backstack.navigateTo(it) },
      )
    }
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun SettingsPane(
    sections: List<SettingsSection>,
    selectedScreen: Screen?,
    onScreenSelected: (Screen) -> Unit,
    modifier: Modifier = Modifier,
  ) {
    val backstack = LocalBackStack.current
    val colorScheme = MaterialTheme.colorScheme
    val emphasizedTypography = LocalEmphasizedTypography.current
    val wallpaperActive = LocalAppWallpaperActive.current

    val appearancePreferences = koinInject<AppearancePreferences>()

    val profileName by appearancePreferences.profileName.collectAsState()

    val containerBg = wallpaperAwareBackgroundColor()

    Box(modifier = Modifier.fillMaxSize().settingsScreenBackdrop()) {
      Scaffold(
        containerColor = if (!wallpaperActive) Color.Transparent else containerBg,
        topBar = {
          TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = Color.Transparent,
            ),
            title = {
              Text(
                text = stringResource(R.string.pref_preferences),
                style = emphasizedTypography.titleLarge.copy(
                  fontWeight = FontWeight.SemiBold,
                  fontSize = 24.sp,
                ),
                color = colorScheme.onSurface,
              )
            },
            navigationIcon = {
              val navStyle = rememberSurfaceInterfaceStyle()
              val navRetro = navStyle.retroPaletteOrNull()
              val navSig = navStyle.signaturePaletteOrNull()
              val navBorderScale = rememberSurfaceBorderScale()
              val navMinimal = navStyle == SurfaceInterfaceStyle.MinimalOutline
              val backShape = when {
                navRetro != null -> RoundedCornerShape(0.dp)
                navSig != null -> RoundedCornerShape(navSig.controlCornerRadius)
                else -> CircleShape
              }
              val backBorder = when {
                navRetro != null -> BorderStroke(1.5.dp, navRetro.border)
                navSig != null && !navSig.useDashedBorders -> navSig.toBorderStroke(navBorderScale)
                navMinimal -> BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.55f))
                else -> null
              }
              val backDashedSig = navSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || navBorderScale > 0f) }
              val hasBackShadow = navRetro != null || navSig?.hardShadowColor != null
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.back),
                tooltipDescription = "Close Settings",
                onClick = { backstack.popSafely() },
                anchorPosition = TooltipAnchorPosition.Below,
                modifier =
                  Modifier
                    .padding(start = 8.dp, end = 4.dp)
                    .then(if (hasBackShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
                    .size(36.dp)
                    .then(
                      when {
                        navRetro != null -> Modifier.retroHardShadow(navStyle, offset = 2.dp)
                        navSig?.hardShadowColor != null ->
                          Modifier.neoBrutalShadow(navStyle, offset = 2.dp, cornerRadius = navSig.controlCornerRadius)
                        else -> Modifier
                      },
                    )
                    .clip(backShape)
                    .background(
                      navRetro?.surfaceAlt
                        ?: navSig?.surfaceAlt
                        ?: if (navMinimal) Color.Transparent else colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
                      backShape,
                    )
                    .softClayHighlight(navStyle, cornerRadius = navSig?.controlCornerRadius ?: 18.dp)
                    .then(
                      if (backDashedSig != null) {
                        Modifier.voidDashedBorder(
                          enabled = true,
                          color = backDashedSig.border.copy(alpha = (backDashedSig.border.alpha * if (backDashedSig.borderRespectsScale) navBorderScale else 1f).coerceIn(0f, 1f)),
                          cornerRadius = backDashedSig.controlCornerRadius,
                          strokeWidth = backDashedSig.borderWidth,
                        )
                      } else {
                        Modifier
                      },
                    )
                    .then(if (backBorder != null) Modifier.border(backBorder, backShape) else Modifier),
              ) {
                Icon(
                  Icons.RoundedFilled.ArrowBack,
                  contentDescription = stringResource(R.string.back),
                  tint = navRetro?.ink ?: navSig?.ink ?: colorScheme.onSurface,
                  modifier = Modifier.size(19.dp),
                )
              }
            },
          )
        },
      ) { padding ->
        LazyColumn(
          modifier = modifier
            .fillMaxSize()
            .tvContentFocus()
            .padding(padding),
          contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 80.dp + LocalNavigationBarHeight.current,
          ),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          // 1. Search pill bar
          item(key = "settings_search_pill") {
            SettingsSearchPillBar(
              onClick = { backstack.navigateTo(SettingsSearchScreen) },
            )
          }

          // 2. Profile summary row
          item(key = "clean_profile_summary") {
            ExpressiveProfileSummaryCard(
              profileName = profileName,
              subtitle = "Local profile",
              onClick = { onScreenSelected(ProfileScreen) },
            )
          }

          // 3. Unified categorized destinations
          sections.forEach { section ->
            item(key = section.title) {
              SettingsSectionBlock(
                section = section,
                selectedScreen = selectedScreen,
                onItemClick = { destination ->
                  destination.onCustomClick?.invoke() ?: onScreenSelected(destination.screen)
                },
              )
            }
          }

          // 4. Subtle version footer
          item(key = "preferences_version_footer") {
            Text(
              text = "Horizon Player · v${BuildConfig.VERSION_NAME}",
              style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.4.sp),
              color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 10.dp),
            )
          }
        }
      }
    }
  }

  @Composable
  private fun settingsSections(
    appearancePreferences: AppearancePreferences,
    decoderPreferences: DecoderPreferences,
    secureFolderPreferences: SecureFolderPreferences,
    onNavBarStyleClick: () -> Unit,
    onSurfaceStyleClick: () -> Unit,
  ): List<SettingsSection> {
    val colorScheme = MaterialTheme.colorScheme
    val isSecureFolderEntryHidden by secureFolderPreferences.isEntryPointHidden.collectAsState()
    val liquidGlassEnabled by appearancePreferences.liquidGlassEnabled.collectAsState()
    val bottomNavStyle by appearancePreferences.bottomNavigationBarStyle.collectAsState()
    val navPerTabColors by appearancePreferences.navigationBarPerTabColors.collectAsState()
    val surfaceInterfaceStyle by appearancePreferences.surfaceInterfaceStyle.collectAsState()
    val retroScanlinesEnabled by appearancePreferences.retroScanlinesEnabled.collectAsState()
    val retroScanlineIntensity by appearancePreferences.retroScanlineIntensity.collectAsState()
    val tryHwDecoding by decoderPreferences.tryHWDecoding.collectAsState()

    val navStyleSummary =
      when (bottomNavStyle) {
        BottomNavigationBarStyle.SlimHairlineMultiGlow -> "Slim Hairline Multi-Glow"
        BottomNavigationBarStyle.HairlineLabeledAurora -> "Hairline Labeled Aurora"
        BottomNavigationBarStyle.ChromaticHairlineDots -> "Chromatic Hairline Dots"
        BottomNavigationBarStyle.PrismExpandPill -> "Prism Expand Pill"
        BottomNavigationBarStyle.HorizonColorBeamDock -> "Horizon Color Beam Dock"
        BottomNavigationBarStyle.FloatingGlowOrb -> "Floating Glow Orb"
      }

    return listOf(
      SettingsSection(
        title = stringResource(R.string.pref_section_appearance_theme),
        tint = colorScheme.primary,
        items = listOfNotNull(
          SettingsDestination(
            title = stringResource(R.string.pref_appearance_title),
            summary = "Theme, colors & fonts",
            icon = Icons.RoundedFilled.Palette,
            screen = AppearancePreferencesScreen,
            gradient = listOf(Color(0xFFB388FF), Color(0xFF7C4DFF)),
            pastelColor = Color(0xFFD9C2FF),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_nav_bar_style_title),
            summary = navStyleSummary,
            icon = Icons.RoundedFilled.GridView,
            screen = PreferencesScreen,
            gradient = listOf(Color(0xFF00E5FF), Color(0xFF2979FF)),
            pastelColor = Color(0xFFBCE0FF),
            onCustomClick = onNavBarStyleClick,
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_nav_bar_per_tab_colors_title),
            summary = if (navPerTabColors) {
              stringResource(R.string.pref_nav_bar_per_tab_colors_summary)
            } else {
              "Using active theme accent color"
            },
            icon = Icons.RoundedFilled.AutoAwesome,
            screen = PreferencesScreen,
            gradient = listOf(Color(0xFFFF4D8D), Color(0xFF38BDF8)),
            pastelColor = Color(0xFFFFC9E0),
            toggleChecked = navPerTabColors,
            onToggleChange = { appearancePreferences.navigationBarPerTabColors.set(it) },
            onCustomClick = { appearancePreferences.navigationBarPerTabColors.set(!navPerTabColors) },
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_surface_style_title),
            summary = stringResource(surfaceInterfaceStyle.titleRes),
            icon = Icons.RoundedFilled.AutoAwesome,
            screen = PreferencesScreen,
            gradient = listOf(Color(0xFF40C4FF), Color(0xFF536DFE)),
            pastelColor = Color(0xFFC2DCFF),
            onCustomClick = onSurfaceStyleClick,
          ),
          if (surfaceInterfaceStyle.isRetro) {
            SettingsDestination(
              title = "Retro Scanlines",
              summary = "Classic CRT horizontal scanline overlay for retro themes",
              icon = Icons.RoundedFilled.GraphicEq,
              screen = PreferencesScreen,
              gradient = listOf(Color(0xFFFF7043), Color(0xFFD84315)),
              pastelColor = Color(0xFFFFCCBC),
              toggleChecked = retroScanlinesEnabled,
              onToggleChange = { appearancePreferences.retroScanlinesEnabled.set(it) },
              onCustomClick = { appearancePreferences.retroScanlinesEnabled.set(!retroScanlinesEnabled) },
            )
          } else {
            null
          },
          if (surfaceInterfaceStyle.isRetro && retroScanlinesEnabled) {
            val nextIntensity =
              if (retroScanlineIntensity == app.video.player.preferences.RetroScanlineIntensity.Light) {
                app.video.player.preferences.RetroScanlineIntensity.Classic
              } else {
                app.video.player.preferences.RetroScanlineIntensity.Light
              }
            SettingsDestination(
              title = "Scanline Strength",
              summary = "${retroScanlineIntensity.label} • ${retroScanlineIntensity.summary}",
              icon = Icons.RoundedFilled.AutoAwesome,
              screen = PreferencesScreen,
              gradient = listOf(Color(0xFFFFB74D), Color(0xFFF57C00)),
              pastelColor = Color(0xFFFFE0B2),
              onCustomClick = { appearancePreferences.retroScanlineIntensity.set(nextIntensity) },
            )
          } else {
            null
          },
          run {
            val glassSupported = surfaceInterfaceStyle.usesBlurBackdrop
            SettingsDestination(
              title = stringResource(R.string.pref_appearance_category_liquid_glass),
              summary = if (glassSupported) {
                listOf(
                  stringResource(R.string.pref_liquid_glass_optics),
                  stringResource(R.string.pref_liquid_glass_colors),
                  stringResource(R.string.pref_liquid_glass_highlights),
                ).joinToString(", ")
              } else {
                "Requires Liquid Glass or Satin"
              },
              icon = Icons.RoundedFilled.BlurOn,
              screen = LiquidGlassPreferencesScreen,
              gradient = listOf(Color(0xFF7C4DFF), Color(0xFF651FFF)),
              pastelColor = Color(0xFFC9A7D8),
              naTag = !glassSupported,
              dimmed = !glassSupported,
              toggleChecked = liquidGlassEnabled,
              onToggleChange = { enabled ->
                appearancePreferences.liquidGlassEnabled.set(enabled)
                if (enabled && !appearancePreferences.surfaceInterfaceStyle.get().usesLiquidGlass) {
                  appearancePreferences.surfaceInterfaceStyle.set(SurfaceInterfaceStyle.LiquidGlass)
                } else if (!enabled && appearancePreferences.surfaceInterfaceStyle.get().usesLiquidGlass) {
                  appearancePreferences.surfaceInterfaceStyle.set(SurfaceInterfaceStyle.FrostedSatin)
                }
              },
            )
          },
        ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_player_gestures),
        tint = colorScheme.secondary,
        items = listOf(
          SettingsDestination(
            title = stringResource(R.string.pref_player),
            summary = listOf(
              stringResource(R.string.pref_section_general),
              stringResource(R.string.pref_player_seeking_title),
              stringResource(R.string.pref_section_display_controls),
            ).joinToString(", "),
            icon = Icons.RoundedFilled.Slideshow,
            screen = PlayerPreferencesScreen,
            gradient = listOf(Color(0xFF00E5FF), Color(0xFF00B0FF)),
            pastelColor = Color(0xFFB2EBE0),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_layout_title),
            summary = "Buttons, bars & controls",
            icon = Icons.RoundedFilled.Tune,
            screen = PlayerControlsPreferencesScreen,
            gradient = listOf(Color(0xFFFF4081), Color(0xFFC51162)),
            pastelColor = Color(0xFFF3B8D8),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_gesture),
            summary = stringResource(R.string.pref_gesture_summary),
            icon = Icons.RoundedFilled.Gesture,
            screen = GesturePreferencesScreen,
            gradient = listOf(Color(0xFF7C4DFF), Color(0xFF512DA8)),
            pastelColor = Color(0xFFD2C4FA),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_subtitles),
            summary = stringResource(R.string.pref_subtitles_summary),
            icon = Icons.RoundedFilled.Subtitles,
            screen = SubtitlesPreferencesScreen,
            gradient = listOf(Color(0xFFFF5252), Color(0xFFD50000)),
            pastelColor = Color(0xFFFFB7A5),
          ),
        ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_engine_codecs),
        tint = colorScheme.tertiary,
        items = listOf(
          SettingsDestination(
            title = stringResource(R.string.pref_decoder),
            summary = if (tryHwDecoding) "mpv Hardware+" else "mpv Software",
            icon = Icons.RoundedFilled.DeveloperBoard,
            screen = DecoderPreferencesScreen,
            gradient = listOf(Color(0xFF00E676), Color(0xFF00B0FF)),
            pastelColor = Color(0xFFC4DDB8),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_audio),
            summary = "Channels, pitch, spatial & DRC",
            icon = Icons.RoundedFilled.Audiotrack,
            screen = AudioPreferencesScreen,
            gradient = listOf(Color(0xFF00B0FF), Color(0xFF2979FF)),
            pastelColor = Color(0xFFB5D8FA),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_codecs_title),
            summary = "Hardware & software codecs",
            icon = Icons.RoundedFilled.Memory,
            screen = CodecCapabilitiesScreen,
            gradient = listOf(Color(0xFFFFAB00), Color(0xFFFF6D00)),
            pastelColor = Color(0xFFE6CFA8),
          ),
        ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_library_storage),
        tint = Color(0xFFFFB300),
        items = listOfNotNull(
          if (!isSecureFolderEntryHidden) {
            SettingsDestination(
              title = stringResource(R.string.secure_folder_settings_title),
              summary = "Biometric lock & private vault",
              icon = Icons.RoundedFilled.Lock,
              screen = SecureFolderSettingsScreen,
              gradient = listOf(Color(0xFFFFB300), Color(0xFFFF6D00)),
              pastelColor = Color(0xFFFFD599),
            )
          } else null,
          SettingsDestination(
            title = stringResource(R.string.pref_folders_title),
            summary = "Blacklist & hidden folders",
            icon = Icons.RoundedFilled.Folder,
            screen = FoldersPreferencesScreen,
            gradient = listOf(Color(0xFF2979FF), Color(0xFF1565C0)),
            pastelColor = Color(0xFFB9C8DF),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_advanced),
            summary = listOf(
              stringResource(R.string.pref_section_backup_restore),
              stringResource(R.string.pref_section_mpv_config),
            ).joinToString(", "),
            icon = Icons.Alternatives.AdvancedSettings,
            screen = AdvancedPreferencesScreen,
            gradient = listOf(Color(0xFFB388FF), Color(0xFF7C4DFF)),
            pastelColor = Color(0xFFCFC8E8),
          ),
        ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_about),
        tint = colorScheme.onSurfaceVariant,
        items = listOf(
          SettingsDestination(
            title = stringResource(R.string.pref_section_updates),
            summary = stringResource(R.string.ui_check_for_updates_now),
            icon = Icons.RoundedFilled.Refresh,
            screen = UpdatePreferencesScreen,
            gradient = listOf(Color(0xFF1DE9B6), Color(0xFF00BFA5)),
            pastelColor = Color(0xFFB4E5D8),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_about_title),
            summary = stringResource(R.string.pref_about_summary),
            icon = Icons.RoundedFilled.Info,
            screen = AboutScreen,
            gradient = listOf(Color(0xFF78909C), Color(0xFF37474F)),
            pastelColor = Color(0xFFC5CDD4),
          ),
        ),
      ),
    )
  }
}

@Composable
private fun SettingsSearchPillBar(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val glassEnabled = liquidGlassActive()
  val bg = settingsFrostedCardColor(
    selected = false,
    isAndroid17 = true,
  )
  val border = settingsFrostedCardBorder(
    isAndroid17 = true,
  )

  val searchStyle = rememberSurfaceInterfaceStyle()
  val searchRetro = searchStyle.retroPaletteOrNull()
  val searchSig = searchStyle.signaturePaletteOrNull()
  val searchBorderScale = rememberSurfaceBorderScale()
  val searchDashedSig = searchSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || searchBorderScale > 0f) }
  val searchHasShadow = searchRetro != null || searchSig?.hardShadowColor != null
  val searchCorner = when {
    searchRetro != null -> 0.dp
    searchSig != null -> searchSig.controlCornerRadius
    else -> 24.dp
  }
  val searchShape = when {
    searchRetro != null -> RoundedCornerShape(0.dp)
    searchSig != null -> RoundedCornerShape(searchCorner)
    else -> CircleShape
  }
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .then(if (searchHasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
      .then(
        when {
          searchRetro != null -> Modifier.retroHardShadow(searchStyle, offset = 2.dp)
          searchSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(searchStyle, offset = 2.dp, cornerRadius = searchCorner)
          else -> Modifier
        },
      )
      .tvFocusHighlight(searchShape, focusedScale = 1.01f)
      .appGlassSurface(shape = searchShape, containerColor = bg, enabled = glassEnabled && searchRetro == null && searchSig == null)
      .clip(searchShape)
      .softClayHighlight(searchStyle, cornerRadius = searchCorner)
      .then(
        if (searchDashedSig != null) {
          Modifier.voidDashedBorder(
            enabled = true,
            color = searchDashedSig.border.copy(alpha = (searchDashedSig.border.alpha * if (searchDashedSig.borderRespectsScale) searchBorderScale else 1f).coerceIn(0f, 1f)),
            cornerRadius = searchCorner,
            strokeWidth = searchDashedSig.borderWidth,
          )
        } else {
          Modifier
        },
      )
      .clickable(onClick = onClick),
    shape = searchShape,
    color = if (glassEnabled && searchRetro == null && searchSig == null) Color.Transparent else (searchRetro?.surface ?: searchSig?.surface ?: bg),
    border = when {
      searchRetro != null -> BorderStroke(1.5.dp, searchRetro.border)
      searchSig?.useDashedBorders == true -> null
      searchSig != null -> searchSig.toBorderStroke(searchBorderScale)
      else -> border
    },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.Search,
        contentDescription = null,
        modifier = Modifier.size(19.dp),
        tint = colorScheme.onSurfaceVariant,
      )
      Text(
        text = stringResource(R.string.generic_search) + " settings, codecs, subtitles...",
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Clean Profile Summary Row (Android 17 Frosted Depth).
 */
@Composable
private fun ExpressiveProfileSummaryCard(
  profileName: String,
  subtitle: String,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val profileStyle = rememberSurfaceInterfaceStyle()
  val retro = profileStyle.retroPaletteOrNull()
  val profileSig = profileStyle.signaturePaletteOrNull()
  val profileBorderScale = rememberSurfaceBorderScale()
  val profileMinimal = profileStyle == SurfaceInterfaceStyle.MinimalOutline
  val profileDashedSig = profileSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || profileBorderScale > 0f) }
  val profileHasShadow = retro != null || profileSig?.hardShadowColor != null
  val glassEnabled = retro == null && profileSig == null && liquidGlassActive()
  val cardCorner = when {
    retro != null -> 0.dp
    profileSig != null -> profileSig.cardCornerRadius
    else -> 24.dp
  }
  val shape = RoundedCornerShape(cardCorner)
  val bg = retro?.surface ?: profileSig?.surface ?: settingsFrostedCardColor(isAndroid17 = true)
  val cardBorder = when {
    retro != null -> BorderStroke(1.5.dp, retro.border)
    profileSig?.useDashedBorders == true -> null
    profileSig != null -> profileSig.toBorderStroke(profileBorderScale)
    else -> settingsFrostedCardBorder(isAndroid17 = true)
  }
  val displayName = profileName.ifBlank { stringResource(R.string.ui_profile) }
  val avatarShape = when {
    retro != null -> RoundedCornerShape(0.dp)
    profileSig != null -> RoundedCornerShape(profileSig.controlCornerRadius)
    else -> CircleShape
  }
  val avatarBg = when {
    retro != null -> retro.primary.copy(alpha = if (retro.isDark) 0.24f else 0.16f)
    profileSig != null -> profileSig.primary.copy(alpha = if (profileSig.isDark) 0.22f else 0.16f)
    profileMinimal -> colorScheme.surfaceContainerHighest
    else -> colorScheme.primaryContainer
  }
  val avatarTint = when {
    retro != null -> retro.primary
    profileSig != null -> profileSig.primary
    profileMinimal -> colorScheme.onSurface
    else -> colorScheme.onPrimaryContainer
  }
  val editPillShape = when {
    retro != null -> RoundedCornerShape(0.dp)
    profileSig != null -> RoundedCornerShape(profileSig.controlCornerRadius)
    else -> CircleShape
  }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .then(if (profileHasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
      .then(
        when {
          retro != null -> Modifier.retroHardShadow(profileStyle, offset = 2.dp)
          profileSig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(profileStyle, offset = 2.dp, cornerRadius = cardCorner)
          else -> Modifier
        },
      )
      .tvFocusMemory(ProfileScreen)
      .tvFocusHighlight(shape, focusedScale = 1.01f)
      .appGlassSurface(shape = shape, containerColor = bg, enabled = glassEnabled)
      .clip(shape)
      .softClayHighlight(profileStyle, cornerRadius = cardCorner)
      .then(
        if (profileDashedSig != null) {
          Modifier.voidDashedBorder(
            enabled = true,
            color = profileDashedSig.border.copy(alpha = (profileDashedSig.border.alpha * if (profileDashedSig.borderRespectsScale) profileBorderScale else 1f).coerceIn(0f, 1f)),
            cornerRadius = cardCorner,
            strokeWidth = profileDashedSig.borderWidth,
          )
        } else {
          Modifier
        },
      )
      .clickable(onClick = onClick),
    shape = shape,
    color = if (glassEnabled) Color.Transparent else bg,
    border = cardBorder,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(42.dp)
          .clip(avatarShape)
          .background(avatarBg, avatarShape)
          .then(
            when {
              retro != null -> Modifier.border(1.5.dp, retro.border, avatarShape)
              profileDashedSig != null -> Modifier.voidDashedBorder(
                enabled = true,
                color = profileDashedSig.border,
                cornerRadius = profileDashedSig.controlCornerRadius,
                strokeWidth = 1.dp,
              )
              profileSig != null -> Modifier.border(profileSig.borderWidth.coerceAtMost(1.5.dp), profileSig.border, avatarShape)
              profileMinimal -> Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f), avatarShape)
              else -> Modifier
            },
          ),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = displayName.first().uppercaseChar().toString(),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = avatarTint,
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = displayName,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
          color = retro?.ink ?: profileSig?.ink ?: colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
          color = retro?.muted ?: profileSig?.muted ?: colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Surface(
        shape = editPillShape,
        color = retro?.surfaceAlt ?: profileSig?.surfaceAlt ?: colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
        border = when {
          retro != null -> BorderStroke(1.2.dp, retro.border)
          profileSig != null && !profileSig.useDashedBorders -> BorderStroke(1.dp, profileSig.border)
          profileMinimal -> BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.50f))
          else -> null
        },
        modifier =
          if (profileDashedSig != null) {
            Modifier.voidDashedBorder(
              enabled = true,
              color = profileDashedSig.border,
              cornerRadius = profileDashedSig.controlCornerRadius,
              strokeWidth = 1.dp,
            )
          } else {
            Modifier
          },
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Text(
            text = "Edit",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = retro?.primary ?: profileSig?.primary ?: colorScheme.primary,
          )
          Icon(
            imageVector = Icons.RoundedFilled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = retro?.primary ?: profileSig?.primary ?: colorScheme.primary,
          )
        }
      }
    }
  }
}

/**
 * Shared grouped section renderer (Android 17 Frosted Depth).
 */
@Composable
private fun SettingsSectionBlock(
  section: SettingsSection,
  selectedScreen: Screen?,
  onItemClick: (SettingsDestination) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val itemStyleNow = rememberSurfaceInterfaceStyle()
  val itemRetro = itemStyleNow.retroPaletteOrNull()
  val itemSig = itemStyleNow.signaturePaletteOrNull()
  val itemBorderScale = rememberSurfaceBorderScale()
  val itemDashedSig = itemSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || itemBorderScale > 0f) }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = section.title.uppercase(),
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp,
        letterSpacing = 0.9.sp,
      ),
      color = itemRetro?.primary ?: itemSig?.primary ?: colorScheme.primary,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
    )

    val glassEnabled = itemRetro == null && itemSig == null && liquidGlassActive()
    val baseCardColor = settingsFrostedCardColor(selected = false, isAndroid17 = true)
    val selectedCardColor = settingsFrostedCardColor(selected = true, isAndroid17 = true)
    val cardBorder = settingsFrostedCardBorder(isAndroid17 = true)

    if (itemDashedSig != null) {
      // Single outer dashed group container with crisp slim 1.dp dashed internal dividers
      // (eliminates ugly double-dashed railroad seams between adjacent rows).
      val groupCorner = itemDashedSig.cardCornerRadius
      val groupShape = RoundedCornerShape(groupCorner)
      val dashedLineColor = itemDashedSig.border.copy(
        alpha = (itemDashedSig.border.alpha * if (itemDashedSig.borderRespectsScale) itemBorderScale else 1f).coerceIn(0f, 1f),
      )
      Surface(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(groupShape)
            .voidDashedBorder(
              enabled = true,
              color = dashedLineColor,
              cornerRadius = groupCorner,
              strokeWidth = itemDashedSig.borderWidth,
            ),
        shape = groupShape,
        color = itemDashedSig.surface,
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          section.items.forEachIndexed { index, destination ->
            val isSelected = selectedScreen == destination.screen && destination.toggleChecked == null
            if (index > 0) {
              Canvas(modifier = Modifier.fillMaxWidth().height(1.dp).padding(horizontal = 12.dp)) {
                drawLine(
                  color = dashedLineColor.copy(alpha = 0.55f),
                  start = Offset(0f, 0.5f),
                  end = Offset(size.width, 0.5f),
                  strokeWidth = 1.dp.toPx(),
                  pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f),
                )
              }
            }
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .background(if (isSelected) itemDashedSig.primary.copy(alpha = 0.16f) else Color.Transparent)
                  .tvFocusMemory(destination.screen)
                  .clickable { onItemClick(destination) },
            ) {
              Column(modifier = Modifier.fillMaxWidth()) {
                SettingsDestinationRowContent(
                  destination = destination,
                  isSelected = isSelected,
                )
                destination.footerContent?.invoke()
              }
            }
          }
        }
      }
    } else {
      val rowGap = if (itemRetro != null || itemSig != null) 6.dp else 2.dp
      val hasHardShadow = itemRetro != null || itemSig?.hardShadowColor != null
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(rowGap),
      ) {
        section.items.forEachIndexed { index, destination ->
          val itemShape = when {
            itemRetro != null -> RoundedCornerShape(0.dp)
            itemSig != null -> RoundedCornerShape(itemSig.controlCornerRadius)
            else -> rememberConnectedShape(
              index = index,
              itemCount = section.items.size,
              layout = ConnectedLayout.Vertical,
            )
          }
          val isSelected = selectedScreen == destination.screen && destination.toggleChecked == null
          val cardColor = when {
            isSelected -> selectedCardColor
            itemRetro != null -> itemRetro.surface
            itemSig != null -> itemSig.surface
            else -> baseCardColor
          }
          val effectiveCardBorder = when {
            itemRetro != null -> BorderStroke(1.5.dp, if (isSelected) itemRetro.primary else itemRetro.border)
            itemSig != null -> if (isSelected) BorderStroke(itemSig.borderWidth, itemSig.primary) else itemSig.toBorderStroke(itemBorderScale)
            else -> cardBorder
          }
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .then(if (hasHardShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
              .then(
                when {
                  itemRetro != null -> Modifier.retroHardShadow(itemStyleNow, offset = 2.dp)
                  itemSig?.hardShadowColor != null ->
                    Modifier.neoBrutalShadow(itemStyleNow, offset = 2.dp, cornerRadius = itemSig.controlCornerRadius)
                  else -> Modifier
                },
              )
              .tvFocusMemory(destination.screen)
              .tvFocusHighlight(itemShape, focusedScale = 1.01f)
              .appGlassSurface(shape = itemShape, containerColor = cardColor, enabled = glassEnabled)
              .clip(itemShape)
              .clickable { onItemClick(destination) },
            shape = itemShape,
            color = if (glassEnabled) Color.Transparent else cardColor,
            border = effectiveCardBorder,
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .softClayHighlight(itemStyleNow, cornerRadius = itemSig?.controlCornerRadius ?: 22.dp),
            ) {
              SettingsDestinationRowContent(
                destination = destination,
                isSelected = isSelected,
              )
              destination.footerContent?.invoke()
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsDestinationRowContent(
  destination: SettingsDestination,
  isSelected: Boolean,
) {
  val colorScheme = MaterialTheme.colorScheme
  val rowStyle = rememberSurfaceInterfaceStyle()
  val rowRetro = rowStyle.retroPaletteOrNull()
  val rowSig = rowStyle.signaturePaletteOrNull()
  val rowMinimal = rowStyle == SurfaceInterfaceStyle.MinimalOutline
  val rowBorderScale = rememberSurfaceBorderScale()
  val iconShape = when {
    rowRetro != null -> RoundedCornerShape(0.dp)
    rowSig != null -> RoundedCornerShape((rowSig.controlCornerRadius * 0.85f).coerceAtLeast(3.dp))
    else -> CircleShape
  }
  val iconBg = when {
    rowRetro != null && isSelected -> rowRetro.primary
    rowRetro != null -> rowRetro.surfaceAlt
    rowSig != null && isSelected -> rowSig.primary
    rowSig != null -> rowSig.surfaceAlt
    rowMinimal && isSelected -> colorScheme.primaryContainer
    rowMinimal -> colorScheme.surfaceContainerHighest
    else -> destination.pastelColor
  }
  val iconTint = when {
    rowRetro != null && isSelected -> rowRetro.onPrimary
    rowRetro != null -> rowRetro.ink
    rowSig != null && isSelected -> rowSig.onPrimary
    rowSig != null -> rowSig.ink
    rowMinimal && isSelected -> colorScheme.onPrimaryContainer
    rowMinimal -> colorScheme.onSurface
    else -> Color(0xFF1A1822)
  }
  val iconDashedSig = rowSig?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || rowBorderScale > 0f) }
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .alpha(if (destination.dimmed) 0.58f else 1f)
      .padding(horizontal = 14.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(
      modifier = Modifier
        .size(36.dp)
        .clip(iconShape)
        .background(iconBg, iconShape)
        .then(
          when {
            rowRetro != null -> Modifier.border(1.5.dp, rowRetro.border, iconShape)
            iconDashedSig != null ->
              Modifier.voidDashedBorder(
                enabled = true,
                color = if (isSelected) iconDashedSig.primary else iconDashedSig.border.copy(alpha = 0.65f),
                cornerRadius = (iconDashedSig.controlCornerRadius * 0.85f).coerceAtLeast(3.dp),
                strokeWidth = 1.dp,
              )
            rowSig != null ->
              Modifier.border(rowSig.borderWidth.coerceAtMost(1.5.dp), if (isSelected) rowSig.primary else rowSig.border, iconShape)
            rowMinimal ->
              Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f), iconShape)
            else -> Modifier
          },
        ),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = destination.icon,
        contentDescription = null,
        modifier = Modifier.size(19.dp),
        tint = iconTint,
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = destination.title,
          style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.5.sp,
          ),
          color = if (isSelected) (rowRetro?.primary ?: rowSig?.primary ?: colorScheme.primary)
          else (rowRetro?.ink ?: rowSig?.ink ?: colorScheme.onSurface),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (destination.naTag) {
          Text(
            text = "(N/A)",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
            color = rowRetro?.muted ?: rowSig?.muted ?: colorScheme.onSurfaceVariant,
          )
        }
        if (destination.experimental) {
          Surface(
            color = colorScheme.tertiaryContainer,
            shape = if (rowRetro != null) RoundedCornerShape(0.dp) else CircleShape,
            border = rowRetro?.let { BorderStroke(1.dp, it.border) },
          ) {
            Text(
              text = stringResource(R.string.pref_experimental_badge),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
      }

      Text(
        text = destination.summary,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
        color = rowRetro?.muted ?: rowSig?.muted ?: colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    val checked = destination.toggleChecked
    val onToggle = destination.onToggleChange
    if (checked != null && onToggle != null) {
      IconSwitch(checked = checked, onCheckedChange = onToggle)
    } else {
      Icon(
        imageVector = Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = (rowRetro?.muted ?: rowSig?.muted ?: colorScheme.onSurfaceVariant).copy(alpha = 0.80f),
      )
    }
  }
}

@Composable
private fun RetroColorSwatchGrid(
  selected: RetroColorPalette,
  onSelect: (RetroColorPalette) -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val retro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val rows = remember { RetroColorPalette.entries.chunked(3) }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    rows.forEach { rowItems ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        rowItems.forEach { option ->
          val isSelected = option == selected
          val border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) colorScheme.primary else (retro?.border ?: colorScheme.outlineVariant),
          )
          Surface(
            modifier = Modifier
              .weight(1f)
              .clip(RoundedCornerShape(0.dp))
              .clickable { onSelect(option) },
            shape = RoundedCornerShape(0.dp),
            color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerLowest,
            border = border,
          ) {
            Column(
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(10.dp)
                  .border(0.75.dp, Color.Gray.copy(alpha = 0.45f)),
              ) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(option.palette.background))
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(option.palette.primary))
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(option.palette.secondary))
              }
              Text(
                text = option.label,
                style = MaterialTheme.typography.labelSmall.copy(
                  fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                  fontSize = 10.sp,
                ),
                color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        repeat(3 - rowItems.size) {
          Spacer(modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun SurfaceInterfaceStylePickerDialog(
  currentStyle: SurfaceInterfaceStyle,
  onSelect: (SurfaceInterfaceStyle) -> Unit,
  onDismiss: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val effectiveCurrent = currentStyle
  val groups = remember {
    listOf(
      "Core Styles" to listOf(
        SurfaceInterfaceStyle.LiquidGlass,
        SurfaceInterfaceStyle.FrostedSatin,
        SurfaceInterfaceStyle.MinimalOutline,
      ),
      "Retro" to listOf(
        SurfaceInterfaceStyle.RetroArcade,
        SurfaceInterfaceStyle.RetroSnes,
      ),
      "Signature Style" to listOf(
        SurfaceInterfaceStyle.NeoBrutalPop,
        SurfaceInterfaceStyle.VoidDotRed,
      ),
    )
  }

  app.video.player.presentation.components.AppAlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = stringResource(R.string.pref_surface_style_title),
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        groups.forEach { (groupTitle, items) ->
          Text(
            text = groupTitle.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.7.sp,
            ),
            color = colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp),
          )
          Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items.forEach { styleOption ->
              val isSelected = styleOption == effectiveCurrent
              val sigPreview = styleOption.signaturePaletteOrNull()
              val itemShape = when {
                styleOption.isRetro -> RoundedCornerShape(0.dp)
                sigPreview != null -> RoundedCornerShape(sigPreview.controlCornerRadius)
                else -> RoundedCornerShape(12.dp)
              }
              val dotColor = when {
                sigPreview != null -> sigPreview.primary
                styleOption == SurfaceInterfaceStyle.LiquidGlass -> Color(0xFF00E5FF)
                styleOption == SurfaceInterfaceStyle.AmoledMatte -> Color(0xFF4FD1C5)
                styleOption == SurfaceInterfaceStyle.MaterialExpressive -> Color(0xFFB388FF)
                styleOption == SurfaceInterfaceStyle.FrostedSatin -> Color(0xFFA0C4FF)
                else -> colorScheme.onSurface
              }
              Surface(
                modifier = Modifier
                  .fillMaxWidth()
                  .clip(itemShape)
                  .clickable { onSelect(styleOption) },
                shape = itemShape,
                color = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                  width = if (isSelected) 2.dp else 1.dp,
                  color = if (isSelected) colorScheme.primary else colorScheme.outlineVariant,
                ),
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  if (styleOption == SurfaceInterfaceStyle.RetroArcade || styleOption == SurfaceInterfaceStyle.RetroSnes) {
                    val swatches =
                      if (styleOption == SurfaceInterfaceStyle.RetroArcade) {
                        listOf(Color(0xFF0F1426), Color(0xFF38F2FF), Color(0xFFFF4FD8))
                      } else {
                        listOf(Color(0xFFECE8DF), Color(0xFFC83E37), Color(0xFF2B4C7E))
                      }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                      swatches.forEach { c ->
                        Box(
                          modifier = Modifier
                            .size(9.dp)
                            .background(c)
                            .border(0.6.dp, Color.Black.copy(alpha = 0.35f)),
                        )
                      }
                    }
                  } else {
                    Box(
                      modifier = Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(1.dp, colorScheme.outline.copy(alpha = 0.5f), CircleShape),
                    )
                  }
                  Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                      text = stringResource(styleOption.titleRes),
                      style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                        fontSize = 13.sp,
                      ),
                      color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    )
                    Text(
                      text = stringResource(styleOption.summaryRes),
                      style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                      color = if (isSelected) colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant,
                    )
                  }
                  if (isSelected) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Check,
                      contentDescription = null,
                      tint = colorScheme.primary,
                      modifier = Modifier.size(18.dp),
                    )
                  }
                }
              }
            }
          }
        }
      }
    },
    confirmButton = {
      app.video.player.presentation.components.AppDialogTextButton(onClick = onDismiss) {
        Text("Done")
      }
    },
  )
}
