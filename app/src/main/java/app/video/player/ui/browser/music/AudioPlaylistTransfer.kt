package app.video.player.ui.browser.music

import android.content.Context
import android.net.Uri
import app.video.player.database.entities.PlaylistItemEntity
import app.video.player.database.repository.PlaylistItemInput
import app.video.player.database.repository.PlaylistRepository
import app.video.player.utils.media.M3UParseResult
import app.video.player.utils.media.M3UParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class AudioPlaylistExport(
  val version: Int = 1,
  val exportedAt: Long = System.currentTimeMillis(),
  val playlists: List<ExportedAudioPlaylist>,
)

@Serializable
data class ExportedAudioPlaylist(
  val name: String,
  val items: List<ExportedAudioPlaylistItem>,
)

@Serializable
data class ExportedAudioPlaylistItem(
  val filePath: String,
  val fileName: String,
)

data class AudioPlaylistImportResult(
  val playlistsImported: Int,
  val tracksMatched: Int,
  val tracksUnmatched: Int,
)

object AudioPlaylistTransfer {
  private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  fun buildJsonExport(playlistsWithItems: List<Pair<String, List<PlaylistItemEntity>>>): String {
    val payload = AudioPlaylistExport(
      playlists = playlistsWithItems.map { (name, items) ->
        ExportedAudioPlaylist(
          name = name,
          items = items.map { item ->
            ExportedAudioPlaylistItem(
              filePath = item.filePath,
              fileName = item.fileName,
            )
          },
        )
      },
    )
    return json.encodeToString(payload)
  }

  fun buildM3uExport(
    items: List<PlaylistItemEntity>,
    songsByPath: Map<String, MusicSong>,
  ): String = buildString {
    appendLine("#EXTM3U")
    items.forEach { item ->
      val song = songsByPath[item.filePath]
      val durationSec = song?.durationMs?.let { if (it > 0) it / 1000L else -1L } ?: -1L
      val title = song?.title?.takeIf { it.isNotBlank() } ?: item.fileName
      appendLine("#EXTINF:$durationSec,$title")
      appendLine(item.filePath)
    }
  }

  suspend fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
          stream.bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write(content)
          }
        } ?: error("Unable to open output stream")
      }
    }

  suspend fun importFromUri(
    context: Context,
    uri: Uri,
    allSongs: List<MusicSong>,
    playlistRepository: PlaylistRepository,
  ): Result<AudioPlaylistImportResult> = withContext(Dispatchers.IO) {
    runCatching {
      val content = context.contentResolver.openInputStream(uri)?.use { stream ->
        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      } ?: error("Unable to read selected file")

      val trimmed = content.trimStart()
      val songsByPath = allSongs.associateBy { it.path }
      val songsByFileName = allSongs.groupBy { File(it.path).name.lowercase() }

      if (trimmed.startsWith("{")) {
        importJson(trimmed, songsByPath, songsByFileName, playlistRepository)
      } else {
        importM3u(uri, content, songsByPath, songsByFileName, playlistRepository)
      }
    }
  }

  private suspend fun importJson(
    content: String,
    songsByPath: Map<String, MusicSong>,
    songsByFileName: Map<String, List<MusicSong>>,
    playlistRepository: PlaylistRepository,
  ): AudioPlaylistImportResult {
    val parsed = json.decodeFromString<AudioPlaylistExport>(content)
    var playlistsImported = 0
    var tracksMatched = 0
    var tracksUnmatched = 0

    for (playlist in parsed.playlists) {
      val name = playlist.name.trim()
      if (name.isEmpty()) continue

      val targetPlaylistId = if (name.equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true)) {
        playlistRepository.getOrCreateFavoritesPlaylist(isAudio = true).id
      } else {
        playlistRepository.createPlaylist(name, isAudio = true).toInt()
      }

      val inputs = mutableListOf<PlaylistItemInput>()
      for (item in playlist.items) {
        val matched = resolveSong(item.filePath, item.fileName, songsByPath, songsByFileName)
        if (matched != null) {
          inputs += PlaylistItemInput(filePath = matched.path, fileName = File(matched.path).name)
          tracksMatched++
        } else {
          tracksUnmatched++
        }
      }

      if (inputs.isNotEmpty()) {
        playlistRepository.addItemsToPlaylist(targetPlaylistId, inputs)
      }
      playlistsImported++
    }

    return AudioPlaylistImportResult(
      playlistsImported = playlistsImported,
      tracksMatched = tracksMatched,
      tracksUnmatched = tracksUnmatched,
    )
  }

  private suspend fun importM3u(
    uri: Uri,
    content: String,
    songsByPath: Map<String, MusicSong>,
    songsByFileName: Map<String, List<MusicSong>>,
    playlistRepository: PlaylistRepository,
  ): AudioPlaylistImportResult {
    val parsed = M3UParser.parseContent(content = content, sourceUrl = uri.toString())
    val items = when (parsed) {
      is M3UParseResult.Success -> parsed.items
      is M3UParseResult.Error -> error(parsed.message)
    }

    val rawName = (parsed as M3UParseResult.Success).playlistName
      .takeIf { it.isNotBlank() && it != "M3U Playlist" }
      ?: uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it.isNotBlank() }
      ?: "Imported Playlist"

    val targetPlaylistId = playlistRepository.createPlaylist(rawName, isAudio = true).toInt()
    val inputs = mutableListOf<PlaylistItemInput>()
    var tracksMatched = 0
    var tracksUnmatched = 0

    for (item in items) {
      val fileName = item.title?.takeIf { it.isNotBlank() } ?: File(item.url).name
      val matched = resolveSong(item.url, fileName, songsByPath, songsByFileName)
      if (matched != null) {
        inputs += PlaylistItemInput(filePath = matched.path, fileName = File(matched.path).name)
        tracksMatched++
      } else {
        tracksUnmatched++
      }
    }

    if (inputs.isNotEmpty()) {
      playlistRepository.addItemsToPlaylist(targetPlaylistId, inputs)
    }

    return AudioPlaylistImportResult(
      playlistsImported = 1,
      tracksMatched = tracksMatched,
      tracksUnmatched = tracksUnmatched,
    )
  }

  private fun resolveSong(
    filePath: String,
    fileName: String,
    songsByPath: Map<String, MusicSong>,
    songsByFileName: Map<String, List<MusicSong>>,
  ): MusicSong? {
    songsByPath[filePath]?.let { return it }
    val normalizedName = File(filePath).name.ifBlank { fileName }.lowercase()
    return songsByFileName[normalizedName]?.firstOrNull()
  }
}
