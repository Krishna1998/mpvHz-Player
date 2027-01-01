/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.util.Log
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.video.player.preferences.AppearancePreferences
import app.video.player.preferences.preference.collectAsState
import app.video.player.ui.liquidglass.LocalSurfaceBorderScale
import app.video.player.ui.liquidglass.LocalSurfaceInterfaceStyle
import app.video.player.ui.liquidglass.LocalSurfaceIsDark
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

val LocalAppWallpaperActive = compositionLocalOf { false }
internal val LocalAppBackgroundBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalLightTextOnWallpaper = compositionLocalOf { false }

@Composable
@androidx.compose.runtime.ReadOnlyComposable
fun Color.onWallpaper(): Color {
  val useLightText = LocalLightTextOnWallpaper.current
  return if (useLightText) Color.White else this
}

enum class WallpaperScaleMode {
  Fit,
  Fill,
}

enum class WallpaperPreset(
  val id: String,
  val displayName: String,
  val gradientColors: List<Color>,
) {
  None("none", "Solid Dark", emptyList()),
  Aurora("aurora", "Aurora", listOf(Color(0xFF041C1E), Color(0xFF0A3C36), Color(0xFF135058), Color(0xFF06141D))),
  VelvetNebula("nebula", "Velvet Nebula", listOf(Color(0xFF16082F), Color(0xFF28114B), Color(0xFF4A154B), Color(0xFF0B061A))),
  DeepOcean("ocean", "Deep Ocean", listOf(Color(0xFF021B2B), Color(0xFF073B4C), Color(0xFF114B5F), Color(0xFF01111C))),
  CyberMidnight("midnight", "Cyber Glow", listOf(Color(0xFF0D0A24), Color(0xFF1F104F), Color(0xFF003B5C), Color(0xFF080612))),
  SunsetHorizon("sunset", "Sunset Glow", listOf(Color(0xFF2B092C), Color(0xFF5A1846), Color(0xFF900C3F), Color(0xFF19061A))),
  Mist("mist", "Morning Mist", listOf(Color(0xFF141E28), Color(0xFF233240), Color(0xFF32485C), Color(0xFF0E151D))),
  DualHorizonAura("dual_horizon", "Dual Horizon Aura", listOf(Color(0xFF04101A), Color(0xFF062438), Color(0xFF0A3A54), Color(0xFF030A12))),
  RossoPrism("rosso", "Rosso Prism", listOf(Color(0xFF22050B), Color(0xFF3D0914), Color(0xFF580C1B), Color(0xFF110206))),
  SolarGold("solar", "Solar Gold", listOf(Color(0xFF1C1304), Color(0xFF352508), Color(0xFF4E370C), Color(0xFF0E0A02))),
}

const val WallpaperDerivedThemeName = "Wallpaper"

@Composable
fun AppWallpaperHost(content: @Composable () -> Unit) {
  val context = LocalContext.current
  val preferences = koinInject<AppearancePreferences>()
  val liquidGlassEnabled by preferences.liquidGlassEnabled.collectAsState()
  val surfaceInterfaceStyle by preferences.surfaceInterfaceStyle.collectAsState()
  val retroColorPalette by preferences.retroColorPalette.collectAsState()
  val surfaceBorderStyle by preferences.surfaceBorderStyle.collectAsState()
  val darkMode by preferences.darkMode.collectAsState()
  val systemDark = isSystemInDarkTheme()
  val surfaceIsDark =
    (if (surfaceInterfaceStyle == app.video.player.preferences.SurfaceInterfaceStyle.Retro) {
      retroColorPalette.palette.isDark
    } else {
      surfaceInterfaceStyle.retroPaletteOrNull()?.isDark
    })
      ?: surfaceInterfaceStyle.signaturePaletteOrNull()?.isDark
      ?: when (darkMode) {
        DarkMode.System -> systemDark
        DarkMode.Dark -> true
        DarkMode.Light -> false
      }
  val lowEnd = rememberLowEndDevice()
  val reduceMotion = AppMotion.shouldReduceMotion()
  val backgroundBackdrop =
    if ((liquidGlassEnabled && surfaceInterfaceStyle.usesLiquidGlass) || surfaceInterfaceStyle == app.video.player.preferences.SurfaceInterfaceStyle.FrostedSatin) {
      rememberLayerBackdrop()
    } else {
      null
    }

  val wallpaperUri by preferences.customWallpaperUri.collectAsState()
  val wallpaperScaleMode by preferences.customWallpaperScaleMode.collectAsState()
  val wallpaperBlur by preferences.customWallpaperBlur.collectAsState()
  val wallpaperAlpha by preferences.customWallpaperAlpha.collectAsState()

  val activePreset = remember(wallpaperUri) {
    if (wallpaperUri.startsWith("preset:")) {
      val key = wallpaperUri.removePrefix("preset:")
      WallpaperPreset.entries.firstOrNull { it.id == key }
    } else null
  }

  val isCustomImage = wallpaperUri.isNotBlank() && !wallpaperUri.startsWith("preset:")
  val isWallpaperActive = (activePreset != null && activePreset != WallpaperPreset.None) || isCustomImage

  var customBitmap by remember(wallpaperUri) { mutableStateOf<Bitmap?>(null) }
  var blurredBitmap by remember(wallpaperUri) { mutableStateOf<Bitmap?>(null) }
  var ambientFitBitmap by remember(wallpaperUri) { mutableStateOf<Bitmap?>(null) }
  val quantizedBlur = remember(wallpaperBlur) { wallpaperBlur.roundToInt().coerceIn(0, 25) }

  LaunchedEffect(wallpaperUri, lowEnd) {
    if (isCustomImage) {
      val maxDim = if (lowEnd) 1440 else 1920
      customBitmap = withContext(Dispatchers.IO) {
        runCatching {
          decodeSampledWallpaper(context, wallpaperUri, maxDimensionPx = maxDim)
        }.onFailure { err ->
          Log.e("AppWallpaper", "Failed to decode wallpaper: $wallpaperUri", err)
        }.getOrNull()
      }
    } else {
      customBitmap = null
      blurredBitmap = null
      ambientFitBitmap = null
    }
  }

  // Pre-blur once off the main thread so zero live full-screen Modifier.blur() passes run per frame.
  LaunchedEffect(customBitmap, quantizedBlur, lowEnd) {
    val src = customBitmap
    if (src == null || quantizedBlur <= 0) {
      blurredBitmap = null
      return@LaunchedEffect
    }
    val blurMaxDim = if (lowEnd) 360 else 480
    val radiusPx = (quantizedBlur * 0.65f).roundToInt().coerceIn(1, 20)
    blurredBitmap = withContext(Dispatchers.Default) {
      runCatching { blurBitmapFast(src, radiusPx = radiusPx, maxDim = blurMaxDim) }.getOrNull()
    }
  }

  LaunchedEffect(customBitmap, wallpaperScaleMode) {
    val src = customBitmap
    if (src == null || wallpaperScaleMode != WallpaperScaleMode.Fit) {
      ambientFitBitmap = null
      return@LaunchedEffect
    }
    ambientFitBitmap = withContext(Dispatchers.Default) {
      runCatching { blurBitmapFast(src, radiusPx = 12, maxDim = 240) }.getOrNull()
    }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    // 1. Base Dark Background / Wallpaper Canvas
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .then(if (backgroundBackdrop != null) Modifier.layerBackdrop(backgroundBackdrop) else Modifier)
          .background(MaterialTheme.colorScheme.background),
    ) {
      if (isWallpaperActive) {
        val contentScale = if (wallpaperScaleMode == WallpaperScaleMode.Fit) ContentScale.Fit else ContentScale.Crop

        if (activePreset != null && activePreset.gradientColors.isNotEmpty()) {
          // Preset gradients are already smooth; skip GPU blur completely for zero overhead.
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(Brush.linearGradient(activePreset.gradientColors)),
          )
        } else {
          val displayedBitmap = if (quantizedBlur > 0) (blurredBitmap ?: customBitmap) else customBitmap
          Crossfade(
            targetState = displayedBitmap,
            animationSpec = tween(durationMillis = if (reduceMotion || lowEnd) 0 else 280),
            label = "wallpaperCrossfade",
          ) { bmp ->
            if (bmp != null) {
              Box(modifier = Modifier.fillMaxSize()) {
                // Pre-blurred tiny ambient fill in Fit mode avoids black bars with zero live blur shader.
                if (wallpaperScaleMode == WallpaperScaleMode.Fit) {
                  val fitFill = ambientFitBitmap ?: bmp
                  Image(
                    bitmap = fitFill.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                }
                Image(
                  bitmap = bmp.asImageBitmap(),
                  contentDescription = null,
                  contentScale = contentScale,
                  modifier = Modifier.fillMaxSize(),
                )
              }
            }
          }
        }

        // 2. Theme-aware readability scrim overlay (dark scrim in Dark Mode, soft white frosted scrim in Light Mode)
        val rawDim = (1f - wallpaperAlpha.coerceIn(0.1f, 1f)).coerceIn(0f, 0.92f)
        val overlayDim = if (surfaceIsDark) rawDim else rawDim.coerceAtLeast(0.42f)
        if (overlayDim > 0f) {
          val scrimBase = if (surfaceIsDark) Color.Black else Color.White
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(scrimBase.copy(alpha = overlayDim)),
          )
        }
      }
    }

    val baseColorScheme = MaterialTheme.colorScheme
    val wallpaperColorScheme = remember(baseColorScheme, isWallpaperActive, surfaceIsDark) {
      if (isWallpaperActive && surfaceIsDark) {
        baseColorScheme.copy(
          onSurface = Color.White,
          onSurfaceVariant = Color.White.copy(alpha = 0.82f),
          onBackground = Color.White,
          outline = Color.White.copy(alpha = 0.65f),
          outlineVariant = Color.White.copy(alpha = 0.40f),
        )
      } else if (isWallpaperActive) {
        val ink = Color(0xFF111318)
        baseColorScheme.copy(
          onSurface = ink,
          onSurfaceVariant = ink.copy(alpha = 0.78f),
          onBackground = ink,
          outline = ink.copy(alpha = 0.35f),
          outlineVariant = ink.copy(alpha = 0.22f),
        )
      } else {
        baseColorScheme
      }
    }

    CompositionLocalProvider(
      LocalAppWallpaperActive provides isWallpaperActive,
      LocalAppBackgroundBackdrop provides backgroundBackdrop,
      LocalLightTextOnWallpaper provides (isWallpaperActive && surfaceIsDark),
      LocalSurfaceInterfaceStyle provides surfaceInterfaceStyle,
      LocalSurfaceBorderScale provides surfaceBorderStyle.alphaScale,
      LocalSurfaceIsDark provides surfaceIsDark,
      androidx.compose.material3.LocalContentColor provides (
        if (isWallpaperActive) {
          if (surfaceIsDark) Color.White else Color(0xFF111318)
        } else {
          baseColorScheme.onSurface
        }
      ),
    ) {
      MaterialTheme(colorScheme = wallpaperColorScheme) {
        Box(modifier = Modifier.fillMaxSize()) {
          content()
        }
      }
    }
  }
}

@Composable
fun wallpaperAwareBackgroundColor(): Color {
  val isWallpaperActive = LocalAppWallpaperActive.current
  return if (isWallpaperActive) Color.Transparent else MaterialTheme.colorScheme.background
}

private fun blurBitmapFast(
  source: Bitmap,
  radiusPx: Int,
  maxDim: Int,
): Bitmap {
  val srcW = source.width
  val srcH = source.height
  if (srcW <= 2 || srcH <= 2) return source
  val maxSide = maxOf(srcW, srcH)
  val scale = if (maxSide > maxDim) maxDim.toFloat() / maxSide else 1f
  val w = (srcW * scale).roundToInt().coerceAtLeast(2)
  val h = (srcH * scale).roundToInt().coerceAtLeast(2)

  // Draw into a fresh ARGB_8888 canvas so RGB_565 or hardware-backed sources are safe to read.
  val working = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
  Canvas(working).drawBitmap(source, null, android.graphics.Rect(0, 0, w, h), null)

  val radius = radiusPx.coerceIn(1, (minOf(w, h) / 2 - 1).coerceAtLeast(1))
  val pixels = IntArray(w * h)
  val temp = IntArray(w * h)
  working.getPixels(pixels, 0, w, 0, 0, w, h)
  val div = radius * 2 + 1

  // Two separable sliding-window box blur passes approximate a smooth Gaussian in O(W*H).
  repeat(2) {
    // Horizontal pass: pixels -> temp
    for (y in 0 until h) {
      val rowOffset = y * w
      var sumR = 0
      var sumG = 0
      var sumB = 0
      for (dx in -radius..radius) {
        val px = pixels[rowOffset + dx.coerceIn(0, w - 1)]
        sumR += (px shr 16) and 0xFF
        sumG += (px shr 8) and 0xFF
        sumB += px and 0xFF
      }
      for (x in 0 until w) {
        temp[rowOffset + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
        val outPx = pixels[rowOffset + (x - radius).coerceIn(0, w - 1)]
        val inPx = pixels[rowOffset + (x + radius + 1).coerceIn(0, w - 1)]
        sumR += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
        sumG += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
        sumB += (inPx and 0xFF) - (outPx and 0xFF)
      }
    }
    // Vertical pass: temp -> pixels
    for (x in 0 until w) {
      var sumR = 0
      var sumG = 0
      var sumB = 0
      for (dy in -radius..radius) {
        val px = temp[dy.coerceIn(0, h - 1) * w + x]
        sumR += (px shr 16) and 0xFF
        sumG += (px shr 8) and 0xFF
        sumB += px and 0xFF
      }
      for (y in 0 until h) {
        pixels[y * w + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
        val outPx = temp[(y - radius).coerceIn(0, h - 1) * w + x]
        val inPx = temp[(y + radius + 1).coerceIn(0, h - 1) * w + x]
        sumR += ((inPx shr 16) and 0xFF) - ((outPx shr 16) and 0xFF)
        sumG += ((inPx shr 8) and 0xFF) - ((outPx shr 8) and 0xFF)
        sumB += (inPx and 0xFF) - (outPx and 0xFF)
      }
    }
  }

  working.setPixels(pixels, 0, w, 0, 0, w, h)
  val output = working.copy(Bitmap.Config.RGB_565, false)
  if (output != null && output !== working) {
    working.recycle()
    return output
  }
  return working
}

private fun decodeSampledWallpaper(
  context: Context,
  wallpaperUri: String,
  maxDimensionPx: Int,
): Bitmap? {
  val uri = Uri.parse(wallpaperUri)
  val isFile = uri.scheme == "file" || uri.scheme.isNullOrBlank()
  val filePath = uri.path ?: wallpaperUri

  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  if (isFile) {
    BitmapFactory.decodeFile(filePath, bounds)
  } else {
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    }
  }
  if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

  var sampleSize = 1
  val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
  while (maxSide / sampleSize > maxDimensionPx) {
    sampleSize *= 2
  }
  val decodeOptions = BitmapFactory.Options().apply {
    inSampleSize = sampleSize
    // Opaque full-screen wallpaper never needs alpha; RGB_565 cuts GPU/RAM footprint in half.
    inPreferredConfig = Bitmap.Config.RGB_565
  }
  return if (isFile) {
    BitmapFactory.decodeFile(filePath, decodeOptions)
  } else {
    context.contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, decodeOptions)
    }
  }
}

suspend fun saveWallpaperCopy(
  context: Context,
  sourceUri: String,
): String = withContext(Dispatchers.IO) {
  if (sourceUri.isBlank() || sourceUri.startsWith("preset:")) return@withContext sourceUri
  runCatching {
    val src = Uri.parse(sourceUri)
    val wallpaperDir = File(context.filesDir, "wallpapers").apply { mkdirs() }
    val destFile = File(wallpaperDir, "app_wallpaper_${System.currentTimeMillis()}.jpg")

    context.contentResolver.openInputStream(src)?.use { input ->
      FileOutputStream(destFile).use { output ->
        input.copyTo(output)
      }
    }
    Uri.fromFile(destFile).toString()
  }.getOrDefault(sourceUri)
}
