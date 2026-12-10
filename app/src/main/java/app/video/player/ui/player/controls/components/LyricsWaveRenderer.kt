/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player.controls.components

import android.graphics.Paint
import android.graphics.Path
import android.graphics.Region
import android.icu.text.BreakIterator
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.video.player.domain.lyrics.SyncedWord
import app.video.player.ui.theme.fontFamilyForText
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

private val WAVE_LYRIC_LIFT = 2.5.dp

/**
 * Word-synced line renderer inspired by LastWave-Native's Letter Wave:
 * shapes the full line once, then smoothly lifts, scales, and fills each glyph
 * in time with playback (without blur).
 */
@Composable
internal fun WaveKaraokeLineText(
  words: List<SyncedWord>,
  lineStartMs: Long,
  lineEndMs: Long,
  positionMs: State<Long>,
  activeColor: Color,
  inactiveColor: Color,
  textAlign: TextAlign,
  fontSize: TextUnit = 26.sp,
  isRtl: Boolean = false,
  maxLines: Int = Int.MAX_VALUE,
  softWrap: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val (joinedText, charRanges) = remember(words) {
    val sb = StringBuilder()
    val ranges = ArrayList<Pair<Int, Int>>(words.size)
    words.forEachIndexed { index, word ->
      if (index > 0 && word.startsNewWord) sb.append(' ')
      val start = sb.length
      sb.append(word.word)
      ranges += start to sb.length
    }
    sb.toString() to ranges
  }

  val textStyle = MaterialTheme.typography.headlineSmall.copy(
    fontSize = fontSize,
    fontWeight = FontWeight.Black,
    fontFamily = fontFamilyForText(joinedText),
  )

  if (joinedText.isBlank()) {
    Text(
      text = joinedText,
      style = textStyle,
      color = inactiveColor,
      textAlign = textAlign,
      modifier = modifier.fillMaxWidth(),
    )
    return
  }

  var layout by remember(joinedText, textStyle) { mutableStateOf<TextLayoutResult?>(null) }
  val wave = remember(words, charRanges, layout, lineStartMs, lineEndMs) {
    layout?.let {
      LyricsLetterWave(
        text = joinedText,
        words = words,
        charRanges = charRanges,
        lineStartMs = lineStartMs,
        lineEndMs = lineEndMs,
        layout = it,
      )
    }
  }
  val liftPx = with(LocalDensity.current) { WAVE_LYRIC_LIFT.toPx() }
  val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

  CompositionLocalProvider(LocalLayoutDirection provides direction) {
    Box(modifier = modifier.fillMaxWidth()) {
      Text(
        text = joinedText,
        style = textStyle,
        color = inactiveColor,
        textAlign = textAlign,
        maxLines = maxLines,
        softWrap = softWrap,
        onTextLayout = { if (layout != it) layout = it },
        modifier = Modifier
          .fillMaxWidth()
          .drawWithContent {
            wave?.draw(this, positionMs.value, liftPx) ?: drawContent()
          },
      )
      Text(
        text = joinedText,
        style = textStyle,
        color = activeColor,
        textAlign = textAlign,
        maxLines = maxLines,
        softWrap = softWrap,
        modifier = Modifier
          .fillMaxWidth()
          .clearAndSetSemantics { }
          .drawWithContent {
            wave?.draw(this, positionMs.value, liftPx, highlightOnly = true)
          },
      )
    }
  }
}

/**
 * Line-synced renderer for standard LRC lines without word-level timings:
 * paints a smooth top-to-bottom gradient wipe across the shaped text layout.
 */
@Composable
internal fun WipeSyncedLineText(
  text: String,
  lineStartMs: Long,
  lineEndMs: Long,
  positionMs: State<Long>,
  activeColor: Color,
  inactiveColor: Color,
  textAlign: TextAlign,
  fontSize: TextUnit = 26.sp,
  fontWeight: FontWeight = FontWeight.Black,
  maxLines: Int = Int.MAX_VALUE,
  softWrap: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val textStyle = TextStyle(
    fontSize = fontSize,
    fontWeight = fontWeight,
    fontFamily = fontFamilyForText(text),
  )
  var lineLayout by remember(text, textStyle) { mutableStateOf<TextLayoutResult?>(null) }

  Text(
    text = text,
    style = textStyle,
    color = inactiveColor,
    textAlign = textAlign,
    maxLines = maxLines,
    softWrap = softWrap,
    onTextLayout = { if (lineLayout != it) lineLayout = it },
    modifier = modifier
      .fillMaxWidth()
      .drawWithContent {
        val measured = lineLayout
        val pos = positionMs.value
        if (measured == null || pos < lineStartMs) {
          drawContent()
        } else {
          val duration = (lineEndMs - lineStartMs).coerceAtLeast(1L)
          val progress = ((pos - lineStartMs).toDouble() / duration).toFloat().coerceIn(0f, 1f)
          val height = measured.size.height.toFloat()
          val edge = (progress * 1.2f - 0.2f) * height
          drawText(
            textLayoutResult = measured,
            alpha = 1f,
            brush = Brush.verticalGradient(
              colors = listOf(activeColor, inactiveColor),
              startY = edge,
              endY = edge + (height * 0.22f).coerceAtLeast(1f),
            ),
            shadow = Shadow.None,
          )
        }
      },
  )
}

/** Shaped clusters and clips are cached once; frames change only canvas transforms. */
private class LyricsLetterWave(
  text: String,
  words: List<SyncedWord>,
  charRanges: List<Pair<Int, Int>>,
  lineStartMs: Long,
  lineEndMs: Long,
  layout: TextLayoutResult,
) {
  private val glyphs = cacheGlyphs(text, charRanges, layout, words.size)
  private val waveTiming = WaveLyricsTiming(
    words = words,
    lineStartMs = lineStartMs,
    lineEndMs = lineEndMs,
    glyphUnits = IntArray(glyphs.size) { glyphs[it].unit },
    progressStarts = FloatArray(glyphs.size) { glyphs[it].progressStart },
    progressEnds = FloatArray(glyphs.size) { glyphs[it].progressEnd },
  )
  private val active = IntArray(3)
  private val paint = Paint()
  private val highlightPath = Path()
  private var lastPosition = Long.MIN_VALUE
  private var activeCount = 0

  fun draw(
    scope: ContentDrawScope,
    positionMs: Long,
    liftPx: Float,
    highlightOnly: Boolean = false,
  ) {
    update(positionMs)
    val canvas = scope.drawContext.canvas.nativeCanvas
    if (highlightOnly) {
      highlightPath.rewind()
      for (glyph in glyphs) {
        if (glyph.fill >= 1f && glyph.envelope == 0f) {
          highlightPath.addRect(
            glyph.clipLeft,
            glyph.clipTop,
            glyph.clipRight,
            glyph.clipBottom,
            Path.Direction.CW,
          )
        }
      }
      val saved = canvas.save()
      canvas.clipPath(highlightPath)
      scope.drawContent()
      canvas.restoreToCount(saved)
    } else {
      val saved = canvas.save()
      for (i in 0 until activeCount) {
        val glyph = glyphs[active[i]]
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          canvas.clipOutRect(glyph.clipLeft, glyph.clipTop, glyph.clipRight, glyph.clipBottom)
        } else {
          @Suppress("DEPRECATION")
          canvas.clipRect(
            glyph.clipLeft,
            glyph.clipTop,
            glyph.clipRight,
            glyph.clipBottom,
            Region.Op.DIFFERENCE,
          )
        }
      }
      scope.drawContent()
      canvas.restoreToCount(saved)
    }

    for (glyph in glyphs) {
      val opacity = when {
        highlightOnly -> if (glyph.envelope > 0f || glyph.fill < 1f) glyph.fill else 0f
        glyph.envelope > 0f -> 1f
        else -> 0f
      }
      if (opacity <= 0f) continue
      val saved = canvas.save()
      val envelope = if (glyph.canMove) glyph.envelope else 0f
      val scale = 1f + 0.035f * envelope
      canvas.translate(0f, -liftPx * envelope)
      canvas.scale(scale, scale, glyph.pivotX, glyph.baseline)
      canvas.clipRect(glyph.clipLeft, glyph.clipTop, glyph.clipRight, glyph.clipBottom)
      if (opacity < 1f) {
        paint.alpha = (255f * opacity).roundToInt().coerceIn(0, 255)
        canvas.saveLayer(glyph.clipLeft, glyph.clipTop, glyph.clipRight, glyph.clipBottom, paint)
      }
      scope.drawContent()
      canvas.restoreToCount(saved)
    }
  }

  private fun update(positionMs: Long) {
    if (positionMs == lastPosition) return
    lastPosition = positionMs
    activeCount = 0
    val center = waveTiming.center(positionMs)
    val amplitude = waveTiming.amplitude(positionMs)
    for (i in glyphs.indices) {
      val glyph = glyphs[i]
      glyph.fill = waveTiming.fill(glyph.unit, glyph.progressStart, glyph.progressEnd, positionMs)
      glyph.envelope = waveLetterEnvelope(i - center, amplitude)
      if (glyph.envelope > 0f && activeCount < active.size) active[activeCount++] = i
    }
  }

  private class Glyph(
    var end: Int,
    val unit: Int,
    val line: Int,
    var left: Float,
    var right: Float,
    var top: Float,
    var bottom: Float,
    val baseline: Float,
    val canMove: Boolean,
  ) {
    val pivotX get() = (left + right) * 0.5f
    var clipLeft = left
    var clipRight = right
    var clipTop = top
    var clipBottom = bottom
    var progressStart = 0f
    var progressEnd = 1f
    var envelope = 0f
    var fill = 0f
  }

  private fun cacheGlyphs(
    text: String,
    charRanges: List<Pair<Int, Int>>,
    layout: TextLayoutResult,
    unitCount: Int,
  ): Array<Glyph> {
    if (text.isEmpty() || unitCount == 0) return emptyArray()
    val boundaries = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(text) }
    val glyphs = ArrayList<Glyph>()
    var start = boundaries.first()
    var end = boundaries.next()
    var unit = 0
    while (end != BreakIterator.DONE) {
      while (unit < charRanges.size && start >= charRanges[unit].second) unit++
      if (unit >= charRanges.size) break
      var visible = false
      for (offset in start until end) {
        val character = text[offset]
        if (!character.isWhitespace() && !Character.isISOControl(character) &&
          Character.getType(character) != Character.FORMAT.toInt()
        ) {
          visible = true
        }
      }
      if (visible) {
        val line = layout.getLineForOffset(start)
        var left = Float.POSITIVE_INFINITY
        var right = Float.NEGATIVE_INFINITY
        var top = Float.POSITIVE_INFINITY
        var bottom = Float.NEGATIVE_INFINITY
        for (offset in start until end) {
          val box = layout.getBoundingBox(offset)
          left = minOf(left, box.left)
          right = maxOf(right, box.right)
          top = minOf(top, box.top)
          bottom = maxOf(bottom, box.bottom)
        }
        val previous = glyphs.lastOrNull()
        if (previous != null && previous.end == start && previous.line == line &&
          ((right - left <= 0.01f && left >= previous.left - 0.01f && left <= previous.right + 0.01f) ||
            (previous.right - previous.left <= 0.01f && previous.left >= left - 0.01f && previous.left <= right + 0.01f) ||
            (abs(previous.left - left) <= 0.01f && abs(previous.right - right) <= 0.01f))
        ) {
          previous.end = end
          previous.left = minOf(previous.left, left)
          previous.right = maxOf(previous.right, right)
          previous.top = minOf(previous.top, top)
          previous.bottom = maxOf(previous.bottom, bottom)
        } else {
          glyphs += Glyph(
            end = end,
            unit = unit,
            line = line,
            left = left,
            right = right,
            top = top,
            bottom = bottom,
            baseline = layout.getLineBaseline(line),
            canMove = lyricClusterMovesIndependently(text, start, end),
          )
        }
      }
      start = end
      end = boundaries.next()
    }
    glyphs.removeAll { it.right <= it.left }
    val widths = FloatArray(unitCount)
    for (glyph in glyphs) widths[glyph.unit] += glyph.right - glyph.left
    val advances = FloatArray(widths.size)
    for (glyph in glyphs) {
      val width = widths[glyph.unit].coerceAtLeast(0.01f)
      glyph.progressStart = advances[glyph.unit] / width
      advances[glyph.unit] += glyph.right - glyph.left
      glyph.progressEnd = advances[glyph.unit] / width
    }
    val visual = glyphs.sortedWith(compareBy<Glyph> { it.line }.thenBy { it.left })
    for (index in visual.indices) {
      val glyph = visual[index]
      val previous = visual.getOrNull(index - 1)?.takeIf { it.line == glyph.line }
      val next = visual.getOrNull(index + 1)?.takeIf { it.line == glyph.line }
      val padding = (glyph.bottom - glyph.top) * 0.25f
      glyph.clipLeft = previous?.let { (it.right + glyph.left) * 0.5f } ?: (glyph.left - padding)
      glyph.clipRight = next?.let { (glyph.right + it.left) * 0.5f } ?: (glyph.right + padding)
      glyph.clipTop = if (glyph.line > 0) {
        (layout.getLineBottom(glyph.line - 1) + layout.getLineTop(glyph.line)) * 0.5f
      } else minOf(0f, glyph.top - padding)
      glyph.clipBottom = if (glyph.line + 1 < layout.lineCount) {
        (layout.getLineBottom(glyph.line) + layout.getLineTop(glyph.line + 1)) * 0.5f
      } else maxOf(layout.size.height.toFloat(), glyph.bottom + padding)
    }
    return glyphs.toTypedArray()
  }
}

/** Timestamp-derived motion stays identical after seeks and skipped frames. */
private class WaveLyricsTiming(
  words: List<SyncedWord>,
  lineStartMs: Long,
  lineEndMs: Long,
  glyphUnits: IntArray,
  progressStarts: FloatArray,
  progressEnds: FloatArray,
) {
  private val starts = LongArray(words.size) { words[it].time.toLong() }
  private val ends = LongArray(words.size) { index ->
    val start = starts[index]
    val next = starts.getOrNull(index + 1)?.takeIf { it >= start }
    val proposed = when {
      next != null -> next
      lineEndMs > start -> lineEndMs
      else -> start + 500L
    }
    minOf(proposed, next ?: proposed, if (lineEndMs > start) lineEndMs else proposed)
  }

  val completionMs: Long = (ends.maxOrNull() ?: lineEndMs).coerceAtLeast(lineStartMs)

  private val knotTimes: DoubleArray
  private val knotPositions: DoubleArray
  private val knotVelocities: DoubleArray
  private val eventTimes: DoubleArray
  private val eventTargets: DoubleArray
  private val eventValues: DoubleArray
  private val eventVelocities: DoubleArray

  init {
    val glyphCount = minOf(glyphUnits.size, progressStarts.size, progressEnds.size)
    val validGlyphs = (0 until glyphCount).filter { glyphUnits[it] in words.indices }
    val counts = IntArray(words.size)
    validGlyphs.forEach { counts[glyphUnits[it]]++ }
    val knots = ArrayList<Knot>(validGlyphs.size + 2)
    fun addKnot(time: Double, position: Double) {
      val previous = knots.lastOrNull()
      if (previous != null && time <= previous.time) {
        previous.position = maxOf(previous.position, position)
      } else {
        knots += Knot(time, position)
      }
    }
    validGlyphs.firstOrNull()?.let { first ->
      addKnot(minOf(starts[glyphUnits[first]], completionMs).toDouble(), first - 0.5)
    }
    for (glyph in validGlyphs) {
      val unit = glyphUnits[glyph]
      val duration = (ends[unit] - starts[unit]).coerceAtLeast(0L).toDouble()
      val middle = ((progressStarts[glyph] + progressEnds[glyph]) * 0.5f).coerceIn(0f, 1f)
      val time = starts[unit] + duration * middle
      if (time <= completionMs) addKnot(time, glyph.toDouble())
    }
    validGlyphs.lastOrNull()?.let { addKnot(completionMs.toDouble(), it + 0.5) }
    knotTimes = DoubleArray(knots.size) { knots[it].time }
    knotPositions = DoubleArray(knots.size) { knots[it].position }
    knotVelocities = DoubleArray(knots.size)
    for (index in 1 until knots.lastIndex) {
      val before = (knotPositions[index] - knotPositions[index - 1]) /
        (knotTimes[index] - knotTimes[index - 1])
      val after = (knotPositions[index + 1] - knotPositions[index]) /
        (knotTimes[index + 1] - knotTimes[index])
      knotVelocities[index] = minOf(before, after).coerceAtLeast(0.0)
    }

    val targets = sortedMapOf<Long, Double>()
    val sungUnits = words.indices.filter { starts[it] < completionMs && ends[it] > starts[it] }
    for (index in sungUnits.indices) {
      val unit = sungUnits[index]
      val dwell = (ends[unit] - starts[unit]).toDouble() / counts[unit].coerceAtLeast(1)
      val slow = ((dwell - 40.0) / 180.0).coerceIn(0.0, 1.0)
      targets[starts[unit]] = 0.5 + 0.5 * slow * slow * (3.0 - 2.0 * slow)
      val next = sungUnits.getOrNull(index + 1)
      if (next == null || starts[next] - ends[unit] > 140L) targets[ends[unit]] = 0.0
    }
    targets[completionMs] = 0.0
    eventTimes = targets.keys.map { it.toDouble() }.toDoubleArray()
    eventTargets = targets.values.toDoubleArray()
    eventValues = DoubleArray(targets.size)
    eventVelocities = DoubleArray(targets.size)
    for (index in 1 until eventTimes.size) {
      val elapsed = eventTimes[index] - eventTimes[index - 1]
      val offset = eventValues[index - 1] - eventTargets[index - 1]
      val coefficient = eventVelocities[index - 1] + DAMPING_RATE * offset
      val decay = exp(-DAMPING_RATE * elapsed)
      eventValues[index] = eventTargets[index - 1] + (offset + coefficient * elapsed) * decay
      eventVelocities[index] = (eventVelocities[index - 1] - DAMPING_RATE * coefficient * elapsed) * decay
    }
  }

  fun fill(unit: Int, progressStart: Float, progressEnd: Float, positionMs: Long): Float {
    if (unit !in starts.indices) return 0f
    if (positionMs >= completionMs) return 1f
    if (positionMs < starts[unit]) return 0f
    if (positionMs >= ends[unit]) return 1f
    val duration = (ends[unit] - starts[unit]).coerceAtLeast(1L)
    val progress = ((positionMs - starts[unit]).toDouble() / duration).toFloat().coerceIn(0f, 1f)
    return lyricSmoothStep((progress - progressStart) / (progressEnd - progressStart).coerceAtLeast(0.0001f))
  }

  fun center(positionMs: Long): Float {
    if (knotTimes.isEmpty()) return -0.5f
    val position = positionMs.toDouble()
    val index = upperBound(knotTimes, position) - 1
    if (index < 0) return knotPositions.first().toFloat()
    if (index >= knotTimes.lastIndex) return knotPositions.last().toFloat()
    val span = knotTimes[index + 1] - knotTimes[index]
    val t = ((position - knotTimes[index]) / span).coerceIn(0.0, 1.0)
    val distance = knotPositions[index + 1] - knotPositions[index]
    val startVelocity = knotVelocities[index] * span
    val endVelocity = knotVelocities[index + 1] * span
    val cubic = 10.0 * distance - 6.0 * startVelocity - 4.0 * endVelocity
    val quartic = -15.0 * distance + 8.0 * startVelocity + 7.0 * endVelocity
    val quintic = 6.0 * distance - 3.0 * startVelocity - 3.0 * endVelocity
    val offset = startVelocity * t + t * t * t * (cubic + t * (quartic + t * quintic))
    return (knotPositions[index] + offset)
      .coerceIn(knotPositions[index], knotPositions[index + 1]).toFloat()
  }

  fun amplitude(positionMs: Long): Float {
    val index = upperBound(eventTimes, positionMs.toDouble()) - 1
    if (index < 0) return 0f
    val elapsed = positionMs - eventTimes[index]
    val offset = eventValues[index] - eventTargets[index]
    val coefficient = eventVelocities[index] + DAMPING_RATE * offset
    return (eventTargets[index] + (offset + coefficient * elapsed) * exp(-DAMPING_RATE * elapsed))
      .coerceIn(0.0, 1.0).toFloat()
  }

  private class Knot(val time: Double, var position: Double)

  private companion object {
    const val DAMPING_RATE = 1.0 / 55.0

    fun upperBound(times: DoubleArray, position: Double): Int {
      var low = 0
      var high = times.size
      while (low < high) {
        val middle = (low + high) ushr 1
        if (times[middle] <= position) low = middle + 1 else high = middle
      }
      return low
    }
  }
}

private fun waveLetterEnvelope(distance: Float, amplitude: Float): Float {
  val strength = amplitude.coerceIn(0f, 1f)
  val radius = 1.5f - 0.25f * strength
  if (abs(distance) >= radius) return 0f
  val normalized = distance / radius
  val taper = 1f - normalized * normalized
  return strength * taper * taper * taper
}

private fun lyricSmoothStep(value: Float): Float {
  val t = value.coerceIn(0f, 1f)
  return t * t * (3f - 2f * t)
}

/** Cursive connections and Indic headlines stay at rest to prevent torn joins. */
private fun lyricClusterMovesIndependently(text: String, start: Int, end: Int): Boolean {
  var offset = start
  while (offset < end) {
    val codePoint = text.codePointAt(offset)
    when (Character.UnicodeScript.of(codePoint)) {
      Character.UnicodeScript.ARABIC, Character.UnicodeScript.SYRIAC,
      Character.UnicodeScript.MANDAIC, Character.UnicodeScript.NKO,
      Character.UnicodeScript.MONGOLIAN, Character.UnicodeScript.DEVANAGARI,
      Character.UnicodeScript.BENGALI, Character.UnicodeScript.GURMUKHI -> return false
      else -> Unit
    }
    offset += Character.charCount(codePoint)
  }
  return true
}
