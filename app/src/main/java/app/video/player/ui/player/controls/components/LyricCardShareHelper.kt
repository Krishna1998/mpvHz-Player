/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.player.controls.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object LyricCardShareHelper {
  suspend fun shareLyricCard(
    context: Context,
    title: String,
    artist: String,
    lyricLines: List<String>,
  ) {
    val file =
      withContext(Dispatchers.IO) {
        val bitmap = renderCardBitmap(title = title, artist = artist, lyricLines = lyricLines)
        val outFile = File(context.cacheDir, "lyric_card_share.png")
        FileOutputStream(outFile).use { stream ->
          bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
        }
        bitmap.recycle()
        outFile
      }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "$title — $artist")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    context.startActivity(Intent.createChooser(shareIntent, "Share Lyric Card"))
  }

  private fun renderCardBitmap(
    title: String,
    artist: String,
    lyricLines: List<String>,
  ): Bitmap {
    val width = 1080
    val height = 1080
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader =
          LinearGradient(
            0f,
            0f,
            width.toFloat(),
            height.toFloat(),
            intArrayOf(
              Color.rgb(22, 24, 38),
              Color.rgb(38, 28, 66),
              Color.rgb(18, 42, 62),
            ),
            null,
            Shader.TileMode.CLAMP,
          )
      }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val cardRect = RectF(64f, 64f, width - 64f, height - 64f)
    val cardPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(64, 255, 255, 255)
      }
    canvas.drawRoundRect(cardRect, 44f, 44f, cardPaint)

    val quotePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(140, 180, 215, 255)
        textSize = 96f
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
      }
    canvas.drawText("“", 112f, 195f, quotePaint)

    val bodyText =
      lyricLines
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .take(5)
        .joinToString("\n\n")
        .ifBlank { title }

    val lyricPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = if (bodyText.length > 140) 44f else 54f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val textWidth = width - 224
    val layout =
      StaticLayout.Builder
        .obtain(bodyText, 0, bodyText.length, lyricPaint, textWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(10f, 1.15f)
        .build()

    canvas.save()
    val lyricTop = ((height - 260f - layout.height) / 2f).coerceAtLeast(220f)
    canvas.translate(112f, lyricTop)
    layout.draw(canvas)
    canvas.restore()

    val dividerPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(80, 255, 255, 255)
        strokeWidth = 2f
      }
    canvas.drawLine(112f, height - 220f, width - 112f, height - 220f, dividerPaint)

    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 38f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
      }
    val artistPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(200, 220, 230, 245)
        textSize = 30f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
      }
    val badgePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(160, 180, 215, 255)
        textSize = 26f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.RIGHT
      }

    canvas.drawText(title.take(36), 112f, height - 155f, titlePaint)
    if (artist.isNotBlank()) {
      canvas.drawText(artist.take(44), 112f, height - 112f, artistPaint)
    }
    canvas.drawText("mpvHz Player", width - 112f, height - 112f, badgePaint)

    return bitmap
  }
}
