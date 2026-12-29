/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.data.youtube

import android.text.Html
import android.util.Log
import android.util.Xml
import app.video.player.data.network.proxy.HttpByteRange
import fi.iki.elonen.NanoHTTPD
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response as OkHttpResponse
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.StringReader
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Localhost loopback HTTP proxy for YouTube googlevideo CDN streams.
 *
 * YouTube's googlevideo CDN returns HTTP 403 to open-ended (`Range: bytes=0-`) or un-ranged GET
 * requests from ffmpeg/libmpv, while accepting bounded chunked range requests
 * (`Range: bytes=start-end`) with HTTP 206. This proxy exposes a local seekable HTTP URL to mpv and
 * transparently translates any full or open-ended range request into bounded 2 MiB upstream chunks.
 */
class YouTubeStreamProxy(
  okHttpClient: OkHttpClient,
) : NanoHTTPD("127.0.0.1", 0) {
  override fun useGzipWhenAccepted(r: Response?): Boolean = false
  companion object {
    private const val TAG = "YouTubeStreamProxy"
    private const val CHUNK_SIZE_BYTES = 1024L * 1024L
    private const val MIN_ADAPTIVE_CHUNK_BYTES = 256L * 1024L
    private const val PROBE_END_BYTE = 65_535L
    private const val MAX_CHUNK_RETRIES = 2
    private const val STREAM_TTL_MS = 6L * 60L * 60L * 1000L
    private const val MAX_REGISTERED_STREAMS = 64
    private const val MAX_HLS_ENTRIES = 8192
    private val HLS_URI_ATTR_REGEX = Regex("""URI="([^"]+)"""")
  }

  private data class HlsEntry(
    val url: String,
    val userAgent: String?,
    val useAuthCookies: Boolean = false,
    val inlinePlaylist: String? = null,
  )

  private data class RegisteredStream(
    val url: String,
    @Volatile var contentLength: Long,
    val userAgent: String?,
    val mimeType: String,
    val useAuthCookies: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val createdSeq: Long = 0L,
    @Volatile var cachedTextBytes: ByteArray? = null,
    @Volatile var firstProbeBytes: ByteArray? = null,
  )

  private class HeadResponse(
    status: Response.IStatus,
    mimeType: String,
    contentLength: Long,
  ) : Response(status, mimeType, ByteArrayInputStream(ByteArray(0)), contentLength)

  private val client =
    okHttpClient
      .newBuilder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .followRedirects(true)
      .followSslRedirects(true)
      .build()

  private val cookieFreeClient =
    client
      .newBuilder()
      .cookieJar(CookieJar.NO_COOKIES)
      .build()

  private fun httpClientFor(useAuthCookies: Boolean): OkHttpClient =
    if (useAuthCookies) client else cookieFreeClient

  private fun hlsCacheKey(
    url: String,
    userAgent: String?,
    useAuthCookies: Boolean,
    inlinePlaylist: String? = null,
  ): String {
    val inlineSuffix = inlinePlaylist?.let { "|inline:${it.hashCode()}" }.orEmpty()
    return "${if (useAuthCookies) '1' else '0'}|${userAgent.orEmpty()}|$url$inlineSuffix"
  }

  private val streamSeq = AtomicLong(0L)
  private val streams = ConcurrentHashMap<String, RegisteredStream>()
  private val hlsLock = Any()
  private val hlsTokenByKey = HashMap<String, String>(256)
  private val hlsByToken =
    object : LinkedHashMap<String, HlsEntry>(256, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HlsEntry>?): Boolean {
        if (size > MAX_HLS_ENTRIES && eldest != null) {
          hlsTokenByKey.remove(
            hlsCacheKey(
              eldest.value.url,
              eldest.value.userAgent,
              eldest.value.useAuthCookies,
              eldest.value.inlinePlaylist,
            ),
          )
          return true
        }
        return false
      }
    }

  private val socketExecutor =
    Executors.newCachedThreadPool { runnable ->
      Thread(runnable, "yt-proxy-worker").apply { isDaemon = true }
    }

  private val prefetchExecutor =
    Executors.newFixedThreadPool(2) { runnable ->
      Thread(runnable, "yt-proxy-prefetch").apply { isDaemon = true }
    }

  init {
    setAsyncRunner(
      object : AsyncRunner {
        private val active = ConcurrentHashMap.newKeySet<ClientHandler>()

        override fun closeAll() {
          active.toList().forEach { runCatching { it.close() } }
          active.clear()
        }

        override fun closed(clientHandler: ClientHandler?) {
          if (clientHandler != null) active.remove(clientHandler)
        }

        override fun exec(code: ClientHandler?) {
          if (code == null) return
          active.add(code)
          socketExecutor.execute {
            try {
              code.run()
            } finally {
              active.remove(code)
            }
          }
        }
      },
    )
  }

  @Volatile
  private var started = false

  fun registerStream(
    url: String,
    contentLength: Long = -1L,
    userAgent: String? = null,
    mimeType: String? = null,
    useAuthCookies: Boolean = false,
  ): String {
    if (streams.size >= MAX_REGISTERED_STREAMS) {
      val cutoff = System.currentTimeMillis() - STREAM_TTL_MS
      streams.entries.removeIf { it.value.createdAtMs < cutoff }
      if (streams.size >= MAX_REGISTERED_STREAMS) {
        val excess = streams.size - MAX_REGISTERED_STREAMS + 1
        streams.entries
          .sortedWith(compareBy({ it.value.createdAtMs }, { it.value.createdSeq }))
          .take(excess)
          .forEach { streams.remove(it.key, it.value) }
      }
    }
    val cleanMime =
      mimeType
        ?.substringBefore(';')
        ?.trim()
        ?.takeIf { it.contains('/') }
        ?: "video/mp4"
    val ext =
      when {
        cleanMime.contains("vtt") -> "vtt"
        cleanMime.contains("webm") -> "webm"
        cleanMime.startsWith("audio/") -> "m4a"
        else -> "mp4"
      }
    val token = UUID.randomUUID().toString().replace("-", "")
    streams[token] =
      RegisteredStream(
        url = url,
        contentLength = contentLength,
        userAgent = userAgent?.takeIf { it.isNotBlank() },
        mimeType = cleanMime,
        useAuthCookies = useAuthCookies,
        createdSeq = streamSeq.incrementAndGet(),
      )
    val port = ensureStarted()
    return "http://127.0.0.1:$port/yt/$token.$ext"
  }

  data class ResolvedYouTubePlaybackUrls(
    val playableUri: String,
    val externalAudioUrl: String?,
    val headers: Map<String, String>,
    val audioTracks: List<YouTubeAudioTrack> = emptyList(),
  )

  fun registerQualityUrls(
    quality: YouTubeQualityOption,
    audioTracks: List<YouTubeAudioTrack> = emptyList(),
  ): ResolvedYouTubePlaybackUrls {
    val proxiedVideoUrl =
      when {
        quality.isHls && quality.videoUrl.startsWith("http", ignoreCase = true) && !quality.videoUrl.startsWith("http://127.0.0.1") ->
          registerHlsUrl(
            url = quality.videoUrl,
            userAgent = quality.userAgent,
            isPlaylistHint = true,
            useAuthCookies = quality.useAuthCookies,
            inlinePlaylist = quality.inlineHlsManifest,
          )
        !quality.isHls && quality.videoUrl.startsWith("http", ignoreCase = true) && !quality.videoUrl.startsWith("http://127.0.0.1") ->
          registerStream(
            url = quality.videoUrl,
            contentLength = quality.videoContentLength,
            userAgent = quality.userAgent,
            mimeType = quality.mimeType ?: if (quality.isAudioOnly) "audio/mp4" else "video/mp4",
            useAuthCookies = quality.useAuthCookies,
          )
        else -> quality.videoUrl
      }
    val proxiedAudioUrl =
      quality.audioUrl
        ?.takeIf { it.isNotBlank() }
        ?.let { audioUrl ->
          if (audioUrl.startsWith("http", ignoreCase = true) && !audioUrl.startsWith("http://127.0.0.1")) {
            registerStream(
              url = audioUrl,
              contentLength = quality.audioContentLength,
              userAgent = quality.userAgent,
              mimeType = quality.audioMimeType ?: "audio/mp4",
              useAuthCookies = quality.useAuthCookies,
            )
          } else {
            audioUrl
          }
        }
    val proxiedTrackCache = HashMap<String, String>()
    if (!quality.audioUrl.isNullOrBlank() && !proxiedAudioUrl.isNullOrBlank()) {
      proxiedTrackCache[quality.audioUrl] = proxiedAudioUrl
    }
    if (quality.isAudioOnly && quality.videoUrl.isNotBlank() && proxiedVideoUrl.isNotBlank()) {
      proxiedTrackCache[quality.videoUrl] = proxiedVideoUrl
    }
    val registeredAudioTracks =
      if (quality.isHls) {
        emptyList()
      } else {
        audioTracks.take(16).map { track ->
          val resolvedTrackUrl =
            proxiedTrackCache[track.url] ?: run {
              val raw = track.url
              val mapped =
                if (raw.startsWith("http", ignoreCase = true) && !raw.startsWith("http://127.0.0.1")) {
                  registerStream(
                    url = raw,
                    contentLength = track.contentLength,
                    userAgent = track.userAgent ?: quality.userAgent,
                    mimeType = track.mimeType ?: "audio/mp4",
                    useAuthCookies = track.useAuthCookies || quality.useAuthCookies,
                  )
                } else {
                  raw
                }
              proxiedTrackCache[raw] = mapped
              mapped
            }
          track.copy(url = resolvedTrackUrl)
        }
      }
    return ResolvedYouTubePlaybackUrls(
      playableUri = proxiedVideoUrl,
      externalAudioUrl = proxiedAudioUrl ?: registeredAudioTracks.firstOrNull()?.url,
      headers = emptyMap(),
      audioTracks = registeredAudioTracks,
    )
  }

  private fun isLikelyHlsSegmentUrl(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".ts") ||
      path.endsWith(".m4s") ||
      path.endsWith(".mp4") ||
      path.endsWith(".m4a") ||
      path.endsWith(".aac") ||
      path.endsWith(".webm") ||
      path.endsWith(".cmfv") ||
      path.endsWith(".cmfa") ||
      path.endsWith(".cmft") ||
      path.contains("/file/seg") ||
      path.contains("/sq/")
  }

  private fun isLikelyHlsPlaylistUrl(url: String): Boolean {
    if (isLikelyHlsSegmentUrl(url)) return false
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".m3u8") ||
      path.endsWith(".m3u") ||
      path.contains("/api/manifest/hls_variant") ||
      path.contains("/api/manifest/hls_playlist")
  }

  private fun registerHlsUrl(
    url: String,
    userAgent: String?,
    isPlaylistHint: Boolean = false,
    useAuthCookies: Boolean = false,
    inlinePlaylist: String? = null,
  ): String {
    val cleanUa = userAgent?.takeIf { it.isNotBlank() }
    val key = hlsCacheKey(url, cleanUa, useAuthCookies, inlinePlaylist)
    val token =
      synchronized(hlsLock) {
        hlsTokenByKey[key]?.takeIf { hlsByToken.containsKey(it) }
          ?: UUID.randomUUID().toString().replace("-", "").also { generated ->
            hlsTokenByKey[key] = generated
            hlsByToken[generated] =
              HlsEntry(
                url = url,
                userAgent = cleanUa,
                useAuthCookies = useAuthCookies,
                inlinePlaylist = inlinePlaylist,
              )
          }
      }
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    val ext =
      when {
        isPlaylistHint -> "m3u8"
        isLikelyHlsSegmentUrl(url) ->
          when {
            path.endsWith(".m4s") || path.endsWith(".mp4") || path.contains(".cmf") -> "mp4"
            path.endsWith(".aac") || path.endsWith(".m4a") -> "aac"
            else -> "ts"
          }
        isLikelyHlsPlaylistUrl(url) -> "m3u8"
        else -> "ts"
      }
    val port = ensureStarted()
    return "http://127.0.0.1:$port/ythls/$token.$ext"
  }

  @Synchronized
  private fun ensureStarted(): Int {
    if (!started) {
      start(SOCKET_READ_TIMEOUT, false)
      started = true
    }
    return listeningPort
  }

  override fun serve(session: IHTTPSession): Response {
    val headOnly = session.method == Method.HEAD
    if (session.method != Method.GET && session.method != Method.HEAD) {
      return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "Method not allowed").apply {
        addHeader("Allow", "GET, HEAD")
        addHeader("Connection", "close")
      }
    }

    if (session.uri.startsWith("/ythls/")) {
      return serveHls(session, headOnly)
    }

    val token =
      session.uri
        .removePrefix("/yt/")
        .substringBefore('/')
        .substringBefore('.')
        .takeIf { it.isNotBlank() }
        ?: return textResponse(Response.Status.NOT_FOUND, "Not found", headOnly)

    val entry =
      streams[token]
        ?: return textResponse(Response.Status.NOT_FOUND, "Stream expired", headOnly)

    return try {
      if (entry.mimeType.startsWith("text/")) {
        return serveTextSubtitle(entry, headOnly)
      }
      val totalLength = resolveContentLength(entry)
      val rangeHeader =
        session.headers["range"]
          ?: session.headers.entries.firstOrNull { it.key.equals("range", ignoreCase = true) }?.value

      val response =
        when {
          totalLength <= 0L -> {
            // Fallback direct pass-through only when upstream exposes neither Content-Range nor Content-Length.
            serveUnboundedFallback(entry, rangeHeader, headOnly)
          }

          rangeHeader != null -> {
            val range =
              HttpByteRange.parse(rangeHeader, totalLength)
                ?: return rangeNotSatisfiable(totalLength)
            if (headOnly) {
              HeadResponse(Response.Status.PARTIAL_CONTENT, entry.mimeType, range.length)
            } else {
              newFixedLengthResponse(
                Response.Status.PARTIAL_CONTENT,
                entry.mimeType,
                BoundedChunkInputStream(entry, range.start, range.endInclusive),
                range.length,
              )
            }.apply {
              addHeader("Accept-Ranges", "bytes")
              addHeader("Content-Range", "bytes ${range.start}-${range.endInclusive}/$totalLength")
            }
          }

          else -> {
            if (headOnly) {
              HeadResponse(Response.Status.OK, entry.mimeType, totalLength)
            } else {
              newFixedLengthResponse(
                Response.Status.OK,
                entry.mimeType,
                BoundedChunkInputStream(entry, 0L, totalLength - 1L),
                totalLength,
              )
            }.apply {
              addHeader("Accept-Ranges", "bytes")
            }
          }
        }

      response.addHeader("Connection", "close")
      response
    } catch (e: Exception) {
      Log.e(TAG, "Proxy request failed (${e::class.java.simpleName}: ${e.message})")
      textResponse(Response.Status.SERVICE_UNAVAILABLE, "Upstream stream failed", headOnly).apply {
        addHeader("Connection", "close")
      }
    }
  }

  private fun serveHls(
    session: IHTTPSession,
    headOnly: Boolean,
  ): Response {
    val token =
      session.uri
        .removePrefix("/ythls/")
        .substringBefore('/')
        .substringBefore('.')
        .takeIf { it.isNotBlank() }
        ?: return textResponse(Response.Status.NOT_FOUND, "Not found", headOnly).apply { addHeader("Connection", "close") }

    val entry =
      synchronized(hlsLock) { hlsByToken[token] }
        ?: return textResponse(Response.Status.NOT_FOUND, "HLS entry expired", headOnly).apply { addHeader("Connection", "close") }

    return try {
      val inlineManifest = entry.inlinePlaylist
      if (inlineManifest != null) {
        val baseUrl = entry.url.toHttpUrlOrNull()
        val rewritten =
          if (baseUrl != null) {
            rewriteHlsPlaylist(inlineManifest, baseUrl, entry.userAgent, entry.useAuthCookies)
          } else {
            inlineManifest
          }
        if (headOnly) {
          val byteLen = rewritten.toByteArray(Charsets.UTF_8).size.toLong()
          return HeadResponse(Response.Status.OK, "application/vnd.apple.mpegurl", byteLen).apply {
            addHeader("Cache-Control", "no-store")
            addHeader("Connection", "close")
          }
        }
        return newFixedLengthResponse(Response.Status.OK, "application/vnd.apple.mpegurl", rewritten).apply {
          addHeader("Cache-Control", "no-store")
          addHeader("Connection", "close")
        }
      }

      val uriLooksPlaylist = session.uri.endsWith(".m3u8", ignoreCase = true)
      val builder = Request.Builder().url(entry.url)
      entry.userAgent?.let { builder.header("User-Agent", it) }
      val rangeHeader =
        if (uriLooksPlaylist) {
          null
        } else {
          session.headers["range"]
            ?: session.headers.entries.firstOrNull { it.key.equals("range", ignoreCase = true) }?.value
        }
      if (!rangeHeader.isNullOrBlank()) builder.header("Range", rangeHeader)
      if (headOnly && !uriLooksPlaylist) builder.head() else builder.get()

      var upstream = httpClientFor(entry.useAuthCookies).newCall(builder.build()).execute()
      if (!upstream.isSuccessful && upstream.code == 403 && !uriLooksPlaylist && !rangeHeader.isNullOrBlank()) {
        val parsedRange = HttpByteRange.parse(rangeHeader, Long.MAX_VALUE / 2L)
        val rangeUrl = parsedRange?.let { withRangeQueryParam(entry.url, it.start, it.endInclusive) }
        if (rangeUrl != null) {
          upstream.close()
          val retryBuilder = Request.Builder().url(rangeUrl)
          entry.userAgent?.let { retryBuilder.header("User-Agent", it) }
          if (headOnly) retryBuilder.head() else retryBuilder.get()
          Log.w(TAG, "HLS segment HTTP 403; retrying with ?range= query param")
          upstream = httpClientFor(entry.useAuthCookies).newCall(retryBuilder.build()).execute()
        }
      }
      if (!upstream.isSuccessful) {
        val code = upstream.code
        val host = upstream.request.url.host
        upstream.close()
        Log.w(TAG, "Upstream HLS HTTP $code from $host (uri=${session.uri})")
        return textResponse(Response.Status.SERVICE_UNAVAILABLE, "Upstream HLS HTTP $code", headOnly).apply {
          addHeader("Connection", "close")
        }
      }

      val contentType = upstream.header("Content-Type")?.substringBefore(';')?.trim().orEmpty()
      val isPlaylist =
        uriLooksPlaylist ||
          contentType.contains("mpegurl", ignoreCase = true) ||
          contentType.contains("m3u8", ignoreCase = true) ||
          upstream.request.url.encodedPath.endsWith(".m3u8", ignoreCase = true)

      if (isPlaylist) {
        val baseUrl = upstream.request.url
        val bodyText = upstream.use { it.body.string() }
        val rewritten = rewriteHlsPlaylist(bodyText, baseUrl, entry.userAgent, entry.useAuthCookies)
        if (headOnly) {
          val byteLen = rewritten.toByteArray(Charsets.UTF_8).size.toLong()
          return HeadResponse(Response.Status.OK, "application/vnd.apple.mpegurl", byteLen).apply {
            addHeader("Cache-Control", "no-store")
            addHeader("Connection", "close")
          }
        }
        return newFixedLengthResponse(Response.Status.OK, "application/vnd.apple.mpegurl", rewritten).apply {
          addHeader("Cache-Control", "no-store")
          addHeader("Connection", "close")
        }
      }

      val status = if (upstream.code == 206) Response.Status.PARTIAL_CONTENT else Response.Status.OK
      val mimeType = contentType.takeIf { it.contains('/') } ?: "video/mp2t"
      val len = upstream.header("Content-Length")?.toLongOrNull() ?: upstream.body.contentLength()
      val response =
        if (headOnly) {
          upstream.close()
          HeadResponse(status, mimeType, len.coerceAtLeast(0L))
        } else {
          val stream =
            object : InputStream() {
              private val inner = upstream.body.byteStream()
              override fun read(): Int = inner.read()
              override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len)
              override fun close() {
                runCatching { inner.close() }
                runCatching { upstream.close() }
              }
            }
          if (len >= 0L) {
            newFixedLengthResponse(status, mimeType, stream, len)
          } else {
            newChunkedResponse(status, mimeType, stream)
          }
        }
      upstream.header("Content-Range")?.let { response.addHeader("Content-Range", it) }
      upstream.header("Accept-Ranges")?.let { response.addHeader("Accept-Ranges", it) }
      response.addHeader("Connection", "close")
      response
    } catch (e: Exception) {
      Log.e(TAG, "HLS proxy request failed (${e::class.java.simpleName}: ${e.message})")
      textResponse(Response.Status.SERVICE_UNAVAILABLE, "Upstream HLS failed", headOnly).apply {
        addHeader("Connection", "close")
      }
    }
  }

  private fun rewriteHlsPlaylist(
    playlistText: String,
    baseUrl: HttpUrl,
    userAgent: String?,
    useAuthCookies: Boolean,
  ): String {
    val out = StringBuilder(playlistText.length + 256)
    var expectingVariantPlaylistUrl = false
    playlistText.lineSequence().forEach { rawLine ->
      val trimmed = rawLine.trim()
      when {
        trimmed.isEmpty() -> out.append('\n')
        trimmed.startsWith("#") -> {
          if (trimmed.startsWith("#EXT-X-STREAM-INF", ignoreCase = true)) {
            expectingVariantPlaylistUrl = true
          } else if (trimmed.startsWith("#EXTINF", ignoreCase = true)) {
            expectingVariantPlaylistUrl = false
          }
          val isAttrPlaylist =
            trimmed.startsWith("#EXT-X-MEDIA", ignoreCase = true) ||
              trimmed.startsWith("#EXT-X-I-FRAME-STREAM-INF", ignoreCase = true)
          val replaced =
            HLS_URI_ATTR_REGEX.replace(rawLine) { match ->
              val resolved = baseUrl.resolve(match.groupValues[1])?.toString()
              if (resolved != null) {
                val proxied =
                  registerHlsUrl(
                    url = resolved,
                    userAgent = userAgent,
                    isPlaylistHint = isAttrPlaylist || isLikelyHlsPlaylistUrl(resolved),
                    useAuthCookies = useAuthCookies,
                  )
                """URI="$proxied""""
              } else {
                match.value
              }
            }
          out.append(replaced).append('\n')
        }
        else -> {
          val isVariantPlaylist = expectingVariantPlaylistUrl
          expectingVariantPlaylistUrl = false
          val resolved = baseUrl.resolve(trimmed)?.toString()
          if (resolved != null) {
            out.append(
              registerHlsUrl(
                url = resolved,
                userAgent = userAgent,
                isPlaylistHint = isVariantPlaylist || isLikelyHlsPlaylistUrl(resolved),
                useAuthCookies = useAuthCookies,
              ),
            ).append('\n')
          } else {
            out.append(rawLine).append('\n')
          }
        }
      }
    }
    return out.toString()
  }

  private fun resolveContentLength(entry: RegisteredStream): Long {
    val cached = entry.contentLength
    if (cached > 0L) return cached

    val req =
      newUpstreamRequestBuilder(entry)
        .header("Range", "bytes=0-$PROBE_END_BYTE")
        .get()
        .build()
    val probeUrl = entry.url
    val discovered =
      runCatching {
        val firstResp = httpClientFor(entry.useAuthCookies).newCall(req).execute()
        val resp =
          if (firstResp.code == 403) {
            firstResp.close()
            val queryProbeUrl = withRangeQueryParam(probeUrl, 0L, PROBE_END_BYTE)
            if (queryProbeUrl != null) {
              Log.w(TAG, "Probe HTTP 403; retrying with ?range=0-$PROBE_END_BYTE")
              val retryReq = newUpstreamRequestBuilder(entry, urlOverride = queryProbeUrl).get().build()
              httpClientFor(entry.useAuthCookies).newCall(retryReq).execute()
            } else {
              return@runCatching -1L
            }
          } else {
            firstResp
          }
        resp.use { r ->
          if (!r.isSuccessful) {
            Log.w(TAG, "Probe request returned HTTP ${r.code}")
            return@use -1L
          }
          val cr = r.header("Content-Range")
          val fromContentRange = parseTotalFromContentRange(cr)
          if (fromContentRange > 0L) {
            if (r.code == 206 && cr?.startsWith("bytes 0-") == true && entry.firstProbeBytes == null) {
              runCatching {
                val lenHeader = r.header("Content-Length")?.toLongOrNull() ?: (PROBE_END_BYTE + 1L)
                if (lenHeader in 1L..(PROBE_END_BYTE + 1L)) {
                  val bytes = r.body.bytes()
                  if (bytes.isNotEmpty() && bytes.size <= (PROBE_END_BYTE + 1L).toInt()) {
                    entry.firstProbeBytes = bytes
                  }
                }
              }
            }
            fromContentRange
          } else if (r.code == 200) {
            r.header("Content-Length")?.toLongOrNull() ?: -1L
          } else {
            -1L
          }
        }
      }.getOrDefault(-1L)

    if (discovered > 0L) {
      entry.contentLength = discovered
    }
    return discovered
  }

  private fun parseTotalFromContentRange(header: String?): Long {
    if (header.isNullOrBlank()) return -1L
    val slashIdx = header.lastIndexOf('/')
    if (slashIdx < 0 || slashIdx >= header.lastIndex) return -1L
    return header.substring(slashIdx + 1).trim().toLongOrNull() ?: -1L
  }

  private fun parseRangeStart(header: String?): Long? {
    if (header.isNullOrBlank()) return null
    val trimmed = header.trim()
    if (!trimmed.startsWith("bytes", ignoreCase = true)) return null
    val bytesPart = trimmed.substring(5).trim()
    val dashIdx = bytesPart.indexOf('-')
    if (dashIdx <= 0) return null
    return bytesPart.substring(0, dashIdx).trim().toLongOrNull()
  }

  private fun serveUnboundedFallback(
    entry: RegisteredStream,
    rangeHeader: String?,
    headOnly: Boolean,
  ): Response {
    if (headOnly) {
      return textResponse(Response.Status.SERVICE_UNAVAILABLE, "Unknown length", headOnly = true)
    }
    val builder = newUpstreamRequestBuilder(entry).get()
    if (!rangeHeader.isNullOrBlank()) {
      builder.header("Range", rangeHeader)
    }
    val upstream = httpClientFor(entry.useAuthCookies).newCall(builder.build()).execute()
    if (!upstream.isSuccessful) {
      val code = upstream.code
      upstream.close()
      throw IOException("Upstream HTTP $code")
    }
    val status =
      if (upstream.code == 206) Response.Status.PARTIAL_CONTENT else Response.Status.OK
    val len = upstream.header("Content-Length")?.toLongOrNull() ?: -1L
    val stream =
      object : InputStream() {
        private val inner = upstream.body.byteStream()

        override fun read(): Int = inner.read()

        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len)

        override fun close() {
          runCatching { inner.close() }
          runCatching { upstream.close() }
        }
      }
    val response =
      if (len >= 0L) {
        newFixedLengthResponse(status, entry.mimeType, stream, len)
      } else {
        newChunkedResponse(status, entry.mimeType, stream)
      }
    upstream.header("Content-Range")?.let { response.addHeader("Content-Range", it) }
    response.addHeader("Accept-Ranges", "bytes")
    return response
  }

  private fun serveTextSubtitle(
    entry: RegisteredStream,
    headOnly: Boolean,
  ): Response {
    val bytes =
      entry.cachedTextBytes ?: run {
        val req = newUpstreamRequestBuilder(entry).get().build()
        val rawText =
          httpClientFor(entry.useAuthCookies).newCall(req).execute().use { upstream ->
            if (!upstream.isSuccessful) {
              val code = upstream.code
              Log.w(TAG, "Subtitle upstream HTTP $code for ${upstream.request.url.host}")
              throw IOException("Subtitle HTTP $code")
            }
            upstream.body.string()
          }
        val normalized =
          if (rawText.trimStart().startsWith("<")) {
            convertTimedTextXmlToVtt(rawText) ?: rawText
          } else if (entry.mimeType.contains("vtt")) {
            normalizeVttCueWhitespace(rawText)
          } else {
            rawText
          }
        normalized.toByteArray(Charsets.UTF_8).also {
          entry.cachedTextBytes = it
          entry.contentLength = it.size.toLong()
        }
      }
    val mime = if (entry.mimeType.contains("vtt")) "text/vtt; charset=utf-8" else entry.mimeType
    val response =
      if (headOnly) {
        HeadResponse(Response.Status.OK, mime, bytes.size.toLong())
      } else {
        newFixedLengthResponse(Response.Status.OK, mime, ByteArrayInputStream(bytes), bytes.size.toLong())
      }
    response.addHeader("Cache-Control", "no-store")
    response.addHeader("Connection", "close")
    return response
  }

  private fun convertTimedTextXmlToVtt(xmlText: String): String? =
    runCatching {
      val parser = Xml.newPullParser()
      parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
      parser.setInput(StringReader(xmlText))
      val out = StringBuilder("WEBVTT\n\n")
      var event = parser.eventType
      var inCue = false
      var startMs = -1L
      var endMs = -1L
      val cueText = StringBuilder()
      while (event != XmlPullParser.END_DOCUMENT) {
        when (event) {
          XmlPullParser.START_TAG -> {
            val tag = parser.name
            if (tag == "p" || tag == "text") {
              inCue = true
              cueText.setLength(0)
              val tAttr = parser.getAttributeValue(null, "t")?.toLongOrNull()
              val dAttr = parser.getAttributeValue(null, "d")?.toLongOrNull()
              val startAttr = parser.getAttributeValue(null, "start")?.toDoubleOrNull()
              val durAttr = parser.getAttributeValue(null, "dur")?.toDoubleOrNull()
              if (tAttr != null) {
                startMs = tAttr
                endMs = tAttr + (dAttr ?: 2500L)
              } else if (startAttr != null) {
                startMs = (startAttr * 1000.0).toLong()
                endMs = startMs + ((durAttr ?: 2.5) * 1000.0).toLong()
              } else {
                startMs = -1L
                endMs = -1L
              }
            }
          }
          XmlPullParser.TEXT -> {
            if (inCue) cueText.append(parser.text.orEmpty())
          }
          XmlPullParser.END_TAG -> {
            val tag = parser.name
            if ((tag == "p" || tag == "text") && inCue) {
              inCue = false
              val plain =
                normalizeCueLines(
                  Html
                    .fromHtml(cueText.toString(), Html.FROM_HTML_MODE_LEGACY)
                    .toString(),
                )
              if (startMs >= 0L && endMs > startMs && plain.isNotEmpty()) {
                out
                  .append(formatVttTimestamp(startMs))
                  .append(" --> ")
                  .append(formatVttTimestamp(endMs))
                  .append('\n')
                  .append(plain)
                  .append("\n\n")
              }
            }
          }
        }
        event = parser.next()
      }
      out.toString().takeIf { it.length > 10 }
    }.getOrNull()

  private fun isBlankOrInvisibleSubtitleLine(line: String): Boolean =
    line.all { ch -> ch.isWhitespace() || ch == '\u00A0' || ch == '\u200B' || ch == '\uFEFF' }

  private fun normalizeCueLines(text: String): String =
    text
      .replace("\r\n", "\n")
      .replace('\r', '\n')
      .lineSequence()
      .map { it.trimEnd() }
      .filterNot(::isBlankOrInvisibleSubtitleLine)
      .joinToString("\n")
      .trim()

  private fun normalizeVttCueWhitespace(vttText: String): String {
    val lines = vttText.replace("\r\n", "\n").replace('\r', '\n').split('\n')
    var inCuePayload = false
    return buildList(lines.size) {
      for (line in lines) {
        if (line.isEmpty()) {
          inCuePayload = false
          add(line)
          continue
        }
        if (inCuePayload && isBlankOrInvisibleSubtitleLine(line)) continue
        if (line.contains("-->")) inCuePayload = true
        add(line)
      }
    }.joinToString("\n")
  }

  private fun formatVttTimestamp(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val hours = safe / 3_600_000L
    val mins = (safe % 3_600_000L) / 60_000L
    val secs = (safe % 60_000L) / 1000L
    val millis = safe % 1000L
    return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, millis)
  }

  private class TerminalChunkException(message: String) : IOException(message)

  private fun withRangeQueryParam(url: String, start: Long, end: Long): String? {
    val parsed = url.toHttpUrlOrNull() ?: return null
    return parsed
      .newBuilder()
      .removeAllQueryParameters("range")
      .addQueryParameter("range", "$start-$end")
      .build()
      .toString()
  }

  private fun newUpstreamRequestBuilder(
    entry: RegisteredStream,
    urlOverride: String? = null,
    includeYouTubeOrigin: Boolean = false,
  ): Request.Builder {
    val targetUrl = urlOverride ?: entry.url
    val builder = Request.Builder().url(targetUrl)
    entry.userAgent?.let { builder.header("User-Agent", it) }
    val isGoogleVideo = targetUrl.contains("googlevideo.com", ignoreCase = true)
    val isWebUa = entry.userAgent?.contains("Mozilla", ignoreCase = true) == true
    if (isGoogleVideo && (includeYouTubeOrigin || entry.useAuthCookies || isWebUa)) {
      builder.header("Origin", "https://www.youtube.com")
      builder.header("Referer", "https://www.youtube.com/")
    }
    return builder
  }

  private fun rangeNotSatisfiable(fileSize: Long): Response =
    HeadResponse(Response.Status.RANGE_NOT_SATISFIABLE, "application/octet-stream", 0L).apply {
      addHeader("Content-Range", "bytes */$fileSize")
      addHeader("Accept-Ranges", "bytes")
      addHeader("Connection", "close")
    }

  private fun textResponse(
    status: Response.IStatus,
    message: String,
    headOnly: Boolean,
  ): Response =
    if (headOnly) {
      HeadResponse(status, MIME_PLAINTEXT, message.toByteArray(Charsets.UTF_8).size.toLong())
    } else {
      newFixedLengthResponse(status, MIME_PLAINTEXT, message)
    }

  private data class OpenedChunk(
    val call: okhttp3.Call,
    val response: OkHttpResponse,
    val stream: InputStream,
    val chunkEnd: Long,
  ) {
    fun closeQuietly() {
      runCatching { call.cancel() }
      runCatching { stream.close() }
      runCatching { response.close() }
    }
  }

  /**
   * Streams `[startOffset, endInclusive]` from upstream by issuing bounded `6 MiB`
   * (`Range: bytes=s-e`) requests sequentially, while speculatively opening chunk `N+1` in
   * parallel so chunk boundaries do not stall. Closing aborts active and prefetched chunks.
   */
  private inner class BoundedChunkInputStream(
    private val entry: RegisteredStream,
    startOffset: Long,
    private val endInclusive: Long,
  ) : InputStream() {
    private var cursor: Long = startOffset
    private var currentChunk: OpenedChunk? = null
    private var nextChunkStart: Long = -1L
    private var nextChunkFuture: Future<OpenedChunk?>? = null
    @Volatile private var closed = false
    private val singleByte = ByteArray(1)

    override fun read(): Int {
      val n = read(singleByte, 0, 1)
      return if (n == -1) -1 else singleByte[0].toInt() and 0xFF
    }

    override fun read(
      b: ByteArray,
      off: Int,
      len: Int,
    ): Int {
      if (off < 0 || len < 0 || off + len > b.size) {
        throw IndexOutOfBoundsException("Invalid buffer bounds: off=$off len=$len size=${b.size}")
      }
      if (len == 0) return 0
      if (closed || cursor > endInclusive) return -1

      val probeBytes = entry.firstProbeBytes
      if (probeBytes != null && cursor in 0L until probeBytes.size.toLong()) {
        val offsetInProbe = cursor.toInt()
        val availableProbe = minOf(len.toLong(), probeBytes.size - cursor, endInclusive - cursor + 1L).toInt()
        if (availableProbe > 0) {
          System.arraycopy(probeBytes, offsetInProbe, b, off, availableProbe)
          cursor += availableProbe
          if (cursor == probeBytes.size.toLong() && cursor <= endInclusive) {
            scheduleReadAhead(cursor)
          }
          return availableProbe
        }
      }

      var attempts = 0
      while (cursor <= endInclusive && !closed) {
        val chunk =
          currentChunk ?: acquireChunkForCursor().also {
            currentChunk = it
            val followingStart = it.chunkEnd + 1L
            if (followingStart <= endInclusive) {
              scheduleReadAhead(followingStart)
            }
          }

        val remainingInRequest = endInclusive - cursor + 1L
        val remainingInChunk = (chunk.chunkEnd - cursor + 1L).coerceAtLeast(1L)
        val maxRead = minOf(len.toLong(), remainingInRequest, remainingInChunk).toInt()

        val n =
          try {
            chunk.stream.read(b, off, maxRead)
          } catch (ioe: IOException) {
            closeCurrentChunk()
            if (closed || attempts >= MAX_CHUNK_RETRIES) throw ioe
            attempts++
            continue
          }

        if (n > 0) {
          cursor += n
          if (cursor > chunk.chunkEnd) {
            closeCurrentChunk()
          }
          return n
        }

        // Upstream reached EOF before chunkEnd or finished cleanly for this chunk.
        val finishedChunk = cursor > chunk.chunkEnd
        closeCurrentChunk()
        if (!finishedChunk) {
          if (attempts >= MAX_CHUNK_RETRIES) {
            throw IOException("Upstream ended early at offset $cursor (expected up to ${chunk.chunkEnd})")
          }
          attempts++
        } else {
          attempts = 0
        }
      }
      return -1
    }

    @Volatile private var activeChunkSizeBytes = CHUNK_SIZE_BYTES
    @Volatile private var useRangeQueryParam = false
    @Volatile private var useOpenEndedRange = false

    private fun scheduleReadAhead(targetStart: Long) {
      if (closed || targetStart > endInclusive || nextChunkStart == targetStart) return
      cancelReadAhead()
      val targetEnd =
        if (useOpenEndedRange) endInclusive
        else minOf(targetStart + activeChunkSizeBytes - 1L, endInclusive)
      nextChunkStart = targetStart
      nextChunkFuture =
        runCatching {
          prefetchExecutor.submit<OpenedChunk?> {
            if (closed) return@submit null
            val opened = runCatching { openChunkWithRetry(targetStart, targetEnd) }.getOrNull()
            if (opened != null && (closed || Thread.currentThread().isInterrupted)) {
              opened.closeQuietly()
              return@submit null
            }
            opened
          }
        }.getOrNull()
    }

    private fun acquireChunkForCursor(): OpenedChunk {
      val prefetched = nextChunkFuture?.takeIf { nextChunkStart == cursor }
      if (prefetched != null) {
        nextChunkFuture = null
        nextChunkStart = -1L
        val ready = runCatching { prefetched.get() }.getOrNull()
        if (ready != null && !closed) {
          return ready
        }
        ready?.closeQuietly()
      } else {
        cancelReadAhead()
      }
      val chunkEnd =
        if (useOpenEndedRange) endInclusive
        else minOf(cursor + activeChunkSizeBytes - 1L, endInclusive)
      return openChunkWithRetry(cursor, chunkEnd)
    }

    private fun openChunkWithRetry(chunkStart: Long, chunkEnd: Long): OpenedChunk {
      var lastError: IOException? = null
      var effectiveChunkEnd = chunkEnd
      var attempt = 0
      var triedRangeQuery = useRangeQueryParam
      var triedOpenEnded = useOpenEndedRange
      var triedAltCookies = false
      var useAuthCookies = entry.useAuthCookies
      var triedOriginHeader = entry.useAuthCookies || entry.userAgent?.contains("Mozilla", ignoreCase = true) == true
      var forceYouTubeOrigin = false
      while (attempt <= MAX_CHUNK_RETRIES) {
        if (closed) throw IOException("Stream closed")
        val requestRangeQuery = useRangeQueryParam
        val requestOpenEnded = !requestRangeQuery && useOpenEndedRange
        val effectiveUrl =
          if (requestRangeQuery) {
            withRangeQueryParam(entry.url, chunkStart, effectiveChunkEnd) ?: entry.url
          } else {
            entry.url
          }
        val reqBuilder =
          newUpstreamRequestBuilder(
            entry = entry,
            urlOverride = effectiveUrl,
            includeYouTubeOrigin = forceYouTubeOrigin,
          )
        if (!requestRangeQuery) {
          val rangeValue =
            if (requestOpenEnded) "bytes=$chunkStart-" else "bytes=$chunkStart-$effectiveChunkEnd"
          reqBuilder.header("Range", rangeValue)
        }
        val req = reqBuilder.get().build()
        try {
          val call = httpClientFor(useAuthCookies).newCall(req)
          val resp = call.execute()
          if (!resp.isSuccessful) {
            val code = resp.code
            resp.close()
            val err = TerminalChunkException("Upstream chunk HTTP $code for bytes=$chunkStart-$effectiveChunkEnd")
            if (code == 403) {
              // 1) Try adding YouTube Origin/Referer headers if not yet forced.
              if (!triedOriginHeader && entry.url.contains("googlevideo.com", ignoreCase = true)) {
                triedOriginHeader = true
                forceYouTubeOrigin = true
                Log.w(TAG, "Chunk HTTP 403 at $chunkStart; retrying with YouTube Origin/Referer")
                lastError = err
                continue
              }
              // 2) Try YouTube's native ?range=start-end query param when HTTP Range header is blocked.
              if (!triedRangeQuery && withRangeQueryParam(entry.url, chunkStart, effectiveChunkEnd) != null) {
                triedRangeQuery = true
                useRangeQueryParam = true
                useOpenEndedRange = false
                Log.w(TAG, "Chunk HTTP 403 at $chunkStart; retrying with ?range= query param")
                lastError = err
                continue
              }
              // 3) Try toggling cookie jar (handles cookie/IP-bound mismatch on googlevideo URLs).
              if (!triedAltCookies) {
                triedAltCookies = true
                useAuthCookies = !useAuthCookies
                Log.w(TAG, "Chunk HTTP 403 at $chunkStart; retrying with useAuthCookies=$useAuthCookies")
                lastError = err
                continue
              }
              // 4) Fall back to smaller adaptive chunk size down to 256 KiB before trying open-ended Range.
              val currentSize = effectiveChunkEnd - chunkStart + 1L
              if (!requestOpenEnded && currentSize > MIN_ADAPTIVE_CHUNK_BYTES) {
                val smallerSize = maxOf(MIN_ADAPTIVE_CHUNK_BYTES, currentSize / 2L)
                activeChunkSizeBytes = smallerSize
                effectiveChunkEnd = minOf(chunkStart + smallerSize - 1L, endInclusive)
                lastError = err
                continue
              }
              // 5) Last resort: try open-ended Range: bytes=start- if bounded chunking is rejected.
              if (!triedOpenEnded && chunkStart < endInclusive) {
                triedOpenEnded = true
                useRangeQueryParam = false
                useOpenEndedRange = true
                effectiveChunkEnd = endInclusive
                Log.w(TAG, "Chunk HTTP 403 at $chunkStart; retrying with open-ended Range header")
                lastError = err
                continue
              }
            }
            // Fail fast on terminal 403/404/410 auth/expiry failures.
            if (code == 403 || code == 404 || code == 410 || attempt >= MAX_CHUNK_RETRIES) {
              throw err
            }
            lastError = IOException(err.message, err)
            attempt++
            continue
          }
          if (resp.code == 200 && chunkStart > 0L) {
            if (!requestRangeQuery) {
              resp.close()
              throw TerminalChunkException(
                "Upstream ignored Range header (HTTP 200) for bytes=$chunkStart-$effectiveChunkEnd",
              )
            }
            val respLen = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            val expectedLen = effectiveChunkEnd - chunkStart + 1L
            if (respLen > expectedLen && entry.contentLength > expectedLen && respLen == entry.contentLength) {
              resp.close()
              throw TerminalChunkException(
                "Upstream ignored ?range= query param (full HTTP 200) for bytes=$chunkStart-$effectiveChunkEnd",
              )
            }
          }
          if (resp.code == 206) {
            val contentRangeStart = parseRangeStart(resp.header("Content-Range"))
            if (contentRangeStart != null && contentRangeStart != chunkStart) {
              resp.close()
              throw TerminalChunkException(
                "Upstream Content-Range start $contentRangeStart != requested $chunkStart",
              )
            }
          }
          val resolvedEnd = if (requestOpenEnded) endInclusive else effectiveChunkEnd
          return OpenedChunk(call = call, response = resp, stream = resp.body.byteStream(), chunkEnd = resolvedEnd)
        } catch (terminal: TerminalChunkException) {
          throw terminal
        } catch (ioe: IOException) {
          lastError = ioe
          if (attempt >= MAX_CHUNK_RETRIES) throw ioe
          attempt++
        }
      }
      throw lastError ?: IOException("Failed to open upstream chunk at $chunkStart")
    }

    private fun closeCurrentChunk() {
      currentChunk?.closeQuietly()
      currentChunk = null
    }

    private fun cancelReadAhead() {
      val future = nextChunkFuture
      nextChunkFuture = null
      nextChunkStart = -1L
      if (future != null) {
        if (!future.cancel(true) && future.isDone) {
          runCatching { future.get()?.closeQuietly() }
        } else {
          // If the task completed just before cancel(true), clean it up if available.
          runCatching {
            if (future.isDone && !future.isCancelled) future.get()?.closeQuietly()
          }
        }
      }
    }

    override fun close() {
      closed = true
      closeCurrentChunk()
      cancelReadAhead()
    }
  }
}
