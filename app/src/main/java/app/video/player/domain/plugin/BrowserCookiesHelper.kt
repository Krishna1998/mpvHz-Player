/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.domain.plugin

import android.net.Uri
import android.webkit.CookieManager

/**
 * Converts cookies captured by the app's built-in WebView (`CookieManager`) into the Netscape
 * `cookies.txt` format expected by `yt-dlp --cookies`, enabling login-protected and age-gated
 * videos to be resolved/downloaded directly when the user has already signed in inside the browser.
 */
object BrowserCookiesHelper {
  fun buildNetscapeCookiesTxt(url: String): String? {
    val uri = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return null
    val host = uri.host?.lowercase()?.takeIf { it.isNotBlank() } ?: return null
    val isSecure = scheme == "https"

    val rawCookieHeader =
      runCatching {
        CookieManager.getInstance().getCookie(url)
      }.getOrNull()?.trim().orEmpty()
    if (rawCookieHeader.isBlank()) return null

    val parentDomain = extractRegistrableDomain(host)
    val cookieDomain = if (parentDomain != null) ".$parentDomain" else host
    val includeSubdomains = if (cookieDomain.startsWith(".")) "TRUE" else "FALSE"
    val secureFlag = if (isSecure) "TRUE" else "FALSE"
    // Use a future expiry so yt-dlp does not discard session cookies (0 = session, safe too).
    val expiry = (System.currentTimeMillis() / 1000L) + 30L * 24L * 3600L

    val lines = ArrayList<String>()
    lines += "# Netscape HTTP Cookie File"
    var count = 0
    rawCookieHeader.split(';').forEach { pair ->
      val idx = pair.indexOf('=')
      if (idx <= 0) return@forEach
      val name = pair.substring(0, idx).trim()
      val value = pair.substring(idx + 1).trim()
      if (name.isBlank() || name.contains('\n') || name.contains('\t') || value.contains('\n') || value.contains('\t')) {
        return@forEach
      }
      lines += "$cookieDomain\t$includeSubdomains\t/\t$secureFlag\t$expiry\t$name\t$value"
      count++
    }
    return if (count > 0) lines.joinToString("\n") + "\n" else null
  }

  private fun extractRegistrableDomain(host: String): String? {
    val clean = host.removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
    val parts = clean.split('.').filter { it.isNotBlank() }
    if (parts.size < 2) return null
    // Handle common two-label public suffixes (e.g. co.uk, co.in, com.br).
    val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
    val multiPartSuffix =
      lastTwo in setOf("co.uk", "co.in", "com.au", "com.br", "co.jp", "org.uk", "net.in")
    return if (multiPartSuffix && parts.size >= 3) {
      parts.takeLast(3).joinToString(".")
    } else {
      parts.takeLast(2).joinToString(".")
    }
  }
}
