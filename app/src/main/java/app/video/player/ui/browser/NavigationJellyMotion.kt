package app.video.player.ui.browser

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

internal data class NavigationJellyFrame(
  val position: Float,
  val pillScaleX: Float = 1f,
  val pillScaleY: Float = 1f,
  val contentScale: Float = 1f,
  val panelOffset: Float = 0f,
  val trackScale: Float = 1f,
  val trackScaleX: Float = 1f,
  val trackOffsetY: Float = 0f,
  val originX: Float = 0f,
  val glowY: Float = 0f,
  val glowOpacity: Float = 0f,
  val lensProgress: Float = 0f,
)

@Stable
internal class NavigationJellyMotion(initialIndex: Int, private val tabCount: Int) {
  var calmMode: Boolean = false
  private val position = NavigationJellySpring(initialIndex.coerceIn(0, tabCount - 1).toDouble(), 760.0, 0.80)
  private val calmPosition = NavigationJellySpring(initialIndex.coerceIn(0, tabCount - 1).toDouble(), 520.0, 0.98)
  private val velocity = NavigationJellySpring(0.0, 420.0, 0.72)
  private val press = NavigationJellySpring(0.0, 820.0, 0.78)
  private val scaleX = NavigationJellySpring(1.0, 480.0, 0.60)
  private val scaleY = NavigationJellySpring(1.0, 520.0, 0.66)
  private val panel = NavigationJellySpring(0.0, 300.0, 1.0)
  private val distortionDamping = 18.0 / (2 * sqrt(240.0 * 0.9))
  private val trackY = NavigationJellySpring(0.0, 240.0 / 0.9, distortionDamping)
  private val trackX = NavigationJellySpring(1.0, 240.0 / 0.9, distortionDamping)
  private val trackPress = NavigationJellySpring(1.0, 240.0 / 0.9, distortionDamping)
  private val glow = NavigationJellySpring(0.0, 240.0 / 0.9, distortionDamping)
  private var target = position.value
  private var pressTarget = 0.0
  private var shapeTargetX = 1.0
  private var shapeTargetY = 1.0
  private var releasePending = false
  private var downX = 0.0
  private var downY = 0.0
  private var dragStartTarget = target
  private var dragStartPanel = 0.0
  private var dragStartY = 0.0
  private var movedDistance = 0.0
  private var originX = 0.0
  private var width = 0.0
  private var height = 64.0
  private val maxIndex get() = tabCount - 1
  private val tabWidth get() = ((width - 8) / tabCount).coerceAtLeast(0.0)

  var dragging = false
    private set
  var running by mutableStateOf(false)
    private set
  var frame by mutableStateOf(NavigationJellyFrame(position.value.toFloat()))
    private set

  fun resize(width: Float, height: Float) {
    val newWidth = width.toDouble()
    val newHeight = height.toDouble()
    if (abs(this.width - newWidth) < 0.5 && abs(this.height - newHeight) < 0.5) return
    this.width = newWidth
    this.height = newHeight
    if (!dragging) originX = this.width / 2
    publish()
  }

  fun snapTo(index: Int) {
    target = index.coerceIn(0, maxIndex).toDouble()
    position.snapTo(target)
    calmPosition.snapTo(target)
    velocity.snapTo(0.0)
    press.snapTo(0.0)
    panel.snapTo(0.0)
    trackY.snapTo(0.0)
    glow.snapTo(0.0)
    scaleX.snapTo(1.0)
    scaleY.snapTo(1.0)
    trackX.snapTo(1.0)
    trackPress.snapTo(1.0)
    dragging = false
    releasePending = false
    pressTarget = 0.0
    shapeTargetX = 1.0
    shapeTargetY = 1.0
    running = false
    publish()
  }

  fun select(index: Int) {
    val clamped = index.coerceIn(0, maxIndex).toDouble()
    val activePos = if (calmMode) calmPosition else position
    if (!dragging && abs(clamped - activePos.value) < 0.001 && !running) {
      target = clamped
      return
    }
    dragging = false
    target = clamped
    releasePending = true
    pressTarget = 0.0
    shapeTargetX = 1.0
    shapeTargetY = 1.0
    if (calmMode) {
      scaleX.snapTo(1.0)
      scaleY.snapTo(1.0)
      velocity.snapTo(0.0)
    } else {
      val dist = abs(target - activePos.value)
      if (dist > 0.05) {
        // Smooth area-preserving liquid stretch that settles crisply with the tab transition.
        val impulse = dist.coerceAtMost(2.2)
        scaleX.velocity = 1.55 * impulse
        scaleY.velocity = -0.62 * impulse
      }
    }
    running = true
  }

  fun begin(positionX: Float, positionY: Float) {
    downX = positionX.toDouble()
    downY = positionY.toDouble().coerceIn(0.0, height)
    originX = downX.coerceIn(0.0, width)
    dragStartY = trackY.value
    movedDistance = 0.0
    if (tabWidth > 0) target = indexAt(downX).toDouble()
    dragStartTarget = target
    dragStartPanel = panel.value
    dragging = true
    releasePending = false
    if (calmMode) {
      pressTarget = 0.0
      shapeTargetX = 1.0
      shapeTargetY = 1.0
      press.snapTo(0.0)
      scaleX.snapTo(1.0)
      scaleY.snapTo(1.0)
    } else {
      pressTarget = 1.0
      // Subtle tactile bulge while dragging instead of 1.3x overflow past the outer border.
      shapeTargetX = 1.06
      shapeTargetY = 1.02
    }
    panel.velocity = 0.0
    running = true
  }

  fun drag(distanceX: Float, distanceY: Float) {
    if (!dragging || tabWidth <= 0) return
    val deltaX = distanceX.toDouble()
    val deltaY = distanceY.toDouble()
    target = (dragStartTarget + deltaX / tabWidth).coerceIn(0.0, maxIndex.toDouble())
    panel.snapTo(dragStartPanel + deltaX)
    trackY.snapTo(dragStartY + navigationRubberBand(deltaY, height) * 0.25)
    trackX.snapTo(1 - (abs(deltaY) / 700).coerceAtMost(1.0) * 0.08)
    originX = (downX + deltaX).coerceIn(0.0, width)
    movedDistance = max(movedDistance, max(abs(deltaX), abs(deltaY)))
    publish()
  }

  fun finish(): Int {
    val index = if (movedDistance < 4 && tabWidth > 0) indexAt(downX)
    else floor(target + 0.5).toInt().coerceIn(0, maxIndex)
    dragging = false
    panel.velocity = 0.0
    target = index.toDouble()
    releasePending = true
    running = true
    return index
  }

  fun advance(seconds: Double) {
    // Fixed-step capped integration keeps jelly bounce smooth across 60/90/120Hz and frame hitches
    // without letting the pill visibly trail behind the active page after a heavy tab mount.
    val clamped = seconds.coerceIn(0.0, 0.10)
    val subSteps = max(1, kotlin.math.ceil(clamped / (1.0 / 120.0)).toInt().coerceAtMost(8))
    val stepDelta = clamped / subSteps
    repeat(subSteps) {
      stepAdvance(stepDelta)
    }
    publish()
    if (calmMode) {
      running = dragging || !calmPosition.isAtRest(target) || !panel.isAtRest(0.0) || !trackY.isAtRest(0.0) || !trackX.isAtRest(1.0)
    } else {
      running = dragging || releasePending || !position.isAtRest(target) || !velocity.isAtRest(0.0) ||
        !press.isAtRest(0.0) || !scaleX.isAtRest(1.0) || !scaleY.isAtRest(1.0) ||
        !panel.isAtRest(0.0) || !trackY.isAtRest(0.0) || !trackX.isAtRest(1.0) ||
        !trackPress.isAtRest(1.0) || !glow.isAtRest(0.0)
    }
  }

  private fun stepAdvance(delta: Double) {
    if (calmMode) {
      calmPosition.advance(target, delta)
      position.snapTo(calmPosition.value)
      velocity.snapTo(0.0)
      scaleX.snapTo(1.0)
      scaleY.snapTo(1.0)
      press.snapTo(0.0)
      glow.snapTo(0.0)
      trackPress.snapTo(1.0)
      if (!dragging) {
        releasePending = false
        panel.advance(0.0, delta)
        trackY.advance(0.0, delta)
        trackX.advance(1.0, delta)
        if (trackX.isAtRest(1.0)) originX = width / 2
      }
      return
    }
    position.advance(target, delta)
    // Feed actual travel velocity for both taps and drags so tap-switching gets smooth liquid stretch.
    val normalizedSpeed = if (maxIndex > 0) abs(position.velocity) / maxIndex.coerceAtLeast(1) else 0.0
    velocity.advance(normalizedSpeed.coerceAtMost(6.0), delta)
    if (!dragging) panel.advance(0.0, delta)
    if (releasePending && abs(position.value - target) < max(1, maxIndex) * 0.04) {
      releasePending = false
      pressTarget = 0.0
      shapeTargetX = 1.0
      shapeTargetY = 1.0
    }
    press.advance(pressTarget, delta)
    scaleX.advance(shapeTargetX, delta)
    scaleY.advance(shapeTargetY, delta)
    trackPress.advance(if (dragging) 1.02 else 1.0, delta)
    glow.advance(if (dragging) 1.0 else 0.0, delta)
    if (!dragging) {
      trackY.advance(0.0, delta)
      trackX.advance(1.0, delta)
      if (trackX.isAtRest(1.0)) originX = width / 2
    }
  }

  private fun indexAt(positionX: Double): Int = floor((positionX - 4) / tabWidth).toInt().coerceIn(0, maxIndex)

  private fun publish() {
    if (calmMode) {
      frame = NavigationJellyFrame(
        position = calmPosition.value.toFloat(),
        pillScaleX = 1f,
        pillScaleY = 1f,
        contentScale = 1f,
        panelOffset = navigationPanelOffset(panel.value, width) * 0.5f,
        trackScale = 1f,
        trackScaleX = 1f,
        trackOffsetY = trackY.value.toFloat() * 0.35f,
        originX = originX.toFloat(),
        glowY = downY.toFloat(),
        glowOpacity = 0f,
        lensProgress = 0f,
      )
      return
    }
    val speedMag = velocity.value.coerceAtLeast(0.0)
    // Smooth saturating stretch curve: fluid glide on jumps, zero harsh wobble.
    val stretchFactor = speedMag / (speedMag + 3.6)
    val nextScaleX = (scaleX.value + stretchFactor * 0.16).coerceIn(0.91, 1.18)
    val nextScaleY = (scaleY.value - stretchFactor * 0.09).coerceIn(0.84, 1.05)
    frame = NavigationJellyFrame(
      position = position.value.toFloat(),
      pillScaleX = nextScaleX.toFloat(),
      pillScaleY = nextScaleY.toFloat(),
      contentScale = (1 + 0.09 * press.value).toFloat(),
      panelOffset = navigationPanelOffset(panel.value, width),
      trackScale = trackPress.value.toFloat(),
      trackScaleX = trackX.value.toFloat(),
      trackOffsetY = trackY.value.toFloat(),
      originX = originX.toFloat(),
      glowY = downY.toFloat(),
      glowOpacity = glow.value.toFloat().coerceIn(0f, 1f),
      lensProgress = press.value.toFloat().coerceIn(0f, 1f),
    )
  }
}

private class NavigationJellySpring(var value: Double, private val stiffness: Double, private val dampingRatio: Double) {
  var velocity = 0.0
  fun isAtRest(target: Double): Boolean = abs(value - target) < 0.0005 && abs(velocity) < 0.0005
  fun snapTo(target: Double) { value = target; velocity = 0.0 }

  fun advance(target: Double, seconds: Double) {
    if (isAtRest(target)) { snapTo(target); return }
    val displacement = value - target
    val frequency = sqrt(stiffness)
    if (dampingRatio == 1.0) {
      val decay = exp(-frequency * seconds)
      val coefficient = velocity + frequency * displacement
      value = target + (displacement + coefficient * seconds) * decay
      velocity = (velocity - frequency * coefficient * seconds) * decay
    } else {
      val damping = dampingRatio * frequency
      val damped = frequency * sqrt(1 - dampingRatio * dampingRatio)
      val decay = exp(-damping * seconds)
      val cosine = cos(damped * seconds)
      val sine = sin(damped * seconds)
      val positionCoefficient = (velocity + damping * displacement) / damped
      val velocityCoefficient = (damping * velocity + stiffness * displacement) / damped
      value = target + decay * (displacement * cosine + positionCoefficient * sine)
      velocity = decay * (velocity * cosine - velocityCoefficient * sine)
    }
  }
}

private fun navigationRubberBand(distance: Double, dimension: Double): Double {
  if (distance == 0.0 || dimension <= 0.0) return 0.0
  val damped = (1 - 1 / (abs(distance) * 0.14 / dimension + 1)) * dimension
  return if (distance < 0) -damped else damped
}

private fun navigationPanelOffset(rawOffset: Double, width: Double): Float {
  if (width <= 0 || rawOffset == 0.0) return 0f
  val fraction = (rawOffset / width).coerceIn(-1.0, 1.0)
  val distance = abs(fraction)
  var low = 0.0
  var high = 1.0
  var parameter = distance
  repeat(10) {
    val bezierX = parameter * parameter * (3 * (1 - parameter) * 0.58 + parameter)
    if (bezierX < distance) low = parameter else high = parameter
    parameter = (low + high) / 2
  }
  val eased = parameter * parameter * (3 * (1 - parameter) + parameter)
  return ((if (fraction < 0) -4 else 4) * eased).toFloat()
}

internal fun DrawScope.navigationJellyPath(
  frame: NavigationJellyFrame,
  count: Int,
  sharpCorners: Boolean = false,
  cornerRadiusPx: Float? = null,
): Path {
  val inset = 4.dp.toPx()
  val tabWidth = ((size.width - 2 * inset) / count.coerceAtLeast(1)).coerceAtLeast(0f)
  val itemHeight = (size.height - 2 * inset).coerceAtLeast(0f)
  val centerX = inset + (frame.position + 0.5f) * tabWidth
  val maxHalfHeight = ((size.height / 2f) - inset * 0.75f).coerceAtLeast(0f)
  val halfWidth = (tabWidth * frame.pillScaleX / 2f).coerceAtLeast(0f)
  val halfHeight = (itemHeight * frame.pillScaleY / 2f).coerceIn(0f, maxHalfHeight)
  val radius = when {
    sharpCorners -> 0f
    cornerRadiusPx != null -> cornerRadiusPx.coerceIn(0f, min(halfWidth, halfHeight))
    else -> min(halfWidth, halfHeight)
  }
  val left = (centerX - halfWidth).coerceAtLeast(inset * 0.5f)
  val right = (centerX + halfWidth).coerceAtMost((size.width - inset * 0.5f).coerceAtLeast(left))
  val rx = if (cornerRadiusPx != null) radius else (radius * frame.pillScaleX).coerceIn(0f, min((right - left) / 2f, halfHeight))
  val ry = if (cornerRadiusPx != null) radius else (radius * frame.pillScaleY).coerceIn(0f, min((right - left) / 2f, halfHeight))
  return Path().apply {
    addRoundRect(
      RoundRect(
        left = left,
        top = size.height / 2f - halfHeight,
        right = right,
        bottom = size.height / 2f + halfHeight,
        cornerRadius = CornerRadius(rx, ry),
      ),
    )
  }
}

internal fun DrawScope.navigationPillCenterX(frame: NavigationJellyFrame, count: Int): Float {
  val inset = 4.dp.toPx()
  val tabWidth = ((size.width - 2 * inset) / count.coerceAtLeast(1)).coerceAtLeast(0f)
  return inset + (frame.position + 0.5f) * tabWidth
}

internal fun DrawScope.drawNavigationOuterTabBloom(
  frame: NavigationJellyFrame,
  count: Int,
  color: Color,
  intensity: Float = 1f,
) {
  if (intensity <= 0f || size.width <= 0f || size.height <= 0f) return
  val centerX = navigationPillCenterX(frame, count)
  val radius = 78.dp.toPx()
  val peak = (0.42f * intensity).coerceIn(0f, 0.75f)
  drawRect(
    brush = Brush.radialGradient(
      0f to color.copy(alpha = peak),
      0.42f to color.copy(alpha = peak * 0.42f),
      0.75f to color.copy(alpha = peak * 0.12f),
      1f to Color.Transparent,
      center = Offset(centerX, size.height * 0.5f),
      radius = radius,
    ),
    topLeft = Offset(-36.dp.toPx(), -26.dp.toPx()),
    size = Size(size.width + 72.dp.toPx(), size.height + 52.dp.toPx()),
  )
}

internal fun DrawScope.drawNavigationInnerTabGlow(
  frame: NavigationJellyFrame,
  count: Int,
  color: Color,
  isDark: Boolean,
  intensity: Float = 1f,
) {
  if (intensity <= 0f || size.width <= 0f || size.height <= 0f) return
  val centerX = navigationPillCenterX(frame, count)
  val tabWidth = ((size.width - 8.dp.toPx()) / count.coerceAtLeast(1)).coerceAtLeast(size.height)
  val radius = tabWidth * 0.88f
  val peak = ((if (isDark) 0.44f else 0.30f) * intensity).coerceIn(0f, 0.72f)
  drawRect(
    brush = Brush.radialGradient(
      0f to color.copy(alpha = peak),
      0.55f to color.copy(alpha = peak * 0.48f),
      1f to color.copy(alpha = peak * 0.12f),
      center = Offset(centerX, size.height * 0.45f),
      radius = radius,
    ),
  )
}

internal fun DrawScope.drawNavigationDockedHeaderTopAccent(
  frame: NavigationJellyFrame,
  count: Int,
  color: Color,
  isDark: Boolean,
  drawAccentBar: Boolean = true,
  cornerRadius: Dp = 24.dp,
) {
  if (size.width <= 0f || size.height <= 0f) return
  val horizontalPadding = 8.dp.toPx()
  val usableWidth = (size.width - horizontalPadding * 2).coerceAtLeast(0f)
  val inset = 4.dp.toPx()
  val tabWidth = ((usableWidth - inset * 2) / count.coerceAtLeast(1)).coerceAtLeast(0f)
  val centerX = horizontalPadding + inset + (frame.position + 0.5f) * tabWidth
  val r = cornerRadius.toPx().coerceIn(0f, minOf(size.width / 2f, size.height))
  val strokeHalf = 0.4.dp.toPx()

  // Subtle top header divider hairline following rounded corners
  val topEdgePath = Path().apply {
    if (r > strokeHalf) {
      moveTo(strokeHalf, r)
      arcTo(
        rect = Rect(strokeHalf, strokeHalf, 2f * r - strokeHalf, 2f * r - strokeHalf),
        startAngleDegrees = 180f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false,
      )
      lineTo(size.width - r, strokeHalf)
      arcTo(
        rect = Rect(size.width - 2f * r + strokeHalf, strokeHalf, size.width - strokeHalf, 2f * r - strokeHalf),
        startAngleDegrees = 270f,
        sweepAngleDegrees = 90f,
        forceMoveTo = false,
      )
    } else {
      moveTo(0f, strokeHalf)
      lineTo(size.width, strokeHalf)
    }
  }
  drawPath(
    path = topEdgePath,
    color = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.08f),
    style = Stroke(width = 0.8.dp.toPx(), cap = StrokeCap.Round),
  )

  if (!drawAccentBar) return

  // Luminous top accent indicator aligned to the active tab (kept inside flat top span)
  val barWidth = (tabWidth * 0.44f).coerceAtLeast(24.dp.toPx())
  val minEdge = r.coerceAtLeast(0f)
  val maxEdge = (size.width - r).coerceAtLeast(minEdge)
  val barLeft = (centerX - barWidth / 2f).coerceIn(minEdge, maxEdge)
  val barRight = (centerX + barWidth / 2f).coerceIn(barLeft, maxEdge)
  val clampedWidth = barRight - barLeft
  if (clampedWidth <= 1f) return
  val barHeight = 2.5.dp.toPx()
  drawRoundRect(
    brush = Brush.horizontalGradient(
      0f to color.copy(alpha = 0.35f),
      0.5f to color,
      1f to color.copy(alpha = 0.35f),
      startX = barLeft,
      endX = barRight,
    ),
    topLeft = Offset(barLeft, 0f),
    size = Size(clampedWidth, barHeight),
    cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f),
  )
}

internal fun DrawScope.drawNavigationJellyGlow(frame: NavigationJellyFrame, color: Color) {
  if (frame.glowOpacity <= 0f) return
  val alpha = 0.15f * frame.glowOpacity * color.alpha
  drawRect(
    brush = Brush.radialGradient(
      0f to color.copy(alpha = alpha), 0.45f to color.copy(alpha = alpha * 0.43f), 1f to Color.Transparent,
      center = Offset(frame.originX.dp.toPx(), frame.glowY.dp.toPx()), radius = 300.dp.toPx(),
    ),
    topLeft = Offset(-48.dp.toPx(), -16.dp.toPx()),
    size = Size(size.width + 96.dp.toPx(), size.height + 32.dp.toPx()),
  )
}