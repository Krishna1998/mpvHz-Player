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
import app.video.player.preferences.SettingsScreenStyle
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
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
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
    val settingsStyle by appearancePreferences.settingsScreenStyle.collectAsState()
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
      )
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    if (showSurfaceStyleDialog) {
      SurfaceInterfaceStylePickerDialog(
        currentStyle = surfaceInterfaceStyle,
        onSelect = { style ->
          val wasBlur = surfaceInterfaceStyle.usesBlurBackdrop
          appearancePreferences.surfaceInterfaceStyle.set(style)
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
            settingsStyle = settingsStyle,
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
        settingsStyle = settingsStyle,
        selectedScreen = null,
        onScreenSelected = { backstack.navigateTo(it) },
      )
    }
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun SettingsPane(
    sections: List<SettingsSection>,
    settingsStyle: SettingsScreenStyle,
    selectedScreen: Screen?,
    onScreenSelected: (Screen) -> Unit,
    modifier: Modifier = Modifier,
  ) {
    val backstack = LocalBackStack.current
    val colorScheme = MaterialTheme.colorScheme
    val emphasizedTypography = LocalEmphasizedTypography.current
    val wallpaperActive = LocalAppWallpaperActive.current

    val appearancePreferences = koinInject<AppearancePreferences>()
    val decoderPreferences = koinInject<DecoderPreferences>()
    val secureFolderPreferences = koinInject<SecureFolderPreferences>()

    val profileName by appearancePreferences.profileName.collectAsState()
    val liquidGlassEnabled by appearancePreferences.liquidGlassEnabled.collectAsState()
    val bottomNavBarStyle by appearancePreferences.bottomNavigationBarStyle.collectAsState()
    val tryHWDecoding by decoderPreferences.tryHWDecoding.collectAsState()
    val isSecureFolderEntryHidden by secureFolderPreferences.isEntryPointHidden.collectAsState()

    val containerBg = wallpaperAwareBackgroundColor()

    Box(modifier = Modifier.fillMaxSize().settingsScreenBackdrop(settingsStyle)) {
      Scaffold(
        containerColor = if (settingsStyle == SettingsScreenStyle.Android17Blur && !wallpaperActive) Color.Transparent else containerBg,
        topBar = {
          TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(
              containerColor = if (wallpaperActive || settingsStyle == SettingsScreenStyle.Android17Blur) Color.Transparent else containerBg,
            ),
            title = {
              Text(
                text = stringResource(R.string.pref_preferences),
                style = emphasizedTypography.titleLarge.copy(
                  fontWeight = if (settingsStyle == SettingsScreenStyle.AuroraBento || settingsStyle == SettingsScreenStyle.ExpressivePills) {
                    FontWeight.ExtraBold
                  } else {
                    FontWeight.SemiBold
                  },
                  fontSize = 24.sp,
                ),
                color = when (settingsStyle) {
                  SettingsScreenStyle.Android17Blur -> colorScheme.onSurface
                  else -> colorScheme.primary
                },
              )
            },
            navigationIcon = {
              AppTooltipIconButton(
                tooltipTitle = stringResource(R.string.back),
                tooltipDescription = "Close Settings",
                onClick = { backstack.popSafely() },
                anchorPosition = TooltipAnchorPosition.Below,
              ) {
                Icon(
                  Icons.RoundedFilled.ArrowBack,
                  contentDescription = stringResource(R.string.back),
                  tint = if (settingsStyle == SettingsScreenStyle.Android17Blur) colorScheme.onSurface else colorScheme.primary,
                )
              }
            },
            actions = {
              if (settingsStyle == SettingsScreenStyle.ExpressivePills) {
                Box(
                  modifier = Modifier
                    .padding(end = 10.dp)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                      Brush.linearGradient(
                        listOf(colorScheme.primary.copy(alpha = 0.35f), colorScheme.secondary.copy(alpha = 0.35f)),
                      ),
                    )
                    .clickable { onScreenSelected(ProfileScreen) },
                  contentAlignment = Alignment.Center,
                ) {
                  ProfileAvatar(size = 30.dp, tint = colorScheme.primary, contentDescription = stringResource(R.string.ui_profile))
                }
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
          // 1. Search pill bar (all 4 concepts)
          item(key = "settings_search_pill") {
            SettingsSearchPillBar(
              settingsStyle = settingsStyle,
              onClick = { backstack.navigateTo(SettingsSearchScreen) },
            )
          }

          // 2. Top concept hero / quick strip
          when (settingsStyle) {
            SettingsScreenStyle.AuroraBento -> {
              item(key = "aurora_hub_hero_profile") {
                AuroraProfileHeroCard(
                  profileName = profileName,
                  onClick = { onScreenSelected(ProfileScreen) },
                )
              }
              item(key = "aurora_hub_quick_grid") {
                AuroraHubQuickGrid(
                  onAppearanceClick = { onScreenSelected(AppearancePreferencesScreen) },
                  onEngineClick = { onScreenSelected(DecoderPreferencesScreen) },
                  onControlsClick = { onScreenSelected(PlayerControlsPreferencesScreen) },
                  onVaultClick = {
                    if (!isSecureFolderEntryHidden) {
                      onScreenSelected(SecureFolderSettingsScreen)
                    } else {
                      onScreenSelected(FoldersPreferencesScreen)
                    }
                  },
                  tryHwDecoding = tryHWDecoding,
                  isSecureFolderHidden = isSecureFolderEntryHidden,
                )
              }
            }

            SettingsScreenStyle.ExpressivePills -> {
              item(key = "expressive_quick_pills") {
                ExpressiveQuickChipStrip(
                  liquidGlassEnabled = liquidGlassEnabled,
                  tryHwDecoding = tryHWDecoding,
                  navBarStyle = bottomNavBarStyle,
                  onToggleLiquidGlass = { appearancePreferences.liquidGlassEnabled.set(!liquidGlassEnabled) },
                  onDecoderClick = { onScreenSelected(DecoderPreferencesScreen) },
                  onCycleNavStyle = {
                    val entries = BottomNavigationBarStyle.entries
                    val next = entries[(bottomNavBarStyle.ordinal + 1) % entries.size]
                    appearancePreferences.bottomNavigationBarStyle.set(next)
                  },
                )
              }
              item(key = "expressive_engine_spotlight") {
                EngineSpotlightBanner(
                  tryHwDecoding = tryHWDecoding,
                  onEngineClick = { onScreenSelected(DecoderPreferencesScreen) },
                  onStatsClick = { onScreenSelected(ProfileScreen) },
                )
              }
            }

            SettingsScreenStyle.MatteExpressive,
            SettingsScreenStyle.Android17Blur,
            -> {
              item(key = "clean_profile_summary") {
                ExpressiveProfileSummaryCard(
                  profileName = profileName,
                  subtitle = stringResource(R.string.profile_edit),
                  isAndroid17 = settingsStyle == SettingsScreenStyle.Android17Blur,
                  onClick = { onScreenSelected(ProfileScreen) },
                )
              }
            }
          }

          // 3. Unified categorized destinations rendered in the selected concept style
          sections.forEach { section ->
            item(key = section.title) {
              SettingsSectionBlock(
                section = section,
                settingsStyle = settingsStyle,
                selectedScreen = selectedScreen,
                onItemClick = { destination ->
                  destination.onCustomClick?.invoke() ?: onScreenSelected(destination.screen)
                },
              )
            }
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
    val surfaceInterfaceStyle by appearancePreferences.surfaceInterfaceStyle.collectAsState()
    val retroColorPalette by appearancePreferences.retroColorPalette.collectAsState()
    val retroScanlinesEnabled by appearancePreferences.retroScanlinesEnabled.collectAsState()
    val retroScanlineIntensity by appearancePreferences.retroScanlineIntensity.collectAsState()
    val tryHwDecoding by decoderPreferences.tryHWDecoding.collectAsState()

    val navStyleSummary =
      when (bottomNavStyle) {
        BottomNavigationBarStyle.FloatingGlow -> "Floating (Glow) • Per-tab colors"
        BottomNavigationBarStyle.FullDocked -> "Full Navigation Bar (Glow)"
        BottomNavigationBarStyle.FullDockedClean -> "Full Navigation Bar (Clean)"
        BottomNavigationBarStyle.FloatingLiquidGlass -> "Floating (Liquid Glass)"
        BottomNavigationBarStyle.FloatingSlimHairline -> "Slim Hairline Pill"
      }

    return listOf(
      SettingsSection(
        title = stringResource(R.string.pref_section_appearance_theme),
        tint = colorScheme.primary,
        items = listOfNotNull(
          SettingsDestination(
            title = stringResource(R.string.pref_appearance_title),
            summary = "Theme, AMOLED black, fonts",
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
            title = stringResource(R.string.pref_surface_style_title),
            summary = if (surfaceInterfaceStyle.isRetro) {
              "Retro • ${retroColorPalette.label} (9 color palettes)"
            } else {
              "${stringResource(surfaceInterfaceStyle.titleRes)} • ${stringResource(surfaceInterfaceStyle.summaryRes)}"
            },
            icon = Icons.RoundedFilled.AutoAwesome,
            screen = PreferencesScreen,
            gradient = listOf(Color(0xFF40C4FF), Color(0xFF536DFE)),
            pastelColor = Color(0xFFC2DCFF),
            onCustomClick = onSurfaceStyleClick,
          ),
          if (surfaceInterfaceStyle.isRetro) {
            SettingsDestination(
              title = "Retro Color",
              summary = "${retroColorPalette.label} • ${retroColorPalette.summary}",
              icon = Icons.RoundedFilled.Palette,
              screen = PreferencesScreen,
              gradient = listOf(Color(0xFFFFB000), Color(0xFFFF4FD8)),
              pastelColor = Color(0xFFFFE5B4),
              onCustomClick = {
                val all = RetroColorPalette.entries
                val next = all[(all.indexOf(retroColorPalette) + 1) % all.size]
                appearancePreferences.setRetroColorPalette(next)
              },
              footerContent = {
                RetroColorSwatchGrid(
                  selected = retroColorPalette,
                  onSelect = { appearancePreferences.setRetroColorPalette(it) },
                )
              },
            )
          } else {
            null
          },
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
          SettingsDestination(
            title = stringResource(R.string.pref_appearance_category_liquid_glass),
            summary = listOf(
              stringResource(R.string.pref_liquid_glass_optics),
              stringResource(R.string.pref_liquid_glass_colors),
              stringResource(R.string.pref_liquid_glass_highlights),
            ).joinToString(", "),
            icon = Icons.RoundedFilled.BlurOn,
            screen = LiquidGlassPreferencesScreen,
            gradient = listOf(Color(0xFF7C4DFF), Color(0xFF651FFF)),
            pastelColor = Color(0xFFC9A7D8),
            toggleChecked = liquidGlassEnabled,
            onToggleChange = { enabled ->
              appearancePreferences.liquidGlassEnabled.set(enabled)
              if (enabled && !appearancePreferences.surfaceInterfaceStyle.get().usesLiquidGlass) {
                appearancePreferences.surfaceInterfaceStyle.set(SurfaceInterfaceStyle.LiquidGlass)
              } else if (!enabled && appearancePreferences.surfaceInterfaceStyle.get().usesLiquidGlass) {
                appearancePreferences.surfaceInterfaceStyle.set(SurfaceInterfaceStyle.FrostedSatin)
              }
            },
          ),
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
            summary = stringResource(R.string.pref_gesture),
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
            summary = stringResource(R.string.pref_audio_summary),
            icon = Icons.RoundedFilled.Audiotrack,
            screen = AudioPreferencesScreen,
            gradient = listOf(Color(0xFF00B0FF), Color(0xFF2979FF)),
            pastelColor = Color(0xFFB5D8FA),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_codecs_title),
            summary = stringResource(R.string.pref_codecs_summary),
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
            summary = stringResource(R.string.pref_folders_summary),
            icon = Icons.RoundedFilled.Folder,
            screen = FoldersPreferencesScreen,
            gradient = listOf(Color(0xFF2979FF), Color(0xFF1565C0)),
            pastelColor = Color(0xFFB9C8DF),
          ),
          SettingsDestination(
            title = stringResource(R.string.pref_downloader_title),
            summary = stringResource(R.string.pref_downloader_summary),
            icon = Icons.RoundedFilled.Download,
            screen = DownloaderPreferencesScreen,
            gradient = listOf(Color(0xFF00B8D4), Color(0xFF0277BD)),
            pastelColor = Color(0xFFB3E5FC),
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
  settingsStyle: SettingsScreenStyle,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val glassEnabled = liquidGlassActive() &&
    (settingsStyle == SettingsScreenStyle.AuroraBento || settingsStyle == SettingsScreenStyle.Android17Blur)
  val bg = settingsFrostedCardColor(
    selected = false,
    isAndroid17 = settingsStyle != SettingsScreenStyle.MatteExpressive,
  )
  val border = settingsFrostedCardBorder(
    isAndroid17 = settingsStyle != SettingsScreenStyle.MatteExpressive,
  )

  val searchRetro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val searchShape = if (searchRetro != null) androidx.compose.foundation.shape.RoundedCornerShape(0.dp) else CircleShape
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .tvFocusHighlight(searchShape, focusedScale = 1.01f)
      .appGlassSurface(shape = searchShape, containerColor = bg, enabled = glassEnabled && searchRetro == null)
      .clip(searchShape)
      .clickable(onClick = onClick),
    shape = searchShape,
    color = if (glassEnabled && searchRetro == null) Color.Transparent else (searchRetro?.surface ?: bg),
    border = searchRetro?.let { androidx.compose.foundation.BorderStroke(1.5.dp, it.border) } ?: border,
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
 * Concept 1: Aurora Hero Profile Card with active theme badge pill.
 */
@Composable
private fun AuroraProfileHeroCard(
  profileName: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val glassEnabled = liquidGlassActive()

  Surface(
    modifier = modifier
      .fillMaxWidth()
      .tvFocusMemory(ProfileScreen)
      .tvFocusHighlight(RoundedCornerShape(26.dp), focusedScale = 1.02f)
      .appGlassSurface(shape = RoundedCornerShape(26.dp), containerColor = colorScheme.surfaceContainerLow, enabled = glassEnabled)
      .clip(RoundedCornerShape(26.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(26.dp),
    color = if (glassEnabled) Color.Transparent else colorScheme.surfaceContainerLow,
    border = BorderStroke(
      width = 1.dp,
      brush = Brush.linearGradient(
        colors = listOf(
          colorScheme.primary.copy(alpha = 0.50f),
          colorScheme.tertiary.copy(alpha = 0.35f),
          colorScheme.outlineVariant.copy(alpha = 0.65f),
        ),
      ),
    ),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(
        modifier = Modifier
          .size(54.dp)
          .clip(CircleShape)
          .background(
            Brush.linearGradient(
              listOf(colorScheme.primary.copy(alpha = 0.38f), colorScheme.tertiary.copy(alpha = 0.38f)),
            ),
          )
          .padding(2.5.dp),
        contentAlignment = Alignment.Center,
      ) {
        ProfileAvatar(size = 50.dp, tint = colorScheme.primary, contentDescription = null)
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = profileName.ifBlank { stringResource(R.string.ui_profile) },
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 17.sp),
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.profile_edit),
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = colorScheme.onSurfaceVariant,
        )
      }

      Surface(
        shape = CircleShape,
        color = colorScheme.surfaceContainerHighest.copy(alpha = 0.60f),
        modifier = Modifier.size(32.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.RoundedFilled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

/**
 * Concept 1: Aurora Hub 2x2 Quick-Look Bento Grid
 */
@Composable
private fun AuroraHubQuickGrid(
  onAppearanceClick: () -> Unit,
  onEngineClick: () -> Unit,
  onControlsClick: () -> Unit,
  onVaultClick: () -> Unit,
  tryHwDecoding: Boolean,
  isSecureFolderHidden: Boolean,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      AuroraHubTile(
        title = stringResource(R.string.pref_appearance_title),
        subtitle = "Optics & Theme",
        statusBadge = "ACTIVE",
        badgeColor = colorScheme.primary,
        icon = Icons.RoundedFilled.Palette,
        iconGradient = listOf(Color(0xFFB388FF), Color(0xFF7C4DFF)),
        modifier = Modifier.weight(1f).fillMaxHeight(),
        onClick = onAppearanceClick,
        bottomContent = {
          Row(modifier = Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(colorScheme.primary))
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(colorScheme.tertiary))
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(colorScheme.secondary))
          }
        },
      )

      AuroraHubTile(
        title = stringResource(R.string.pref_decoder),
        subtitle = if (tryHwDecoding) "mpv • HW+ Direct" else "mpv • Software",
        statusBadge = if (tryHwDecoding) "HW+" else "SW",
        badgeColor = Color(0xFF00E676),
        icon = Icons.RoundedFilled.DeveloperBoard,
        iconGradient = listOf(Color(0xFF00E676), Color(0xFF00B0FF)),
        modifier = Modifier.weight(1f).fillMaxHeight(),
        onClick = onEngineClick,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      AuroraHubTile(
        title = stringResource(R.string.pref_layout_title),
        subtitle = stringResource(R.string.pref_gesture),
        statusBadge = "CUSTOM",
        badgeColor = Color(0xFFFF4081),
        icon = Icons.RoundedFilled.GridView,
        iconGradient = listOf(Color(0xFFFF4081), Color(0xFFC51162)),
        modifier = Modifier.weight(1f).fillMaxHeight(),
        onClick = onControlsClick,
      )

      if (!isSecureFolderHidden) {
        AuroraHubTile(
          title = stringResource(R.string.secure_folder_settings_title),
          subtitle = "Biometric Vault",
          statusBadge = "VAULT",
          badgeColor = Color(0xFFFFB300),
          icon = Icons.RoundedFilled.Lock,
          iconGradient = listOf(Color(0xFFFFB300), Color(0xFFFF6D00)),
          modifier = Modifier.weight(1f).fillMaxHeight(),
          onClick = onVaultClick,
        )
      } else {
        AuroraHubTile(
          title = stringResource(R.string.pref_folders_title),
          subtitle = "Storage Folders",
          statusBadge = "STORAGE",
          badgeColor = Color(0xFF2979FF),
          icon = Icons.RoundedFilled.Folder,
          iconGradient = listOf(Color(0xFF2979FF), Color(0xFF1565C0)),
          modifier = Modifier.weight(1f).fillMaxHeight(),
          onClick = onVaultClick,
        )
      }
    }
  }
}

@Composable
private fun AuroraHubTile(
  title: String,
  subtitle: String,
  statusBadge: String,
  badgeColor: Color,
  icon: AppIcon,
  iconGradient: List<Color>,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  bottomContent: (@Composable () -> Unit)? = null,
) {
  val colorScheme = MaterialTheme.colorScheme
  val retro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val glassEnabled = retro == null && liquidGlassActive()
  val shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(20.dp)
  val cardBg = retro?.surface ?: settingsFrostedCardColor(isAndroid17 = true)
  val cardBorder = retro?.let { BorderStroke(1.5.dp, it.border) } ?: settingsFrostedCardBorder(isAndroid17 = true)

  Surface(
    modifier = modifier
      .tvFocusHighlight(shape, focusedScale = 1.02f)
      .appGlassSurface(shape = shape, containerColor = cardBg, enabled = glassEnabled)
      .clip(shape)
      .clickable(onClick = onClick),
    shape = shape,
    color = if (glassEnabled) Color.Transparent else cardBg,
    border = cardBorder,
    tonalElevation = if (retro != null) 0.dp else 1.dp,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              Brush.linearGradient(iconGradient.map { it.copy(alpha = 0.28f) }),
            ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = Color.White,
          )
        }

        Surface(
          shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape,
          color = badgeColor.copy(alpha = 0.16f),
          border = BorderStroke(if (retro != null) 1.dp else 0.8.dp, if (retro != null) retro.border else badgeColor.copy(alpha = 0.40f)),
        ) {
          Text(
            text = statusBadge,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 9.sp, letterSpacing = 0.5.sp),
            color = badgeColor,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp),
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      bottomContent?.invoke()
    }
  }
}

/**
 * Concept 2: Expressive Quick-Toggle Pill Strip & Horizon Engine Spotlight Card.
 */
@Composable
private fun ExpressiveQuickChipStrip(
  liquidGlassEnabled: Boolean,
  tryHwDecoding: Boolean,
  navBarStyle: BottomNavigationBarStyle,
  onToggleLiquidGlass: () -> Unit,
  onDecoderClick: () -> Unit,
  onCycleNavStyle: () -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    QuickPillChip(
      label = if (liquidGlassEnabled) "Liquid Glass • ON" else "Liquid Glass • OFF",
      accent = MaterialTheme.colorScheme.primary,
      active = liquidGlassEnabled,
      onClick = onToggleLiquidGlass,
    )
    QuickPillChip(
      label = if (tryHwDecoding) "Decoder • HW+" else "Decoder • SW",
      accent = Color(0xFF00E676),
      active = tryHwDecoding,
      onClick = onDecoderClick,
    )
    QuickPillChip(
      label = when (navBarStyle) {
        BottomNavigationBarStyle.FloatingGlow -> "Nav • Glow"
        BottomNavigationBarStyle.FullDocked -> "Nav • Full Glow"
        BottomNavigationBarStyle.FullDockedClean -> "Nav • Full"
        BottomNavigationBarStyle.FloatingLiquidGlass -> "Nav • Glass"
        BottomNavigationBarStyle.FloatingSlimHairline -> "Nav • Slim"
      },
      accent = Color(0xFF38BDF8),
      active = navBarStyle != BottomNavigationBarStyle.FloatingLiquidGlass,
      onClick = onCycleNavStyle,
    )
  }
}

@Composable
private fun QuickPillChip(
  label: String,
  accent: Color,
  active: Boolean,
  onClick: () -> Unit,
) {
  val retro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val chipShape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape
  val chipBg = when {
    retro != null && active -> retro.primary
    retro != null -> retro.surface
    active -> accent.copy(alpha = 0.16f)
    else -> settingsFrostedCardColor(isAndroid17 = true)
  }
  val chipBorder = when {
    retro != null -> BorderStroke(1.5.dp, if (active) retro.border else retro.border.copy(alpha = 0.85f))
    active -> BorderStroke(1.dp, accent.copy(alpha = 0.65f))
    else -> settingsFrostedCardBorder(isAndroid17 = true)
  }
  Surface(
    modifier = Modifier.clip(chipShape).clickable(onClick = onClick),
    shape = chipShape,
    color = chipBg,
    border = chipBorder,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
      color = when {
        retro != null && active -> retro.onPrimary
        retro != null -> retro.ink
        active -> Color.White
        else -> MaterialTheme.colorScheme.onSurfaceVariant
      },
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun EngineSpotlightBanner(
  tryHwDecoding: Boolean,
  onEngineClick: () -> Unit,
  onStatsClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val retro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(20.dp)
  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .clickable(onClick = onEngineClick),
    shape = shape,
    color = retro?.surface ?: colorScheme.surfaceContainerLow,
    border = if (retro != null) {
      BorderStroke(1.5.dp, retro.border)
    } else {
      BorderStroke(
        1.dp,
        Brush.horizontalGradient(listOf(colorScheme.primary.copy(alpha = 0.5f), Color(0xFF38BDF8).copy(alpha = 0.55f))),
      )
    },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colorScheme.primary.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.DeveloperBoard,
          contentDescription = null,
          modifier = Modifier.size(22.dp),
          tint = Color(0xFF67E8F9),
        )
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = "Horizon Engine • mpv",
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = colorScheme.onSurface,
        )
        Text(
          text = if (tryHwDecoding) "HW+ Active • Watch Stats & Codecs" else "Software • Watch Stats & Codecs",
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Surface(
        modifier = Modifier.clip(if (retro != null) RoundedCornerShape(0.dp) else CircleShape).clickable(onClick = onStatsClick),
        shape = if (retro != null) RoundedCornerShape(0.dp) else CircleShape,
        color = retro?.primary ?: Color(0xFF67E8F9),
        border = retro?.let { BorderStroke(1.dp, it.border) },
      ) {
        Text(
          text = "VIEW STATS",
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 10.sp),
          color = Color(0xFF042029),
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }
  }
}

/**
 * Concepts 3 & 4: Clean Profile Summary Row (Matte Expressive or Android 17 Frosted).
 */
@Composable
private fun ExpressiveProfileSummaryCard(
  profileName: String,
  subtitle: String,
  isAndroid17: Boolean,
  onClick: () -> Unit,
) {
  val colorScheme = MaterialTheme.colorScheme
  val retro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
  val glassEnabled = retro == null && isAndroid17 && liquidGlassActive()
  val shape = if (retro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp)
  val bg = retro?.surface ?: settingsFrostedCardColor(isAndroid17 = isAndroid17)
  val cardBorder = retro?.let { BorderStroke(1.5.dp, it.border) } ?: settingsFrostedCardBorder(isAndroid17 = isAndroid17)
  val displayName = profileName.ifBlank { stringResource(R.string.ui_profile) }

  Surface(
    modifier = Modifier
      .fillMaxWidth()
      .tvFocusMemory(ProfileScreen)
      .tvFocusHighlight(shape, focusedScale = 1.01f)
      .appGlassSurface(shape = shape, containerColor = bg, enabled = glassEnabled)
      .clip(shape)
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
      if (isAndroid17) {
        Box(
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color(0xFFD9C2FF)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = displayName.first().uppercaseChar().toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color(0xFF1A1625),
          )
        }
      } else {
        Box(
          modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(colorScheme.primary.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          ProfileAvatar(size = 24.dp, tint = colorScheme.primary, contentDescription = null)
        }
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = displayName,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
          color = if (isAndroid17) colorScheme.primary else colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Icon(
        imageVector = Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
      )
    }
  }
}

/**
 * Shared grouped section renderer adapting cleanly across all 4 SettingsScreenStyle concepts.
 */
@Composable
private fun SettingsSectionBlock(
  section: SettingsSection,
  settingsStyle: SettingsScreenStyle,
  selectedScreen: Screen?,
  onItemClick: (SettingsDestination) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = MaterialTheme.colorScheme
  val segmented = settingsStyle == SettingsScreenStyle.MatteExpressive ||
    settingsStyle == SettingsScreenStyle.Android17Blur

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(if (segmented) 6.dp else 6.dp),
  ) {
    Text(
      text = if (segmented) section.title else section.title.uppercase(),
      style = if (segmented) {
        MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
      } else {
        MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, letterSpacing = 0.8.sp)
      },
      color = when (settingsStyle) {
        SettingsScreenStyle.AuroraBento -> colorScheme.primary.copy(alpha = 0.85f)
        SettingsScreenStyle.ExpressivePills -> section.tint.copy(alpha = 0.90f)
        SettingsScreenStyle.MatteExpressive,
        SettingsScreenStyle.Android17Blur,
        -> colorScheme.primary
      },
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
    )

    if (segmented) {
      val glassEnabled = settingsStyle == SettingsScreenStyle.Android17Blur && liquidGlassActive()
      val isAndroid17 = settingsStyle == SettingsScreenStyle.Android17Blur
      val baseCardColor = settingsFrostedCardColor(selected = false, isAndroid17 = isAndroid17)
      val selectedCardColor = settingsFrostedCardColor(selected = true, isAndroid17 = isAndroid17)
      val cardBorder = settingsFrostedCardBorder(isAndroid17 = isAndroid17)
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        section.items.forEachIndexed { index, destination ->
          val itemShape = rememberConnectedShape(
            index = index,
            itemCount = section.items.size,
            layout = ConnectedLayout.Vertical,
          )
          val isSelected = selectedScreen == destination.screen && destination.toggleChecked == null
          val cardColor = if (isSelected) selectedCardColor else baseCardColor

          val itemStyleNow = rememberSurfaceInterfaceStyle()
          Surface(
            modifier = Modifier
              .fillMaxWidth()
              .tvFocusMemory(destination.screen)
              .tvFocusHighlight(itemShape, focusedScale = 1.01f)
              .appGlassSurface(shape = itemShape, containerColor = cardColor, enabled = glassEnabled)
              .clip(itemShape)
              .clickable { onItemClick(destination) },
            shape = itemShape,
            color = if (glassEnabled) Color.Transparent else cardColor,
            border = cardBorder,
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .softClayHighlight(itemStyleNow, cornerRadius = itemStyleNow.signaturePaletteOrNull()?.cardCornerRadius ?: 22.dp),
            ) {
              SettingsDestinationRowContent(
                destination = destination,
                settingsStyle = settingsStyle,
                isSelected = isSelected,
                sectionTint = section.tint,
              )
              destination.footerContent?.invoke()
            }
          }
        }
      }
    } else {
      val glassEnabled = liquidGlassActive()
      val styleNow = rememberSurfaceInterfaceStyle()
      val containerShape = when {
        styleNow.retroPaletteOrNull() != null -> RoundedCornerShape(0.dp)
        styleNow.signaturePaletteOrNull() != null -> RoundedCornerShape(styleNow.signaturePaletteOrNull()!!.cardCornerRadius)
        else -> RoundedCornerShape(22.dp)
      }
      val containerColor = settingsFrostedCardColor(isAndroid17 = true)
      val containerBorder = settingsFrostedCardBorder(isAndroid17 = true)
      Surface(
        shape = containerShape,
        color = if (glassEnabled) Color.Transparent else containerColor,
        border = containerBorder,
        modifier = Modifier
          .fillMaxWidth()
          .appGlassSurface(shape = containerShape, containerColor = containerColor, enabled = glassEnabled)
          .softClayHighlight(styleNow, cornerRadius = styleNow.signaturePaletteOrNull()?.cardCornerRadius ?: 22.dp),
      ) {
        Column(modifier = Modifier.fillMaxWidth()) {
          section.items.forEachIndexed { index, destination ->
            if (index > 0) {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 64.dp)
                  .height(0.6.dp)
                  .background(colorScheme.outlineVariant.copy(alpha = 0.55f)),
              )
            }
            val isSelected = selectedScreen == destination.screen && destination.toggleChecked == null
            val nonSegSelectedColor = settingsFrostedCardColor(selected = true, isAndroid17 = true)
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .background(if (isSelected) nonSegSelectedColor else Color.Transparent)
                .tvFocusMemory(destination.screen)
                .tvFocusHighlight(RoundedCornerShape(0.dp), focusedScale = 1.01f)
                .clickable { onItemClick(destination) },
            ) {
              SettingsDestinationRowContent(
                destination = destination,
                settingsStyle = settingsStyle,
                isSelected = isSelected,
                sectionTint = section.tint,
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
  settingsStyle: SettingsScreenStyle,
  isSelected: Boolean,
  sectionTint: Color,
) {
  val colorScheme = MaterialTheme.colorScheme
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    when (settingsStyle) {
      SettingsScreenStyle.AuroraBento -> {
        val isDarkNow = rememberSurfaceIsDark()
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(destination.gradient.map { it.copy(alpha = 0.28f) })),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = destination.icon,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (isDarkNow) Color.White else colorScheme.onSurface,
          )
        }
      }

      SettingsScreenStyle.ExpressivePills -> {
        Box(
          modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(sectionTint.copy(alpha = 0.14f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = destination.icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = sectionTint,
          )
        }
      }

      SettingsScreenStyle.MatteExpressive -> {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(colorScheme.primary.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = destination.icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = colorScheme.primary,
          )
        }
      }

      SettingsScreenStyle.Android17Blur -> {
        Box(
          modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(destination.pastelColor),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = destination.icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = Color(0xFF1A1822),
          )
        }
      }
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = destination.title,
          style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = if (settingsStyle == SettingsScreenStyle.AuroraBento) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = 14.5.sp,
          ),
          color = if (isSelected) colorScheme.primary else colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (destination.experimental) {
          val expRetro = rememberSurfaceInterfaceStyle().retroPaletteOrNull()
          Surface(
            color = colorScheme.tertiaryContainer,
            shape = if (expRetro != null) RoundedCornerShape(0.dp) else CircleShape,
            border = expRetro?.let { BorderStroke(1.dp, it.border) },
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
        color = colorScheme.onSurfaceVariant,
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
        tint = colorScheme.onSurfaceVariant.copy(alpha = 0.50f),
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
  val effectiveCurrent = if (currentStyle.isRetro) SurfaceInterfaceStyle.Retro else currentStyle
  val groups = remember {
    listOf(
      "Core Styles" to listOf(
        SurfaceInterfaceStyle.LiquidGlass,
        SurfaceInterfaceStyle.AmoledMatte,
        SurfaceInterfaceStyle.MaterialExpressive,
        SurfaceInterfaceStyle.FrostedSatin,
        SurfaceInterfaceStyle.MinimalOutline,
      ),
      "Retro (9 Color Palettes)" to listOf(SurfaceInterfaceStyle.Retro),
      "New Signature Styles" to listOf(
        SurfaceInterfaceStyle.NeoBrutalPop,
        SurfaceInterfaceStyle.SwissStudio,
        SurfaceInterfaceStyle.CozySepiaPaper,
        SurfaceInterfaceStyle.NordicAurora,
        SurfaceInterfaceStyle.BlueprintHud,
        SurfaceInterfaceStyle.SoftClay3D,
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
                  if (styleOption == SurfaceInterfaceStyle.Retro) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                      listOf(
                        Color(0xFF38F2FF),
                        Color(0xFFFFB000),
                        Color(0xFF39FF7A),
                        Color(0xFFFF7A3D),
                        Color(0xFFC83E37),
                      ).forEach { c ->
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
