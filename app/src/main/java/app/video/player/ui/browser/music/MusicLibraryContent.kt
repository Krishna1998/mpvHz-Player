/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.browser.music

import app.video.player.ui.components.AppActionTooltipBox
import app.video.player.ui.components.AppToast as Toast
import app.video.player.ui.components.AppTooltipIconButton
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance

import android.net.Uri
import android.text.format.DateUtils
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import app.video.player.ui.theme.AppMotion
import app.video.player.preferences.SurfaceInterfaceStyle
import app.video.player.ui.liquidglass.rememberSurfaceBorderScale
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.toBorderStroke
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import app.video.player.ui.browser.cards.mediaCardClickable
import app.video.player.ui.browser.components.mediaItemMotion
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import app.video.player.ui.utils.NavigationPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import app.video.player.presentation.components.AppTextField as OutlinedTextField
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import app.video.player.presentation.components.AppDialogTextButton as TextButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.sqrt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.video.player.R
import app.video.player.domain.thumbnail.getArtwork
import app.video.player.database.entities.PlaylistEntity
import app.video.player.database.repository.PlaylistRepository
import app.video.player.domain.media.model.Video
import app.video.player.presentation.components.RemoteImage
import app.video.player.presentation.components.pullrefresh.PullRefreshBox
import app.video.player.preferences.BrowserPreferences
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.VideoSwipeAction
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.preferences.PreferencesScreen
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.browser.MainScreen
import app.video.player.presentation.components.captureLiquidGlassBackdrop
import app.video.player.ui.browser.components.BrowserBottomBar
import app.video.player.ui.browser.components.rememberBrowserBottomBarBackdrop
import app.video.player.ui.browser.components.BrowserTopBar
import app.video.player.ui.browser.components.LocalBrowserTopBarContentPadding
import app.video.player.ui.browser.components.ProvideBrowserTopBarBackdrop
import app.video.player.ui.browser.components.withoutTop
import app.video.player.ui.browser.components.QueueInsertion
import app.video.player.ui.browser.components.addVideosToPlaybackQueue
import app.video.player.ui.browser.components.rememberSwipePlaybackInfo
import app.video.player.ui.browser.components.rememberVideoSwipeActions
import app.video.player.ui.browser.dialogs.AddToPlaylistDialog
import app.video.player.ui.browser.dialogs.toPlaylistCandidates
import app.video.player.ui.browser.fab.FabPlacement
import app.video.player.ui.browser.fab.FabScrollHelper
import app.video.player.ui.browser.dialogs.DeleteConfirmationDialog
import app.video.player.ui.browser.dialogs.FolderSortDialog
import app.video.player.ui.browser.dialogs.MusicSortDialog
import app.video.player.ui.player.controls.components.MiniAudioVisualizer
import app.video.player.ui.player.controls.components.MusicPlayingArtworkIndicator
import app.video.player.ui.player.controls.components.MusicPlayingStatusRow
import app.video.player.preferences.AudioPreferences
import app.video.player.preferences.MusicPlayingIndicatorStyle
import app.video.player.ui.browser.folderlist.FolderListScreen
import app.video.player.ui.browser.NavigationBarState
import app.video.player.ui.browser.playlist.PlaylistDetailScreen
import app.video.player.ui.browser.selection.rememberSelectionManager
import app.video.player.ui.browser.dialogs.rememberSelectionInfoAction
import app.video.player.ui.browser.cards.SelectionIndicator
import app.video.player.ui.browser.cards.animatedSelectionColor
import app.video.player.ui.browser.cards.MediaSelectionNeighbors
import app.video.player.ui.browser.cards.MediaSelectionGridGap
import app.video.player.ui.browser.cards.MediaSelectionListGap
import app.video.player.ui.browser.cards.mediaSelectionNeighbors
import app.video.player.ui.browser.cards.rememberMediaSelectionShape
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.components.InlineSearchBar
import app.video.player.ui.browser.components.ExpressiveScrollBar
import app.video.player.ui.browser.components.fastScrollGlyph
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppShapeScale
import app.video.player.ui.theme.appPressFeedback
import app.video.player.ui.player.controls.components.tvContextMenu
import app.video.player.ui.player.controls.components.tvFocusHighlight
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.navigateTo
import app.video.player.ui.utils.rememberTabNavigation
import app.video.player.ui.tv.focusableWhen
import app.video.player.utils.media.MediaUtils
import app.video.player.utils.permission.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MusicLibraryContent(
  modifier: Modifier = Modifier,
  musicViewModel: MusicLibraryViewModel = viewModel(),
) {
  val context = LocalContext.current
  val backStack = LocalBackStack.current
  val scope = rememberCoroutineScope()
  val navigationHaptics = app.video.player.ui.utils.rememberAppHaptics()

  val selectedTab by musicViewModel.selectedTab.collectAsState()
  val searchQuery by musicViewModel.searchQuery.collectAsState()
  val sortField by musicViewModel.sortField.collectAsState()
  val sortOrder by musicViewModel.sortOrder.collectAsState()
  val viewMode by musicViewModel.viewMode.collectAsState()
  val isLoading by musicViewModel.isLoading.collectAsState()
  LaunchedEffect(musicViewModel) { musicViewModel.ensureLibraryLoaded() }
  LaunchedEffect(Unit) { SongPlayCountTracker.init(context) }

  val songs by musicViewModel.filteredSongs.collectAsState()
  val albums by musicViewModel.filteredAlbums.collectAsState()
  val artists by musicViewModel.filteredArtists.collectAsState()
  val playlists by musicViewModel.playlists.collectAsState()
  val favoriteSongs by musicViewModel.filteredFavoriteSongs.collectAsState()
  val favoriteSongPaths by musicViewModel.favoriteSongPaths.collectAsState()

  val selectedAlbum by musicViewModel.selectedAlbum.collectAsState()
  val selectedArtist by musicViewModel.selectedArtist.collectAsState()
  val recentlyPlayedFilePath by musicViewModel.recentlyPlayedFilePath.collectAsState()
  val isPlaybackActive by musicViewModel.isPlaybackActive.collectAsState()

  val browserPreferences = koinInject<BrowserPreferences>()
  val foldersPreferences = koinInject<app.video.player.preferences.FoldersPreferences>()
  val folderSortType by browserPreferences.folderSortType.collectAsState()
  val folderSortOrder by browserPreferences.folderSortOrder.collectAsState()
  val coverArtSizeDp by browserPreferences.musicCoverArtSize.collectAsState()
  val gridCoverArtSizeDp by browserPreferences.musicGridCoverArtSize.collectAsState()

  val isRefreshing = remember { mutableStateOf(false) }
  var isYouTubeMusicSelected by rememberSaveable { mutableStateOf(false) }
  var isSearchActive by remember { mutableStateOf(false) }
  val searchFocusRequester = remember { FocusRequester() }
  val keyboardController = LocalSoftwareKeyboardController.current
  LaunchedEffect(isSearchActive) {
    if (isSearchActive) {
      searchFocusRequester.requestFocus()
      keyboardController?.show()
    }
  }
  var lastHandledSearchTrigger by rememberSaveable { mutableStateOf(NavigationBarState.musicSearchTriggerRequestId) }

  LaunchedEffect(NavigationBarState.musicSearchTriggerRequestId) {
    val currentId = NavigationBarState.musicSearchTriggerRequestId
    if (currentId > 0L && currentId != lastHandledSearchTrigger) {
      lastHandledSearchTrigger = currentId
      NavigationBarState.clearMusicSearchTrigger()
      isYouTubeMusicSelected = false
      isSearchActive = true
    }
  }
  var isSortMenuExpanded by remember { mutableStateOf(false) }
  var showCreatePlaylistDialog by remember { mutableStateOf(false) }
  var isPlaylistsFabExpanded by remember { mutableStateOf(false) }
  var pendingExportPlaylist by remember { mutableStateOf<PlaylistEntity?>(null) }

  val importPlaylistLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      musicViewModel.importPlaylists(context, uri) { result ->
        result.onSuccess { summary ->
          val unmatchedNote = if (summary.tracksUnmatched > 0) " (${summary.tracksUnmatched} not found)" else ""
          Toast.makeText(
            context,
            "Imported ${summary.playlistsImported} playlist(s), ${summary.tracksMatched} song(s)$unmatchedNote",
            Toast.LENGTH_LONG,
          ).show()
        }.onFailure { error ->
          Toast.makeText(
            context,
            "Import failed: ${error.message ?: "Invalid playlist file"}",
            Toast.LENGTH_LONG,
          ).show()
        }
      }
    }
  }

  val exportAllJsonLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
  ) { uri ->
    if (uri != null) {
      musicViewModel.exportAllPlaylistsJson(context, uri) { result ->
        result.onSuccess { count ->
          Toast.makeText(context, "Exported $count playlist(s) to JSON", Toast.LENGTH_SHORT).show()
        }.onFailure { error ->
          Toast.makeText(context, "Export failed: ${error.message ?: "Unable to write file"}", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  val exportPlaylistM3uLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl"),
  ) { uri ->
    val target = pendingExportPlaylist
    pendingExportPlaylist = null
    if (uri != null && target != null) {
      musicViewModel.exportPlaylistM3u(context, target, uri) { result ->
        result.onSuccess { count ->
          Toast.makeText(context, "Exported \"${target.name}\" ($count songs)", Toast.LENGTH_SHORT).show()
        }.onFailure { error ->
          Toast.makeText(context, "Export failed: ${error.message ?: "Unable to write file"}", Toast.LENGTH_LONG).show()
        }
      }
    }
  }

  var selectedSongForOptions by remember { mutableStateOf<MusicSong?>(null) }
  var selectedSmartPlaylist by remember { mutableStateOf<SmartPlaylistKind?>(null) }
  var selectedSongForTagEdit by remember { mutableStateOf<MusicSong?>(null) }
  var selectedAlbumForOptions by remember { mutableStateOf<MusicAlbum?>(null) }
  var selectedArtistForOptions by remember { mutableStateOf<MusicArtist?>(null) }
  var selectedPlaylistForOptions by remember { mutableStateOf<PlaylistEntity?>(null) }
  var selectedVideosForAddToPlaylist by remember { mutableStateOf<List<Video>?>(null) }
  var showDeletePlaylistDialog by remember { mutableStateOf<PlaylistEntity?>(null) }
  var showDeleteSelectedDialog by remember { mutableStateOf(false) }
  var selectedSongForDelete by remember { mutableStateOf<MusicSong?>(null) }
  var activeInlineSection by rememberSaveable { mutableStateOf<String?>(null) }

  LaunchedEffect(activeInlineSection) {
    when (activeInlineSection) {
      "favorites" -> musicViewModel.setTab(MusicTab.FAVORITES)
      "playlists" -> musicViewModel.setTab(MusicTab.PLAYLISTS)
      "folders" -> musicViewModel.setTab(MusicTab.FOLDERS)
      else -> musicViewModel.setTab(MusicTab.SONGS)
    }
  }

  val songSelectionManager = rememberSelectionManager(
    items = songs,
    getId = { it.id },
    onDeleteItems = { selectedSongs, _ ->
      musicViewModel.deleteSongs(context, selectedSongs)
    },
    onOperationComplete = { musicViewModel.scanLibrary(context) }
  )

  val albumSelectionManager = rememberSelectionManager(
    items = albums,
    getId = { it.id },
    onDeleteItems = { _, _ -> Pair(0, 0) }
  )

  val artistSelectionManager = rememberSelectionManager(
    items = artists,
    getId = { it.id },
    onDeleteItems = { _, _ -> Pair(0, 0) }
  )

  val playlistSelectionManager = rememberSelectionManager(
    items = playlists,
    getId = { it.id.toLong() },
    onDeleteItems = { selectedPlaylists, _ ->
      selectedPlaylists
        .filterNot { it.name.equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true) }
        .forEach { musicViewModel.deletePlaylist(it) }
      Pair(selectedPlaylists.size, 0)
    }
  )

  val favoriteSelectionManager = rememberSelectionManager(
    items = favoriteSongs,
    getId = { it.id },
    onDeleteItems = { selectedSongs, _ ->
      musicViewModel.deleteSongs(context, selectedSongs)
    },
    onOperationComplete = { musicViewModel.scanLibrary(context) }
  )

  val activeSelectionManager = when (selectedTab) {
    MusicTab.SONGS -> songSelectionManager
    MusicTab.ALBUMS -> albumSelectionManager
    MusicTab.ARTISTS -> artistSelectionManager
    MusicTab.PLAYLISTS -> playlistSelectionManager
    MusicTab.FAVORITES -> favoriteSelectionManager
    // Folders tab reuses FolderListScreen, which owns its own selection state.
    MusicTab.FOLDERS -> songSelectionManager
  }
  val showSongSelectionInfo = rememberSelectionInfoAction(
    videos = { songSelectionManager.getSelectedItems().map { it.toVideo() } },
    onSingleOpened = { songSelectionManager.clear() },
  )

  @Suppress("UNCHECKED_CAST")
  fun selectedMusicVideos(): List<Video> {
    val items = activeSelectionManager.getSelectedItems()
    return when (selectedTab) {
      MusicTab.SONGS,
      MusicTab.FAVORITES -> (items as List<MusicSong>).map { song -> song.toVideo() }
      MusicTab.ALBUMS -> {
        val selectedAlbums = items as List<MusicAlbum>
        selectedAlbums
          .flatMap { album -> songs.filter { song -> song.albumKey == album.id }.sortedByAlbumTrack() }
          .map { song -> song.toVideo() }
      }
      MusicTab.ARTISTS -> {
        val selectedArtists = items as List<MusicArtist>
        songs
          .filter { song -> selectedArtists.any { artist -> song.artist.equals(artist.name, true) } }
          .map { song -> song.toVideo() }
      }
      MusicTab.PLAYLISTS,
      MusicTab.FOLDERS,
      -> emptyList()
    }
  }

  val visibleTabs by musicViewModel.visibleTabs.collectAsState()

  val appearancePreferences = koinInject<AppearancePreferences>()
  val showQuickPlayFab by appearancePreferences.showQuickPlayFab.collectAsState()
  val quickPlayFabDirect by appearancePreferences.quickPlayFabDirect.collectAsState()
  val isFabVisible = remember { mutableStateOf(true) }
  val isFabExpanded = remember { mutableStateOf(false) }
  val navigationBarHeight = LocalNavigationBarHeight.current

  val subCatAutoHide = app.video.player.ui.browser.components.rememberSubCategoryAutoHideState()

  val permissionState = PermissionUtils.handleStoragePermission(
    audioOnly = true,
    onPermissionGranted = { musicViewModel.scanLibrary(context) },
  )

  LaunchedEffect(selectedTab) {
    songSelectionManager.clear()
    albumSelectionManager.clear()
    artistSelectionManager.clear()
    playlistSelectionManager.clear()
  }

  val songsListState = rememberLazyListState()
  val songsGridState = rememberLazyGridState()
  val albumsListState = rememberLazyListState()
  val albumsGridState = rememberLazyGridState()
  val artistsListState = rememberLazyListState()
  val artistsGridState = rememberLazyGridState()
  val playlistsListState = rememberLazyListState()
  val playlistsGridState = rememberLazyGridState()
  val favoritesListState = rememberLazyListState()
  val favoritesGridState = rememberLazyGridState()

  val activeTab = selectedTab
  val activeListState = when (activeTab) {
    MusicTab.SONGS -> songsListState
    MusicTab.ALBUMS -> albumsListState
    MusicTab.ARTISTS -> artistsListState
    MusicTab.PLAYLISTS -> playlistsListState
    MusicTab.FAVORITES -> favoritesListState
    MusicTab.FOLDERS -> null
  }
  val activeGridState = when (activeTab) {
    MusicTab.SONGS -> songsGridState
    MusicTab.ALBUMS -> albumsGridState
    MusicTab.ARTISTS -> artistsGridState
    MusicTab.PLAYLISTS -> playlistsGridState
    MusicTab.FAVORITES -> favoritesGridState
    MusicTab.FOLDERS -> null
  }

  if (activeListState != null) {
    FabScrollHelper.trackScrollForFabVisibility(
      listState = activeListState,
      gridState = if (viewMode == MusicViewMode.GRID) activeGridState else null,
      isFabVisible = isFabVisible,
      expanded = isFabExpanded.value,
      onExpandedChange = { isFabExpanded.value = it },
    )
  }

  LaunchedEffect(activeInlineSection) {
    if (isFabExpanded.value) isFabExpanded.value = false
    if (isPlaylistsFabExpanded) isPlaylistsFabExpanded = false
  }

  val reduceSourceMotion = AppMotion.shouldReduceMotion()
  val sourceThumbProgress by androidx.compose.animation.core.animateFloatAsState(
    targetValue = if (isYouTubeMusicSelected) 1f else 0f,
    animationSpec =
      if (reduceSourceMotion) {
        androidx.compose.animation.core.snap()
      } else {
        androidx.compose.animation.core.tween(
          durationMillis = 340,
          easing = androidx.compose.animation.core.FastOutSlowInEasing,
        )
      },
    label = "music_source_thumb",
  )

  androidx.compose.animation.AnimatedContent(
    targetState = isYouTubeMusicSelected,
    transitionSpec = {
      if (reduceSourceMotion) {
        androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
      } else {
        val toYtMusic = targetState
        val enterSlide =
          androidx.compose.animation.slideInHorizontally(
            animationSpec =
              androidx.compose.animation.core.tween(
                durationMillis = 340,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
              ),
          ) { fullWidth -> if (toYtMusic) fullWidth / 3 else -fullWidth / 3 }
        val exitSlide =
          androidx.compose.animation.slideOutHorizontally(
            animationSpec =
              androidx.compose.animation.core.tween(
                durationMillis = 300,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
              ),
          ) { fullWidth -> if (toYtMusic) -fullWidth / 4 else fullWidth / 4 }
        (
          enterSlide +
            androidx.compose.animation.fadeIn(
              androidx.compose.animation.core.tween(
                durationMillis = 280,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
              ),
            )
        ) togetherWith
          (
            exitSlide +
              androidx.compose.animation.fadeOut(
                androidx.compose.animation.core.tween(
                  durationMillis = 220,
                  easing = androidx.compose.animation.core.FastOutSlowInEasing,
                ),
              )
          )
      }
    },
    label = "musicSourceTransition",
  ) { showingYtMusic ->
  if (showingYtMusic) {
    val application = context.applicationContext as android.app.Application
    val ytMusicViewModel: app.video.player.ui.browser.youtube.YouTubeViewModel =
      viewModel(
        key = "yt_music_host",
        factory =
          remember(application) {
            object : androidx.lifecycle.ViewModelProvider.Factory {
              @Suppress("UNCHECKED_CAST")
              override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T =
                app.video.player.ui.browser.youtube.YouTubeViewModel(
                  application = application,
                  startInMusicOnly = true,
                ) as T
            }
          },
      )
    app.video.player.ui.browser.youtube.YouTubeTabScreen(
      viewModel = ytMusicViewModel,
      modifier = modifier,
      isMusicHost = true,
      sourceToggle = {
        MusicSourceTogglePill(
          isYouTubeMusicSelected = true,
          thumbProgress = sourceThumbProgress,
          localSongCount = songs.size,
          onSelectLocal = { isYouTubeMusicSelected = false },
          onSelectYouTubeMusic = { isYouTubeMusicSelected = true },
        )
      },
      onExitMusicHost = { isYouTubeMusicSelected = false },
    )
  } else {
  app.video.player.ui.browser.NavigationBarSelectionEffect(
    inSelectionMode = activeSelectionManager.isInSelectionMode,
    onlyVideos = false,
  )

  BackHandler(
    enabled = isSearchActive || activeSelectionManager.isInSelectionMode || activeInlineSection != null || (isFabExpanded.value && !quickPlayFabDirect),
  ) {
    when {
      isFabExpanded.value && !quickPlayFabDirect -> isFabExpanded.value = false
      isSearchActive -> {
        isSearchActive = false
        musicViewModel.setSearchQuery("")
        NavigationBarState.clearMusicSearchTrigger()
      }
      activeSelectionManager.isInSelectionMode -> activeSelectionManager.clear()
      activeInlineSection != null -> activeInlineSection = null
    }
  }

  val totalCount = when (selectedTab) {
    MusicTab.SONGS -> songs.size
    MusicTab.ALBUMS -> albums.size
    MusicTab.ARTISTS -> artists.size
    MusicTab.PLAYLISTS -> playlists.size
    MusicTab.FAVORITES -> favoriteSongs.size
    MusicTab.FOLDERS -> 0
  }

  val bottomBarBackdrop = rememberBrowserBottomBarBackdrop()

  ProvideBrowserTopBarBackdrop { topBarSourceModifier ->
  Box(modifier = modifier.fillMaxSize()) {
    Scaffold(
      modifier = Modifier.fillMaxSize().captureLiquidGlassBackdrop(bottomBarBackdrop),
      containerColor = app.video.player.ui.theme.wallpaperAwareBackgroundColor(),
    topBar = {
      Column(modifier = Modifier.fillMaxWidth()) {
        if (isSearchActive) {
          InlineSearchBar(
            query = searchQuery,
            onQueryChange = musicViewModel::setSearchQuery,
            onSearch = { },
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 8.dp),
            inputFieldModifier = Modifier.focusRequester(searchFocusRequester),
            placeholder = { Text(if (selectedTab == MusicTab.FOLDERS) "Search folders & songs..." else "Search songs, albums, artists...") },
            leadingIcon = {
              AppTooltipIconButton(
                tooltipTitle = "Back",
                tooltipDescription = "Close music search",
                onClick = {
                  isSearchActive = false
                  musicViewModel.setSearchQuery("")
                  NavigationBarState.clearMusicSearchTrigger()
                },
              ) {
                Icon(imageVector = Icons.RoundedFilled.ArrowBack, contentDescription = "Back")
              }
            },
            trailingIcon = {
              if (searchQuery.isNotEmpty()) {
                AppTooltipIconButton(
                  tooltipTitle = "Clear search",
                  tooltipDescription = "Clear search text",
                  onClick = { musicViewModel.setSearchQuery("") },
                ) {
                  Icon(imageVector = Icons.RoundedFilled.Close, contentDescription = "Clear search")
                }
              }
            },
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
          )
        } else {
          BrowserTopBar(
              title = stringResource(R.string.ui_music),
              isInSelectionMode = activeSelectionManager.isInSelectionMode,
              selectedCount = activeSelectionManager.selectedCount,
              totalCount = totalCount,
              onBackClick = null,
              onCancelSelection = { activeSelectionManager.clear() },
              onSortClick = { isSortMenuExpanded = true },
              onSearchClick = {
                isSearchActive = !isSearchActive
                if (!isSearchActive) {
                  musicViewModel.setSearchQuery("")
                  NavigationBarState.clearMusicSearchTrigger()
                }
              },
              onSettingsClick = {
                backStack.navigateTo(PreferencesScreen)
              },
              onSelectAll = { activeSelectionManager.selectAll() },
              onInvertSelection = { activeSelectionManager.invertSelection() },
              onDeselectAll = { activeSelectionManager.clear() },
              onDeleteClick = null,
              onShareClick = if (selectedTab == MusicTab.SONGS || selectedTab == MusicTab.FAVORITES) {
                {
                  @Suppress("UNCHECKED_CAST")
                  val selected = activeSelectionManager.getSelectedItems() as List<MusicSong>
                  if (selected.isNotEmpty()) {
                    MediaUtils.shareVideos(context, selected.map { it.toVideo() })
                  }
                }
              } else null,
              onPlayClick = {
                val items = activeSelectionManager.getSelectedItems()
                when (selectedTab) {
                  MusicTab.SONGS,
                  MusicTab.FAVORITES -> {
                    @Suppress("UNCHECKED_CAST")
                    musicViewModel.playAllSongs(context, items as List<MusicSong>, shuffle = false)
                  }
                  MusicTab.ALBUMS -> {
                    @Suppress("UNCHECKED_CAST")
                    val selAlbums = items as List<MusicAlbum>
                    val albumSongs =
                      selAlbums.flatMap { album ->
                        songs.filter { song -> song.albumKey == album.id }.sortedByAlbumTrack()
                      }
                    musicViewModel.playAllSongs(context, albumSongs, shuffle = false)
                  }
                  MusicTab.ARTISTS -> {
                    @Suppress("UNCHECKED_CAST")
                    val selArtists = items as List<MusicArtist>
                    val artistSongs = songs.filter { s -> selArtists.any { ar -> s.artist.equals(ar.name, ignoreCase = true) } }
                    musicViewModel.playAllSongs(context, artistSongs, shuffle = false)
                  }
                  MusicTab.PLAYLISTS -> { }
                  MusicTab.FOLDERS -> { }
                }
              },
              onBlacklistClick = {
                val selectedItems = activeSelectionManager.getSelectedItems()
                val selectedPaths = selectedItems.mapNotNull { item ->
                  when (item) {
                    is MusicSong -> java.io.File(item.path).parent
                    else -> null
                  }
                }.toSet()
                if (selectedPaths.isNotEmpty()) {
                  foldersPreferences.addBlacklistedFolders(selectedPaths, app.video.player.preferences.BlacklistScope.AUDIO_ONLY)
                  activeSelectionManager.clear()
                }
              },
              onRenameClick =
                if ((selectedTab == MusicTab.SONGS || selectedTab == MusicTab.FAVORITES) && songSelectionManager.isSingleSelection) {
                  {
                    val selected = songSelectionManager.getSelectedItems().firstOrNull()
                    if (selected != null) {
                      songSelectionManager.clear()
                      selectedSongForTagEdit = selected
                    }
                  }
                } else {
                  null
                },
              isSingleSelection = activeSelectionManager.isSingleSelection,
              onInfoClick = if (selectedTab == MusicTab.SONGS || selectedTab == MusicTab.FAVORITES) showSongSelectionInfo else null,
              titleTrailing = null,
              subCategoryVisible = false,
              subCategoryContent = null,
              subCategoryDropdownOptions = if (!activeSelectionManager.isInSelectionMode) {
                listOf(
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = "Music",
                    icon = Icons.RoundedFilled.Audiotrack,
                    selected = activeInlineSection == null,
                    onClick = { activeInlineSection = null },
                  ),
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = "Favorites",
                    icon = Icons.RoundedFilled.Favorite,
                    selected = activeInlineSection == "favorites",
                    onClick = { activeInlineSection = "favorites" },
                  ),
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = "Playlists",
                    icon = Icons.RoundedFilled.QueueMusic,
                    selected = activeInlineSection == "playlists",
                    onClick = { activeInlineSection = "playlists" },
                  ),
                  app.video.player.ui.browser.components.TopBarSubCategoryOption(
                    label = "Folders",
                    icon = Icons.RoundedFilled.Folder,
                    selected = activeInlineSection == "folders",
                    onClick = { activeInlineSection = "folders" },
                  ),
                )
              } else null,
            )
            if (!activeSelectionManager.isInSelectionMode && activeInlineSection == null) {
              MusicSourceTogglePill(
                isYouTubeMusicSelected = false,
                thumbProgress = sourceThumbProgress,
                localSongCount = songs.size,
                onSelectLocal = { isYouTubeMusicSelected = false },
                onSelectYouTubeMusic = { isYouTubeMusicSelected = true },
              )
            }
        }

        if (selectedTab == MusicTab.FOLDERS) {
          FolderSortDialog(
            isOpen = isSortMenuExpanded,
            onDismiss = { isSortMenuExpanded = false },
            sortType = folderSortType,
            sortOrder = folderSortOrder,
            onSortTypeChange = { browserPreferences.folderSortType.set(it) },
            onSortOrderChange = { browserPreferences.folderSortOrder.set(it) },
            embeddedAlbumView = true,
          )
        } else {
          MusicSortDialog(
            isOpen = isSortMenuExpanded,
            onDismiss = { isSortMenuExpanded = false },
            sortField = sortField,
            sortOrder = sortOrder,
            viewMode = viewMode,
            onSortFieldChange = { musicViewModel.setSortField(it) },
            onSortOrderChange = { musicViewModel.setSortOrder(it) },
            onViewModeChange = { musicViewModel.setViewMode(it) },
            availableFields = selectedTab.availableSortFields,
          )
        }
      }
    },
    floatingActionButton = {
      val currentTab = selectedTab
      val isPlaylistsTab = currentTab == MusicTab.PLAYLISTS
      val isFoldersTab = currentTab == MusicTab.FOLDERS
      val isFavoritesTab = currentTab == MusicTab.FAVORITES
      val isFabShouldBeVisible =
        showQuickPlayFab && !activeSelectionManager.isInSelectionMode && isFabVisible.value && !MainScreen.getPermissionDeniedState()

      val isPlaylistsFabVisible =
        !activeSelectionManager.isInSelectionMode && isFabVisible.value && !MainScreen.getPermissionDeniedState()

      if (isFoldersTab) {
        // FolderListScreen.MediaStoreFolderListContent renders its own FAB, skip ours.
      } else if (isPlaylistsTab) {
        FloatingActionButtonMenu(
          modifier = Modifier.padding(bottom = FabPlacement.scaffoldBottomPadding()),
          expanded = isPlaylistsFabExpanded,
          button = {
            AppActionTooltipBox(
              title = "Playlist Actions",
              description = "Create, import, or export audio playlists",
            ) {
              ToggleFloatingActionButton(
                modifier =
                  Modifier.animateFloatingActionButton(
                    visible = isPlaylistsFabVisible,
                    alignment = Alignment.BottomEnd,
                  ).focusableWhen(isPlaylistsFabVisible),
                checked = isPlaylistsFabExpanded,
                onCheckedChange = { isPlaylistsFabExpanded = !isPlaylistsFabExpanded },
              ) {
                Icon(
                  imageVector = if (isPlaylistsFabExpanded) Icons.RoundedFilled.Close else Icons.RoundedFilled.Add,
                  contentDescription = "Playlist Actions",
                )
              }
            }
          },
        ) {
          FloatingActionButtonMenuItem(
            onClick = {
              isPlaylistsFabExpanded = false
              showCreatePlaylistDialog = true
            },
            icon = { Icon(Icons.RoundedFilled.Add, contentDescription = null) },
            text = { Text("New Playlist") },
          )
          FloatingActionButtonMenuItem(
            onClick = {
              isPlaylistsFabExpanded = false
              importPlaylistLauncher.launch(
                arrayOf(
                  "audio/x-mpegurl",
                  "application/vnd.apple.mpegurl",
                  "application/x-mpegurl",
                  "application/json",
                  "text/plain",
                  "*/*",
                ),
              )
            },
            icon = { Icon(Icons.RoundedFilled.PlaylistAdd, contentDescription = null) },
            text = { Text("Import (M3U / JSON)") },
          )
          if (playlists.isNotEmpty()) {
            FloatingActionButtonMenuItem(
              onClick = {
                isPlaylistsFabExpanded = false
                exportAllJsonLauncher.launch("audio_playlists.json")
              },
              icon = { Icon(Icons.RoundedFilled.Share, contentDescription = null) },
              text = { Text("Export All (JSON)") },
            )
          }
        }
      } else if (isFavoritesTab) {
        if (favoriteSongs.isNotEmpty()) {
          FloatingActionButtonMenu(
            modifier = Modifier.padding(bottom = FabPlacement.scaffoldBottomPadding()),
            expanded = isFabExpanded.value && !quickPlayFabDirect,
            button = {
              TooltipBox(
                positionProvider =
                  TooltipDefaults.rememberTooltipPositionProvider(
                    if (isFabExpanded.value && !quickPlayFabDirect) TooltipAnchorPosition.Start else TooltipAnchorPosition.Above,
                  ),
                tooltip = { PlainTooltip { Text(stringResource(R.string.ui_toggle_menu)) } },
                state = rememberTooltipState(),
              ) {
                ToggleFloatingActionButton(
                  modifier =
                    Modifier.animateFloatingActionButton(
                      visible = isFabShouldBeVisible,
                      alignment = Alignment.BottomEnd,
                    ).focusableWhen(isFabShouldBeVisible),
                  checked = isFabExpanded.value && !quickPlayFabDirect,
                  onCheckedChange = {
                    if (quickPlayFabDirect) {
                      musicViewModel.playAllSongs(context, favoriteSongs, shuffle = false)
                    } else {
                      isFabExpanded.value = !isFabExpanded.value
                    }
                  },
                ) {
                  val imageVector by remember {
                    derivedStateOf {
                      if (checkedProgress > 0.5f && !quickPlayFabDirect) Icons.RoundedFilled.Close else Icons.RoundedFilled.PlayArrow
                    }
                  }
                  Icon(
                    imageVector = imageVector,
                    contentDescription = null,
                    modifier = Modifier.animateIcon({ if (quickPlayFabDirect) 0f else checkedProgress }),
                  )
                }
              }
            },
          ) {
            if (!quickPlayFabDirect) {
              FloatingActionButtonMenuItem(
                onClick = {
                  isFabExpanded.value = false
                  musicViewModel.playAllSongs(context, favoriteSongs, shuffle = false)
                },
                icon = { Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null) },
                text = { Text("Play All Favorites") },
              )
              FloatingActionButtonMenuItem(
                onClick = {
                  isFabExpanded.value = false
                  musicViewModel.playAllSongs(context, favoriteSongs, shuffle = true)
                },
                icon = { Icon(Icons.RoundedFilled.Shuffle, contentDescription = null) },
                text = { Text("Shuffle Favorites") },
              )
            }
          }
        }
      } else if (songs.isNotEmpty()) {
        FloatingActionButtonMenu(
          modifier = Modifier.padding(bottom = FabPlacement.scaffoldBottomPadding()),
          expanded = isFabExpanded.value && !quickPlayFabDirect,
          button = {
            TooltipBox(
              positionProvider =
                TooltipDefaults.rememberTooltipPositionProvider(
                  if (isFabExpanded.value && !quickPlayFabDirect) TooltipAnchorPosition.Start else TooltipAnchorPosition.Above,
                ),
              tooltip = { PlainTooltip { Text(stringResource(R.string.ui_toggle_menu)) } },
              state = rememberTooltipState(),
            ) {
              ToggleFloatingActionButton(
                modifier =
                  Modifier.animateFloatingActionButton(
                    visible = isFabShouldBeVisible,
                    alignment = Alignment.BottomEnd,
                  ).focusableWhen(isFabShouldBeVisible),
                checked = isFabExpanded.value && !quickPlayFabDirect,
                onCheckedChange = {
                  if (quickPlayFabDirect) {
                    musicViewModel.playAllSongs(context, songs, shuffle = false)
                  } else {
                    isFabExpanded.value = !isFabExpanded.value
                  }
                },
              ) {
                val imageVector by remember {
                  derivedStateOf {
                    if (checkedProgress > 0.5f && !quickPlayFabDirect) Icons.RoundedFilled.Close else Icons.RoundedFilled.PlayArrow
                  }
                }
                Icon(
                  imageVector = imageVector,
                  contentDescription = null,
                  modifier = Modifier.animateIcon({ if (quickPlayFabDirect) 0f else checkedProgress }),
                )
              }
            }
          },
        ) {
          if (!quickPlayFabDirect) {
            FloatingActionButtonMenuItem(
              onClick = {
                isFabExpanded.value = false
                musicViewModel.playAllSongs(context, songs, shuffle = false)
              },
              icon = { Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null) },
              text = { Text("Play All Songs") },
            )
            FloatingActionButtonMenuItem(
              onClick = {
                isFabExpanded.value = false
                musicViewModel.playAllSongs(context, songs, shuffle = true)
              },
              icon = { Icon(Icons.RoundedFilled.Shuffle, contentDescription = null) },
              text = { Text("Shuffle Songs") },
            )
          }
        }
      }
    },
  ) { innerPadding ->
    val topBarPadding = innerPadding.calculateTopPadding()
    val bodyPadding = innerPadding.withoutTop()

    Box(
      modifier = Modifier
        .fillMaxSize()
        .then(topBarSourceModifier),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(bodyPadding)
          .nestedScroll(subCatAutoHide.nestedScrollConnection),
      ) {
        CompositionLocalProvider(
          LocalBrowserTopBarContentPadding provides topBarPadding,
        ) {
          PullRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { musicViewModel.refreshLibrary(context) },
            modifier = Modifier.fillMaxSize(),
          ) {
        // Playlists are not part of the condition: the Favorites playlist always exists, which kept
        // the first scan from ever showing this and flashed "No songs found" instead.
        if (isLoading && songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) {
          Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
          ) {
            CircularProgressIndicator()
          }
        } else {
          val reduceMusicMotion = AppMotion.shouldReduceMotion()
          androidx.compose.animation.AnimatedContent(
            targetState = activeInlineSection,
            transitionSpec = {
              if (reduceMusicMotion) {
                androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.None
              } else {
                val order = listOf(null, "favorites", "playlists", "folders")
                val fromIdx = order.indexOf(initialState).coerceAtLeast(0)
                val toIdx = order.indexOf(targetState).coerceAtLeast(0)
                val forward = toIdx >= fromIdx
                (
                  androidx.compose.animation.slideInHorizontally(
                    androidx.compose.animation.core.tween(
                      durationMillis = 340,
                      easing = androidx.compose.animation.core.FastOutSlowInEasing,
                    ),
                  ) { w -> if (forward) w / 3 else -w / 3 } +
                    androidx.compose.animation.fadeIn(
                      androidx.compose.animation.core.tween(
                        durationMillis = 280,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                      ),
                    )
                ) togetherWith
                  (
                    androidx.compose.animation.slideOutHorizontally(
                      androidx.compose.animation.core.tween(
                        durationMillis = 300,
                        easing = androidx.compose.animation.core.FastOutSlowInEasing,
                      ),
                    ) { w -> if (forward) -w / 4 else w / 4 } +
                      androidx.compose.animation.fadeOut(
                        androidx.compose.animation.core.tween(
                          durationMillis = 220,
                          easing = androidx.compose.animation.core.FastOutSlowInEasing,
                        ),
                      )
                  )
              }
            },
            label = "musicInlineSectionTransition",
          ) { section ->
          when (section) {
            "favorites" -> {
                SongsTabContent(
                    songs = favoriteSongs,
                    viewMode = viewMode,
                    recentlyPlayedFilePath = recentlyPlayedFilePath,
                    isPlaybackActive = isPlaybackActive,
                    coverArtSizeDp = coverArtSizeDp,
                    gridCoverArtSizeDp = gridCoverArtSizeDp,
                    onSongClick = { song ->
                      if (favoriteSelectionManager.isInSelectionMode) {
                        favoriteSelectionManager.toggleFromUser(song)
                      } else {
                        musicViewModel.playSong(context, song, favoriteSongs)
                      }
                    },
                    onSongLongClick = { song -> favoriteSelectionManager.toggle(song) },
                    selectionManager = favoriteSelectionManager,
                    listState = favoritesListState,
                    gridState = favoritesGridState,
                    favoritePaths = favoriteSongPaths,
                    onToggleFavorite = { musicViewModel.toggleFavorite(it) },
                    emptyText = "No favorite songs found",
                    onSongsChanged = { musicViewModel.scanLibrary(context) },
                    onShuffleAll = { musicViewModel.playAllSongs(context, favoriteSongs, shuffle = true) },
                    onPlayAll = { musicViewModel.playAllSongs(context, favoriteSongs, shuffle = false) },
                    showHeroCarousel = false,
                  )
            }

            "playlists" -> {
                PlaylistsTabContent(
                    playlists = playlists,
                    songs = songs,
                    viewMode = viewMode,
                    coverArtSizeDp = coverArtSizeDp.dp,
                    gridCoverArtSizeDp = gridCoverArtSizeDp,
                    onSmartPlaylistClick = { selectedSmartPlaylist = it },
                    onPlaylistClick = { playlist ->
                      if (playlistSelectionManager.isInSelectionMode) {
                        playlistSelectionManager.toggleFromUser(playlist)
                      } else {
                        backStack.navigateTo(PlaylistDetailScreen(playlistId = playlist.id))
                      }
                    },
                    onPlaylistLongClick = { playlist -> playlistSelectionManager.toggle(playlist) },
                    selectionManager = playlistSelectionManager,
                    listState = playlistsListState,
                    gridState = playlistsGridState,
                  )
            }

            "folders" -> {
                FolderListScreen.MediaStoreFolderListContent(
                    audioOnly = true,
                    embedded = true,
                    searchQuery = searchQuery,
                  )
            }

            else -> {
              if (searchQuery.isNotBlank() || songSelectionManager.isInSelectionMode || viewMode == MusicViewMode.GRID) {
                SongsTabContent(
                  songs = songs,
                  viewMode = viewMode,
                  recentlyPlayedFilePath = recentlyPlayedFilePath,
                  isPlaybackActive = isPlaybackActive,
                  coverArtSizeDp = coverArtSizeDp,
                  gridCoverArtSizeDp = gridCoverArtSizeDp,
                  onSongClick = { song ->
                    if (songSelectionManager.isInSelectionMode) {
                      songSelectionManager.toggleFromUser(song)
                    } else {
                      musicViewModel.playSong(context, song, songs)
                    }
                  },
                  onSongLongClick = { song -> songSelectionManager.toggle(song) },
                  selectionManager = songSelectionManager,
                  listState = songsListState,
                  gridState = songsGridState,
                  favoritePaths = favoriteSongPaths,
                  onToggleFavorite = { musicViewModel.toggleFavorite(it) },
                  onSongsChanged = { musicViewModel.scanLibrary(context) },
                  onShuffleAll = { musicViewModel.playAllSongs(context, songs, shuffle = true) },
                  onPlayAll = { musicViewModel.playAllSongs(context, songs, shuffle = false) },
                  showHeroCarousel = false,
                )
              } else {
                UnifiedMusicHomeContent(
                  songs = songs,
                  albums = albums,
                  artists = artists,
                  playlists = playlists,
                  favoritePaths = favoriteSongPaths,
                  recentlyPlayedFilePath = recentlyPlayedFilePath,
                  isPlaybackActive = isPlaybackActive,
                  coverArtSizeDp = coverArtSizeDp,
                  selectionManager = songSelectionManager,
                  listState = songsListState,
                  onSongClick = { song ->
                    if (songSelectionManager.isInSelectionMode) {
                      songSelectionManager.toggleFromUser(song)
                    } else {
                      musicViewModel.playSong(context, song, songs)
                    }
                  },
                  onSongLongClick = { song -> songSelectionManager.toggle(song) },
                  onToggleFavorite = { musicViewModel.toggleFavorite(it) },
                  onSongsChanged = { musicViewModel.scanLibrary(context) },
                  onShuffleAll = { musicViewModel.playAllSongs(context, songs, shuffle = true) },
                  onPlayAll = { musicViewModel.playAllSongs(context, songs, shuffle = false) },
                  onOpenFavorites = { activeInlineSection = "favorites" },
                  onOpenPlaylists = { activeInlineSection = "playlists" },
                  onOpenFolders = { activeInlineSection = "folders" },
                  onOpenFolderPath = { activeInlineSection = "folders" },
                  onAlbumClick = { album -> musicViewModel.selectAlbum(album) },
                  onArtistClick = { artist -> musicViewModel.selectArtist(artist) },
                  onPlaylistClick = { playlist -> backStack.navigateTo(PlaylistDetailScreen(playlistId = playlist.id)) },
                  onSmartPlaylistClick = { kind -> selectedSmartPlaylist = kind },
                  onCreatePlaylist = { showCreatePlaylistDialog = true },
                )
              }
            }
          }
          }
        }
          }
        }
      }

        // Smart Playlist Detail Sheet
        selectedSmartPlaylist?.let { smartKind ->
          val playStats by SongPlayCountTracker.stats.collectAsState()
          val smartSongs = remember(smartKind, songs, playStats) {
            resolveSmartPlaylistSongs(smartKind, songs, playStats)
          }
          SmartPlaylistDetailSheet(
            kind = smartKind,
            songs = smartSongs,
            recentlyPlayedFilePath = recentlyPlayedFilePath,
            isPlaybackActive = isPlaybackActive,
            onDismiss = { selectedSmartPlaylist = null },
            onSongClick = { song ->
              selectedSmartPlaylist = null
              musicViewModel.playSong(context, song, smartSongs)
            },
            onSongLongClick = { song -> selectedSongForOptions = song },
            onPlayAll = {
              if (smartSongs.isNotEmpty()) {
                selectedSmartPlaylist = null
                musicViewModel.playAllSongs(context, smartSongs, shuffle = false)
              }
            },
            onShuffleAll = {
              if (smartSongs.isNotEmpty()) {
                selectedSmartPlaylist = null
                musicViewModel.playAllSongs(context, smartSongs, shuffle = true)
              }
            },
          )
        }

        // Album Detail Sheet
        selectedAlbum?.let { album ->
          val albumSongs = remember(songs, album) {
            songs.filter { it.albumKey == album.id }.sortedByAlbumTrack()
          }
          AlbumDetailSheet(
            album = album,
            songs = albumSongs,
            recentlyPlayedFilePath = recentlyPlayedFilePath,
            isPlaybackActive = isPlaybackActive,
            onDismiss = { musicViewModel.selectAlbum(null) },
            onSongClick = { song ->
              musicViewModel.selectAlbum(null)
              musicViewModel.playSong(context, song, albumSongs)
            },
            onSongLongClick = { song -> selectedSongForOptions = song },
            onPlayAlbum = {
              musicViewModel.selectAlbum(null)
              musicViewModel.playAllSongs(context, albumSongs, shuffle = false)
            }
          )
        }

        // Artist Detail Sheet
        selectedArtist?.let { artist ->
          val artistSongs = remember(songs, artist) {
            songs.filter { it.artist.equals(artist.name, ignoreCase = true) }
          }
          ArtistDetailSheet(
            artist = artist,
            songs = artistSongs,
            recentlyPlayedFilePath = recentlyPlayedFilePath,
            isPlaybackActive = isPlaybackActive,
            onDismiss = { musicViewModel.selectArtist(null) },
            onSongClick = { song ->
              musicViewModel.selectArtist(null)
              musicViewModel.playSong(context, song, artistSongs)
            },
            onSongLongClick = { song -> selectedSongForOptions = song },
            onPlayArtist = {
              musicViewModel.selectArtist(null)
              musicViewModel.playAllSongs(context, artistSongs, shuffle = false)
            }
          )
        }

        // Create Playlist Dialog
        if (showCreatePlaylistDialog) {
          CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            onCreate = { name ->
              musicViewModel.createPlaylist(name)
              showCreatePlaylistDialog = false
            }
          )
        }

        // Song Options Sheet
        selectedSongForOptions?.let { song ->
          ModalBottomSheet(
            onDismissRequest = { selectedSongForOptions = null },
            sheetState =
              rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
              )
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(56.dp)
                    .clip(AppShapeScale.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                  contentAlignment = Alignment.Center
                ) {
                  LocalAlbumArtImage(uri = song.albumArtUri, contentDescription = null, modifier = Modifier.fillMaxSize(), audioSong = song)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = song.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(text = "${song.artist} • ${song.album}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }

              HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

              ListItem(
                content = { Text("Play") },
                leadingContent = { Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  musicViewModel.playSong(context, target, songs)
                }
              )
              val isFav = song.path in favoriteSongPaths
              ListItem(
                content = { Text(if (isFav) stringResource(R.string.generic_remove_from_favorites) else stringResource(R.string.notification_add_to_favorites)) },
                leadingContent = {
                  Icon(
                    imageVector = if (isFav) Icons.RoundedFilled.Favorite else Icons.RoundedFilled.FavoriteBorder,
                    contentDescription = null,
                    tint = if (isFav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                  )
                },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  musicViewModel.toggleFavorite(target)
                }
              )
              ListItem(
                content = { Text("Add to Playlist") },
                leadingContent = { Icon(Icons.RoundedFilled.PlaylistAdd, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  selectedVideosForAddToPlaylist = listOf(target.toVideo())
                }
              )
              ListItem(
                content = { Text("Edit Tags") },
                leadingContent = { Icon(Icons.RoundedFilled.Edit, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  selectedSongForTagEdit = target
                }
              )
              ListItem(
                content = { Text(stringResource(R.string.ui_media_info)) },
                leadingContent = { Icon(Icons.RoundedFilled.Info, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  context.startActivity(
                    android.content.Intent(context, app.video.player.ui.mediainfo.MediaInfoActivity::class.java).apply {
                      action = android.content.Intent.ACTION_VIEW
                      data = target.uri
                    },
                  )
                }
              )
              ListItem(
                content = { Text("Share") },
                leadingContent = { Icon(Icons.RoundedFilled.Share, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  MediaUtils.shareVideos(context, listOf(target.toVideo()))
                }
              )
              ListItem(
                content = { Text("Delete Song", color = MaterialTheme.colorScheme.error) },
                leadingContent = { Icon(Icons.RoundedFilled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                modifier = Modifier.clickable {
                  val target = song
                  selectedSongForOptions = null
                  selectedSongForDelete = target
                }
              )
            }
          }
        }

        // Song Tag Editor Dialog
        selectedSongForTagEdit?.let { song ->
          EditSongTagsDialog(
            song = song,
            onDismiss = { selectedSongForTagEdit = null },
            onSaved = {
              selectedSongForTagEdit = null
              musicViewModel.scanLibrary(context)
            },
          )
        }

        // Single Song Delete Confirmation Dialog
        selectedSongForDelete?.let { song ->
          DeleteConfirmationDialog(
            isOpen = true,
            onDismiss = { selectedSongForDelete = null },
            onConfirm = {
              scope.launch {
                musicViewModel.deleteSongs(context, listOf(song))
                selectedSongForDelete = null
              }
            },
            itemCount = 1,
            itemType = "song",
            itemNames = listOf(song.title),
            itemPaths = listOf(song.uri.toString()),
            totalSizeBytes = song.size.takeIf { it > 0L },
          )
        }

        // Multi Selection Delete Confirmation Dialog
        if (showDeleteSelectedDialog) {
          val count = activeSelectionManager.selectedCount
          val itemType = if (selectedTab == MusicTab.SONGS || selectedTab == MusicTab.FAVORITES) "song" else "playlist"
          val itemNames = when (selectedTab) {
            MusicTab.SONGS,
            MusicTab.FAVORITES -> {
              @Suppress("UNCHECKED_CAST")
              (activeSelectionManager.getSelectedItems() as List<MusicSong>).map { it.title }
            }
            MusicTab.PLAYLISTS -> {
              @Suppress("UNCHECKED_CAST")
              (activeSelectionManager.getSelectedItems() as List<PlaylistEntity>).map { it.name }
            }
            else -> emptyList()
          }
          DeleteConfirmationDialog(
            isOpen = true,
            onDismiss = { showDeleteSelectedDialog = false },
            onConfirm = {
              scope.launch {
                activeSelectionManager.deleteSelected()
                showDeleteSelectedDialog = false
              }
            },
            itemCount = count,
            itemType = itemType,
            itemNames = itemNames,
            itemPaths = if (selectedTab == MusicTab.SONGS || selectedTab == MusicTab.FAVORITES) {
              activeSelectionManager.getSelectedItems().filterIsInstance<MusicSong>().map { it.uri.toString() }
            } else emptyList(),
          )
        }

        // Album Options Sheet
        selectedAlbumForOptions?.let { album ->
          val albumSongs = remember(songs, album) {
            songs.filter { it.albumKey == album.id }.sortedByAlbumTrack()
          }
          ModalBottomSheet(
            onDismissRequest = { selectedAlbumForOptions = null },
            sheetState =
              rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
              )
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                  modifier = Modifier
                    .size(56.dp)
                    .clip(AppShapeScale.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                  contentAlignment = Alignment.Center
                ) {
                  LocalAlbumArtImage(uri = album.albumArtUri, contentDescription = null, modifier = Modifier.fillMaxSize(), audioSong = album.artworkSong)
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = album.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(text = "${album.artist} • ${albumSongs.size} tracks", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }

              HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

              ListItem(
                content = { Text("View Album Tracks") },
                leadingContent = { Icon(Icons.RoundedFilled.Audiotrack, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = album
                  selectedAlbumForOptions = null
                  musicViewModel.selectAlbum(target)
                }
              )
              ListItem(
                content = { Text("Play Album") },
                leadingContent = { Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null) },
                modifier = Modifier.clickable {
                  val list = albumSongs
                  selectedAlbumForOptions = null
                  musicViewModel.playAllSongs(context, list, shuffle = false)
                }
              )
              ListItem(
                content = { Text("Shuffle Album") },
                leadingContent = { Icon(Icons.RoundedFilled.Shuffle, contentDescription = null) },
                modifier = Modifier.clickable {
                  val list = albumSongs
                  selectedAlbumForOptions = null
                  musicViewModel.playAllSongs(context, list, shuffle = true)
                }
              )
              ListItem(
                content = { Text("Add Album to Playlist") },
                leadingContent = { Icon(Icons.RoundedFilled.PlaylistAdd, contentDescription = null) },
                modifier = Modifier.clickable {
                  val list = albumSongs
                  selectedAlbumForOptions = null
                  selectedVideosForAddToPlaylist = list.map { it.toVideo() }
                }
              )
            }
          }
        }

        // Artist Options Sheet
        selectedArtistForOptions?.let { artist ->
          val artistSongs = remember(songs, artist) {
            songs.filter { it.artist.equals(artist.name, ignoreCase = true) }
          }
          ModalBottomSheet(
            onDismissRequest = { selectedArtistForOptions = null },
            sheetState =
              rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
              )
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                ArtistAvatarImage(artistName = artist.name, modifier = Modifier.size(56.dp), iconSize = 28.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(text = artist.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text(text = "${artistSongs.size} songs", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }

              HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

              ListItem(
                content = { Text("View Artist Songs") },
                leadingContent = { Icon(Icons.RoundedFilled.Person, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = artist
                  selectedArtistForOptions = null
                  musicViewModel.selectArtist(target)
                }
              )
              ListItem(
                content = { Text("Play Artist Songs") },
                leadingContent = { Icon(Icons.RoundedFilled.PlayArrow, contentDescription = null) },
                modifier = Modifier.clickable {
                  val list = artistSongs
                  selectedArtistForOptions = null
                  musicViewModel.playAllSongs(context, list, shuffle = false)
                }
              )
              ListItem(
                content = { Text("Shuffle Artist Songs") },
                leadingContent = { Icon(Icons.RoundedFilled.Shuffle, contentDescription = null) },
                modifier = Modifier.clickable {
                  val list = artistSongs
                  selectedArtistForOptions = null
                  musicViewModel.playAllSongs(context, list, shuffle = true)
                }
              )
              ListItem(
                content = { Text("Add Artist Songs to Playlist") },
                leadingContent = { Icon(Icons.RoundedFilled.PlaylistAdd, contentDescription = null) },
                modifier = Modifier.clickable {
                  val list = artistSongs
                  selectedArtistForOptions = null
                  selectedVideosForAddToPlaylist = list.map { it.toVideo() }
                }
              )
            }
          }
        }

        // Playlist Options Sheet
        selectedPlaylistForOptions?.let { playlist ->
          ModalBottomSheet(
            onDismissRequest = { selectedPlaylistForOptions = null },
            sheetState =
              rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
              )
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.RoundedFilled.PlaylistPlay, contentDescription = null, modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = playlist.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
              }

              HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

              ListItem(
                content = { Text("Open Playlist") },
                leadingContent = { Icon(Icons.RoundedFilled.PlaylistPlay, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = playlist
                  selectedPlaylistForOptions = null
                  backStack.navigateTo(PlaylistDetailScreen(playlistId = target.id))
                }
              )
              ListItem(
                content = { Text("Export as M3U8") },
                leadingContent = { Icon(Icons.RoundedFilled.Share, contentDescription = null) },
                modifier = Modifier.clickable {
                  val target = playlist
                  selectedPlaylistForOptions = null
                  pendingExportPlaylist = target
                  val safeName = target.name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "playlist" }
                  exportPlaylistM3uLauncher.launch("$safeName.m3u8")
                }
              )
              if (!playlist.name.equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true)) {
                ListItem(
                  content = { Text("Delete Playlist", color = MaterialTheme.colorScheme.error) },
                  leadingContent = { Icon(Icons.RoundedFilled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                  modifier = Modifier.clickable {
                    val target = playlist
                    selectedPlaylistForOptions = null
                    showDeletePlaylistDialog = target
                  }
                )
              }
            }
          }
        }

        // Add To Playlist Dialog
        selectedVideosForAddToPlaylist?.let { videos ->
          AddToPlaylistDialog(
            isOpen = true,
            candidates = videos.toPlaylistCandidates(),
            onDismiss = { selectedVideosForAddToPlaylist = null },
            onSuccess = { selectedVideosForAddToPlaylist = null }
          )
        }

        // Delete Playlist Dialog
        showDeletePlaylistDialog?.let { playlist ->
          DeleteConfirmationDialog(
            isOpen = true,
            onDismiss = { showDeletePlaylistDialog = null },
            onConfirm = {
              musicViewModel.deletePlaylist(playlist)
              showDeletePlaylistDialog = null
            },
            itemCount = 1,
            itemType = "playlist",
            itemNames = listOf(playlist.name)
          )
        }

        FabScrollHelper.FabScrim(
          visible = isFabExpanded.value && !quickPlayFabDirect,
          onDismiss = { isFabExpanded.value = false },
        )
      }
    }

    AnimatedVisibility(
      visible = activeSelectionManager.isInSelectionMode,
      enter = slideInVertically(
        animationSpec = spring(
          dampingRatio = AppMotion.Spatial.Expressive.dampingRatio,
          stiffness = AppMotion.Spatial.Expressive.stiffness,
        ),
        initialOffsetY = { it },
      ),
      exit = slideOutVertically(
        animationSpec = spring(
          dampingRatio = AppMotion.Spatial.Standard.dampingRatio,
          stiffness = AppMotion.Spatial.Standard.stiffness,
        ),
        targetOffsetY = { it },
      ),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      BrowserBottomBar(
        backdrop = bottomBarBackdrop,
        isSelectionMode = activeSelectionManager.isInSelectionMode,
        onCopyClick = { },
        onMoveClick = { },
        onRenameClick = {
          if (selectedTab == MusicTab.SONGS || selectedTab == MusicTab.FAVORITES) {
            val selected = songSelectionManager.getSelectedItems().firstOrNull()
            if (selected != null) {
              songSelectionManager.clear()
              selectedSongForTagEdit = selected
            }
          }
        },
        onDeleteClick = { showDeleteSelectedDialog = true },
        onAddToPlaylistClick = {
          val videosToAdd = selectedMusicVideos()
          if (videosToAdd.isNotEmpty()) {
            selectedVideosForAddToPlaylist = videosToAdd
          }
        },
        onPlayNextClick =
          if (selectedTab != MusicTab.PLAYLISTS && selectedTab != MusicTab.FOLDERS) {
            {
              if (addVideosToPlaybackQueue(context, selectedMusicVideos(), QueueInsertion.PlayNext)) {
                activeSelectionManager.clear()
              }
            }
          } else {
            null
          },
        onAddToQueueClick =
          if (selectedTab != MusicTab.PLAYLISTS && selectedTab != MusicTab.FOLDERS) {
            {
              if (addVideosToPlaybackQueue(context, selectedMusicVideos(), QueueInsertion.AddToEnd)) {
                activeSelectionManager.clear()
              }
            }
          } else {
            null
          },
        showCopy = false,
        showMove = false,
        showRename = false,
        showDelete = selectedTab == MusicTab.SONGS || selectedTab == MusicTab.PLAYLISTS || selectedTab == MusicTab.FAVORITES,
        showAddToPlaylist = selectedTab != MusicTab.PLAYLISTS && selectedTab != MusicTab.FOLDERS,
        modifier = Modifier.padding(bottom = 0.dp)
      )
    }
  }
  }
  }
  }
}

@Composable
private fun MusicSourceTogglePill(
  isYouTubeMusicSelected: Boolean,
  thumbProgress: Float,
  localSongCount: Int,
  onSelectLocal: () -> Unit,
  onSelectYouTubeMusic: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val style = rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val borderScale = rememberSurfaceBorderScale()
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

  val outerCorner = when {
    retro != null -> 0.dp
    sig != null -> sig.controlCornerRadius.coerceAtLeast(4.dp)
    else -> 999.dp
  }
  val outerShape = RoundedCornerShape(outerCorner)
  val borderWidth = when {
    retro != null -> 1.5.dp
    sig != null -> sig.borderWidth
    style == SurfaceInterfaceStyle.MinimalOutline -> 1.dp
    else -> 0.85.dp
  }
  val borderColor = when {
    retro != null -> retro.border
    sig != null -> sig.border.copy(alpha = if (sig.borderRespectsScale) borderScale.coerceIn(0f, 1f) else 1f)
    style == SurfaceInterfaceStyle.MinimalOutline -> MaterialTheme.colorScheme.outlineVariant
    else -> MaterialTheme.colorScheme.onSurface.copy(alpha = if (isDark) 0.16f else 0.12f)
  }
  val useDashed = sig?.useDashedBorders == true && (!sig.borderRespectsScale || borderScale > 0f)
  val trackBg = when {
    retro != null -> retro.surfaceAlt
    sig != null -> sig.surfaceAlt
    style == SurfaceInterfaceStyle.MinimalOutline -> Color.Transparent
    else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.72f else 0.84f)
  }
  val activeBg = retro?.primary ?: sig?.primary ?: MaterialTheme.colorScheme.primary
  val activeInk = retro?.onPrimary ?: sig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
  val inactiveInk = retro?.ink ?: sig?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant

  val clampedProgress = thumbProgress.coerceIn(0f, 1f)
  val localTint = androidx.compose.ui.graphics.lerp(activeInk, inactiveInk, clampedProgress)
  val ytTint = androidx.compose.ui.graphics.lerp(inactiveInk, activeInk, clampedProgress)

  val innerCorner = (outerCorner - 3.dp).coerceAtLeast(0.dp)
  val innerShape = RoundedCornerShape(innerCorner)

  Surface(
    shape = outerShape,
    color = trackBg,
    border = if (useDashed) null else BorderStroke(borderWidth, borderColor),
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp)
        .padding(bottom = 8.dp)
        .retroHardShadow(style, offset = 2.dp)
        .neoBrutalShadow(style, offset = 2.dp, cornerRadius = outerCorner)
        .softClayHighlight(style, cornerRadius = outerCorner)
        .then(
          if (useDashed) {
            Modifier.voidDashedBorder(
              enabled = true,
              color = borderColor,
              cornerRadius = outerCorner,
              strokeWidth = sig.borderWidth,
            )
          } else {
            Modifier
          },
        ),
  ) {
    androidx.compose.foundation.layout.BoxWithConstraints(
      modifier = Modifier.fillMaxWidth().padding(3.dp),
    ) {
      val segmentWidth = maxWidth / 2f
      Box(
        modifier =
          Modifier
            .matchParentSize()
            .graphicsLayer {
              translationX = (maxWidth.toPx() / 2f) * clampedProgress
            },
      ) {
        Box(
          modifier =
            Modifier
              .width(segmentWidth)
              .fillMaxHeight()
              .background(activeBg, innerShape),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier
              .weight(1f)
              .clip(innerShape)
              .clickable(onClick = onSelectLocal)
              .padding(vertical = 7.dp, horizontal = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Audiotrack,
              contentDescription = null,
              tint = localTint,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = if (localSongCount > 0) "Local ($localSongCount)" else "Local",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = if (!isYouTubeMusicSelected) FontWeight.Bold else FontWeight.Medium,
              color = localTint,
              maxLines = 1,
            )
          }
        }

        Box(
          modifier =
            Modifier
              .weight(1f)
              .clip(innerShape)
              .clickable(onClick = onSelectYouTubeMusic)
              .padding(vertical = 7.dp, horizontal = 8.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.SmartDisplay,
              contentDescription = null,
              tint = ytTint,
              modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "YouTube Music",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = if (isYouTubeMusicSelected) FontWeight.Bold else FontWeight.Medium,
              color = ytTint,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun ArtistAvatarImage(
  artistName: String,
  modifier: Modifier = Modifier,
  iconSize: Dp? = null,
) {
  val context = LocalContext.current
  val client = koinInject<OkHttpClient>()
  LaunchedEffect(context) { ArtistImageRepository.init(context) }

  var imageUrl by remember(artistName) { mutableStateOf(ArtistImageRepository.getCachedUrl(artistName)) }

  LaunchedEffect(artistName) {
    ArtistImageRepository.init(context)
    if (imageUrl.isNullOrBlank()) {
      imageUrl = ArtistImageRepository.getCachedUrl(artistName)
        ?: ArtistImageRepository.getArtistImageUrl(client, artistName)
    }
  }

  val monogram = remember(artistName) {
    val clean = artistName
      .split(Regex("""\s*(?:,|&|/|\bfeat\.?\b|\bft\.?\b)\s*""", RegexOption.IGNORE_CASE), limit = 2)
      .firstOrNull()
      ?.trim()
      .orEmpty()
    val parts = clean.split(Regex("""\s+""")).filter { it.isNotBlank() }
    when {
      parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
      clean.length >= 2 -> clean.take(2).uppercase()
      clean.isNotEmpty() -> clean.take(1).uppercase()
      else -> ""
    }
  }

  val fallbackBg = remember(artistName) {
    val palette = listOf(
      Color(0xFF1F4E5F),
      Color(0xFF4B3869),
      Color(0xFF6B3F2E),
      Color(0xFF285943),
      Color(0xFF6E2F49),
      Color(0xFF2E4057),
    )
    palette[(artistName.lowercase().hashCode() and 0x7FFFFFFF) % palette.size]
  }

  val url = imageUrl
  val reduceMotion = AppMotion.shouldReduceMotion()
  val avatarStyle = rememberSurfaceInterfaceStyle()
  val avatarRetro = avatarStyle.retroPaletteOrNull()
  val avatarSig = avatarStyle.signaturePaletteOrNull()
  val avatarDashed = avatarSig?.takeIf { it.useDashedBorders }
  val avatarBorderScale = rememberSurfaceBorderScale()
  val hasAvatarShadow = avatarRetro != null || avatarSig?.hardShadowColor != null
  val avatarShape = if (avatarRetro != null) RoundedCornerShape(0.dp) else CircleShape
  val avatarShadowMod = when {
    avatarRetro != null -> Modifier.retroHardShadow(avatarStyle, offset = 2.dp)
    avatarSig?.hardShadowColor != null ->
      Modifier.neoBrutalShadow(avatarStyle, offset = 2.dp, cornerRadius = 999.dp)
    else -> Modifier
  }
  val avatarBorderMod = when {
    avatarRetro != null -> Modifier.border(2.dp, avatarRetro.border, avatarShape)
    avatarDashed != null -> Modifier.voidDashedBorder(
      enabled = true,
      color = avatarDashed.border.copy(
        alpha = if (avatarDashed.borderRespectsScale) (avatarDashed.border.alpha * avatarBorderScale).coerceIn(0f, 1f) else avatarDashed.border.alpha,
      ),
      cornerRadius = 999.dp,
      strokeWidth = avatarDashed.borderWidth,
      dashLength = 4.dp,
      gapLength = 3.dp,
    )
    avatarSig != null -> avatarSig.toBorderStroke(avatarBorderScale)?.let { Modifier.border(it, avatarShape) } ?: Modifier
    avatarBorderScale > 0f -> {
      val borderWidth = if (avatarStyle == SurfaceInterfaceStyle.MinimalOutline) 1.dp else 1.dp
      val borderColor = when (avatarStyle) {
        SurfaceInterfaceStyle.MinimalOutline -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f * avatarBorderScale)
        SurfaceInterfaceStyle.AmoledMatte -> Color.White.copy(alpha = 0.16f * avatarBorderScale)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f * avatarBorderScale)
      }
      Modifier.border(borderWidth, borderColor, avatarShape)
    }
    else -> Modifier
  }
  Box(
    modifier = modifier.then(if (hasAvatarShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier),
  ) {
    BoxWithConstraints(
      modifier = Modifier
        .fillMaxSize()
        .then(avatarShadowMod)
        .clip(avatarShape)
        .background(if (!url.isNullOrBlank()) MaterialTheme.colorScheme.surfaceVariant else fallbackBg)
        .then(Modifier.softClayHighlight(avatarStyle, cornerRadius = 999.dp))
        .then(avatarBorderMod),
      contentAlignment = Alignment.Center,
    ) {
    val maxWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.roundToPx() * 2 }
    val widthDp = maxWidth
    androidx.compose.animation.Crossfade(
      targetState = url,
      animationSpec = androidx.compose.animation.core.tween(if (reduceMotion) 0 else 220),
      label = "artistAvatarCrossfade",
    ) { resolvedUrl ->
      if (!resolvedUrl.isNullOrBlank()) {
        RemoteImage(
          maxDimensionPx = maxWidthPx,
          url = resolvedUrl,
          contentDescription = artistName,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
        )
      } else if (monogram.isNotBlank()) {
        val fontSizeSp = (widthDp.value * 0.34f).coerceIn(13f, 28f)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
            text = monogram,
            style = MaterialTheme.typography.titleMedium.copy(
              fontSize = androidx.compose.ui.unit.TextUnit(fontSizeSp, androidx.compose.ui.unit.TextUnitType.Sp),
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = androidx.compose.ui.unit.TextUnit(0.8f, androidx.compose.ui.unit.TextUnitType.Sp),
            ),
            color = Color.White.copy(alpha = 0.92f),
            maxLines = 1,
          )
        }
      } else {
        val dynamicIconSize = iconSize ?: (widthDp * 0.55f)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.RoundedFilled.Person,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.9f),
            modifier = Modifier.size(dynamicIconSize)
          )
        }
      }
    }
    }
  }
}

@Composable
private fun MusicTabScrollBar(
  viewMode: MusicViewMode,
  listState: LazyListState,
  gridState: LazyGridState,
  bottomPadding: Dp,
  dragLabelProvider: (Int) -> String?,
  modifier: Modifier = Modifier,
) {
  val canScroll by remember(viewMode, listState, gridState) {
    derivedStateOf {
      if (viewMode == MusicViewMode.GRID) {
        gridState.canScrollBackward || gridState.canScrollForward
      } else {
        listState.canScrollBackward || listState.canScrollForward
      }
    }
  }
  if (!canScroll) return

  val topBarPadding = LocalBrowserTopBarContentPadding.current
  ExpressiveScrollBar(
    listState = listState.takeUnless { viewMode == MusicViewMode.GRID },
    gridState = gridState.takeIf { viewMode == MusicViewMode.GRID },
    dragLabelProvider = dragLabelProvider,
    modifier = modifier.padding(end = 2.dp, top = topBarPadding + 6.dp, bottom = bottomPadding + 6.dp),
  )
}

@Composable
private fun MusicHeroCarousel(
  songs: List<MusicSong>,
  onSongClick: (MusicSong) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  LaunchedEffect(Unit) { SongPlayCountTracker.init(context) }
  val playStats by SongPlayCountTracker.stats.collectAsState()
  val hasListened = remember(songs, playStats) {
    SongPlayCountTracker.hasListenedSongs(songs)
  }
  val heroSongs = remember(songs, playStats) {
    SongPlayCountTracker.getHeroSongs(songs, limit = 8)
  }
  if (heroSongs.isEmpty()) return

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 4.dp),
  ) {
    val heroPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette()
    val heroWallpaperActive = app.video.player.ui.theme.LocalAppWallpaperActive.current
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Surface(
        shape = CircleShape,
        color = if (heroWallpaperActive) heroPalette.containerColor else Color.Transparent,
        border = if (heroWallpaperActive) heroPalette.border else null,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = if (heroWallpaperActive) 10.dp else 0.dp, vertical = if (heroWallpaperActive) 5.dp else 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(15.dp),
          )
          Text(
            text = "Jump Back In",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (heroWallpaperActive) heroPalette.titleColor else MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      Surface(
        shape = CircleShape,
        color = if (heroWallpaperActive) heroPalette.containerColor else Color.Transparent,
        border = if (heroWallpaperActive) BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
      ) {
        Text(
          text = if (hasListened) "Most Listened" else "Top Rotation",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = if (heroWallpaperActive) 9.dp else 0.dp, vertical = if (heroWallpaperActive) 4.dp else 0.dp),
        )
      }
    }

    val heroBorderScale = app.video.player.ui.liquidglass.rememberSurfaceBorderScale()
    val cardBottomScrimBrush = remember {
      Brush.verticalGradient(
        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f)),
      )
    }
    val heroFabBorder = remember(heroBorderScale) {
      if (heroBorderScale > 0f) BorderStroke(1.dp, Color.White.copy(alpha = 0.35f * heroBorderScale)) else null
    }
    val carouselEdgeTrap = remember {
      object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
        override fun onPostScroll(
          consumed: androidx.compose.ui.geometry.Offset,
          available: androidx.compose.ui.geometry.Offset,
          source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
        ): androidx.compose.ui.geometry.Offset =
          if (available.x != 0f) androidx.compose.ui.geometry.Offset(x = available.x, y = 0f)
          else androidx.compose.ui.geometry.Offset.Zero

        override suspend fun onPostFling(
          consumed: androidx.compose.ui.unit.Velocity,
          available: androidx.compose.ui.unit.Velocity,
        ): androidx.compose.ui.unit.Velocity =
          if (available.x != 0f) androidx.compose.ui.unit.Velocity(x = available.x, y = 0f)
          else androidx.compose.ui.unit.Velocity.Zero
      }
    }
    LazyRow(
      modifier = Modifier.fillMaxWidth().nestedScroll(carouselEdgeTrap),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      contentPadding = PaddingValues(horizontal = 2.dp),
    ) {
      items(heroSongs.size, key = { heroSongs[it].id }, contentType = { "music_hero_card" }) { index ->
        val song = heroSongs[index]
        Surface(
          modifier = mediaItemMotion()
            .width(136.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { onSongClick(song) },
          shape = RoundedCornerShape(18.dp),
          color = heroPalette.containerColor,
          border = heroPalette.border,
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
              LocalAlbumArtImage(
                uri = song.albumArtUri,
                audioSong = song,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
              )
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .fillMaxHeight(0.45f)
                  .align(Alignment.BottomCenter)
                  .background(cardBottomScrimBrush),
              )
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                border = heroFabBorder,
                shadowElevation = 8.dp,
                modifier = Modifier
                  .align(Alignment.BottomEnd)
                  .padding(7.dp)
                  .size(32.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = Icons.RoundedFilled.PlayArrow,
                    contentDescription = "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 9.dp, vertical = 7.dp),
            ) {
              Text(
                text = song.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = heroPalette.titleColor,
              )
              Text(
                text = song.artist,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = heroPalette.subtitleColor,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MusicQuickActionBar(
  totalCount: Int,
  onShuffleAll: () -> Unit,
  onPlayAll: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val barStyle = rememberSurfaceInterfaceStyle()
  val barRetro = barStyle.retroPaletteOrNull()
  val barSig = barStyle.signaturePaletteOrNull()
  val barDashed = barSig?.takeIf { it.useDashedBorders }
  val barBorderScale = rememberSurfaceBorderScale()
  val hasBarShadow = barRetro != null || barSig?.hardShadowColor != null
  val barCorner = when {
    barRetro != null -> 0.dp
    barSig != null -> barSig.controlCornerRadius
    else -> 999.dp
  }
  val barShape = when {
    barRetro != null -> RoundedCornerShape(0.dp)
    barSig != null -> RoundedCornerShape(barCorner)
    else -> CircleShape
  }
  val barShadowMod = when {
    barRetro != null -> Modifier.retroHardShadow(barStyle, offset = 2.dp)
    barSig?.hardShadowColor != null ->
      Modifier.neoBrutalShadow(barStyle, offset = 2.dp, cornerRadius = barCorner)
    else -> Modifier
  }
  val shuffleBorder = when {
    barRetro != null -> BorderStroke(2.dp, barRetro.border)
    barDashed != null -> null
    barSig != null -> barSig.toBorderStroke(barBorderScale)
    barBorderScale > 0f -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f * barBorderScale))
    else -> null
  }
  val actionPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette()
  val playAllBorder = when {
    barRetro != null -> BorderStroke(2.dp, barRetro.border)
    barDashed != null -> null
    barSig != null -> barSig.toBorderStroke(barBorderScale)
    else -> actionPalette.border ?: BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
  }

  Row(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 4.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      modifier = Modifier
        .weight(1.15f)
        .then(if (hasBarShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
        .height(44.dp)
        .then(barShadowMod)
        .clip(barShape)
        .background(barRetro?.primary ?: barSig?.primary ?: MaterialTheme.colorScheme.primary, barShape)
        .then(Modifier.softClayHighlight(barStyle, cornerRadius = barSig?.controlCornerRadius ?: 0.dp))
        .then(
          when {
            barDashed != null -> Modifier.voidDashedBorder(
              enabled = true,
              color = Color.White.copy(alpha = 0.72f),
              cornerRadius = barCorner,
              strokeWidth = barDashed.borderWidth,
            )
            shuffleBorder != null -> Modifier.border(shuffleBorder, barShape)
            else -> Modifier
          },
        )
        .clickable { onShuffleAll() }
        .padding(horizontal = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      val shuffleInk = barRetro?.onPrimary ?: barSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Shuffle,
          contentDescription = null,
          tint = shuffleInk,
          modifier = Modifier.size(18.dp),
        )
        Text(
          text = "Shuffle ($totalCount)",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = shuffleInk,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .then(if (hasBarShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
        .height(44.dp)
        .then(barShadowMod)
        .clip(barShape)
        .background(barRetro?.surface ?: barSig?.surface ?: actionPalette.containerColor, barShape)
        .then(Modifier.softClayHighlight(barStyle, cornerRadius = barSig?.controlCornerRadius ?: 0.dp))
        .then(
          when {
            barDashed != null -> Modifier.voidDashedBorder(
              enabled = true,
              color = barDashed.border.copy(
                alpha = if (barDashed.borderRespectsScale) (barDashed.border.alpha * barBorderScale).coerceIn(0f, 1f) else barDashed.border.alpha,
              ),
              cornerRadius = barCorner,
              strokeWidth = barDashed.borderWidth,
            )
            playAllBorder != null -> Modifier.border(playAllBorder, barShape)
            else -> Modifier
          },
        )
        .clickable { onPlayAll() }
        .padding(horizontal = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      val playAllInk = barRetro?.ink ?: barSig?.ink ?: actionPalette.titleColor
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PlayArrow,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
          tint = barRetro?.ink ?: barSig?.primary ?: MaterialTheme.colorScheme.primary,
        )
        Text(
          text = "Play All",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = playAllInk,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun SongsTabContent(
  songs: List<MusicSong>,
  viewMode: MusicViewMode,
  recentlyPlayedFilePath: String?,
  isPlaybackActive: Boolean = false,
  coverArtSizeDp: Int = 48,
  gridCoverArtSizeDp: Int = 145,
  onSongClick: (MusicSong) -> Unit,
  onSongLongClick: (MusicSong) -> Unit,
  selectionManager: app.video.player.ui.browser.selection.SelectionManager<MusicSong, Long>,
  listState: LazyListState = rememberLazyListState(),
  gridState: LazyGridState = rememberLazyGridState(),
  favoritePaths: Set<String> = emptySet(),
  onToggleFavorite: ((MusicSong) -> Unit)? = null,
  emptyText: String = "No songs found",
  onSongsChanged: () -> Unit,
  onShuffleAll: (() -> Unit)? = null,
  onPlayAll: (() -> Unit)? = null,
  showHeroCarousel: Boolean = true,
) {
  if (songs.isEmpty()) {
    EmptyMusicState(text = emptyText)
    return
  }

  // The recently-played row is written once when a song is tapped and never advances with the
  // queue, so follow the live session item and keep it only as a fallback.
  val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()
  val playingUri = sessionState.currentItem?.originalUri

  fun MusicSong.isNowPlaying(): Boolean =
    when {
      !isPlaybackActive -> false
      playingUri != null -> uri.toString() == playingUri || path == playingUri
      else -> recentlyPlayedFilePath != null && path == recentlyPlayedFilePath
    }

  val gridColumns by remember(gridState) {
    derivedStateOf { gridState.layoutInfo.maxSpan.coerceAtLeast(1) }
  }
  val navBarHeight = LocalNavigationBarHeight.current
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  val audioPreferences = koinInject<AudioPreferences>()
  val indicatorStyle by audioPreferences.musicPlayingIndicatorStyle.collectAsState()
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  val isSessionPlaying = paused != true
  Box(modifier = Modifier.fillMaxSize()) {
    if (viewMode == MusicViewMode.GRID) {
      LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = gridCoverArtSizeDp.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 8.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
        horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap)
      ) {
        if (showHeroCarousel && songs.size >= 3) {
          item(span = { GridItemSpan(maxLineSpan) }, key = "hero_carousel") {
            MusicHeroCarousel(songs = songs, onSongClick = onSongClick, modifier = Modifier.padding(bottom = 6.dp))
          }
        }
        if (onShuffleAll != null && onPlayAll != null && songs.isNotEmpty() && !selectionManager.isInSelectionMode) {
          item(span = { GridItemSpan(maxLineSpan) }, key = "quick_actions_bar") {
            MusicQuickActionBar(totalCount = songs.size, onShuffleAll = onShuffleAll, onPlayAll = onPlayAll, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
          }
        }
        items(count = songs.size, key = { index -> songs[index].id }, contentType = { "song_grid_card" }) { index ->
          val song = songs[index]
          SongGridCard(
            song = song,
            modifier = mediaItemMotion(),
            isSelected = selectionManager.isSelected(song),
            selectionNeighbors = mediaSelectionNeighbors(index, songs.size, gridColumns) { neighbor ->
              selectionManager.isSelected(songs[neighbor])
            },
            isPlaying = song.isNowPlaying(),
            isPlaybackActive = isSessionPlaying,
            indicatorStyle = indicatorStyle,
            isFavorite = song.path in favoritePaths,
            onFavoriteClick = onToggleFavorite?.let { action -> { action(song) } },
            onClick = { onSongClick(song) },
            onLongClick = { onSongLongClick(song) }
          )
        }
      }
    } else {
      // Built off the main thread: converting a whole library in composition stalled a frame each
      // time the list was published, which happens twice during a scan.
      val swipeVideos by produceState(initialValue = emptyList<Video>(), songs) {
        value = withContext(Dispatchers.Default) { songs.map { it.toVideo() } }
      }
      val swipePlaybackInfo = rememberSwipePlaybackInfo(swipeVideos)
      val swipeActions = rememberVideoSwipeActions(audioOnly = true, onChanged = onSongsChanged)
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 4.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap)
      ) {
        if (showHeroCarousel && songs.size >= 3) {
          item(key = "hero_carousel") {
            MusicHeroCarousel(songs = songs, onSongClick = onSongClick, modifier = Modifier.padding(bottom = 6.dp))
          }
        }
        if (onShuffleAll != null && onPlayAll != null && songs.isNotEmpty() && !selectionManager.isInSelectionMode) {
          item(key = "quick_actions_bar") {
            MusicQuickActionBar(totalCount = songs.size, onShuffleAll = onShuffleAll, onPlayAll = onPlayAll, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
          }
        }
        items(count = songs.size, key = { index -> songs[index].id }, contentType = { "song_list_row" }) { index ->
          val song = songs[index]
          val video = remember(song) { song.toVideo() }
          val isWatched = swipePlaybackInfo[song.path]?.isWatched ?: false
          SongListItem(
            song = song,
            modifier = mediaItemMotion(),
            isSelected = selectionManager.isSelected(song),
            selectionNeighbors = mediaSelectionNeighbors(index, songs.size, 1) { neighbor ->
              selectionManager.isSelected(songs[neighbor])
            },
            isPlaying = song.isNowPlaying(),
            coverArtSizeDp = coverArtSizeDp,
            isFavorite = song.path in favoritePaths,
            onFavoriteClick = onToggleFavorite?.let { action -> { action(song) } },
            onClick = { onSongClick(song) },
            onLongClick = { onSongLongClick(song) },
            isWatched = isWatched,
            onSwipeAction = if (selectionManager.isInSelectionMode || !song.path.startsWith('/')) null else {
              action -> swipeActions.video(video, isWatched, action)
            },
          )
        }
      }
    }

    MusicTabScrollBar(
      viewMode = viewMode,
      listState = listState,
      gridState = gridState,
      bottomPadding = navBarHeight,
      dragLabelProvider = { index -> fastScrollGlyph(songs.getOrNull(index)?.title) },
      modifier = Modifier.align(Alignment.CenterEnd),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongGridCard(
  song: MusicSong,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  isPlaying: Boolean = false,
  isPlaybackActive: Boolean = false,
  indicatorStyle: MusicPlayingIndicatorStyle = MusicPlayingIndicatorStyle.FrostedPill,
  isFavorite: Boolean = false,
  onFavoriteClick: (() -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedShape = rememberMediaSelectionShape(
    selected = isSelected,
    grid = true,
    neighbors = selectionNeighbors,
  )
  val cardPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette(isPlaying = isPlaying)
  val selectionColor = animatedSelectionColor(
    selected = isSelected,
    unselectedColor = cardPalette.containerColor,
  )
  val reduceMotion = AppMotion.shouldReduceMotion()
  val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  Card(
    modifier = modifier
      .fillMaxWidth()
      .appPressFeedback(interactionSource, reduceMotion = reduceMotion, pressedScale = 0.96f)
      .clip(selectedShape)
      .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
      .tvContextMenu(onLongClick)
      .semantics { selected = isSelected }
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick, interactionSource = interactionSource),
    shape = selectedShape,
    border = if (isSelected) null else cardPalette.border,
    colors = CardDefaults.cardColors(
      containerColor = selectionColor
    )
  ) {
    Column(
      modifier = Modifier.fillMaxWidth()
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
      ) {
        LocalAlbumArtImage(
          uri = song.albumArtUri,
          audioSong = song,
          contentDescription = null,
          modifier = Modifier.fillMaxSize()
        )
        val audioFormatBadge = remember(song.path) {
          val ext = song.path.substringAfterLast('.', "").uppercase()
          when (ext) {
            "FLAC", "WAV", "ALAC" -> "FLAC"
            "OPUS", "OGG" -> "OPUS"
            "M4A", "AAC" -> "AAC"
            "MP3" -> "320K"
            else -> ext.takeIf { it.length in 2..4 }
          }
        }
        if (audioFormatBadge != null) {
          Surface(
            shape = RoundedCornerShape(4.dp),
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(4.dp),
          ) {
            Text(
              text = audioFormatBadge,
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color.White.copy(alpha = 0.9f),
              modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
            )
          }
        }
        if (isPlaying && !isSelected) {
          MusicPlayingArtworkIndicator(
            style = indicatorStyle,
            isPlaybackActive = isPlaybackActive,
          )
        }
        SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))
        if (onFavoriteClick != null) {
          val favTitle =
            stringResource(
              if (isFavorite) R.string.generic_remove_from_favorites else R.string.notification_add_to_favorites,
            )
          AppTooltipIconButton(
            tooltipTitle = favTitle,
            tooltipDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
            onClick = onFavoriteClick,
            boxModifier = Modifier.align(Alignment.TopStart),
            modifier = Modifier
              .padding(4.dp)
              .size(28.dp),
          ) {
            Icon(
              imageVector = if (isFavorite) Icons.RoundedFilled.Favorite else Icons.RoundedFilled.FavoriteBorder,
              contentDescription = stringResource(
                if (isFavorite) R.string.generic_remove_from_favorites else R.string.notification_add_to_favorites,
              ),
              tint = if (isFavorite) MaterialTheme.colorScheme.error else Color.White.copy(alpha = 0.85f),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.Start
      ) {
        Text(
          text = song.title,
          style = MaterialTheme.typography.bodyLarge.copy(
            fontWeight = if (isPlaying) FontWeight.ExtraBold else FontWeight.Bold
          ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = cardPalette.titleColor,
          textAlign = TextAlign.Start,
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          text = song.artist,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = cardPalette.subtitleColor,
          textAlign = TextAlign.Start,
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          text = DateUtils.formatElapsedTime(song.durationMs / 1000),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          textAlign = TextAlign.Start,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun SongListItem(
  song: MusicSong,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  isPlaying: Boolean = false,
  coverArtSizeDp: Int = 48,
  isFavorite: Boolean = false,
  onFavoriteClick: (() -> Unit)? = null,
  onClick: () -> Unit,
  onLongClick: (() -> Unit)? = null,
  isWatched: Boolean? = null,
  onSwipeAction: ((VideoSwipeAction) -> Unit)? = null,
  showFormatBadge: Boolean = true,
  modifier: Modifier = Modifier,
) {
  SharedMusicTrackListItem(
    title = song.title,
    modifier = modifier,
    subtitle = song.artist,
    albumArtUri = song.albumArtUri,
    audioSong = song,
    durationSeconds = song.durationMs / 1000,
    isPlaying = isPlaying,
    isSelected = isSelected,
    selectionNeighbors = selectionNeighbors,
    coverArtSizeDp = coverArtSizeDp,
    isFavorite = isFavorite,
    onFavoriteClick = onFavoriteClick,
    onClick = onClick,
    onLongClick = onLongClick,
    swipeIdentity = song.path,
    isWatched = isWatched,
    onSwipeAction = onSwipeAction,
    showFormatBadge = showFormatBadge,
  )
}

@Composable
internal fun AlbumsTabContent(
  albums: List<MusicAlbum>,
  viewMode: MusicViewMode,
  coverArtSizeDp: Int = 48,
  gridCoverArtSizeDp: Int = 145,
  onAlbumClick: (MusicAlbum) -> Unit,
  onAlbumLongClick: (MusicAlbum) -> Unit,
  selectionManager: app.video.player.ui.browser.selection.SelectionManager<MusicAlbum, Long>,
  listState: LazyListState = rememberLazyListState(),
  gridState: LazyGridState = rememberLazyGridState(),
) {
  if (albums.isEmpty()) {
    EmptyMusicState(text = "No albums found")
    return
  }

  val gridColumns by remember(gridState) {
    derivedStateOf { gridState.layoutInfo.maxSpan.coerceAtLeast(1) }
  }
  val navBarHeight = LocalNavigationBarHeight.current
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  Box(modifier = Modifier.fillMaxSize()) {
    if (viewMode == MusicViewMode.GRID) {
      LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = gridCoverArtSizeDp.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 8.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
        horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap)
      ) {
        items(count = albums.size, key = { index -> albums[index].id }, contentType = { "album_grid_card" }) { index ->
          val album = albums[index]
          AlbumGridCard(
            album = album,
            modifier = mediaItemMotion(),
            isSelected = selectionManager.isSelected(album),
            selectionNeighbors = mediaSelectionNeighbors(index, albums.size, gridColumns) { neighbor ->
              selectionManager.isSelected(albums[neighbor])
            },
            onClick = { onAlbumClick(album) },
            onLongClick = { onAlbumLongClick(album) }
          )
        }
      }
    } else {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 4.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap)
      ) {
        items(count = albums.size, key = { index -> albums[index].id }, contentType = { "album_list_row" }) { index ->
          val album = albums[index]
          AlbumListCard(
            album = album,
            modifier = mediaItemMotion(),
            isSelected = selectionManager.isSelected(album),
            selectionNeighbors = mediaSelectionNeighbors(index, albums.size, 1) { neighbor ->
              selectionManager.isSelected(albums[neighbor])
            },
            coverArtSizeDp = coverArtSizeDp,
            onClick = { onAlbumClick(album) },
            onLongClick = { onAlbumLongClick(album) }
          )
        }
      }
    }

    MusicTabScrollBar(
      viewMode = viewMode,
      listState = listState,
      gridState = gridState,
      bottomPadding = navBarHeight,
      dragLabelProvider = { index -> fastScrollGlyph(albums.getOrNull(index)?.title) },
      modifier = Modifier.align(Alignment.CenterEnd),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumGridCard(
  album: MusicAlbum,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedShape = rememberMediaSelectionShape(
    selected = isSelected,
    grid = true,
    neighbors = selectionNeighbors,
  )
  val cardPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  Card(
    modifier = modifier
      .fillMaxWidth()
      .appPressFeedback(interactionSource, reduceMotion = reduceMotion, pressedScale = 0.96f)
      .clip(selectedShape)
      .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
      .tvContextMenu(onLongClick)
      .semantics { selected = isSelected }
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick, interactionSource = interactionSource),
    shape = selectedShape,
    border = if (isSelected) null else cardPalette.border,
    colors = CardDefaults.cardColors(
      containerColor = animatedSelectionColor(isSelected, unselectedColor = cardPalette.containerColor)
    )
  ) {
    Column(
      modifier = Modifier.fillMaxWidth()
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .aspectRatio(1f)
          .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
      ) {
        LocalAlbumArtImage(
          uri = album.albumArtUri,
          audioSong = album.artworkSong,
          contentDescription = null,
          modifier = Modifier.fillMaxSize()
        )
        if (album.songCount > 0) {
          Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.65f),
            modifier = Modifier
              .align(Alignment.BottomEnd)
              .padding(6.dp),
          ) {
            Text(
              text = if (album.songCount > 1) "${album.songCount} tracks" else "1 track",
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = Color.White.copy(alpha = 0.9f),
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))
      }

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.Start
      ) {
        Text(
          text = album.title,
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = cardPalette.titleColor,
          textAlign = TextAlign.Start,
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          text = album.artist,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = cardPalette.subtitleColor,
          textAlign = TextAlign.Start,
          modifier = Modifier.fillMaxWidth()
        )
        Text(
          text = "${album.songCount} songs",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
          textAlign = TextAlign.Start,
          modifier = Modifier.fillMaxWidth()
        )
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumListCard(
  album: MusicAlbum,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  coverArtSizeDp: Int = 48,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedShape = rememberMediaSelectionShape(
    selected = isSelected,
    grid = false,
    neighbors = selectionNeighbors,
  )
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 0.dp)
      .clip(selectedShape)
      .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
      .tvContextMenu(onLongClick)
      .semantics { selected = isSelected }
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick),
    shape = selectedShape,
    color = animatedSelectionColor(isSelected)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      Box(
        modifier = Modifier
          .size(coverArtSizeDp.dp)
          .clip(AppShapeScale.medium)
          .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
      ) {
        LocalAlbumArtImage(
          uri = album.albumArtUri,
          audioSong = album.artworkSong,
          contentDescription = null,
          modifier = Modifier.fillMaxSize()
        )
        SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(4.dp))
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = album.title,
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = album.artist,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }

      Text(
        text = "${album.songCount} songs",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
      )
    }
  }
}

@Composable
internal fun ArtistsTabContent(
  artists: List<MusicArtist>,
  viewMode: MusicViewMode,
  coverArtSizeDp: Int = 48,
  gridCoverArtSizeDp: Int = 145,
  onArtistClick: (MusicArtist) -> Unit,
  onArtistLongClick: (MusicArtist) -> Unit,
  selectionManager: app.video.player.ui.browser.selection.SelectionManager<MusicArtist, Long>,
  listState: LazyListState = rememberLazyListState(),
  gridState: LazyGridState = rememberLazyGridState(),
) {
  if (artists.isEmpty()) {
    EmptyMusicState(text = "No artists found")
    return
  }

  val gridColumns by remember(gridState) {
    derivedStateOf { gridState.layoutInfo.maxSpan.coerceAtLeast(1) }
  }
  val navBarHeight = LocalNavigationBarHeight.current
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  Box(modifier = Modifier.fillMaxSize()) {
    if (viewMode == MusicViewMode.GRID) {
      LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = (gridCoverArtSizeDp * 1.1f).toInt().dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 8.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
        horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap)
      ) {
        items(count = artists.size, key = { index -> artists[index].id }, contentType = { "artist_grid_card" }) { index ->
          val artist = artists[index]
          ArtistGridCard(
            artist = artist,
            modifier = mediaItemMotion(),
            isSelected = selectionManager.isSelected(artist),
            selectionNeighbors = mediaSelectionNeighbors(index, artists.size, gridColumns) { neighbor ->
              selectionManager.isSelected(artists[neighbor])
            },
            onClick = { onArtistClick(artist) },
            onLongClick = { onArtistLongClick(artist) }
          )
        }
      }
    } else {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 4.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap)
      ) {
        items(count = artists.size, key = { index -> artists[index].id }, contentType = { "artist_list_row" }) { index ->
          val artist = artists[index]
          ArtistListCard(
            artist = artist,
            modifier = mediaItemMotion(),
            isSelected = selectionManager.isSelected(artist),
            selectionNeighbors = mediaSelectionNeighbors(index, artists.size, 1) { neighbor ->
              selectionManager.isSelected(artists[neighbor])
            },
            coverArtSizeDp = coverArtSizeDp,
            onClick = { onArtistClick(artist) },
            onLongClick = { onArtistLongClick(artist) }
          )
        }
      }
    }

    MusicTabScrollBar(
      viewMode = viewMode,
      listState = listState,
      gridState = gridState,
      bottomPadding = navBarHeight,
      dragLabelProvider = { index -> fastScrollGlyph(artists.getOrNull(index)?.name) },
      modifier = Modifier.align(Alignment.CenterEnd),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistGridCard(
  artist: MusicArtist,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedShape = rememberMediaSelectionShape(
    selected = isSelected,
    grid = true,
    neighbors = selectionNeighbors,
  )
  val cardPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
  Card(
    modifier = modifier
      .fillMaxWidth()
      .appPressFeedback(interactionSource, reduceMotion = reduceMotion, pressedScale = 0.96f)
      .clip(selectedShape)
      .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
      .tvContextMenu(onLongClick)
      .semantics { selected = isSelected }
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick, interactionSource = interactionSource),
    shape = selectedShape,
    border = if (isSelected) null else cardPalette.border,
    colors = CardDefaults.cardColors(
      containerColor = animatedSelectionColor(isSelected, unselectedColor = cardPalette.containerColor)
    )
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Box(
        modifier = Modifier.size(124.dp),
        contentAlignment = Alignment.Center
      ) {
        ArtistAvatarImage(
          artistName = artist.name,
          modifier = Modifier.fillMaxSize(),
          iconSize = 56.dp
        )
        SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))
      }

      Spacer(modifier = Modifier.height(8.dp))

      Text(
        text = artist.name,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        color = cardPalette.titleColor,
        modifier = Modifier.fillMaxWidth()
      )
      Text(
        text = "${artist.songCount} songs",
        style = MaterialTheme.typography.labelSmall,
        color = cardPalette.subtitleColor,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
      )
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ArtistListCard(
  artist: MusicArtist,
  isSelected: Boolean = false,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  coverArtSizeDp: Int = 48,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedShape = rememberMediaSelectionShape(
    selected = isSelected,
    grid = false,
    neighbors = selectionNeighbors,
  )
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 0.dp)
      .clip(selectedShape)
      .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
      .tvContextMenu(onLongClick)
      .semantics { selected = isSelected }
      .mediaCardClickable(onClick = onClick, onLongClick = onLongClick),
    shape = selectedShape,
    color = animatedSelectionColor(isSelected)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      val avatarSize = (coverArtSizeDp * 1.3f).toInt().coerceAtLeast(48).dp
      Box(
        modifier = Modifier.size(avatarSize),
        contentAlignment = Alignment.Center
      ) {
        ArtistAvatarImage(
          artistName = artist.name,
          modifier = Modifier.fillMaxSize()
        )
        SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(4.dp))
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = artist.name,
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          color = MaterialTheme.colorScheme.onSurface
        )
        Text(
          text = "${artist.songCount} songs • ${artist.albumCount} albums",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
}

@Composable
private fun PlaylistArtCollage(
  artworkSongs: List<MusicSong>,
  isFavorites: Boolean = false,
  modifier: Modifier = Modifier
) {
  val collageSongs = remember(artworkSongs) { artworkSongs.take(4) }
  Box(
    modifier = modifier
      .aspectRatio(1f)
      .clip(AppShapeScale.medium)
      .background(MaterialTheme.colorScheme.surfaceVariant),
    contentAlignment = Alignment.Center
  ) {
    when (collageSongs.size) {
      0 -> {
        Icon(
          imageVector = if (isFavorites) Icons.RoundedFilled.Favorite else Icons.RoundedFilled.QueueMusic,
          contentDescription = "Playlist",
          modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
          tint = if (isFavorites) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      1 -> {
        LocalAlbumArtImage(
          uri = collageSongs[0].albumArtUri,
          audioSong = collageSongs[0],
          contentDescription = null,
          modifier = Modifier
            .fillMaxSize()
            .padding(8.dp)
            .clip(CircleShape)
        )
      }
      2 -> {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
          horizontalAlignment = Alignment.CenterHorizontally
        ) {
          LocalAlbumArtImage(
            uri = collageSongs[0].albumArtUri,
            audioSong = collageSongs[0],
            contentDescription = null,
            modifier = Modifier
              .weight(1f)
              .aspectRatio(1f)
              .clip(CircleShape)
          )
          LocalAlbumArtImage(
            uri = collageSongs[1].albumArtUri,
            audioSong = collageSongs[1],
            contentDescription = null,
            modifier = Modifier
              .weight(1f)
              .aspectRatio(1f)
              .clip(CircleShape)
          )
        }
      }
      3 -> {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
          contentAlignment = Alignment.Center
        ) {
          Layout(
            content = {
              collageSongs.forEach { song ->
                LocalAlbumArtImage(
                  uri = song.albumArtUri,
                  audioSong = song,
                  contentDescription = null,
                  modifier = Modifier.clip(CircleShape)
                )
              }
            },
            modifier = Modifier.fillMaxSize()
          ) { measurables, constraints ->
            val separation = 2.dp.toPx()
            val itemSize = floor((constraints.maxWidth * 2f / (2f + sqrt(3f))) - separation).toInt()

            val placeables = measurables.map {
              it.measure(
                constraints.copy(
                  minWidth = itemSize, maxWidth = itemSize,
                  minHeight = itemSize, maxHeight = itemSize
                )
              )
            }

            val L = itemSize + separation
            val h = L * sqrt(3f) / 2f

            val collageHeight = h + itemSize
            val collageWidth = L + itemSize

            val offsetX = ((constraints.maxWidth - collageWidth) / 2f).toInt()
            val offsetY = ((constraints.maxHeight - collageHeight) / 2f).toInt()

            layout(constraints.maxWidth, constraints.maxHeight) {
              placeables.getOrNull(0)?.placeRelative(
                x = (offsetX + (collageWidth - itemSize) / 2f).toInt(),
                y = offsetY
              )
              placeables.getOrNull(1)?.placeRelative(
                x = offsetX,
                y = (offsetY + h).toInt()
              )
              placeables.getOrNull(2)?.placeRelative(
                x = (offsetX + L).toInt(),
                y = (offsetY + h).toInt()
              )
            }
          }
        }
      }
      else -> {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            LocalAlbumArtImage(
              uri = collageSongs.getOrNull(0)?.albumArtUri,
              audioSong = collageSongs.getOrNull(0),
              contentDescription = null,
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1f)
                .clip(CircleShape)
            )
            LocalAlbumArtImage(
              uri = collageSongs.getOrNull(1)?.albumArtUri,
              audioSong = collageSongs.getOrNull(1),
              contentDescription = null,
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1f)
                .clip(CircleShape)
            )
          }
          Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            LocalAlbumArtImage(
              uri = collageSongs.getOrNull(2)?.albumArtUri,
              audioSong = collageSongs.getOrNull(2),
              contentDescription = null,
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1f)
                .clip(CircleShape)
            )
            LocalAlbumArtImage(
              uri = collageSongs.getOrNull(3)?.albumArtUri,
              audioSong = collageSongs.getOrNull(3),
              contentDescription = null,
              modifier = Modifier
                .weight(1f)
                .aspectRatio(1f)
                .clip(CircleShape)
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MusicPlaylistCard(
  playlist: PlaylistEntity,
  itemCount: Int,
  artworkSongs: List<MusicSong>,
  isSelected: Boolean,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
  isGridMode: Boolean,
  coverArtSizeDp: Dp = 52.dp,
  onClick: () -> Unit,
  onLongClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedShape = rememberMediaSelectionShape(
    selected = isSelected,
    grid = isGridMode,
    neighbors = selectionNeighbors,
  )
  val isFavorites = playlist.name.equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true)
  if (isGridMode) {
    val playlistCardPalette = app.video.player.ui.liquidglass.rememberUnifiedMediaCardPalette()
    Card(
      modifier = modifier
        .fillMaxWidth()
        .clip(selectedShape)
        .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
        .tvContextMenu(onLongClick)
        .semantics { selected = isSelected }
        .mediaCardClickable(onClick = onClick, onLongClick = onLongClick),
      shape = selectedShape,
      border = if (isSelected) null else playlistCardPalette.border,
      colors = CardDefaults.cardColors(
        containerColor = animatedSelectionColor(isSelected, unselectedColor = playlistCardPalette.containerColor)
      )
    ) {
      Column(
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(modifier = Modifier.fillMaxWidth()) {
          PlaylistArtCollage(
            artworkSongs = artworkSongs,
            isFavorites = isFavorites,
            modifier = Modifier.fillMaxWidth()
          )
          SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }

        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = playlistCardPalette.titleColor
          )
          Text(
            text = if (itemCount == 1) "1 song" else "$itemCount songs",
            style = MaterialTheme.typography.bodySmall,
            color = playlistCardPalette.subtitleColor
          )
        }
      }
    }
  } else {
    Surface(
      modifier = modifier
        .fillMaxWidth()
        .padding(horizontal = 0.dp)
        .clip(selectedShape)
        .tvFocusHighlight(selectedShape, focusedScale = 1.03f)
        .tvContextMenu(onLongClick)
        .semantics { selected = isSelected }
        .mediaCardClickable(onClick = onClick, onLongClick = onLongClick),
        shape = selectedShape,
        color = animatedSelectionColor(isSelected)
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(modifier = Modifier.size(coverArtSizeDp)) {
          PlaylistArtCollage(
            artworkSongs = artworkSongs,
            isFavorites = isFavorites,
            modifier = Modifier.fillMaxSize()
          )
          SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(4.dp))
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurface
          )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
          text = if (itemCount == 1) "1 song" else "$itemCount songs",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary
        )
      }
    }
  }
}

@Composable
private fun PlaylistsTabContent(
  playlists: List<PlaylistEntity>,
  songs: List<MusicSong>,
  viewMode: MusicViewMode,
  coverArtSizeDp: Dp = 52.dp,
  gridCoverArtSizeDp: Int = 145,
  onSmartPlaylistClick: (SmartPlaylistKind) -> Unit,
  onPlaylistClick: (PlaylistEntity) -> Unit,
  onPlaylistLongClick: (PlaylistEntity) -> Unit,
  selectionManager: app.video.player.ui.browser.selection.SelectionManager<PlaylistEntity, Long>,
  listState: LazyListState = rememberLazyListState(),
  gridState: LazyGridState = rememberLazyGridState(),
) {
  val playlistRepository: PlaylistRepository = koinInject()
  val playStats by SongPlayCountTracker.stats.collectAsState()
  val smartCounts = remember(songs, playStats) {
    SmartPlaylistKind.entries.associateWith { kind ->
      resolveSmartPlaylistSongs(kind, songs, playStats).size
    }
  }

  val playlistDetails by produceState<Map<Int, Pair<Int, List<MusicSong>>>>(initialValue = emptyMap(), playlists, songs) {
    value = withContext(Dispatchers.IO) {
      playlists.associate { playlist ->
        val items = playlistRepository.getPlaylistItems(playlist.id)
        val artworkSongs = items.take(4).mapNotNull { item ->
          songs.firstOrNull { it.path == item.filePath || it.uri.toString() == item.filePath }
        }
        playlist.id to Pair(items.size, artworkSongs)
      }
    }
  }

  val gridColumns by remember(gridState) {
    derivedStateOf { gridState.layoutInfo.maxSpan.coerceAtLeast(1) }
  }
  val navBarHeight = LocalNavigationBarHeight.current
  val topBarPadding = LocalBrowserTopBarContentPadding.current
  Box(modifier = Modifier.fillMaxSize()) {
    if (viewMode == MusicViewMode.GRID) {
      LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = gridCoverArtSizeDp.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 8.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
        horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap)
      ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "smart_playlists_section") {
          SmartPlaylistsRow(
            smartCounts = smartCounts,
            onSmartPlaylistClick = onSmartPlaylistClick,
          )
        }
        item(span = { GridItemSpan(maxLineSpan) }, key = "playlists_count_header") {
          Text(
            text = if (playlists.isEmpty()) "User Playlists (None yet)" else "${playlists.size} Playlists",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        items(count = playlists.size, key = { index -> playlists[index].id }, contentType = { "playlist_grid_card" }) { index ->
          val playlist = playlists[index]
          val details = playlistDetails[playlist.id]
          val itemCount = details?.first ?: 0
          val artworkSongs = details?.second ?: emptyList()
          MusicPlaylistCard(
            playlist = playlist,
            modifier = mediaItemMotion(),
            itemCount = itemCount,
            artworkSongs = artworkSongs,
            isSelected = selectionManager.isSelected(playlist),
            selectionNeighbors = mediaSelectionNeighbors(index, playlists.size, gridColumns) { neighbor ->
              selectionManager.isSelected(playlists[neighbor])
            },
            isGridMode = true,
            onClick = { onPlaylistClick(playlist) },
            onLongClick = { onPlaylistLongClick(playlist) }
          )
        }
      }
    } else {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 8.dp, top = topBarPadding + 4.dp, end = 8.dp, bottom = navBarHeight + 8.dp),
        verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap)
      ) {
        item(key = "smart_playlists_section") {
          SmartPlaylistsRow(
            smartCounts = smartCounts,
            onSmartPlaylistClick = onSmartPlaylistClick,
          )
        }
        item(key = "playlists_count_header") {
          Text(
            text = if (playlists.isEmpty()) "User Playlists (None yet)" else "${playlists.size} Playlists",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
          )
        }
        items(count = playlists.size, key = { index -> playlists[index].id }, contentType = { "playlist_list_row" }) { index ->
          val playlist = playlists[index]
          val details = playlistDetails[playlist.id]
          val itemCount = details?.first ?: 0
          val artworkSongs = details?.second ?: emptyList()
          MusicPlaylistCard(
            playlist = playlist,
            modifier = mediaItemMotion(),
            itemCount = itemCount,
            artworkSongs = artworkSongs,
            isSelected = selectionManager.isSelected(playlist),
            selectionNeighbors = mediaSelectionNeighbors(index, playlists.size, 1) { neighbor ->
              selectionManager.isSelected(playlists[neighbor])
            },
            isGridMode = false,
            coverArtSizeDp = coverArtSizeDp,
            onClick = { onPlaylistClick(playlist) },
            onLongClick = { onPlaylistLongClick(playlist) }
          )
        }
      }
    }

    MusicTabScrollBar(
      viewMode = viewMode,
      listState = listState,
      gridState = gridState,
      bottomPadding = navBarHeight,
      dragLabelProvider = { index -> fastScrollGlyph(playlists.getOrNull(index)?.name) },
      modifier = Modifier.align(Alignment.CenterEnd),
    )
  }
}

@Composable
private fun SmartPlaylistsRow(
  smartCounts: Map<SmartPlaylistKind, Int>,
  onSmartPlaylistClick: (SmartPlaylistKind) -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "Smart Playlists",
      style = MaterialTheme.typography.labelLarge,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.padding(horizontal = 8.dp),
    )
    androidx.compose.foundation.lazy.LazyRow(
      contentPadding = PaddingValues(horizontal = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      items(SmartPlaylistKind.entries.size) { index ->
        val kind = SmartPlaylistKind.entries[index]
        val count = smartCounts[kind] ?: 0
        val icon =
          when (kind) {
            SmartPlaylistKind.MOST_PLAYED -> Icons.RoundedFilled.AutoAwesome
            SmartPlaylistKind.RECENTLY_ADDED -> Icons.RoundedFilled.NewReleases
            SmartPlaylistKind.NEVER_PLAYED -> Icons.RoundedFilled.Explore
            SmartPlaylistKind.LOSSLESS -> Icons.RoundedFilled.Audiotrack
          }
        Surface(
          onClick = { onSmartPlaylistClick(kind) },
          shape = AppShapeScale.medium,
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = app.video.player.ui.liquidglass.rememberSurfaceBorderScale().let { s ->
            if (s > 0f) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f * s)) else null
          },
          modifier = Modifier.width(156.dp),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
              )
            }
            Text(
              text = kind.title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = kind.subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SmartPlaylistDetailSheet(
  kind: SmartPlaylistKind,
  songs: List<MusicSong>,
  recentlyPlayedFilePath: String?,
  isPlaybackActive: Boolean,
  onDismiss: () -> Unit,
  onSongClick: (MusicSong) -> Unit,
  onSongLongClick: (MusicSong) -> Unit,
  onPlayAll: () -> Unit,
  onShuffleAll: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = kind.title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
          )
          Text(
            text = kind.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = "${songs.size} Tracks",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          androidx.compose.material3.OutlinedButton(onClick = onShuffleAll, enabled = songs.isNotEmpty()) {
            Icon(imageVector = Icons.RoundedFilled.Shuffle, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Shuffle")
          }
          Button(onClick = onPlayAll, enabled = songs.isNotEmpty()) {
            Icon(imageVector = Icons.RoundedFilled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Play")
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      if (songs.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = "No matching tracks yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()
        val playingUri = sessionState.currentItem?.originalUri
        LazyColumn(
          modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          items(songs.size, key = { idx -> songs[idx].id }, contentType = { "smart_playlist_song_row" }) { idx ->
            val song = songs[idx]
            val isCurrent = when {
              !isPlaybackActive -> false
              playingUri != null -> song.uri.toString() == playingUri || song.path == playingUri
              else -> recentlyPlayedFilePath != null && song.path == recentlyPlayedFilePath
            }
            SongListItem(
              song = song,
              isPlaying = isCurrent,
              onClick = { onSongClick(song) },
              onLongClick = { onSongLongClick(song) },
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlbumDetailSheet(
  album: MusicAlbum,
  songs: List<MusicSong>,
  recentlyPlayedFilePath: String?,
  isPlaybackActive: Boolean = false,
  onDismiss: () -> Unit,
  onSongClick: (MusicSong) -> Unit,
  onSongLongClick: (MusicSong) -> Unit,
  onPlayAlbum: () -> Unit
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      )
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Box(
          modifier = Modifier
            .size(64.dp)
            .clip(AppShapeScale.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant),
          contentAlignment = Alignment.Center
        ) {
          LocalAlbumArtImage(
            uri = album.albumArtUri,
            audioSong = album.artworkSong,
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
          )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = album.title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
          )
          Text(
            text = album.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          Text(
            text = "${songs.size} Tracks",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
          )
        }

        Button(onClick = onPlayAlbum) {
          Icon(imageVector = Icons.RoundedFilled.PlayArrow, contentDescription = null)
          Spacer(modifier = Modifier.width(4.dp))
          Text("Play")
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()
      val playingUri = sessionState.currentItem?.originalUri

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .height(350.dp)
      ) {
        items(songs, key = { it.id }, contentType = { "detail_song_row" }) { song ->
          val isPlaying = when {
            !isPlaybackActive -> false
            playingUri != null -> song.uri.toString() == playingUri || song.path == playingUri
            else -> recentlyPlayedFilePath != null && song.path == recentlyPlayedFilePath
          }
          SongListItem(
            song = song,
            isPlaying = isPlaying,
            onClick = { onSongClick(song) },
            onLongClick = { onSongLongClick(song) },
            modifier = mediaItemMotion(),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArtistDetailSheet(
  artist: MusicArtist,
  songs: List<MusicSong>,
  recentlyPlayedFilePath: String?,
  isPlaybackActive: Boolean = false,
  onDismiss: () -> Unit,
  onSongClick: (MusicSong) -> Unit,
  onSongLongClick: (MusicSong) -> Unit,
  onPlayArtist: () -> Unit
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState =
      rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      )
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
      ) {
        ArtistAvatarImage(
          artistName = artist.name,
          modifier = Modifier.size(64.dp),
          iconSize = 32.dp
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = artist.name,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
          )
          Text(
            text = "${songs.size} Songs",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        val detailBtnStyle = rememberSurfaceInterfaceStyle()
        val detailBtnRetro = detailBtnStyle.retroPaletteOrNull()
        val detailBtnSig = detailBtnStyle.signaturePaletteOrNull()
        val detailBtnDashed = detailBtnSig?.takeIf { it.useDashedBorders }
        val detailBtnBorderScale = rememberSurfaceBorderScale()
        val detailBtnCorner = when {
          detailBtnRetro != null -> 0.dp
          detailBtnSig != null -> detailBtnSig.controlCornerRadius
          else -> 999.dp
        }
        val detailBtnShape = when {
          detailBtnRetro != null -> RoundedCornerShape(0.dp)
          detailBtnSig != null -> RoundedCornerShape(detailBtnCorner)
          else -> CircleShape
        }
        val detailHasShadow = detailBtnRetro != null || detailBtnSig?.hardShadowColor != null
        Box(
          modifier = Modifier
            .then(if (detailHasShadow) Modifier.padding(end = 2.dp, bottom = 2.dp) else Modifier)
            .height(38.dp)
            .then(
              when {
                detailBtnRetro != null -> Modifier.retroHardShadow(detailBtnStyle, offset = 2.dp)
                detailBtnSig?.hardShadowColor != null ->
                  Modifier.neoBrutalShadow(detailBtnStyle, offset = 2.dp, cornerRadius = detailBtnCorner)
                else -> Modifier
              },
            )
            .clip(detailBtnShape)
            .background(detailBtnRetro?.primary ?: detailBtnSig?.primary ?: MaterialTheme.colorScheme.primary, detailBtnShape)
            .then(Modifier.softClayHighlight(detailBtnStyle, cornerRadius = detailBtnSig?.controlCornerRadius ?: 0.dp))
            .then(
              when {
                detailBtnRetro != null -> Modifier.border(2.dp, detailBtnRetro.border, detailBtnShape)
                detailBtnDashed != null -> Modifier.voidDashedBorder(
                  enabled = true,
                  color = Color.White.copy(alpha = 0.72f),
                  cornerRadius = detailBtnCorner,
                  strokeWidth = detailBtnDashed.borderWidth,
                )
                detailBtnSig != null ->
                  detailBtnSig.toBorderStroke(detailBtnBorderScale)?.let { Modifier.border(it, detailBtnShape) } ?: Modifier
                else -> Modifier
              },
            )
            .clickable { onPlayArtist() }
            .padding(horizontal = 15.dp),
          contentAlignment = Alignment.Center,
        ) {
          val detailInk = detailBtnRetro?.onPrimary ?: detailBtnSig?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.PlayArrow,
              contentDescription = null,
              tint = detailInk,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = "Play All",
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.Bold,
              color = detailInk,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(16.dp))

      val sessionState by PlaybackSession.state.collectAsStateWithLifecycle()
      val playingUri = sessionState.currentItem?.originalUri

      LazyColumn(
        modifier = Modifier
          .fillMaxWidth()
          .height(350.dp)
      ) {
        items(songs, key = { it.id }, contentType = { "detail_song_row" }) { song ->
          val isPlaying = when {
            !isPlaybackActive -> false
            playingUri != null -> song.uri.toString() == playingUri || song.path == playingUri
            else -> recentlyPlayedFilePath != null && song.path == recentlyPlayedFilePath
          }
          SongListItem(
            song = song,
            isPlaying = isPlaying,
            onClick = { onSongClick(song) },
            onLongClick = { onSongLongClick(song) },
            modifier = mediaItemMotion(),
          )
        }
      }
    }
  }
}

@Composable
private fun CreatePlaylistDialog(
  onDismiss: () -> Unit,
  onCreate: (String) -> Unit
) {
  var playlistName by remember { mutableStateOf("") }

  app.video.player.presentation.components.AppAlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Create Playlist") },
    text = {
      OutlinedTextField(
        value = playlistName,
        onValueChange = { playlistName = it },
        label = { Text("Playlist Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onCreate(playlistName) },
        enabled = playlistName.isNotBlank()
      ) {
        Text("Create")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    }
  )
}

@Composable
internal fun EmptyMusicState(text: String) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(32.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Icon(
        imageVector = Icons.RoundedFilled.Audiotrack,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.size(64.dp)
      )
      Spacer(modifier = Modifier.height(12.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
      )
    }
  }
}

@Composable
private fun EditSongTagsDialog(
  song: MusicSong,
  onDismiss: () -> Unit,
  onSaved: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var title by remember(song.id) { mutableStateOf(song.title) }
  var artist by remember(song.id) { mutableStateOf(song.artist) }
  var album by remember(song.id) { mutableStateOf(song.album) }
  var saving by remember { mutableStateOf(false) }

  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Edit Tags") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = artist,
          onValueChange = { artist = it },
          label = { Text("Artist") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = album,
          onValueChange = { album = it },
          label = { Text("Album") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      TextButton(
        enabled = !saving && title.isNotBlank(),
        onClick = {
          saving = true
          scope.launch {
            try {
              SongTagOverrides.set(context, song.path, title, artist, album)
              runCatching { updateSongMediaStoreTitle(context, song.uri, title) }
              Toast.makeText(context, "Tags updated", Toast.LENGTH_SHORT).show()
              onSaved()
            } finally {
              saving = false
            }
          }
        },
      ) {
        Text("Save")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Cancel")
      }
    },
  )
}

private suspend fun updateSongMediaStoreTitle(
  context: android.content.Context,
  uri: Uri,
  title: String,
): Boolean =
  withContext(Dispatchers.IO) {
    val values =
      android.content.ContentValues().apply {
        put(android.provider.MediaStore.Audio.Media.TITLE, title.trim())
      }
    context.contentResolver.update(uri, values, null, null) > 0
  }
