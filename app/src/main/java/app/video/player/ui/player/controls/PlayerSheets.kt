/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.player.controls

import app.video.player.ui.components.AppTooltipIconButton

import android.content.Intent
import android.net.Uri
import app.video.player.ui.components.AppToast as Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.video.player.R
import app.video.player.domain.download.AppDownloadManager
import app.video.player.domain.download.DownloadLocations
import app.video.player.domain.download.DownloadMetadata
import app.video.player.domain.download.DownloadSources
import app.video.player.domain.download.YtdlpDownloadEngine
import app.video.player.preferences.AdvancedPreferences
import app.video.player.preferences.MpvConfigControlledFeatures
import app.video.player.preferences.MpvConfigOverride
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.player.Decoder
import app.video.player.ui.player.Panels
import app.video.player.ui.player.PlayerViewModel
import app.video.player.ui.player.Sheets
import app.video.player.ui.player.TrackNode
import app.video.player.ui.player.controls.components.MpvConfigOwnedSheet
import app.video.player.ui.player.controls.components.sheets.AmbientSheet
import app.video.player.ui.player.controls.components.sheets.PostProcessingSheet
import app.video.player.ui.player.controls.components.sheets.AspectRatioSheet
import app.video.player.ui.player.controls.components.sheets.AudioPropertiesSheet
import app.video.player.ui.player.controls.components.sheets.AudioPropertyItem
import app.video.player.ui.player.controls.components.sheets.AudioTracksSheet
import app.video.player.ui.player.controls.rememberAudioAlbumArt
import app.video.player.ui.player.controls.components.sheets.ChaptersSheet
import app.video.player.ui.player.controls.components.sheets.PlaybackBookmarkEditor
import app.video.player.ui.player.controls.components.sheets.DecodersSheet
import app.video.player.ui.player.controls.components.sheets.FrameNavigationSheet
import app.video.player.ui.player.controls.components.sheets.MoreSheet
import app.video.player.ui.player.controls.components.sheets.OnlineSubtitleSearchSheet
import app.video.player.ui.player.controls.components.sheets.PlaybackSpeedSheet
import app.video.player.ui.player.controls.components.sheets.PlaylistSheet
import app.video.player.ui.player.controls.components.sheets.ScopesSheet
import app.video.player.ui.player.controls.components.sheets.SubtitlesSheet
import app.video.player.ui.player.controls.components.sheets.TimePickerDialog
import app.video.player.ui.player.controls.components.sheets.VideoZoomSheet
import app.video.player.ui.player.controls.components.sheets.VideoQualitySheet
import app.video.player.ui.player.setTrackSelectionId
import app.video.player.utils.device.DeviceFormFactor
import dev.vivvvek.seeker.Segment
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.koin.compose.koinInject
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState as composeCollectAsState

@Composable
fun PlayerSheets(
  sheetShown: Sheets,
  viewModel: app.video.player.ui.player.PlayerViewModel,
  // subtitles sheet
  subtitles: ImmutableList<TrackNode>,
  onAddSubtitle: (Uri) -> Unit,
  onToggleSubtitle: (Int) -> Unit,
  isSubtitleSelected: (Int) -> Boolean,
  subtitleSelectionIndicator: (Int) -> String?,
  onRemoveSubtitle: (Int) -> Unit,
  // audio sheet
  audioTracks: ImmutableList<TrackNode>,
  onAddAudio: (Uri) -> Unit,
  onSelectAudio: (TrackNode) -> Unit,
  // chapters sheet
  chapter: Segment?,
  chapters: ImmutableList<Segment>,
  onSeekToChapter: (Int) -> Unit,
  // Decoders sheet
  decoder: Decoder,
  onUpdateDecoder: (Decoder) -> Unit,
  // Speed sheet
  speed: Float,
  speedPresets: List<Float>,
  onSpeedChange: (Float) -> Unit,
  onAddSpeedPreset: (Float) -> Unit,
  onRemoveSpeedPreset: (Float) -> Unit,
  onResetSpeedPresets: () -> Unit,
  onMakeDefaultSpeed: (Float) -> Unit,
  onResetDefaultSpeed: () -> Unit,
  // More sheet
  onStartSleepTimer: (Int, Boolean) -> Unit,
  onOpenPanel: (Panels) -> Unit,
  onShowSheet: (Sheets) -> Unit,
  onDismissRequest: () -> Unit,
) {
  val isTelevision = DeviceFormFactor.isTelevision(LocalContext.current)
  val qualityDownloadAction = rememberQualityDownloadAction(viewModel)
  val advancedPreferences = koinInject<AdvancedPreferences>()
  val storedConfigOverrides by advancedPreferences.mpvConfOverrides.collectAsState()
  val configOwnedOptions =
    remember(storedConfigOverrides) { MpvConfigOverride.resolveOptionNames(storedConfigOverrides) }
  val fullyOwnedOptions =
    when (sheetShown) {
      Sheets.Decoders -> MpvConfigControlledFeatures.HARDWARE_DECODER
      Sheets.AmbientConfig -> MpvConfigControlledFeatures.AMBIENT
      Sheets.Equalizer -> setOf("af")
      Sheets.AspectRatios -> MpvConfigControlledFeatures.VIDEO_ASPECT
      else -> null
    }
  if (fullyOwnedOptions?.any(configOwnedOptions::contains) == true) {
    MpvConfigOwnedSheet(onDismissRequest)
    return
  }

  when (sheetShown) {
    Sheets.None -> {}
    Sheets.MediaInfo -> {
      val sessionState by app.video.player.ui.player.PlaybackSession.state.composeCollectAsState()
      val filePath = sessionState.currentItem?.let { item ->
        item.originalUri.takeIf(String::isNotBlank) ?: item.playableUri
      }.orEmpty()
      val mediaInfoState = remember(sessionState.generation, filePath) {
        app.video.player.ui.mediainfo.MpvMediaInfoParser.extractFromActivePlayer(filePath)
      }
      app.video.player.ui.mediainfo.MediaInfoBottomSheet(
        state = mediaInfoState,
        onDismiss = onDismissRequest,
      )
    }
    Sheets.BookmarkEditor -> PlaybackBookmarkEditor(viewModel, { onShowSheet(Sheets.Chapters) }, onDismissRequest)
    Sheets.SleepTimer -> {
      val sleepTimerTimeRemaining by viewModel.remainingTime.composeCollectAsState()
      val sleepTimerFadeOut by viewModel.sleepTimerFadeOut.composeCollectAsState()
      val sleepTimerFadeOutDuration by viewModel.sleepTimerFadeOutDuration.composeCollectAsState()

      TimePickerDialog(
        remainingTime = sleepTimerTimeRemaining,
        onDismissRequest = onDismissRequest,
        onTimeSelect = onStartSleepTimer,
        fadeOutEnabled = sleepTimerFadeOut,
        onToggleFadeOut = viewModel::setSleepTimerFadeOut,
        fadeOutDurationSeconds = sleepTimerFadeOutDuration,
        onChangeFadeOutDuration = viewModel::setSleepTimerFadeOutDuration,
        onCancelTimer = viewModel::cancelSleepTimer,
        onExtendTimer = viewModel::extendSleepTimer,
        remainingTrackSeconds = viewModel.remainingTrackSeconds(),
      )
    }
    Sheets.AudiobookRewind,
    Sheets.AudiobookSleepTimer,
    -> app.video.player.ui.player.controls.components.sheets.AudiobookSheet(
      sheetShown, viewModel::sleepAtCurrentChapterEnd, onDismissRequest,
    )
    Sheets.SubtitleTracks -> {
      val subtitlesPicker =
        rememberLauncherForActivityResult(
          ActivityResultContracts.OpenDocument(),
        ) {
          if (it == null) return@rememberLauncherForActivityResult
          onAddSubtitle(it)
        }
      val openSystemSubtitlePicker = {
        subtitlesPicker.launch(
          arrayOf(
            "text/plain",
            "text/srt",
            "text/vtt",
            "application/x-subrip",
            "application/x-subtitle",
            "text/x-ssa",
            "*/*",
          ),
        )
      }

      val subtitlesPreferences = koinInject<app.video.player.preferences.SubtitlesPreferences>()
      val savedPickerPath = subtitlesPreferences.pickerPath.get()

      val currentMediaTitle = viewModel.currentMediaTitle
      val matchToName =
        if (currentMediaTitle.isNotBlank()) {
          // Remove extension if present to improve matching
          currentMediaTitle.substringBeforeLast(".")
        } else {
          null
        }

      var showFilePicker by remember { mutableStateOf(false) }

      if (showFilePicker) {
        app.video.player.ui.browser.dialogs.FilePickerDialog(
          isOpen = true,
          currentPath = savedPickerPath,
          onDismiss = { showFilePicker = false },
          onPathChanged = { path ->
            if (path != null) {
              subtitlesPreferences.pickerPath.set(path)
            }
          },
          onFileSelected = { path ->
            showFilePicker = false
            onAddSubtitle(Uri.parse("file://$path"))
          },
          onSystemPickerRequest = {
            showFilePicker = false
            openSystemSubtitlePicker()
          },
          matchToName = matchToName,
        )
      }

      val subtitlesOff = subtitles.none { isSubtitleSelected(it.id) }

      SubtitlesSheet(
        tracks = subtitles.toImmutableList(),
        onToggleSubtitle = { id ->
          if (isTelevision) {
            viewModel.selectPrimarySubtitle(id)
            onDismissRequest()
          } else {
            onToggleSubtitle(id)
          }
        },
        isSubtitleSelected = isSubtitleSelected,
        subtitleSelectionIndicator = subtitleSelectionIndicator,
        onAddSubtitle = {
          if (app.video.player.BuildConfig.SCOPED_STORAGE_ONLY) {
            openSystemSubtitlePicker()
          } else {
            showFilePicker = true
          }
        },
        onRemoveSubtitle = onRemoveSubtitle,
        onOpenSubtitleSettings = { onOpenPanel(Panels.SubtitleSettings) },
        onOpenSubtitleDelay = { onOpenPanel(Panels.SubtitleDelay) },
        delayControlEnabled = setOf("sub-delay", "sub-speed").any { it !in configOwnedOptions },
        onOpenOnlineSearch = { onShowSheet(Sheets.OnlineSubtitleSearch) },
        onDismissRequest = onDismissRequest,
        subtitlesOff = subtitlesOff,
        onDisableSubtitles = {
          setTrackSelectionId("sid", null)
          setTrackSelectionId("secondary-sid", null)
          subtitlesPreferences.autoEnableSubtitles.set(false)
          if (isTelevision) onDismissRequest()
        },
      )
    }

    Sheets.OnlineSubtitleSearch -> {
      val isSearching by viewModel.isSearchingSub.composeCollectAsState()
      val isDownloading by viewModel.isDownloadingSub.composeCollectAsState()
      val results by viewModel.onlineSubtitleSearchResults.composeCollectAsState()
      val isOnlineSectionExpanded by viewModel.isOnlineSectionExpanded.composeCollectAsState()
      val subtitlesPreferences = koinInject<app.video.player.preferences.SubtitlesPreferences>()
      val subtitleSearchMode by subtitlesPreferences.onlineSubtitleSearchMode.collectAsState()

      // Media Search / Autocomplete
      val mediaResults by viewModel.mediaSearchResults.composeCollectAsState()
      val isSearchingMedia by viewModel.isSearchingMedia.composeCollectAsState()

      // TV Show / Seasons / Episodes
      val selectedTvShow by viewModel.selectedTvShow.composeCollectAsState()
      val isFetchingTvDetails by viewModel.isFetchingTvDetails.composeCollectAsState()
      val selectedSeason by viewModel.selectedSeason.composeCollectAsState()
      val seasonEpisodes by viewModel.seasonEpisodes.composeCollectAsState()
      val isFetchingEpisodes by viewModel.isFetchingEpisodes.composeCollectAsState()
      val selectedEpisode by viewModel.selectedEpisode.composeCollectAsState()

      OnlineSubtitleSearchSheet(
        onDismissRequest = onDismissRequest,
        onDownloadOnline = { viewModel.downloadSubtitle(it) },
        isSearching = isSearching,
        isDownloading = isDownloading,
        searchResults = results.toImmutableList(),
        isOnlineSectionExpanded = isOnlineSectionExpanded,
        onToggleOnlineSection = { viewModel.toggleOnlineSection() },
        mediaTitle = viewModel.currentMediaTitle,
        showWyzieSelection = subtitleSearchMode != app.video.player.repository.subtitle.OnlineSubtitleSearchMode.SUBHUB,
        // Autocomplete & Series Selection
        mediaSearchResults = mediaResults.toImmutableList(),
        isSearchingMedia = isSearchingMedia,
        onSearchMedia = viewModel::searchOnlineSubtitles,
        onSelectMedia = { viewModel.selectMedia(it) },
        selectedTvShow = selectedTvShow,
        isFetchingTvDetails = isFetchingTvDetails,
        selectedSeason = selectedSeason,
        onSelectSeason = { viewModel.selectSeason(it) },
        seasonEpisodes = seasonEpisodes.toImmutableList(),
        isFetchingEpisodes = isFetchingEpisodes,
        selectedEpisode = selectedEpisode,
        onSelectEpisode = { viewModel.selectEpisode(it) },
        onClearMediaSelection = { viewModel.clearMediaSelection() },
      )
    }

    Sheets.AudioTracks -> {
      val audioPicker =
        rememberLauncherForActivityResult(
          ActivityResultContracts.OpenDocument(),
        ) {
          if (it == null) return@rememberLauncherForActivityResult
          onAddAudio(it)
        }

      val audioPreferences = koinInject<app.video.player.preferences.AudioPreferences>()
      val savedPickerPath = audioPreferences.pickerPath.get()
      val openSystemAudioPicker = {
        audioPicker.launch(
          arrayOf(
            "audio/*",
            "application/ogg",
            "application/x-flac",
            "video/x-matroska",
            "video/*",
            "*/*",
          ),
        )
      }

      val currentMediaTitle = viewModel.currentMediaTitle
      val matchToName =
        if (currentMediaTitle.isNotBlank()) {
          currentMediaTitle.substringBeforeLast(".")
        } else {
          null
        }

      var showAudioFilePicker by remember { mutableStateOf(false) }

      val audioAllowedExtensions =
        remember {
          listOf(
            // Common compressed audio
            "mp3", "m4a", "aac", "ogg", "oga", "opus", "wma",
            // Lossless audio
            "flac", "alac", "wav", "wave", "ape", "tta", "tak", "aif", "aiff", "aifc",
            // Multichannel & surround / cinema formats
            "ac3", "eac3", "dts", "dtshd", "dts-hd", "thd", "truehd", "mlp",
            // Audio containers & video files with audio
            "mka", "mkv", "mp4", "webm", "caf", "weba",
            // Voice / telephony
            "amr", "awb", "spx", "3ga",
            // High-resolution DSD
            "dsf", "dff",
            // Legacy / Tracker / Misc
            "au", "snd", "ra", "mp1", "mp2", "mpa", "mpc", "mid", "midi",
          )
        }

      if (showAudioFilePicker) {
        app.video.player.ui.browser.dialogs.FilePickerDialog(
          isOpen = true,
          title = androidx.compose.ui.res.stringResource(
            app.video.player.R.string.player_sheets_external_audio_tracks,
          ),
          currentPath = savedPickerPath,
          onDismiss = { showAudioFilePicker = false },
          onPathChanged = { path ->
            if (path != null) {
              audioPreferences.pickerPath.set(path)
            }
          },
          onFileSelected = { path ->
            showAudioFilePicker = false
            onAddAudio(Uri.parse("file://$path"))
          },
          onSystemPickerRequest = {
            showAudioFilePicker = false
            openSystemAudioPicker()
          },
          matchToName = matchToName,
          allowedExtensions = audioAllowedExtensions,
        )
      }

      val isAudioOnly by viewModel.isAudioOnly.composeCollectAsState()
      AudioTracksSheet(
        tracks = audioTracks,
        onSelect = { track ->
          onSelectAudio(track)
          if (isTelevision) onDismissRequest()
        },
        onAddAudioTrack = {
          if (app.video.player.BuildConfig.SCOPED_STORAGE_ONLY) {
            openSystemAudioPicker()
          } else {
            showAudioFilePicker = true
          }
        },
        onOpenDelayPanel = { onOpenPanel(Panels.AudioDelay) },
        onOpenEqualizerSheet = { onShowSheet(Sheets.Equalizer) },
        delayControlEnabled = "audio-delay" !in configOwnedOptions,
        equalizerControlEnabled = "af" !in configOwnedOptions,
        audioChannelsEnabled = "audio-channels" !in configOwnedOptions,
        reverseStereoEnabled = "af" !in configOwnedOptions,
        isAudioOnly = isAudioOnly,
        audioEffectsEnabled = "af" !in configOwnedOptions,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.VideoQuality -> {
      val videoQualityTracks by viewModel.videoQualityTracks.collectAsState()
      val playbackState by app.video.player.ui.player.PlaybackSession.state.composeCollectAsState()
      val selectionGeneration = playbackState.generation
      VideoQualitySheet(
        tracks = videoQualityTracks,
        onSelect = { track -> viewModel.selectVideoQuality(track, selectionGeneration) },
        onDownload = qualityDownloadAction,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.Chapters -> {
      ChaptersSheetWithBookmarks(
        viewModel = viewModel,
        chapters = chapters,
        chapter = chapter,
        onSeekToChapter = onSeekToChapter,
        onShowSheet = onShowSheet,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.Decoders -> {
      DecodersSheet(
        selectedDecoder = decoder,
        onSelect = onUpdateDecoder,
        onDismissRequest,
      )
    }

    Sheets.More -> {
      val isAudioOnly by viewModel.isAudioOnly.composeCollectAsState()
      // Read here: an active sleep timer ticks every second, and collecting it in PlayerControls
      // re-ran the entire controls tree on each tick even while this sheet was closed.
      val sleepTimerTimeRemaining by viewModel.remainingTime.composeCollectAsState()
      val sleepTimerFadeOut by viewModel.sleepTimerFadeOut.composeCollectAsState()
      val sleepTimerFadeOutDuration by viewModel.sleepTimerFadeOutDuration.composeCollectAsState()
      val activeCastDevice by app.video.player.cast.DlnaCastManager.activeDevice.composeCollectAsState()
      var showDlnaCastDialog by remember { mutableStateOf(false) }
      val motionInterpolationEnabled by viewModel.isMotionInterpolation.composeCollectAsState()
      val audioPreferences = koinInject<app.video.player.preferences.AudioPreferences>()
      val playerPreferences = koinInject<app.video.player.preferences.PlayerPreferences>()
      val clearVoiceEnabled by viewModel.isClearVoiceEnabled.composeCollectAsState()
      val skipSilenceEnabled by viewModel.isSkipSilenceEnabled.composeCollectAsState()
      val skipSilenceSpeed by viewModel.skipSilenceSpeed.composeCollectAsState()
      val audioChannels by audioPreferences.audioChannels.collectAsState()
      val monoAudioEnabled = audioChannels == app.video.player.preferences.AudioChannels.Mono
      val nightWarmTintEnabled by playerPreferences.nightWarmTint.collectAsState()
      val dimOnLongPauseEnabled by playerPreferences.dimScreenOnLongPause.collectAsState()
      MoreSheet(
        remainingTime = sleepTimerTimeRemaining,
        onStartTimer = onStartSleepTimer,
        fadeOutEnabled = sleepTimerFadeOut,
        onToggleFadeOut = viewModel::setSleepTimerFadeOut,
        fadeOutDurationSeconds = sleepTimerFadeOutDuration,
        onChangeFadeOutDuration = viewModel::setSleepTimerFadeOutDuration,
        onCancelTimer = viewModel::cancelSleepTimer,
        onExtendTimer = viewModel::extendSleepTimer,
        remainingTrackSeconds = viewModel.remainingTrackSeconds(),
        onSaveFolderRule =
          if (!isAudioOnly) {
            {
              val saved = viewModel.saveCurrentFolderPlaybackRule()
              viewModel.showToast(if (saved) "Folder playback rule saved" else "Folder rules only apply to local folders")
              onDismissRequest()
            }
          } else {
            null
          },
        onClearFolderRule =
          if (!isAudioOnly) {
            {
              viewModel.clearCurrentFolderPlaybackRule()
              viewModel.showToast("Folder playback rule cleared")
              onDismissRequest()
            }
          } else {
            null
          },
        hasFolderRule = !isAudioOnly && viewModel.hasCurrentFolderPlaybackRule(),
        onOpenCastDialog = { showDlnaCastDialog = true },
        isCasting = activeCastDevice != null,
        motionInterpolationEnabled = motionInterpolationEnabled,
        onToggleMotionInterpolation = if (!isAudioOnly) viewModel::setMotionInterpolation else null,
        clearVoiceEnabled = clearVoiceEnabled,
        onToggleClearVoice = viewModel::setClearVoiceEnabled,
        skipSilenceEnabled = skipSilenceEnabled,
        onToggleSkipSilence = viewModel::setSkipSilenceEnabled,
        skipSilenceSpeed = skipSilenceSpeed,
        onChangeSkipSilenceSpeed = viewModel::setSkipSilenceSpeed,
        monoAudioEnabled = monoAudioEnabled,
        onToggleMonoAudio = { enabled ->
          audioPreferences.audioChannels.set(
            if (enabled) {
              app.video.player.preferences.AudioChannels.Mono
            } else {
              app.video.player.preferences.AudioChannels.AutoSafe
            },
          )
          viewModel.showToast(if (enabled) "Mono Audio: ON" else "Mono Audio: OFF")
        },
        nightWarmTintEnabled = nightWarmTintEnabled,
        onToggleNightWarmTint = if (!isAudioOnly) {
          { enabled ->
            playerPreferences.nightWarmTint.set(enabled)
            viewModel.showToast(if (enabled) "Night Warm Tint: ON" else "Night Warm Tint: OFF")
          }
        } else {
          null
        },
        dimOnLongPauseEnabled = dimOnLongPauseEnabled,
        onToggleDimOnLongPause = if (!isAudioOnly) {
          { enabled ->
            playerPreferences.dimScreenOnLongPause.set(enabled)
            viewModel.showToast(if (enabled) "Dim on Long Pause: ON" else "Dim on Long Pause: OFF")
          }
        } else {
          null
        },
        onDismissRequest = onDismissRequest,
        onEnterFiltersPanel = { onOpenPanel(Panels.VideoFilters) },
        onEnterSettingsPanel =
          if (!isTelevision && !isAudioOnly) ({ onOpenPanel(Panels.PlayerSettings) }) else null,
        onEnterEqualizerSheet = { onShowSheet(Sheets.Equalizer) },
        onEnterChaptersSheet = if (chapters.isNotEmpty()) ({ onShowSheet(Sheets.Chapters) }) else null,
        filtersEnabled = MpvConfigOverride.VIDEO_FILTERS.optionNames.any { it !in configOwnedOptions },
        equalizerEnabled = "af" !in configOwnedOptions,
      )

      if (showDlnaCastDialog) {
        DlnaCastDialog(
          viewModel = viewModel,
          activeDevice = activeCastDevice,
          onDismiss = { showDlnaCastDialog = false },
        )
      }
    }

    Sheets.PlaybackSpeed -> {
      PlaybackSpeedSheet(
        speed,
        onSpeedChange = onSpeedChange,
        speedPresets = speedPresets,
        onAddSpeedPreset = onAddSpeedPreset,
        onRemoveSpeedPreset = onRemoveSpeedPreset,
        onResetPresets = onResetSpeedPresets,
        onMakeDefault = onMakeDefaultSpeed,
        onResetDefault = onResetDefaultSpeed,
        onDismissRequest = onDismissRequest,
        speedControlEnabled = "speed" !in configOwnedOptions,
        pitchCorrectionEnabled = "audio-pitch-correction" !in configOwnedOptions,
      )
    }

    Sheets.VideoZoom -> {
      val videoZoom by viewModel.videoZoom.composeCollectAsState()
      VideoZoomSheet(
        videoZoom = videoZoom,
        onSetVideoZoom = viewModel::setVideoZoom,
        onResetVideoPan = viewModel::resetVideoPan,
        onDismissRequest = onDismissRequest,
        zoomControlEnabled = "video-zoom" !in configOwnedOptions,
        panControlEnabled = setOf("video-pan-x", "video-pan-y").any { it !in configOwnedOptions },
      )
    }

    Sheets.AspectRatios -> {
      val playerPreferences = koinInject<app.video.player.preferences.PlayerPreferences>()
      val customRatiosSet by playerPreferences.customAspectRatios.collectAsState()
      val autoCropEnabled by playerPreferences.autoCropBlackBars.collectAsState()
      val currentRatio by viewModel.currentAspectRatio.composeCollectAsState()
      val autoCropState by viewModel.autoCropState.composeCollectAsState()
      val customRatios =
        customRatiosSet.mapNotNull { str ->
          val parts = str.split("|")
          if (parts.size == 2) {
            app.video.player.ui.player.controls.components.sheets.AspectRatio(
              label = parts[0],
              ratio = parts[1].toDoubleOrNull() ?: return@mapNotNull null,
              isCustom = true,
            )
          } else {
            null
          }
        }

      AspectRatioSheet(
        currentRatio = currentRatio,
        customRatios = customRatios,
        autoCropEnabled = autoCropEnabled,
        autoCropState = autoCropState,
        autoCropControlEnabled = MpvConfigControlledFeatures.AUTO_CROP.none(configOwnedOptions::contains),
        onAutoCropChanged = viewModel::setAutoCropBlackBars,
        onSelectRatio = { ratio ->
          if (ratio < 0) {
            // Default selected - apply Fit mode
            viewModel.changeVideoAspect(app.video.player.ui.player.VideoAspect.Fit)
          } else {
            // Custom ratio selected
            viewModel.setCustomAspectRatio(ratio)
          }
        },
        onAddCustomRatio = { label, ratio ->
          playerPreferences.customAspectRatios.set(customRatiosSet + "$label|$ratio")
          viewModel.setCustomAspectRatio(ratio)
        },
        onDeleteCustomRatio = { ratio ->
          val toRemove = "${ratio.label}|${ratio.ratio}"
          playerPreferences.customAspectRatios.set(customRatiosSet - toRemove)
          // If the deleted ratio is currently active, reset to default (Fit)
          if (kotlin.math.abs(currentRatio - ratio.ratio) < 0.01) {
            viewModel.changeVideoAspect(app.video.player.ui.player.VideoAspect.Fit)
          }
        },
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.FrameNavigation -> {
      LaunchedEffect(Unit) {
        viewModel.hideControls()
        viewModel.panelShown.value = Panels.None
      }
      val currentFrame by viewModel.currentFrame.composeCollectAsState()
      val totalFrames by viewModel.totalFrames.composeCollectAsState()
      FrameNavigationSheet(
        currentFrame = currentFrame,
        totalFrames = totalFrames,
        onUpdateFrameInfo = viewModel::updateFrameInfo,
        onPause = viewModel::pause,
        onUnpause = viewModel::unpause,
        onPauseUnpause = viewModel::pauseUnpause,
        onSeekToFrame = { targetFrame, finished ->
          viewModel.seekToFrame(targetFrame, totalFrames, finished)
        },
        onCancelFrameSeek = viewModel::cancelFrameSeek,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.Playlist -> {
      val playbackState by app.video.player.ui.player.PlaybackSession.state.composeCollectAsState()
      if (playbackState.currentItem?.audiobook != null) {
        ChaptersSheetWithBookmarks(
          viewModel = viewModel,
          chapters = chapters,
          chapter = chapter,
          onSeekToChapter = onSeekToChapter,
          onShowSheet = onShowSheet,
          onDismissRequest = onDismissRequest,
        )
      } else {
        // Observe playlist updates
        val playlist by viewModel.playlistItems.collectAsState()
        val isAudioOnly by viewModel.isAudioOnly.collectAsState()
        val playerPreferences = koinInject<app.video.player.preferences.PlayerPreferences>()

        val playlistImmutable = remember(playlist) { playlist.toImmutableList() }

        if (playlistImmutable.isNotEmpty()) {
          val totalCount = playlistImmutable.size
          val isM3U = viewModel.isPlaylistM3U()
          PlaylistSheet(
            playlist = playlistImmutable,
            onDismissRequest = onDismissRequest,
            onItemClick = { item ->
              viewModel.playPlaylistItem(item.index)
            },
            onReorder = { from, to ->
              viewModel.reorderPlaylistItem(from, to)
            },
            totalCount = totalCount,
            isM3UPlaylist = isM3U,
            playerPreferences = playerPreferences,
            isAudioOnly = isAudioOnly,
          )
        }
      }
    }

    Sheets.AmbientConfig -> {
      AmbientSheet(
        viewModel = viewModel,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.PostProcessingConfig -> {
      PostProcessingSheet(
        viewModel = viewModel,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.Equalizer -> {
      val equalizerState by viewModel.equalizerState.collectAsState()
      app.video.player.ui.player.controls.components.sheets.EqualizerSheet(
        state = equalizerState,
        onEnabledChanged = viewModel::setEqualizerEnabled,
        onModeChanged = viewModel::setEqualizerMode,
        onPresetSelected = viewModel::applyEqualizerPreset,
        onBandChanged = viewModel::setEqualizerBandGain,
        onToneChanged = viewModel::setEqualizerTone,
        onToneFocusChanged = viewModel::setEqualizerToneFocused,
        onVolumeBoostChanged = viewModel::setEqualizerVolumeBoost,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.AudioProperties -> {
      val playback by app.video.player.ui.player.PlaybackSession.state.collectAsState()
      val metadata by app.video.player.ui.player.PlaybackSession.propNode["metadata"].collectAsState()
      val tracks by viewModel.audioTracks.collectAsState()
      val sampleRate by app.video.player.ui.player.PlaybackSession.propInt["audio-params/samplerate"].collectAsState()
      androidx.compose.runtime.key(playback.generation) {
        val artwork = rememberAudioAlbumArt(
          pathOrUri = playback.currentItem?.originalUri,
          artworkUri = playback.currentItem?.artworkUri,
          title = playback.currentItem?.title,
          artist = playback.currentItem?.artist,
        )
        val properties by produceState<List<AudioPropertyItem>?>(
          null,
          playback.phase, metadata, tracks, sampleRate,
        ) {
          value = viewModel.getAudioPropertiesData()
        }
        AudioPropertiesSheet(
          properties = properties.orEmpty(),
          onDismissRequest = onDismissRequest,
          isLoading = properties == null,
          artwork = artwork,
          mediaTitle = playback.currentItem?.title,
          artistName = playback.currentItem?.artist,
        )
      }
    }

    Sheets.Lyrics -> {
      app.video.player.ui.player.controls.components.sheets.LyricsSheet(
        viewModel = viewModel,
        onDismiss = onDismissRequest,
      )
    }

    Sheets.LyricsProvider -> {}

    Sheets.LyricsEditor -> {}

    Sheets.Scopes -> {
      ScopesSheet(
        viewModel = viewModel,
        audioTracks = audioTracks,
        onSelectAudio = onSelectAudio,
        onDismissRequest = onDismissRequest,
      )
    }

    Sheets.LyricsTranslate -> {}
  }
}

@Composable
private fun rememberQualityDownloadAction(viewModel: PlayerViewModel): ((TrackNode) -> Unit)? {
  val context = LocalContext.current
  val downloadManager = koinInject<AppDownloadManager>()
  val ytdlpEngine = koinInject<YtdlpDownloadEngine>()
  var pendingRequest by remember { mutableStateOf<PlayerViewModel.QualityDownloadRequest?>(null) }

  val enqueueRequest: (PlayerViewModel.QualityDownloadRequest) -> Unit = enqueue@{ request ->
    val formatSelector = request.formatSelector ?: return@enqueue
    ytdlpEngine.enqueue(
      url = request.sourceUrl,
      title = request.title,
      directory = downloadManager.locations.linksDir(),
      formatSelector = formatSelector,
      mergeSeparateStreams = request.mergeSeparateStreams,
    )
    Toast.makeText(context, R.string.downloads_queued, Toast.LENGTH_SHORT).show()
  }
  val locationPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      val request = pendingRequest
      pendingRequest = null
      if (uri == null || request == null) return@rememberLauncherForActivityResult

      runCatching {
        context.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
      }
      if (downloadManager.locations.setLocationFromTree(uri) == null) {
        Toast.makeText(context, R.string.downloads_location_invalid, Toast.LENGTH_LONG).show()
      } else {
        enqueueRequest(request)
      }
    }

  if (!viewModel.canDownloadCurrentVideoQuality()) return null
  return download@{ track ->
    val request = viewModel.qualityDownloadRequest(track) ?: return@download
    if (downloadManager.locations.isUsingCustomLocation()) {
      enqueueRequest(request)
    } else {
      pendingRequest = request
      locationPicker.launch(null)
    }
  }
}

@Composable
private fun ChaptersSheetWithBookmarks(
  viewModel: app.video.player.ui.player.PlayerViewModel,
  chapters: ImmutableList<Segment>,
  chapter: Segment?,
  onSeekToChapter: (Int) -> Unit,
  onShowSheet: (Sheets) -> Unit,
  onDismissRequest: () -> Unit,
) {
  val bookmarks by viewModel.playbackBookmarks.composeCollectAsState()
  val sourceChapters by viewModel.sourceChapters.composeCollectAsState()
  val isHydratingYouTubeChapters by viewModel.isHydratingYouTubeChapters.composeCollectAsState()
  val mediaId by viewModel.bookmarkMediaId.composeCollectAsState()
  val currentItem = app.video.player.ui.player.PlaybackSession.state.composeCollectAsState().value.currentItem
  val isYouTubeVideo =
    currentItem != null &&
      app.video.player.ui.player.YouTubePlaybackResolver.isYouTubeItem(currentItem)
  val youtubeChapters =
    remember(currentItem, isYouTubeVideo) {
      if (!isYouTubeVideo) {
        emptyList()
      } else {
        currentItem.youtubeChapters.ifEmpty {
          app.video.player.data.youtube.YouTubeChapterParser.parse(
            description = currentItem.youtubeDescription,
            durationSeconds = currentItem.durationSeconds ?: 0,
          )
        }
      }
    }
  LaunchedEffect(currentItem?.stableId, isYouTubeVideo, youtubeChapters.isEmpty()) {
    if (isYouTubeVideo && youtubeChapters.isEmpty()) {
      viewModel.ensureYouTubeChaptersHydrated(force = true)
    }
  }
  val scope = rememberCoroutineScope()
  val context = LocalContext.current
  var deleting by remember(mediaId) { mutableStateOf(false) }
  ChaptersSheet(
    chapters = chapters,
    currentChapter = chapter,
    onClick = { onSeekToChapter(chapters.indexOf(it)) },
    onDismissRequest = onDismissRequest,
    hasSourceChapters = sourceChapters.isNotEmpty(),
    youtubeChapters = youtubeChapters,
    isLoadingChapters = isYouTubeVideo && youtubeChapters.isEmpty() && isHydratingYouTubeChapters,
    itemActions = { segment ->
      bookmarks.firstOrNull { it.mediaId == mediaId && it.title == segment.name && viewModel.bookmarkPositionMs(it) / 1000f == segment.start }?.let { bookmark ->
        val editBookmarkTitle = androidx.compose.ui.res.stringResource(R.string.audiobook_bookmark_name)
        AppTooltipIconButton(
          tooltipTitle = editBookmarkTitle,
          tooltipDescription = "Rename playback bookmark",
          enabled = !deleting,
          onClick = {
            if (viewModel.preparePlaybackBookmark(bookmark)) onShowSheet(Sheets.BookmarkEditor)
          },
        ) {
          app.video.player.ui.icons.Icon(app.video.player.ui.icons.Icons.RoundedFilled.Edit, editBookmarkTitle)
        }
        val deleteBookmarkTitle = androidx.compose.ui.res.stringResource(R.string.audiobook_delete_bookmark)
        AppTooltipIconButton(
          tooltipTitle = deleteBookmarkTitle,
          tooltipDescription = "Delete playback bookmark",
          enabled = !deleting,
          onClick = {
            deleting = true
            scope.launch {
              try {
                viewModel.deletePlaybackBookmark(bookmark)
              } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
              } catch (_: Exception) {
                Toast.makeText(context, R.string.playback_bookmark_update_failed, Toast.LENGTH_SHORT).show()
              } finally {
                deleting = false
              }
            }
          },
        ) {
          app.video.player.ui.icons.Icon(app.video.player.ui.icons.Icons.RoundedFilled.Delete, deleteBookmarkTitle)
        }
      }
    },
  )
}

@Composable
internal fun DlnaCastDialog(
  viewModel: app.video.player.ui.player.PlayerViewModel,
  activeDevice: app.video.player.cast.DlnaDevice?,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var scanning by remember { mutableStateOf(true) }
  var devices by remember { mutableStateOf<List<app.video.player.cast.DlnaDevice>>(emptyList()) }
  var statusMsg by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    scanning = true
    devices = app.video.player.cast.DlnaCastManager.discoverDevices(context = context)
    scanning = false
  }

  androidx.compose.material3.AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Cast to TV / DLNA") },
    text = {
      Column(
        modifier = Modifier.animateContentSize(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
      ) {
        if (activeDevice != null) {
          Text(
            text = "Connected: ${activeDevice.friendlyName}",
            style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
            color = androidx.compose.material3.MaterialTheme.colorScheme.primary,
          )
          Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(
              onClick = { scope.launch { app.video.player.cast.DlnaCastManager.pause(activeDevice) } },
            ) {
              Text("Pause")
            }
            androidx.compose.material3.OutlinedButton(
              onClick = { scope.launch { app.video.player.cast.DlnaCastManager.resume(activeDevice) } },
            ) {
              Text("Play")
            }
            androidx.compose.material3.TextButton(
              onClick = {
                scope.launch {
                  app.video.player.cast.DlnaCastManager.stop()
                  statusMsg = "Stopped casting"
                }
              },
            ) {
              Text("Stop")
            }
          }
        }

        when {
          scanning -> Text("Scanning Wi-Fi for DLNA / UPnP devices...")
          devices.isEmpty() -> Text("No DLNA TVs or speakers found on your Wi-Fi network.")
          else -> {
            devices.forEach { device ->
              androidx.compose.material3.TextButton(
                onClick = {
                  val item = app.video.player.ui.player.PlaybackSession.state.value.currentItem
                  val mediaUri = item?.playableUri?.takeIf { it.isNotBlank() } ?: item?.originalUri
                  if (mediaUri.isNullOrBlank()) {
                    statusMsg = "No active media to cast"
                  } else {
                    statusMsg = "Casting to ${device.friendlyName}..."
                    scope.launch {
                      app.video.player.cast.DlnaCastManager.castMedia(
                        context = context,
                        device = device,
                        mediaUri = mediaUri,
                        title = item?.title?.ifBlank { viewModel.currentMediaTitle } ?: viewModel.currentMediaTitle,
                        mimeType = item?.mimeType,
                      ).onSuccess {
                        viewModel.pause()
                        viewModel.showToast("Casting to ${device.friendlyName}")
                        onDismiss()
                      }.onFailure { err ->
                        statusMsg = err.message ?: "Cast failed"
                      }
                    }
                  }
                },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text =
                    if (device.modelName.isNullOrBlank()) {
                      device.friendlyName
                    } else {
                      "${device.friendlyName} (${device.modelName})"
                    },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }
        }
        statusMsg?.let { msg ->
          Text(
            text = msg,
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    },
    confirmButton = {
      androidx.compose.material3.TextButton(
        enabled = !scanning,
        onClick = {
          scope.launch {
            scanning = true
            devices = app.video.player.cast.DlnaCastManager.discoverDevices(context = context)
            scanning = false
          }
        },
      ) {
        Text("Rescan")
      }
    },
    dismissButton = {
      androidx.compose.material3.TextButton(onClick = onDismiss) {
        Text("Close")
      }
    },
  )
}
