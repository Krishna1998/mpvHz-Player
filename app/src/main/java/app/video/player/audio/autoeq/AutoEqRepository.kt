package app.video.player.audio.autoeq

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder

data class AutoEqHeadphone(
  val name: String,
  val source: String,
  val path: String = "",
)

object AutoEqRepository {
  private const val RESULTS_BASE_URL =
    "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results/"
  private const val INDEX_URL = "${RESULTS_BASE_URL}INDEX.md"

  @Volatile
  private var cachedModels: List<AutoEqHeadphone>? = null

  // Match the full markdown target including nested parentheses such as "KZ%20Castor%20(off-off-off-off)".
  private val linkWithSourceRegex = Regex("""^\s*-\s+\[([^\]]+)\]\((.+)\)\s+by\s+.+$""")
  private val linkFallbackRegex = Regex("""^\s*-\s+\[([^\]]+)\]\((.+)\)\s*$""")

  private fun encodePathSegment(raw: String): String =
    URLEncoder.encode(raw, "UTF-8")
      .replace("+", "%20")
      .replace("%28", "(")
      .replace("%29", ")")

  private fun fetchTextOrNull(urlString: String): String? =
    runCatching {
      val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        connectTimeout = 8_000
        readTimeout = 10_000
        requestMethod = "GET"
      }
      try {
        if (conn.responseCode in 200..299) {
          conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
          Log.w(TAG, "AutoEQ HTTP ${conn.responseCode} for $urlString")
          null
        }
      } finally {
        conn.disconnect()
      }
    }.onFailure { err ->
      Log.w(TAG, "AutoEQ fetch failed for $urlString", err)
    }.getOrNull()

  suspend fun fetchModels(): Result<List<AutoEqHeadphone>> = withContext(Dispatchers.IO) {
    cachedModels?.let { return@withContext Result.success(it) }
    runCatching {
      val text = fetchTextOrNull(INDEX_URL) ?: error("Could not download AutoEQ catalog")
      val list = text.lineSequence().mapNotNull { line ->
        val match = linkWithSourceRegex.find(line) ?: linkFallbackRegex.find(line) ?: return@mapNotNull null
        val name = match.groupValues[1].trim()
        val rawPath = match.groupValues[2].trim().removePrefix("./").trim('/')
        val source = rawPath.substringBefore('/')
        AutoEqHeadphone(name = name, source = source, path = rawPath)
      }.toList()
      cachedModels = list
      list
    }
  }

  /**
   * Downloads and parses the real ParametricEQ.txt curve for the selected headphone/IEM
   * from the AutoEQ GitHub repository.
   */
  suspend fun fetchParametricEq(headphone: AutoEqHeadphone): Result<Pair<String, Int>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val cleanPath = headphone.path.removePrefix("./").trim('/')
        require(cleanPath.isNotBlank()) { "Missing AutoEQ profile path" }
        val encodedLast = cleanPath.substringAfterLast('/')
        val decodedFolder = runCatching {
          URLDecoder.decode(encodedLast.replace("+", "%2B"), "UTF-8")
        }.getOrDefault(headphone.name)
        val candidateNames = linkedSetOf(
          "$decodedFolder ParametricEQ.txt",
          "${headphone.name} ParametricEQ.txt",
        )
        for (fileName in candidateNames) {
          val url = "$RESULTS_BASE_URL$cleanPath/${encodePathSegment(fileName)}"
          val body = fetchTextOrNull(url) ?: continue
          val parsed = ParametricEqText.parse(body) ?: continue
          return@runCatching ParametricEqText.format(parsed) to parsed.filters.size
        }
        error("ParametricEQ profile not found for ${headphone.name}")
      }
    }

  private const val TAG = "AutoEqRepository"
}
