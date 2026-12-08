/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.data.youtube

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.TimeZone
import java.util.UUID
import java.util.zip.CRC32
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

data class RecognizedMusicTrack(
  val title: String,
  val artist: String,
  val coverArtUrl: String = "",
  val album: String = "",
  val releaseYear: String = "",
  val shazamUrl: String = "",
)

sealed interface MusicRecognitionResult {
  data class Matched(val track: RecognizedMusicTrack) : MusicRecognitionResult

  data object NoMatch : MusicRecognitionResult

  data class Error(val message: String) : MusicRecognitionResult
}

/**
 * Captures 16 kHz mono PCM audio from the microphone and runs progressive Shazam acoustic
 * fingerprinting in pure Kotlin without requiring native NDK builds or external API keys.
 */
class YouTubeMusicRecognizer(
  private val httpClient: OkHttpClient,
) {
  private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

  @SuppressLint("MissingPermission")
  suspend fun recordAudioProgressive(
    maxDurationMs: Long = 10_000L,
    checkpointIntervalMs: Long = 3_200L,
    onAmplitude: (elapsedMs: Long, level: Float) -> Unit,
    onCheckpoint: suspend (samples: ShortArray, elapsedMs: Long, isFinal: Boolean) -> Boolean,
  ) {
    val sampleRate = ShazamSignatureGenerator.SAMPLE_RATE_HZ
    val minBufferBytes =
      AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      ).coerceAtLeast(4096)
    val bufferBytes = max(minBufferBytes, sampleRate * 2 / 4)

    val audioRecord =
      createAudioRecord(sampleRate, bufferBytes)
        ?: error("Unable to open microphone for music recognition")

    val chunkShorts = ShortArray(1024)
    val maxSamples = ((maxDurationMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate * 3)
    val recorded = ArrayList<Short>(maxSamples)
    var nextCheckpointMs = checkpointIntervalMs
    val startedAtMs = System.currentTimeMillis()

    try {
      audioRecord.startRecording()
      if (audioRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
        error("Microphone failed to start recording")
      }
      while (coroutineContext.isActive) {
        val readCount = audioRecord.read(chunkShorts, 0, chunkShorts.size)
        if (readCount > 0) {
          var sumSq = 0.0
          val remaining = maxSamples - recorded.size
          val count = minOf(readCount, remaining)
          for (i in 0 until count) {
            val s = chunkShorts[i]
            recorded.add(s)
            val norm = s / 32768.0
            sumSq += norm * norm
          }
          val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
          val level = (rms * 4.5f).coerceIn(0f, 1f)
          val elapsedMs = (recorded.size * 1000L) / sampleRate
          val wallElapsedMs = System.currentTimeMillis() - startedAtMs
          onAmplitude(max(elapsedMs, wallElapsedMs), level)

          val reachedMax = recorded.size >= maxSamples || wallElapsedMs >= maxDurationMs
          if (reachedMax || (elapsedMs >= nextCheckpointMs && recorded.size >= sampleRate * 3)) {
            val snapshot = ShortArray(recorded.size) { recorded[it] }
            val matched = onCheckpoint(snapshot, elapsedMs, reachedMax)
            if (matched || reachedMax) break
            nextCheckpointMs = elapsedMs + checkpointIntervalMs
          }
        } else if (readCount < 0) {
          error("Microphone read error ($readCount)")
        }
      }
    } finally {
      runCatching { audioRecord.stop() }
      runCatching { audioRecord.release() }
    }
  }

  @SuppressLint("MissingPermission")
  private fun createAudioRecord(
    sampleRate: Int,
    bufferBytes: Int,
  ): AudioRecord? {
    val sources =
      listOf(
        MediaRecorder.AudioSource.VOICE_RECOGNITION,
        MediaRecorder.AudioSource.MIC,
        MediaRecorder.AudioSource.DEFAULT,
      )
    for (source in sources) {
      val candidate =
        runCatching {
          AudioRecord(
            source,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes,
          )
        }.getOrNull()
      if (candidate != null) {
        if (candidate.state == AudioRecord.STATE_INITIALIZED) {
          return candidate
        }
        runCatching { candidate.release() }
      }
    }
    return null
  }

  suspend fun recognizeSample(samples: ShortArray): MusicRecognitionResult =
    withContext(Dispatchers.Default) {
      val durationMs = (samples.size * 1000L) / ShazamSignatureGenerator.SAMPLE_RATE_HZ
      if (samples.size < ShazamSignatureGenerator.SAMPLE_RATE_HZ * 2) {
        return@withContext MusicRecognitionResult.NoMatch
      }
      val signatureUri = ShazamSignatureGenerator.generateSignatureUri(samples)
      withContext(Dispatchers.IO) {
        queryShazamDiscovery(signatureUri = signatureUri, sampleMs = durationMs)
      }
    }

  private fun queryShazamDiscovery(
    signatureUri: String,
    sampleMs: Long,
  ): MusicRecognitionResult {
    val nowMs = System.currentTimeMillis()
    val payload =
      ShazamDiscoveryRequest(
        timezone = TimeZone.getDefault().id.ifBlank { "UTC" },
        signature =
          ShazamSignaturePayload(
            uri = signatureUri,
            samplems = sampleMs,
            timestamp = nowMs / 1000L,
          ),
        timestamp = nowMs / 1000L,
      )
    val uuid1 = UUID.randomUUID().toString().uppercase()
    val uuid2 = UUID.randomUUID().toString()
    val url =
      "https://amp.shazam.com/discovery/v5/en/US/web/-/tag/$uuid1/$uuid2" +
        "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"
    val requestBody = json.encodeToString(payload).toRequestBody("application/json; charset=utf-8".toMediaType())
    val request =
      Request
        .Builder()
        .url(url)
        .header("User-Agent", WEB_USER_AGENT)
        .header("Content-Language", "en_US")
        .post(requestBody)
        .build()

    return try {
      httpClient.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
          val msg =
            if (response.code == 429) {
              "Recognition rate limit reached. Please wait a moment and try again."
            } else {
              "Music recognition request failed (HTTP ${response.code})"
            }
          return MusicRecognitionResult.Error(msg)
        }
        val body = response.body.string()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
          ?: return MusicRecognitionResult.NoMatch
        parseDiscoveryResponse(root)
      }
    } catch (cancel: CancellationException) {
      throw cancel
    } catch (e: Exception) {
      MusicRecognitionResult.Error(e.message ?: "Unable to connect for music recognition")
    }
  }

  private fun parseDiscoveryResponse(root: JsonObject): MusicRecognitionResult {
    val matches = root["matches"] as? JsonArray
    if (matches.isNullOrEmpty()) return MusicRecognitionResult.NoMatch
    val trackObj = root["track"] as? JsonObject ?: return MusicRecognitionResult.NoMatch
    val title = trackObj["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    val artist = trackObj["subtitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
    if (title.isBlank()) return MusicRecognitionResult.NoMatch

    val images = trackObj["images"] as? JsonObject
    val coverArt =
      images?.get("coverarthq")?.jsonPrimitive?.contentOrNull
        ?: images?.get("coverart")?.jsonPrimitive?.contentOrNull
        ?: trackObj["share"]?.jsonObject?.get("image")?.jsonPrimitive?.contentOrNull
        ?: ""
    var album = ""
    var releaseYear = ""
    val sections = trackObj["sections"] as? JsonArray
    sections?.forEach { sectionElem ->
      val sec = sectionElem as? JsonObject ?: return@forEach
      val metadata = sec["metadata"] as? JsonArray ?: return@forEach
      metadata.forEach { metaElem ->
        val metaObj = metaElem as? JsonObject ?: return@forEach
        val key = metaObj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val value = metaObj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (key.equals("Album", ignoreCase = true) && album.isBlank()) album = value
        if (key.equals("Released", ignoreCase = true) && releaseYear.isBlank()) releaseYear = value
      }
    }
    val shazamUrl = trackObj["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
    return MusicRecognitionResult.Matched(
      RecognizedMusicTrack(
        title = title,
        artist = artist,
        coverArtUrl = coverArt,
        album = album,
        releaseYear = releaseYear,
        shazamUrl = shazamUrl,
      ),
    )
  }

  @Serializable
  private data class ShazamSignaturePayload(
    val uri: String,
    val samplems: Long,
    val timestamp: Long,
  )

  @Serializable
  private data class ShazamGeolocationPayload(
    val altitude: Double = 250.0,
    val latitude: Double = 28.6139,
    val longitude: Double = 77.2090,
  )

  @Serializable
  private data class ShazamDiscoveryRequest(
    val geolocation: ShazamGeolocationPayload = ShazamGeolocationPayload(),
    val signature: ShazamSignaturePayload,
    val timestamp: Long,
    val timezone: String,
  )

  companion object {
    private const val WEB_USER_AGENT =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Safari/537.36"
  }
}

/**
 * Pure-Kotlin implementation of Shazam's 16 kHz STFT spectral-peak fingerprinting algorithm and
 * little-endian binary signature serialization (`data:audio/vnd.shazam.sig;base64,...`).
 */
internal class ShazamSignatureGenerator private constructor(
  private val numberSamples: Int,
) {
  private val ringBufferOfSamples = ShortArray(FFT_SIZE)
  private var ringBufferIndex = 0
  private val reorderedRe = FloatArray(FFT_SIZE)
  private val reorderedIm = FloatArray(FFT_SIZE)
  private val fftOutputs = Array(256) { FloatArray(NUM_BINS) }
  private var fftOutputsIndex = 0
  private val spreadFftOutputs = Array(256) { FloatArray(NUM_BINS) }
  private val spreadCopy = FloatArray(NUM_BINS)
  private var spreadFftOutputsIndex = 0
  private var numSpreadFftsDone = 0
  private val frequencyBandPeaks = Array(4) { ArrayList<FrequencyPeak>(64) }

  private data class FrequencyPeak(
    val fftPassNumber: Int,
    val peakMagnitude: Int,
    val correctedBin: Int,
  )

  private fun process(samples: ShortArray) {
    val chunkCount = samples.size / HOP_SIZE
    var offset = 0
    repeat(chunkCount) {
      doFft(samples, offset)
      doPeakSpreading()
      numSpreadFftsDone++
      if (numSpreadFftsDone >= 46) {
        doPeakRecognition()
      }
      offset += HOP_SIZE
    }
  }

  private fun doFft(
    samples: ShortArray,
    offset: Int,
  ) {
    for (i in 0 until HOP_SIZE) {
      ringBufferOfSamples[ringBufferIndex + i] = samples[offset + i]
    }
    ringBufferIndex = (ringBufferIndex + HOP_SIZE) and (FFT_SIZE - 1)

    for (i in 0 until FFT_SIZE) {
      reorderedRe[i] = ringBufferOfSamples[(i + ringBufferIndex) and (FFT_SIZE - 1)].toFloat() * HANNING_WINDOW[i]
      reorderedIm[i] = 0f
    }

    radix2Fft(reorderedRe, reorderedIm)

    val out = fftOutputs[fftOutputsIndex]
    val normFactor = (1 shl 17).toFloat()
    for (bin in 0 until NUM_BINS) {
      val re = reorderedRe[bin]
      val im = reorderedIm[bin]
      val mag = (re * re + im * im) / normFactor
      out[bin] = if (mag > 1e-10f) mag else 1e-10f
    }
    fftOutputsIndex = (fftOutputsIndex + 1) and 255
  }

  private fun doPeakSpreading() {
    val realFft = fftOutputs[(fftOutputsIndex - 1) and 255]
    val spread = spreadFftOutputs[spreadFftOutputsIndex]
    System.arraycopy(realFft, 0, spread, 0, NUM_BINS)

    for (pos in 0..1022) {
      spread[pos] = max(spread[pos], max(spread[pos + 1], spread[pos + 2]))
    }

    System.arraycopy(spread, 0, spreadCopy, 0, NUM_BINS)
    val offsets = intArrayOf(1, 3, 6)
    for (formerOffset in offsets) {
      val former = spreadFftOutputs[(spreadFftOutputsIndex - formerOffset) and 255]
      for (pos in 0 until NUM_BINS) {
        if (spreadCopy[pos] > former[pos]) {
          former[pos] = spreadCopy[pos]
        }
      }
    }
    spreadFftOutputsIndex = (spreadFftOutputsIndex + 1) and 255
  }

  private fun doPeakRecognition() {
    val fftMinus46 = fftOutputs[(fftOutputsIndex - 46) and 255]
    val fftMinus49 = spreadFftOutputs[(spreadFftOutputsIndex - 49) and 255]
    val freqNeighborOffsets = intArrayOf(-10, -7, -4, -3, 1, 2, 5, 8)
    val timeNeighborOffsets = intArrayOf(-53, -45, 165, 172, 179, 186, 193, 200, 214, 221, 228, 235, 242, 249)

    for (bin in 10..1014) {
      val center = fftMinus46[bin]
      if (center < 1f / 64f || center < fftMinus49[bin - 1]) continue

      var maxFreqNeighbor = 0f
      for (off in freqNeighborOffsets) {
        val candidate = fftMinus49[bin + off]
        if (candidate > maxFreqNeighbor) maxFreqNeighbor = candidate
      }
      if (center <= maxFreqNeighbor) continue

      var maxTimeNeighbor = maxFreqNeighbor
      for (tOff in timeNeighborOffsets) {
        val candidate = spreadFftOutputs[(spreadFftOutputsIndex + tOff) and 255][bin - 1]
        if (candidate > maxTimeNeighbor) maxTimeNeighbor = candidate
      }
      if (center <= maxTimeNeighbor) continue

      val fftPassNumber = numSpreadFftsDone - 46
      val peakMag = max(ln(center), 1f / 64f) * 1477.3f + 6144.0f
      val peakBefore = max(ln(fftMinus46[bin - 1]), 1f / 64f) * 1477.3f + 6144.0f
      val peakAfter = max(ln(fftMinus46[bin + 1]), 1f / 64f) * 1477.3f + 6144.0f

      val peakVar1 = peakMag * 2f - peakBefore - peakAfter
      if (peakVar1 <= 0f) continue
      val peakVar2 = (peakAfter - peakBefore) * 32f / peakVar1
      val correctedBin = (bin * 64 + peakVar2.toInt()).coerceIn(0, 65535)
      val freqHz = (correctedBin.toFloat() * (16000.0f / 2.0f / 1024.0f / 64.0f)).toInt()

      val bandIdx =
        when (freqHz) {
          in 250..519 -> 0
          in 520..1449 -> 1
          in 1450..3499 -> 2
          in 3500..5500 -> 3
          else -> continue
        }

      frequencyBandPeaks[bandIdx].add(
        FrequencyPeak(
          fftPassNumber = fftPassNumber,
          peakMagnitude = peakMag.toInt().coerceIn(0, 65535),
          correctedBin = correctedBin,
        ),
      )
    }
  }

  private fun encodeToBinary(): ByteArray {
    val body = ByteArrayOutputStream(2048)

    fun writeU32Le(out: ByteArrayOutputStream, value: Int) {
      out.write(value and 0xFF)
      out.write((value ushr 8) and 0xFF)
      out.write((value ushr 16) and 0xFF)
      out.write((value ushr 24) and 0xFF)
    }

    fun writeU16Le(out: ByteArrayOutputStream, value: Int) {
      out.write(value and 0xFF)
      out.write((value ushr 8) and 0xFF)
    }

    // 48-byte RawSignatureHeader
    writeU32Le(body, 0xcafe2580.toInt()) // magic1
    writeU32Le(body, 0) // crc32 placeholder
    writeU32Le(body, 0) // sizeMinusHeader placeholder
    writeU32Le(body, 0x94119c00.toInt()) // magic2
    writeU32Le(body, 0) // void1
    writeU32Le(body, 0)
    writeU32Le(body, 0)
    writeU32Le(body, 3 shl 27) // 16000 Hz sample rate ID
    writeU32Le(body, 0) // void2
    writeU32Le(body, 0)
    writeU32Le(body, numberSamples + (SAMPLE_RATE_HZ * 0.24f).toInt())
    writeU32Le(body, (15 shl 19) + 0x40000)

    // 8-byte chunk header
    writeU32Le(body, 0x40000000)
    writeU32Le(body, 0) // sizeMinusHeader placeholder

    for (bandIdx in 0..3) {
      val peaks = frequencyBandPeaks[bandIdx]
      if (peaks.isEmpty()) continue
      val peaksOut = ByteArrayOutputStream(peaks.size * 6)
      var lastPass = 0
      for (peak in peaks) {
        val delta = peak.fftPassNumber - lastPass
        if (delta >= 255) {
          peaksOut.write(0xFF)
          writeU32Le(peaksOut, peak.fftPassNumber)
          lastPass = peak.fftPassNumber
        }
        peaksOut.write((peak.fftPassNumber - lastPass) and 0xFF)
        writeU16Le(peaksOut, peak.peakMagnitude)
        writeU16Le(peaksOut, peak.correctedBin)
        lastPass = peak.fftPassNumber
      }
      val peaksBytes = peaksOut.toByteArray()
      writeU32Le(body, 0x60030040 + bandIdx)
      writeU32Le(body, peaksBytes.size)
      body.write(peaksBytes)
      val pad = (4 - (peaksBytes.size % 4)) % 4
      repeat(pad) { body.write(0) }
    }

    val bytes = body.toByteArray()
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val sizeMinusHeader = bytes.size - 48
    buf.putInt(8, sizeMinusHeader)
    buf.putInt(48 + 4, sizeMinusHeader)

    val crc = CRC32()
    crc.update(bytes, 8, bytes.size - 8)
    buf.putInt(4, crc.value.toInt())
    return bytes
  }

  companion object {
    const val SAMPLE_RATE_HZ = 16_000
    private const val FFT_SIZE = 2048
    private const val HOP_SIZE = 128
    private const val NUM_BINS = FFT_SIZE / 2 + 1
    private const val DATA_URI_PREFIX = "data:audio/vnd.shazam.sig;base64,"

    private val HANNING_WINDOW =
      FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * (i + 1) / (FFT_SIZE + 1)))).toFloat()
      }

    // Precomputed bit-reversal & twiddle tables for 2048-point radix-2 FFT
    private val BIT_REV =
      IntArray(FFT_SIZE) { i ->
        var x = i
        var rev = 0
        repeat(11) {
          rev = (rev shl 1) or (x and 1)
          x = x ushr 1
        }
        rev
      }

    private val COS_TABLE =
      FloatArray(FFT_SIZE / 2) { k -> cos(-2.0 * PI * k / FFT_SIZE).toFloat() }
    private val SIN_TABLE =
      FloatArray(FFT_SIZE / 2) { k -> sin(-2.0 * PI * k / FFT_SIZE).toFloat() }

    private fun radix2Fft(
      re: FloatArray,
      im: FloatArray,
    ) {
      for (i in 0 until FFT_SIZE) {
        val j = BIT_REV[i]
        if (i < j) {
          val tr = re[i]
          re[i] = re[j]
          re[j] = tr
          val ti = im[i]
          im[i] = im[j]
          im[j] = ti
        }
      }

      var halfSize = 1
      var stepShift = 10 // FFT_SIZE / (2 * halfSize) = 1024 >> level
      while (halfSize < FFT_SIZE) {
        val blockSize = halfSize shl 1
        var start = 0
        while (start < FFT_SIZE) {
          var k = 0
          for (i in start until start + halfSize) {
            val twIdx = k shl stepShift
            val wRe = COS_TABLE[twIdx]
            val wIm = SIN_TABLE[twIdx]
            val j = i + halfSize
            val tRe = re[j] * wRe - im[j] * wIm
            val tIm = re[j] * wIm + im[j] * wRe
            re[j] = re[i] - tRe
            im[j] = im[i] - tIm
            re[i] += tRe
            im[i] += tIm
            k++
          }
          start += blockSize
        }
        halfSize = blockSize
        stepShift--
      }
    }

    fun generateSignatureUri(samples: ShortArray): String {
      val gen = ShazamSignatureGenerator(samples.size)
      gen.process(samples)
      val encoded = Base64.encodeToString(gen.encodeToBinary(), Base64.NO_WRAP)
      return DATA_URI_PREFIX + encoded
    }
  }
}
