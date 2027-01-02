/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.ui.lua

import app.video.player.ui.player.PlaybackSession
import org.json.JSONArray
import java.io.File
import java.util.Locale

internal data class MpvScriptAction(
  val id: String,
  val scriptName: String,
  val label: String,
  val command: List<String>,
)

/**
 * Auto-discovers runnable `script-binding` and `script-message` actions for enabled user
 * Lua/JS scripts so users can trigger them straight from the player's More sheet without
 * manually creating Custom Buttons.
 */
internal object MpvScriptActions {
  private const val MAX_ACTIONS = 16
  private const val MAX_SCRIPT_BYTES = 512 * 1024L

  private val BUILTIN_OWNERS = setOf(
    "stats",
    "console",
    "ytdl_hook",
    "osc",
    "positioning",
    "commands",
    "context_menu",
    "select",
    "auto_profiles",
    "builtin",
    "default",
    "input",
    "mpv",
    "user",
  )

  private val IGNORED_TARGET_PREFIXES = listOf(
    "stats/",
    "console/",
    "osc/",
    "select/",
    "positioning/",
    "context_menu/",
    "commands/",
    "call_button_",
  )

  private val IGNORED_MESSAGES = setOf(
    "enable",
    "disable",
    "toggle",
    "open",
    "close",
  )

  private val KEY_BINDING_REGEX = Regex(
    """mp\.(?:add_key_binding|add_forced_key_binding)\s*\([^,\n]+,\s*["']([A-Za-z0-9_.:/\-]+)["']""",
  )
  private val SCRIPT_MESSAGE_REGEX = Regex(
    """mp\.register_script_message\s*\(\s*["']([A-Za-z0-9_.:/\-]+)["']""",
  )

  fun discover(
    filesDir: File,
    selectedScripts: Set<String>,
  ): List<MpvScriptAction> {
    if (selectedScripts.isEmpty()) return emptyList()

    val actions = mutableListOf<MpvScriptAction>()
    val seenKeys = mutableSetOf<String>()

    fun addAction(scriptName: String, rawName: String, command: List<String>) {
      if (actions.size >= MAX_ACTIONS || command.size < 2) return
      val target = command[1]
      if (IGNORED_TARGET_PREFIXES.any { target.startsWith(it, ignoreCase = true) }) return
      val dedupeKey = command.joinToString("\u0000").lowercase(Locale.ROOT)
      if (!seenKeys.add(dedupeKey)) return
      val displayScript = scriptName.replace('_', '-').ifBlank { "script" }
      val label = prettifyLabel(rawName)
      actions += MpvScriptAction(
        id = dedupeKey,
        scriptName = displayScript,
        label = label,
        command = command,
      )
    }

    // 1. Live libmpv input-bindings (covers dynamically registered bindings & exact script names).
    val bindingsJson = runCatching { PlaybackSession.getPropertyString("input-bindings") }.getOrNull()
    if (!bindingsJson.isNullOrBlank()) {
      runCatching {
        val arr = JSONArray(bindingsJson)
        for (i in 0 until arr.length()) {
          if (actions.size >= MAX_ACTIONS) break
          val obj = arr.optJSONObject(i) ?: continue
          val owner = obj.optString("owner").trim()
          val ownerLower = owner.lowercase(Locale.ROOT)
          if (ownerLower.isBlank() || ownerLower in BUILTIN_OWNERS) continue
          if (ownerLower.startsWith("custom_button") || ownerLower.startsWith("horizonplayer")) continue
          val section = obj.optString("section").trim()
          if (section.isNotBlank() && section != "default" && !section.equals(owner, ignoreCase = true)) continue
          val cmd = obj.optString("cmd").trim()
          val kind = when {
            cmd.startsWith("script-binding ") -> "script-binding"
            cmd.startsWith("script-message ") -> "script-message"
            else -> continue
          }
          val tokens = cmd.split(Regex("\\s+")).filter { it.isNotBlank() }
          if (tokens.size < 2) continue
          val target = tokens[1]
          val rawName = target.substringAfter('/', target)
          addAction(owner, rawName, listOf(kind) + tokens.drop(1))
        }
      }
    }

    // 2. Static scan fallback for enabled .lua/.js files (catches bindings registered with nil/hidden keys).
    val scriptsDir = File(filesDir, "scripts")
    if (scriptsDir.isDirectory && actions.size < MAX_ACTIONS) {
      selectedScripts.sorted().forEach { fileName ->
        if (actions.size >= MAX_ACTIONS) return@forEach
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext != "lua" && ext != "js") return@forEach
        val file = File(scriptsDir, fileName)
        if (!file.isFile || file.length() > MAX_SCRIPT_BYTES) return@forEach
        val scriptBase = file.nameWithoutExtension
        val scriptKey = scriptBase.replace(Regex("[^A-Za-z0-9_]"), "_")
        val content = runCatching {
          file.useLines { seq ->
            seq.map { line -> stripLineComment(line, ext) }.joinToString("\n")
          }
        }.getOrNull() ?: return@forEach

        KEY_BINDING_REGEX.findAll(content).forEach { match ->
          val rawName = match.groupValues[1].trim()
          if (rawName.isBlank()) return@forEach
          val target = if (rawName.contains('/')) rawName else "$scriptKey/$rawName"
          addAction(scriptBase, rawName.substringAfter('/'), listOf("script-binding", target))
        }

        SCRIPT_MESSAGE_REGEX.findAll(content).forEach { match ->
          val rawMsg = match.groupValues[1].trim()
          if (rawMsg.isBlank() || rawMsg.lowercase(Locale.ROOT) in IGNORED_MESSAGES) return@forEach
          addAction(scriptBase, rawMsg, listOf("script-message", rawMsg))
        }
      }
    }

    return actions
  }

  private fun stripLineComment(line: String, ext: String): String {
    val marker = if (ext == "lua") "--" else "//"
    val idx = line.indexOf(marker)
    return if (idx >= 0) line.substring(0, idx) else line
  }

  private fun prettifyLabel(raw: String): String {
    val cleaned = raw
      .substringAfter('/')
      .substringAfter(':')
      .replace(Regex("[_-]+"), " ")
      .replace(Regex("([a-z])([A-Z])"), "$1 $2")
      .trim()
    if (cleaned.isBlank()) return raw
    return cleaned.split(Regex("\\s+")).joinToString(" ") { word ->
      word.replaceFirstChar { ch ->
        if (ch.isLowerCase()) ch.titlecase(Locale.ROOT) else ch.toString()
      }
    }
  }
}
