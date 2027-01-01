package app.video.player.ui.preferences

import app.video.player.ui.theme.wallpaperAwareBackgroundColor
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import app.video.player.ui.components.AppTooltipIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import app.video.player.R
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.presentation.Screen
import app.video.player.presentation.components.ConfirmDialog
import app.video.player.ui.icons.Icon
import app.video.player.ui.icons.Icons
import app.video.player.ui.liquidglass.LiquidButton
import app.video.player.ui.liquidglass.LiquidToggle
import app.video.player.ui.liquidglass.drawShapeTint
import app.video.player.ui.liquidglass.liquidGlassEffects
import app.video.player.ui.liquidglass.rememberLiquidGlassSettings
import app.video.player.ui.theme.rememberLowEndDevice
import app.video.player.ui.preferences.components.SwitchPreference
import app.video.player.ui.preferences.components.liquidGlassPreferences
import app.video.player.ui.utils.LocalBackStack
import app.video.player.ui.utils.popSafely
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
object LiquidGlassPreferencesScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val preferences = koinInject<AppearancePreferences>()
    val backstack = LocalBackStack.current
    val playerPanel = LocalPlayerSettingsPanel.current
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val enabled by preferences.liquidGlassEnabled.collectAsState()
    val glassInHdr by preferences.liquidGlassInHdr.collectAsState()
    val decoderPrefs = koinInject<app.video.player.preferences.DecoderPreferences>()
    val alwaysCoolThermal by decoderPrefs.alwaysCoolThermalMode.collectAsState()
    val surfaceStyle by preferences.surfaceInterfaceStyle.collectAsState()
    var showHdrWarning by rememberSaveable { mutableStateOf(false) }

    if (showHdrWarning) {
      ConfirmDialog(
        title = stringResource(R.string.pref_liquid_glass_in_hdr_warning_title),
        subtitle = stringResource(R.string.pref_liquid_glass_in_hdr_warning_message),
        confirmText = stringResource(R.string.pref_liquid_glass_in_hdr_warning_confirm),
        onConfirm = {
          showHdrWarning = false
          preferences.liquidGlassInHdr.set(true)
        },
        onCancel = { showHdrWarning = false },
      )
    }

    SettingsScaffold(
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_appearance_category_liquid_glass),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (listState, highlight) =
          rememberSettingsSearchList(LiquidGlassPreferencesScreen, MaterialTheme.colorScheme.primary)
        BoxWithConstraints(
          modifier = Modifier.fillMaxSize().padding(padding),
        ) {
          val compactPreview = maxHeight < 420.dp
          Column(Modifier.fillMaxSize()) {
            if (!LocalPlayerSettingsPanel.current && supported && !surfaceStyle.usesLiquidGlass) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                  )
                  Text(
                    text = "Inactive under ${stringResource(surfaceStyle.titleRes)} — switch to Liquid Glass to enable live blur.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                  )
                  TextButton(
                    onClick = {
                      preferences.surfaceInterfaceStyle.set(app.video.player.preferences.SurfaceInterfaceStyle.LiquidGlass)
                      preferences.liquidGlassEnabled.set(true)
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                  ) {
                    Text("Switch", style = MaterialTheme.typography.labelMedium)
                  }
                }
              }
            }
            if (!LocalPlayerSettingsPanel.current) LiquidGlassPreview(
              enabled = enabled && supported && surfaceStyle.usesLiquidGlass,
              height = if (compactPreview) 112.dp else 188.dp,
              compact = compactPreview,
            )
            LazyColumn(
              state = listState,
              modifier = Modifier.weight(1f).fillMaxWidth().then(highlight),
              contentPadding = PaddingValues(bottom = 28.dp),
            ) {
              if (!playerPanel) {
              item {
                PreferenceSectionHeader(title = stringResource(R.string.pref_section_general))
              }
              item {
                PreferenceCard {
                  SwitchPreference(
                    value = enabled && supported,
                    onValueChange = { newEnabled ->
                      preferences.liquidGlassEnabled.set(newEnabled)
                      if (newEnabled && !preferences.surfaceInterfaceStyle.get().usesLiquidGlass) {
                        preferences.surfaceInterfaceStyle.set(app.video.player.preferences.SurfaceInterfaceStyle.LiquidGlass)
                      } else if (!newEnabled && preferences.surfaceInterfaceStyle.get().usesLiquidGlass) {
                        preferences.surfaceInterfaceStyle.set(app.video.player.preferences.SurfaceInterfaceStyle.FrostedSatin)
                      }
                    },
                    title = { Text(stringResource(R.string.pref_appearance_liquid_glass_title)) },
                    summary = {
                      Text(
                        text = if (!supported) {
                          stringResource(R.string.pref_appearance_liquid_glass_summary_unavailable)
                        } else if (alwaysCoolThermal) {
                          "Always-Cool Thermal Mode is ON — video player blur & refraction are automatically paused"
                        } else {
                          stringResource(R.string.pref_appearance_liquid_glass_summary)
                        },
                        color = if (alwaysCoolThermal && supported) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.onSurfaceVariant
                        },
                      )
                    },
                    enabled = supported,
                    modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_liquid_glass_title),
                  )
                  PreferenceDivider()
                  SwitchPreference(
                    value = glassInHdr && enabled && supported,
                    onValueChange = { checked ->
                      if (checked) showHdrWarning = true else preferences.liquidGlassInHdr.set(false)
                    },
                    title = { Text(stringResource(R.string.pref_liquid_glass_in_hdr_title)) },
                    summary = {
                      Text(
                        text = stringResource(R.string.pref_liquid_glass_in_hdr_summary),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    },
                    enabled = enabled && supported,
                    modifier = Modifier.settingsSearchTarget(R.string.pref_liquid_glass_in_hdr_title),
                  )
                }
              }
              }
              liquidGlassPreferences(preferences, enabled = enabled && supported)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LiquidGlassPreview(enabled: Boolean, height: Dp = 200.dp, compact: Boolean = false) {
  val backdrop = rememberLayerBackdrop()
  val lowEnd = rememberLowEndDevice()
  val settings = rememberLiquidGlassSettings()
  val colors = MaterialTheme.colorScheme
  val shape = MaterialTheme.shapes.extraLargeIncreased
  var playing by rememberSaveable { mutableStateOf(false) }
  var repeating by rememberSaveable { mutableStateOf(false) }
  val playLabel = stringResource(R.string.pref_gesture_media_play)
  val repeatLabel = stringResource(R.string.btn_label_repeat_mode)

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .height(height)
        .clip(shape),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(Modifier.matchParentSize().layerBackdrop(backdrop)) {
      drawRect(
        brush = Brush.linearGradient(
          colors = listOf(
            colors.primaryContainer.copy(alpha = 0.72f),
            colors.surfaceContainerHighest,
            colors.tertiaryContainer.copy(alpha = 0.65f),
          ),
          start = Offset.Zero,
          end = Offset(size.width, size.height),
        ),
      )
      drawCircle(
        color = colors.primary.copy(alpha = 0.30f),
        radius = size.minDimension * 0.52f,
        center = Offset(size.width * 0.22f, size.height * 0.32f),
      )
      drawCircle(
        color = colors.tertiary.copy(alpha = 0.28f),
        radius = size.minDimension * 0.48f,
        center = Offset(size.width * 0.78f, size.height * 0.72f),
      )
      drawRect(
        color = colors.secondary.copy(alpha = 0.16f),
        topLeft = Offset(size.width * 0.42f, 0f),
        size = Size(size.width * 0.18f, size.height),
      )
    }
    Column(
      modifier =
        Modifier
          .padding(if (compact) 8.dp else 20.dp)
          .fillMaxWidth()
          .then(
            if (enabled && !lowEnd) {
              Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                  liquidGlassEffects(
                    settings,
                    6.dp.toPx(),
                    12.dp.toPx(),
                    24.dp.toPx(),
                    vibrant = true,
                    refractionEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                  )
                },
                highlight = { settings.highlight(Highlight.Default) },
                shadow = { Shadow.Default },
                innerShadow = { InnerShadow(radius = 4.dp, alpha = 0.2f) },
                onDrawSurface = { drawShapeTint(shape, settings.surfaceColor(colors.surface.copy(alpha = 0.35f))) },
              )
            } else {
              Modifier.background(
                if (enabled) settings.surfaceColor(colors.surface.copy(alpha = 0.35f)) else colors.surfaceContainerHigh,
                shape,
              )
            },
          ).padding(if (compact) 8.dp else 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!compact) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleMedium,
          color = colors.onSurface,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (enabled && !lowEnd) {
          LiquidButton(
            onClick = { playing = !playing },
            backdrop = backdrop,
            modifier = Modifier.size(48.dp),
            horizontalPadding = 0.dp,
          ) {
            Icon(
              if (playing) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
              contentDescription = playLabel,
              tint = colors.onSurface,
            )
          }
        } else {
          AppTooltipIconButton(
            tooltipTitle = playLabel,
            tooltipDescription = "Preview liquid glass playback button state",
            onClick = { playing = !playing },
            modifier = Modifier.size(48.dp),
          ) {
            Icon(
              if (playing) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
              contentDescription = playLabel,
              tint = colors.onSurface,
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.RoundedFilled.Repeat, contentDescription = null, tint = colors.onSurface)
          if (enabled && !lowEnd) {
            LiquidToggle(
              selected = { repeating },
              onSelect = { repeating = it },
              backdrop = backdrop,
              modifier =
                Modifier.width(64.dp).height(48.dp).semantics {
                  contentDescription = repeatLabel
                  toggleableState = if (repeating) ToggleableState.On else ToggleableState.Off
                  onClick {
                    repeating = !repeating
                    true
                  }
                },
            )
          } else {
            Switch(
              checked = repeating,
              onCheckedChange = { repeating = it },
              modifier = Modifier.width(64.dp).height(48.dp).semantics { contentDescription = repeatLabel },
            )
          }
        }
      }
    }
  }
}
