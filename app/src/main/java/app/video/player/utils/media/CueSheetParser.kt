/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.utils.media

import java.io.File

data class CueTrack(
  val number: Int,
  val title: String,
  val performer: String?,
  val startSeconds: Double,
)

object CueSheetParser {
  private val TRACK_REGEX = Regex("""^\s*TRACK\s+(\d+)\s+AUDIO""", RegexOption.IGNORE_CASE)
  private val TITLE_REGEX = Regex("""^\s*TITLE\s+"?(.+?)"?\s*$""", RegexOption.IGNORE_CASE)
  private val PERFORMER_REGEX = Regex("""^\s*PERFORMER\s+"?(.+?)"?\s*$""", RegexOption.IGNORE_CASE)
  private val INDEX_01_REGEX = Regex("""^\s*INDEX\s+01\s+(\d+):(\d+):(\d+)""", RegexOption.IGNORE_CASE)

  fun parse(text: String): List<CueTrack> {
    var currentTrackNum: Int? = null
    var currentTitle: String? = null
    var currentPerformer: String? = null
    val tracks = mutableListOf<CueTrack>()

    for (rawLine in text.lineSequence()) {
      val line = rawLine.trim()
      if (line.isEmpty()) continue

      TRACK_REGEX.find(line)?.let { match ->
        currentTrackNum = match.groupValues[1].toIntOrNull()
        currentTitle = null
        currentPerformer = null
        return@let
      }

      if (currentTrackNum != null) {
        TITLE_REGEX.find(line)?.let { match ->
          currentTitle = match.groupValues[1].trim()
          return@let
        }
        PERFORMER_REGEX.find(line)?.let { match ->
          currentPerformer = match.groupValues[1].trim()
          return@let
        }
        INDEX_01_REGEX.find(line)?.let { match ->
          val mm = match.groupValues[1].toIntOrNull() ?: 0
          val ss = match.groupValues[2].toIntOrNull() ?: 0
          val ff = match.groupValues[3].toIntOrNull() ?: 0
          val seconds = (mm * 60.0) + ss + (ff / 75.0)
          val num = currentTrackNum ?: (tracks.size + 1)
          val title =
            buildString {
              append("%02d. ".format(num))
              append(currentTitle ?: "Track $num")
              if (!currentPerformer.isNullOrBlank()) {
                append(" — ")
                append(currentPerformer)
              }
            }
          tracks +=
            CueTrack(
              number = num,
              title = title,
              performer = currentPerformer,
              startSeconds = seconds,
            )
          currentTrackNum = null
        }
      }
    }
    return tracks.sortedBy { it.startSeconds }
  }

  fun findSiblingCueFile(
    mediaPathOrUri: String?,
    context: android.content.Context? = null,
  ): File? {
    if (mediaPathOrUri.isNullOrBlank()) return null
    val rawPath =
      when {
        mediaPathOrUri.startsWith("file://") -> android.net.Uri.parse(mediaPathOrUri).path
        mediaPathOrUri.startsWith("/") -> mediaPathOrUri
        mediaPathOrUri.startsWith("content://") && context != null ->
          resolveContentUriPath(context, android.net.Uri.parse(mediaPathOrUri))
        else -> null
      } ?: return null

    val mediaFile = File(rawPath)
    val parent = mediaFile.parentFile ?: return null
    if (!parent.exists() || !parent.isDirectory) return null

    val baseName = mediaFile.nameWithoutExtension
    val candidates =
      listOf(
        File(parent, "$baseName.cue"),
        File(parent, "${mediaFile.name}.cue"),
      )
    return candidates.firstOrNull { it.exists() && it.isFile && it.canRead() }
  }

  private fun resolveContentUriPath(
    context: android.content.Context,
    uri: android.net.Uri,
  ): String? {
    return runCatching {
      context.contentResolver.query(
        uri,
        arrayOf(android.provider.MediaStore.MediaColumns.DATA),
        null,
        null,
        null,
      )?.use { cursor ->
        val col = cursor.getColumnIndex(android.provider.MediaStore.MediaColumns.DATA)
        if (col >= 0 && cursor.moveToFirst()) cursor.getString(col) else null
      }
    }.getOrNull()
  }
}
