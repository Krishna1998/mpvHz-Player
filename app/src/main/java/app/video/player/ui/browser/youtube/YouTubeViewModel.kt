/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.youtube

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.video.player.data.youtube.MusicRecognitionResult
import app.video.player.data.youtube.RecognizedMusicTrack
import app.video.player.data.youtube.SponsorBlockRepository
import app.video.player.data.youtube.SponsorBlockSegmentDto
import app.video.player.data.youtube.YouTubeAuthHelper
import app.video.player.data.youtube.YouTubeBotCheckRequiredException
import app.video.player.data.youtube.YouTubeCaptionTrack
import app.video.player.data.youtube.YouTubeChannelContentMode
import app.video.player.data.youtube.YouTubeChannelSubscription
import app.video.player.data.youtube.YouTubeChapter
import app.video.player.data.youtube.YouTubeChapterParser
import app.video.player.data.youtube.YouTubeComment
import app.video.player.data.youtube.YouTubeDownloadHelper
import app.video.player.data.youtube.YouTubeFeedCategory
import app.video.player.data.youtube.YouTubeMusicChip
import app.video.player.data.youtube.YouTubeMusicCollection
import app.video.player.data.youtube.YouTubeMusicCollectionDetail
import app.video.player.data.youtube.YouTubeMusicFeedbackEntry
import app.video.player.data.youtube.YouTubeMusicFeedbackRating
import app.video.player.data.youtube.YouTubeMusicHomeData
import app.video.player.data.youtube.YouTubeMusicRecognizer
import app.video.player.data.youtube.YouTubeMusicSearchData
import app.video.player.data.youtube.YouTubeMusicSearchFilter
import app.video.player.data.youtube.YouTubeMusicShelf
import app.video.player.data.youtube.YouTubeMusicShelfItem
import app.video.player.data.youtube.YouTubePlaylist
import app.video.player.data.youtube.YouTubeQualityOption
import app.video.player.data.youtube.YouTubeQualityPicker
import app.video.player.data.youtube.YouTubeRepository
import app.video.player.data.youtube.YouTubeStreamProxy
import app.video.player.data.youtube.YouTubeStreamResult
import app.video.player.data.youtube.YouTubeTabConfig
import app.video.player.data.youtube.YouTubeTabStore
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.data.youtube.YouTubeWatchProgress
import app.video.player.domain.download.AppDownload
import app.video.player.domain.download.AppDownloadManager
import app.video.player.domain.playbackstate.repository.PlaybackStateRepository
import app.video.player.ui.player.PlaybackItem
import app.video.player.ui.player.PlaybackPhase
import app.video.player.ui.player.PlaybackSession
import app.video.player.ui.player.effectiveMediaKind
import app.video.player.ui.player.PlayerActivity
import app.video.player.ui.player.PreparedPlaybackLaunchStore
import app.video.player.ui.player.YouTubePlaybackResolveResult
import app.video.player.ui.player.YouTubePlaybackResolver
import app.video.player.utils.media.MediaUtils
import app.video.player.utils.media.PlaybackStateEvents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

data class YouTubeUiState(
  val selectedCategory: YouTubeFeedCategory = YouTubeFeedCategory.SUBSCRIPTIONS,
  val searchQuery: String = "",
  val searchSuggestions: List<String> = emptyList(),
  val activeSearchLabel: String = "",
  val selectedSubscriptionChannelId: String? = null,
  val videos: List<YouTubeVideoItem> = emptyList(),
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val selectedVideo: YouTubeVideoItem? = null,
  val resolvedStream: YouTubeStreamResult? = null,
  val sponsorSegments: List<SponsorBlockSegmentDto> = emptyList(),
  val isResolvingStream: Boolean = false,
  val resolveError: String? = null,
  val requiresBotVerification: Boolean = false,
  val hasYouTubeSession: Boolean = false,
  val verifyDialogUrl: String? = null,
  val showSettingsSheet: Boolean = false,
  val statusBanner: String? = null,
  val channelAvatars: Map<String, String> = emptyMap(),
  val channelContinuationToken: String? = null,
  val isLoadingMore: Boolean = false,
  val selectedDescription: String = "",
  val selectedChapters: List<YouTubeChapter> = emptyList(),
  val isLoadingDescription: Boolean = false,
  val watchProgress: Map<String, YouTubeWatchProgress> = emptyMap(),
  val comments: List<YouTubeComment> = emptyList(),
  val commentsContinuationToken: String? = null,
  val isLoadingComments: Boolean = false,
  val commentsError: String? = null,
  val relatedVideos: List<YouTubeVideoItem> = emptyList(),
  val selectedPlaylistId: String? = null,
  val isLoadingPlaylist: Boolean = false,
  val channelContentMode: YouTubeChannelContentMode = YouTubeChannelContentMode.VIDEOS,
  val channelPlaylists: List<YouTubePlaylist> = emptyList(),
  val channelPlaylistsContinuationToken: String? = null,
  val activeChannelPlaylist: YouTubePlaylist? = null,
  val musicHome: YouTubeMusicHomeData? = null,
  val selectedMusicChipParams: String? = null,
  val musicSearchFilter: YouTubeMusicSearchFilter = YouTubeMusicSearchFilter.ALL,
  val musicSearchData: YouTubeMusicSearchData? = null,
  val activeMusicCollection: YouTubeMusicCollection? = null,
  val musicCollectionDetail: YouTubeMusicCollectionDetail? = null,
  val isLoadingMusicCollection: Boolean = false,
  val musicResolvingVideoId: String? = null,
  val downloadPickerVideo: YouTubeVideoItem? = null,
  val downloadPickerQualities: List<YouTubeQualityOption> = emptyList(),
  val downloadPickerCaptions: List<YouTubeCaptionTrack> = emptyList(),
  val isLoadingDownloadPicker: Boolean = false,
  val downloadPickerError: String? = null,
)

sealed interface MusicRecognitionUiState {
  data object Hidden : MusicRecognitionUiState

  data class Listening(
    val elapsedSec: Int = 0,
    val level: Float = 0f,
    val statusText: String = "Listening for music…",
  ) : MusicRecognitionUiState

  data class Matched(
    val recognized: RecognizedMusicTrack,
    val youtubeMatches: List<YouTubeVideoItem> = emptyList(),
    val isSearchingYouTube: Boolean = false,
  ) : MusicRecognitionUiState

  data class Failed(
    val message: String,
  ) : MusicRecognitionUiState
}

class YouTubeViewModel(
  application: Application,
  private val startInMusicOnly: Boolean,
) : AndroidViewModel(application), KoinComponent {
  constructor(application: Application) : this(application, startInMusicOnly = false)
  private val repository: YouTubeRepository by inject()
  private val musicRecognizer: YouTubeMusicRecognizer by inject()
  private val sponsorBlockRepository: SponsorBlockRepository by inject()
  private val store: YouTubeTabStore by inject()
  private val streamProxy: YouTubeStreamProxy by inject()
  private val playbackStateRepository: PlaybackStateRepository by inject()
  private val downloadHelper: YouTubeDownloadHelper by inject()
  private val downloadManager: AppDownloadManager by inject()
  private val androidCookieJar: app.video.player.network.AndroidCookieJar by inject()

  val config: StateFlow<YouTubeTabConfig> = store.config
  val history: StateFlow<List<YouTubeVideoItem>> =
    store.history
      .map { list -> list.filter { it.isYouTubeMusic == startInMusicOnly } }
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        store.history.value.filter { it.isYouTubeMusic == startInMusicOnly },
      )
  val saved: StateFlow<List<YouTubeVideoItem>> = store.saved
  val subscriptions: StateFlow<List<YouTubeChannelSubscription>> = store.subscriptions
  val customPlaylists: StateFlow<List<YouTubePlaylist>> =
    store.customPlaylists
      .map { list -> list.filter { it.isMusicPlaylist() == startInMusicOnly } }
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        store.customPlaylists.value.filter { it.isMusicPlaylist() == startInMusicOnly },
      )
  val accountPlaylists: StateFlow<List<YouTubePlaylist>> = store.accountPlaylists
  val dislikedMusic: StateFlow<List<YouTubeMusicFeedbackEntry>> =
    store.musicFeedback
      .map { entries ->
        entries.filter {
          it.rating == YouTubeMusicFeedbackRating.DISLIKE &&
            it.isYouTubeMusic == startInMusicOnly
        }
      }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        store.musicFeedback.value.filter {
          it.rating == YouTubeMusicFeedbackRating.DISLIKE &&
            it.isYouTubeMusic == startInMusicOnly
        },
      )
  val playlists: StateFlow<List<YouTubePlaylist>> =
    combine(customPlaylists, store.accountPlaylists) { custom, account ->
      custom + account.filter { it.isMusicPlaylist() == startInMusicOnly }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
  val youtubeDownloads: StateFlow<List<AppDownload>> =
    downloadManager.downloads
      .map { list ->
        list.filter { item ->
          val url = item.entity.sourceUrl.orEmpty().ifBlank { item.entity.url }
          val isYouTube =
            url.contains("youtube.com", ignoreCase = true) ||
              url.contains("youtu.be", ignoreCase = true) ||
              item.entity.dirPath.endsWith("/HorizonPlayer/YouTube")
          isYouTube && item.entity.isAudio == startInMusicOnly
        }
      }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val _uiState = MutableStateFlow(YouTubeUiState())
  val uiState: StateFlow<YouTubeUiState> = _uiState.asStateFlow()

  private val _musicRecognitionState = MutableStateFlow<MusicRecognitionUiState>(MusicRecognitionUiState.Hidden)
  val musicRecognitionState: StateFlow<MusicRecognitionUiState> = _musicRecognitionState.asStateFlow()

  private var feedJob: Job? = null
  private var loadMoreJob: Job? = null
  private var streamJob: Job? = null
  private var commentsJob: Job? = null
  private var avatarJob: Job? = null
  private var downloadPickerJob: Job? = null
  private var accountSyncJob: Job? = null
  private var musicCollectionJob: Job? = null
  private var musicPlayJob: Job? = null
  private var searchSuggestJob: Job? = null
  private var recognitionJob: Job? = null
  private var rawFeedVideos: List<YouTubeVideoItem> = emptyList()
  private var cachedSubscriptionVideos: List<YouTubeVideoItem> = emptyList()
  private val musicChipCache = java.util.concurrent.ConcurrentHashMap<String, YouTubeMusicHomeData>()
  private var lastSubscriptionsFeedFetchAtMs: Long = 0L
  private var lastSubscriptionsFeedChannelCount: Int = 0
  private var subscriptionsFeedLoadingAll: Boolean = false

  private companion object {
    const val SUBS_AUTO_REFRESH_COOLDOWN_MS = 2 * 60_000L
    const val STATUS_BANNER_AUTO_DISMISS_MS = 5_000L
  }

  init {
    repository.regionCode = store.config.value.countryCode
    repository.customPipedInstanceUrl = store.config.value.customPipedInstanceUrl
    repository.customInvidiousInstanceUrl = store.config.value.customInvidiousInstanceUrl
    val persistedAvatars =
      store.subscriptions.value
        .filter { it.avatarUrl.isNotBlank() }
        .associate { it.channelId to it.avatarUrl }
    _uiState.update {
      it.copy(
        hasYouTubeSession = YouTubeAuthHelper.hasAuthenticatedSession(),
        channelAvatars = persistedAvatars,
      )
    }
    viewModelScope.launch {
      _uiState
        .map { it.statusBanner }
        .distinctUntilChanged()
        .collectLatest { banner ->
          if (banner != null) {
            delay(STATUS_BANNER_AUTO_DISMISS_MS)
            _uiState.update { current ->
              if (current.statusBanner == banner) current.copy(statusBanner = null) else current
            }
          }
        }
    }
    viewModelScope.launch {
      var lastShowShorts = store.config.value.showShorts
      var lastCountry = store.config.value.countryCode
      store.config.collect { cfg ->
        repository.customPipedInstanceUrl = cfg.customPipedInstanceUrl
        repository.customInvidiousInstanceUrl = cfg.customInvidiousInstanceUrl
        if (cfg.countryCode != lastCountry) {
          lastCountry = cfg.countryCode
          repository.regionCode = cfg.countryCode
          val active = _uiState.value
          if (active.activeSearchLabel.isNotBlank() || active.selectedCategory == YouTubeFeedCategory.MUSIC) {
            refreshCurrent()
          }
        }
        if (cfg.showShorts != lastShowShorts) {
          lastShowShorts = cfg.showShorts
          val filtered = filterShorts(rawFeedVideos, cfg.showShorts)
          _uiState.update { state ->
            state.copy(
              videos = filtered,
              errorMessage =
                if (rawFeedVideos.isNotEmpty() && filtered.isEmpty() && !cfg.showShorts) {
                  "No full-length videos found (Shorts are hidden in YouTube Options)"
                } else if (filtered.isNotEmpty()) {
                  null
                } else {
                  state.errorMessage
                },
            )
          }
        }
      }
    }
    if (startInMusicOnly) {
      selectCategory(YouTubeFeedCategory.MUSIC)
      viewModelScope.launch { runCatching { repository.warmVisitorData() } }
    } else {
      loadSubscriptionsFeed()
      resolveMissingAvatars(store.subscriptions.value.map { it.channelId })
      viewModelScope.launch { runCatching { repository.warmVisitorData() } }
      if (YouTubeAuthHelper.hasAuthenticatedSession()) {
        syncAccountSubscriptions(silent = true)
        syncAccountPlaylists(silent = true)
      }
      refreshWatchProgress()
    }
    viewModelScope.launch {
      store.history.collect { fullHistory ->
        if (_uiState.value.selectedCategory == YouTubeFeedCategory.HISTORY && _uiState.value.activeSearchLabel.isBlank()) {
          val scoped = fullHistory.filter { it.isYouTubeMusic == startInMusicOnly }
          rawFeedVideos = scoped
          _uiState.update { it.copy(videos = filterShorts(scoped)) }
        }
      }
    }
    viewModelScope.launch {
      store.saved.collect { savedList ->
        if (_uiState.value.selectedCategory == YouTubeFeedCategory.SAVED && _uiState.value.activeSearchLabel.isBlank()) {
          rawFeedVideos = savedList
          _uiState.update { it.copy(videos = filterShorts(savedList)) }
        }
      }
    }
    viewModelScope.launch {
      store.musicFeedback.drop(1).collect {
        _uiState.update { state ->
          val updatedHome = state.musicHome?.let(::applyMusicFeedbackToHome)
          val updatedDetail =
            state.musicCollectionDetail?.let { detail ->
              detail.copy(tracks = detail.tracks.filterNot { store.isDislikedMusicRecommendation(it) })
            }
          val updatedVideos =
            if (state.selectedCategory == YouTubeFeedCategory.MUSIC && state.activeSearchLabel.isBlank() && updatedHome != null) {
              extractMusicHomeTracks(updatedHome).also { rawFeedVideos = it }
            } else {
              state.videos
            }
          state.copy(
            musicHome = updatedHome,
            musicCollectionDetail = updatedDetail,
            videos = updatedVideos,
          )
        }
      }
    }
    viewModelScope.launch {
      PlaybackStateEvents.changes.collect { changedId ->
        if (changedId.startsWith("youtube:")) {
          val videoId = changedId.removePrefix("youtube:")
          val entity =
            withContext(Dispatchers.IO) {
              runCatching { playbackStateRepository.getVideoDataByTitle(changedId) }.getOrNull()
            }
          _uiState.update { state ->
            val updated = state.watchProgress.toMutableMap()
            if (entity != null && (entity.lastPosition > 0 || entity.hasBeenWatched)) {
              updated[videoId] =
                YouTubeWatchProgress(
                  positionSeconds = entity.lastPosition.coerceAtLeast(0),
                  durationSeconds = (entity.lastPosition + entity.timeRemaining).coerceAtLeast(entity.lastPosition),
                  isWatched = entity.hasBeenWatched,
                )
            } else {
              updated.remove(videoId)
            }
            state.copy(watchProgress = updated)
          }
        }
      }
    }
  }

  private fun refreshWatchProgress() {
    viewModelScope.launch(Dispatchers.IO) {
      val entities = runCatching { playbackStateRepository.getAllPlaybackStates() }.getOrDefault(emptyList())
      val mapped =
        entities
          .asSequence()
          .filter { it.mediaTitle.startsWith("youtube:") && (it.lastPosition > 0 || it.hasBeenWatched) }
          .associate { entity ->
            val videoId = entity.mediaTitle.removePrefix("youtube:")
            videoId to
              YouTubeWatchProgress(
                positionSeconds = entity.lastPosition.coerceAtLeast(0),
                durationSeconds = (entity.lastPosition + entity.timeRemaining).coerceAtLeast(entity.lastPosition),
                isWatched = entity.hasBeenWatched,
              )
          }
      _uiState.update { it.copy(watchProgress = mapped) }
    }
  }

  private fun resolveMissingAvatars(channelIds: List<String>) {
    val current = _uiState.value.channelAvatars
    val distinct =
      channelIds
        .asSequence()
        .map { it.trim() }
        .filter { it.startsWith("UC") && current[it].isNullOrBlank() }
        .distinct()
        .toList()
    if (distinct.isEmpty()) return
    avatarJob?.cancel()
    avatarJob =
      viewModelScope.launch {
        val accumulatedAvatars = mutableMapOf<String, String>()
        try {
          repository.fetchChannelAvatars(
            channelIds = distinct,
            existingAvatars = _uiState.value.channelAvatars,
            onBatchResolved = { batch ->
              accumulatedAvatars.putAll(batch)
              _uiState.update { state ->
                state.copy(channelAvatars = state.channelAvatars + batch)
              }
            },
          )
        } finally {
          if (accumulatedAvatars.isNotEmpty()) {
            store.updateSubscriptionAvatars(accumulatedAvatars)
          }
        }
      }
  }

  private fun isVideoShort(video: YouTubeVideoItem): Boolean =
    video.isShort || video.title.contains("#short", ignoreCase = true)

  private fun filterShorts(
    items: List<YouTubeVideoItem>,
    showShorts: Boolean = store.config.value.showShorts,
  ): List<YouTubeVideoItem> = if (showShorts) items else items.filterNot(::isVideoShort)

  fun selectCategory(category: YouTubeFeedCategory) {
    loadMoreJob?.cancel()
    musicCollectionJob?.cancel()
    val categoryChanged = _uiState.value.selectedCategory != category || _uiState.value.activeSearchLabel.isNotBlank()
    if (categoryChanged) {
      rawFeedVideos = emptyList()
    }
    _uiState.update {
      it.copy(
        selectedCategory = category,
        activeSearchLabel = "",
        searchSuggestions = emptyList(),
        selectedSubscriptionChannelId = null,
        channelContentMode = YouTubeChannelContentMode.VIDEOS,
        channelPlaylists = emptyList(),
        channelPlaylistsContinuationToken = null,
        activeChannelPlaylist = null,
        selectedPlaylistId = if (category == YouTubeFeedCategory.PLAYLIST) it.selectedPlaylistId else null,
        isLoadingPlaylist = false,
        videos = if (categoryChanged) emptyList() else it.videos,
        errorMessage = null,
        channelContinuationToken = null,
        isLoadingMore = false,
        musicSearchData = null,
        activeMusicCollection = null,
        musicCollectionDetail = null,
        isLoadingMusicCollection = false,
      )
    }
    when (category) {
      YouTubeFeedCategory.SUBSCRIPTIONS -> loadSubscriptionsFeed()
      YouTubeFeedCategory.MUSIC -> loadMusicFeed(forceRefresh = _uiState.value.musicHome == null)
      YouTubeFeedCategory.PLAYLIST -> {
        feedJob?.cancel()
        rawFeedVideos = emptyList()
        _uiState.update { it.copy(videos = emptyList(), isLoading = false, errorMessage = null) }
        if (YouTubeAuthHelper.hasAuthenticatedSession() && store.accountPlaylists.value.isEmpty()) {
          syncAccountPlaylists(silent = true)
        }
      }
      YouTubeFeedCategory.SAVED -> {
        feedJob?.cancel()
        rawFeedVideos = store.saved.value
        val filtered = filterShorts(rawFeedVideos)
        _uiState.update {
          it.copy(
            videos = filtered,
            isLoading = false,
            errorMessage =
              if (rawFeedVideos.isNotEmpty() && filtered.isEmpty()) {
                "Only Shorts are saved (Shorts are hidden in YouTube Options)"
              } else {
                null
              },
          )
        }
      }
      YouTubeFeedCategory.HISTORY -> {
        feedJob?.cancel()
        rawFeedVideos = store.history.value.filter { it.isYouTubeMusic == startInMusicOnly }
        val filtered = filterShorts(rawFeedVideos)
        _uiState.update {
          it.copy(
            videos = filtered,
            isLoading = false,
            errorMessage =
              if (rawFeedVideos.isNotEmpty() && filtered.isEmpty()) {
                "Only Shorts are in History (Shorts are hidden in YouTube Options)"
              } else {
                null
              },
          )
        }
      }
      YouTubeFeedCategory.DOWNLOAD -> {
        feedJob?.cancel()
        rawFeedVideos = emptyList()
        _uiState.update {
          it.copy(
            videos = emptyList(),
            isLoading = false,
            errorMessage = null,
          )
        }
      }
      YouTubeFeedCategory.DISLIKED -> {
        feedJob?.cancel()
        rawFeedVideos = emptyList()
        _uiState.update {
          it.copy(
            videos = emptyList(),
            isLoading = false,
            errorMessage = null,
          )
        }
      }
    }
  }

  fun selectSubscriptionChannelFilter(channelId: String?) {
    val currentState = _uiState.value
    if (channelId.isNullOrBlank()) {
      if (currentState.selectedSubscriptionChannelId == null &&
        currentState.videos.isNotEmpty() &&
        currentState.errorMessage == null &&
        !currentState.isLoading
      ) {
        return
      }
      _uiState.update {
        it.copy(
          selectedSubscriptionChannelId = null,
          channelContentMode = YouTubeChannelContentMode.VIDEOS,
          channelPlaylists = emptyList(),
          channelPlaylistsContinuationToken = null,
          activeChannelPlaylist = null,
          errorMessage = null,
        )
      }
      loadSubscriptionsFeed(channelIdOverride = null)
      return
    }
    if (currentState.selectedSubscriptionChannelId == channelId) {
      if (currentState.activeChannelPlaylist != null) {
        _uiState.update { it.copy(activeChannelPlaylist = null, errorMessage = null) }
        return
      }
      val hasContentForMode =
        if (currentState.channelContentMode == YouTubeChannelContentMode.PLAYLISTS) {
          currentState.channelPlaylists.isNotEmpty()
        } else {
          currentState.videos.isNotEmpty()
        }
      if ((hasContentForMode && currentState.errorMessage == null) || currentState.isLoading) {
        return
      }
    }
    val mode = currentState.channelContentMode
    _uiState.update {
      it.copy(
        selectedSubscriptionChannelId = channelId,
        videos = emptyList(),
        channelPlaylists = emptyList(),
        channelPlaylistsContinuationToken = null,
        activeChannelPlaylist = null,
        errorMessage = null,
      )
    }
    if (mode == YouTubeChannelContentMode.PLAYLISTS) {
      loadChannelPlaylists(channelId)
    } else {
      loadSubscriptionsFeed(channelIdOverride = channelId)
    }
  }

  fun setChannelContentMode(mode: YouTubeChannelContentMode) {
    val state = _uiState.value
    val channelId = state.selectedSubscriptionChannelId ?: return
    if (state.channelContentMode == mode && state.activeChannelPlaylist == null) return
    _uiState.update {
      it.copy(
        channelContentMode = mode,
        activeChannelPlaylist = null,
        errorMessage = null,
      )
    }
    if (mode == YouTubeChannelContentMode.PLAYLISTS) {
      if (state.channelPlaylists.isEmpty()) {
        loadChannelPlaylists(channelId)
      }
    } else {
      loadSubscriptionsFeed(channelIdOverride = channelId)
    }
  }

  private fun loadChannelPlaylists(channelId: String) {
    feedJob?.cancel()
    loadMoreJob?.cancel()
    val sub = store.subscriptions.value.firstOrNull { it.channelId == channelId } ?: return
    _uiState.update {
      it.copy(
        isLoading = true,
        errorMessage = null,
        channelPlaylistsContinuationToken = null,
        isLoadingMore = false,
      )
    }
    feedJob =
      viewModelScope.launch {
        repository
          .fetchChannelPlaylistsPage(sub)
          .onSuccess { page ->
            _uiState.update {
              it.copy(
                channelPlaylists = page.playlists,
                channelPlaylistsContinuationToken = page.continuationToken,
                isLoading = false,
                errorMessage = if (page.playlists.isEmpty()) "No public playlists found for ${sub.name}" else null,
              )
            }
          }.onFailure { err ->
            _uiState.update {
              it.copy(
                isLoading = false,
                errorMessage = err.message ?: "Unable to load channel playlists",
              )
            }
          }
      }
  }

  fun loadMoreChannelPlaylists() {
    val state = _uiState.value
    val token = state.channelPlaylistsContinuationToken ?: return
    val channelId = state.selectedSubscriptionChannelId ?: return
    if (state.isLoading || state.isLoadingMore || state.activeSearchLabel.isNotBlank()) return
    val sub = store.subscriptions.value.firstOrNull { it.channelId == channelId } ?: return
    _uiState.update { it.copy(isLoadingMore = true) }
    loadMoreJob =
      viewModelScope.launch {
        repository
          .fetchChannelPlaylistsPage(sub, continuationToken = token)
          .onSuccess { page ->
            _uiState.update {
              it.copy(
                channelPlaylists = (it.channelPlaylists + page.playlists).distinctBy { pl -> pl.playlistId },
                channelPlaylistsContinuationToken = page.continuationToken,
                isLoadingMore = false,
              )
            }
          }.onFailure {
            _uiState.update { it.copy(isLoadingMore = false) }
          }
      }
  }

  fun openChannelPlaylist(playlist: YouTubePlaylist) {
    _uiState.update {
      it.copy(
        activeChannelPlaylist = playlist,
        isLoadingPlaylist = playlist.videos.isEmpty(),
      )
    }
    viewModelScope.launch {
      repository
        .fetchPlaylistVideos(playlist.playlistId)
        .onSuccess { videos ->
          _uiState.update { state ->
            val current = state.activeChannelPlaylist
            if (current?.playlistId == playlist.playlistId) {
              state.copy(
                activeChannelPlaylist = current.copy(videos = videos),
                isLoadingPlaylist = false,
              )
            } else {
              state.copy(isLoadingPlaylist = false)
            }
          }
        }.onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner = "Unable to load playlist: ${err.message ?: "Unknown error"}",
            )
          }
        }
    }
  }

  fun closeChannelPlaylist() {
    _uiState.update { it.copy(activeChannelPlaylist = null, isLoadingPlaylist = false) }
  }

  fun refreshCurrent() {
    val state = _uiState.value
    if (state.activeSearchLabel.isNotBlank()) {
      search(state.activeSearchLabel)
    } else if (state.selectedCategory == YouTubeFeedCategory.MUSIC) {
      val activeCol = state.activeMusicCollection
      if (activeCol != null) {
        openMusicCollection(activeCol)
      } else {
        loadMusicFeed(chipParams = state.selectedMusicChipParams, forceRefresh = true)
      }
    } else if (state.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS) {
      val selectedCh = state.selectedSubscriptionChannelId
      when {
        selectedCh != null && state.channelContentMode == YouTubeChannelContentMode.PLAYLISTS -> {
          val activePl = state.activeChannelPlaylist
          if (activePl != null) {
            openChannelPlaylist(activePl)
          } else {
            loadChannelPlaylists(selectedCh)
          }
        }
        selectedCh == null && YouTubeAuthHelper.hasAuthenticatedSession() -> {
          syncAccountSubscriptions(silent = true, forceFeedReload = true)
        }
        else -> loadSubscriptionsFeed(selectedCh, forceRefresh = true)
      }
    } else {
      selectCategory(state.selectedCategory)
    }
  }

  fun updateSearchQuery(query: String) {
    _uiState.update {
      it.copy(
        searchQuery = query,
        searchSuggestions = if (query.isBlank()) emptyList() else it.searchSuggestions,
      )
    }
    searchSuggestJob?.cancel()
    val trimmed = query.trim()
    if (trimmed.isBlank()) return
    searchSuggestJob =
      viewModelScope.launch {
        delay(160)
        repository.regionCode = store.config.value.countryCode
    repository.customPipedInstanceUrl = store.config.value.customPipedInstanceUrl
    repository.customInvidiousInstanceUrl = store.config.value.customInvidiousInstanceUrl
        val suggestions = repository.fetchSearchSuggestions(trimmed)
        _uiState.update { state ->
          if (state.searchQuery == query) state.copy(searchSuggestions = suggestions) else state
        }
      }
  }

  fun search(queryOverride: String? = null) {
    val q = (queryOverride ?: _uiState.value.searchQuery).trim()
    searchSuggestJob?.cancel()
    val inMusicCategory = _uiState.value.selectedCategory == YouTubeFeedCategory.MUSIC || startInMusicOnly
    if (q.isBlank()) {
      selectCategory(if (inMusicCategory) YouTubeFeedCategory.MUSIC else YouTubeFeedCategory.SUBSCRIPTIONS)
      return
    }
    feedJob?.cancel()
    loadMoreJob?.cancel()
    musicCollectionJob?.cancel()
    _uiState.update {
      it.copy(
        isLoading = true,
        errorMessage = null,
        searchQuery = q,
        searchSuggestions = emptyList(),
        activeSearchLabel = q,
        videos = emptyList(),
        musicSearchData = null,
        activeChannelPlaylist = null,
        activeMusicCollection = null,
        musicCollectionDetail = null,
        isLoadingMusicCollection = false,
        channelContinuationToken = null,
        channelPlaylistsContinuationToken = null,
        isLoadingMore = false,
      )
    }
    if (inMusicCategory) {
      val filter = _uiState.value.musicSearchFilter
      feedJob =
        viewModelScope.launch {
          repository.regionCode = store.config.value.countryCode
    repository.customPipedInstanceUrl = store.config.value.customPipedInstanceUrl
    repository.customInvidiousInstanceUrl = store.config.value.customInvidiousInstanceUrl
          repository
            .searchYouTubeMusic(query = q, filter = filter)
            .onSuccess { data ->
              val allTracks =
                buildList {
                  (data.topResult as? YouTubeMusicShelfItem.Track)?.video?.let(::add)
                  data.shelves.forEach { shelf ->
                    shelf.items.mapNotNullTo(this) { (it as? YouTubeMusicShelfItem.Track)?.video }
                  }
                }
              rawFeedVideos = allTracks
              _uiState.update {
                it.copy(
                  isLoading = false,
                  musicSearchData = data,
                  videos = allTracks,
                  errorMessage =
                    if (data.topResult == null && data.shelves.isEmpty()) {
                      "No music results found for \"$q\""
                    } else {
                      null
                    },
                )
              }
            }.onFailure { err ->
              _uiState.update {
                it.copy(
                  isLoading = false,
                  errorMessage = err.message ?: "Failed to search YouTube Music",
                )
              }
            }
        }
      return
    }
    feedJob =
      viewModelScope.launch {
        repository
          .search(q)
          .onSuccess { items ->
            applyResolvedFeed(
              items = items,
              emptyMessage = "No results found for \"$q\"",
              shortsHiddenMessage = "No full-length results for \"$q\" (Shorts are hidden in YouTube Options)",
            )
          }.onFailure { err ->
            _uiState.update {
              it.copy(
                isLoading = false,
                errorMessage = err.message ?: "Failed to search YouTube",
              )
            }
          }
      }
  }

  fun selectMusicSearchFilter(filter: YouTubeMusicSearchFilter) {
    if (_uiState.value.musicSearchFilter == filter) return
    _uiState.update { it.copy(musicSearchFilter = filter) }
    val activeQ = _uiState.value.activeSearchLabel.ifBlank { _uiState.value.searchQuery }.trim()
    if (activeQ.isNotBlank()) {
      search(activeQ)
    }
  }

  fun selectMusicChip(chip: YouTubeMusicChip?) {
    val nextParams =
      if (chip == null || chip.params == _uiState.value.selectedMusicChipParams) {
        null
      } else {
        chip.params
      }
    _uiState.update { it.copy(selectedMusicChipParams = nextParams) }
    loadMusicFeed(chipParams = nextParams, forceRefresh = false)
  }

  private fun loadMusicFeed(
    chipParams: String? = _uiState.value.selectedMusicChipParams,
    forceRefresh: Boolean = false,
  ) {
    val existing = _uiState.value.musicHome
    val hasSession = YouTubeAuthHelper.hasAuthenticatedSession()
    val chipCacheKey = "${chipParams ?: "__ALL__"}:$hasSession"
    if (forceRefresh && chipParams == null) {
      musicChipCache.clear()
    } else if (forceRefresh) {
      musicChipCache.remove(chipCacheKey)
    }
    val cachedChipHome =
      if (!forceRefresh) {
        musicChipCache[chipCacheKey]
          ?: existing?.takeIf { chipParams == null && it.isAuthenticated == hasSession }
      } else {
        null
      }
    if (cachedChipHome != null) {
      val cachedData = applyMusicFeedbackToHome(cachedChipHome)
      val cachedTracks = extractMusicHomeTracks(cachedData)
      rawFeedVideos = cachedTracks
      _uiState.update {
        it.copy(
          musicHome = cachedData,
          isLoading = false,
          videos = cachedTracks,
          errorMessage = null,
          hasYouTubeSession = hasSession,
        )
      }
      return
    }

    feedJob?.cancel()
    loadMoreJob?.cancel()
    _uiState.update {
      it.copy(
        isLoading = true,
        errorMessage = null,
        channelContinuationToken = null,
        isLoadingMore = false,
        hasYouTubeSession = hasSession,
      )
    }
    feedJob =
      viewModelScope.launch {
        repository.regionCode = store.config.value.countryCode
    repository.customPipedInstanceUrl = store.config.value.customPipedInstanceUrl
    repository.customInvidiousInstanceUrl = store.config.value.customInvidiousInstanceUrl
        repository
          .fetchYouTubeMusicHome(
            chipParams = chipParams,
            accountPlaylistsFallback = store.accountPlaylists.value,
          ).onSuccess { data ->
            store.seedLikedMusicIfUnrated(data.likedSongs)
            val chipsToKeep =
              if (chipParams != null && data.chips.isEmpty()) {
                existing?.chips.orEmpty()
              } else {
                data.chips
              }
            val mergedData =
              applyMusicFeedbackToHome(
                data.copy(
                  chips = chipsToKeep,
                  likedSongs = data.likedSongs.ifEmpty { if (chipParams != null) existing?.likedSongs.orEmpty() else emptyList() },
                  accountCollections =
                    data.accountCollections.ifEmpty {
                      if (chipParams != null) existing?.accountCollections.orEmpty() else emptyList()
                    },
                ),
              )
            musicChipCache[chipCacheKey] = mergedData
            val allTracks = extractMusicHomeTracks(mergedData)
            rawFeedVideos = allTracks
            _uiState.update {
              it.copy(
                musicHome = mergedData,
                videos = allTracks,
                isLoading = false,
                errorMessage = null,
                hasYouTubeSession = data.isAuthenticated,
              )
            }
          }.onFailure { err ->
            _uiState.update {
              it.copy(
                isLoading = false,
                errorMessage = if (it.musicHome == null) err.message ?: "Failed to load YouTube Music" else null,
                statusBanner = if (it.musicHome != null) err.message ?: "Refresh failed" else it.statusBanner,
              )
            }
          }
      }
  }

  fun openLikedMusicCollection() {
    val liked = _uiState.value.musicHome?.likedSongs.orEmpty()
    val collection =
      YouTubeMusicCollection(
        browseId = "FEmusic_liked_videos",
        playlistId = "LM",
        title = "Liked Music",
        subtitle = "Your YouTube Account Likes",
        thumbnailUrl = liked.firstOrNull()?.thumbnailUrl.orEmpty(),
        isFromAccount = true,
      )
    openMusicCollection(collection, preloadedTracks = liked)
  }

  fun openMusicCollection(
    collection: YouTubeMusicCollection,
    preloadedTracks: List<YouTubeVideoItem> = emptyList(),
  ) {
    musicCollectionJob?.cancel()
    _uiState.update {
      it.copy(
        activeMusicCollection = collection,
        musicCollectionDetail =
          YouTubeMusicCollectionDetail(
            collection = collection,
            tracks = preloadedTracks,
          ),
        isLoadingMusicCollection = true,
      )
    }
    musicCollectionJob =
      viewModelScope.launch {
        repository.regionCode = store.config.value.countryCode
    repository.customPipedInstanceUrl = store.config.value.customPipedInstanceUrl
    repository.customInvidiousInstanceUrl = store.config.value.customInvidiousInstanceUrl
        repository
          .fetchYouTubeMusicCollectionDetail(collection)
          .onSuccess { detail ->
            _uiState.update { state ->
              if (state.activeMusicCollection?.browseId != collection.browseId) return@update state
              state.copy(
                musicCollectionDetail =
                  (if (detail.tracks.isEmpty() && preloadedTracks.isNotEmpty()) {
                    detail.copy(tracks = preloadedTracks)
                  } else {
                    detail
                  }).let { resolved ->
                    resolved.copy(
                      tracks = resolved.tracks.filterNot { store.isDislikedMusicRecommendation(it) },
                    )
                  },
                isLoadingMusicCollection = false,
              )
            }
          }.onFailure { err ->
            _uiState.update {
              it.copy(
                isLoadingMusicCollection = false,
                statusBanner = "Unable to load ${collection.title}: ${err.message ?: "Unknown error"}",
              )
            }
          }
      }
  }

  fun loadMoreMusicCollectionTracks() {
    val detail = _uiState.value.musicCollectionDetail ?: return
    val token = detail.continuationToken ?: return
    if (_uiState.value.isLoadingMore || _uiState.value.isLoadingMusicCollection) return
    _uiState.update { it.copy(isLoadingMore = true) }
    loadMoreJob =
      viewModelScope.launch {
        repository
          .fetchYouTubeMusicCollectionDetail(detail.collection, continuationToken = token)
          .onSuccess { next ->
            _uiState.update { state ->
              val current = state.musicCollectionDetail ?: return@update state.copy(isLoadingMore = false)
              state.copy(
                musicCollectionDetail =
                  current.copy(
                    tracks =
                      (current.tracks + next.tracks.filterNot { store.isDislikedMusicRecommendation(it) })
                        .distinctBy { it.videoId },
                    continuationToken = next.continuationToken,
                  ),
                isLoadingMore = false,
              )
            }
          }.onFailure {
            _uiState.update { it.copy(isLoadingMore = false) }
          }
      }
  }

  fun loadMoreMusicHome() {
    val home = _uiState.value.musicHome ?: return
    val token = home.continuationToken ?: return
    if (_uiState.value.isLoading || _uiState.value.isLoadingMore) return
    _uiState.update { it.copy(isLoadingMore = true) }
    loadMoreJob =
      viewModelScope.launch {
        repository
          .fetchYouTubeMusicHomeContinuation(token)
          .onSuccess { (extraShelves, nextTok) ->
            _uiState.update { state ->
              val cur = state.musicHome ?: return@update state.copy(isLoadingMore = false)
              val combinedShelves =
                (cur.shelves + extraShelves.map(::applyMusicFeedbackToShelf))
                  .filter { it.items.isNotEmpty() }
                  .distinctBy { it.title.ifBlank { it.id } }
              state.copy(
                musicHome = cur.copy(shelves = combinedShelves, continuationToken = nextTok),
                isLoadingMore = false,
              )
            }
          }.onFailure {
            _uiState.update { it.copy(isLoadingMore = false) }
          }
      }
  }

  fun loadMoreMusicSearch() {
    val searchData = _uiState.value.musicSearchData ?: return
    val token = searchData.continuationToken ?: return
    val activeQ = _uiState.value.activeSearchLabel.trim()
    if (activeQ.isBlank() || _uiState.value.isLoading || _uiState.value.isLoadingMore) return
    _uiState.update { it.copy(isLoadingMore = true) }
    loadMoreJob =
      viewModelScope.launch {
        repository
          .searchYouTubeMusic(query = activeQ, filter = _uiState.value.musicSearchFilter, continuationToken = token)
          .onSuccess { next ->
            _uiState.update { state ->
              val cur = state.musicSearchData ?: return@update state.copy(isLoadingMore = false)
              state.copy(
                musicSearchData =
                  cur.copy(
                    shelves = cur.shelves + next.shelves,
                    continuationToken = next.continuationToken,
                  ),
                isLoadingMore = false,
              )
            }
          }.onFailure {
            _uiState.update { it.copy(isLoadingMore = false) }
          }
      }
  }

  private fun applyMusicFeedbackToShelf(shelf: YouTubeMusicShelf): YouTubeMusicShelf {
    val updatedItems =
      shelf.items
        .filterNot { item ->
          item is YouTubeMusicShelfItem.Track && store.isDislikedMusicRecommendation(item.video)
        }
        .sortedByDescending { item ->
          when (item) {
            is YouTubeMusicShelfItem.Track -> store.musicRecommendationScore(item.video)
            is YouTubeMusicShelfItem.Collection -> 0
          }
        }
    return shelf.copy(items = updatedItems)
  }

  private fun applyMusicFeedbackToHome(home: YouTubeMusicHomeData): YouTubeMusicHomeData =
    home.copy(
      shelves = home.shelves.map(::applyMusicFeedbackToShelf).filter { it.items.isNotEmpty() },
      likedSongs = home.likedSongs.filterNot { store.isDislikedMusicRecommendation(it) },
    )

  private fun extractMusicHomeTracks(home: YouTubeMusicHomeData): List<YouTubeVideoItem> =
    buildList {
      addAll(home.likedSongs)
      home.shelves.forEach { shelf ->
        shelf.items.mapNotNullTo(this) { (it as? YouTubeMusicShelfItem.Track)?.video }
      }
    }.distinctBy { it.videoId }

  fun closeMusicCollection() {
    musicCollectionJob?.cancel()
    _uiState.update {
      it.copy(
        activeMusicCollection = null,
        musicCollectionDetail = null,
        isLoadingMusicCollection = false,
      )
    }
  }

  fun playMusicTracks(
    tracks: List<YouTubeVideoItem>,
    startIndex: Int = 0,
    shuffle: Boolean = false,
    expandWithRadio: Boolean = true,
  ) {
    val cleanTracks = tracks.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }
    if (cleanTracks.isEmpty()) return
    val orderedRaw =
      if (shuffle) {
        cleanTracks.shuffled()
      } else {
        cleanTracks
      }
    val initialSelectedIdx = if (shuffle) 0 else startIndex.coerceIn(orderedRaw.indices)
    val selectedTrack = orderedRaw[initialSelectedIdx]
    val ordered =
      orderedRaw.filterIndexed { idx, vid ->
        idx == initialSelectedIdx || !store.isDislikedMusicRecommendation(vid)
      }
    val selectedIdx = ordered.indexOfFirst { it.videoId == selectedTrack.videoId }.coerceAtLeast(0)

    musicPlayJob?.cancel()
    _uiState.update { it.copy(musicResolvingVideoId = selectedTrack.videoId) }
    musicPlayJob =
      viewModelScope.launch {
        val app = getApplication<Application>()
        val seedItem =
          PlaybackItem(
            stableId = "youtube:${selectedTrack.videoId}",
            originalUri = "https://www.youtube.com/watch?v=${selectedTrack.videoId}",
            playableUri = "https://www.youtube.com/watch?v=${selectedTrack.videoId}",
            title = selectedTrack.title,
            artist = selectedTrack.channelName,
            mimeType = "audio/*",
            artworkUri = selectedTrack.thumbnailUrl,
            durationSeconds = selectedTrack.durationSeconds.takeIf { it > 0 },
            preferAudioMode = true,
            isYouTubeMusic = true,
          )
        val (resolvedResult, radioTracks) =
          withContext(Dispatchers.IO) {
            coroutineScope {
              val streamJob =
                async {
                  YouTubePlaybackResolver.resolveQueueItemIfNeeded(
                    context = app,
                    item = seedItem,
                    forceRefresh = false,
                  )
                }
              val radioJob =
                if (expandWithRadio && ordered.size < 60) {
                  async {
                    repository.fetchYouTubeMusicRadioNext(selectedTrack.videoId).getOrDefault(emptyList())
                  }
                } else {
                  null
                }
              streamJob.await() to radioJob?.await().orEmpty()
            }
          }
        when (resolvedResult) {
          is YouTubePlaybackResolveResult.Resolved -> {
            store.recordWatch(selectedTrack.copy(isYouTubeMusic = true))
            val seenIds = ordered.mapTo(mutableSetOf()) { it.videoId }
            val extraRadio =
              radioTracks
                .filter {
                  it.videoId.isNotBlank() &&
                    seenIds.add(it.videoId) &&
                    !store.isDislikedMusicRecommendation(it)
                }
                .sortedByDescending { store.musicRecommendationScore(it) }
            val fullTrackQueue = ordered + extraRadio
            val updatedQueue =
              fullTrackQueue
                .mapIndexed { idx, vid ->
                  if (idx == selectedIdx) {
                    resolvedResult.item.copy(
                      mimeType = "audio/*",
                      preferAudioMode = true,
                      isYouTubeMusic = true,
                      artworkUri = resolvedResult.item.artworkUri ?: selectedTrack.thumbnailUrl,
                    )
                  } else {
                    val url = "https://www.youtube.com/watch?v=${vid.videoId}"
                    PlaybackItem(
                      stableId = "youtube:${vid.videoId}",
                      originalUri = url,
                      playableUri = url,
                      title = vid.title,
                      artist = vid.channelName,
                      mimeType = "audio/*",
                      artworkUri = vid.thumbnailUrl,
                      durationSeconds = vid.durationSeconds.takeIf { it > 0 },
                      preferAudioMode = true,
                      isYouTubeMusic = true,
                    )
                  }
                }
            _uiState.update { it.copy(musicResolvingVideoId = null) }
            MediaUtils.playAudioQueue(
              context = app,
              queueItems = updatedQueue,
              startIndex = selectedIdx,
              launchSource = "youtube_music",
            )
          }
          is YouTubePlaybackResolveResult.Unavailable -> {
            _uiState.update {
              it.copy(
                musicResolvingVideoId = null,
                statusBanner = "Unable to play \"${selectedTrack.title}\": ${resolvedResult.reason}",
              )
            }
          }
        }
      }
  }

  private fun toQueuePlaybackItem(
    item: YouTubeVideoItem,
    audioOnly: Boolean = item.isYouTubeMusic,
  ): PlaybackItem {
    val url = "https://www.youtube.com/watch?v=${item.videoId}"
    return PlaybackItem(
      stableId = "youtube:${item.videoId}",
      originalUri = url,
      playableUri = url,
      title = item.title,
      artist = item.channelName,
      mimeType = if (audioOnly) "audio/*" else "video/*",
      artworkUri = item.thumbnailUrl,
      durationSeconds = item.durationSeconds.takeIf { it > 0 },
      preferAudioMode = audioOnly,
      isYouTubeMusic = audioOnly && item.isYouTubeMusic,
    )
  }

  private fun hasActivePlaybackQueue(): Boolean {
    val playbackState = PlaybackSession.state.value
    return playbackState.currentItem != null &&
      playbackState.phase != PlaybackPhase.STOPPING &&
      playbackState.phase != PlaybackPhase.IDLE
  }

  fun enqueueVideoNext(
    video: YouTubeVideoItem,
    audioOnly: Boolean = video.isYouTubeMusic,
  ) {
    if (video.videoId.isBlank()) return
    if (!hasActivePlaybackQueue()) {
      if (audioOnly) {
        playMusicTracks(tracks = listOf(video), startIndex = 0, shuffle = false)
      } else {
        playQuickBest(video)
      }
      return
    }
    val nextItem = toQueuePlaybackItem(video, audioOnly)
    if (PlaybackSession.insertQueueItemsNext(listOf(nextItem))) {
      viewModelScope.launch(Dispatchers.IO) {
        YouTubePlaybackResolver.prefetchUpcomingQueueItems(maxAhead = 1)
      }
      _uiState.update { it.copy(statusBanner = "Playing next: ${video.title}") }
    }
  }

  fun appendVideoToQueue(
    video: YouTubeVideoItem,
    audioOnly: Boolean = video.isYouTubeMusic,
  ) {
    if (video.videoId.isBlank()) return
    if (!hasActivePlaybackQueue()) {
      if (audioOnly) {
        playMusicTracks(tracks = listOf(video), startIndex = 0, shuffle = false)
      } else {
        playQuickBest(video)
      }
      return
    }
    val queuedItem = toQueuePlaybackItem(video, audioOnly)
    if (PlaybackSession.appendQueueItems(listOf(queuedItem))) {
      viewModelScope.launch(Dispatchers.IO) {
        YouTubePlaybackResolver.prefetchUpcomingQueueItems(maxAhead = 1)
      }
      _uiState.update { it.copy(statusBanner = "Added to queue: ${video.title}") }
    }
  }

  fun startEndlessRadio(
    seed: YouTubeVideoItem,
    audioOnly: Boolean = seed.isYouTubeMusic,
  ) {
    if (seed.videoId.isBlank()) return
    _uiState.update { it.copy(statusBanner = "Starting Endless Radio for \"${seed.title}\"...") }
    if (audioOnly) {
      playMusicTracks(tracks = listOf(seed), startIndex = 0, shuffle = false)
    } else {
      playQuickBest(seed)
    }
    viewModelScope.launch {
      repository
        .fetchEndlessRadioMix(seed.videoId)
        .onSuccess { mixTracks ->
          if (mixTracks.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "No related radio tracks found") }
            return@onSuccess
          }
          val items = mixTracks.map { toQueuePlaybackItem(it, audioOnly = audioOnly) }
          PlaybackSession.appendQueueItems(items)
          viewModelScope.launch(Dispatchers.IO) {
            YouTubePlaybackResolver.prefetchUpcomingQueueItems(maxAhead = 2)
          }
          _uiState.update { it.copy(statusBanner = "Endless Radio: ${mixTracks.size} tracks queued") }
        }.onFailure {
          _uiState.update { it.copy(statusBanner = "Could not load Endless Radio mix") }
        }
    }
  }

  fun enqueueMusicTrackNext(track: YouTubeVideoItem) {
    enqueueVideoNext(track, audioOnly = true)
  }

  private fun applyResolvedFeed(
    items: List<YouTubeVideoItem>,
    emptyMessage: String,
    shortsHiddenMessage: String,
  ) {
    rawFeedVideos = items
    val filtered = filterShorts(items)
    val discoveredAvatars =
      items
        .filter { it.channelId.isNotBlank() && it.channelAvatarUrl.isNotBlank() }
        .associate { it.channelId to it.channelAvatarUrl }
    _uiState.update {
      it.copy(
        videos = filtered,
        isLoading = false,
        channelAvatars = it.channelAvatars + discoveredAvatars,
        errorMessage =
          when {
            items.isEmpty() -> emptyMessage
            filtered.isEmpty() -> shortsHiddenMessage
            else -> null
          },
      )
    }
    resolveMissingAvatars(items.map { it.channelId })
  }

  private fun loadSubscriptionsFeed(
    channelIdOverride: String? = _uiState.value.selectedSubscriptionChannelId,
    forceRefresh: Boolean = false,
  ) {
    val allSubs = store.subscriptions.value
    val singleSub =
      if (!channelIdOverride.isNullOrBlank()) {
        allSubs.firstOrNull { it.channelId == channelIdOverride }
      } else {
        null
      }

    // Prevent startup/silent double-loads from cancelling an in-flight all-subscriptions fetch
    // or churning the feed within the freshness cooldown window.
    if (singleSub == null && !forceRefresh && allSubs.isNotEmpty()) {
      if (subscriptionsFeedLoadingAll && feedJob?.isActive == true) {
        return
      }
      val ageMs = System.currentTimeMillis() - lastSubscriptionsFeedFetchAtMs
      if (cachedSubscriptionVideos.isNotEmpty() &&
        lastSubscriptionsFeedFetchAtMs > 0L &&
        ageMs in 0L until SUBS_AUTO_REFRESH_COOLDOWN_MS &&
        allSubs.size == lastSubscriptionsFeedChannelCount
      ) {
        val stableFiltered = filterShorts(cachedSubscriptionVideos)
        rawFeedVideos = cachedSubscriptionVideos
        val currentState = _uiState.value
        val sameIds =
          currentState.videos.size == stableFiltered.size &&
            currentState.videos.indices.all { currentState.videos[it].videoId == stableFiltered[it].videoId }
        if (!sameIds || currentState.isLoading || currentState.errorMessage != null) {
          _uiState.update {
            it.copy(
              videos = stableFiltered,
              isLoading = false,
              errorMessage = null,
              channelContinuationToken = null,
              isLoadingMore = false,
            )
          }
        }
        return
      }
    }

    feedJob?.cancel()
    loadMoreJob?.cancel()
    subscriptionsFeedLoadingAll = false
    if (allSubs.isEmpty()) {
      rawFeedVideos = emptyList()
      _uiState.update {
        it.copy(
          videos = emptyList(),
          isLoading = false,
          errorMessage = null,
          channelContinuationToken = null,
          isLoadingMore = false,
        )
      }
      return
    }

    val inMemoryCachedSubsFeed =
      if (singleSub == null) normalizeAndSortSubscriptions(cachedSubscriptionVideos, emptyList(), allSubs) else emptyList()

    if (singleSub == null && inMemoryCachedSubsFeed.isNotEmpty()) {
      rawFeedVideos = inMemoryCachedSubsFeed
      val filteredCached = filterShorts(inMemoryCachedSubsFeed)
      val currentState = _uiState.value
      val sameIds =
        currentState.videos.size == filteredCached.size &&
          currentState.videos.indices.all { currentState.videos[it].videoId == filteredCached[it].videoId }
      if (!sameIds || currentState.isLoading || currentState.errorMessage != null) {
        _uiState.update {
          it.copy(
            videos = filteredCached,
            isLoading = false,
            errorMessage = null,
            channelContinuationToken = null,
            isLoadingMore = false,
          )
        }
      }
    } else {
      rawFeedVideos = emptyList()
      _uiState.update {
        it.copy(
          videos = emptyList(),
          isLoading = true,
          errorMessage = null,
          channelContinuationToken = null,
          isLoadingMore = false,
        )
      }
    }

    subscriptionsFeedLoadingAll = singleSub == null
    feedJob =
      viewModelScope.launch {
        try {
          if (singleSub != null) {
            repository
              .fetchChannelVideosPage(singleSub)
              .onSuccess { page ->
                rawFeedVideos = page.videos
                val filtered = filterShorts(page.videos)
                _uiState.update {
                  it.copy(
                    videos = filtered,
                    isLoading = false,
                    channelContinuationToken = page.continuationToken,
                    errorMessage =
                      when {
                        page.videos.isEmpty() -> "No uploads found for ${singleSub.name}"
                        filtered.isEmpty() -> "No full-length videos found (Shorts are hidden in YouTube Options)"
                        else -> null
                      },
                  )
                }
              }.onFailure { err ->
                _uiState.update {
                  it.copy(
                    isLoading = false,
                    errorMessage = err.message ?: "Unable to load channel videos",
                  )
                }
              }
          } else {
            if (inMemoryCachedSubsFeed.isEmpty()) {
              val diskCached = store.loadCachedSubscriptionsFeedAsync()
              if (diskCached.isNotEmpty()) {
                val sortedDisk = normalizeAndSortSubscriptions(diskCached, emptyList(), allSubs)
                cachedSubscriptionVideos = sortedDisk
                rawFeedVideos = sortedDisk
                _uiState.update {
                  it.copy(
                    videos = filterShorts(sortedDisk),
                    isLoading = false,
                    errorMessage = null,
                    channelContinuationToken = null,
                    isLoadingMore = false,
                  )
                }
              }
            }
            repository
              .fetchSubscriptionsFeed(allSubs)
              .onSuccess { items ->
                // Never wipe a populated feed with a transient empty response.
                if (items.isEmpty() && cachedSubscriptionVideos.isNotEmpty()) {
                  lastSubscriptionsFeedFetchAtMs = System.currentTimeMillis()
                  lastSubscriptionsFeedChannelCount = allSubs.size
                  _uiState.update { it.copy(isLoading = false) }
                  return@onSuccess
                }
                val stabilized = normalizeAndSortSubscriptions(items, cachedSubscriptionVideos, allSubs)
                cachedSubscriptionVideos = stabilized
                rawFeedVideos = stabilized
                lastSubscriptionsFeedFetchAtMs = System.currentTimeMillis()
                lastSubscriptionsFeedChannelCount = allSubs.size
                store.saveCachedSubscriptionsFeed(stabilized)
                val filtered = filterShorts(stabilized)
                val currentState = _uiState.value
                val sameIds =
                  currentState.videos.size == filtered.size &&
                    currentState.videos.indices.all { currentState.videos[it].videoId == filtered[it].videoId }
                val nextError =
                  when {
                    stabilized.isEmpty() -> "No recent uploads found for subscribed channels"
                    filtered.isEmpty() -> "No full-length videos found (Shorts are hidden in YouTube Options)"
                    else -> null
                  }
                if (!sameIds || currentState.isLoading || currentState.errorMessage != nextError) {
                  _uiState.update {
                    it.copy(
                      videos = filtered,
                      isLoading = false,
                      channelContinuationToken = null,
                      errorMessage = nextError,
                    )
                  }
                }
              }.onFailure { err ->
                if (rawFeedVideos.isEmpty()) {
                  _uiState.update {
                    it.copy(
                      isLoading = false,
                      errorMessage = err.message ?: "Unable to load subscriptions feed",
                    )
                  }
                }
              }
          }
        } finally {
          if (singleSub == null) {
            subscriptionsFeedLoadingAll = false
          }
        }
      }
  }

  /**
   * Parses both abbreviated relative ("13h ago", "2d ago", "3mo ago") and absolute date strings
   * ("Nov 27, 2026", "27 Nov 2026", "Streamed live on Nov 27, 2026") so subscription sorting
   * never collapses items to epoch 0L.
   */
  private fun parseUploadEpochMs(
    uploadedText: String,
    nowMs: Long = System.currentTimeMillis(),
  ): Long {
    val clean =
      uploadedText
        .replace('\u202F', ' ')
        .replace('\u00A0', ' ')
        .replace(Regex("^(premiered|streamed live on|streamed|uploaded|published)\\s+", RegexOption.IGNORE_CASE), "")
        .trim()
    if (clean.isBlank()) return 0L
    if (clean.contains("just now", ignoreCase = true) || clean.contains("live now", ignoreCase = true)) {
      return nowMs
    }
    val relMatch =
      Regex("""(\d+)\s*(seconds?|secs?|s|minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|wks?|w|months?|mos?|mo|years?|yrs?|y)\s*ago""", RegexOption.IGNORE_CASE)
        .find(clean)
    if (relMatch != null) {
      val amount = relMatch.groupValues[1].toLongOrNull() ?: return 0L
      val unit = relMatch.groupValues[2].lowercase(java.util.Locale.ROOT)
      val unitMs =
        when {
          unit == "s" || unit.startsWith("sec") -> 1_000L
          unit == "m" || unit.startsWith("min") -> 60_000L
          unit == "h" || unit.startsWith("hr") || unit.startsWith("hour") -> 3_600_000L
          unit == "d" || unit.startsWith("day") -> 86_400_000L
          unit == "w" || unit.startsWith("wk") || unit.startsWith("week") -> 7L * 86_400_000L
          unit == "mo" || unit.startsWith("month") -> 30L * 86_400_000L
          unit == "y" || unit.startsWith("yr") || unit.startsWith("year") -> 365L * 86_400_000L
          else -> 0L
        }
      if (unitMs > 0L) return (nowMs - amount * unitMs).coerceAtLeast(1L)
    }
    val datePatterns = listOf("MMM d, yyyy", "MMMM d, yyyy", "d MMM yyyy", "d MMMM yyyy", "yyyy-MM-dd")
    for (pattern in datePatterns) {
      val parsed =
        runCatching {
          val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply { isLenient = true }
          sdf.parse(clean)?.time
        }.getOrNull()
      if (parsed != null && parsed > 0L) return parsed
    }
    return 0L
  }

  /**
   * Stabilizes the subscriptions feed across refreshes:
   * - Backfills missing publishedEpochMs from relative/absolute date strings or previous exact RSS timestamps.
   * - Merges previous items from subscribed channels so a partial/transient refresh never drops channels randomly.
   * - Sorts deterministically (upcoming soonest first, then strictly newest-first, with videoId tie-breaker).
   */
  private fun normalizeAndSortSubscriptions(
    incoming: List<YouTubeVideoItem>,
    existing: List<YouTubeVideoItem>,
    allSubs: List<YouTubeChannelSubscription>,
  ): List<YouTubeVideoItem> {
    val nowMs = System.currentTimeMillis()
    val allowedChannelIds = allSubs.map { it.channelId }.toSet()
    val existingById = existing.associateBy { it.videoId }
    val merged = linkedMapOf<String, YouTubeVideoItem>()

    fun enrich(item: YouTubeVideoItem): YouTubeVideoItem {
      val prev = existingById[item.videoId]
      val parsedNow = parseUploadEpochMs(item.uploadedText, nowMs)
      // Prefer an already-locked timestamp from cache over freshly recomputed relative strings
      // ("2d ago") so videos never shuffle position between refreshes.
      val bestEpoch =
        when {
          prev != null && prev.publishedEpochMs > 0L -> prev.publishedEpochMs
          item.publishedEpochMs > 0L -> item.publishedEpochMs
          parsedNow > 0L -> parsedNow
          else -> 0L
        }
      val bestAvatar = item.channelAvatarUrl.ifBlank { prev?.channelAvatarUrl.orEmpty() }
      return if (bestEpoch != item.publishedEpochMs || bestAvatar != item.channelAvatarUrl) {
        item.copy(publishedEpochMs = bestEpoch, channelAvatarUrl = bestAvatar)
      } else {
        item
      }
    }

    incoming.forEach { item ->
      val enriched = enrich(item)
      merged[enriched.videoId] = enriched
    }
    // Always preserve known uploads from still-subscribed channels so partial refreshes or
    // account-vs-RSS response variations never make channels flicker in and out at a 40-item cliff.
    if (existing.isNotEmpty()) {
      existing.forEach { old ->
        if (old.videoId !in merged && (old.channelId.isBlank() || old.channelId in allowedChannelIds)) {
          merged[old.videoId] = enrich(old)
        }
      }
    }

    return merged.values
      .sortedWith(
        compareByDescending<YouTubeVideoItem> { it.isUpcoming }
          .thenBy { item ->
            when {
              !item.isUpcoming -> 0L
              item.publishedEpochMs > 0L -> item.publishedEpochMs
              else -> Long.MAX_VALUE
            }
          }.thenByDescending { item ->
            if (item.isUpcoming) 0L else item.publishedEpochMs
          }.thenBy { it.videoId },
      ).take(150)
  }

  fun loadMoreChannelVideos() {
    val state = _uiState.value
    val token = state.channelContinuationToken ?: return
    if (state.isLoading || state.isLoadingMore || state.activeSearchLabel.isNotBlank()) return

    if (state.selectedCategory == YouTubeFeedCategory.MUSIC) {
      _uiState.update { it.copy(isLoadingMore = true) }
      loadMoreJob =
        viewModelScope.launch {
          repository
            .fetchMusicFeedPage(continuationToken = token)
            .onSuccess { page ->
              rawFeedVideos = (rawFeedVideos + page.videos).distinctBy { it.videoId }
              val filtered = filterShorts(rawFeedVideos)
              _uiState.update {
                it.copy(
                  videos = filtered,
                  channelContinuationToken = page.continuationToken,
                  isLoadingMore = false,
                )
              }
            }.onFailure {
              _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
      return
    }

    val channelId = state.selectedSubscriptionChannelId ?: return
    val sub = store.subscriptions.value.firstOrNull { it.channelId == channelId } ?: return

    _uiState.update { it.copy(isLoadingMore = true) }
    loadMoreJob =
      viewModelScope.launch {
        repository
          .fetchChannelVideosPage(sub, continuationToken = token)
          .onSuccess { page ->
            rawFeedVideos = (rawFeedVideos + page.videos).distinctBy { it.videoId }
            val filtered = filterShorts(rawFeedVideos)
            _uiState.update {
              it.copy(
                videos = filtered,
                channelContinuationToken = page.continuationToken,
                isLoadingMore = false,
              )
            }
          }.onFailure {
            _uiState.update { it.copy(isLoadingMore = false) }
          }
      }
  }

  fun toggleSubscription(
    channelId: String,
    channelName: String,
  ) {
    if (channelId.isBlank()) {
      _uiState.update { it.copy(statusBanner = "Channel ID not available for this video") }
      return
    }
    val avatar = _uiState.value.channelAvatars[channelId].orEmpty()
    val subscribed = store.toggleSubscription(channelId, channelName, avatarUrl = avatar)
    _uiState.update {
      it.copy(
        statusBanner = if (subscribed) "Subscribed to $channelName" else "Unsubscribed from $channelName",
      )
    }
    if (subscribed) resolveMissingAvatars(listOf(channelId))
    if (_uiState.value.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS) {
      loadSubscriptionsFeed()
    }
  }

  fun removeSubscription(channelId: String) {
    store.removeSubscription(channelId)
    cachedSubscriptionVideos = cachedSubscriptionVideos.filterNot { it.channelId == channelId }
    if (_uiState.value.selectedSubscriptionChannelId == channelId) {
      _uiState.update { it.copy(selectedSubscriptionChannelId = null) }
    }
    if (_uiState.value.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS) {
      loadSubscriptionsFeed(forceRefresh = true)
    }
  }

  fun importSubscriptionsFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(statusBanner = "Importing subscriptions...") }
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val app = getApplication<Application>()
            val rawText =
              app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read selected file")
            val direct = store.parseSubscriptionsText(rawText)
            val resolvedHandles =
              if (direct.isEmpty()) repository.resolveHandlesFromText(rawText) else emptyList()
            val allParsed = (direct + resolvedHandles).distinctBy { it.channelId }
            val added = store.mergeImportedSubscriptions(allParsed)
            Pair(allParsed.size, added)
          }
        }
      result
        .onSuccess { (found, added) ->
          _uiState.update {
            it.copy(
              statusBanner =
                if (found == 0) {
                  "No valid YouTube channels found in file (supports NewPipe JSON, LibreTube JSON, Takeout CSV, OPML)"
                } else {
                  "Imported $added new channel(s) ($found found in file)"
                },
            )
          }
          if (_uiState.value.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS) {
            loadSubscriptionsFeed()
          }
          resolveMissingAvatars(store.subscriptions.value.map { it.channelId })
        }.onFailure { err ->
          _uiState.update { it.copy(statusBanner = "Import failed: ${err.message}") }
        }
    }
  }

  fun exportSubscriptionsToUri(uri: Uri) {
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val app = getApplication<Application>()
            val payload = store.exportSubscriptionsJson()
            app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
              ?: error("Could not write to selected location")
            store.subscriptions.value.size
          }
        }
      result
        .onSuccess { count ->
          _uiState.update { it.copy(statusBanner = "Exported $count subscription(s) as NewPipe JSON") }
        }.onFailure { err ->
          _uiState.update { it.copy(statusBanner = "Export failed: ${err.message}") }
        }
    }
  }

  fun dismissStatusBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  fun openVerificationDialog(videoId: String? = null) {
    val targetUrl =
      if (!videoId.isNullOrBlank()) {
        "https://m.youtube.com/watch?v=$videoId"
      } else {
        "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fm.youtube.com%2F"
      }
    _uiState.update { it.copy(verifyDialogUrl = targetUrl) }
  }

  fun syncAccountSubscriptions(
    silent: Boolean = false,
    forceFeedReload: Boolean = false,
  ) {
    if (!YouTubeAuthHelper.hasAuthenticatedSession()) {
      if (!silent) {
        _uiState.update { it.copy(statusBanner = "Sign in to your YouTube Account first to sync subscriptions") }
      }
      return
    }
    accountSyncJob?.cancel()
    accountSyncJob =
      viewModelScope.launch {
        if (!silent) {
          _uiState.update { it.copy(statusBanner = "Syncing subscriptions from YouTube Account...") }
        }
        repository
          .fetchAccountSubscriptions()
          .onSuccess { synced ->
            val added = store.mergeImportedSubscriptions(synced)
            val syncedAvatars =
              synced
                .filter { it.avatarUrl.isNotBlank() }
                .associate { it.channelId to it.avatarUrl }
            _uiState.update { state ->
              state.copy(
                hasYouTubeSession = true,
                channelAvatars = state.channelAvatars + syncedAvatars,
                statusBanner =
                  if (silent) {
                    state.statusBanner
                  } else if (added > 0) {
                    "Synced $added new channel(s) (${synced.size} total in YouTube Account)"
                  } else {
                    "Subscriptions up to date (${synced.size} channels in YouTube Account)"
                  },
              )
            }
            if ((added > 0 || forceFeedReload) && _uiState.value.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS) {
              if (forceFeedReload || !subscriptionsFeedLoadingAll) {
                loadSubscriptionsFeed(forceRefresh = forceFeedReload)
              }
            } else if (forceFeedReload) {
              refreshCurrent()
            }
            resolveMissingAvatars(store.subscriptions.value.map { it.channelId })
          }.onFailure { err ->
            if (!silent) {
              _uiState.update {
                it.copy(statusBanner = "Subscription sync failed: ${err.message ?: "Unable to fetch channels"}")
              }
            } else if (forceFeedReload && _uiState.value.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS) {
              loadSubscriptionsFeed(_uiState.value.selectedSubscriptionChannelId, forceRefresh = true)
            }
          }
      }
  }

  fun finishVerificationDialog(retryCurrentVideo: Boolean) {
    YouTubeAuthHelper.flushCookies()
    repository.invalidateSessionCaches()
    val hasSession = YouTubeAuthHelper.hasAuthenticatedSession()
    val selected = _uiState.value.selectedVideo
    _uiState.update {
      it.copy(
        verifyDialogUrl = null,
        hasYouTubeSession = hasSession,
      )
    }
    if (hasSession) {
      syncAccountSubscriptions(silent = retryCurrentVideo && selected != null)
      syncAccountPlaylists(silent = true)
      if (_uiState.value.selectedCategory == YouTubeFeedCategory.MUSIC) {
        loadMusicFeed(chipParams = _uiState.value.selectedMusicChipParams, forceRefresh = true)
      } else {
        _uiState.update { it.copy(musicHome = null) }
      }
    }
    if (retryCurrentVideo && selected != null) {
      openVideoSheet(selected)
    }
  }

  fun signOutYouTubeSession() {
    feedJob?.cancel()
    loadMoreJob?.cancel()
    accountSyncJob?.cancel()
    musicCollectionJob?.cancel()
    _uiState.update {
      it.copy(
        hasYouTubeSession = false,
        musicHome = null,
        activeMusicCollection = null,
        musicCollectionDetail = null,
        statusBanner = "Signing out of YouTube...",
      )
    }
    viewModelScope.launch {
      YouTubeAuthHelper.clearYouTubeCookiesAsync()
      withContext(Dispatchers.IO) {
        androidCookieJar.clearYouTubeCookies()
        runCatching {
          val cookieFile = app.video.player.network.AndroidCookieJar.playbackCookieFile(getApplication())
          if (cookieFile.exists()) cookieFile.delete()
        }
      }
      repository.invalidateSessionCaches()
      store.clearAccountPlaylists()
      val remainingSession = YouTubeAuthHelper.hasAuthenticatedSession()
      _uiState.update {
        it.copy(
          hasYouTubeSession = remainingSession,
          musicHome = null,
          activeMusicCollection = null,
          musicCollectionDetail = null,
          statusBanner =
            if (!remainingSession) {
              "Signed out of YouTube session"
            } else {
              "Could not completely clear YouTube session"
            },
        )
      }
      if (_uiState.value.selectedCategory == YouTubeFeedCategory.MUSIC) {
        loadMusicFeed(chipParams = _uiState.value.selectedMusicChipParams, forceRefresh = true)
      }
    }
  }

  fun syncAccountPlaylists(silent: Boolean = false) {
    if (!YouTubeAuthHelper.hasAuthenticatedSession()) {
      if (!silent) {
        _uiState.update { it.copy(statusBanner = "Sign into YouTube in settings to sync account playlists") }
      }
      return
    }
    viewModelScope.launch {
      if (!silent) {
        _uiState.update { it.copy(isLoadingPlaylist = true, statusBanner = "Syncing playlists from YouTube Account...") }
      }
      repository
        .fetchAccountPlaylists()
        .onSuccess { fetched ->
          store.setAccountPlaylists(fetched)
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner =
                if (silent) it.statusBanner
                else "Synced ${fetched.size} playlist(s) from YouTube Account",
            )
          }
        }.onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner = if (silent) it.statusBanner else "Playlist sync failed: ${err.message ?: "Unable to load playlists"}",
            )
          }
        }
    }
  }

  fun openPlaylist(playlist: YouTubePlaylist) {
    _uiState.update { it.copy(selectedPlaylistId = playlist.playlistId, isLoadingPlaylist = playlist.isFromAccount && playlist.videos.isEmpty()) }
    if (playlist.isFromAccount) {
      viewModelScope.launch {
        repository
          .fetchPlaylistVideos(playlist.playlistId)
          .onSuccess { videos ->
            store.updateAccountPlaylistVideos(playlist.playlistId, videos)
            _uiState.update { it.copy(isLoadingPlaylist = false) }
          }.onFailure { err ->
            _uiState.update {
              it.copy(
                isLoadingPlaylist = false,
                statusBanner = "Unable to load playlist: ${err.message ?: "Unknown error"}",
              )
            }
          }
      }
    }
  }

  fun closePlaylist() {
    _uiState.update { it.copy(selectedPlaylistId = null, isLoadingPlaylist = false) }
  }

  fun createCustomPlaylist(
    title: String,
    initialVideo: YouTubeVideoItem? = null,
  ) {
    val isMusicPl = startInMusicOnly || initialVideo?.isYouTubeMusic == true
    val created = store.createCustomPlaylist(title, initialVideo, isMusic = isMusicPl) ?: return
    _uiState.update {
      it.copy(
        statusBanner =
          if (initialVideo != null) {
            "Created \"${created.title}\" and added ${if (isMusicPl) "track" else "video"}"
          } else {
            "Created playlist \"${created.title}\""
          },
      )
    }
  }

  fun deleteCustomPlaylist(playlistId: String) {
    store.deleteCustomPlaylist(playlistId)
    if (_uiState.value.selectedPlaylistId == playlistId) {
      closePlaylist()
    }
  }

  fun importPlaylistFromUrl(urlOrId: String) {
    val playlistId = store.extractPlaylistId(urlOrId)
    if (playlistId == null) {
      _uiState.update {
        it.copy(statusBanner = "Invalid playlist link or ID (example: youtube.com/playlist?list=PL...)")
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPlaylist = true, statusBanner = "Importing playlist from YouTube...") }
      repository
        .fetchPlaylistDetails(playlistId)
        .onSuccess { fetched ->
          val (_, addedVideos) = store.mergeImportedPlaylists(listOf(fetched))
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner =
                "Imported \"${fetched.title}\" (${fetched.videos.size} video(s), $addedVideos new)",
            )
          }
        }.onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner = "Playlist import failed: ${err.message ?: "Unable to fetch playlist"}",
            )
          }
        }
    }
  }

  fun importPlaylistsFromUri(uri: Uri) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoadingPlaylist = true, statusBanner = "Importing playlists...") }
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val app = getApplication<Application>()
            val fallbackTitle =
              resolveDocumentDisplayName(app, uri)
                ?.substringBeforeLast('.')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: "Imported Playlist"
            val rawText =
              app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: error("Could not read selected file")
            val parsed = store.parsePlaylistsImport(rawText, defaultTitle = fallbackTitle)
            val resolvedRemote =
              parsed.remotePlaylistIds.mapNotNull { pid ->
                repository.fetchPlaylistDetails(pid).getOrNull()
              }
            val combined = parsed.playlists + resolvedRemote
            val (importedPlaylists, addedVideos) = store.mergeImportedPlaylists(combined)
            Triple(combined.size, importedPlaylists, addedVideos)
          }
        }
      result
        .onSuccess { (foundPlaylists, importedPlaylists, addedVideos) ->
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner =
                when {
                  foundPlaylists == 0 ->
                    "No valid playlists or YouTube links found (supports JSON, Takeout CSV, M3U, or URLs)"
                  importedPlaylists == 0 ->
                    "All videos from $foundPlaylists playlist(s) are already in your Playlist Vault"
                  else ->
                    "Imported $importedPlaylists playlist(s) ($addedVideos new video(s))"
                },
            )
          }
        }.onFailure { err ->
          _uiState.update {
            it.copy(
              isLoadingPlaylist = false,
              statusBanner = "Playlist import failed: ${err.message}",
            )
          }
        }
    }
  }

  fun exportPlaylistsToUri(uri: Uri) {
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val app = getApplication<Application>()
            val payload = store.exportPlaylistsJson()
            app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
              ?: error("Could not write to selected location")
            (store.customPlaylists.value + store.accountPlaylists.value)
              .distinctBy { it.playlistId }
              .size
          }
        }
      result
        .onSuccess { count ->
          _uiState.update { it.copy(statusBanner = "Exported $count playlist(s) as JSON") }
        }.onFailure { err ->
          _uiState.update { it.copy(statusBanner = "Playlist export failed: ${err.message}") }
        }
    }
  }

  fun exportMusicLibraryToUri(uri: Uri) {
    viewModelScope.launch {
      val result =
        withContext(Dispatchers.IO) {
          runCatching {
            val app = getApplication<Application>()
            val likedSongs = _uiState.value.musicHome?.likedSongs.orEmpty()
            val extra =
              if (likedSongs.isNotEmpty()) {
                listOf(
                  YouTubePlaylist(
                    playlistId = "music_liked_export",
                    title = "Liked Music",
                    videos = likedSongs,
                  ),
                )
              } else {
                emptyList()
              }
            val payload = store.exportPlaylistsJson(extraPlaylists = extra)
            app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(payload) }
              ?: error("Could not write to selected location")
            (store.customPlaylists.value + store.accountPlaylists.value + extra)
              .distinctBy { it.playlistId }
              .size
          }
        }
      result
        .onSuccess { count ->
          _uiState.update { it.copy(statusBanner = "Exported $count YouTube Music playlist(s) as JSON") }
        }.onFailure { err ->
          _uiState.update { it.copy(statusBanner = "YouTube Music export failed: ${err.message}") }
        }
    }
  }

  private fun resolveDocumentDisplayName(
    app: Application,
    uri: Uri,
  ): String? =
    runCatching {
      app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index >= 0) cursor.getString(index) else null
        } else {
          null
        }
      }
    }.getOrNull()

  fun toggleVideoInCustomPlaylist(
    playlistId: String,
    video: YouTubeVideoItem,
  ) {
    val added = store.toggleVideoInCustomPlaylist(playlistId, video)
    val playlistTitle = store.customPlaylists.value.firstOrNull { it.playlistId == playlistId }?.title ?: "Playlist"
    _uiState.update {
      it.copy(
        statusBanner = if (added) "Added to \"$playlistTitle\"" else "Removed from \"$playlistTitle\"",
      )
    }
  }

  fun playPlaylist(
    playlist: YouTubePlaylist,
    startIndex: Int = 0,
    shuffled: Boolean = false,
  ) {
    val rawVideos = playlist.videos
    if (rawVideos.isEmpty()) return
    val videos = if (shuffled) rawVideos.shuffled() else rawVideos
    val idx = if (shuffled) 0 else startIndex.coerceIn(videos.indices)
    val app = getApplication<Application>()
    val allMusic = videos.all { it.isYouTubeMusic }
    val items =
      videos.map { vid ->
        val url = "https://www.youtube.com/watch?v=${vid.videoId}"
        PlaybackItem(
          stableId = "youtube:${vid.videoId}",
          originalUri = url,
          playableUri = url,
          title = vid.title,
          artist = vid.channelName,
          mimeType = if (allMusic) "audio/*" else "video/*",
          artworkUri = vid.thumbnailUrl,
          durationSeconds = vid.durationSeconds.takeIf { it > 0 },
          preferAudioMode = allMusic,
          isYouTubeMusic = vid.isYouTubeMusic,
        )
      }
    if (allMusic) {
      MediaUtils.playAudioQueue(
        context = app,
        queueItems = items,
        startIndex = idx,
        launchSource = "youtube_music",
      )
      return
    }
    val token = PreparedPlaybackLaunchStore.stage(items = items, currentIndex = idx, isExplicitQueue = true)
    val target = videos[idx]
    val canonicalUrl = "https://www.youtube.com/watch?v=${target.videoId}"
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(canonicalUrl)).apply {
        setClass(app, PlayerActivity::class.java)
        putExtra("internal_launch", true)
        putExtra("launch_source", "youtube_tab")
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_QUEUE, true)
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_TOKEN, token)
        putExtra("title", target.title)
        putExtra("filename", "${target.title}.mp4")
        putExtra("playlist_index", idx)
        setDataAndType(Uri.parse(canonicalUrl), "video/*")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    app.startActivity(intent)
  }

  fun retryVideoStream(video: YouTubeVideoItem) {
    if (_uiState.value.requiresBotVerification) {
      YouTubeAuthHelper.flushCookies()
      repository.invalidateSessionCaches()
      _uiState.update {
        it.copy(hasYouTubeSession = YouTubeAuthHelper.hasAuthenticatedSession())
      }
    }
    openVideoSheet(video)
  }

  fun openVideoSheet(video: YouTubeVideoItem) {
    streamJob?.cancel()
    _uiState.update {
      it.copy(
        selectedVideo = video,
        resolvedStream = null,
        sponsorSegments = emptyList(),
        isResolvingStream = true,
        resolveError = null,
        requiresBotVerification = false,
        selectedDescription = "",
        selectedChapters = emptyList(),
        isLoadingDescription = true,
        comments = emptyList(),
        commentsContinuationToken = null,
        isLoadingComments = false,
        commentsError = null,
        relatedVideos = emptyList(),
      )
    }
    commentsJob?.cancel()
    streamJob =
      viewModelScope.launch {
        launch {
          val meta = runCatching { repository.fetchVideoDetailsAndRelated(video.videoId) }.getOrNull()
          if (meta != null) {
            repository.mergeCachedStreamMetadata(
              videoId = video.videoId,
              relatedVideos = meta.relatedVideos,
              description = meta.description,
              chapters = meta.chapters,
            )
          }
          _uiState.update { state ->
            if (state.selectedVideo?.videoId != video.videoId) return@update state
            val desc = meta?.description?.takeIf { it.isNotBlank() } ?: state.selectedDescription
            val rel = meta?.relatedVideos?.takeIf { it.isNotEmpty() } ?: state.relatedVideos
            val resolvedDurationSec =
              state.resolvedStream?.video?.durationSeconds?.takeIf { it > 0 }
                ?: state.selectedVideo.durationSeconds.takeIf { it > 0 }
                ?: video.durationSeconds
            val fetchedChapters =
              meta?.chapters
                .orEmpty()
                .ifEmpty { state.selectedChapters }
                .ifEmpty {
                  YouTubeChapterParser.parse(
                    description = desc,
                    durationSeconds = resolvedDurationSec,
                  )
                }
            val updatedStream =
              state.resolvedStream
                ?.takeIf { it.video.videoId == video.videoId }
                ?.let { cur ->
                  val mergedDesc = desc.ifBlank { cur.description }
                  val mergedChapters = fetchedChapters.ifEmpty { cur.chapters }
                  cur.copy(
                    relatedVideos = rel.ifEmpty { cur.relatedVideos },
                    description = mergedDesc,
                    chapters = mergedChapters,
                  )
                }
            state.copy(
              resolvedStream = updatedStream ?: state.resolvedStream,
              selectedDescription = desc,
              selectedChapters = fetchedChapters,
              isLoadingDescription = false,
              commentsContinuationToken = meta?.commentsContinuationToken ?: state.commentsContinuationToken,
              relatedVideos = rel,
            )
          }
        }
        launch {
          val sbResult = runCatching { sponsorBlockRepository.fetchSegments(video.videoId) }.getOrDefault(emptyList())
          _uiState.update { state ->
            if (state.selectedVideo?.videoId != video.videoId) return@update state
            state.copy(sponsorSegments = sbResult)
          }
        }
        val streamResult = repository.resolveStream(video.videoId, includeMetadata = false)
        streamResult
          .onSuccess { resolved ->
            val mergedVideo =
              if (video.channelId.isBlank() && resolved.video.channelId.isNotBlank()) {
                resolved.video
              } else {
                video
              }
            _uiState.update { state ->
              if (state.selectedVideo?.videoId != video.videoId) return@update state
              val mergedDesc = state.selectedDescription.ifBlank { resolved.description }
              val mergedRelated = state.relatedVideos.ifEmpty { resolved.relatedVideos }
              val mergedChapters =
                resolved.chapters
                  .ifEmpty { state.selectedChapters }
                  .ifEmpty {
                    YouTubeChapterParser.parse(
                      description = mergedDesc,
                      durationSeconds = mergedVideo.durationSeconds,
                    )
                  }
              state.copy(
                selectedVideo = mergedVideo,
                resolvedStream =
                  resolved.copy(
                    description = mergedDesc,
                    relatedVideos = mergedRelated,
                    chapters = mergedChapters,
                  ),
                isResolvingStream = false,
                resolveError = null,
                requiresBotVerification = false,
                selectedDescription = mergedDesc,
                selectedChapters = mergedChapters,
                isLoadingDescription = false,
                relatedVideos = mergedRelated,
              )
            }
            if (resolved.captions.isEmpty()) {
              launch {
                val fallbackCaptions =
                  runCatching { repository.fetchCaptionsFallback(video.videoId) }.getOrDefault(emptyList())
                if (fallbackCaptions.isNotEmpty()) {
                  repository.mergeCachedStreamMetadata(videoId = video.videoId, captions = fallbackCaptions)
                  _uiState.update { state ->
                    if (state.selectedVideo?.videoId != video.videoId) return@update state
                    val cur = state.resolvedStream?.takeIf { it.video.videoId == video.videoId } ?: return@update state
                    state.copy(resolvedStream = cur.copy(captions = cur.captions.ifEmpty { fallbackCaptions }))
                  }
                }
              }
            }
          }.onFailure { err ->
            val (botRequired, message) = formatStreamFailure(err, "Failed to extract ad-free stream")
            _uiState.update { state ->
              if (state.selectedVideo?.videoId != video.videoId) return@update state
              state.copy(
                isResolvingStream = false,
                requiresBotVerification = botRequired,
                resolveError = message,
              )
            }
          }
      }
  }

  fun closeVideoSheet() {
    streamJob?.cancel()
    commentsJob?.cancel()
    _uiState.update {
      it.copy(
        selectedVideo = null,
        resolvedStream = null,
        sponsorSegments = emptyList(),
        isResolvingStream = false,
        resolveError = null,
        requiresBotVerification = false,
        selectedDescription = "",
        selectedChapters = emptyList(),
        isLoadingDescription = false,
        comments = emptyList(),
        commentsContinuationToken = null,
        isLoadingComments = false,
        commentsError = null,
      )
    }
  }

  fun loadComments(reset: Boolean = false) {
    val activeState = _uiState.value
    val activeVideoId = activeState.selectedVideo?.videoId ?: return
    val token = activeState.commentsContinuationToken ?: return
    if (!reset && activeState.isLoadingComments) return
    if (reset) commentsJob?.cancel()

    commentsJob =
      viewModelScope.launch {
        _uiState.update { state ->
          if (state.selectedVideo?.videoId != activeVideoId) return@update state
          state.copy(
            isLoadingComments = true,
            commentsError = null,
            comments = if (reset) emptyList() else state.comments,
          )
        }
        repository.fetchVideoComments(token)
          .onSuccess { page ->
            _uiState.update { state ->
              if (state.selectedVideo?.videoId != activeVideoId) return@update state
              val existingIds = state.comments.mapTo(HashSet()) { it.id }
              val merged =
                if (reset) {
                  page.comments
                } else {
                  state.comments + page.comments.filter { it.id !in existingIds }
                }
              state.copy(
                comments = merged,
                commentsContinuationToken = page.continuationToken,
                isLoadingComments = false,
                commentsError = null,
              )
            }
          }.onFailure { err ->
            _uiState.update { state ->
              if (state.selectedVideo?.videoId != activeVideoId) return@update state
              state.copy(
                isLoadingComments = false,
                commentsError = err.message ?: "Failed to load comments",
              )
            }
          }
      }
  }

  fun onVideoCardClick(video: YouTubeVideoItem) {
    if (store.config.value.askQualityOnPlay) {
      openVideoSheet(video)
    } else {
      playQuickBest(video)
    }
  }

  fun playQuickBest(video: YouTubeVideoItem) {
    streamJob?.cancel()
    _uiState.update {
      it.copy(
        selectedVideo = video,
        resolvedStream = null,
        isResolvingStream = true,
        resolveError = null,
        requiresBotVerification = false,
      )
    }
    streamJob =
      viewModelScope.launch {
        repository
          .resolveStream(video.videoId)
          .onSuccess { resolved ->
            val preferred = pickPreferredQuality(resolved.qualities, store.config.value.preferredQualityHeight)
            if (preferred != null) {
              closeVideoSheet()
              launchPlayback(resolved.video, preferred, resolved.qualities, resolvedStreamOverride = resolved)
            } else {
              _uiState.update {
                it.copy(resolvedStream = resolved, isResolvingStream = false, resolveError = "No playable stream found")
              }
            }
          }.onFailure { err ->
            val (botRequired, message) = formatStreamFailure(err, "Failed to load video stream")
            _uiState.update {
              it.copy(
                isResolvingStream = false,
                requiresBotVerification = botRequired,
                resolveError = message,
              )
            }
          }
      }
  }

  private fun formatStreamFailure(
    err: Throwable,
    fallbackMessage: String,
  ): Pair<Boolean, String> {
    val botRequired = err is YouTubeBotCheckRequiredException
    val msg =
      if (botRequired) {
        "YouTube requested verification on this network (${err.reason}). Verify or sign in once below, then tap Done & Retry.\nHint: If you're already signed in, try switching networks (Wi-Fi ↔ mobile data or toggle Airplane mode) or sign out and sign back in."
      } else {
        err.message ?: fallbackMessage
      }
    return botRequired to msg
  }

  fun launchPlayback(
    video: YouTubeVideoItem,
    quality: YouTubeQualityOption,
    availableQualities: List<YouTubeQualityOption> =
      _uiState.value.resolvedStream
        ?.takeIf { it.video.videoId == video.videoId }
        ?.qualities
        .orEmpty(),
    resolvedStreamOverride: YouTubeStreamResult? = null,
    descriptionOverride: String? = null,
    chaptersOverride: List<YouTubeChapter> = emptyList(),
    rememberSelection: Boolean = false,
    startPositionSeconds: Long? = null,
  ) {
    if (rememberSelection && store.config.value.rememberQuality && !quality.isAudioOnly && quality.height > 0) {
      store.updateConfig { it.copy(preferredQualityHeight = quality.height) }
    }
    store.recordWatch(if (startInMusicOnly) video.copy(isYouTubeMusic = true) else video)
    if (_uiState.value.selectedCategory == YouTubeFeedCategory.HISTORY) {
      rawFeedVideos = store.history.value.filter { it.isYouTubeMusic == startInMusicOnly }
      _uiState.update { it.copy(videos = filterShorts(rawFeedVideos)) }
    }

    val app = getApplication<Application>()
    val activeState = _uiState.value
    val activeStream =
      resolvedStreamOverride?.takeIf { it.video.videoId == video.videoId }
        ?: activeState.resolvedStream?.takeIf { it.video.videoId == video.videoId }
    val description =
      descriptionOverride?.takeIf { it.isNotBlank() }
        ?: activeState.selectedDescription.ifBlank { activeStream?.description.orEmpty() }
    val resolvedChapters =
      chaptersOverride
        .ifEmpty { activeStream?.chapters.orEmpty() }
        .ifEmpty {
          activeState.selectedChapters.takeIf { activeState.selectedVideo?.videoId == video.videoId }.orEmpty()
        }.ifEmpty {
          YouTubeChapterParser.parse(
            description = description,
            durationSeconds = video.durationSeconds,
          )
        }
    val canonicalYoutubeUrl = "https://www.youtube.com/watch?v=${video.videoId}"
    val resolvedUrls = streamProxy.registerQualityUrls(quality, activeStream?.audioTracks.orEmpty())
    val initialVideoQualityLabel =
      if (quality.isAudioOnly) {
        YouTubePlaybackResolver.pickPreferredVideoQualityLabel(
          app,
          availableQualities,
          store.config.value.preferredQualityHeight,
        )
      } else {
        quality.label
      }

    val primaryItem =
      PlaybackItem(
        stableId = "youtube:${video.videoId}",
        originalUri = canonicalYoutubeUrl,
        playableUri = resolvedUrls.playableUri,
        title = video.title,
        artist = video.channelName,
        mimeType = if (quality.isAudioOnly) "audio/*" else "video/*",
        headers = resolvedUrls.headers,
        artworkUri = video.thumbnailUrl,
        durationSeconds = video.durationSeconds.takeIf { it > 0 },
        externalAudioUrl = resolvedUrls.externalAudioUrl,
        youtubeQualities = availableQualities,
        selectedYoutubeQualityLabel = quality.label,
        youtubeAudioTracks = resolvedUrls.audioTracks,
        youtubeCaptions = activeStream?.captions.orEmpty(),
        youtubeDescription = description,
        youtubeChapters = resolvedChapters,
        preferAudioMode = quality.isAudioOnly,
        preferredYoutubeVideoQualityLabel = initialVideoQualityLabel,
      )

    if (quality.isAudioOnly) {
      MediaUtils.playAudioQueue(
        context = app,
        queueItems = listOf(primaryItem),
        startIndex = 0,
        launchSource = "youtube_tab",
      )
      return
    }

    val relatedQueue =
      if (store.config.value.autoPlayNext) {
        activeState.relatedVideos
          .ifEmpty { activeStream?.relatedVideos.orEmpty() }
          .asSequence()
          .filter { it.videoId.isNotBlank() && it.videoId != video.videoId }
          .distinctBy { it.videoId }
          .take(10)
          .map { rel ->
            val relUrl = "https://www.youtube.com/watch?v=${rel.videoId}"
            PlaybackItem(
              stableId = "youtube:${rel.videoId}",
              originalUri = relUrl,
              playableUri = relUrl,
              title = rel.title,
              artist = rel.channelName,
              mimeType = "video/*",
              artworkUri = rel.thumbnailUrl,
              durationSeconds = rel.durationSeconds.takeIf { it > 0 },
            )
          }.toList()
      } else {
        emptyList()
      }

    val queueItems = listOf(primaryItem) + relatedQueue
    val token = PreparedPlaybackLaunchStore.stage(items = queueItems, currentIndex = 0, isExplicitQueue = true)
    val intent =
      Intent(Intent.ACTION_VIEW, Uri.parse(canonicalYoutubeUrl)).apply {
        setClass(app, PlayerActivity::class.java)
        putExtra("internal_launch", true)
        putExtra("launch_source", "youtube_tab")
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_QUEUE, true)
        putExtra(PlayerActivity.EXTRA_PREPARED_PLAYBACK_TOKEN, token)
        putExtra("title", video.title)
        putExtra("filename", "${video.title}.mp4")
        putExtra("playlist_index", 0)
        if (startPositionSeconds != null && startPositionSeconds >= 0L) {
          putExtra(PlayerActivity.EXTRA_START_POSITION_SECONDS, startPositionSeconds.toDouble())
        }
        setDataAndType(Uri.parse(canonicalYoutubeUrl), "video/*")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    app.startActivity(intent)
  }

  fun downloadVideoQuality(
    video: YouTubeVideoItem,
    quality: YouTubeQualityOption,
    captionsOverride: List<YouTubeCaptionTrack> = emptyList(),
  ) {
    val captions =
      captionsOverride.ifEmpty {
        _uiState.value.resolvedStream
          ?.takeIf { it.video.videoId == video.videoId }
          ?.captions
          .orEmpty()
      }
    downloadHelper.enqueueDownload(video, quality, captions)
    _uiState.update { it.copy(statusBanner = "Downloading ${video.title} (${quality.label})") }
  }

  fun quickDownloadVideo(video: YouTubeVideoItem) {
    if (video.videoId.isBlank()) return
    _uiState.update { it.copy(statusBanner = "Preparing download for \"${video.title}\"...") }
    viewModelScope.launch {
      repository
        .resolveStream(video.videoId, includeMetadata = false, requireDirectStreams = true)
        .onSuccess { resolved ->
          val paired = pairMissingAudio(resolved.qualities)
          val nonHls = paired.filterNot { it.isHls }
          val withAudio = nonHls.filter { it.isAudioOnly || !it.audioUrl.isNullOrBlank() || isProgressiveItag(it.videoUrl) }
          val pool = withAudio.ifEmpty { nonHls }
          val targetHeight = store.config.value.preferredQualityHeight
          val picked =
            if (targetHeight == 0) {
              pool.firstOrNull { it.isAudioOnly } ?: pool.firstOrNull()
            } else if (targetHeight > 0) {
              pool.firstOrNull { !it.isAudioOnly && it.height == targetHeight }
                ?: pool.filter { !it.isAudioOnly && it.height <= targetHeight }.maxByOrNull { it.height }
                ?: pool.firstOrNull { !it.isAudioOnly }
                ?: pool.firstOrNull()
            } else {
              pool.filter { !it.isAudioOnly && it.height <= 720 }.maxByOrNull { it.height }
                ?: pool.firstOrNull { !it.isAudioOnly }
                ?: pool.firstOrNull()
            }
          if (picked == null) {
            openVideoSheet(video)
            return@onSuccess
          }
          downloadHelper.enqueueDownload(resolved.video, picked, resolved.captions)
          _uiState.update { it.copy(statusBanner = "Downloading ${resolved.video.title} (${picked.label})") }
        }.onFailure { err ->
          if (err is YouTubeBotCheckRequiredException) {
            openVideoSheet(video)
          } else {
            _uiState.update {
              it.copy(statusBanner = "Download failed: ${err.message ?: "Unable to resolve stream"}")
            }
          }
        }
    }
  }

  fun quickPlayAudioMode(video: YouTubeVideoItem) {
    if (video.videoId.isBlank()) return
    _uiState.update { it.copy(statusBanner = "Opening \"${video.title}\" in Audio Mode...") }
    viewModelScope.launch {
      repository
        .resolveStream(
          video.videoId,
          includeMetadata = true,
          preferHighBitrateAudio = store.config.value.preferHighQualityYouTubeAudio,
        )
        .onSuccess { baseResolved ->
          val resolved =
            if (baseResolved.video.isLive) {
              baseResolved
            } else {
              YouTubePlaybackResolver.maybeApplyJioSaavnToAudioStream(
                resolvedStream = baseResolved,
                fallbackTitle = video.title,
                fallbackArtist = video.channelName,
                fallbackDurationSeconds = video.durationSeconds,
              )
            }
          val audioOption =
            resolved.qualities.firstOrNull { it.isAudioOnly }
              ?: pickPreferredQuality(resolved.qualities, 0)
          if (audioOption == null) {
            openVideoSheet(video)
            return@onSuccess
          }
          launchPlayback(
            video = resolved.video,
            quality = audioOption.copy(isAudioOnly = true),
            availableQualities = resolved.qualities,
            resolvedStreamOverride = resolved,
          )
        }.onFailure { err ->
          if (err is YouTubeBotCheckRequiredException) {
            openVideoSheet(video)
          } else {
            _uiState.update {
              it.copy(statusBanner = "Unable to open audio: ${err.message ?: "Stream failed"}")
            }
          }
        }
    }
  }

  fun playDownloadedVideo(download: AppDownload) {
    val app = getApplication<Application>()
    val contentUri = download.entity.stagingPath?.takeIf { it.startsWith("content://") }
    val source =
      when {
        download.isPlayable -> download.file.absolutePath
        contentUri != null -> contentUri
        else -> {
          _uiState.update { it.copy(statusBanner = "Downloaded file not found on device") }
          return
        }
      }
    MediaUtils.playFile(
      source = source,
      context = app,
      launchSource = "youtube_downloads",
      title = download.displayTitle,
      subtitles = if (download.isPlayable) downloadManager.sidecarSubtitles(download).map { Uri.fromFile(it) } else emptyList(),
      posterUrl = download.entity.posterUrl,
      isAudio = download.entity.isAudio,
    )
  }

  fun deleteDownloadedVideo(download: AppDownload) {
    downloadHelper.cancel(download.id)
    downloadManager.remove(download, deleteFile = true)
  }

  fun pauseDownloadedVideo(download: AppDownload) {
    if (downloadHelper.handlesDownload(download.id)) {
      downloadHelper.pause(download.id)
    } else {
      downloadManager.pause(download.id)
    }
  }

  fun resumeDownloadedVideo(download: AppDownload) {
    if (downloadHelper.handlesDownload(download.id)) {
      downloadHelper.resume(download.id)
    } else {
      downloadManager.resume(download.id)
    }
  }

  fun retryDownloadedVideo(download: AppDownload) {
    downloadManager.retry(download.id)
  }

  fun cancelDownloadedVideo(download: AppDownload) {
    if (downloadHelper.handlesDownload(download.id)) {
      downloadHelper.cancel(download.id)
    } else {
      downloadManager.cancel(download.id)
    }
  }

  private fun isProgressiveItag(url: String): Boolean {
    val itag = Regex("""[?&]itag=(\d+)""").find(url)?.groupValues?.getOrNull(1) ?: return false
    return itag in setOf("18", "22", "37", "38", "43", "44", "45", "46")
  }

  private fun pairMissingAudio(qualities: List<YouTubeQualityOption>): List<YouTubeQualityOption> {
    val audioPool = qualities.filter { it.isAudioOnly && !it.isHls && it.videoUrl.isNotBlank() }
    if (audioPool.isEmpty()) return qualities
    val m4aBest = audioPool.filter { it.mimeType?.contains("mp4", true) == true }.maxByOrNull { it.videoContentLength }
    val webmBest = audioPool.filter { it.mimeType?.contains("webm", true) == true }.maxByOrNull { it.videoContentLength }
    val anyBest = m4aBest ?: webmBest ?: audioPool.first()
    return qualities.map { q ->
      if (q.isAudioOnly || q.isHls || !q.audioUrl.isNullOrBlank() || isProgressiveItag(q.videoUrl)) {
        q
      } else {
        val chosenAudio =
          if (q.mimeType?.contains("webm", true) == true) webmBest ?: anyBest
          else m4aBest ?: anyBest
        q.copy(
          audioUrl = chosenAudio.videoUrl,
          audioMimeType = chosenAudio.mimeType,
          audioContentLength = chosenAudio.videoContentLength,
        )
      }
    }
  }

  fun openDownloadPicker(video: YouTubeVideoItem) {
    if (video.videoId.isBlank()) return
    downloadPickerJob?.cancel()
    _uiState.update {
      it.copy(
        downloadPickerVideo = video,
        downloadPickerQualities = emptyList(),
        downloadPickerCaptions = emptyList(),
        isLoadingDownloadPicker = true,
        downloadPickerError = null,
      )
    }
    downloadPickerJob =
      viewModelScope.launch {
        var result = repository.resolveStream(video.videoId, includeMetadata = false, requireDirectStreams = true)
        var resolved = result.getOrNull()
        if (resolved != null && resolved.qualities.none { !it.isHls }) {
          val retryResult =
            repository.resolveStream(
              video.videoId,
              forceRefresh = true,
              includeMetadata = false,
              requireDirectStreams = true,
            )
          if (retryResult.isSuccess) {
            result = retryResult
            resolved = retryResult.getOrNull()
          }
        }
        result
          .onSuccess { stream ->
            val paired = pairMissingAudio(stream.qualities)
            val direct = paired.filterNot { it.isHls }
            val downloadable = direct.ifEmpty { paired }
            _uiState.update { state ->
              if (state.downloadPickerVideo?.videoId != video.videoId) return@update state
              state.copy(
                downloadPickerVideo = stream.video,
                downloadPickerQualities = downloadable,
                downloadPickerCaptions = stream.captions,
                isLoadingDownloadPicker = false,
                downloadPickerError =
                  if (downloadable.isEmpty()) {
                    "No downloadable streams found for this video. Try Retry."
                  } else {
                    null
                  },
              )
            }
          }.onFailure { err ->
            val (_, message) = formatStreamFailure(err, "Unable to load resolution options")
            _uiState.update { state ->
              if (state.downloadPickerVideo?.videoId != video.videoId) return@update state
              state.copy(
                isLoadingDownloadPicker = false,
                downloadPickerError = message,
              )
            }
          }
      }
  }

  fun closeDownloadPicker() {
    downloadPickerJob?.cancel()
    _uiState.update {
      it.copy(
        downloadPickerVideo = null,
        downloadPickerQualities = emptyList(),
        downloadPickerCaptions = emptyList(),
        isLoadingDownloadPicker = false,
        downloadPickerError = null,
      )
    }
  }

  fun toggleSaved(video: YouTubeVideoItem) {
    store.toggleSaved(video)
    if (_uiState.value.selectedCategory == YouTubeFeedCategory.SAVED) {
      rawFeedVideos = store.saved.value
      _uiState.update { it.copy(videos = filterShorts(rawFeedVideos)) }
    }
  }

  private fun YouTubeMusicFeedbackEntry.toMusicVideoItem(): YouTubeVideoItem =
    YouTubeVideoItem(
      videoId = videoId,
      title = title.ifBlank { if (isYouTubeMusic) "YouTube Music" else "YouTube" },
      channelName = channelName.ifBlank { if (isYouTubeMusic) "YouTube Music" else "YouTube" },
      channelId = channelId,
      thumbnailUrl = thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" },
      isYouTubeMusic = isYouTubeMusic,
    )

  fun restoreDislikedMusicTrack(entry: YouTubeMusicFeedbackEntry) {
    store.setMusicRating(entry.toMusicVideoItem(), null)
    viewModelScope.launch {
      repository.sendYouTubeMusicRating(entry.videoId, null)
    }
    _uiState.update { it.copy(statusBanner = "Restored \"${entry.title}\" to recommendations") }
  }

  fun likeDislikedMusicTrack(entry: YouTubeMusicFeedbackEntry) {
    store.setMusicRating(entry.toMusicVideoItem(), YouTubeMusicFeedbackRating.LIKE)
    viewModelScope.launch {
      repository.sendYouTubeMusicRating(entry.videoId, YouTubeMusicFeedbackRating.LIKE)
    }
    _uiState.update { it.copy(statusBanner = "Liked \"${entry.title}\" • Recommended next time") }
  }

  fun playDislikedMusicTrack(entry: YouTubeMusicFeedbackEntry) {
    val item = entry.toMusicVideoItem()
    if (startInMusicOnly || entry.isYouTubeMusic) {
      playMusicTracks(listOf(item), startIndex = 0, expandWithRadio = false)
    } else {
      openVideoSheet(item)
    }
  }

  fun clearAllDislikedMusic() {
    val clearedIds = store.clearAllDislikedMusic(onlyMusic = startInMusicOnly)
    if (clearedIds.isEmpty()) return
    viewModelScope.launch {
      clearedIds.forEach { videoId ->
        repository.sendYouTubeMusicRating(videoId, null)
      }
    }
    val noun = if (startInMusicOnly) "songs" else "videos"
    _uiState.update { it.copy(statusBanner = "Restored ${clearedIds.size} disliked $noun") }
  }

  fun openSettingsSheet() {
    _uiState.update { it.copy(showSettingsSheet = true) }
  }

  fun closeSettingsSheet() {
    _uiState.update { it.copy(showSettingsSheet = false) }
  }

  fun updateConfig(transform: (YouTubeTabConfig) -> YouTubeTabConfig) {
    val previous = store.config.value
    store.updateConfig(transform)
    val updated = store.config.value
    if (previous.autoShowSubtitles && !updated.autoShowSubtitles) {
      val currentItem = PlaybackSession.state.value.currentItem
      if (currentItem != null && YouTubePlaybackResolver.isYouTubeItem(currentItem)) {
        PlaybackSession.setPropertyInt("sid", 0)
        PlaybackSession.setPropertyBoolean("sub-visibility", false)
      }
    }
  }

  fun clearHistory() {
    store.clearHistory(onlyMusic = startInMusicOnly)
    if (_uiState.value.selectedCategory == YouTubeFeedCategory.HISTORY) {
      rawFeedVideos = emptyList()
      _uiState.update { it.copy(videos = emptyList(), errorMessage = null) }
    }
  }

  fun clearSubscriptions() {
    val count = store.subscriptions.value.size
    feedJob?.cancel()
    loadMoreJob?.cancel()
    accountSyncJob?.cancel()
    cachedSubscriptionVideos = emptyList()
    lastSubscriptionsFeedFetchAtMs = 0L
    lastSubscriptionsFeedChannelCount = 0
    subscriptionsFeedLoadingAll = false
    store.clearSubscriptions()
    _uiState.update { state ->
      val onSubs = state.selectedCategory == YouTubeFeedCategory.SUBSCRIPTIONS && state.activeSearchLabel.isBlank()
      if (onSubs) rawFeedVideos = emptyList()
      state.copy(
        selectedSubscriptionChannelId = null,
        channelContentMode = YouTubeChannelContentMode.VIDEOS,
        channelPlaylists = emptyList(),
        channelPlaylistsContinuationToken = null,
        activeChannelPlaylist = null,
        videos = if (onSubs) emptyList() else state.videos,
        isLoading = if (onSubs) false else state.isLoading,
        isLoadingMore = if (onSubs) false else state.isLoadingMore,
        channelContinuationToken = if (onSubs) null else state.channelContinuationToken,
        errorMessage = if (onSubs) null else state.errorMessage,
        statusBanner = if (count > 0) "Cleared $count subscription(s)" else state.statusBanner,
      )
    }
  }

  fun resolveAutoQualityOption(options: List<YouTubeQualityOption>): YouTubeQualityOption? =
    pickPreferredQuality(options, store.config.value.preferredQualityHeight)

  private fun pickPreferredQuality(
    options: List<YouTubeQualityOption>,
    targetHeight: Int,
  ): YouTubeQualityOption? =
    YouTubeQualityPicker.pickPreferredQuality(getApplication(), options, targetHeight)

  private fun pickAutoQuality(options: List<YouTubeQualityOption>): YouTubeQualityOption? =
    YouTubeQualityPicker.pickAutoQuality(getApplication(), options)

  fun startMusicRecognition() {
    recognitionJob?.cancel()
    recognitionJob =
      viewModelScope.launch {
        _musicRecognitionState.value = MusicRecognitionUiState.Listening()
        var matchedTrack: RecognizedMusicTrack? = null
        var errorMessage: String? = null
        try {
          withContext(Dispatchers.IO) {
            musicRecognizer.recordAudioProgressive(
              onAmplitude = { elapsedMs, level ->
                val current = _musicRecognitionState.value
                if (current is MusicRecognitionUiState.Listening) {
                  _musicRecognitionState.value =
                    current.copy(
                      elapsedSec = (elapsedMs / 1000L).toInt().coerceIn(0, 10),
                      level = level,
                    )
                }
              },
              onCheckpoint = { samples, elapsedMs, isFinal ->
                _musicRecognitionState.value =
                  MusicRecognitionUiState.Listening(
                    elapsedSec = (elapsedMs / 1000L).toInt().coerceIn(0, 10),
                    level = (_musicRecognitionState.value as? MusicRecognitionUiState.Listening)?.level ?: 0f,
                    statusText = "Matching song fingerprint…",
                  )
                when (val outcome = musicRecognizer.recognizeSample(samples)) {
                  is MusicRecognitionResult.Matched -> {
                    matchedTrack = outcome.track
                    true
                  }
                  is MusicRecognitionResult.Error -> {
                    if (isFinal) errorMessage = outcome.message
                    isFinal
                  }
                  is MusicRecognitionResult.NoMatch -> {
                    if (!isFinal) {
                      _musicRecognitionState.value =
                        MusicRecognitionUiState.Listening(
                          elapsedSec = (elapsedMs / 1000L).toInt().coerceIn(0, 10),
                          level = (_musicRecognitionState.value as? MusicRecognitionUiState.Listening)?.level ?: 0f,
                          statusText = "Listening closely…",
                        )
                    }
                    false
                  }
                }
              },
            )
          }
        } catch (cancel: kotlin.coroutines.cancellation.CancellationException) {
          throw cancel
        } catch (err: Exception) {
          errorMessage = err.message ?: "Unable to record audio"
        }

        val resolved = matchedTrack
        if (resolved == null) {
          _musicRecognitionState.value =
            MusicRecognitionUiState.Failed(
              errorMessage ?: "No matching song found. Try moving closer to the speaker.",
            )
          return@launch
        }

        _musicRecognitionState.value =
          MusicRecognitionUiState.Matched(
            recognized = resolved,
            youtubeMatches = emptyList(),
            isSearchingYouTube = true,
          )

        val query = listOf(resolved.title, resolved.artist).filter { it.isNotBlank() }.joinToString(" ")
        val ytMatches =
          repository
            .searchYouTubeMusic(query = query, filter = YouTubeMusicSearchFilter.SONGS)
            .map { data ->
              buildList<YouTubeVideoItem> {
                (data.topResult as? YouTubeMusicShelfItem.Track)?.video?.let(::add)
                data.shelves.forEach { shelf ->
                  shelf.items.forEach { shelfItem ->
                    (shelfItem as? YouTubeMusicShelfItem.Track)?.video?.let(::add)
                  }
                }
              }.filter { it.videoId.isNotBlank() }.distinctBy { it.videoId }.take(6)
            }.getOrDefault(emptyList())

        _musicRecognitionState.value =
          MusicRecognitionUiState.Matched(
            recognized = resolved,
            youtubeMatches = ytMatches,
            isSearchingYouTube = false,
          )
      }
  }

  fun cancelMusicRecognition() {
    recognitionJob?.cancel()
    recognitionJob = null
    _musicRecognitionState.value = MusicRecognitionUiState.Hidden
  }

  fun notifyMicrophonePermissionDenied() {
    cancelMusicRecognition()
    _uiState.update {
      it.copy(statusBanner = "Microphone permission is required to identify songs")
    }
  }

  fun searchRecognizedSongInMusic(track: RecognizedMusicTrack) {
    val query = listOf(track.title, track.artist).filter { it.isNotBlank() }.joinToString(" ").trim()
    cancelMusicRecognition()
    if (query.isBlank()) return
    _uiState.update {
      it.copy(
        selectedCategory = YouTubeFeedCategory.MUSIC,
        musicSearchFilter = YouTubeMusicSearchFilter.SONGS,
      )
    }
    search(query)
  }

  override fun onCleared() {
    recognitionJob?.cancel()
    super.onCleared()
  }
}
