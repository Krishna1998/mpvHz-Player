package app.video.player.ui.components

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import app.video.player.ui.liquidglass.rememberSurfaceInterfaceStyle
import app.video.player.ui.theme.retroPaletteOrNull
import app.video.player.ui.theme.signaturePaletteOrNull
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.theme.AppMotion
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val LocalAppToastHost = staticCompositionLocalOf { false }
private const val MAX_QUEUED_TOASTS = 6
private val ToastPillShape = RoundedCornerShape(24.dp)

@Composable
internal fun AppToastHost(content: @Composable () -> Unit) {
  if (LocalAppToastHost.current) {
    content()
    return
  }
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val activity = LocalActivity.current
  val view = LocalView.current
  val accessibility = LocalAccessibilityManager.current
  val owner = remember { Any() }
  val messages = remember { mutableStateMapOf<Long, AppToastMessage>() }
  val toastOrder = remember { mutableStateListOf<Long>() }
  val dismissJobs = remember { mutableMapOf<Long, Job>() }
  val cleanupScope = rememberCoroutineScope()
  val haze = rememberHazeState()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val dismissToast: (Long) -> Unit = remember(messages, toastOrder, dismissJobs) {
    { id: Long ->
      dismissJobs.remove(id)?.cancel()
      messages.remove(id)
      toastOrder.remove(id)
    }
  }
  val sink = remember(lifecycle, activity, view, accessibility, dismissToast) {
    object : AppToastSink {
      override fun show(message: AppToastMessage): Boolean {
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) || !view.isAttachedToWindow ||
          activity?.isInPictureInPictureMode == true
        ) return false
        if (message.id !in messages && messages.size >= MAX_QUEUED_TOASTS) {
          toastOrder.firstOrNull()?.let { oldest -> dismissToast(oldest) }
        }
        messages[message.id] = message
        if (message.id !in toastOrder) {
          toastOrder.add(message.id)
        }
        dismissJobs.remove(message.id)?.cancel()
        if (message.type != AppToastType.Loading) {
          val timeout = if (message.duration == AppToast.LENGTH_LONG) 6_000L else 3_500L
          val durationMs = accessibility?.calculateRecommendedTimeoutMillis(
            timeout, containsIcons = true, containsText = true, containsControls = true,
          ) ?: timeout
          dismissJobs[message.id] = cleanupScope.launch {
            delay(durationMs)
            dismissToast(message.id)
          }
        }
        return true
      }

      override fun dismiss(id: Long) {
        dismissToast(id)
      }
    }
  }
  DisposableEffect(owner, lifecycle, sink) {
    fun deactivate() {
      AppToastRouter.unregister(owner)
      dismissJobs.values.forEach { it.cancel() }
      dismissJobs.clear()
      messages.clear()
      toastOrder.clear()
    }
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> AppToastRouter.register(owner, sink)
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> deactivate()
        else -> Unit
      }
    }
    lifecycle.addObserver(observer)
    if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) AppToastRouter.register(owner, sink)
    onDispose {
      lifecycle.removeObserver(observer)
      deactivate()
    }
  }
  CompositionLocalProvider(LocalAppToastHost provides true) {
    Box(Modifier.fillMaxSize()) {
      Box(
        Modifier.fillMaxSize().then(
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.hazeSource(haze)
          else Modifier,
        ),
      ) { content() }
      AppToastOverlay(
        messages = messages,
        toastOrder = toastOrder,
        haze = haze,
        reducedMotion = reducedMotion,
        onDismiss = dismissToast,
        modifier = Modifier.align(Alignment.BottomCenter),
      )
    }
  }
}

@Composable
private fun AppToastOverlay(
  messages: Map<Long, AppToastMessage>,
  toastOrder: List<Long>,
  haze: HazeState,
  reducedMotion: Boolean,
  onDismiss: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val visibleMessages = androidx.compose.runtime.remember {
    androidx.compose.runtime.derivedStateOf {
      toastOrder.takeLast(2).mapNotNull(messages::get)
    }
  }.value
  AnimatedVisibility(
    visible = visibleMessages.isNotEmpty(),
    modifier = modifier
      .widthIn(max = 440.dp)
      .zIndex(Float.MAX_VALUE)
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
      .padding(horizontal = 12.dp, vertical = 8.dp),
    enter = if (reducedMotion) EnterTransition.None else fadeIn(AppMotion.Effect.Alpha) + slideInVertically(AppMotion.Spatial.ExpressiveOffset) { it / 2 },
    exit = if (reducedMotion) ExitTransition.None else fadeOut(AppMotion.Effect.Alpha) + slideOutVertically(AppMotion.Spatial.StandardOffset) { it / 2 },
  ) {
    Column(
      modifier = Modifier.animateContentSize(if (reducedMotion) snap() else AppMotion.IntSizeSpring),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      visibleMessages.forEach { message ->
        androidx.compose.runtime.key(message.id) {
          SwipeDismissibleToast(onDismiss = { onDismiss(message.id) }) {
            AppToastContent(message, haze, reducedMotion, onDismiss = { onDismiss(message.id) })
          }
        }
      }
    }
  }
}

@Composable
private fun AppToastContent(
  message: AppToastMessage,
  haze: HazeState,
  reducedMotion: Boolean,
  onDismiss: () -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  val tone = when (message.type) {
    AppToastType.Success, AppToastType.Loading -> colors.primary
    AppToastType.Info -> colors.secondary
    AppToastType.Warning -> colors.tertiary
    AppToastType.Error -> colors.error
    AppToastType.Normal -> colors.onSurfaceVariant
  }
  val toastStyle = rememberSurfaceInterfaceStyle()
  val toastRetro = toastStyle.retroPaletteOrNull()
  val toastSig = toastStyle.signaturePaletteOrNull()
  val surface = toastRetro?.surface ?: toastSig?.surface ?: lerp(colors.surfaceContainerHigh, tone, 0.06f)
  val shape = when {
    toastRetro != null -> androidx.compose.foundation.shape.RoundedCornerShape(0.dp)
    toastSig != null -> androidx.compose.foundation.shape.RoundedCornerShape(toastSig.controlCornerRadius)
    else -> ToastPillShape
  }
  val blurStyle = remember(surface) {
    HazeBlurStyle {
      blurRadius(24.dp)
      backgroundColor(surface)
      colorEffects(listOf(HazeColorEffect.tint(surface.copy(alpha = 0.48f))))
      fallbackColorEffect(HazeColorEffect.tint(surface.copy(alpha = 0.94f)))
      noiseFactor(0.01f)
    }
  }
  val defaultIcon = when (message.type) {
    AppToastType.Success -> Icons.RoundedFilled.CheckCircle
    AppToastType.Warning -> Icons.RoundedFilled.Warning
    AppToastType.Error -> Icons.RoundedFilled.Warning
    AppToastType.Normal, AppToastType.Info, AppToastType.Loading -> Icons.RoundedFilled.Info
  }
  Row(
    modifier = Modifier
      .widthIn(max = 400.dp)
      .clip(shape)
      .then(
        if (toastRetro == null && toastSig == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          Modifier.hazeBlur(input = HazeInput.Sources(haze), style = blurStyle)
        } else {
          Modifier.background(surface)
        },
      )
      .border(
        when {
          toastRetro != null -> 2.dp
          toastSig != null -> toastSig.borderWidth
          else -> 1.dp
        },
        toastRetro?.border ?: toastSig?.border ?: colors.outlineVariant.copy(alpha = 0.55f),
        shape,
      )
      .semantics { liveRegion = LiveRegionMode.Polite }
      .padding(horizontal = 12.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (message.type == AppToastType.Loading && message.icon == null && !reducedMotion) {
      CircularProgressIndicator(modifier = Modifier.size(20.dp), color = tone, strokeWidth = 2.dp)
    } else {
      when (val icon = message.icon) {
        is AppToastIcon.Symbol -> Icon(icon.value, contentDescription = null, modifier = Modifier.size(20.dp), tint = tone)
        is AppToastIcon.Emoji -> Text(icon.value, fontSize = 20.sp)
        null -> Icon(defaultIcon, contentDescription = null, modifier = Modifier.size(20.dp), tint = tone)
      }
    }
    Spacer(Modifier.width(4.dp))
    Text(
      message.text,
      style = MaterialTheme.typography.bodyMedium,
      color = colors.onSurface,
      maxLines = 4,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false).padding(vertical = 6.dp),
    )
    message.action?.let { action ->
      TextButton(onClick = { onDismiss(); action.onClick() }, modifier = Modifier.widthIn(max = 112.dp)) {
        Text(action.label, color = tone, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}
