// SPDX-License-Identifier: AGPL-3.0-or-later
package app.video.player.data.youtube

import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class YouTubeStreamProxyTest {
  @Test fun proxyRejectsUpstream200OnNonZeroRangeChunk() {
    val sixMiB = 6 * 1024 * 1024
    val payload = ByteArray(7 * 1024 * 1024) { (it % 251).toByte() }
    val upstream =
      OkHttpClient
        .Builder()
        .addInterceptor { chain ->
          val range = chain.request().header("Range")
          if (range != null && range.startsWith("bytes=0-")) {
            val end = sixMiB - 1
            Response
              .Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(206)
              .message("Partial Content")
              .header("Content-Range", "bytes 0-$end/${payload.size}")
              .body(payload.copyOfRange(0, end + 1).toResponseBody())
              .build()
          } else {
            Response
              .Builder()
              .request(chain.request())
              .protocol(Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .body(payload.toResponseBody())
              .build()
          }
        }.build()

    val proxy = YouTubeStreamProxy(upstream)
    try {
      val localUrl =
        proxy.registerStream(
          url = "https://googlevideo.example.com/videoplayback",
          contentLength = payload.size.toLong(),
        )
      val client = OkHttpClient()
      val req =
        Request
          .Builder()
          .url(localUrl)
          .header("Range", "bytes=$sixMiB-")
          .build()
      val bodySize =
        runCatching {
          client.newCall(req).execute().use { it.body.bytes().size }
        }.getOrDefault(-1)
      assertTrue(
        "Non-zero range chunk receiving HTTP 200 must abort instead of streaming offset-0 bytes",
        bodySize < payload.size - sixMiB,
      )
    } finally {
      proxy.stop()
    }
  }

  @Test fun registeringMoreThanMaxStreamsEvictsOldest() {
    val upstream =
      OkHttpClient
        .Builder()
        .addInterceptor { chain ->
          Response
            .Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("ok".toResponseBody())
            .build()
        }.build()
    val proxy = YouTubeStreamProxy(upstream)
    try {
      val firstUrl = proxy.registerStream(url = "https://example.com/0", contentLength = 100L)
      repeat(80) { idx ->
        proxy.registerStream(url = "https://example.com/${idx + 1}", contentLength = 100L)
      }
      val client = OkHttpClient()
      val status =
        client
          .newCall(
            Request
              .Builder()
              .url(firstUrl)
              .head()
              .build(),
          ).execute()
          .use { it.code }
      assertEquals(404, status)
    } finally {
      proxy.stop()
    }
  }
}
