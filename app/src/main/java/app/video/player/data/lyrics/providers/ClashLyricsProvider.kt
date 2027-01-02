/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.data.lyrics.providers

import app.video.player.domain.lyrics.Lyrics
import app.video.player.domain.lyrics.LyricsProvider
import app.video.player.domain.lyrics.SyncedLine
import app.video.player.domain.lyrics.SyncedWord
import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs

/**
 * Keyless Clashgram time-synced lyrics API (`https://clashgram.org/v1/lyrics`).
 *
 * Looks up recordings by ISRC, YouTube video ID, or title/artist/duration and parses
 * word-level timings (including syllable splits, backing vocals, and duet vocalists)
 * without requiring any API key.
 */
internal object ClashLyricsProvider : LyricsProviderClient {
  override val id: LyricsProvider = LyricsProvider.CLASH_LYRICS

  private const val BASE = "https://clashgram.org/v1/lyrics"
  private const val MAX_DURATION_DRIFT_MS = 10_000
  private val ISRC_SHAPE = Regex("""[A-Z]{2}[A-Z0-9]{3}\d{7}""")

  override suspend fun fetch(query: LyricsFetchQuery): Lyrics? {
    val cleanIsrc =
      query.isrc
        ?.trim()
        ?.uppercase(Locale.ROOT)
        ?.takeIf { ISRC_SHAPE.matches(it) }
    if (cleanIsrc != null) {
      buildUrl(BASE, "isrc" to cleanIsrc)?.let { url ->
        fetchAndParse(url, query.durationMs, strictDuration = false)?.let { return it }
      }
    }

    val cleanVideoId = query.videoId?.trim()?.takeIf { it.isNotEmpty() }
    if (cleanVideoId != null) {
      buildUrl(BASE, "yt_id" to cleanVideoId)?.let { url ->
        fetchAndParse(url, query.durationMs, strictDuration = false)?.let { return it }
      }
    }

    val durationSec = (query.durationMs / 1000).takeIf { it > 0 }?.toString()
    for (ref in query.candidates()) {
      val url =
        buildUrl(
          BASE,
          "title" to ref.title,
          "artist" to ref.artist.takeIf { it.isNotBlank() },
          "album" to query.album?.takeIf { it.isNotBlank() },
          "duration" to durationSec,
        ) ?: continue
      fetchAndParse(url, query.durationMs, strictDuration = query.durationMs > 0)?.let { return it }
    }
    return null
  }

  private suspend fun fetchAndParse(
    url: String,
    expectedDurationMs: Int,
    strictDuration: Boolean,
  ): Lyrics? {
    val body = lyricsGet(url) ?: return null
    val doc = runCatching { lyricsJson.decodeFromString<Response>(body) }.getOrNull() ?: return null
    if (strictDuration && expectedDurationMs > 0 && doc.durationMs != null && doc.durationMs > 0) {
      if (abs(doc.durationMs - expectedDurationMs) > MAX_DURATION_DRIFT_MS) return null
    }
    return parseDocument(doc)
  }

  private fun parseDocument(doc: Response): Lyrics? {
    val rawLines = doc.lines.orEmpty()
    if (rawLines.isNotEmpty()) {
      val leadVocalists =
        rawLines
          .asSequence()
          .filter { it.isBg != true }
          .mapNotNull { it.vocalist?.trim()?.takeIf(String::isNotEmpty) }
          .distinct()
          .toList()
      val hasDuet = leadVocalists.size > 1
      val firstLead = leadVocalists.firstOrNull()

      val synced = ArrayList<SyncedLine>(rawLines.size)
      for (raw in rawLines) {
        val text = raw.text?.trim().orEmpty()
        val startMs = raw.start ?: continue
        if (text.isEmpty() && raw.words.isNullOrEmpty()) continue

        val words = buildWords(text, raw.words.orEmpty())
        val lineText =
          text.ifEmpty {
            words
              .orEmpty()
              .joinToString("") { if (it.startsNewWord) " ${it.word}" else it.word }
              .trim()
          }
        if (lineText.isEmpty()) continue

        val line =
          SyncedLine(
            time = startMs.coerceAtLeast(0),
            line = lineText,
            words = words,
            endTime = raw.end?.takeIf { it > startMs },
            alignEnd = hasDuet && raw.isBg != true && raw.vocalist?.trim()?.let { it != firstLead } == true,
          )
        if (raw.isBg == true && synced.isNotEmpty() && synced.last().background == null) {
          synced[synced.lastIndex] = synced.last().copy(background = line)
        } else {
          synced.add(line)
        }
      }
      lyricsFromSynced(synced)?.let { return it }
    }

    doc.syncedLyrics?.takeIf { it.isNotBlank() }?.let { rawLrc ->
      parseLrcText(rawLrc)?.let { return it }
    }
    doc.plainLyrics?.takeIf { it.isNotBlank() }?.let { plain ->
      lyricsFromPlain(plain)?.let { return it }
    }
    return null
  }

  private fun buildWords(
    lineText: String,
    rawWords: List<WordDto>,
  ): List<SyncedWord>? {
    if (rawWords.isEmpty()) return null
    val result = ArrayList<SyncedWord>(rawWords.size)
    var cursor = 0
    var prevEndedWithSpace = false
    for (item in rawWords) {
      val startMs = item.start ?: continue
      val rawText = item.text ?: continue
      val trimmed = rawText.trim()
      if (trimmed.isEmpty()) {
        prevEndedWithSpace = prevEndedWithSpace || rawText.isNotEmpty()
        continue
      }
      val matchIdx = if (lineText.isNotEmpty()) lineText.indexOf(trimmed, startIndex = cursor) else -1
      val startsNew =
        when {
          result.isEmpty() -> true
          rawText.first().isWhitespace() -> true
          prevEndedWithSpace -> true
          matchIdx > cursor -> true
          matchIdx == cursor -> false
          else -> true
        }
      if (matchIdx >= 0) cursor = matchIdx + trimmed.length
      prevEndedWithSpace = rawText.last().isWhitespace()
      result.add(
        SyncedWord(
          time = startMs.coerceAtLeast(0),
          word = trimmed,
          startsNewWord = startsNew,
          estimated = false,
        ),
      )
    }
    return result.takeIf { it.isNotEmpty() }
  }

  @Serializable
  private data class Response(
    val id: Long? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Int? = null,
    val syncType: String? = null,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val lines: List<LineDto>? = null,
  )

  @Serializable
  private data class LineDto(
    val start: Int? = null,
    val end: Int? = null,
    val text: String? = null,
    val isBg: Boolean? = null,
    val vocalist: String? = null,
    val words: List<WordDto>? = null,
  )

  @Serializable
  private data class WordDto(
    val text: String? = null,
    val start: Int? = null,
    val end: Int? = null,
  )
}
