/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.video.player.network

import app.video.player.data.network.ServerUrlUtils
import app.video.player.utils.telemetry.withMeasureTelemetry
import okhttp3.ConnectionPool
import okhttp3.CookieJar
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The single OkHttp instance every call site derives from via [OkHttpClient.newBuilder].
 *
 * Deriving instead of constructing shares one [Dispatcher] thread pool and one [ConnectionPool],
 * so sockets and TLS sessions are reused across WebDAV, Jellyfin, Xtream streaming, script HTTP and
 * update checks instead of each subsystem paying its own handshake and thread cost.
 */
object SharedHttpClient {
  private val cleartextPublicHostBlocker = Interceptor { chain ->
    val request = chain.request()
    val url = request.url
    if (!ServerUrlUtils.isCleartextAllowedForRequest(url.scheme, url.host)) {
      throw IOException("Cleartext HTTP is only allowed for local/LAN servers; use HTTPS for ${url.host}")
    }
    chain.proceed(request)
  }

  val base: OkHttpClient by lazy {
    OkHttpClient
      .Builder()
      .withMeasureTelemetry()
      .addInterceptor(cleartextPublicHostBlocker)
      .addNetworkInterceptor(cleartextPublicHostBlocker)
      .dispatcher(
        Dispatcher().apply {
          maxRequests = 64
          maxRequestsPerHost = 24
        },
      )
      .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .retryOnConnectionFailure(true)
      .build()
  }

  /** Cookie-free sibling sharing the same Dispatcher and ConnectionPool for CDNs and thumbnails. */
  val noCookies: OkHttpClient by lazy {
    derive { cookieJar(CookieJar.NO_COOKIES) }
  }

  /** Derives a client that shares this pool/dispatcher, overriding only what the caller needs. */
  fun derive(configure: OkHttpClient.Builder.() -> Unit): OkHttpClient = base.newBuilder().apply(configure).build()
}
