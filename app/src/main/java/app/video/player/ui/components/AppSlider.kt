package app.video.player.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.video.player.ui.liquidglass.liquidGlassActive
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import app.video.player.ui.theme.softClayHighlight
import app.video.player.ui.theme.voidDashedBorder
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.video.player.ui.tv.isTelevision
import app.video.player.ui.player.controls.components.tvFocusHighlight
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import app.video.player.ui.liquidglass.LiquidSlider
import app.video.player.ui.liquidglass.LiquidSliderThumb
import app.video.player.ui.liquidglass.LiquidSliderTrack
import app.video.player.ui.liquidglass.LocalKyantPlayerBackdrop
import app.video.player.ui.liquidglass.rememberLiquidSliderAnimation
import app.video.player.ui.theme.AppMotion
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSlider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  steps: Int = 0,
  onValueChangeFinished: (() -> Unit)? = null,
  colors: SliderColors = SliderDefaults.colors(),
  interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
  onInteractionChange: (Boolean) -> Unit = {},
) {
  val glassEnabled = liquidGlassActive()
  val interfaceStyle = rememberSurfaceInterfaceStyle()
  val retroPalette = interfaceStyle.retroPaletteOrNull()
  val sigPalette = interfaceStyle.signaturePaletteOrNull()
  if (!glassEnabled ||
    !valueRange.start.isFinite() ||
    !valueRange.endInclusive.isFinite() ||
    valueRange.endInclusive <= valueRange.start
  ) {
    val pressed by interactionSource.collectIsPressedAsState()
    val dragged by interactionSource.collectIsDraggedAsState()
    LaunchedEffect(pressed, dragged) { onInteractionChange(pressed || dragged) }
    val materialState = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    materialState.value = value
    if (retroPalette != null || sigPalette != null) {
      val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
      val trackHeight = when {
        retroPalette != null -> 10.dp
        sigPalette?.hardShadowColor != null -> 10.dp
        sigPalette?.useDashedBorders == true -> 6.dp
        else -> 8.dp
      }
      val trackCorner = when {
        retroPalette != null -> 0.dp
        else -> ((sigPalette?.controlCornerRadius ?: 4.dp) / 2f).coerceIn(1.dp, 6.dp)
      }
      val trackShape = RoundedCornerShape(trackCorner)
      val thumbWidth = when {
        retroPalette != null -> 12.dp
        sigPalette?.hardShadowColor != null -> 14.dp
        else -> 12.dp
      }
      val thumbHeight = 22.dp
      val thumbCorner = when {
        retroPalette != null -> 0.dp
        sigPalette?.useDashedBorders == true -> 2.dp
        else -> ((sigPalette?.controlCornerRadius ?: 4.dp) / 2f).coerceIn(1.dp, 6.dp)
      }
      val thumbShape = RoundedCornerShape(thumbCorner)
      val activeColor = retroPalette?.primary ?: sigPalette?.primary ?: MaterialTheme.colorScheme.primary
      val onActiveColor = retroPalette?.onPrimary ?: sigPalette?.onPrimary ?: MaterialTheme.colorScheme.onPrimary
      val borderColor = retroPalette?.border ?: sigPalette?.border ?: MaterialTheme.colorScheme.outline
      val surfaceBg = retroPalette?.surface ?: sigPalette?.surface ?: MaterialTheme.colorScheme.surface
      val inactiveTrackBg = (retroPalette?.ink ?: sigPalette?.ink ?: MaterialTheme.colorScheme.onSurface)
        .copy(alpha = if (retroPalette != null || sigPalette?.isDark == false) 0.14f else 0.18f)
      val dashedTrack = sigPalette?.useDashedBorders == true
      androidx.compose.material3.Slider(
        state = materialState,
        onValueChange = onValueChange,
        modifier = modifier.alpha(if (enabled) 1f else 0.48f),
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource,
        thumb = {
          Box(
            modifier =
              Modifier
                .size(width = thumbWidth, height = thumbHeight)
                .clip(thumbShape)
                .background(activeColor, thumbShape)
                .softClayHighlight(interfaceStyle, cornerRadius = thumbCorner)
                .border(if (retroPalette != null || sigPalette?.hardShadowColor != null) 1.5.dp else 1.dp, borderColor, thumbShape),
            contentAlignment = androidx.compose.ui.Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(width = 2.dp, height = 8.dp)
                  .background(onActiveColor.copy(alpha = 0.85f), RoundedCornerShape(0.dp)),
            )
          }
        },
        track = { state ->
          val fraction = ((state.value - valueRange.start) / span).coerceIn(0f, 1f)
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(24.dp),
            contentAlignment = androidx.compose.ui.Alignment.CenterStart,
          ) {
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(trackHeight)
                  .clip(trackShape)
                  .background(inactiveTrackBg, trackShape)
                  .then(
                    when {
                      dashedTrack ->
                        Modifier.voidDashedBorder(
                          enabled = true,
                          color = borderColor.copy(alpha = 0.55f),
                          cornerRadius = trackCorner,
                          strokeWidth = 1.dp,
                        )
                      retroPalette != null || sigPalette?.hardShadowColor != null ->
                        Modifier.border(1.5.dp, borderColor, trackShape)
                      else ->
                        Modifier.border(1.dp, borderColor.copy(alpha = 0.35f), trackShape)
                    },
                  ),
            ) {
              val fillFraction = if (fraction > 0f) fraction.coerceAtLeast(0.06f) else 0.04f
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth(fillFraction)
                    .height(trackHeight)
                    .background(if (fraction > 0f) activeColor else activeColor.copy(alpha = 0.45f), trackShape),
              )
            }
          }
        },
      )
      return
    }
    androidx.compose.material3.Slider(
      state = materialState,
      onValueChange = onValueChange,
      modifier = modifier,
      enabled = enabled,
      onValueChangeFinished = onValueChangeFinished,
      colors = colors,
      interactionSource = interactionSource,
    )
    return
  }

  val sliderState = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
  var isUserInteracting by remember(sliderState) { mutableStateOf(false) }
  // Incoming preference/MPV updates must not overwrite a value owned by the active drag.
  // Sync only when the external value changes, rather than on every recomposition.
  LaunchedEffect(value, sliderState) {
    if (!isUserInteracting) sliderState.value = value
  }
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val canvasBackdrop = rememberCanvasBackdrop { drawRect(surfaceColor) }
  val backdrop = LocalKyantPlayerBackdrop.current ?: canvasBackdrop
  val span = valueRange.endInclusive - valueRange.start
  val updateValue: (Float) -> Unit = { changedValue ->
    sliderState.value = changedValue
    val snappedValue = sliderState.value
    if (snappedValue != value) onValueChange(snappedValue)
  }
  LiquidSlider(
    value = { sliderState.value },
    onValueChange = updateValue,
    valueRange = valueRange,
    steps = steps,
    visibilityThreshold = if (steps > 0) span / (steps + 1) / 100f else span / 1000f,
    backdrop = backdrop,
    modifier =
      modifier
        .tvSliderKeys(
          value = { sliderState.value },
          valueRange = valueRange,
          steps = steps,
          enabled = enabled,
          interactionSource = interactionSource,
          onValueChange = updateValue,
          onValueChangeFinished = onValueChangeFinished,
        )
        .progressSemantics(sliderState.value, valueRange, steps)
        .semantics {
          if (!enabled) disabled()
          setProgress { requestedValue ->
            if (!enabled) {
              false
            } else {
              val previousValue = sliderState.value
              updateValue(requestedValue)
              val changed = previousValue != sliderState.value
              if (changed) onValueChangeFinished?.invoke()
              changed
            }
          }
        },
    enabled = enabled,
    onValueChangeFinished = onValueChangeFinished,
    interactionSource = interactionSource,
    onInteractionChange = {
      isUserInteracting = it
      onInteractionChange(it)
    },
    accentColor = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor,
    trackColor = if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor,
  )
}

/** The glass slider has pointer input; give TV remotes an explicit, visible adjustment target. */
private fun Modifier.tvSliderKeys(
  value: () -> Float,
  valueRange: ClosedFloatingPointRange<Float>,
  steps: Int,
  enabled: Boolean,
  interactionSource: MutableInteractionSource,
  onValueChange: (Float) -> Unit,
  onValueChangeFinished: (() -> Unit)?,
): Modifier = composed {
  if (!isTelevision()) return@composed this
  val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  this
    .tvFocusHighlight()
    .onKeyEvent { event ->
      if (!enabled) return@onKeyEvent false
      val direction = when (event.key) {
        Key.DirectionRight -> if (rtl) -1 else 1
        Key.DirectionLeft -> if (rtl) 1 else -1
        else -> return@onKeyEvent false
      }
      if (event.type == KeyEventType.KeyDown) {
        val span = valueRange.endInclusive - valueRange.start
        val increment = span / (if (steps > 0) steps + 1 else 20)
        val changed = (value() + direction * increment).coerceIn(valueRange)
        onValueChange(changed)
        onValueChangeFinished?.invoke()
      }
      true
    }
    .focusable(enabled, interactionSource)
}

@Composable
private fun GlassSliderThumb(
  value: () -> Float,
  valueRange: ClosedFloatingPointRange<Float>,
  interactionSource: MutableInteractionSource,
  enabled: Boolean,
  colors: SliderColors,
  backdrop: Backdrop,
  trackBackdrop: Backdrop,
) {
  val pressed by interactionSource.collectIsPressedAsState()
  val dragged by interactionSource.collectIsDraggedAsState()
  val interacting = enabled && (pressed || dragged)
  val reduceMotion = AppMotion.shouldReduceMotion()
  val animation =
    rememberLiquidSliderAnimation(
      value = value,
      valueRange = valueRange,
      visibilityThreshold = (valueRange.endInclusive - valueRange.start) / 1000f,
    )
  LaunchedEffect(animation, interacting, reduceMotion) {
    if (interacting && !reduceMotion) animation.press() else animation.release()
  }
  LiquidSliderThumb(
    animation = animation,
    backdrop = backdrop,
    trackBackdrop = trackBackdrop,
    accentColor = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor,
    enabled = enabled,
  )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRangeSlider(
  value: ClosedFloatingPointRange<Float>,
  onValueChange: (ClosedFloatingPointRange<Float>) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  steps: Int = 0,
  onValueChangeFinished: (() -> Unit)? = null,
  colors: SliderColors = SliderDefaults.colors(),
) {
  val glassEnabled = liquidGlassActive()
  val state = remember(steps, valueRange) { RangeSliderState(value.start, value.endInclusive, steps, valueRange) }
  if (
    !glassEnabled ||
    !valueRange.start.isFinite() ||
    !valueRange.endInclusive.isFinite() ||
    valueRange.endInclusive <= valueRange.start
  ) {
    state.startValue = value.start
    state.endValue = value.endInclusive
    androidx.compose.material3.RangeSlider(
      state = state,
      onValueChange = onValueChange,
      modifier = modifier,
      enabled = enabled,
      onValueChangeFinished = onValueChangeFinished,
      colors = colors,
    )
    return
  }
  val startInteraction = remember { MutableInteractionSource() }
  val endInteraction = remember { MutableInteractionSource() }
  val startPressed by startInteraction.collectIsPressedAsState()
  val startDragged by startInteraction.collectIsDraggedAsState()
  val endPressed by endInteraction.collectIsPressedAsState()
  val endDragged by endInteraction.collectIsDraggedAsState()
  val interacting = startPressed || startDragged || endPressed || endDragged
  LaunchedEffect(value, state, interacting) {
    if (!interacting) {
      state.startValue = value.start
      state.endValue = value.endInclusive
    }
  }
  val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
  val canvasBackdrop = rememberCanvasBackdrop { drawRect(surfaceColor) }
  val backdrop = LocalKyantPlayerBackdrop.current ?: canvasBackdrop
  val trackBackdrop = rememberLayerBackdrop()
  val span = valueRange.endInclusive - valueRange.start
  androidx.compose.material3.RangeSlider(
    state = state,
    onValueChange = onValueChange,
    modifier = modifier,
    enabled = enabled,
    onValueChangeFinished = onValueChangeFinished,
    colors = colors,
    startThumbInteractionSource = startInteraction,
    endThumbInteractionSource = endInteraction,
    startThumb = { rangeState ->
      GlassSliderThumb(
        { rangeState.startValue },
        valueRange,
        startInteraction,
        enabled,
        colors,
        backdrop,
        trackBackdrop,
      )
    },
    endThumb = { rangeState ->
      GlassSliderThumb({ rangeState.endValue }, valueRange, endInteraction, enabled, colors, backdrop, trackBackdrop)
    },
    track = { rangeState ->
      LiquidSliderTrack(
        startFraction = { (rangeState.startValue - valueRange.start) / span },
        endFraction = { (rangeState.endValue - valueRange.start) / span },
        backdrop = backdrop,
        accentColor = if (enabled) colors.activeTrackColor else colors.disabledActiveTrackColor,
        trackColor = if (enabled) colors.inactiveTrackColor else colors.disabledInactiveTrackColor,
        steps = steps,
        enabled = enabled,
        modifier = Modifier.layerBackdrop(trackBackdrop),
      )
    },
  )
}
