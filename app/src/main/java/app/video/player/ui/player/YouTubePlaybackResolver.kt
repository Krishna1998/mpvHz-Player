/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player

import android.content.Context
import android.net.Uri
import android.util.Log
import app.video.player.data.youtube.JioSaavnAudioMatcher
import app.video.player.data.youtube.JioSaavnMatchedStream
import app.video.player.data.youtube.YouTubeAudioTrack
import app.video.player.data.youtube.YouTubeQualityOption
import app.video.player.data.youtube.YouTubeQualityPicker
import app.video.player.data.youtube.YouTubeRepository
import app.video.player.data.youtube.YouTubeStreamProxy
import app.video.player.data.youtube.YouTubeStreamResult
import app.video.player.data.youtube.YouTubeTabStore
import app.video.player.data.youtube.YouTubeVideoItem
import app.video.player.utils.media.HttpUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.koin.core.context.GlobalContext
import java.util.Locale

internal sealed interface YouTubePlaybackResolveResult {
  data class Resolved(val item: PlaybackItem) : YouTubePlaybackResolveResult

  data class Unavailable(val reason: String) : YouTubePlaybackResolveResult
}

/**
 * Shared YouTube queue-item resolver for both foreground [PlayerActivity] and detached
 * [MediaPlaybackService] / MiniPlayer playback.
 */
internal object YouTubePlaybackResolver {
  private const val TAG = "YouTubePlaybackResolver"
  private const val STREAM_RESOLVE_RETRY_DELAY_MS = 350L

  fun isYouTubeItem(item: PlaybackItem): Boolean =
    item.stableId.startsWith("youtube:") || HttpUtils.isYouTubeUrl(item.originalUri)

  fun extractVideoId(item: PlaybackItem): String? {
    if (!isYouTubeItem(item)) return null
    return item.stableId
      .takeIf { it.startsWith("youtube:") }
      ?.removePrefix("youtube:")
      ?.takeIf { it.isNotBlank() }
      ?: runCatching { HttpUtils.extractYouTubeVideoId(Uri.parse(item.originalUri)) }.getOrNull()
  }

  fun toYouTubeVideoItem(item: PlaybackItem): YouTubeVideoItem? {
    val videoId = extractVideoId(item) ?: return null
    val durationSec = (item.durationSeconds ?: 0).coerceAtLeast(0)
    return YouTubeVideoItem(
      videoId = videoId,
      title = item.title?.takeIf { it.isNotBlank() } ?: "YouTube Video",
      channelName = item.artist?.takeIf { it.isNotBlank() } ?: "YouTube",
      durationSeconds = durationSec,
      durationText =
        if (durationSec > 0) {
          val h = durationSec / 3600
          val m = (durationSec % 3600) / 60
          val s = durationSec % 60
          if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
          else String.format(Locale.US, "%d:%02d", m, s)
        } else {
          ""
        },
      thumbnailUrl =
        item.artworkUri?.takeIf { it.isNotBlank() }
          ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
      isYouTubeMusic = item.isYouTubeMusic,
    )
  }

  fun needsResolution(item: PlaybackItem): Boolean {
    if (!isYouTubeItem(item)) return false
    if (item.playableUri == item.originalUri || HttpUtils.isYouTubeUrl(item.playableUri)) return true
    return isCachedQualityMismatched(item)
  }

  private fun isCachedQualityMismatched(item: PlaybackItem): Boolean {
    if (item.youtubeQualities.isEmpty()) return false
    val audioQuality = item.youtubeQualities.firstOrNull { it.isAudioOnly }
    val hasVideoQuality = item.youtubeQualities.any { !it.isAudioOnly }
    val usingAudioStream =
      item.mimeType?.startsWith("audio/", ignoreCase = true) == true ||
        (audioQuality != null && item.selectedYoutubeQualityLabel == audioQuality.label)
    return if (item.preferAudioMode) {
      audioQuality != null && !usingAudioStream
    } else {
      hasVideoQuality && usingAudioStream
    }
  }

  fun pickPreferredVideoQuality(
    context: Context,
    qualities: List<YouTubeQualityOption>,
    preferredHeight: Int,
  ): YouTubeQualityOption? {
    val videoHeight = if (preferredHeight == 0) 720 else preferredHeight
    return YouTubeQualityPicker
      .pickPreferredQuality(context, qualities, videoHeight)
      ?.takeUnless { it.isAudioOnly }
      ?: qualities.firstOrNull { !it.isAudioOnly }
  }

  fun pickPreferredVideoQualityLabel(
    context: Context,
    qualities: List<YouTubeQualityOption>,
    preferredHeight: Int,
  ): String? = pickPreferredVideoQuality(context, qualities, preferredHeight)?.label

  suspend fun resolveQueueItemIfNeeded(
    context: Context,
    item: PlaybackItem,
    forceRefresh: Boolean = false,
  ): YouTubePlaybackResolveResult {
    if (!isYouTubeItem(item)) return YouTubePlaybackResolveResult.Resolved(item)

    if (!forceRefresh && (item.preferAudioMode || item.isYouTubeMusic)) {
      val cachedVid = extractVideoId(item)
      val cachedFile = app.video.player.data.youtube.CommuteQueueCache.findCachedAudioFile(context, cachedVid)
      if (cachedFile != null) {
        return YouTubePlaybackResolveResult.Resolved(
          item.copy(
            playableUri = Uri.fromFile(cachedFile).toString(),
            mimeType = "audio/*",
            preferAudioMode = true,
          ),
        )
      }
    }

    val koin = GlobalContext.get()
    val repository = koin.get<YouTubeRepository>()
    val streamProxy = koin.get<YouTubeStreamProxy>()
    val tabStore = koin.get<YouTubeTabStore>()
    val jioSaavnMatcher = koin.get<JioSaavnAudioMatcher>()
    val preferredHeight = if (item.preferAudioMode) 0 else tabStore.config.value.preferredQualityHeight

    // Re-use already fetched qualities when only switching Audio <-> Video mode on a cached item.
    if (!forceRefresh && item.youtubeQualities.isNotEmpty() &&
      item.playableUri != item.originalUri && !HttpUtils.isYouTubeUrl(item.playableUri)
    ) {
      if (!isCachedQualityMismatched(item)) {
        return YouTubePlaybackResolveResult.Resolved(enrichMetadataIfMissing(item))
      }
      val targetQuality =
        if (item.preferAudioMode) {
          item.youtubeQualities.firstOrNull { it.isAudioOnly } ?: item.youtubeQualities.firstOrNull()
        } else {
          item.youtubeQualities.firstOrNull { !it.isAudioOnly && it.label == item.preferredYoutubeVideoQualityLabel }
            ?: pickPreferredVideoQuality(context, item.youtubeQualities, tabStore.config.value.preferredQualityHeight)
        }
      if (targetQuality != null) {
        val proxyUrls = streamProxy.registerQualityUrls(targetQuality, item.youtubeAudioTracks)
        val isAudio = item.preferAudioMode || targetQuality.isAudioOnly
        val updated =
          item.copy(
            playableUri = proxyUrls.playableUri,
            externalAudioUrl = proxyUrls.externalAudioUrl,
            headers = item.headers + proxyUrls.headers,
            mimeType = if (isAudio) "audio/*" else "video/*",
            selectedYoutubeQualityLabel = targetQuality.label,
            youtubeAudioTracks = proxyUrls.audioTracks.ifEmpty { item.youtubeAudioTracks },
            preferredYoutubeVideoQualityLabel =
              if (targetQuality.isAudioOnly) {
                item.preferredYoutubeVideoQualityLabel
                  ?: pickPreferredVideoQualityLabel(
                    context,
                    item.youtubeQualities,
                    tabStore.config.value.preferredQualityHeight,
                  )
              } else {
                targetQuality.label
              },
            preferAudioMode = item.preferAudioMode || targetQuality.isAudioOnly,
          )
        return YouTubePlaybackResolveResult.Resolved(enrichMetadataIfMissing(updated))
      }
    }

    if (!forceRefresh && item.playableUri != item.originalUri && !HttpUtils.isYouTubeUrl(item.playableUri)) {
      if (item.youtubeChapters.isNotEmpty()) {
        return YouTubePlaybackResolveResult.Resolved(enrichMetadataIfMissing(item))
      }
      val videoId = extractVideoId(item)
      val enrichedChapters =
        if (!videoId.isNullOrBlank()) {
          val meta = runCatching { repository.fetchVideoDetailsAndRelated(videoId) }.getOrNull()
          val desc = meta?.description?.takeIf { it.isNotBlank() } ?: item.youtubeDescription
          val parsed =
            meta?.chapters.orEmpty().ifEmpty {
              app.video.player.data.youtube.YouTubeChapterParser.parse(
                description = desc,
                durationSeconds = item.durationSeconds ?: 0,
              )
            }
          if (parsed.isNotEmpty() || desc != item.youtubeDescription) {
            item.copy(youtubeDescription = desc, youtubeChapters = parsed)
          } else {
            item
          }
        } else {
          item
        }
      return YouTubePlaybackResolveResult.Resolved(enrichMetadataIfMissing(enrichedChapters))
    }

    val videoId =
      item.stableId.removePrefix("youtube:").takeIf { item.stableId.startsWith("youtube:") && it.isNotBlank() }
        ?: HttpUtils.extractYouTubeVideoId(Uri.parse(item.originalUri))
    if (videoId.isNullOrBlank()) {
      return YouTubePlaybackResolveResult.Unavailable("Invalid YouTube video ID")
    }

    val preferHighYouTubeAudio =
      tabStore.config.value.preferHighQualityYouTubeAudio &&
        (item.isYouTubeMusic || item.preferAudioMode)
    val shouldTryJioSaavn =
      tabStore.config.value.preferJioSaavn320kbps &&
        (item.isYouTubeMusic || item.preferAudioMode)
    val (baseResolvedStream, jioSaavnMatch) =
      coroutineScope {
        val ytDeferred =
          async {
            var res =
              repository.resolveStream(
                videoId = videoId,
                forceRefresh = forceRefresh,
                preferHighBitrateAudio = preferHighYouTubeAudio,
              ).getOrNull()
            if (res == null) {
              delay(STREAM_RESOLVE_RETRY_DELAY_MS)
              res =
                repository.resolveStream(
                  videoId = videoId,
                  forceRefresh = forceRefresh,
                  preferHighBitrateAudio = preferHighYouTubeAudio,
                ).getOrNull()
            }
            res
          }
        val saavnDeferred =
          if (shouldTryJioSaavn && !item.title.isNullOrBlank()) {
            async {
              jioSaavnMatcher.findBestMatch(
                videoId = videoId,
                title = item.title.orEmpty(),
                artist = item.artist.orEmpty(),
                durationSeconds = item.durationSeconds ?: 0,
              )
            }
          } else {
            null
          }
        ytDeferred.await() to saavnDeferred?.await()
      }
    val fallbackSaavnMatch =
      if (baseResolvedStream == null &&
        jioSaavnMatch == null &&
        (item.isYouTubeMusic || item.preferAudioMode) &&
        !item.title.isNullOrBlank()
      ) {
        jioSaavnMatcher.findBestMatch(
          videoId = videoId,
          title = item.title.orEmpty(),
          artist = item.artist.orEmpty(),
          durationSeconds = item.durationSeconds ?: 0,
        )
      } else {
        jioSaavnMatch
      }
    val effectiveBaseStream =
      baseResolvedStream
        ?: if (fallbackSaavnMatch != null && (item.isYouTubeMusic || item.preferAudioMode)) {
          YouTubeStreamResult(
            video =
              toYouTubeVideoItem(item)
                ?: YouTubeVideoItem(
                  videoId = videoId,
                  title = item.title?.takeIf { it.isNotBlank() } ?: "YouTube Audio",
                  channelName = item.artist?.takeIf { it.isNotBlank() } ?: "YouTube",
                  durationSeconds = item.durationSeconds ?: 0,
                  durationText = "",
                  thumbnailUrl = item.artworkUri.orEmpty(),
                  isYouTubeMusic = item.isYouTubeMusic,
                ),
            qualities = emptyList(),
            audioTracks = emptyList(),
            captions = emptyList(),
          )
        } else {
          Log.w(TAG, "Failed to resolve YouTube stream for $videoId")
          return YouTubePlaybackResolveResult.Unavailable(
            "YouTube verification required or stream unavailable for $videoId — tap Settings → Verify / Sign in",
          )
        }
    val finalSaavnMatch =
      if (effectiveBaseStream.video.isLive) {
        null
      } else {
        fallbackSaavnMatch ?: if (shouldTryJioSaavn) {
          jioSaavnMatcher.findBestMatch(
            videoId = videoId,
            title = effectiveBaseStream.video.title,
            artist = effectiveBaseStream.video.channelName,
            durationSeconds = effectiveBaseStream.video.durationSeconds,
          )
        } else {
          null
        }
      }
    val streamWithYouTubeAudio =
      if (finalSaavnMatch == null && preferHighYouTubeAudio && baseResolvedStream != null) {
        applyHighQualityYouTubeAudio(effectiveBaseStream)
      } else {
        effectiveBaseStream
      }
    val resolvedStream = applyJioSaavnMatch(streamWithYouTubeAudio, finalSaavnMatch)

    val liveAudioRadio = resolvedStream.video.isLive && (item.preferAudioMode || tabStore.config.value.liveStreamAudioRadioMode)
    val effectivePreferredHeight = if (liveAudioRadio) 0 else preferredHeight
    val chosenQuality =
      YouTubeQualityPicker.pickPreferredQuality(context, resolvedStream.qualities, effectivePreferredHeight)
        ?: return YouTubePlaybackResolveResult.Unavailable("No playable streams for $videoId")

    val proxyUrls = streamProxy.registerQualityUrls(chosenQuality, resolvedStream.audioTracks)
    tabStore.recordWatch(resolvedStream.video)

    val isAudio = item.preferAudioMode || liveAudioRadio || chosenQuality.isAudioOnly
    val videoQualityLabel =
      if (chosenQuality.isAudioOnly) {
        item.preferredYoutubeVideoQualityLabel
          ?: pickPreferredVideoQualityLabel(
            context,
            resolvedStream.qualities,
            tabStore.config.value.preferredQualityHeight,
          )
      } else {
        chosenQuality.label
      }

        val resolvedDuration = resolvedStream.video.durationSeconds.takeIf { it > 0 } ?: item.durationSeconds
        val mergedDescription = resolvedStream.description.ifBlank { item.youtubeDescription }
        val mergedChapters =
          resolvedStream.chapters
            .ifEmpty { item.youtubeChapters }
            .ifEmpty {
              app.video.player.data.youtube.YouTubeChapterParser.parse(
                description = mergedDescription,
                durationSeconds = resolvedDuration ?: 0,
              )
            }
    val resolvedItem =
      item.copy(
        playableUri = proxyUrls.playableUri,
        externalAudioUrl = proxyUrls.externalAudioUrl,
        headers = item.headers + proxyUrls.headers,
        title = resolvedStream.video.title.ifBlank { item.title.orEmpty() },
        artist = resolvedStream.video.channelName.ifBlank { item.artist.orEmpty() },
        mimeType = if (isAudio) "audio/*" else "video/*",
        artworkUri = resolvedStream.video.thumbnailUrl.ifBlank { item.artworkUri.orEmpty() },
        durationSeconds = resolvedDuration,
        youtubeQualities = resolvedStream.qualities,
        selectedYoutubeQualityLabel = chosenQuality.label,
        youtubeAudioTracks = proxyUrls.audioTracks,
        youtubeCaptions = resolvedStream.captions,
        youtubeDescription = mergedDescription,
        youtubeChapters = mergedChapters,
        preferAudioMode = item.preferAudioMode || liveAudioRadio || chosenQuality.isAudioOnly,
        isLiveStream = resolvedStream.video.isLive,
        preferredYoutubeVideoQualityLabel = videoQualityLabel,
      )
    return YouTubePlaybackResolveResult.Resolved(enrichMetadataIfMissing(resolvedItem))
  }

  fun hasExternalAudio(item: PlaybackItem): Boolean =
    item.youtubeAudioTracks.isNotEmpty() || !item.externalAudioUrl.isNullOrBlank()

  fun attachExternalAudioTracks(
    loadGeneration: Long,
    item: PlaybackItem,
  ) {
    if (!PlaybackSession.isCurrentGeneration(loadGeneration)) return
    val tracks = item.youtubeAudioTracks
    if (tracks.isNotEmpty()) {
      val isAudioOnlyStream = item.preferAudioMode || item.mimeType?.startsWith("audio/", ignoreCase = true) == true
      tracks.take(16).forEachIndexed { index, track ->
        if (!PlaybackSession.isCurrentGeneration(loadGeneration)) return
        // When playing an audio-only primary stream, track 0 is already loaded as the main stream.
        if (isAudioOnlyStream && index == 0 && track.url == item.playableUri) return@forEachIndexed
        val flag = if (index == 0) "select" else "auto"
        if (track.languageCode.isNotBlank()) {
          PlaybackSession.commandForGeneration(
            loadGeneration,
            "audio-add",
            track.url,
            flag,
            track.displayName,
            track.languageCode,
          )
        } else {
          PlaybackSession.commandForGeneration(
            loadGeneration,
            "audio-add",
            track.url,
            flag,
            track.displayName,
          )
        }
      }
      return
    }
    val adaptiveAudioUrl = item.externalAudioUrl
    if (!adaptiveAudioUrl.isNullOrBlank()) {
      PlaybackSession.commandForGeneration(
        loadGeneration,
        "audio-add",
        adaptiveAudioUrl,
        "select",
        "YouTube Audio",
      )
    }
  }

  suspend fun prefetchUpcomingQueueItems(maxAhead: Int = 2) {
    val queueState = PlaybackSession.queue.value
    if (queueState.items.size <= 1 || maxAhead <= 0) return
    val koin = GlobalContext.get()
    val repository = runCatching { koin.get<YouTubeRepository>() }.getOrNull() ?: return
    val tabStore = runCatching { koin.get<YouTubeTabStore>() }.getOrNull()
    val jioSaavnMatcher = runCatching { koin.get<JioSaavnAudioMatcher>() }.getOrNull()
    val config = tabStore?.config?.value
    val expectedCurrentId = queueState.currentItem?.queueEntryId

    var cursor = queueState
    val candidates = mutableListOf<Pair<String, PlaybackItem>>()
    val seenIds = mutableSetOf<String>()
    repeat(maxAhead) {
      cursor = PlaybackQueueReducer.next(cursor) ?: return@repeat
      val item = cursor.currentItem ?: return@repeat
      val vid = extractVideoId(item)
      if (!vid.isNullOrBlank() && seenIds.add(vid)) {
        candidates.add(vid to item)
      }
    }

    coroutineScope {
      candidates.forEach { (videoId, item) ->
        val isAudioItem = item.isYouTubeMusic || item.preferAudioMode
        async {
          if (PlaybackSession.queue.value.currentItem?.queueEntryId != expectedCurrentId) return@async
          runCatching {
            repository.resolveStream(
              videoId = videoId,
              forceRefresh = false,
              includeMetadata = false,
              preferHighBitrateAudio = isAudioItem && config?.preferHighQualityYouTubeAudio == true,
            )
          }
        }
        if (config?.preferJioSaavn320kbps == true && isAudioItem && jioSaavnMatcher != null && !item.title.isNullOrBlank()) {
          async {
            if (PlaybackSession.queue.value.currentItem?.queueEntryId != expectedCurrentId) return@async
            runCatching {
              jioSaavnMatcher.findBestMatch(
                videoId = videoId,
                title = item.title.orEmpty(),
                artist = item.artist.orEmpty(),
                durationSeconds = item.durationSeconds ?: 0,
              )
            }
          }
        }
      }
    }
  }

  fun applyJioSaavnMatch(
    resolvedStream: YouTubeStreamResult,
    match: JioSaavnMatchedStream?,
  ): YouTubeStreamResult {
    if (match == null) return resolvedStream
    val kbps = (match.bitrateBps / 1000).coerceAtLeast(96)
    val saavnQuality =
      YouTubeQualityOption(
        label = "Audio Only ($kbps kbps JioSaavn)",
        height = 0,
        videoUrl = match.streamUrl,
        audioUrl = null,
        mimeType = "audio/mp4",
        isAudioOnly = true,
        useAuthCookies = false,
      )
    val saavnTrack =
      YouTubeAudioTrack(
        trackId = "jiosaavn_$kbps",
        languageCode = "",
        displayName = "JioSaavn ($kbps kbps AAC)",
        url = match.streamUrl,
        mimeType = "audio/mp4",
        bitrate = match.bitrateBps,
        isOriginal = true,
        isDefault = true,
        useAuthCookies = false,
      )
    val updatedQualities =
      listOf(saavnQuality) + resolvedStream.qualities.filterNot { it.isAudioOnly }
    val updatedTracks =
      listOf(saavnTrack) +
        resolvedStream.audioTracks.map {
          it.copy(isOriginal = false, isDefault = false)
        }
    return resolvedStream.copy(
      qualities = updatedQualities,
      audioTracks = updatedTracks,
    )
  }

  private fun isOpusAudioTrack(track: YouTubeAudioTrack): Boolean =
    track.mimeType?.contains("opus", ignoreCase = true) == true ||
      track.mimeType?.contains("webm", ignoreCase = true) == true

  fun applyHighQualityYouTubeAudio(resolvedStream: YouTubeStreamResult): YouTubeStreamResult {
    val candidates = resolvedStream.audioTracks.filterNot { it.trackId.startsWith("jiosaavn_") }
    if (candidates.isEmpty()) return resolvedStream
    val bestTrack =
      candidates.maxByOrNull { track ->
        track.bitrate.toLong() + if (isOpusAudioTrack(track)) 25_000L else 0L
      } ?: return resolvedStream

    val kbps = (bestTrack.bitrate / 1000).takeIf { it > 0 }
    val isOpus = isOpusAudioTrack(bestTrack)
    val labelSuffix =
      when {
        kbps != null && isOpus -> " ($kbps kbps Opus)"
        kbps != null -> " ($kbps kbps)"
        isOpus -> " (Opus)"
        else -> ""
      }
    val highQualityAudioOption =
      YouTubeQualityOption(
        label = "Audio Only$labelSuffix",
        height = 0,
        videoUrl = bestTrack.url,
        audioUrl = null,
        mimeType = bestTrack.mimeType,
        userAgent = bestTrack.userAgent,
        isAudioOnly = true,
        useAuthCookies = bestTrack.useAuthCookies,
        videoContentLength = bestTrack.contentLength,
      )
    val reorderedTracks =
      listOf(bestTrack.copy(isOriginal = true, isDefault = true)) +
        resolvedStream.audioTracks
          .filterNot { it.url == bestTrack.url && it.trackId == bestTrack.trackId }
          .map { it.copy(isOriginal = false, isDefault = false) }
    val updatedQualities =
      resolvedStream.qualities.filterNot { it.isAudioOnly } + highQualityAudioOption
    return resolvedStream.copy(
      qualities = updatedQualities,
      audioTracks = reorderedTracks,
    )
  }

  suspend fun maybeApplyJioSaavnToAudioStream(
    resolvedStream: YouTubeStreamResult,
    fallbackTitle: String = resolvedStream.video.title,
    fallbackArtist: String = resolvedStream.video.channelName,
    fallbackDurationSeconds: Int = resolvedStream.video.durationSeconds,
  ): YouTubeStreamResult {
    val koin = GlobalContext.get()
    val tabStore = koin.get<YouTubeTabStore>()
    val config = tabStore.config.value
    val baseStream =
      if (config.preferHighQualityYouTubeAudio) {
        applyHighQualityYouTubeAudio(resolvedStream)
      } else {
        resolvedStream
      }
    if (!config.preferJioSaavn320kbps) return baseStream
    val matcher = koin.get<JioSaavnAudioMatcher>()
    val match =
      matcher.findBestMatch(
        videoId = baseStream.video.videoId,
        title = fallbackTitle.ifBlank { baseStream.video.title },
        artist = fallbackArtist.ifBlank { baseStream.video.channelName },
        durationSeconds = if (fallbackDurationSeconds > 0) fallbackDurationSeconds else baseStream.video.durationSeconds,
      )
    return applyJioSaavnMatch(baseStream, match)
  }

  private suspend fun enrichMetadataIfMissing(item: PlaybackItem): PlaybackItem {
    if (!HttpUtils.isYouTubeUrl(item.originalUri)) return item
    val needsMetadata =
      HttpUtils.isLikelyJunkTitle(item.title) ||
        item.artist.isNullOrBlank() ||
        item.artworkUri.isNullOrBlank()
    if (!needsMetadata) return item
    val metadata = HttpUtils.fetchYouTubeMetadata(item.originalUri) ?: return item
    return item.copy(
      title = if (HttpUtils.isLikelyJunkTitle(item.title)) metadata.title else item.title,
      artist = item.artist?.takeIf { it.isNotBlank() } ?: metadata.author,
      artworkUri = item.artworkUri?.takeIf { it.isNotBlank() } ?: metadata.thumbnailUrl,
    )
  }
}
