/* SPDX-License-Identifier: AGPL-3.0-or-later */
package app.video.player.ui.player.controls

import androidx.compose.material3.TooltipAnchorPosition
import app.video.player.ui.components.AppTooltipIconButton

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import app.video.player.presentation.components.PlayerSheetCloseButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.rememberNavBackStack
import app.video.player.R
import app.video.player.preferences.preference.PreferenceStore
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.ui.components.InlineSearchBar
import app.video.player.ui.icons.AppIcon
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.player.controls.components.panels.DraggablePanel
import app.video.player.ui.preferences.AudioPreferencesScreen
import app.video.player.ui.preferences.ControlLayoutEditorScreen
import app.video.player.ui.preferences.ControlRegion
import app.video.player.ui.preferences.DecoderPreferencesScreen
import app.video.player.ui.preferences.GesturePreferencesScreen
import app.video.player.ui.preferences.LiquidGlassPreferencesScreen
import app.video.player.ui.preferences.LocalPlayerSettingsPanel
import app.video.player.ui.preferences.LocalPlayerSettingsConfigOptions
import app.video.player.ui.preferences.PersistentStatusBarPreferencesScreen
import app.video.player.ui.preferences.PlayerControlsPreferencesScreen
import app.video.player.ui.preferences.PlayerPreferencesScreen
import app.video.player.ui.preferences.SearchablePreference
import app.video.player.ui.preferences.SearchablePreferences
import app.video.player.ui.preferences.SettingsSearchNavigation
import app.video.player.ui.preferences.SubtitlesPreferencesScreen
import app.video.player.ui.preferences.searchTargetKey
import app.video.player.ui.preferences.searchCategoryTitleRes
import app.video.player.ui.preferences.isLivePlayerSetting
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.theme.ConnectedLayout
import app.video.player.ui.theme.rememberConnectedShape
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.ScreenNavDisplay
import app.video.player.ui.utils.navigateTo
import app.video.player.ui.utils.popSafely
import app.video.player.ui.utils.currentMpvConfigOverrideOptions
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
private object PlayerSettingsHome : Screen {
  @Composable
  override fun Content() = Unit
}

private data class SettingsCategory(
  @StringRes val title: Int,
  val icon: AppIcon,
  val screen: Screen,
)

private fun playerSettingsCategories() = listOf(
  SettingsCategory(R.string.pref_player, Icons.RoundedFilled.Settings, PlayerPreferencesScreen),
  SettingsCategory(R.string.pref_audio, Icons.RoundedFilled.Audiotrack, AudioPreferencesScreen),
  SettingsCategory(R.string.pref_subtitles, Icons.RoundedFilled.Subtitles, SubtitlesPreferencesScreen),
  SettingsCategory(R.string.pref_decoder, Icons.RoundedFilled.DeveloperBoard, DecoderPreferencesScreen),
  SettingsCategory(R.string.pref_appearance_liquid_glass_title, Icons.RoundedFilled.Tune, LiquidGlassPreferencesScreen),
  SettingsCategory(R.string.pref_gesture, Icons.RoundedFilled.Gesture, GesturePreferencesScreen),
  SettingsCategory(R.string.pref_layout_title, Icons.RoundedFilled.GridView, PlayerControlsPreferencesScreen),
)

private fun playerSettingsScreens(categories: List<SettingsCategory>): Set<Screen> = buildSet {
  categories.forEach { add(it.screen) }
  add(PersistentStatusBarPreferencesScreen)
  ControlRegion.entries.forEach { add(ControlLayoutEditorScreen(it)) }
}

/** Restore-only keys for older saved drawer navigation; removed by the supported-screen filter. */
@Serializable
private enum class PlayerLiveSettings : Screen {
  Picture, SubtitleStyle;

  @Composable
  override fun Content() = Unit
}

@Composable
internal fun PlayerSettingsPanel(
  active: Boolean,
  onDismissRequest: () -> Unit,
) {
  @Suppress("UNCHECKED_CAST")
  val backStack = rememberNavBackStack(PlayerSettingsHome) as NavBackStack<Screen>
  val savedContent = rememberSaveableStateHolder()
  val glassActive = liquidGlassActive()
  val categories = remember(glassActive) {
    playerSettingsCategories().filter { it.screen != LiquidGlassPreferencesScreen || glassActive }
  }
  LaunchedEffect(categories) {
    val supportedScreens = playerSettingsScreens(categories)
    Snapshot.withMutableSnapshot {
      backStack.removeAll {
        it is PlayerLiveSettings ||
          (it != PlayerSettingsHome && it !in supportedScreens)
      }
      if (backStack.isEmpty()) backStack.add(PlayerSettingsHome)
    }
  }
  val resources = LocalResources.current
  val keyboard = LocalSoftwareKeyboardController.current
  var searchMode by rememberSaveable { mutableStateOf(false) }
  var query by rememberSaveable { mutableStateOf("") }
  val close: () -> Unit = {
    keyboard?.hide()
    onDismissRequest()
  }
  val back: () -> Unit = {
    if (searchMode || query.isNotBlank()) {
      searchMode = false
      query = ""
      keyboard?.hide()
    } else if (backStack.size > 1) {
      backStack.popSafely()
    } else {
      close()
    }
  }
  BackHandler(enabled = active, onBack = back)
  LaunchedEffect(active) {
    if (!active) keyboard?.hide()
  }

  Box(Modifier.fillMaxSize().imePadding()) {
    Box(Modifier.fillMaxSize().clickable(
      interactionSource = remember { MutableInteractionSource() },
      indication = null,
      onClick = close,
    ))
    savedContent.SaveableStateProvider("player-settings-panel") {
      val panelStyle = rememberSurfaceInterfaceStyle()
      val panelRetroPalette = panelStyle.retroPaletteOrNull()
      val panelSigPalette = panelStyle.signaturePaletteOrNull()
      val panelBorderScale = rememberSurfaceBorderScale()
      DraggablePanel(
        modifier = Modifier.semantics { paneTitle = resources.getString(R.string.player_settings_title) },
        scrollContent = false,
        portraitHeightFraction = 0.94f,
        maxPanelWidth = 520.dp,
        shape = when {
          panelRetroPalette != null -> RoundedCornerShape(0.dp)
          panelSigPalette != null -> RoundedCornerShape(panelSigPalette.cardCornerRadius)
          else -> MaterialTheme.shapes.extraLargeIncreased
        },
        containerColor =
          panelRetroPalette?.surface
            ?: panelSigPalette?.surface
            ?: MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        tonalElevation = if (panelRetroPalette != null || panelSigPalette != null) 0.dp else 2.dp,
        shadowElevation = if (panelRetroPalette != null || panelSigPalette != null) 0.dp else 10.dp,
        border =
          when {
            panelRetroPalette != null -> BorderStroke(2.5.dp, panelRetroPalette.border)
            panelSigPalette?.useDashedBorders == true -> null
            panelSigPalette != null -> panelSigPalette.toBorderStroke(panelBorderScale)
            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
          },
        header = {
          val current = backStack.lastOrNull()
          val title = when {
            searchMode || current == PlayerSettingsHome -> resources.getString(R.string.player_settings_title)
            current == PersistentStatusBarPreferencesScreen -> resources.getString(R.string.pref_persistent_status_title)
            current is ControlLayoutEditorScreen -> resources.getString(current.region.titleRes)
            else -> categories.firstOrNull { it.screen == current }?.let { resources.getString(it.title) }
              ?: resources.getString(R.string.player_settings_title)
          }
          SettingsPanelHeader(
            title = title,
            canGoBack = searchMode || query.isNotBlank() || backStack.size > 1,
            showSearchButton = current != PlayerSettingsHome && !searchMode,
            onBack = back,
            onSearch = { searchMode = true },
            onClose = close,
          )
        },
      ) {
        val colors = MaterialTheme.colorScheme
        MaterialTheme(colorScheme = colors.copy(background = Color.Transparent)) {
          CompositionLocalProvider(
            LocalBackStack provides backStack,
            LocalPlayerSettingsPanel provides true,
            LocalPlayerSettingsConfigOptions provides currentMpvConfigOverrideOptions(),
          ) {
            Box(
              Modifier.fillMaxSize()
                .padding(horizontal = 4.dp)
                .padding(bottom = 12.dp)
                .clipToBounds(),
            ) {
              // Keep the current page mounted beneath search, preserving its scroll position
              // and any expanded sections when search is dismissed without choosing a result.
              // Hiding it instead of covering it keeps search on the panel's own single background.
              Box(
                if (searchMode) {
                  Modifier.fillMaxSize().graphicsLayer { alpha = 0f }.clearAndSetSemantics {}
                } else {
                  Modifier.fillMaxSize()
                },
              ) {
                ScreenNavDisplay(backStack = backStack, onBack = back) { screen ->
                  when (screen) {
                    PlayerSettingsHome -> SettingsPanelHome(categories, query, { query = it }, backStack) {
                      query = ""
                      keyboard?.hide()
                    }
                    else -> screen.Content()
                  }
                }
              }
              if (searchMode) {
                Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
                  SettingsPanelHome(categories, query, { query = it }, backStack, requestSearchFocus = true) {
                    searchMode = false
                    query = ""
                    keyboard?.hide()
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SettingsPanelHeader(
  title: String,
  canGoBack: Boolean,
  showSearchButton: Boolean,
  onBack: () -> Unit,
  onSearch: () -> Unit,
  onClose: () -> Unit,
) {
  Row(
    Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (canGoBack) {
      AppTooltipIconButton(
        tooltipTitle = stringResource(R.string.back),
        tooltipDescription = "Return to previous settings page",
        onClick = onBack,
        anchorPosition = TooltipAnchorPosition.Below,
      ) { Icon(Icons.RoundedFilled.ArrowBack, stringResource(R.string.back)) }
    } else {
      Icon(Icons.RoundedFilled.Settings, null, Modifier.padding(12.dp).size(24.dp))
    }
    Text(
      title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
      maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    if (showSearchButton) {
      AppTooltipIconButton(
        tooltipTitle = stringResource(R.string.settings_search_title),
        tooltipDescription = "Search player settings",
        onClick = onSearch,
        anchorPosition = TooltipAnchorPosition.Below,
      ) { Icon(Icons.RoundedFilled.Search, stringResource(R.string.settings_search_title)) }
    }
    PlayerSheetCloseButton(
      onClick = onClose,
      contentDescription = stringResource(R.string.player_settings_close),
    )
  }
}

@Composable
private fun SettingsPanelHome(
  categories: List<SettingsCategory>,
  query: String,
  onQueryChange: (String) -> Unit,
  backStack: NavBackStack<Screen>,
  requestSearchFocus: Boolean = false,
  onNavigate: () -> Unit,
) {
  val resources = LocalResources.current
  val searchFocus = remember { FocusRequester() }
  LaunchedEffect(requestSearchFocus) {
    if (requestSearchFocus) searchFocus.requestFocus()
  }
  val store = koinInject<PreferenceStore>()
  val favoritesPreference = remember(store) { store.getStringSet("player_settings_favorites", emptySet()) }
  val favorites by favoritesPreference.collectAsState()
  val screens = remember(categories) { playerSettingsScreens(categories) }
  val categoryEntries = remember(categories) {
    categories.map {
      SearchablePreference(
        titleRes = it.title,
        category = "Player",
        screen = it.screen,
      )
    } + SearchablePreference(
      titleRes = R.string.pref_persistent_status_title,
      category = "Player",
      screen = PersistentStatusBarPreferencesScreen,
      keywords = listOf("hud", "status", "clock", "battery"),
    )
  }
  val entries = remember(screens) {
    (SearchablePreferences.forScreens(screens).filter {
      isLivePlayerSetting(it.screen, it.targetRes ?: it.titleRes)
    } + categoryEntries).distinctBy { it.favoriteKey() }
  }
  val results = remember(query, resources, screens, categoryEntries) {
    val matches = SearchablePreferences.search(query, includeSecureFolder = false, screens = screens) {
      resources.getString(it)
    }.map { it.preference }.filter {
      it.screen in screens && isLivePlayerSetting(it.screen, it.targetRes ?: it.titleRes)
    }
    val terms = query.trim().split(Regex("\\s+"))
    val matchingCategories = categoryEntries.filter { entry ->
      val text = entry.titleRes?.let { resources.getString(it) }.orEmpty() + " " + entry.keywords.joinToString(" ")
      query.isNotBlank() && terms.all { text.contains(it, ignoreCase = true) }
    }
    (matches + matchingCategories).distinctBy { it.favoriteKey() }
  }
  fun showScreen(screen: Screen) {
    // Search can revisit a page already in this drawer's history. Reuse that entry instead of
    // accumulating duplicate navigation keys or losing the page's existing state.
    Snapshot.withMutableSnapshot {
      val existing = backStack.indexOf(screen)
      if (existing >= 0) {
        while (backStack.lastIndex > existing) backStack.removeAt(backStack.lastIndex)
      } else {
        backStack.navigateTo(screen)
      }
    }
  }
  fun navigateToSetting(entry: SearchablePreference) {
    SettingsSearchNavigation.open(entry)
    showScreen(entry.screen)
    onNavigate()
  }
  val homeStyle = rememberSurfaceInterfaceStyle()
  val homeRetroPalette = homeStyle.retroPaletteOrNull()
  val homeSigPalette = homeStyle.signaturePaletteOrNull()
  val homeBorderScale = rememberSurfaceBorderScale()
  val searchShape = when {
    homeRetroPalette != null -> RoundedCornerShape(0.dp)
    homeSigPalette != null -> RoundedCornerShape(homeSigPalette.controlCornerRadius)
    else -> androidx.compose.material3.SearchBarDefaults.inputFieldShape
  }
  val searchDashedSig = homeSigPalette?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || homeBorderScale > 0f) }
  Column(Modifier.fillMaxSize()) {
    InlineSearchBar(
      query = query,
      onQueryChange = onQueryChange,
      onSearch = onQueryChange,
      inputFieldModifier = Modifier.focusRequester(searchFocus),
      placeholder = { Text(stringResource(R.string.player_settings_search)) },
      leadingIcon = { Icon(Icons.RoundedFilled.Search, null) },
      trailingIcon = {
        if (query.isNotEmpty()) {
          AppTooltipIconButton(
            tooltipTitle = stringResource(R.string.player_settings_clear_search),
            tooltipDescription = "Clear search text",
            onClick = { onQueryChange("") },
          ) {
            Icon(Icons.RoundedFilled.Close, stringResource(R.string.player_settings_clear_search))
          }
        }
      },
      shape = searchShape,
      tonalElevation = if (homeRetroPalette != null || homeSigPalette != null) 0.dp else androidx.compose.material3.SearchBarDefaults.TonalElevation,
      shadowElevation = if (homeRetroPalette != null || homeSigPalette != null) 0.dp else androidx.compose.material3.SearchBarDefaults.ShadowElevation,
      windowInsets = WindowInsets(0),
      modifier =
        Modifier
          .padding(horizontal = 12.dp, vertical = 4.dp)
          .then(
            when {
              homeRetroPalette != null -> Modifier.border(2.dp, homeRetroPalette.border, searchShape)
              searchDashedSig != null ->
                Modifier.voidDashedBorder(
                  enabled = true,
                  color = searchDashedSig.border.copy(alpha = (searchDashedSig.border.alpha * if (searchDashedSig.borderRespectsScale) homeBorderScale else 1f).coerceIn(0f, 1f)),
                  cornerRadius = searchDashedSig.controlCornerRadius,
                  strokeWidth = searchDashedSig.borderWidth,
                )
              homeSigPalette != null ->
                homeSigPalette.toBorderStroke(homeBorderScale)?.let { Modifier.border(it, searchShape) } ?: Modifier
              else -> Modifier
            },
          ),
    )
    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(12.dp),
      verticalArrangement = Arrangement.spacedBy(if (homeRetroPalette != null || homeSigPalette != null) 8.dp else 4.dp),
    ) {
      if (query.isNotBlank()) {
        if (results.isEmpty()) item {
          Text(stringResource(R.string.settings_search_no_results), Modifier.padding(12.dp))
        }
        itemsIndexed(results, key = { _, item -> item.favoriteKey() }) { index, entry ->
          SettingsResultRow(entry, index, results.size, entry.favoriteKey() in favorites,
            onOpen = { navigateToSetting(entry) },
            onFavorite = {
              val key = entry.favoriteKey()
              favoritesPreference.set(if (key in favorites) favorites - key else favorites + key)
            },
          )
        }
      } else {
        val pinned = entries.filter { it.favoriteKey() in favorites }
        if (pinned.isNotEmpty()) {
          item {
            Text(stringResource(R.string.player_settings_favorites), Modifier.padding(8.dp),
              style = MaterialTheme.typography.labelLarge)
          }
          itemsIndexed(pinned, key = { _, item -> item.favoriteKey() }) { index, entry ->
            SettingsResultRow(entry, index, pinned.size, true, { navigateToSetting(entry) }, {
              favoritesPreference.set(favorites - entry.favoriteKey())
            })
          }
        }
        item {
          Text(stringResource(R.string.player_settings_categories), Modifier.padding(8.dp),
            style = MaterialTheme.typography.labelLarge)
        }
        itemsIndexed(categories) { index, category ->
          val rowStyle = rememberSurfaceInterfaceStyle()
          val rowRetroPalette = rowStyle.retroPaletteOrNull()
          val rowSigPalette = rowStyle.signaturePaletteOrNull()
          val rowBorderScale = rememberSurfaceBorderScale()
          val rowShape = when {
            rowRetroPalette != null -> RoundedCornerShape(0.dp)
            rowSigPalette != null -> RoundedCornerShape(rowSigPalette.controlCornerRadius)
            else -> rememberConnectedShape(index, categories.size, ConnectedLayout.Vertical)
          }
          val rowDashedSig = rowSigPalette?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || rowBorderScale > 0f) }
          Surface(
            onClick = {
              showScreen(category.screen)
              onNavigate()
            },
            shape = rowShape,
            color = rowRetroPalette?.surfaceAlt ?: rowSigPalette?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = rowRetroPalette?.ink ?: rowSigPalette?.ink ?: MaterialTheme.colorScheme.onSurface,
            border = when {
              rowRetroPalette != null -> BorderStroke(2.dp, rowRetroPalette.border)
              rowSigPalette?.useDashedBorders == true -> null
              rowSigPalette != null -> rowSigPalette.toBorderStroke(rowBorderScale)
              else -> null
            },
            shadowElevation = 0.dp,
            modifier =
              Modifier
                .softClayHighlight(rowStyle, cornerRadius = rowSigPalette?.controlCornerRadius ?: 12.dp)
                .then(
                  if (rowDashedSig != null) {
                    Modifier.voidDashedBorder(
                      enabled = true,
                      color = rowDashedSig.border.copy(alpha = (rowDashedSig.border.alpha * if (rowDashedSig.borderRespectsScale) rowBorderScale else 1f).coerceIn(0f, 1f)),
                      cornerRadius = rowDashedSig.controlCornerRadius,
                      strokeWidth = rowDashedSig.borderWidth,
                    )
                  } else {
                    Modifier
                  },
                ),
          ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 16.dp),
              verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
              Icon(category.icon, null, Modifier.size(24.dp))
              Text(stringResource(category.title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
              Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(20.dp))
            }
          }
        }
        if (pinned.isEmpty()) item {
          Text(stringResource(R.string.player_settings_pin_hint), Modifier.padding(8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }
}

private fun SearchablePreference.favoriteKey(): String {
  val presetTarget = (targetRes ?: titleRes) in setOf(
    R.string.ui_landscape_seekbar_position,
    R.string.ui_portrait_seekbar_position,
  )
  // Keep existing pins when these settings move from the parent page into the region editors.
  val owner = if (screen is ControlLayoutEditorScreen && presetTarget) PlayerControlsPreferencesScreen else screen
  return "${owner.javaClass.name}:$searchTargetKey"
}

@Composable
private fun SettingsResultRow(
  entry: SearchablePreference,
  index: Int,
  count: Int,
  favorite: Boolean,
  onOpen: () -> Unit,
  onFavorite: () -> Unit,
) {
  val resources = LocalResources.current
  val pinLabel = stringResource(if (favorite) R.string.player_settings_unpin else R.string.player_settings_pin)
  val rowStyle = rememberSurfaceInterfaceStyle()
  val rowRetroPalette = rowStyle.retroPaletteOrNull()
  val rowSigPalette = rowStyle.signaturePaletteOrNull()
  val rowBorderScale = rememberSurfaceBorderScale()
  val rowShape = when {
    rowRetroPalette != null -> RoundedCornerShape(0.dp)
    rowSigPalette != null -> RoundedCornerShape(rowSigPalette.controlCornerRadius)
    else -> rememberConnectedShape(index, count, ConnectedLayout.Vertical)
  }
  val rowDashedSig = rowSigPalette?.takeIf { it.useDashedBorders && (!it.borderRespectsScale || rowBorderScale > 0f) }
  Surface(
    onClick = onOpen,
    shape = rowShape,
    color = rowRetroPalette?.surfaceAlt ?: rowSigPalette?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = rowRetroPalette?.ink ?: rowSigPalette?.ink ?: MaterialTheme.colorScheme.onSurface,
    border = when {
      rowRetroPalette != null -> BorderStroke(2.dp, rowRetroPalette.border)
      rowSigPalette?.useDashedBorders == true -> null
      rowSigPalette != null -> rowSigPalette.toBorderStroke(rowBorderScale)
      else -> null
    },
    shadowElevation = 0.dp,
    modifier =
      Modifier
        .softClayHighlight(rowStyle, cornerRadius = rowSigPalette?.controlCornerRadius ?: 12.dp)
        .then(
          if (rowDashedSig != null) {
            Modifier.voidDashedBorder(
              enabled = true,
              color = rowDashedSig.border.copy(alpha = (rowDashedSig.border.alpha * if (rowDashedSig.borderRespectsScale) rowBorderScale else 1f).coerceIn(0f, 1f)),
              cornerRadius = rowDashedSig.controlCornerRadius,
              strokeWidth = rowDashedSig.borderWidth,
            )
          } else {
            Modifier
          },
        ),
  ) {
    Row(
      Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          entry.titleRes?.let { resources.getString(it) } ?: entry.title.orEmpty(),
          style = MaterialTheme.typography.bodyLarge,
        )
        Text(stringResource(searchCategoryTitleRes(entry.category)),
          style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      AppTooltipIconButton(
        tooltipTitle = pinLabel,
        tooltipDescription = if (favorite) "Unpin from favorites" else "Pin to quick settings home",
        onClick = onFavorite,
        modifier = Modifier.semantics { stateDescription = pinLabel },
      ) {
        Icon(if (favorite) Icons.RoundedFilled.Favorite else Icons.RoundedFilled.FavoriteBorder, pinLabel,
          tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
      }
    }
  }
}
