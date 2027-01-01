/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.preferences

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import app.video.player.R
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.preferences.preference.PreferenceStore
import app.video.player.preferences.preference.Preference
import app.video.player.preferences.preference.collectAsState
import app.video.player.preferences.preference.getEnum
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceIsDark
import app.video.player.ui.liquidglass.styledBorderStroke
import app.video.player.ui.liquidglass.styledSolidBackground
import app.video.player.ui.theme.LocalAppWallpaperActive
import org.koin.compose.koinInject
import app.video.player.ui.background.BackgroundType
import app.video.player.ui.background.RandomInterval
import app.video.player.ui.theme.AppTheme
import app.video.player.ui.theme.CustomThemeDefinition
import app.video.player.ui.theme.DarkMode
import app.video.player.ui.theme.WallpaperScaleMode
import app.video.player.ui.theme.spacing
import app.video.player.ui.player.controls.components.rememberTvInitialFocusRequester
import app.video.player.ui.player.controls.components.tvFocusGroup
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.player.controls.components.tvInitialFocus
import app.video.player.utils.device.DeviceFormFactor
import app.video.player.utils.device.DevicePerformance
import kotlinx.collections.immutable.ImmutableList

enum class LiquidGlassHighlightStyle { Component, Default, Ambient, Plain }

class AppearancePreferences(
  preferenceStore: PreferenceStore,
  context: Context,
) {
  companion object {
    const val CUSTOM_WALLPAPER_URI_KEY = "custom_wallpaper_uri"
  }

  private val television = DeviceFormFactor.isTelevision(context)

  val darkMode = preferenceStore.getEnum("dark_mode", DarkMode.System)
  val appTheme = preferenceStore.getEnum("app_theme", AppTheme.HoloOpal)
  val customTheme = preferenceStore.getString("custom_theme", "")
  val selectedCustomThemeName = preferenceStore.getString("selected_custom_theme_name", "")
  val customWallpaperUri = preferenceStore.getString(CUSTOM_WALLPAPER_URI_KEY, "")
  val customWallpaperScaleMode = preferenceStore.getEnum("custom_wallpaper_scale_mode", WallpaperScaleMode.Fill)
  val customWallpaperBlur = preferenceStore.getFloat("custom_wallpaper_blur", 0f)
  val customWallpaperAlpha = preferenceStore.getFloat("custom_wallpaper_alpha", 1f)
  val amoledMode = preferenceStore.getBoolean("amoled_mode", true)
  // Opt-in: glass records the screen behind it every frame and moves player video to a TextureView.
  val liquidGlassEnabled =
    preferenceStore.getBoolean("liquid_glass_enabled", true)
  val liquidGlassInHdr = preferenceStore.getBoolean("liquid_glass_in_hdr", false)
  val liquidGlassOpacity = preferenceStore.getFloat("liquid_glass_opacity", 1f)
  val liquidGlassBlur = preferenceStore.getFloat("liquid_glass_blur", 1f)
  val liquidGlassRefractionHeight = preferenceStore.getFloat("liquid_glass_refraction_height", 1f)
  val liquidGlassRefractionAmount = preferenceStore.getFloat("liquid_glass_refraction_amount", 1f)
  val liquidGlassDepthEffect = preferenceStore.getBoolean("liquid_glass_depth_effect", false)
  val liquidGlassChromaticAberration = preferenceStore.getBoolean("liquid_glass_chromatic_aberration", true)
  val liquidGlassVibrancy = preferenceStore.getBoolean("liquid_glass_vibrancy", true)
  val liquidGlassSaturation = preferenceStore.getFloat("liquid_glass_saturation", 1f)
  val liquidGlassBrightness = preferenceStore.getFloat("liquid_glass_brightness", 0f)
  val liquidGlassContrast = preferenceStore.getFloat("liquid_glass_contrast", 1f)
  val liquidGlassHighlightStyle = preferenceStore.getEnum("liquid_glass_highlight_style", LiquidGlassHighlightStyle.Component)
  val liquidGlassHighlightStrength = preferenceStore.getFloat("liquid_glass_highlight_strength", 1f)
  val liquidGlassHighlightWidth = preferenceStore.getFloat("liquid_glass_highlight_width", 1f)
  val liquidGlassHighlightBlur = preferenceStore.getFloat("liquid_glass_highlight_blur", 1f)
  val navigationBarGlow = preferenceStore.getBoolean("navigation_bar_glow", true)
  val navigationBarPerTabColors = preferenceStore.getBoolean("navigation_bar_per_tab_colors", true)
  val bottomNavigationBarStyle =
    preferenceStore.getEnum("bottom_navigation_bar_style", BottomNavigationBarStyle.SlimHairlineMultiGlow)
  val surfaceBorderStyle =
    preferenceStore.getEnum("surface_border_style", SurfaceBorderStyle.Crisp)
  val showDailyGreeting = preferenceStore.getBoolean("show_daily_greeting", true)
  val showIndianFestivalWishes = preferenceStore.getBoolean("show_indian_festival_wishes", true)
  val dismissedGreetingKey = preferenceStore.getString("dismissed_greeting_key", "")
  val swipeBetweenMainTabs = preferenceStore.getBoolean("swipe_between_main_tabs", false)
  val dailyWallpaperSource = preferenceStore.getEnum("daily_wallpaper_source", DailyWallpaperSource.Off)
  val dailyWallpaperCategory = preferenceStore.getEnum("daily_wallpaper_category", DailyWallpaperCategory.Amoled)
  val dailyWallpaperLastDate = preferenceStore.getString("daily_wallpaper_last_date", "")
  val dailyWallpaperCredit = preferenceStore.getString("daily_wallpaper_credit", "")
  val surfaceInterfaceStyle = preferenceStore.getEnum("surface_interface_style", SurfaceInterfaceStyle.LiquidGlass)
  val retroColorPalette = preferenceStore.getEnum("retro_color_palette", app.video.player.ui.theme.RetroColorPalette.Arcade)
  val retroScanlinesEnabled = preferenceStore.getBoolean("retro_scanlines_enabled", false)
  val retroScanlineIntensity = preferenceStore.getEnum("retro_scanline_intensity", RetroScanlineIntensity.Light)

  fun setRetroColorPalette(palette: app.video.player.ui.theme.RetroColorPalette) {
    app.video.player.ui.theme.ActiveRetroColorPalette.value = palette
    retroColorPalette.set(palette)
  }
  val hideNavigationBarLabels = preferenceStore.getBoolean("hide_navigation_bar_labels", false)
  val shrinkNavigationBarOnScroll = preferenceStore.getBoolean("shrink_navigation_bar_on_scroll", false)
  val progressiveNavigationBlur = preferenceStore.getBoolean("progressive_navigation_blur", !DevicePerformance.isLowEnd)
  val useSystemFont = preferenceStore.getBoolean("use_system_font", true)
  val googleFontFamily = preferenceStore.getString("google_font_family", "")
  val googleFontRevision = preferenceStore.getInt("google_font_revision", 0)
  val appFontScale = preferenceStore.getFloat("app_font_scale", 1.0f)
  val appUiScale = preferenceStore.getFloat("app_ui_scale", 0.90f)
  val unlimitedNameLines = preferenceStore.getBoolean("unlimited_name_lines", false)
  val forceDarkPlayerButtonsBackground = preferenceStore.getBoolean("force_dark_player_buttons_background", false)
  val hidePlayerButtonsBackground = preferenceStore.getBoolean("hide_player_buttons_background", false)
  val hideVideoTitle = preferenceStore.getBoolean("hide_video_title", false)
  val playerButtonsOpacity = preferenceStore.getFloat("player_buttons_opacity", 1.0f)
  val playerButtonsScale = preferenceStore.getFloat("player_buttons_scale", 1.0f)
  val seekbarOpacity = preferenceStore.getFloat("seekbar_opacity", 1.0f)
  val showUnplayedOldVideoLabel = preferenceStore.getBoolean("show_unplayed_old_video_label", true)
  val unplayedOldVideoDays = preferenceStore.getInt("unplayed_old_video_days", 7)
  val hideScrollbar = preferenceStore.getBoolean("hide_scrollbar", true)
  val seekbarStyle = preferenceStore.getEnum("seekbar_style", SeekbarStyle.Thick)
  val audioSeekbarStyle = preferenceStore.getEnum("audio_seekbar_style", SeekbarStyle.CyberLaser)
  val showContinueWatchingBadges = preferenceStore.getBoolean("show_continue_watching_badges", false)
  val volumeAndBrightnessHudStyle =
    preferenceStore.getEnum("volume_and_brightness_hud_style", VolumeAndBrightnessHudStyle.DynamicIsland)
  val portraitSeekbarPlacement =
    preferenceStore.getEnum("portrait_seekbar_placement", SeekbarPlacement.AboveButtons)
  val landscapeSeekbarPlacement =
    preferenceStore.getEnum("landscape_seekbar_placement", SeekbarPlacement.BelowButtons)
  val portraitPlaybackControlsPlacement =
    preferenceStore.getEnum("portrait_playback_controls_placement", PlaybackControlsPlacement.Center)
  val landscapePlaybackControlsPlacement =
    preferenceStore.getEnum("landscape_playback_controls_placement", PlaybackControlsPlacement.Center)
  val videoPlayerButtonStyle =
    preferenceStore.getEnum("video_player_button_style", VideoPlayerButtonStyle.Default)
  // Absolute background level: 0.55 keeps each button's designed tint, 1 is opaque, 0 is clear.
  // A new key, because "player_buttons_opacity" stored a multiplier whose 100% kept buttons translucent.
  val playerButtonsBackgroundOpacity = preferenceStore.getFloat("player_buttons_background_opacity", 0.55f)
  val showProfileTab = preferenceStore.getBoolean("show_profile_tab", false)
  val showNetworkTab = preferenceStore.getBoolean("show_network_tab", true)
  val showYouTubeTab = preferenceStore.getBoolean("show_youtube_tab", true)
  val profileName = preferenceStore.getString("profile_name", "")
  val profileImagePath = preferenceStore.getString("profile_image_path", "")
  /** Persistent visual order of bottom navigation tabs. Home remains the root destination. */
  val bottomNavigationOrder = preferenceStore.getObject(
    key = "bottom_navigation_tab_order",
    defaultValue = listOf("HOME", "MOVIES", "MUSIC", "NETWORK", "YOUTUBE"),
    serializer = { order -> order.joinToString(",") },
    deserializer = { stored ->
      val defaults = listOf("HOME", "MOVIES", "MUSIC", "NETWORK", "YOUTUBE")
      val parsed = stored.split(",").map(String::trim).filter { it in defaults }.distinct()
      listOf("HOME") + parsed.filterNot { it == "HOME" } + defaults.drop(1).filterNot { it in parsed }
    },
  )
  val showQuickPlayFab = preferenceStore.getBoolean("show_quick_play_fab", false)
  val enabledBottomNavTabs = preferenceStore.getStringSet(
    "enabled_bottom_nav_tabs",
    setOf("HOME", "MOVIES", "MUSIC", "NETWORK"),
  )
  val quickPlayFabDirect = preferenceStore.getBoolean("quick_play_fab_direct", false)

  // Seasonal backdrops animate behind every screen; TV boxes start without them.
  val seasonalThemes = preferenceStore.getBoolean("seasonal_themes", !television)

  fun resetLiquidGlassOptions() {
    listOf<Preference<*>>(
      liquidGlassOpacity, liquidGlassBlur, liquidGlassRefractionHeight, liquidGlassRefractionAmount,
      liquidGlassDepthEffect, liquidGlassChromaticAberration, liquidGlassVibrancy,
      liquidGlassSaturation, liquidGlassBrightness, liquidGlassContrast,
      liquidGlassHighlightStyle, liquidGlassHighlightStrength, liquidGlassHighlightWidth, liquidGlassHighlightBlur,
    ).forEach { it.delete() }
  }

  val topLeftControls =
    preferenceStore.getString(
      "top_left_controls",
      "BACK_ARROW,VIDEO_TITLE",
    )

  val topRightControls =
    preferenceStore.getString(
      "top_right_controls",
      "AUDIO_MODE,VIDEO_QUALITY",
    )

  val bottomRightControls =
    preferenceStore.getString(
      "bottom_right_controls",
      "PLAYBACK_SPEED,ASPECT_RATIO,PICTURE_IN_PICTURE,MORE_OPTIONS",
    )

  val bottomLeftControls =
    preferenceStore.getString(
      "bottom_left_controls",
      "BATTERY_SAVER,BOOKMARKS_CHAPTERS,SUBTITLES,AUDIO_TRACK",
    )

  val portraitBottomControls =
    preferenceStore.getString(
      "portrait_bottom_controls",
      "SCREEN_ROTATION,AUDIO_TRACK,SUBTITLES,PLAYBACK_SPEED,MORE_OPTIONS",
    )

  init {
    // The advanced Liquid Glass optics rely on modern Android rendering primitives. A restored
    // preference must not re-enable the expensive glass path on Android 11 or below.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && liquidGlassEnabled.get()) {
      liquidGlassEnabled.set(false)
    }

    if (selectedCustomThemeName.get().isBlank()) {
      CustomThemeDefinition.parse(customTheme.get())?.let { legacyTheme ->
        selectedCustomThemeName.set(legacyTheme.name)
      }
    }

    // Seamless migration: Retro now lives directly as Retro Arcade / Retro SNES inside Surface interface style.
    when (surfaceInterfaceStyle.get()) {
      SurfaceInterfaceStyle.Retro -> {
        if (retroColorPalette.get() == app.video.player.ui.theme.RetroColorPalette.Snes) {
          surfaceInterfaceStyle.set(SurfaceInterfaceStyle.RetroSnes)
        } else {
          retroColorPalette.set(app.video.player.ui.theme.RetroColorPalette.Arcade)
          surfaceInterfaceStyle.set(SurfaceInterfaceStyle.RetroArcade)
        }
      }
      SurfaceInterfaceStyle.RetroArcade -> {
        retroColorPalette.set(app.video.player.ui.theme.RetroColorPalette.Arcade)
      }
      SurfaceInterfaceStyle.RetroGameBoy -> {
        retroColorPalette.set(app.video.player.ui.theme.RetroColorPalette.Arcade)
        surfaceInterfaceStyle.set(SurfaceInterfaceStyle.RetroArcade)
      }
      SurfaceInterfaceStyle.RetroSnes -> {
        retroColorPalette.set(app.video.player.ui.theme.RetroColorPalette.Snes)
      }
      // Migrate removed interface styles to the default Liquid Glass style.
      SurfaceInterfaceStyle.AmoledMatte,
      SurfaceInterfaceStyle.MaterialExpressive,
      SurfaceInterfaceStyle.SwissStudio,
      SurfaceInterfaceStyle.CozySepiaPaper,
      SurfaceInterfaceStyle.NordicAurora,
      SurfaceInterfaceStyle.BlueprintHud,
      SurfaceInterfaceStyle.SoftClay3D,
      -> surfaceInterfaceStyle.set(SurfaceInterfaceStyle.LiquidGlass)
      else -> Unit
    }
    app.video.player.ui.theme.ActiveRetroColorPalette.value = retroColorPalette.get()
  }

  fun parseButtons(
    csv: String,
    usedButtons: MutableSet<PlayerButton>,
  ): List<PlayerButton> =
    csv
      .splitToSequence(',')
      .map { it.trim().uppercase() }
      .mapNotNull { name ->
        try {
          PlayerButton.valueOf(name)
        } catch (_: IllegalArgumentException) {
          null
        }
      }.filter { it != PlayerButton.NONE }
      .filter { usedButtons.add(it) }
      .toList()
}

enum class BottomNavigationBarStyle(
  @StringRes val titleRes: Int,
  @StringRes val summaryRes: Int,
) {
  SlimHairlineMultiGlow(
    R.string.pref_nav_bar_style_slim_multi_glow_title,
    R.string.pref_nav_bar_style_slim_multi_glow_summary,
  ),
  HairlineLabeledAurora(
    R.string.pref_nav_bar_style_hairline_labeled_title,
    R.string.pref_nav_bar_style_hairline_labeled_summary,
  ),
  ChromaticHairlineDots(
    R.string.pref_nav_bar_style_chromatic_dots_title,
    R.string.pref_nav_bar_style_chromatic_dots_summary,
  ),
  PrismExpandPill(
    R.string.pref_nav_bar_style_prism_expand_title,
    R.string.pref_nav_bar_style_prism_expand_summary,
  ),
  HorizonColorBeamDock(
    R.string.pref_nav_bar_style_beam_dock_title,
    R.string.pref_nav_bar_style_beam_dock_summary,
  ),
  FloatingGlowOrb(
    R.string.pref_nav_bar_style_glow_orb_title,
    R.string.pref_nav_bar_style_glow_orb_summary,
  );

  val isFullDockedBar: Boolean
    get() = this == HorizonColorBeamDock
}

enum class SurfaceBorderStyle(
  @StringRes val titleRes: Int,
  @StringRes val summaryRes: Int,
  val alphaScale: Float,
) {
  Crisp(
    R.string.pref_border_style_crisp_title,
    R.string.pref_border_style_crisp_summary,
    alphaScale = 1f,
  ),
  SoftFaded(
    R.string.pref_border_style_soft_title,
    R.string.pref_border_style_soft_summary,
    alphaScale = 0.25f,
  ),
  Borderless(
    R.string.pref_border_style_borderless_title,
    R.string.pref_border_style_borderless_summary,
    alphaScale = 0f,
  ),
}

enum class DailyWallpaperSource(@StringRes val titleRes: Int) {
  Off(R.string.pref_daily_wallpaper_off),
  BingDaily(R.string.pref_daily_wallpaper_bing),
  PicsumRandom(R.string.pref_daily_wallpaper_picsum),
}

enum class DailyWallpaperCategory(@StringRes val titleRes: Int, val query: String) {
  All(R.string.pref_daily_wallpaper_cat_all, ""),
  Amoled(R.string.pref_daily_wallpaper_cat_amoled, "dark+minimal"),
  Nature(R.string.pref_daily_wallpaper_cat_nature, "nature"),
  Minimal(R.string.pref_daily_wallpaper_cat_minimal, "minimal"),
  Space(R.string.pref_daily_wallpaper_cat_space, "space"),
  Anime(R.string.pref_daily_wallpaper_cat_anime, "anime+scenery"),
}

enum class RetroScanlineIntensity(val label: String, val summary: String) {
  Light("Light", "Subtle CRT sheen that keeps posters sharp"),
  Classic("Classic", "Strong vintage horizontal scanlines"),
}

enum class SurfaceInterfaceStyle(@StringRes val titleRes: Int, @StringRes val summaryRes: Int) {
  LiquidGlass(R.string.pref_surface_style_liquid_title, R.string.pref_surface_style_liquid_summary),
  AmoledMatte(R.string.pref_surface_style_matte_title, R.string.pref_surface_style_matte_summary),
  MaterialExpressive(R.string.pref_surface_style_m3_title, R.string.pref_surface_style_m3_summary),
  FrostedSatin(R.string.pref_surface_style_satin_title, R.string.pref_surface_style_satin_summary),
  MinimalOutline(R.string.pref_surface_style_mono_title, R.string.pref_surface_style_mono_summary),
  Retro(R.string.pref_surface_style_retro_title, R.string.pref_surface_style_retro_summary),
  NeoBrutalPop(R.string.pref_surface_style_neobrutal_title, R.string.pref_surface_style_neobrutal_summary),
  VoidDotRed(R.string.pref_surface_style_void_dot_red_title, R.string.pref_surface_style_void_dot_red_summary),
  SwissStudio(R.string.pref_surface_style_swiss_title, R.string.pref_surface_style_swiss_summary),
  CozySepiaPaper(R.string.pref_surface_style_sepia_title, R.string.pref_surface_style_sepia_summary),
  NordicAurora(R.string.pref_surface_style_aurora_title, R.string.pref_surface_style_aurora_summary),
  BlueprintHud(R.string.pref_surface_style_blueprint_title, R.string.pref_surface_style_blueprint_summary),
  SoftClay3D(R.string.pref_surface_style_clay_title, R.string.pref_surface_style_clay_summary),
  // Kept strictly for backwards-compatible deserialization; migrated to Retro + RetroColorPalette on startup.
  RetroArcade(R.string.pref_surface_style_retro_arcade_title, R.string.pref_surface_style_retro_arcade_summary),
  RetroGameBoy(R.string.pref_surface_style_retro_gameboy_title, R.string.pref_surface_style_retro_gameboy_summary),
  RetroSnes(R.string.pref_surface_style_retro_snes_title, R.string.pref_surface_style_retro_snes_summary);

  /** Optical lens refraction + specular rim (strictly Liquid Glass only). */
  val usesLiquidGlass: Boolean
    get() = this == LiquidGlass

  /** Any blur-backed style (optical Liquid Glass OR calm uniform Haze Frosted Satin). */
  val usesBlurBackdrop: Boolean
    get() = this == LiquidGlass || this == FrostedSatin

  /** Classic retro game console style (sharp corners, pixel borders, hard drop shadows, 9 palettes). */
  val isRetro: Boolean
    get() = this == Retro || this == RetroArcade || this == RetroGameBoy || this == RetroSnes

  /** Signature curated full-app design style (custom full color scheme, shapes & typography). */
  val isSignature: Boolean
    get() = this == NeoBrutalPop || this == VoidDotRed || this == SwissStudio || this == CozySepiaPaper ||
      this == NordicAurora || this == BlueprintHud || this == SoftClay3D

  companion object {
    /** Clean user-facing list shown in Settings (legacy Retro enum entries hidden). */
    val selectableEntries: List<SurfaceInterfaceStyle> = listOf(
      LiquidGlass,
      AmoledMatte,
      MaterialExpressive,
      FrostedSatin,
      MinimalOutline,
      Retro,
      NeoBrutalPop,
      VoidDotRed,
      SwissStudio,
      CozySepiaPaper,
      NordicAurora,
      BlueprintHud,
      SoftClay3D,
    )
  }
}

enum class SeekbarPlacement {
  AboveButtons,
  BelowButtons,
}

enum class PlaybackControlsPlacement(@StringRes val titleRes: Int) {
  Center(R.string.pref_layout_playback_center),
  AboveSeekbar(R.string.pref_layout_playback_above_seekbar),
  BelowSeekbar(R.string.pref_layout_playback_below_seekbar),
}

enum class VideoPlayerButtonStyle(@StringRes val titleRes: Int, @StringRes val summaryRes: Int) {
  Default(R.string.pref_video_button_style_default, R.string.pref_video_button_style_default_summary),
  FullIslandDock(R.string.pref_video_button_style_island_dock, R.string.pref_video_button_style_island_dock_summary),
  GhostPill(R.string.pref_video_button_style_ghost_pill, R.string.pref_video_button_style_ghost_pill_summary),
  SoftSquircle(R.string.pref_video_button_style_soft_squircle, R.string.pref_video_button_style_soft_squircle_summary),
}

@Composable
fun MultiChoiceSegmentedButton(
  choices: ImmutableList<String>,
  selectedIndices: ImmutableList<Int>,
  onClick: (Int, Offset) -> Unit,
  modifier: Modifier = Modifier,
) {
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retro = interfaceStyle.retroPaletteOrNull()
  val sig = interfaceStyle.signaturePaletteOrNull()
  val isDark = rememberSurfaceIsDark()
  val wallpaperActive = LocalAppWallpaperActive.current
  val trackShape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape(sig.controlCornerRadius)
    else -> CircleShape
  }
  val segmentShape = when {
    retro != null -> RoundedCornerShape(0.dp)
    sig != null -> RoundedCornerShape((sig.controlCornerRadius - 2.dp).coerceAtLeast(2.dp))
    else -> CircleShape
  }
  val trackColor = when {
    retro != null -> retro.surfaceAlt
    sig != null -> sig.surface
    wallpaperActive -> Color.Black.copy(alpha = 0.34f)
    isDark -> Color.White.copy(alpha = 0.08f)
    else -> Color.Black.copy(alpha = 0.06f)
  }
  val trackBorder = when {
    retro != null -> BorderStroke(1.5.dp, retro.border)
    sig != null -> BorderStroke(sig.borderWidth.coerceAtLeast(1.dp), sig.border)
    isDark -> BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
    else -> BorderStroke(1.dp, Color.Black.copy(alpha = 0.08f))
  }
  val initialFocusRequester =
    rememberTvInitialFocusRequester(
      enabled = choices.isNotEmpty(),
      requestKey = selectedIndices,
    )
  Surface(
    shape = trackShape,
    color = trackColor,
    border = trackBorder,
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 4.dp),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .tvFocusGroup()
          .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      choices.forEachIndexed { index, choice ->
        val isChecked = selectedIndices.contains(index)
        var buttonCenter by remember(choice) { mutableStateOf(Offset.Zero) }
        val segColor =
          androidx.compose.animation.animateColorAsState(
            targetValue =
              when {
                !isChecked -> Color.Transparent
                retro != null -> retro.primary
                sig != null -> sig.primary
                else -> MaterialTheme.colorScheme.primary
              },
            label = "segBtnBg_$index",
          ).value
        val segTextColor =
          androidx.compose.animation.animateColorAsState(
            targetValue =
              when {
                isChecked && retro != null -> retro.onPrimary
                isChecked && sig != null -> sig.onPrimary
                isChecked -> MaterialTheme.colorScheme.onPrimary
                retro != null -> retro.ink.copy(alpha = 0.78f)
                sig != null -> sig.muted
                wallpaperActive -> Color.White.copy(alpha = 0.80f)
                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
              },
            label = "segBtnFg_$index",
          ).value
        val segBorder =
          if (isChecked && retro != null) BorderStroke(1.5.dp, retro.border)
          else if (isChecked && sig != null) BorderStroke(1.dp, sig.border)
          else null
        Surface(
          onClick = { onClick(index, buttonCenter) },
          shape = segmentShape,
          color = segColor,
          border = segBorder,
          modifier =
            Modifier
              .weight(1f)
              .then(
                if (index == selectedIndices.firstOrNull()) {
                  Modifier.tvInitialFocus(initialFocusRequester)
                } else {
                  Modifier
                },
              )
              .tvFocusHighlight(segmentShape, focusedScale = 1.03f)
              .height(40.dp)
              .onGloballyPositioned { buttonCenter = it.boundsInWindow().center }
              .semantics { role = Role.RadioButton },
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
              text = choice,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium,
              color = segTextColor,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

