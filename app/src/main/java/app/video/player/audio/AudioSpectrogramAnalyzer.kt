package app.video.player.audio

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class AudioAnalysisResult(
  val sourceLabel: String,
  val sampleRateHz: Int,
  val pcmFormat: String,
  val channels: Int,
  val durationMs: Long,
  val samplePeakDbfs: Float,
  val rmsLevelDbfs: Float,
  val peakToRmsDb: Float,
  val samplesAtFullScale: Long,
  val decodedSamples: Long,
  val channelSpectrograms: List<Bitmap>,
)

object AudioSpectrogramAnalyzer {
  private const val FFT_SIZE = 1024
  private const val HALF_FFT = FFT_SIZE / 2
  private const val SPEC_WIDTH = 480
  private const val SPEC_HEIGHT = 220

  private val hannWindow = FloatArray(FFT_SIZE) { i ->
    (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
  }

  private val bitReversed = IntArray(FFT_SIZE) { i ->
    var x = i
    var r = 0
    repeat(10) {
      r = (r shl 1) or (x and 1)
      x = x ushr 1
    }
    r
  }

  private val cosTable = FloatArray(HALF_FFT) { k -> cos(-2.0 * PI * k / FFT_SIZE).toFloat() }
  private val sinTable = FloatArray(HALF_FFT) { k -> sin(-2.0 * PI * k / FFT_SIZE).toFloat() }

  private val rowBinStart = IntArray(SPEC_HEIGHT) { row -> (row * HALF_FFT) / SPEC_HEIGHT }
  private val rowBinEnd = IntArray(SPEC_HEIGHT) { row ->
    min(HALF_FFT, max(rowBinStart[row] + 1, ((row + 1) * HALF_FFT) / SPEC_HEIGHT))
  }

  fun isSupportedUri(uriOrPath: String?): Boolean {
    if (uriOrPath.isNullOrBlank()) return false
    val lower = uriOrPath.lowercase()
    return !lower.startsWith("http://") &&
      !lower.startsWith("https://") &&
      !lower.startsWith("rtsp://") &&
      !lower.startsWith("rtmp://")
  }

  suspend fun analyze(
    context: Context,
    uriOrPath: String,
    sourceLabel: String = uriOrPath.substringAfterLast('/'),
  ): Result<AudioAnalysisResult> = withContext(Dispatchers.Default) {
    runCatching {
      val extractor = MediaExtractor()
      var codec: MediaCodec? = null
      try {
        setExtractorSource(context, extractor, uriOrPath)
        var audioTrackIndex = -1
        var inputFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
          val fmt = extractor.getTrackFormat(i)
          val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
          if (mime.startsWith("audio/")) {
            audioTrackIndex = i
            inputFormat = fmt
            break
          }
        }
        require(audioTrackIndex >= 0 && inputFormat != null) { "No audio track found in media" }
        extractor.selectTrack(audioTrackIndex)

        val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: error("Missing audio MIME type")
        var sampleRate = inputFormat.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, 48_000)
        var channels = inputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 8)
        val durationUs = inputFormat.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)
        var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

        codec = MediaCodec.createDecoderByType(mime).apply {
          configure(inputFormat, null, null, 0)
          start()
        }

        val estimatedTotalFrames =
          if (durationUs > 0L) ((durationUs / 1_000_000.0) * sampleRate).toLong().coerceAtLeast(FFT_SIZE.toLong())
          else (sampleRate * 180L)
        val framesPerCol = max(FFT_SIZE, (estimatedTotalFrames / SPEC_WIDTH).toInt())

        // Per-channel spectrogram accumulators: dynamic list of columns, each column is SPEC_HEIGHT floats (-95..0 dB)
        val channelColumns = Array(channels) { mutableListOf<FloatArray>() }
        val channelBuffers = Array(channels) { FloatArray(FFT_SIZE) }
        val channelBufPos = IntArray(channels)
        val channelFramesSinceCol = IntArray(channels)
        var currentCols = Array(channels) { FloatArray(SPEC_HEIGHT) { -96f } }

        val fftReal = FloatArray(FFT_SIZE)
        val fftImag = FloatArray(FFT_SIZE)

        var maxAbsSample = 0.0
        var sumSquares = 0.0
        var fullScaleCount = 0L
        var totalDecodedSamples = 0L

        val bufferInfo = MediaCodec.BufferInfo()
        var sawInputEos = false
        var sawOutputEos = false

        while (!sawOutputEos) {
          coroutineContext.ensureActive()
          if (!sawInputEos) {
            val inIdx = codec.dequeueInputBuffer(10_000)
            if (inIdx >= 0) {
              val inBuf = codec.getInputBuffer(inIdx)
              if (inBuf == null) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                continue
              }
              val sampleSize = extractor.readSampleData(inBuf, 0)
              if (sampleSize < 0) {
                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                sawInputEos = true
              } else {
                val pts = extractor.sampleTime
                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                extractor.advance()
              }
            }
          }

          val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
          when {
            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              val outFmt = codec.outputFormat
              sampleRate = outFmt.getIntegerOrDefault(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
              val newCh = outFmt.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceIn(1, 8)
              pcmEncoding = outFmt.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
              if (newCh != channels) {
                channels = newCh
              }
            }
            outIdx >= 0 -> {
              val outBuf = codec.getOutputBuffer(outIdx)
              if (outBuf != null && bufferInfo.size > 0) {
                outBuf.position(bufferInfo.offset)
                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                outBuf.order(ByteOrder.LITTLE_ENDIAN)

                if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                  val floatBuf = outBuf.asFloatBuffer()
                  val count = floatBuf.remaining()
                  var i = 0
                  while (i + channels <= count) {
                    for (ch in 0 until channels) {
                      val sample = floatBuf.get(i + ch).coerceIn(-1f, 1f)
                      val absS = abs(sample).toDouble()
                      if (absS > maxAbsSample) maxAbsSample = absS
                      if (absS >= 0.9999) fullScaleCount++
                      sumSquares += sample * sample
                      totalDecodedSamples++

                      if (ch < channelBuffers.size) {
                        channelBuffers[ch][channelBufPos[ch]++] = sample
                        channelFramesSinceCol[ch]++
                        if (channelBufPos[ch] == FFT_SIZE) {
                          accumulateFftColumn(channelBuffers[ch], fftReal, fftImag, currentCols[ch])
                          channelBufPos[ch] = 0
                        }
                        if (channelFramesSinceCol[ch] >= framesPerCol) {
                          channelColumns[ch].add(currentCols[ch])
                          currentCols[ch] = FloatArray(SPEC_HEIGHT) { -96f }
                          channelFramesSinceCol[ch] = 0
                        }
                      }
                    }
                    i += channels
                  }
                } else {
                  val shortBuf = outBuf.asShortBuffer()
                  val count = shortBuf.remaining()
                  var i = 0
                  while (i + channels <= count) {
                    for (ch in 0 until channels) {
                      val raw = shortBuf.get(i + ch).toInt()
                      val norm = raw / 32768f
                      val absRaw = abs(raw)
                      val absNorm = absRaw / 32768.0
                      if (absNorm > maxAbsSample) maxAbsSample = absNorm
                      if (absRaw >= 32767) fullScaleCount++
                      sumSquares += norm * norm
                      totalDecodedSamples++

                      if (ch < channelBuffers.size) {
                        channelBuffers[ch][channelBufPos[ch]++] = norm
                        channelFramesSinceCol[ch]++
                        if (channelBufPos[ch] == FFT_SIZE) {
                          accumulateFftColumn(channelBuffers[ch], fftReal, fftImag, currentCols[ch])
                          channelBufPos[ch] = 0
                        }
                        if (channelFramesSinceCol[ch] >= framesPerCol) {
                          channelColumns[ch].add(currentCols[ch])
                          currentCols[ch] = FloatArray(SPEC_HEIGHT) { -96f }
                          channelFramesSinceCol[ch] = 0
                        }
                      }
                    }
                    i += channels
                  }
                }
              }
              codec.releaseOutputBuffer(outIdx, false)
              if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                sawOutputEos = true
              }
            }
          }
        }

        for (ch in 0 until min(channels, channelColumns.size)) {
          if (channelFramesSinceCol[ch] > 0 && channelColumns[ch].size < SPEC_WIDTH) {
            channelColumns[ch].add(currentCols[ch])
          }
        }

        val samplePeakDb = if (maxAbsSample > 1e-9) (20.0 * log10(maxAbsSample)).toFloat() else -96f
        val rms = if (totalDecodedSamples > 0) sqrt(sumSquares / totalDecodedSamples) else 0.0
        val rmsDb = if (rms > 1e-9) (20.0 * log10(rms)).toFloat() else -96f
        val peakToRms = max(0f, samplePeakDb - rmsDb)
        val actualDurationMs =
          if (durationUs > 0L) durationUs / 1000L
          else if (sampleRate > 0 && channels > 0) ((totalDecodedSamples / channels) * 1000L) / sampleRate
          else 0L

        val bitmaps = (0 until min(channels, 2)).map { ch ->
          renderSpectrogramBitmap(channelColumns[ch])
        }

        AudioAnalysisResult(
          sourceLabel = sourceLabel,
          sampleRateHz = sampleRate,
          pcmFormat = if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) "32-bit float PCM" else "16-bit PCM",
          channels = channels,
          durationMs = actualDurationMs,
          samplePeakDbfs = samplePeakDb,
          rmsLevelDbfs = rmsDb,
          peakToRmsDb = peakToRms,
          samplesAtFullScale = fullScaleCount,
          decodedSamples = totalDecodedSamples,
          channelSpectrograms = bitmaps,
        )
      } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
      }
    }
  }

  fun saveSpectrogramBitmap(context: Context, bitmap: Bitmap, fileNameBase: String): Result<String> = runCatching {
    val safeName = fileNameBase.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "spectrogram" }
    val fileName = "${safeName}_${System.currentTimeMillis()}.png"
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/HorizonPlayer")
        put(MediaStore.Images.Media.IS_PENDING, 1)
      }
      val resolver = context.contentResolver
      val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Unable to create MediaStore entry")
      resolver.openOutputStream(uri)?.use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      } ?: error("Unable to write image")
      values.clear()
      values.put(MediaStore.Images.Media.IS_PENDING, 0)
      resolver.update(uri, values, null, null)
      "Pictures/HorizonPlayer/$fileName"
    } else {
      @Suppress("DEPRECATION")
      val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "HorizonPlayer")
      if (!dir.exists()) dir.mkdirs()
      val outFile = File(dir, fileName)
      FileOutputStream(outFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
      }
      outFile.absolutePath
    }
  }

  private fun accumulateFftColumn(
    samples: FloatArray,
    real: FloatArray,
    imag: FloatArray,
    outBins: FloatArray,
  ) {
    for (i in 0 until FFT_SIZE) {
      real[i] = samples[i] * hannWindow[i]
      imag[i] = 0f
    }
    fftInPlace(real, imag)

    val normFactor = FFT_SIZE * 0.5f
    for (row in 0 until SPEC_HEIGHT) {
      val binStart = rowBinStart[row]
      val binEnd = rowBinEnd[row]
      var peakMagSq = 0f
      for (b in binStart until binEnd) {
        val re = real[b]
        val im = imag[b]
        val magSq = re * re + im * im
        if (magSq > peakMagSq) peakMagSq = magSq
      }
      val peakMag = sqrt(peakMagSq) / normFactor
      val db = if (peakMag > 1e-5f) (20f * (ln(peakMag) / ln(10f))).coerceIn(-96f, 0f) else -96f
      if (db > outBins[row]) outBins[row] = db
    }
  }

  private fun fftInPlace(real: FloatArray, imag: FloatArray) {
    for (i in 0 until FFT_SIZE) {
      val j = bitReversed[i]
      if (i < j) {
        val tr = real[i]; real[i] = real[j]; real[j] = tr
        val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
      }
    }
    var len = 2
    var step = HALF_FFT
    while (len <= FFT_SIZE) {
      val half = len shr 1
      var i = 0
      while (i < FFT_SIZE) {
        var twIdx = 0
        for (k in 0 until half) {
          val wRe = cosTable[twIdx]
          val wIm = sinTable[twIdx]
          val uRe = real[i + k]
          val uIm = imag[i + k]
          val vRe = real[i + k + half] * wRe - imag[i + k + half] * wIm
          val vIm = real[i + k + half] * wIm + imag[i + k + half] * wRe
          real[i + k] = uRe + vRe
          imag[i + k] = uIm + vIm
          real[i + k + half] = uRe - vRe
          imag[i + k + half] = uIm - vIm
          twIdx += step
        }
        i += len
      }
      len = len shl 1
      step = step shr 1
    }
  }

  private fun renderSpectrogramBitmap(columns: List<FloatArray>): Bitmap {
    val width = SPEC_WIDTH
    val height = SPEC_HEIGHT
    val pixels = IntArray(width * height)
    val colCount = columns.size
    for (x in 0 until width) {
      val srcCol = if (colCount > 0) columns[((x.toFloat() / width) * colCount).toInt().coerceIn(0, colCount - 1)] else null
      for (y in 0 until height) {
        val row = height - 1 - y
        val db = srcCol?.get(row) ?: -96f
        val norm = ((db + 90f) / 90f).coerceIn(0f, 1f)
        pixels[y * width + x] = dbToPurpleColor(norm)
      }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
  }

  private fun dbToPurpleColor(t: Float): Int {
    // Deep obsidian -> rich violet -> bright lavender/white
    return when {
      t < 0.25f -> {
        val k = t / 0.25f
        Color.rgb((14 + 34 * k).toInt(), (12 + 10 * k).toInt(), (20 + 44 * k).toInt())
      }
      t < 0.6f -> {
        val k = (t - 0.25f) / 0.35f
        Color.rgb((48 + 90 * k).toInt(), (22 + 54 * k).toInt(), (64 + 128 * k).toInt())
      }
      t < 0.88f -> {
        val k = (t - 0.6f) / 0.28f
        Color.rgb((138 + 80 * k).toInt(), (76 + 104 * k).toInt(), (192 + 54 * k).toInt())
      }
      else -> {
        val k = (t - 0.88f) / 0.12f
        Color.rgb((218 + 37 * k).toInt(), (180 + 70 * k).toInt(), (246 + 9 * k).toInt())
      }
    }
  }

  private fun setExtractorSource(context: Context, extractor: MediaExtractor, uriOrPath: String) {
    val parsed = Uri.parse(uriOrPath)
    when (parsed.scheme?.lowercase()) {
      "content" -> extractor.setDataSource(context, parsed, null)
      "file" -> extractor.setDataSource(parsed.path ?: uriOrPath)
      null, "" -> extractor.setDataSource(uriOrPath)
      else -> error("Audio analysis is only available for local files")
    }
  }

  private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(default) else default

  private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long =
    if (containsKey(key)) runCatching { getLong(key) }.getOrDefault(default) else default
}
