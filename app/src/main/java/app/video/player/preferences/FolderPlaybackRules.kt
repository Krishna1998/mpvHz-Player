/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.preferences

import android.net.Uri
import java.io.File

data class FolderPlaybackRule(
  val speed: Float? = null,
  val audioLang: String? = null,
  val subtitleLang: String? = null,
)

object FolderPlaybackRules {
  fun folderKeyFor(pathOrUri: String?): String? {
    if (pathOrUri.isNullOrBlank()) return null
    if (pathOrUri.startsWith("http://") || pathOrUri.startsWith("https://")) return null
    val path =
      when {
        pathOrUri.startsWith("file://") -> Uri.parse(pathOrUri).path
        pathOrUri.startsWith("/") -> pathOrUri
        pathOrUri.startsWith("content://") -> {
          val decoded = Uri.decode(pathOrUri)
          decoded.substringBeforeLast('/', "").takeIf { it.isNotBlank() }
        }
        else -> null
      } ?: return null

    return if (path.startsWith("content://")) {
      path
    } else {
      File(path).parentFile?.absolutePath
    }
  }

  fun parseAll(raw: String): Map<String, FolderPlaybackRule> {
    if (raw.isBlank()) return emptyMap()
    val result = linkedMapOf<String, FolderPlaybackRule>()
    for (line in raw.lineSequence()) {
      val parts = line.split('\t')
      if (parts.size < 4) continue
      val key = parts[0].trim()
      if (key.isBlank()) continue
      val speed = parts[1].trim().toFloatOrNull()?.takeIf { it in 0.25f..4.0f }
      val audioLang = parts[2].trim().takeIf { it.isNotBlank() }
      val subtitleLang = parts[3].trim().takeIf { it.isNotBlank() }
      result[key] = FolderPlaybackRule(speed = speed, audioLang = audioLang, subtitleLang = subtitleLang)
    }
    return result
  }

  private fun serializeAll(map: Map<String, FolderPlaybackRule>): String =
    map.entries.joinToString("\n") { (key, rule) ->
      val safeKey = key.replace('\t', ' ').replace('\n', ' ')
      val safeSpeed = rule.speed?.toString().orEmpty()
      val safeAudio = rule.audioLang.orEmpty().replace('\t', ' ').replace('\n', ' ')
      val safeSub = rule.subtitleLang.orEmpty().replace('\t', ' ').replace('\n', ' ')
      "$safeKey\t$safeSpeed\t$safeAudio\t$safeSub"
    }

  fun getRule(preferences: PlayerPreferences, pathOrUri: String?): FolderPlaybackRule? {
    val key = folderKeyFor(pathOrUri) ?: return null
    return parseAll(preferences.folderPlaybackRules.get())[key]
  }

  fun saveRule(preferences: PlayerPreferences, pathOrUri: String?, rule: FolderPlaybackRule): Boolean {
    val key = folderKeyFor(pathOrUri) ?: return false
    val map = parseAll(preferences.folderPlaybackRules.get()).toMutableMap()
    map[key] = rule
    preferences.folderPlaybackRules.set(serializeAll(map))
    return true
  }

  fun clearRule(preferences: PlayerPreferences, pathOrUri: String?): Boolean {
    val key = folderKeyFor(pathOrUri) ?: return false
    val map = parseAll(preferences.folderPlaybackRules.get()).toMutableMap()
    val removed = map.remove(key) != null
    if (removed) preferences.folderPlaybackRules.set(serializeAll(map))
    return removed
  }
}
