/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.repository.wyzie

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Picks the TMDb/Cinemeta result that most likely matches a file on disk.
 *
 * Search APIs rank by relevance, but the first entry is not always the right
 * edition: remakes, sequels, spin-offs and same-name movies/series all compete
 * for the top spots. Candidates are scored on normalized title similarity,
 * expected media type ("tv" vs "movie"), and release year.
 */
object WyzieMediaMatcher {

  private val LEADING_ARTICLES = setOf("the", "a", "an")
  private val COMBINING_MARKS = Regex("""\p{M}+""")
  private val NON_WORD = Regex("""[^\p{L}\p{N}]+""")
  private val APOSTROPHES = Regex("""['’`]""")
  private val YEAR = Regex("""(?:19|20)\d{2}""")

  private val LANGUAGE_HINT_PATTERNS: List<Pair<String, Regex>> = listOf(
    "hi" to Regex("""(?i)(?<![\p{L}\p{N}])(hindi|hin|bollywood)(?![\p{L}\p{N}])"""),
    "te" to Regex("""(?i)(?<![\p{L}\p{N}])(telugu|tel|tollywood)(?![\p{L}\p{N}])"""),
    "ta" to Regex("""(?i)(?<![\p{L}\p{N}])(tamil|tam|kollywood)(?![\p{L}\p{N}])"""),
    "ml" to Regex("""(?i)(?<![\p{L}\p{N}])(malayalam|mal|mollywood)(?![\p{L}\p{N}])"""),
    "kn" to Regex("""(?i)(?<![\p{L}\p{N}])(kannada|kan|sandalwood)(?![\p{L}\p{N}])"""),
    "bn" to Regex("""(?i)(?<![\p{L}\p{N}])(bengali|bangla)(?![\p{L}\p{N}])"""),
    "pa" to Regex("""(?i)(?<![\p{L}\p{N}])punjabi(?![\p{L}\p{N}])"""),
    "mr" to Regex("""(?i)(?<![\p{L}\p{N}])marathi(?![\p{L}\p{N}])"""),
    "gu" to Regex("""(?i)(?<![\p{L}\p{N}])gujarati(?![\p{L}\p{N}])"""),
    "en" to Regex("""(?i)(?<![\p{L}\p{N}])(english|eng|hollywood)(?![\p{L}\p{N}])"""),
    "ja" to Regex("""(?i)(?<![\p{L}\p{N}])(japanese|jpn|anime)(?![\p{L}\p{N}])"""),
    "ko" to Regex("""(?i)(?<![\p{L}\p{N}])(korean|kor|kdrama)(?![\p{L}\p{N}])"""),
  )
  private val INDIAN_REGION_REGEX = Regex(
    """(?i)(?<![\p{L}\p{N}])(south[\s._-]*indian?|indian?|desi|bollywood|tollywood|kollywood|mollywood|sandalwood|hindi|telugu|tamil|malayalam|kannada|bengali|bangla|punjabi|marathi|gujarati|bhojpuri)(?![\p{L}\p{N}])""",
  )
  private val DUAL_MULTI_AUDIO_REGEX = Regex(
    """(?i)(?<![\p{L}\p{N}])(dual[\s._-]*audio|multi[\s._-]*audio)(?![\p{L}\p{N}])""",
  )
  private val INDIAN_LANG_CODES = setOf("hi", "te", "ta", "ml", "kn", "bn", "pa", "mr", "gu", "bho")
  private const val HINT_COUNTRY_IN = "country:IN"
  private const val HINT_DUAL_AUDIO = "flag:dual_audio"

  /**
   * Detects language / industry hints (ISO-639-1 codes + India region marker)
   * from filenames, titles, and folder paths to break ties between same-name movies.
   */
  fun detectLanguageHints(vararg texts: String?): Set<String> {
    val combined = texts.filterNotNull().filter { it.isNotBlank() }.joinToString(" ")
    if (combined.isBlank()) return emptySet()
    val hints = mutableSetOf<String>()
    for ((code, regex) in LANGUAGE_HINT_PATTERNS) {
      if (regex.containsMatchIn(combined)) hints.add(code)
    }
    if (INDIAN_REGION_REGEX.containsMatchIn(combined)) {
      hints.add(HINT_COUNTRY_IN)
    }
    if (DUAL_MULTI_AUDIO_REGEX.containsMatchIn(combined)) {
      hints.add(HINT_DUAL_AUDIO)
    }
    return hints
  }

  fun pickBest(
    results: List<WyzieTmdbResult>,
    expectedMediaType: String,
    title: String,
    year: String?,
    languageHints: Set<String> = emptySet(),
    durationMinutes: Int? = null,
    strictTitleMatch: Boolean = false,
  ): WyzieTmdbResult? {
    if (results.isEmpty() || title.isBlank()) return null

    val isSeries = expectedMediaType.equals("tv", ignoreCase = true)
    val typedResults = results.filter { it.mediaType.equals(expectedMediaType, ignoreCase = true) }
    if (typedResults.isEmpty()) return null

    val query = normalizeTitle(title)
    if (query.isEmpty()) return null
    val queryYear = parseYear(year)

    var best: ScoredCandidate? = null
    typedResults.forEachIndexed { index, result ->
      val candidateTitle = normalizeTitle(result.title)
      val similarity = max(
        titleSimilarity(query, candidateTitle),
        result.originalTitle?.let { titleSimilarity(query, normalizeTitle(it)) } ?: 0.0,
      )
      val resultYear = parseYear(result.releaseYear)
      val yearDelta = if (queryYear != null && resultYear != null) {
        abs(queryYear - resultYear)
      } else {
        null
      }

      // Titles like "Wonder Woman 1984" or "Blade Runner 2049" carry the year
      // in the title, while TMDb reports a different release year.
      val titleWithYear = if (queryYear != null) "$query $queryYear" else null
      val matchesTitleWithYear = titleWithYear != null &&
        (candidateTitle == titleWithYear ||
          result.originalTitle?.let { normalizeTitle(it) == titleWithYear } == true)

      val yearScore = when {
        yearDelta == null -> 0.0
        yearDelta == 0 -> 35.0
        isSeries && queryYear != null && resultYear != null && queryYear >= resultYear -> 4.0
        yearDelta == 1 -> 8.0
        else -> -30.0
      }
      val titleYearScore = if (matchesTitleWithYear) 50.0 else 0.0

      val candLang = result.originalLanguage?.lowercase(Locale.ROOT)?.trim()
      val candIsIndian = candLang in INDIAN_LANG_CODES ||
        result.originCountry.any {
          it.equals("IN", ignoreCase = true) || it.contains("india", ignoreCase = true)
        } ||
        result.country?.contains("india", ignoreCase = true) == true
      val hasEnglishHint = "en" in languageHints
      val isDualAudio = HINT_DUAL_AUDIO in languageHints
      val hasIndianHint = HINT_COUNTRY_IN in languageHints || languageHints.any { it in INDIAN_LANG_CODES }
      val languageScore = when {
        candLang != null && candLang in languageHints && !(isDualAudio && hasEnglishHint && candLang == "hi") -> 20.0
        hasIndianHint && candIsIndian && !(isDualAudio && hasEnglishHint) -> 12.0
        hasIndianHint && !hasEnglishHint && !isDualAudio && candLang == "en" -> -8.0
        else -> 0.0
      }

      val candRuntimeMin = parseRuntimeMinutes(result.runtime)
      val runtimeScore =
        if (durationMinutes != null && durationMinutes > 0) {
          when {
            isSeries && durationMinutes >= 150 && candRuntimeMin != null && candRuntimeMin in 20..75 -> 6.0
            !isSeries && candRuntimeMin != null && abs(durationMinutes - candRuntimeMin) <= 15 -> 15.0
            !isSeries && candRuntimeMin != null && abs(durationMinutes - candRuntimeMin) > 60 -> -15.0
            else -> 0.0
          }
        } else {
          0.0
        }

      val orderScore = (typedResults.size - index).toDouble() / typedResults.size
      val candidate = ScoredCandidate(
        result = result,
        similarity = similarity,
        yearDelta = yearDelta,
        matchesTitleWithYear = matchesTitleWithYear,
        score = similarity * 100.0 + yearScore + titleYearScore + languageScore + runtimeScore + orderScore,
      )
      val current = best
      if (current == null || candidate.score > current.score) {
        best = candidate
      }
    }

    val winner = best ?: return null
    val yearConflict = winner.yearDelta != null &&
      winner.yearDelta > 1 &&
      !winner.matchesTitleWithYear &&
      (!isSeries || !hasRunningShowYear(queryYear, winner.result.releaseYear))

    return when {
      winner.matchesTitleWithYear -> winner.result
      yearConflict -> null
      strictTitleMatch && winner.similarity < 0.88 -> null
      winner.similarity >= 0.95 -> winner.result
      winner.similarity >= 0.50 -> winner.result
      typedResults.size == 1 && (winner.yearDelta == null || winner.yearDelta <= 1) ->
        winner.result
      else -> null
    }
  }

  /** Lowercase, de-accent and remove punctuation so titles compare cleanly. */
  fun normalizeTitle(raw: String): String {
    if (raw.isBlank()) return ""
    val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFKD)
    val stripped = COMBINING_MARKS.replace(decomposed, "")
      .lowercase(Locale.ROOT)
      .replace("&", " and ")
    val withoutApostrophes = APOSTROPHES.replace(stripped, "")
    val words = NON_WORD.replace(withoutApostrophes, " ")
      .trim()
      .split(' ')
      .filter { it.isNotEmpty() }
    val meaningful = if (words.size > 1 && words.first() in LEADING_ARTICLES) {
      words.drop(1)
    } else {
      words
    }
    return meaningful.joinToString(" ")
  }

  internal fun titleSimilarity(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0

    val compactA = a.replace(" ", "")
    val compactB = b.replace(" ", "")
    if (compactA == compactB) return 1.0

    val shorter: String
    val longer: String
    if (compactA.length <= compactB.length) {
      shorter = compactA
      longer = compactB
    } else {
      shorter = compactB
      longer = compactA
    }
    val containsScore = if (longer.contains(shorter)) {
      shorter.length.toDouble() / longer.length * 0.85
    } else {
      0.0
    }

    val tokensA = a.split(' ').toSet()
    val tokensB = b.split(' ').toSet()
    val union = tokensA.union(tokensB).size
    val jaccard = if (union > 0) tokensA.intersect(tokensB).size.toDouble() / union else 0.0

    val editSimilarity = 1.0 - levenshtein(compactA, compactB).toDouble() /
      max(compactA.length, compactB.length)

    return maxOf(editSimilarity, containsScore, jaccard * 0.9)
  }

  private fun parseYear(raw: String?): Int? =
    raw?.let { YEAR.find(it)?.value?.toIntOrNull() }

  internal fun parseRuntimeMinutes(raw: String?): Int? {
    if (raw.isNullOrBlank()) return null
    val hours = Regex("""(\d+)\s*h""", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
    val mins = Regex("""(\d+)\s*m""", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
    if (hours != null || mins != null) return (hours ?: 0) * 60 + (mins ?: 0)
    return Regex("""\d+""").find(raw)?.value?.toIntOrNull()?.takeIf { it in 1..1000 }
  }

  private fun hasRunningShowYear(queryYear: Int?, resultYearRaw: String?): Boolean {
    val resultYear = parseYear(resultYearRaw) ?: return false
    return queryYear != null && queryYear >= resultYear
  }

  private fun levenshtein(a: String, b: String): Int {
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    var previous = IntArray(b.length + 1) { it }
    var current = IntArray(b.length + 1)
    for (i in 1..a.length) {
      current[0] = i
      for (j in 1..b.length) {
        val substitutionCost = if (a[i - 1] == b[j - 1]) 0 else 1
        current[j] = minOf(
          current[j - 1] + 1,
          previous[j] + 1,
          previous[j - 1] + substitutionCost,
        )
      }
      val swap = previous
      previous = current
      current = swap
    }
    return previous[b.length]
  }

  private data class ScoredCandidate(
    val result: WyzieTmdbResult,
    val similarity: Double,
    val yearDelta: Int?,
    val matchesTitleWithYear: Boolean,
    val score: Double,
  )
}
