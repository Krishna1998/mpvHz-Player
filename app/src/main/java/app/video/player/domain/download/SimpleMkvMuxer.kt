/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lightweight, zero-dependency pure-Kotlin Matroska (`.mkv`) muxer built on top of Android's
 * [MediaExtractor]. Handles codec combinations that Android's stock [android.media.MediaMuxer]
 * rejects (most notably Instagram/Facebook DASH `VP9 + AAC` and `AV1 + AAC`) losslessly with
 * zero re-encoding.
 */
internal object SimpleMkvMuxer {
  private const val TIMECODE_SCALE_NS = 1_000_000L // 1 ms ticks
  private const val MAX_CLUSTER_DURATION_MS = 30_000L
  private const val MIN_KEYFRAME_CLUSTER_GAP_MS = 500L

  fun mux(
    videoFile: File,
    audioFile: File,
    outFile: File,
  ) {
    val vExtractor = MediaExtractor()
    val aExtractor = MediaExtractor()
    try {
      vExtractor.setDataSource(videoFile.absolutePath)
      aExtractor.setDataSource(audioFile.absolutePath)

      val vTrackIdx = findTrackIndex(vExtractor, "video/") ?: error("No video track found")
      val aTrackIdx = findTrackIndex(aExtractor, "audio/") ?: error("No audio track found")
      vExtractor.selectTrack(vTrackIdx)
      aExtractor.selectTrack(aTrackIdx)

      val vFormat = vExtractor.getTrackFormat(vTrackIdx)
      val aFormat = aExtractor.getTrackFormat(aTrackIdx)

      val vMime = vFormat.getString(MediaFormat.KEY_MIME).orEmpty().lowercase()
      val aMime = aFormat.getString(MediaFormat.KEY_MIME).orEmpty().lowercase()

      val vCodecId = mapVideoCodecId(vMime) ?: error("Unsupported MKV video codec: $vMime")
      val aCodecId = mapAudioCodecId(aMime) ?: error("Unsupported MKV audio codec: $aMime")

      val width = if (vFormat.containsKey(MediaFormat.KEY_WIDTH)) vFormat.getInteger(MediaFormat.KEY_WIDTH) else 0
      val height = if (vFormat.containsKey(MediaFormat.KEY_HEIGHT)) vFormat.getInteger(MediaFormat.KEY_HEIGHT) else 0
      val sampleRate =
        if (aFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
          aFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).toDouble()
        } else {
          44_100.0
        }
      val channels =
        if (aFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
          aFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        } else {
          2
        }

      val vDurationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else 0L
      val aDurationUs = if (aFormat.containsKey(MediaFormat.KEY_DURATION)) aFormat.getLong(MediaFormat.KEY_DURATION) else 0L
      val durationMs = maxOf(vDurationUs, aDurationUs) / 1000.0

      val vCodecPrivate = extractVideoCodecPrivate(vMime, vFormat)
      val aCodecPrivate = extractAudioCodecPrivate(aMime, aFormat, sampleRate.toInt(), channels)

      val vBufSize =
        if (vFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
          vFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(512 * 1024)
        } else {
          2 * 1024 * 1024
        }
      val aBufSize =
        if (aFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
          aFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(128 * 1024)
        } else {
          512 * 1024
        }
      val vBuf = ByteBuffer.allocateDirect(vBufSize)
      val aBuf = ByteBuffer.allocateDirect(aBufSize)
      var vTmp = ByteArray(64 * 1024)
      var aTmp = ByteArray(32 * 1024)

      BufferedOutputStream(FileOutputStream(outFile), 128 * 1024).use { out ->
        // 1. EBML Header
        writeElement(out, byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte()), buildEbmlHeader())

        // 2. Segment (unknown length for single-pass streaming mux)
        out.write(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67))
        out.write(byteArrayOf(0x01, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte()))

        // 3. Segment Info
        writeElement(out, byteArrayOf(0x15, 0x49, 0xA9.toByte(), 0x66), buildSegmentInfo(durationMs))

        // 4. Tracks
        writeElement(
          out,
          byteArrayOf(0x16, 0x54, 0xAE.toByte(), 0x6B),
          buildTracks(
            vCodecId = vCodecId,
            width = width,
            height = height,
            vCodecPrivate = vCodecPrivate,
            aCodecId = aCodecId,
            sampleRate = sampleRate,
            channels = channels,
            aCodecPrivate = aCodecPrivate,
          ),
        )

        // 5. Interleaved Clusters of SimpleBlocks
        var clusterBuf = ByteArrayOutputStream(256 * 1024)
        var clusterStartMs = -1L
        var wroteAnySample = false

        fun flushCluster() {
          if (clusterStartMs < 0L || clusterBuf.size() == 0) return
          val content = ByteArrayOutputStream(clusterBuf.size() + 16)
          writeElement(content, byteArrayOf(0xE7.toByte()), encodeUInt(clusterStartMs))
          content.write(clusterBuf.toByteArray())
          writeElement(out, byteArrayOf(0x1F, 0x43, 0xB6.toByte(), 0x75), content.toByteArray())
          clusterBuf.reset()
          clusterStartMs = -1L
        }

        var vTimeUs = vExtractor.sampleTime
        var aTimeUs = aExtractor.sampleTime
        var vSize = vExtractor.readSampleData(vBuf, 0)
        var aSize = aExtractor.readSampleData(aBuf, 0)

        while (vSize >= 0 || aSize >= 0) {
          val pickVideo = vSize >= 0 && (aSize < 0 || vTimeUs <= aTimeUs)
          if (pickVideo) {
            val ptsMs = (vTimeUs.coerceAtLeast(0L)) / 1000L
            val isKey = (vExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0
            val shouldSplit =
              clusterStartMs < 0L ||
                ptsMs - clusterStartMs >= MAX_CLUSTER_DURATION_MS ||
                (isKey && ptsMs - clusterStartMs >= MIN_KEYFRAME_CLUSTER_GAP_MS)
            if (shouldSplit) {
              flushCluster()
              clusterStartMs = ptsMs
            }
            if (vTmp.size < vSize) vTmp = ByteArray(vSize)
            vBuf.position(0)
            vBuf.limit(vSize)
            vBuf.get(vTmp, 0, vSize)
            val relMs = (ptsMs - clusterStartMs).coerceIn(-32768L, 32767L).toInt()
            writeSimpleBlock(clusterBuf, trackNumber = 1, relMs = relMs, isKeyframe = isKey, data = vTmp, length = vSize)
            wroteAnySample = true

            vBuf.clear()
            vExtractor.advance()
            vTimeUs = vExtractor.sampleTime
            vSize = vExtractor.readSampleData(vBuf, 0)
          } else {
            val ptsMs = (aTimeUs.coerceAtLeast(0L)) / 1000L
            if (clusterStartMs < 0L || ptsMs - clusterStartMs >= MAX_CLUSTER_DURATION_MS) {
              flushCluster()
              clusterStartMs = ptsMs
            }
            if (aTmp.size < aSize) aTmp = ByteArray(aSize)
            aBuf.position(0)
            aBuf.limit(aSize)
            aBuf.get(aTmp, 0, aSize)
            val relMs = (ptsMs - clusterStartMs).coerceIn(-32768L, 32767L).toInt()
            writeSimpleBlock(clusterBuf, trackNumber = 2, relMs = relMs, isKeyframe = true, data = aTmp, length = aSize)
            wroteAnySample = true

            aBuf.clear()
            aExtractor.advance()
            aTimeUs = aExtractor.sampleTime
            aSize = aExtractor.readSampleData(aBuf, 0)
          }
        }
        flushCluster()
        if (!wroteAnySample) error("No media samples extracted for MKV mux")
      }
    } finally {
      runCatching { vExtractor.release() }
      runCatching { aExtractor.release() }
    }
  }

  private fun findTrackIndex(
    extractor: MediaExtractor,
    mimePrefix: String,
  ): Int? =
    (0 until extractor.trackCount).firstOrNull {
      extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith(mimePrefix, true)
    }

  private fun mapVideoCodecId(mime: String): String? =
    when {
      mime.contains("vp9") -> "V_VP9"
      mime.contains("vp8") -> "V_VP8"
      mime.contains("av01") || mime.contains("av1") -> "V_AV1"
      mime.contains("avc") -> "V_MPEG4/ISO/AVC"
      mime.contains("hevc") -> "V_MPEGH/ISO/HEVC"
      else -> null
    }

  private fun mapAudioCodecId(mime: String): String? =
    when {
      mime.contains("mp4a") || mime.contains("aac") -> "A_AAC"
      mime.contains("opus") -> "A_OPUS"
      mime.contains("vorbis") -> "A_VORBIS"
      else -> null
    }

  private fun extractVideoCodecPrivate(
    mime: String,
    format: MediaFormat,
  ): ByteArray? {
    // VP9/VP8/AV1 are self-describing in Matroska; AVC/HEVC use csd-0/csd-1 when present.
    if (mime.contains("vp9") || mime.contains("vp8") || mime.contains("av01") || mime.contains("av1")) {
      return null
    }
    return readCsdBytes(format, "csd-0")
  }

  private fun extractAudioCodecPrivate(
    mime: String,
    format: MediaFormat,
    sampleRate: Int,
    channels: Int,
  ): ByteArray? {
    val csd0 = readCsdBytes(format, "csd-0")
    if (csd0 != null && csd0.isNotEmpty()) return csd0
    if (mime.contains("mp4a") || mime.contains("aac")) {
      // Fallback 2-byte AAC-LC AudioSpecificConfig when csd-0 is absent.
      val freqIndex =
        when (sampleRate) {
          96_000 -> 0
          88_200 -> 1
          64_000 -> 2
          48_000 -> 3
          44_100 -> 4
          32_000 -> 5
          24_000 -> 6
          22_050 -> 7
          16_000 -> 8
          12_000 -> 9
          11_025 -> 10
          8_000 -> 11
          7_350 -> 12
          else -> 4
        }
      val ch = channels.coerceIn(1, 7)
      val b0 = ((2 shl 3) or (freqIndex shr 1)) and 0xFF
      val b1 = (((freqIndex and 1) shl 7) or (ch shl 3)) and 0xFF
      return byteArrayOf(b0.toByte(), b1.toByte())
    }
    return null
  }

  private fun readCsdBytes(
    format: MediaFormat,
    key: String,
  ): ByteArray? {
    if (!format.containsKey(key)) return null
    val buf = format.getByteBuffer(key)?.duplicate() ?: return null
    val bytes = ByteArray(buf.remaining())
    buf.get(bytes)
    return bytes
  }

  private fun buildEbmlHeader(): ByteArray {
    val out = ByteArrayOutputStream()
    writeElement(out, byteArrayOf(0x42, 0x86.toByte()), encodeUInt(1)) // EBMLVersion
    writeElement(out, byteArrayOf(0x42, 0xF7.toByte()), encodeUInt(1)) // EBMLReadVersion
    writeElement(out, byteArrayOf(0x42, 0xF2.toByte()), encodeUInt(4)) // EBMLMaxIDLength
    writeElement(out, byteArrayOf(0x42, 0xF3.toByte()), encodeUInt(8)) // EBMLMaxSizeLength
    writeElement(out, byteArrayOf(0x42, 0x82.toByte()), "matroska".toByteArray(Charsets.US_ASCII)) // DocType
    writeElement(out, byteArrayOf(0x42, 0x87.toByte()), encodeUInt(4)) // DocTypeVersion
    writeElement(out, byteArrayOf(0x42, 0x85.toByte()), encodeUInt(2)) // DocTypeReadVersion
    return out.toByteArray()
  }

  private fun buildSegmentInfo(durationMs: Double): ByteArray {
    val out = ByteArrayOutputStream()
    writeElement(out, byteArrayOf(0x2A, 0xD7.toByte(), 0xB1.toByte()), encodeUInt(TIMECODE_SCALE_NS))
    if (durationMs > 0.0) {
      writeElement(out, byteArrayOf(0x44, 0x89.toByte()), encodeDouble(durationMs))
    }
    val app = "HorizonPlayer".toByteArray(Charsets.UTF_8)
    writeElement(out, byteArrayOf(0x4D, 0x80.toByte()), app) // MuxingApp
    writeElement(out, byteArrayOf(0x57, 0x41.toByte()), app) // WritingApp
    return out.toByteArray()
  }

  private fun buildTracks(
    vCodecId: String,
    width: Int,
    height: Int,
    vCodecPrivate: ByteArray?,
    aCodecId: String,
    sampleRate: Double,
    channels: Int,
    aCodecPrivate: ByteArray?,
  ): ByteArray {
    val out = ByteArrayOutputStream()

    // Track 1: Video
    val vTrack = ByteArrayOutputStream()
    writeElement(vTrack, byteArrayOf(0xD7.toByte()), encodeUInt(1)) // TrackNumber
    writeElement(vTrack, byteArrayOf(0x73, 0xC5.toByte()), encodeUInt(1)) // TrackUID
    writeElement(vTrack, byteArrayOf(0x83.toByte()), encodeUInt(1)) // TrackType = video
    writeElement(vTrack, byteArrayOf(0x9C.toByte()), encodeUInt(0)) // FlagLacing = 0
    writeElement(vTrack, byteArrayOf(0x86.toByte()), vCodecId.toByteArray(Charsets.US_ASCII))
    if (vCodecPrivate != null && vCodecPrivate.isNotEmpty()) {
      writeElement(vTrack, byteArrayOf(0x63, 0xA2.toByte()), vCodecPrivate)
    }
    val videoSettings = ByteArrayOutputStream()
    if (width > 0) writeElement(videoSettings, byteArrayOf(0xB0.toByte()), encodeUInt(width.toLong()))
    if (height > 0) writeElement(videoSettings, byteArrayOf(0xBA.toByte()), encodeUInt(height.toLong()))
    writeElement(vTrack, byteArrayOf(0xE0.toByte()), videoSettings.toByteArray())
    writeElement(out, byteArrayOf(0xAE.toByte()), vTrack.toByteArray())

    // Track 2: Audio
    val aTrack = ByteArrayOutputStream()
    writeElement(aTrack, byteArrayOf(0xD7.toByte()), encodeUInt(2)) // TrackNumber
    writeElement(aTrack, byteArrayOf(0x73, 0xC5.toByte()), encodeUInt(2)) // TrackUID
    writeElement(aTrack, byteArrayOf(0x83.toByte()), encodeUInt(2)) // TrackType = audio
    writeElement(aTrack, byteArrayOf(0x9C.toByte()), encodeUInt(0)) // FlagLacing = 0
    writeElement(aTrack, byteArrayOf(0x86.toByte()), aCodecId.toByteArray(Charsets.US_ASCII))
    if (aCodecPrivate != null && aCodecPrivate.isNotEmpty()) {
      writeElement(aTrack, byteArrayOf(0x63, 0xA2.toByte()), aCodecPrivate)
    }
    val audioSettings = ByteArrayOutputStream()
    writeElement(audioSettings, byteArrayOf(0xB5.toByte()), encodeDouble(sampleRate))
    writeElement(audioSettings, byteArrayOf(0x9F.toByte()), encodeUInt(channels.toLong()))
    writeElement(aTrack, byteArrayOf(0xE1.toByte()), audioSettings.toByteArray())
    writeElement(out, byteArrayOf(0xAE.toByte()), aTrack.toByteArray())

    return out.toByteArray()
  }

  private fun writeSimpleBlock(
    out: ByteArrayOutputStream,
    trackNumber: Int,
    relMs: Int,
    isKeyframe: Boolean,
    data: ByteArray,
    length: Int,
  ) {
    val totalPayload = 4 + length // 1-byte track VINT + 2-byte BE relMs + 1-byte flags + frame
    out.write(0xA3)
    out.write(encodeVintSize(totalPayload.toLong()))
    out.write(0x80 or trackNumber)
    out.write((relMs shr 8) and 0xFF)
    out.write(relMs and 0xFF)
    out.write(if (isKeyframe) 0x80 else 0x00)
    out.write(data, 0, length)
  }

  private fun writeElement(
    out: OutputStream,
    id: ByteArray,
    payload: ByteArray,
  ) {
    out.write(id)
    out.write(encodeVintSize(payload.size.toLong()))
    out.write(payload)
  }

  private fun encodeVintSize(value: Long): ByteArray {
    return when {
      value < 0x7FL -> byteArrayOf((0x80L or value).toByte())
      value < 0x3FFFL -> byteArrayOf(((0x4000L or value) shr 8).toByte(), (value and 0xFF).toByte())
      value < 0x1FFFFFL ->
        byteArrayOf(
          ((0x200000L or value) shr 16).toByte(),
          ((value shr 8) and 0xFF).toByte(),
          (value and 0xFF).toByte(),
        )
      value < 0xFFFFFFFL ->
        byteArrayOf(
          ((0x10000000L or value) shr 24).toByte(),
          ((value shr 16) and 0xFF).toByte(),
          ((value shr 8) and 0xFF).toByte(),
          (value and 0xFF).toByte(),
        )
      else -> {
        val b = ByteArray(8)
        b[0] = (0x01L or ((value shr 56) and 0x00L)).toByte()
        for (i in 1..7) {
          b[i] = ((value shr ((7 - i) * 8)) and 0xFFL).toByte()
        }
        b
      }
    }
  }

  private fun encodeUInt(value: Long): ByteArray {
    val v = value.coerceAtLeast(0L)
    return when {
      v <= 0xFFL -> byteArrayOf(v.toByte())
      v <= 0xFFFFL -> byteArrayOf((v shr 8).toByte(), v.toByte())
      v <= 0xFFFFFFL -> byteArrayOf((v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
      v <= 0xFFFFFFFFL -> byteArrayOf((v shr 24).toByte(), (v shr 16).toByte(), (v shr 8).toByte(), v.toByte())
      else -> ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(v).array()
    }
  }

  private fun encodeDouble(value: Double): ByteArray =
    ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value).array()
}
