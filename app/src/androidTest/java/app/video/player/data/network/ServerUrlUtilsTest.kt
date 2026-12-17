// SPDX-License-Identifier: AGPL-3.0-or-later
package app.video.player.data.network

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.video.player.network.SharedHttpClient
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class ServerUrlUtilsTest {
  @Test fun privateAndLoopbackHostsAreLocal() {
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("127.0.0.1"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("localhost"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("192.168.1.50"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("10.0.0.12"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("172.16.5.10"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("100.100.1.2"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("nas.local"))
    assertTrue(ServerUrlUtils.isLocalOrPrivateHost("fd12:3456:789a::1"))
  }

  @Test fun publicHostsAndPublicIpv4AreNotLocal() {
    assertFalse(ServerUrlUtils.isLocalOrPrivateHost("8.8.8.8"))
    assertFalse(ServerUrlUtils.isLocalOrPrivateHost("172.32.0.1"))
    assertFalse(ServerUrlUtils.isLocalOrPrivateHost("media.example.com"))
    assertFalse(ServerUrlUtils.isLocalOrPrivateHost("2001:4860:4860::8888"))
  }

  @Test fun publicDomainCandidatesNeverDowngradeToHttp() {
    val candidates = ServerUrlUtils.generateCandidateUrls("media.example.com", defaultPort = 8096)
    assertTrue(candidates.isNotEmpty())
    assertTrue(candidates.all { it.startsWith("https://") })
    assertEquals(emptyList<String>(), ServerUrlUtils.generateCandidateUrls("http://media.example.com"))
  }

  @Test fun localServerCandidatesPreferHttpThenHttps() {
    val candidates = ServerUrlUtils.generateCandidateUrls("192.168.1.50", defaultPort = 8096)
    assertEquals(
      listOf(
        "http://192.168.1.50:8096",
        "http://192.168.1.50",
        "https://192.168.1.50:8096",
        "https://192.168.1.50",
      ),
      candidates,
    )
  }

  @Test fun sharedHttpClientBlocksPublicCleartextHttp() {
    val request = Request.Builder().url("http://example.com/test").build()
    val result =
      runCatching {
        SharedHttpClient.base
          .newCall(request)
          .execute()
          .close()
      }
    val failure = result.exceptionOrNull()
    assertTrue(failure is IOException)
    assertTrue(failure?.message?.contains("HTTPS") == true)
  }
}
