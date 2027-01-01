/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.browser.movies

import androidx.compose.material3.TooltipAnchorPosition
import app.video.player.ui.components.AppTooltipIconButton

import android.content.Intent
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import app.video.player.ui.theme.neoBrutalShadow
import app.video.player.ui.theme.retroHardShadow
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.video.player.R
import app.video.player.database.entities.PlaybackStateEntity
import app.video.player.domain.media.model.Video
import app.video.player.domain.movies.MovieClassifier
import app.video.player.domain.movies.MovieMetadata
import app.video.player.domain.movies.MovieMetadataRepository
import app.video.player.domain.playbackstate.repository.PlaybackStateRepository
import app.video.player.domain.thumbnail.OnlineMoviePosterRepository
import app.video.player.domain.thumbnail.ThumbnailRepository
import app.video.player.preferences.BrowserPreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.presentation.components.RemoteImage
import app.video.player.repository.MediaFileRepository
import app.video.player.repository.wyzie.WyzieSearchRepository
import app.video.player.repository.wyzie.WyzieTmdbResult
import app.video.player.utils.media.MediaInfoParser
import app.video.player.ui.browser.LocalNavigationBarHeight
import app.video.player.ui.browser.dialogs.DeleteConfirmationDialog
import app.video.player.ui.browser.videolist.videoPlaybackIdentifiers
import app.video.player.ui.components.AppToast as Toast
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.mediainfo.MediaInfoActivity
import app.video.player.ui.mediainfo.overviewBadges
import app.video.player.ui.player.controls.components.MediaFormatBadges
import app.video.player.ui.player.resolutionBadge
import app.video.player.ui.player.videoToFormatBadges
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.NavigationBackHandler as BackHandler
import app.video.player.ui.utils.popSafely
import app.video.player.utils.history.RecentlyPlayedOps
import app.video.player.utils.media.MediaInfoOps
import app.video.player.utils.media.MediaUtils
import app.video.player.utils.media.PlaybackStateEvents
import app.video.player.utils.media.PlaybackStateOps
import app.video.player.utils.permission.PermissionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.io.File

private data class EpisodePlaybackStatus(
  val progress: Float,
  val isWatched: Boolean,
  val lastPlayedTimestamp: Long,
  val timeRemainingSeconds: Long = 0L,
)

/**
 * Rich Movie / Series Details Screen
 * Displays cinematic backdrop, online metadata badges, expandable synopsis from TMDB/Cinemeta,
 * top action bar (Refresh, Edit, Watched Toggle, Delete), prominent active-episode Play button
 * (green when all episodes are watched), season selector tabs, and episode cards with stills & overviews.
 */
@Serializable
data class MovieDetailsScreen(
  val videoPath: String,
) : Screen {

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backStack = LocalBackStack.current
    val coroutineScope = rememberCoroutineScope()
    val movieMetadataRepo = koinInject<MovieMetadataRepository>()
    val wyzieSearchRepository = koinInject<WyzieSearchRepository>()
    val onlineMoviePosterRepo = koinInject<OnlineMoviePosterRepository>()
    val browserPreferences = koinInject<BrowserPreferences>()
    val showFormatBadges by browserPreferences.showMovieDetailsFormatBadges.collectAsState()
    val thumbnailRepository = koinInject<ThumbnailRepository>()
    val playbackStateRepo = koinInject<PlaybackStateRepository>()

    val initialQuickVideo = remember(videoPath) {
      MediaFileRepository.createQuickVideo(File(videoPath))
    }
    var video by remember(videoPath) { mutableStateOf(initialQuickVideo) }
    var metadata by remember(videoPath) {
      mutableStateOf(initialQuickVideo?.let { movieMetadataRepo.getMemoryCachedMetadata(it) })
    }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoadingEpisodes by remember { mutableStateOf(false) }
    var isWatched by remember { mutableStateOf(false) }
    var singleMovieStatus by remember(videoPath) { mutableStateOf<EpisodePlaybackStatus?>(null) }
    var seriesEpisodes by remember {
      mutableStateOf<List<Pair<Video, MovieClassifier.SeriesEpisodeInfo>>>(emptyList())
    }
    var episodeStatusMap by remember { mutableStateOf<Map<String, EpisodePlaybackStatus>>(emptyMap()) }
    var selectedSeason by remember { mutableIntStateOf(1) }
    var seasonInitialized by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showFixMatchDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeRefreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
      var resumedOnce = false
      val observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          if (resumedOnce) {
            resumeRefreshTick++
          } else {
            resumedOnce = true
          }
        }
      }
      lifecycleOwner.lifecycle.addObserver(observer)
      onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun computePlaybackSnapshot(
      resolved: Video,
      episodes: List<Pair<Video, MovieClassifier.SeriesEpisodeInfo>>,
    ) {
      withContext(Dispatchers.IO) {
        val threshold = browserPreferences.watchedThreshold.get()
        val statesByTitle = playbackStateRepo.getAllPlaybackStates().associateBy { it.mediaTitle }
        val recentByKey = buildMap {
          RecentlyPlayedOps.getRecentlyPlayed(limit = 150).forEach { entity ->
            put(entity.filePath, entity.timestamp)
            putIfAbsent(entity.fileName, entity.timestamp)
          }
        }

        if (episodes.isNotEmpty()) {
          val newMap = episodes.associate { (epVideo, _) ->
            val state = findPlaybackStateForVideo(epVideo, statesByTitle)
            val status = computeEpisodeStatus(epVideo, state, threshold, recentByKey)
            epVideo.path to status
          }
          val allDone = newMap.values.all { it.isWatched }
          withContext(Dispatchers.Main) {
            episodeStatusMap = newMap
            singleMovieStatus = null
            isWatched = allDone
          }
        } else {
          val state = findPlaybackStateForVideo(resolved, statesByTitle)
          val status = computeEpisodeStatus(resolved, state, threshold, recentByKey)
          withContext(Dispatchers.Main) {
            singleMovieStatus = status
            isWatched = status.isWatched
          }
        }
      }
    }

    // Initial load: show cached data immediately, resolve MediaStore folder + network enrichment in parallel
    LaunchedEffect(videoPath) {
      withContext(Dispatchers.IO) {
        val targetFile = File(videoPath)
        val quickVideo = initialQuickVideo ?: MediaFileRepository.createQuickVideo(targetFile) ?: return@withContext
        val cached = movieMetadataRepo.getCachedMetadata(quickVideo)
        if (cached != null) {
          withContext(Dispatchers.Main) {
            metadata = cached
          }
        }

        val initialSeriesInfo = MovieClassifier.extractSeriesEpisodeInfo(quickVideo)
        val parentPath = targetFile.parent.orEmpty()

        coroutineScope {
          val folderVideosJob = async {
            if (parentPath.isNotBlank()) {
              MediaFileRepository.getVideosInFolder(
                context = context,
                bucketId = parentPath,
                scope = app.video.player.preferences.HiddenScanScope.LIBRARY,
              )
            } else {
              emptyList()
            }
          }

          val metaJob = async {
            if (cached == null) {
              withContext(Dispatchers.Main) { isRefreshing = true }
            }
            val initialSeasons = listOfNotNull(initialSeriesInfo?.season)
            val fetched = movieMetadataRepo.getOrFetchMetadata(
              video = quickVideo,
              forceRefresh = false,
              seasonsToEnrich = initialSeasons,
            )
            withContext(Dispatchers.Main) {
              metadata = fetched
              isRefreshing = false
            }
            fetched
          }

          val folderVideos = folderVideosJob.await()
          val resolved = folderVideos.firstOrNull { it.path == videoPath }
            ?: MediaFileRepository.getVideosFromFiles(context, listOf(targetFile)).firstOrNull()
            ?: quickVideo

          withContext(Dispatchers.Main) {
            video = resolved
          }

          val resolvedEpisodes = if (initialSeriesInfo != null) {
            withContext(Dispatchers.Main) { isLoadingEpisodes = true }
            val byPath = folderVideos.associateBy { it.path }
            val matchedFromFolder = folderVideos.mapNotNull { v ->
              val info = MovieClassifier.extractSeriesEpisodeInfo(v)
              if (info != null && info.seriesKey == initialSeriesInfo.seriesKey) v to info else null
            }
            val extraUnindexed = targetFile.parentFile?.listFiles()?.filter { file ->
              file.isFile && !byPath.containsKey(file.absolutePath)
            }.orEmpty().mapNotNull { file ->
              val stub = MediaFileRepository.createQuickVideo(file) ?: return@mapNotNull null
              val info = MovieClassifier.extractSeriesEpisodeInfo(stub)
              if (info != null && info.seriesKey == initialSeriesInfo.seriesKey) stub to info else null
            }
            val combined = (matchedFromFolder + extraUnindexed)
              .sortedWith(compareBy({ it.second.season }, { it.second.episode }, { it.first.displayName }))
            if (combined.size > 1) combined else emptyList()
          } else {
            emptyList()
          }

          val seasonsPresent = resolvedEpisodes.map { it.second.season }.distinct().sorted()
          withContext(Dispatchers.Main) {
            seriesEpisodes = resolvedEpisodes
            isLoadingEpisodes = false
            if (!seasonInitialized && seasonsPresent.isNotEmpty()) {
              selectedSeason = seasonsPresent.first()
              seasonInitialized = true
            }
          }

          val playbackJob = async {
            computePlaybackSnapshot(resolved, resolvedEpisodes)
          }

          val baseMeta = metaJob.await()
          if (initialSeriesInfo != null && seasonsPresent.isNotEmpty()) {
            val enriched = movieMetadataRepo.enrichSeriesEpisodes(
              video = resolved,
              metadata = baseMeta,
              seasons = seasonsPresent,
              forceRefresh = false,
            )
            withContext(Dispatchers.Main) {
              metadata = enriched
            }
          }

          playbackJob.await()
        }
      }
    }

    // Refresh progress immediately when PlayerActivity notifies PlaybackStateEvents.changes
    LaunchedEffect(Unit) {
      PlaybackStateEvents.changes.collect {
        val resolved = video ?: return@collect
        computePlaybackSnapshot(resolved, seriesEpisodes)
      }
    }

    // Backup delayed refresh on ON_RESUME in case PlayerActivity onStop save finishes slightly after resume
    LaunchedEffect(resumeRefreshTick) {
      if (resumeRefreshTick == 0) return@LaunchedEffect
      val resolved = video ?: return@LaunchedEffect
      computePlaybackSnapshot(resolved, seriesEpisodes)
      delay(350)
      computePlaybackSnapshot(resolved, seriesEpisodes)
      delay(750)
      computePlaybackSnapshot(resolved, seriesEpisodes)
    }

    BackHandler {
      backStack.popSafely()
    }

    val currentVideo = video
    val currentMeta = metadata

    val infiniteTransition = rememberInfiniteTransition(label = "refreshSpin")
    val spinAngle by infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec = infiniteRepeatable(
        animation = tween(900, easing = LinearEasing),
        repeatMode = RepeatMode.Restart,
      ),
      label = "refreshSpinAngle",
    )

    Scaffold(
      containerColor = MaterialTheme.colorScheme.background,
    ) { paddingValues ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(bottom = paddingValues.calculateBottomPadding()),
      ) {
        if (currentVideo == null) {
          val topInset = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
          Box(modifier = Modifier.fillMaxSize()) {
            CircularProgressIndicator(
              color = MaterialTheme.colorScheme.primary,
              strokeWidth = 3.dp,
              modifier = Modifier
                .size(42.dp)
                .align(Alignment.Center),
            )
            AppTooltipIconButton(
              tooltipTitle = "Back",
              tooltipDescription = "Return to Movies & Shows",
              onClick = { backStack.popSafely() },
              boxModifier = Modifier.align(Alignment.TopStart).padding(top = topInset + 4.dp, start = 8.dp),
              anchorPosition = TooltipAnchorPosition.Below,
              modifier = Modifier
                .size(40.dp)
                .background(
                  if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) MaterialTheme.colorScheme.surfaceVariant else Color.Black.copy(alpha = 0.35f),
                  if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else CircleShape,
                ),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
              )
            }
          }
        } else {
          val scrollState = rememberScrollState()
          val episodesBySeason = remember(seriesEpisodes) {
            seriesEpisodes.groupBy { it.second.season }.toSortedMap()
          }

          // Compute mpvium-style active episode (most recently played unwatched, else next unwatched)
          val activeEpisode = remember(seriesEpisodes, episodeStatusMap) {
            pickActiveEpisode(seriesEpisodes, episodeStatusMap)
          }
          val allEpisodesWatched = remember(seriesEpisodes, episodeStatusMap) {
            seriesEpisodes.isNotEmpty() &&
              seriesEpisodes.all { (ep, _) -> episodeStatusMap[ep.path]?.isWatched == true }
          }

          // Switch to active episode's season on first load
          LaunchedEffect(activeEpisode, episodesBySeason.keys) {
            if (activeEpisode != null && episodesBySeason.containsKey(activeEpisode.second.season) && !seasonInitialized) {
              selectedSeason = activeEpisode.second.season
              seasonInitialized = true
            } else if (episodesBySeason.isNotEmpty() && !episodesBySeason.containsKey(selectedSeason)) {
              selectedSeason = episodesBySeason.keys.first()
            }
          }

          Column(
            modifier = Modifier
              .fillMaxSize()
              .verticalScroll(scrollState),
          ) {
            // Backdrop Header (TopCenter face framing + top/bottom scrims + title overlay)
            val configuration = LocalConfiguration.current
            val isTablet = configuration.smallestScreenWidthDp >= 600
            val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
            val headerHeight = when {
              isTablet && isLandscape -> 250.dp
              isTablet -> 290.dp
              else -> 360.dp
            }
            val displayTitleText = currentMeta?.title?.takeIf { it.isNotBlank() } ?: currentVideo.displayName
            val genresLine = remember(currentMeta?.genres) {
              currentMeta?.genres?.take(4)?.joinToString(" · ").orEmpty()
            }
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .height(headerHeight)
                .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
              val backdropUrl = currentMeta?.backdropUrl ?: currentMeta?.posterUrl
              Crossfade(
                targetState = backdropUrl,
                animationSpec = tween(durationMillis = 220),
                label = "movie_backdrop_crossfade",
                modifier = Modifier.fillMaxSize(),
              ) { targetUrl ->
                if (!targetUrl.isNullOrBlank()) {
                  RemoteImage(
                    url = targetUrl,
                    contentDescription = displayTitleText,
                    contentScale = if (
                      isLandscape &&
                      currentMeta?.backdropUrl.isNullOrBlank() &&
                      targetUrl == currentMeta?.posterUrl
                    ) {
                      ContentScale.Fit
                    } else {
                      ContentScale.Crop
                    },
                    alignment = Alignment.TopCenter,
                    maxDimensionPx = 2048,
                    fadeInOnAsyncLoad = true,
                    modifier = Modifier.fillMaxSize(),
                  )
                } else {
                  Box(
                    modifier = Modifier
                      .fillMaxSize()
                      .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Movie,
                      contentDescription = null,
                      modifier = Modifier.size(64.dp),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                  }
                }
              }

              // Subtle top scrim for crisp status bar & Back button over bright backdrops
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .height(104.dp)
                  .align(Alignment.TopCenter)
                  .background(
                    Brush.verticalGradient(
                      0.0f to Color.Black.copy(alpha = 0.58f),
                      1.0f to Color.Transparent,
                    ),
                  ),
              )

              // Bottom scrim blending into page background with title overlay
              Box(
                modifier = Modifier
                  .fillMaxSize()
                  .background(
                    Brush.verticalGradient(
                      0.0f to Color.Transparent,
                      0.44f to Color.Transparent,
                      0.78f to MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                      1.0f to MaterialTheme.colorScheme.background,
                    ),
                  ),
              )

              Column(
                modifier = Modifier
                  .align(Alignment.BottomStart)
                  .fillMaxWidth()
                  .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
              ) {
                Text(
                  text = displayTitleText,
                  style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.5).sp,
                    shadow = Shadow(
                      color = Color.Black.copy(alpha = 0.65f),
                      offset = Offset(0f, 2f),
                      blurRadius = 12f,
                    ),
                  ),
                  color = Color.White,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                if (genresLine.isNotBlank()) {
                  Text(
                    text = genresLine,
                    style = MaterialTheme.typography.labelMedium.copy(
                      fontWeight = FontWeight.SemiBold,
                      letterSpacing = 0.2.sp,
                      shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.6f),
                        offset = Offset(0f, 1f),
                        blurRadius = 8f,
                      ),
                    ),
                    color = Color.White.copy(alpha = 0.80f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }

            // Movie / Series Details Content
            val bottomOverlayClearance = LocalNavigationBarHeight.current
            val detailStyle = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
            val detailRetro = detailStyle.retroPaletteOrNull()
            val detailSig = detailStyle.signaturePaletteOrNull()
            val detailDashed = detailSig?.useDashedBorders == true
            val detailCardCorner = when {
              detailRetro != null -> 0.dp
              detailSig != null -> detailSig.cardCornerRadius.coerceAtMost(16.dp)
              else -> 14.dp
            }
            val detailCardShape = RoundedCornerShape(detailCardCorner)
            val detailCardBg = detailRetro?.surfaceAlt ?: detailSig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerLow
            val detailCardBorder = when {
              detailDashed -> null
              detailRetro != null -> BorderStroke(1.5.dp, detailRetro.border)
              detailSig != null -> BorderStroke(detailSig.borderWidth.coerceAtMost(1.5.dp), detailSig.border)
              else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f))
            }
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 36.dp + bottomOverlayClearance),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              // Top Metadata Chips (FlowRow prevents right-edge clipping; single resolution lives in format badges)
              val isClassifiedAsMovie = remember(currentVideo, currentMeta) {
                MovieClassifier.isActualMovie(currentVideo, currentMeta)
              }
              @OptIn(ExperimentalLayoutApi::class)
              FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
              ) {
                MovieRatingBadge(
                  imdbRating = currentMeta?.imdbRating,
                  tmdbRating = currentMeta?.voteAverage,
                  compact = false,
                  onPoster = false,
                )

                if (seriesEpisodes.isNotEmpty()) {
                  val seasonCount = episodesBySeason.size
                  val episodeCount = seriesEpisodes.size
                  MovieMetaBadge(
                    text = "$seasonCount Seasons • $episodeCount Episodes",
                  )
                  val year = currentMeta?.releaseYear?.takeIf { it.isNotBlank() }
                  if (year != null) {
                    MovieMetaBadge(text = year)
                  }
                } else {
                  val year = currentMeta?.releaseYear?.takeIf { it.isNotBlank() }
                  if (year != null) {
                    MovieMetaBadge(text = year)
                  }
                  val compactDuration = remember(currentVideo.duration, currentMeta?.durationFormatted, currentVideo.durationFormatted) {
                    if (currentVideo.duration > 0L) {
                      formatCompactRuntime(currentVideo.duration)
                    } else {
                      currentMeta?.durationFormatted?.takeIf { it.isNotBlank() }
                        ?: currentVideo.durationFormatted.takeIf { it.isNotBlank() }
                    }
                  }
                  if (compactDuration != null) {
                    MovieMetaBadge(text = compactDuration)
                  }
                }

                val movieChipShape = if (detailRetro != null) RoundedCornerShape(0.dp) else RoundedCornerShape(8.dp)
                val movieChipBg = when {
                  detailRetro != null && isClassifiedAsMovie -> detailRetro.primary
                  detailRetro != null -> detailRetro.surfaceAlt
                  isClassifiedAsMovie -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                  else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f)
                }
                val movieChipFg = when {
                  detailRetro != null && isClassifiedAsMovie -> detailRetro.onPrimary
                  detailRetro != null -> detailRetro.ink
                  isClassifiedAsMovie -> MaterialTheme.colorScheme.onPrimaryContainer
                  else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                // In Movies / Mark as Movie toggle chip
                Surface(
                  shape = movieChipShape,
                  color = movieChipBg,
                  border = detailRetro?.let { BorderStroke(1.5.dp, it.border) },
                  modifier = Modifier
                    .clip(movieChipShape)
                    .clickable {
                      val nextState = !isClassifiedAsMovie
                      coroutineScope.launch {
                        movieMetadataRepo.setMovieOverride(currentVideo, nextState)
                        metadata = movieMetadataRepo.getCachedMetadata(currentVideo)
                        val msg = if (nextState) {
                          context.getString(R.string.movie_details_marked_toast)
                        } else {
                          context.getString(R.string.movie_details_unmarked_toast)
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                      }
                    },
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Movie,
                      contentDescription = null,
                      modifier = Modifier.size(13.dp),
                      tint = movieChipFg,
                    )
                    Text(
                      text = stringResource(
                        if (isClassifiedAsMovie) R.string.movie_details_in_movies
                        else R.string.movie_details_mark_as_movie,
                      ),
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                      color = movieChipFg,
                      maxLines = 1,
                      softWrap = false,
                    )
                  }
                }
              }

              var mediaInfoBadges by remember(currentVideo.path) {
                mutableStateOf(
                  normalizeMovieDetailBadges(videoToFormatBadges(currentVideo), currentVideo.width, currentVideo.height),
                )
              }
              var streamCounts by remember(currentVideo.path) {
                mutableStateOf<Pair<Int, Int>?>(null)
              }
              LaunchedEffect(currentVideo.path, currentVideo.uri) {
                val reportData = withContext(Dispatchers.IO) {
                  MediaInfoOps
                    .getMediaInfoReport(context, currentVideo.uri, currentVideo.displayName)
                    .getOrNull()
                    ?.data
                }
                if (reportData != null) {
                  val overview = reportData.overviewBadges(currentVideo.displayName)
                  if (overview.isNotEmpty()) {
                    mediaInfoBadges = normalizeMovieDetailBadges(overview, currentVideo.width, currentVideo.height)
                  }
                  streamCounts = reportData.audioStreams.size to reportData.textStreams.size
                }
              }
              if (showFormatBadges) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 24.dp)
                    .animateContentSize(animationSpec = tween(durationMillis = 180)),
                  contentAlignment = Alignment.CenterStart,
                ) {
                  Crossfade(
                    targetState = mediaInfoBadges,
                    animationSpec = tween(durationMillis = 180),
                    label = "movie_badges_crossfade",
                  ) { badges ->
                    if (badges.isNotEmpty()) {
                      MediaFormatBadges(
                        badges = badges,
                        logoHeight = 20.dp,
                        horizontalSpacing = 6.dp,
                        verticalSpacing = 4.dp,
                        foreground = MaterialTheme.colorScheme.onBackground,
                        background = MaterialTheme.colorScheme.background,
                      )
                    }
                  }
                }
              }

              // Expandable Synopsis / Overview (uses real text overflow check)
              val synopsisText = currentMeta?.synopsis?.takeIf { it.isNotBlank() }
                ?: if (isRefreshing) stringResource(R.string.movie_details_fetching)
                else stringResource(R.string.movie_details_no_synopsis)

              var isSynopsisExpanded by remember(synopsisText) { mutableStateOf(false) }
              var canExpandSynopsis by remember(synopsisText) { mutableStateOf(false) }
              Column {
                Text(
                  text = synopsisText,
                  style = MaterialTheme.typography.bodyMedium.copy(
                    lineHeight = 20.sp,
                  ),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = if (isSynopsisExpanded) Int.MAX_VALUE else 4,
                  overflow = TextOverflow.Ellipsis,
                  onTextLayout = { result ->
                    if (!isSynopsisExpanded) {
                      canExpandSynopsis = result.hasVisualOverflow
                    }
                  },
                  modifier = Modifier.animateContentSize(),
                )
                if (canExpandSynopsis || isSynopsisExpanded) {
                  Text(
                    text = if (isSynopsisExpanded) "Show less" else "Read more",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                      .clickable { isSynopsisExpanded = !isSynopsisExpanded }
                      .padding(top = 4.dp),
                  )
                }
              }

              Spacer(modifier = Modifier.height(2.dp))

              // Prominent Play / Resume Button + More Options Menu
              val isRetroAction = detailRetro != null
              val actionButtonShape = if (isRetroAction) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp)
              val actionButtonBorder = if (isRetroAction) BorderStroke(2.dp, MaterialTheme.colorScheme.outline) else null
              val movieStatus = singleMovieStatus
              val showMovieResume = activeEpisode == null && movieStatus != null && !movieStatus.isWatched && movieStatus.progress > 0f
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Button(
                  onClick = {
                    MediaUtils.playFile(
                      source = activeEpisode?.first ?: currentVideo,
                      context = context,
                      launchSource = "movie_details",
                    )
                  },
                  shape = actionButtonShape,
                  border = actionButtonBorder,
                  contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = if (allEpisodesWatched) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                    contentColor = if (allEpisodesWatched) Color.White else MaterialTheme.colorScheme.onPrimary,
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .height(52.dp),
                ) {
                  Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                      modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector = Icons.RoundedFilled.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                      )
                      if (showMovieResume && movieStatus != null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                          Text(
                            text = "Resume",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            maxLines = 1,
                          )
                          val pct = (movieStatus.progress * 100f).toInt().coerceIn(1, 99)
                          val leftLabel = movieStatus.timeRemainingSeconds
                            .takeIf { it > 0L }
                            ?.let { "${formatCompactRuntime(it * 1000L)} left · $pct%" }
                            ?: "$pct%"
                          Text(
                            text = leftLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = (if (allEpisodesWatched) Color.White else MaterialTheme.colorScheme.onPrimary).copy(alpha = 0.80f),
                            maxLines = 1,
                          )
                        }
                      } else {
                        val playLabel = if (activeEpisode != null) {
                          val (epVid, epInf) = activeEpisode
                          val epKey = MovieMetadataRepository.episodeKey(epInf.season, epInf.episode)
                          val epName = currentMeta?.episodeTitles?.get(epKey)?.takeIf { it.isNotBlank() }
                            ?: epVid.displayName.substringBeforeLast('.')
                          "Play S%02dE%02d: %s".format(epInf.season, epInf.episode, epName)
                        } else {
                          "Play"
                        }
                        Text(
                          text = playLabel,
                          style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                          ),
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
                    if (showMovieResume && movieStatus != null) {
                      Box(
                        modifier = Modifier
                          .align(Alignment.BottomStart)
                          .fillMaxWidth()
                          .height(3.dp)
                          .background(Color.Black.copy(alpha = 0.22f)),
                      ) {
                        Box(
                          modifier = Modifier
                            .fillMaxWidth(movieStatus.progress.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        )
                      }
                    }
                  }
                }

                Box {
                  Surface(
                    onClick = { showMoreMenu = true },
                    shape = actionButtonShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = actionButtonBorder ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    modifier = Modifier.size(52.dp),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      if (isRefreshing) {
                        CircularProgressIndicator(
                          modifier = Modifier.size(20.dp),
                          strokeWidth = 2.dp,
                          color = MaterialTheme.colorScheme.onSurface,
                        )
                      } else {
                        Icon(
                          imageVector = Icons.RoundedFilled.MoreVert,
                          contentDescription = "More options",
                          tint = MaterialTheme.colorScheme.onSurface,
                        )
                      }
                    }
                  }

                  val watchedTitle =
                    if (isWatched) {
                      stringResource(R.string.movie_details_mark_unwatched)
                    } else {
                      stringResource(R.string.movie_details_mark_watched)
                    }
                  DropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                  ) {
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.movie_details_refresh)) },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.RoundedFilled.Refresh,
                          contentDescription = null,
                          modifier = if (isRefreshing) Modifier.rotate(spinAngle) else Modifier,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        coroutineScope.launch {
                          isRefreshing = true
                          val seasonsPresent = seriesEpisodes.map { it.second.season }.distinct()
                          val fresh = movieMetadataRepo.getOrFetchMetadata(
                            video = currentVideo,
                            forceRefresh = true,
                            seasonsToEnrich = seasonsPresent,
                          )
                          metadata = fresh
                          isRefreshing = false
                          Toast.makeText(context, context.getString(R.string.movie_details_refresh), Toast.LENGTH_SHORT).show()
                        }
                      },
                    )
                    DropdownMenuItem(
                      text = { Text(stringResource(R.string.movie_details_edit)) },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.RoundedFilled.Edit,
                          contentDescription = null,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        showEditDialog = true
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("Fix Match / Change Movie") },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.RoundedFilled.Search,
                          contentDescription = null,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        showFixMatchDialog = true
                      },
                    )
                    DropdownMenuItem(
                      text = { Text("File Details") },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.RoundedFilled.Info,
                          contentDescription = null,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        val targetVideo = activeEpisode?.first ?: currentVideo
                        runCatching {
                          context.startActivity(
                            Intent(context, MediaInfoActivity::class.java).apply {
                              action = Intent.ACTION_VIEW
                              data = targetVideo.uri
                            },
                          )
                        }.onFailure {
                          Toast.makeText(context, "Unable to open file details", Toast.LENGTH_SHORT).show()
                        }
                      },
                    )
                    DropdownMenuItem(
                      text = { Text(watchedTitle) },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.RoundedFilled.CheckCircle,
                          contentDescription = null,
                          tint = if (isWatched) Color(0xFF4CAF50) else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        val newWatched = !isWatched
                        val targets = if (seriesEpisodes.isNotEmpty()) seriesEpisodes.map { it.first } else listOf(currentVideo)
                        coroutineScope.launch {
                          PlaybackStateOps.setWatched(targets, newWatched)
                          computePlaybackSnapshot(currentVideo, seriesEpisodes)
                          val msg = if (newWatched) context.getString(R.string.movie_details_mark_watched)
                          else context.getString(R.string.movie_details_mark_unwatched)
                          Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                      },
                    )
                    DropdownMenuItem(
                      text = {
                        Text(if (showFormatBadges) "Hide format badges" else "Show format badges")
                      },
                      leadingIcon = {
                        Icon(
                          imageVector = if (showFormatBadges) Icons.RoundedFilled.VisibilityOff else Icons.RoundedFilled.Visibility,
                          contentDescription = null,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        browserPreferences.showMovieDetailsFormatBadges.set(!showFormatBadges)
                      },
                    )
                    DropdownMenuItem(
                      text = {
                        Text(
                          text = stringResource(R.string.movie_details_delete),
                          color = MaterialTheme.colorScheme.error,
                        )
                      },
                      leadingIcon = {
                        Icon(
                          imageVector = Icons.RoundedFilled.Delete,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.error,
                        )
                      },
                      onClick = {
                        showMoreMenu = false
                        showDeleteDialog = true
                      },
                    )
                  }
                }
              }

              // 1-tap Quick Actions Row
              val targetActionVideo = activeEpisode?.first ?: currentVideo
              val openMediaInfo = {
                runCatching {
                  context.startActivity(
                    Intent(context, MediaInfoActivity::class.java).apply {
                      action = Intent.ACTION_VIEW
                      data = targetActionVideo.uri
                    },
                  )
                }.onFailure {
                  Toast.makeText(context, "Unable to open file details", Toast.LENGTH_SHORT).show()
                }
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
              ) {
                DetailQuickActionTile(
                  icon = Icons.RoundedFilled.Info,
                  label = "Info",
                  onClick = { openMediaInfo() },
                  modifier = Modifier.weight(1f),
                )
                DetailQuickActionTile(
                  icon = Icons.RoundedFilled.CheckCircle,
                  label = if (isWatched) "Watched" else "Watch",
                  iconTint = if (isWatched) Color(0xFF4ADE80) else MaterialTheme.colorScheme.primary,
                  onClick = {
                    val newWatched = !isWatched
                    val targets = if (seriesEpisodes.isNotEmpty()) seriesEpisodes.map { it.first } else listOf(currentVideo)
                    coroutineScope.launch {
                      PlaybackStateOps.setWatched(targets, newWatched)
                      computePlaybackSnapshot(currentVideo, seriesEpisodes)
                      val msg = if (newWatched) context.getString(R.string.movie_details_mark_watched)
                      else context.getString(R.string.movie_details_mark_unwatched)
                      Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }
                  },
                  modifier = Modifier.weight(1f),
                )
                DetailQuickActionTile(
                  icon = Icons.RoundedFilled.Edit,
                  label = "Edit",
                  onClick = { showEditDialog = true },
                  modifier = Modifier.weight(1f),
                )
                DetailQuickActionTile(
                  icon = Icons.RoundedFilled.Search,
                  label = "Match",
                  onClick = { showFixMatchDialog = true },
                  modifier = Modifier.weight(1f),
                )
                DetailQuickActionTile(
                  icon = Icons.RoundedFilled.Share,
                  label = "Share",
                  onClick = {
                    MediaUtils.shareVideos(context, listOf(targetActionVideo))
                  },
                  modifier = Modifier.weight(1f),
                )
              }

              // Cast & Director Card (sourced from Cinemeta metadata response; zero extra API calls)
              val directors = currentMeta?.directors.orEmpty()
              val cast = currentMeta?.cast.orEmpty()
              if (directors.isNotEmpty() || cast.isNotEmpty()) {
                Surface(
                  shape = detailCardShape,
                  color = detailCardBg,
                  border = detailCardBorder,
                  modifier = Modifier
                    .fillMaxWidth()
                    .then(
                      if (detailDashed && detailSig != null) {
                        Modifier.voidDashedBorder(
                          enabled = true,
                          color = detailSig.border,
                          cornerRadius = detailCardCorner,
                          strokeWidth = 1.dp,
                        )
                      } else {
                        Modifier
                      },
                    )
                    .then(
                      when {
                        detailRetro != null -> Modifier.retroHardShadow(detailStyle, offset = 2.dp)
                        detailSig?.hardShadowColor != null ->
                          Modifier.neoBrutalShadow(detailStyle, offset = 2.dp, cornerRadius = detailCardCorner)
                        else -> Modifier
                      },
                    ),
                ) {
                  Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "CAST & CREW",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                      ),
                      color = detailRetro?.primary ?: detailSig?.primary ?: MaterialTheme.colorScheme.primary,
                    )
                    if (directors.isNotEmpty()) {
                      Text(
                        text = "Directed by ${directors.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                      )
                    }
                    if (cast.isNotEmpty()) {
                      @OptIn(ExperimentalLayoutApi::class)
                      FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        cast.take(8).forEach { member ->
                          val pillCorner = if (detailRetro != null) 0.dp else 8.dp
                          Surface(
                            shape = RoundedCornerShape(pillCorner),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
                            border = detailRetro?.let { BorderStroke(1.dp, it.border) },
                          ) {
                            Text(
                              text = member,
                              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                              color = MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }

              // Compact File Details Card (tap to open full MediaInfoActivity)
              val fileSizeLabel = remember(targetActionVideo.size) {
                targetActionVideo.size.takeIf { it > 0L }?.let { Formatter.formatShortFileSize(context, it) }
              }
              val folderName = remember(targetActionVideo.path, targetActionVideo.bucketDisplayName) {
                targetActionVideo.bucketDisplayName.takeIf { it.isNotBlank() }
                  ?: File(targetActionVideo.path).parentFile?.name.orEmpty()
              }
              val tracksSummary = remember(fileSizeLabel, streamCounts) {
                buildList {
                  fileSizeLabel?.let(::add)
                  streamCounts?.let { (audioCount, subCount) ->
                    if (audioCount > 0) add("$audioCount Audio")
                    if (subCount > 0) add("$subCount Sub${if (subCount > 1) "s" else ""}")
                  }
                }.joinToString(" · ")
              }
              Surface(
                shape = detailCardShape,
                color = detailCardBg,
                border = detailCardBorder,
                modifier = Modifier
                  .fillMaxWidth()
                  .then(
                    if (detailDashed && detailSig != null) {
                      Modifier.voidDashedBorder(
                        enabled = true,
                        color = detailSig.border,
                        cornerRadius = detailCardCorner,
                        strokeWidth = 1.dp,
                      )
                    } else {
                      Modifier
                    },
                  )
                  .then(
                    when {
                      detailRetro != null -> Modifier.retroHardShadow(detailStyle, offset = 2.dp)
                      detailSig?.hardShadowColor != null ->
                        Modifier.neoBrutalShadow(detailStyle, offset = 2.dp, cornerRadius = detailCardCorner)
                      else -> Modifier
                    },
                  )
                  .clip(detailCardShape)
                  .clickable { openMediaInfo() },
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = "FILE DETAILS",
                      style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                      ),
                      color = detailRetro?.primary ?: detailSig?.primary ?: MaterialTheme.colorScheme.primary,
                    )
                    Text(
                      text = "View all ›",
                      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  DetailKeyValueRow(label = "File", value = targetActionVideo.displayName)
                  if (tracksSummary.isNotBlank()) {
                    DetailKeyValueRow(label = "Info", value = tracksSummary)
                  }
                  if (folderName.isNotBlank()) {
                    DetailKeyValueRow(label = "Folder", value = "/$folderName")
                  }
                }
              }

              // Episodes Section (mpvium SeriesDetailScreen style)
              if (isLoadingEpisodes && seriesEpisodes.isEmpty()) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                  horizontalArrangement = Arrangement.Center,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(22.dp),
                  )
                  Spacer(modifier = Modifier.width(10.dp))
                  Text(
                    text = "Loading episodes...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              } else if (seriesEpisodes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                if (episodesBySeason.size > 1) {
                  Text(
                    text = "Seasons",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                  LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    items(episodesBySeason.keys.toList()) { seasonNum ->
                      val selected = seasonNum == selectedSeason
                      FilterChip(
                        selected = selected,
                        onClick = { selectedSeason = seasonNum },
                        label = { Text("Season $seasonNum") },
                        colors = FilterChipDefaults.filterChipColors(
                          selectedContainerColor = MaterialTheme.colorScheme.primary,
                          selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(12.dp),
                      )
                    }
                  }
                } else {
                  Text(
                    text = "Episodes",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }

                AnimatedContent(
                  targetState = selectedSeason,
                  transitionSpec = {
                    (fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 16 }) togetherWith
                      fadeOut(tween(140))
                  },
                  label = "season_episodes_transition",
                ) { activeSeason ->
                  val seasonEpisodes = episodesBySeason[activeSeason].orEmpty()
                  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    seasonEpisodes.forEach { (epVideo, epInfo) ->
                      val status = episodeStatusMap[epVideo.path]
                      val epProgress = status?.progress ?: 0f
                      val epIsWatched = status?.isWatched == true
                      val epKey = MovieMetadataRepository.episodeKey(epInfo.season, epInfo.episode)
                      val epTitle = currentMeta?.episodeTitles?.get(epKey)?.takeIf { it.isNotBlank() }
                        ?: epVideo.displayName.substringBeforeLast('.')
                      val epOverview = currentMeta?.episodeOverviews?.get(epKey)?.takeIf { it.isNotBlank() }
                      val epStillUrl = currentMeta?.episodeStills?.get(epKey)

                      Card(
                        onClick = {
                          MediaUtils.playFile(
                            source = epVideo,
                            context = context,
                            launchSource = "movie_details_episode",
                          )
                        },
                        shape = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) RoundedCornerShape(0.dp) else RoundedCornerShape(16.dp),
                border = if (app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro) BorderStroke(2.dp, MaterialTheme.colorScheme.outline) else null,
                        colors = CardDefaults.cardColors(
                          containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                          Row(
                            modifier = Modifier
                              .fillMaxWidth()
                              .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                          ) {
                            EpisodeThumbnail(
                              epVideo = epVideo,
                              epStillUrl = epStillUrl,
                              epProgress = epProgress,
                              epIsWatched = epIsWatched,
                              thumbnailRepository = thumbnailRepository,
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(
                              modifier = Modifier.weight(1f),
                              verticalArrangement = Arrangement.Center,
                            ) {
                              Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                              ) {
                                Text(
                                  text = "S%02dE%02d".format(epInfo.season, epInfo.episode),
                                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                  color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                  text = epTitle,
                                  style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                  color = MaterialTheme.colorScheme.onSurface,
                                  maxLines = 1,
                                  overflow = TextOverflow.Ellipsis,
                                )
                              }

                              Spacer(modifier = Modifier.height(2.dp))

                              val metaLine = buildList {
                                epVideo.durationFormatted.takeIf { it.isNotBlank() && it != "0s" }?.let { add(it) }
                                epVideo.sizeFormatted.takeIf { it.isNotBlank() }?.let { add(it) }
                              }.joinToString(" • ")
                              if (metaLine.isNotEmpty()) {
                                Text(
                                  text = metaLine,
                                  style = MaterialTheme.typography.labelSmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                  maxLines = 1,
                                )
                              }

                              if (epOverview != null) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                  text = epOverview,
                                  style = MaterialTheme.typography.bodySmall,
                                  color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                  maxLines = 3,
                                  overflow = TextOverflow.Ellipsis,
                                )
                              }
                            }

                            AppTooltipIconButton(
                              tooltipTitle = stringResource(R.string.delete),
                              tooltipDescription = "Delete episode file from storage",
                              onClick = {
                                coroutineScope.launch {
                                  PermissionUtils.StorageOps.deleteVideos(context, listOf(epVideo))
                                  seriesEpisodes = seriesEpisodes.filterNot { it.first.path == epVideo.path }
                                }
                              },
                              modifier = Modifier.size(36.dp),
                            ) {
                              Icon(
                                imageVector = Icons.RoundedFilled.Delete,
                                contentDescription = stringResource(R.string.delete),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp),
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
          }

          // Top Action Bar Overlay
          val topInset = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
          val detailSurfaceStyle = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
          val detailRetroPalette = detailSurfaceStyle.retroPaletteOrNull()
          val topActionShape = if (detailRetroPalette != null) RoundedCornerShape(0.dp) else CircleShape
          val topActionModifier: Modifier =
            if (detailRetroPalette != null) {
              Modifier
                .size(40.dp)
                .retroHardShadow(detailSurfaceStyle, offset = 2.dp)
                .background(detailRetroPalette.surfaceAlt, topActionShape)
                .border(2.dp, detailRetroPalette.border, topActionShape)
            } else {
              Modifier
                .size(40.dp)
                .background(Color.Black.copy(alpha = 0.35f), topActionShape)
            }
          val topActionIconTint = detailRetroPalette?.ink ?: Color.White
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(top = topInset)
              .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AppTooltipIconButton(
              tooltipTitle = "Back",
              tooltipDescription = "Return to Movies & Shows",
              onClick = { backStack.popSafely() },
              anchorPosition = TooltipAnchorPosition.Below,
              modifier = topActionModifier,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.ArrowBack,
                contentDescription = "Back",
                tint = topActionIconTint,
              )
            }
          }
        }
      }
    }

    // Edit Movie Details Dialog
    if (showEditDialog && currentVideo != null) {
      EditMovieDialog(
        initialTitle = currentMeta?.title ?: currentVideo.displayName,
        initialSynopsis = currentMeta?.synopsis ?: "",
        onDismiss = { showEditDialog = false },
        onFixMatch = {
          showEditDialog = false
          showFixMatchDialog = true
        },
        onSave = { newTitle, newSynopsis ->
          showEditDialog = false
          val updated = (currentMeta ?: MovieMetadata(title = newTitle)).copy(
            title = newTitle,
            synopsis = newSynopsis,
          )
          metadata = updated
          coroutineScope.launch {
            movieMetadataRepo.saveCustomMetadata(currentVideo, updated)
          }
        },
      )
    }

    // Manual Fix Match Dialog (disambiguate same-name movies across years / industries)
    if (showFixMatchDialog && currentVideo != null) {
      val parsedForSearch = remember(currentVideo.displayName, currentVideo.title) {
        MediaInfoParser.parse(currentVideo.displayName.ifBlank { currentVideo.title })
      }
      FixMatchDialog(
        fileName = currentVideo.displayName,
        initialQuery = parsedForSearch.title.trim().ifBlank { currentMeta?.title ?: currentVideo.displayName },
        initialYear = parsedForSearch.year ?: currentMeta?.releaseYear.orEmpty(),
        currentTmdbId = currentMeta?.tmdbId,
        currentMediaType = currentMeta?.mediaType,
        wyzieSearchRepository = wyzieSearchRepository,
        onDismiss = { showFixMatchDialog = false },
        onSelect = { candidate ->
          showFixMatchDialog = false
          coroutineScope.launch {
            isRefreshing = true
            onlineMoviePosterRepo.evictPosterForVideo(currentVideo)
            val seasonsPresent = seriesEpisodes.map { it.second.season }.distinct()
            val updated = movieMetadataRepo.applyTmdbMatch(
              video = currentVideo,
              base = currentMeta,
              tmdb = candidate,
              seasonsToEnrich = seasonsPresent,
            )
            metadata = updated
            isRefreshing = false
            Toast.makeText(context, "Matched: ${updated.title}", Toast.LENGTH_SHORT).show()
          }
        },
      )
    }

    // Delete Confirmation Dialog
    if (showDeleteDialog && currentVideo != null) {
      val deleteTargets = if (seriesEpisodes.isNotEmpty()) seriesEpisodes.map { it.first } else listOf(currentVideo)
      DeleteConfirmationDialog(
        isOpen = showDeleteDialog,
        itemCount = deleteTargets.size,
        itemType = if (seriesEpisodes.isNotEmpty()) "show" else "movie",
        itemPaths = deleteTargets.map { it.uri.toString() },
        totalSizeBytes = deleteTargets.sumOf { it.size.coerceAtLeast(0L) }.takeIf { it > 0L },
        onDismiss = { showDeleteDialog = false },
        onConfirm = {
          showDeleteDialog = false
          coroutineScope.launch(Dispatchers.IO) {
            PermissionUtils.StorageOps.deleteVideos(context, deleteTargets)
            withContext(Dispatchers.Main) {
              backStack.popSafely()
            }
          }
        },
      )
    }
  }
}

private fun findPlaybackStateForVideo(
  video: Video,
  statesByTitle: Map<String, PlaybackStateEntity>,
): PlaybackStateEntity? {
  for (id in videoPlaybackIdentifiers(video)) {
    statesByTitle[id]?.let { return it }
  }
  return statesByTitle[video.displayName]
    ?: statesByTitle[video.title]
    ?: statesByTitle[File(video.path).name]
    ?: statesByTitle[File(video.path).nameWithoutExtension]
}

private fun computeEpisodeStatus(
  video: Video,
  state: PlaybackStateEntity?,
  watchedThreshold: Int,
  recentByKey: Map<String, Long>,
): EpisodePlaybackStatus {
  val recentTs = recentByKey[video.path]
    ?: recentByKey[video.uri.toString()]
    ?: recentByKey[video.displayName]
    ?: 0L
  if (state == null) {
    return EpisodePlaybackStatus(progress = 0f, isWatched = false, lastPlayedTimestamp = recentTs)
  }

  val recordedDuration = (state.lastPosition.toLong() + state.timeRemaining.toLong()).takeIf { it > 0L }
  val durationSeconds = (video.duration / 1000L).takeIf { it > 0L } ?: recordedDuration ?: 0L
  val watchedSeconds = when {
    durationSeconds > 0L && state.timeRemaining > 0 ->
      (durationSeconds - state.timeRemaining.toLong()).coerceAtLeast(state.lastPosition.toLong())
    else -> state.lastPosition.toLong()
  }
  val rawProgress = if (durationSeconds > 0L && watchedSeconds > 0L) {
    (watchedSeconds.toFloat() / durationSeconds.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }
  val isWatched = state.hasBeenWatched ||
    (watchedThreshold > 0 && rawProgress >= watchedThreshold / 100f)

  val timeRemSec = if (!isWatched && durationSeconds > 0L) {
    state.timeRemaining.toLong().takeIf { it > 0L } ?: (durationSeconds - watchedSeconds).coerceAtLeast(0L)
  } else {
    0L
  }

  return EpisodePlaybackStatus(
    progress = if (isWatched) 1f else rawProgress,
    isWatched = isWatched,
    lastPlayedTimestamp = recentTs,
    timeRemainingSeconds = timeRemSec,
  )
}

/**
 * Matches mpvium's active-episode selection: finds the most recently played episode;
 * if still in progress returns it to resume, otherwise advances to the next unwatched episode.
 */
private fun pickActiveEpisode(
  episodes: List<Pair<Video, MovieClassifier.SeriesEpisodeInfo>>,
  statusMap: Map<String, EpisodePlaybackStatus>,
): Pair<Video, MovieClassifier.SeriesEpisodeInfo>? {
  if (episodes.isEmpty()) return null
  val lastWatched = episodes
    .filter { (ep, _) ->
      val status = statusMap[ep.path]
      status != null && (status.progress > 0f || status.isWatched)
    }
    .maxByOrNull { (ep, _) ->
      statusMap[ep.path]?.lastPlayedTimestamp ?: ep.dateModified
    }

  if (lastWatched != null) {
    val lastStatus = statusMap[lastWatched.first.path]
    if (lastStatus != null && !lastStatus.isWatched) {
      return lastWatched
    }
    val currentIndex = episodes.indexOfFirst { it.first.path == lastWatched.first.path }
    if (currentIndex >= 0) {
      return episodes.drop(currentIndex + 1).firstOrNull { (ep, _) ->
        statusMap[ep.path]?.isWatched != true
      } ?: episodes.firstOrNull { (ep, _) ->
        statusMap[ep.path]?.isWatched != true
      } ?: lastWatched
    }
  }
  return episodes.firstOrNull { (ep, _) -> statusMap[ep.path]?.isWatched != true }
    ?: episodes.firstOrNull()
}

/**
 * Episode thumbnail matching mpvium: loads TMDB/Cinemeta still with local video thumbnail fallback,
 * circular play overlay, and watched badge.
 */
@Composable
internal fun EpisodeThumbnail(
  epVideo: Video,
  epStillUrl: String?,
  epProgress: Float,
  epIsWatched: Boolean,
  thumbnailRepository: ThumbnailRepository,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val thumbWidthPx = remember(density) { with(density) { 120.dp.roundToPx() } }
  val thumbHeightPx = remember(density) { with(density) { 68.dp.roundToPx() } }

  var localThumbnail by remember(epVideo.path) {
    mutableStateOf<Bitmap?>(thumbnailRepository.peekThumbnailFromMemory(epVideo, thumbWidthPx, thumbHeightPx))
  }
  LaunchedEffect(epVideo.path, epStillUrl) {
    if (epStillUrl.isNullOrBlank() && localThumbnail == null) {
      val loaded = withContext(Dispatchers.IO) {
        thumbnailRepository.getThumbnail(epVideo, thumbWidthPx, thumbHeightPx)
      }
      if (loaded != null) {
        localThumbnail = loaded
      }
    }
  }

  Box(
    modifier = modifier
      .width(120.dp)
      .aspectRatio(16f / 9f)
      .clip(RoundedCornerShape(10.dp))
      .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    contentAlignment = Alignment.Center,
  ) {
    if (!epStillUrl.isNullOrBlank()) {
      RemoteImage(
        url = epStillUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        maxDimensionPx = 500,
        modifier = Modifier.fillMaxSize(),
      )
    } else if (localThumbnail != null) {
      Image(
        bitmap = localThumbnail!!.asImageBitmap(),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    }

    Box(
      modifier = Modifier
        .size(30.dp)
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.50f)),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.PlayArrow,
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(18.dp),
      )
    }

    if (epIsWatched) {
      Surface(
        shape = CircleShape,
        color = Color(0xFF4CAF50),
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(4.dp)
          .size(18.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.CheckCircle,
          contentDescription = "Watched",
          tint = Color.White,
          modifier = Modifier.padding(2.dp),
        )
      }
    }

    if (epProgress > 0f && !epIsWatched) {
      LinearProgressIndicator(
        progress = { epProgress },
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .height(3.dp),
        color = MaterialTheme.colorScheme.primary,
        trackColor = Color.Black.copy(alpha = 0.45f),
      )
    }
  }
}

@Composable
private fun DetailQuickActionTile(
  icon: app.video.player.ui.icons.AppIcon,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  iconTint: Color = MaterialTheme.colorScheme.primary,
) {
  val style = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle()
  val retro = style.retroPaletteOrNull()
  val sig = style.signaturePaletteOrNull()
  val useDashed = sig?.useDashedBorders == true
  val corner = when {
    retro != null -> 0.dp
    sig != null -> (sig.controlCornerRadius * 0.9f).coerceIn(6.dp, 14.dp)
    else -> 12.dp
  }
  val shape = RoundedCornerShape(corner)
  Surface(
    shape = shape,
    color = retro?.surfaceAlt ?: sig?.surfaceAlt ?: MaterialTheme.colorScheme.surfaceContainerLow,
    border = when {
      useDashed -> null
      retro != null -> BorderStroke(1.5.dp, retro.border)
      sig != null -> BorderStroke(sig.borderWidth.coerceAtMost(1.5.dp), sig.border)
      else -> BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f))
    },
    modifier = modifier
      .then(
        if (useDashed && sig != null) {
          Modifier.voidDashedBorder(enabled = true, color = sig.border, cornerRadius = corner, strokeWidth = 1.dp)
        } else {
          Modifier
        },
      )
      .then(
        when {
          retro != null -> Modifier.retroHardShadow(style, offset = 1.5.dp)
          sig?.hardShadowColor != null ->
            Modifier.neoBrutalShadow(style, offset = 1.5.dp, cornerRadius = corner)
          else -> Modifier
        },
      )
      .clip(shape)
      .clickable(onClick = onClick),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 9.dp, horizontal = 2.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint = iconTint,
        modifier = Modifier.size(18.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
          fontSize = 10.sp,
          fontWeight = FontWeight.Bold,
        ),
        color = retro?.ink ?: sig?.ink ?: MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

@Composable
private fun DetailKeyValueRow(
  label: String,
  value: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = androidx.compose.ui.text.style.TextAlign.End,
      modifier = Modifier.weight(1f),
    )
  }
}

private fun formatCompactRuntime(durationMs: Long): String {
  val totalMinutes = (durationMs / 60_000L).coerceAtLeast(1L)
  val hours = totalMinutes / 60L
  val minutes = totalMinutes % 60L
  return when {
    hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
    hours > 0L -> "${hours}h"
    else -> "${minutes}m"
  }
}

private fun normalizeMovieDetailBadges(
  badges: List<app.video.player.ui.player.PlaybackFormatBadge>,
  width: Int,
  height: Int,
): List<app.video.player.ui.player.PlaybackFormatBadge> {
  val isCinema1080 = maxOf(width, height) >= 1920 && minOf(width, height) in 760..1079
  val isCinema720 = maxOf(width, height) in 1280..1919 && minOf(width, height) in 500..719
  return badges.map { badge ->
    when {
      isCinema1080 && badge.label.endsWith("p") && badge.label != "1080p" && badge.label.dropLast(1).toIntOrNull() in 760..1079 ->
        resolutionBadge(1920, 1080)
      isCinema720 && badge.label.endsWith("p") && badge.label != "720p" && badge.label.dropLast(1).toIntOrNull() in 500..719 ->
        resolutionBadge(1280, 720)
      else -> badge
    }
  }.distinctBy { it.label }
}

@Composable
private fun MovieMetaBadge(
  text: String,
  modifier: Modifier = Modifier,
) {
  val isRetro = app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle().isRetro
  Surface(
    shape = if (isRetro) RoundedCornerShape(0.dp) else RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = BorderStroke(
      if (isRetro) 2.dp else 0.8.dp,
      if (isRetro) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
    ),
    modifier = modifier,
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
      ),
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun EditMovieDialog(
  initialTitle: String,
  initialSynopsis: String,
  onDismiss: () -> Unit,
  onFixMatch: () -> Unit,
  onSave: (title: String, synopsis: String) -> Unit,
) {
  var title by remember { mutableStateOf(initialTitle) }
  var synopsis by remember { mutableStateOf(initialSynopsis) }

  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      tonalElevation = 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Text(
          text = stringResource(R.string.movie_details_edit_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onSurface,
        )

        OutlinedButton(
          onClick = onFixMatch,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text("Fix Match / Change Movie")
        }

        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        OutlinedTextField(
          value = synopsis,
          onValueChange = { synopsis = it },
          label = { Text(stringResource(R.string.movie_details_edit_synopsis)) },
          minLines = 3,
          maxLines = 6,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          TextButton(onClick = onDismiss) {
            Text("Cancel")
          }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = { onSave(title.trim(), synopsis.trim()) },
            enabled = title.isNotBlank(),
          ) {
            Text(stringResource(R.string.movie_details_save))
          }
        }
      }
    }
  }
}

private fun formatMatchPosterPreviewUrl(raw: String?): String? {
  val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
  return when {
    trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true) -> trimmed
    trimmed.startsWith("/") -> "https://image.tmdb.org/t/p/w185$trimmed"
    else -> "https://image.tmdb.org/t/p/w185/$trimmed"
  }
}

@Composable
private fun FixMatchDialog(
  fileName: String,
  initialQuery: String,
  initialYear: String,
  currentTmdbId: Int?,
  currentMediaType: String?,
  wyzieSearchRepository: WyzieSearchRepository,
  onDismiss: () -> Unit,
  onSelect: (WyzieTmdbResult) -> Unit,
) {
  val scope = rememberCoroutineScope()
  var query by remember { mutableStateOf(initialQuery) }
  var yearText by remember { mutableStateOf(initialYear) }
  var results by remember { mutableStateOf<List<WyzieTmdbResult>>(emptyList()) }
  var isSearching by remember { mutableStateOf(false) }
  var hasSearched by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  fun performSearch() {
    val q = query.trim()
    if (q.isBlank()) return
    val y = yearText.trim().takeIf { it.isNotBlank() }
    scope.launch {
      isSearching = true
      errorText = null
      val res = wyzieSearchRepository.searchMediaCandidates(q, y)
      res.onSuccess { list ->
        results = list
      }.onFailure { err ->
        results = emptyList()
        errorText = err.message ?: "Search failed"
      }
      hasSearched = true
      isSearching = false
    }
  }

  LaunchedEffect(Unit) {
    if (query.isNotBlank()) {
      performSearch()
    }
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      shape = RoundedCornerShape(24.dp),
      color = MaterialTheme.colorScheme.surfaceContainerHigh,
      tonalElevation = 6.dp,
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .heightIn(max = 600.dp),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = "Fix Match",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = fileName,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          OutlinedTextField(
            value = yearText,
            onValueChange = { input -> yearText = input.filter { it.isDigit() }.take(4) },
            label = { Text("Year") },
            singleLine = true,
            modifier = Modifier.width(84.dp),
          )
        }

        Button(
          onClick = { performSearch() },
          enabled = query.isNotBlank() && !isSearching,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Search,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(if (isSearching) "Searching..." else "Search TMDB / Cinemeta")
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(min = 120.dp, max = 360.dp),
        ) {
          when {
            isSearching -> {
              Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
              }
            }
            errorText != null -> {
              Text(
                text = errorText.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(vertical = 16.dp),
              )
            }
            hasSearched && results.isEmpty() -> {
              Text(
                text = "No matching movies or shows found. Try changing the title or clearing the year.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp),
              )
            }
            else -> {
              LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                items(
                  items = results,
                  key = { "${it.mediaType}_${it.id}" },
                ) { candidate ->
                  val isCurrent = currentTmdbId != null &&
                    candidate.id == currentTmdbId &&
                    candidate.mediaType.equals(currentMediaType, ignoreCase = true)
                  val posterUrl = remember(candidate.poster) { formatMatchPosterPreviewUrl(candidate.poster) }
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isCurrent) {
                      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    } else {
                      MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = if (isCurrent) {
                      BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                    } else {
                      BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    },
                    modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .clickable { onSelect(candidate) },
                  ) {
                    Row(
                      modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Box(
                        modifier = Modifier
                          .width(48.dp)
                          .height(72.dp)
                          .clip(RoundedCornerShape(8.dp))
                          .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center,
                      ) {
                        if (posterUrl != null) {
                          RemoteImage(
                            url = posterUrl,
                            contentDescription = candidate.title,
                            contentScale = ContentScale.Crop,
                            maxDimensionPx = 220,
                            modifier = Modifier.fillMaxSize(),
                          )
                        } else {
                          Icon(
                            imageVector = Icons.RoundedFilled.Movie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(22.dp),
                          )
                        }
                      }

                      Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                      ) {
                        Row(
                          modifier = Modifier.fillMaxWidth(),
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          Text(
                            text = candidate.title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                          )
                          if (isCurrent) {
                            Icon(
                              imageVector = Icons.RoundedFilled.CheckCircle,
                              contentDescription = "Selected",
                              tint = MaterialTheme.colorScheme.primary,
                              modifier = Modifier.size(18.dp),
                            )
                          }
                        }

                        Row(
                          horizontalArrangement = Arrangement.spacedBy(6.dp),
                          verticalAlignment = Alignment.CenterVertically,
                        ) {
                          val badges = buildList {
                            candidate.releaseYear?.takeIf { it.isNotBlank() }?.let { add(it) }
                            add(if (candidate.mediaType.equals("tv", ignoreCase = true)) "TV" else "MOVIE")
                            candidate.originalLanguage?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
                            candidate.voteAverage?.takeIf { it > 0f }?.let { add(String.format("★ %.1f", it)) }
                          }
                          Text(
                            text = badges.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }

                        val snippet = candidate.overview?.takeIf { it.isNotBlank() }
                        if (snippet != null) {
                          Text(
                            text = snippet,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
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

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(onClick = onDismiss) {
            Text("Cancel")
          }
        }
      }
    }
  }
}
