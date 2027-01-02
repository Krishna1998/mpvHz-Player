/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.download

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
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
  private const val TAG = "SimpleMkvMuxer"
  private const val TIMECODE_SCALE_NS = 1_000_000L // 1 ms ticks
  private const val MAX_CLUSTER_DURATION_MS = 30_000L
  private const val MIN_KEYFRAME_CLUSTER_GAP_MS = 500L

  /**
   * Muxes split video and audio tracks preferring Android's native [MediaMuxer]
   * (`.mp4` for H.264/HEVC/AV1 + AAC, `.webm` for VP8/VP9 + Opus/Vorbis), and falling back
   * to pure-Kotlin Matroska (`.mkv`) for unsupported codec pairs or muxer failures.
   *
   * Returns `(outputFile, extension)` on success.
   */
  fun muxPreferred(
    videoFile: File,
    audioFile: File,
    workDir: File,
    baseTempName: String = "muxed_output",
  ): Pair<File, String> {
    val vMime = probeTrackMime(videoFile, "video/").orEmpty().lowercase()
    val aMime = probeTrackMime(audioFile, "audio/").orEmpty().lowercase()

    val isMp4Pair = isMp4CompatibleVideo(vMime) && isMp4CompatibleAudio(aMime)
    val isWebmPair = isWebmCompatibleVideo(vMime) && isWebmCompatibleAudio(aMime)

    if (isMp4Pair || isWebmPair) {
      val ext = if (isWebmPair) "webm" else "mp4"
      val format =
        if (isWebmPair) MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM else MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
      val nativeOut = File(workDir, "$baseTempName.$ext")
      if (nativeOut.exists()) nativeOut.delete()
      val nativeResult = runCatching { muxWithMediaMuxer(videoFile, audioFile, nativeOut, format) }
      if (nativeResult.isSuccess && nativeOut.isFile && nativeOut.length() > 0L) {
        return nativeOut to ext
      }
      Log.w(TAG, "Native MediaMuxer failed for $vMime + $aMime; falling back to MKV: ${nativeResult.exceptionOrNull()?.message}")
      runCatching { if (nativeOut.exists()) nativeOut.delete() }
    }

    val mkvOut = File(workDir, "$baseTempName.mkv")
    if (mkvOut.exists()) mkvOut.delete()
    try {
      mux(videoFile, audioFile, mkvOut)
    } catch (t: Throwable) {
      runCatching { if (mkvOut.exists()) mkvOut.delete() }
      throw t
    }
    return mkvOut to "mkv"
  }

  private fun probeTrackMime(
    file: File,
    mimePrefix: String,
  ): String? {
    val extractor = MediaExtractor()
    return try {
      extractor.setDataSource(file.absolutePath)
      val idx = findTrackIndex(extractor, mimePrefix) ?: return null
      extractor.getTrackFormat(idx).getString(MediaFormat.KEY_MIME)
    } catch (_: Throwable) {
      null
    } finally {
      runCatching { extractor.release() }
    }
  }

  private fun isMp4CompatibleVideo(mime: String): Boolean =
    mime.contains("avc") ||
      mime.contains("hevc") ||
      mime.contains("mp4v") ||
      mime.contains("av01") ||
      mime.contains("3gpp")

  private fun isMp4CompatibleAudio(mime: String): Boolean =
    mime.contains("mp4a") || mime.contains("aac")

  private fun isWebmCompatibleVideo(mime: String): Boolean =
    mime.contains("vp8") || mime.contains("vp9")

  private fun isWebmCompatibleAudio(mime: String): Boolean =
    mime.contains("opus") || mime.contains("vorbis")

  private fun muxWithMediaMuxer(
    videoFile: File,
    audioFile: File,
    outFile: File,
    outputFormat: Int,
  ) {
    val vExtractor = MediaExtractor()
    val aExtractor = MediaExtractor()
    val muxer = MediaMuxer(outFile.absolutePath, outputFormat)
    var started = false
    try {
      vExtractor.setDataSource(videoFile.absolutePath)
      aExtractor.setDataSource(audioFile.absolutePath)

      val vTrackSrc = findTrackIndex(vExtractor, "video/") ?: error("No video track found")
      val aTrackSrc = findTrackIndex(aExtractor, "audio/") ?: error("No audio track found")
      vExtractor.selectTrack(vTrackSrc)
      aExtractor.selectTrack(aTrackSrc)

      val vFormat = vExtractor.getTrackFormat(vTrackSrc)
      val aFormat = aExtractor.getTrackFormat(aTrackSrc)
      if (outputFormat == MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4 && vFormat.containsKey(MediaFormat.KEY_ROTATION)) {
        runCatching { muxer.setOrientationHint(vFormat.getInteger(MediaFormat.KEY_ROTATION)) }
      }

      val vTrackOut = muxer.addTrack(vFormat)
      val aTrackOut = muxer.addTrack(aFormat)
      muxer.start()
      started = true

      val vBufSize =
        if (vFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
          vFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(2 * 1024 * 1024)
        } else {
          2 * 1024 * 1024
        }
      val aBufSize =
        if (aFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
          aFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(512 * 1024)
        } else {
          512 * 1024
        }
      val vBuf = ByteBuffer.allocateDirect(vBufSize)
      val aBuf = ByteBuffer.allocateDirect(aBufSize)
      val info = MediaCodec.BufferInfo()

      var vTimeUs = vExtractor.sampleTime
      var aTimeUs = aExtractor.sampleTime
      var vSize = vExtractor.readSampleData(vBuf, 0)
      var aSize = aExtractor.readSampleData(aBuf, 0)
      var wroteAny = false

      while (vSize >= 0 || aSize >= 0) {
        val pickVideo = vSize >= 0 && (aSize < 0 || vTimeUs <= aTimeUs)
        if (pickVideo) {
          vBuf.position(0)
          vBuf.limit(vSize)
          info.offset = 0
          info.size = vSize
          info.presentationTimeUs = vTimeUs.coerceAtLeast(0L)
          info.flags = toBufferFlags(vExtractor.sampleFlags)
          muxer.writeSampleData(vTrackOut, vBuf, info)
          wroteAny = true

          vBuf.clear()
          vExtractor.advance()
          vTimeUs = vExtractor.sampleTime
          vSize = vExtractor.readSampleData(vBuf, 0)
        } else {
          aBuf.position(0)
          aBuf.limit(aSize)
          info.offset = 0
          info.size = aSize
          info.presentationTimeUs = aTimeUs.coerceAtLeast(0L)
          info.flags = toBufferFlags(aExtractor.sampleFlags)
          muxer.writeSampleData(aTrackOut, aBuf, info)
          wroteAny = true

          aBuf.clear()
          aExtractor.advance()
          aTimeUs = aExtractor.sampleTime
          aSize = aExtractor.readSampleData(aBuf, 0)
        }
      }
      if (!wroteAny) error("No media samples extracted for native mux")
      muxer.stop()
      started = false
    } finally {
      if (started) runCatching { muxer.stop() }
      runCatching { muxer.release() }
      runCatching { vExtractor.release() }
      runCatching { aExtractor.release() }
    }
  }

  private fun toBufferFlags(sampleFlags: Int): Int {
    var flags = 0
    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
      flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
    }
    if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) {
      flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
    }
    return flags
  }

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

      val aCodecPrivate = extractAudioCodecPrivate(aMime, aFormat, sampleRate.toInt(), channels)
      val needsLengthPrefix = vCodecId == "V_MPEG4/ISO/AVC" || vCodecId == "V_MPEGH/ISO/HEVC"

      val vBufSize =
        if (vFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
          vFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(2 * 1024 * 1024)
        } else {
          2 * 1024 * 1024
        }
      val aBufSize =
        if (aFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
          aFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE).coerceAtLeast(512 * 1024)
        } else {
          512 * 1024
        }
      val vBuf = ByteBuffer.allocateDirect(vBufSize)
      val aBuf = ByteBuffer.allocateDirect(aBufSize)
      var vTmp = ByteArray(64 * 1024)
      var aTmp = ByteArray(32 * 1024)
      val nalOut = ExposedByteArrayOutputStream(64 * 1024)

      var vTimeUs = vExtractor.sampleTime
      var aTimeUs = aExtractor.sampleTime
      var vSize = vExtractor.readSampleData(vBuf, 0)
      var aSize = aExtractor.readSampleData(aBuf, 0)

      val firstVideoSample =
        if (needsLengthPrefix && vSize > 0) {
          if (vTmp.size < vSize) vTmp = ByteArray(vSize)
          vBuf.position(0)
          vBuf.limit(vSize)
          vBuf.get(vTmp, 0, vSize)
          vTmp to vSize
        } else {
          null
        }
      val vCodecPrivate = extractVideoCodecPrivate(vMime, vFormat, firstVideoSample)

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
        val clusterBuf = ByteArrayOutputStream(256 * 1024)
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
            if (needsLengthPrefix && convertAnnexBToLengthPrefixed(vTmp, vSize, nalOut)) {
              writeSimpleBlock(
                clusterBuf,
                trackNumber = 1,
                relMs = relMs,
                isKeyframe = isKey,
                data = nalOut.rawBuffer(),
                length = nalOut.size(),
              )
            } else {
              writeSimpleBlock(clusterBuf, trackNumber = 1, relMs = relMs, isKeyframe = isKey, data = vTmp, length = vSize)
            }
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
    firstVideoSample: Pair<ByteArray, Int>? = null,
  ): ByteArray? {
    // VP9/VP8/AV1 are self-describing in Matroska.
    if (mime.contains("vp9") || mime.contains("vp8") || mime.contains("av01") || mime.contains("av1")) {
      return null
    }
    val csd0 = readCsdBytes(format, "csd-0")
    val csd1 = readCsdBytes(format, "csd-1")
    val csd2 = readCsdBytes(format, "csd-2")
    val csdList = listOfNotNull(csd0, csd1, csd2).filter { it.isNotEmpty() }

    if (mime.contains("avc")) {
      if (csd0 != null && csd0.size >= 7 && csd0[0].toInt() == 1 && csd1 == null && !hasAnnexBStartCode(csd0, csd0.size)) {
        return csd0
      }
      val fromCsd = buildAvcDecoderConfig(csdList)
      if (fromCsd != null) return fromCsd
      if (firstVideoSample != null && firstVideoSample.second > 0) {
        return buildAvcDecoderConfig(listOf(firstVideoSample.first.copyOf(firstVideoSample.second)))
      }
      return null
    }

    if (mime.contains("hevc")) {
      if (csd0 != null && csd0.size >= 23 && csd0[0].toInt() == 1 && csd1 == null && !hasAnnexBStartCode(csd0, csd0.size)) {
        return csd0
      }
      val fromCsd = buildHevcDecoderConfig(csdList)
      if (fromCsd != null) return fromCsd
      if (firstVideoSample != null && firstVideoSample.second > 0) {
        return buildHevcDecoderConfig(listOf(firstVideoSample.first.copyOf(firstVideoSample.second)))
      }
      return null
    }

    return csd0
  }

  private fun buildAvcDecoderConfig(buffers: List<ByteArray>): ByteArray? {
    val spsList = ArrayList<ByteArray>(2)
    val ppsList = ArrayList<ByteArray>(2)
    for (buf in buffers) {
      val nals =
        if (hasAnnexBStartCode(buf, buf.size)) {
          splitAnnexBNals(buf, buf.size, trimTrailingZeros = true)
        } else {
          listOf(buf)
        }
      for (nal in nals) {
        if (nal.isEmpty()) continue
        when (nal[0].toInt() and 0x1F) {
          7 -> spsList.add(nal)
          8 -> ppsList.add(nal)
        }
      }
    }
    if (spsList.isEmpty() || ppsList.isEmpty()) return null
    val sps0 = spsList[0]
    if (sps0.size < 4) return null

    val out = ByteArrayOutputStream(32)
    out.write(0x01) // configurationVersion
    out.write(sps0[1].toInt() and 0xFF) // AVCProfileIndication
    out.write(sps0[2].toInt() and 0xFF) // profile_compatibility
    out.write(sps0[3].toInt() and 0xFF) // AVCLevelIndication
    out.write(0xFF) // 6 reserved 1-bits + lengthSizeMinusOne (3 => 4-byte NAL lengths)
    val spsCount = spsList.size.coerceAtMost(31)
    out.write(0xE0 or spsCount)
    for (i in 0 until spsCount) {
      val sps = spsList[i]
      writeUInt16BE(out, sps.size)
      out.write(sps)
    }
    val ppsCount = ppsList.size.coerceAtMost(255)
    out.write(ppsCount)
    for (i in 0 until ppsCount) {
      val pps = ppsList[i]
      writeUInt16BE(out, pps.size)
      out.write(pps)
    }
    return out.toByteArray()
  }

  private fun buildHevcDecoderConfig(buffers: List<ByteArray>): ByteArray? {
    val vpsList = ArrayList<ByteArray>(2)
    val spsList = ArrayList<ByteArray>(2)
    val ppsList = ArrayList<ByteArray>(2)
    for (buf in buffers) {
      val nals =
        if (hasAnnexBStartCode(buf, buf.size)) {
          splitAnnexBNals(buf, buf.size, trimTrailingZeros = true)
        } else {
          listOf(buf)
        }
      for (nal in nals) {
        if (nal.size < 2) continue
        when ((nal[0].toInt() shr 1) and 0x3F) {
          32 -> vpsList.add(nal)
          33 -> spsList.add(nal)
          34 -> ppsList.add(nal)
        }
      }
    }
    if (spsList.isEmpty() || ppsList.isEmpty()) return null
    val spsRbsp = stripEmulationPrevention(spsList[0])
    if (spsRbsp.size < 15) return null

    val numTemporalLayers = ((spsRbsp[2].toInt() shr 1) and 0x07) + 1
    val temporalIdNested = spsRbsp[2].toInt() and 0x01

    val arrays = ArrayList<Pair<Int, List<ByteArray>>>(3)
    if (vpsList.isNotEmpty()) arrays.add(32 to vpsList)
    arrays.add(33 to spsList)
    arrays.add(34 to ppsList)

    val out = ByteArrayOutputStream(64)
    out.write(0x01) // configurationVersion
    // general_profile_tier_level from SPS RBSP bytes [3..14]
    out.write(spsRbsp, 3, 12)
    out.write(0xF0) // reserved(4) + min_spatial_segmentation_idc(hi 4)
    out.write(0x00) // min_spatial_segmentation_idc(lo 8)
    out.write(0xFC) // reserved(6) + parallelismType(2)
    out.write(0xFC) // reserved(6) + chromaFormat(2)
    out.write(0xF8) // reserved(5) + bitDepthLumaMinus8(3)
    out.write(0xF8) // reserved(5) + bitDepthChromaMinus8(3)
    out.write(0x00) // avgFrameRate(hi)
    out.write(0x00) // avgFrameRate(lo)
    out.write(((numTemporalLayers and 0x07) shl 3) or ((temporalIdNested and 0x01) shl 2) or 0x03) // lengthSizeMinusOne = 3 (4-byte)
    out.write(arrays.size)

    for ((nalType, list) in arrays) {
      out.write(0x80 or (nalType and 0x3F)) // array_completeness = 1
      writeUInt16BE(out, list.size)
      for (nal in list) {
        writeUInt16BE(out, nal.size)
        out.write(nal)
      }
    }
    return out.toByteArray()
  }

  private fun stripEmulationPrevention(nal: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(nal.size)
    var zeroCount = 0
    for (b in nal) {
      val v = b.toInt() and 0xFF
      if (zeroCount >= 2 && v == 0x03) {
        zeroCount = 0
        continue
      }
      out.write(v)
      zeroCount = if (v == 0x00) zeroCount + 1 else 0
    }
    return out.toByteArray()
  }

  private fun hasAnnexBStartCode(
    data: ByteArray,
    length: Int,
  ): Boolean {
    if (length >= 4 && data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 0.toByte() && data[3] == 1.toByte()) {
      return true
    }
    if (length >= 3 && data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 1.toByte()) {
      return true
    }
    // Some streams prepend leading zero padding before the first start code.
    var i = 0
    while (i < minOf(length - 3, 16) && data[i] == 0.toByte()) {
      if (data[i + 1] == 0.toByte() && data[i + 2] == 1.toByte()) return true
      i++
    }
    return false
  }

  private fun findStartCode(
    data: ByteArray,
    from: Int,
    length: Int,
  ): Long {
    var i = from
    while (i + 2 < length) {
      if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
        if (i + 3 < length && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
          return (i.toLong() shl 4) or 4L
        }
        if (data[i + 2] == 1.toByte()) {
          return (i.toLong() shl 4) or 3L
        }
      }
      i++
    }
    return -1L
  }

  private fun splitAnnexBNals(
    data: ByteArray,
    length: Int,
    trimTrailingZeros: Boolean,
  ): List<ByteArray> {
    val result = ArrayList<ByteArray>(4)
    var sc = findStartCode(data, 0, length)
    while (sc >= 0L) {
      val scPos = (sc ushr 4).toInt()
      val scLen = (sc and 0x0FL).toInt()
      val nalStart = scPos + scLen
      val nextSc = findStartCode(data, nalStart, length)
      var nalEnd = if (nextSc >= 0L) (nextSc ushr 4).toInt() else length
      if (trimTrailingZeros) {
        while (nalEnd > nalStart && data[nalEnd - 1] == 0.toByte()) {
          nalEnd--
        }
      }
      if (nalEnd > nalStart) {
        result.add(data.copyOfRange(nalStart, nalEnd))
      }
      sc = nextSc
    }
    return result
  }

  private fun isValidLengthPrefixed(
    data: ByteArray,
    length: Int,
  ): Boolean {
    if (length < 5) return false
    if (data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 0.toByte() && data[3] == 1.toByte()) {
      return false
    }
    var offset = 0
    var count = 0
    while (offset + 4 <= length) {
      val nalLen =
        ((data[offset].toInt() and 0xFF) shl 24) or
          ((data[offset + 1].toInt() and 0xFF) shl 16) or
          ((data[offset + 2].toInt() and 0xFF) shl 8) or
          (data[offset + 3].toInt() and 0xFF)
      if (nalLen <= 0 || nalLen > length - offset - 4) return false
      offset += 4 + nalLen
      count++
    }
    return count > 0 && offset == length
  }

  private fun convertAnnexBToLengthPrefixed(
    data: ByteArray,
    length: Int,
    out: ExposedByteArrayOutputStream,
  ): Boolean {
    if (!hasAnnexBStartCode(data, length) || isValidLengthPrefixed(data, length)) return false
    var sc = findStartCode(data, 0, length)
    if (sc < 0L) return false
    out.reset()
    while (sc >= 0L) {
      val scPos = (sc ushr 4).toInt()
      val scLen = (sc and 0x0FL).toInt()
      val nalStart = scPos + scLen
      val nextSc = findStartCode(data, nalStart, length)
      val nalEnd = if (nextSc >= 0L) (nextSc ushr 4).toInt() else length
      val nalLen = nalEnd - nalStart
      if (nalLen > 0) {
        writeUInt32BE(out, nalLen)
        out.write(data, nalStart, nalLen)
      }
      sc = nextSc
    }
    return out.size() > 0
  }

  private fun writeUInt16BE(
    out: OutputStream,
    value: Int,
  ) {
    out.write((value shr 8) and 0xFF)
    out.write(value and 0xFF)
  }

  private fun writeUInt32BE(
    out: OutputStream,
    value: Int,
  ) {
    out.write((value shr 24) and 0xFF)
    out.write((value shr 16) and 0xFF)
    out.write((value shr 8) and 0xFF)
    out.write(value and 0xFF)
  }

  private class ExposedByteArrayOutputStream(
    initialSize: Int,
  ) : ByteArrayOutputStream(initialSize) {
    fun rawBuffer(): ByteArray = buf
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
