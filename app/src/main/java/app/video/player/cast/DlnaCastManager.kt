/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.video.player.cast

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.io.StringReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.concurrent.Executors

data class DlnaDevice(
  val udn: String,
  val friendlyName: String,
  val modelName: String?,
  val avTransportControlUrl: String,
)

object DlnaCastManager {
  private const val TAG = "DlnaCastManager"
  private const val SSDP_ADDR = "239.255.255.250"
  private const val SSDP_PORT = 1900

  private val _activeDevice = MutableStateFlow<DlnaDevice?>(null)
  val activeDevice: StateFlow<DlnaDevice?> = _activeDevice.asStateFlow()

  private var localServer: LocalCastHttpServer? = null

  suspend fun discoverDevices(
    timeoutMs: Long = 3000L,
    context: Context? = null,
  ): List<DlnaDevice> =
    withContext(Dispatchers.IO) {
      val wifiManager = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
      val multicastLock =
        runCatching {
          wifiManager?.createMulticastLock("mpvHz-dlna-ssdp")?.apply {
            setReferenceCounted(false)
            acquire()
          }
        }.getOrNull()

      val locations = linkedSetOf<String>()
      val searchTargets =
        listOf(
          "urn:schemas-upnp-org:device:MediaRenderer:1",
          "urn:schemas-upnp-org:service:AVTransport:1",
          "ssdp:all",
        )
      val queries =
        searchTargets.map { st ->
          (
            "M-SEARCH * HTTP/1.1\r\n" +
              "HOST: $SSDP_ADDR:$SSDP_PORT\r\n" +
              "MAN: \"ssdp:discover\"\r\n" +
              "MX: 2\r\n" +
              "ST: $st\r\n\r\n"
          ).toByteArray(Charsets.UTF_8)
        }

      try {
        val lanAddrs = findLanIpv4Addresses()
        val bindTargets: List<InetAddress?> =
          if (lanAddrs.isNotEmpty()) lanAddrs + null else listOf(null)
        val perSocketTimeout = (timeoutMs / bindTargets.size.coerceAtLeast(1)).coerceIn(1200L, 2500L)
        val groupAddr = InetAddress.getByName(SSDP_ADDR)

        for (bindAddr in bindTargets) {
          var socket: java.net.MulticastSocket? = null
          try {
            socket =
              if (bindAddr != null) {
                java.net.MulticastSocket(java.net.InetSocketAddress(bindAddr, 0))
              } else {
                java.net.MulticastSocket()
              }
            socket.soTimeout = 350
            socket.broadcast = true
            socket.timeToLive = 4
            if (bindAddr != null) {
              runCatching {
                NetworkInterface.getByInetAddress(bindAddr)?.let { socket.networkInterface = it }
              }
            }
            repeat(2) {
              for (query in queries) {
                runCatching {
                  socket.send(DatagramPacket(query, query.size, groupAddr, SSDP_PORT))
                }
              }
            }

            val deadline = System.currentTimeMillis() + perSocketTimeout
            val buf = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
              val resp = DatagramPacket(buf, buf.size)
              try {
                socket.receive(resp)
                val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                val loc =
                  text
                    .lineSequence()
                    .firstOrNull { it.startsWith("LOCATION:", ignoreCase = true) }
                    ?.substringAfter(':')
                    ?.trim()
                if (!loc.isNullOrBlank()) locations += loc
              } catch (_: SocketTimeoutException) {
                // Continue until deadline
              }
            }
          } catch (e: Exception) {
            Log.w(TAG, "SSDP discovery failed on ${bindAddr?.hostAddress ?: "default"}: ${e.message}")
          } finally {
            runCatching { socket?.close() }
          }
        }
      } finally {
        runCatching {
          if (multicastLock?.isHeld == true) multicastLock.release()
        }
      }

      Log.d(TAG, "Discovered ${locations.size} SSDP locations: $locations")
      val devices = locations.mapNotNull { loc -> runCatching { fetchAndParseDevice(loc) }.getOrNull() }.distinctBy { it.udn }
      Log.d(TAG, "Parsed ${devices.size} DLNA MediaRenderer devices")
      devices
    }

  private fun fetchAndParseDevice(locationUrl: String): DlnaDevice? {
    val url = URL(locationUrl)
    val conn =
      (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 2000
        readTimeout = 2000
      }
    val xml =
      try {
        if (conn.responseCode !in 200..299) return null
        conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      } finally {
        conn.disconnect()
      }

    var friendlyName: String? = null
    var modelName: String? = null
    var udn: String? = null
    var inService = false
    var currentServiceType: String? = null
    var currentControlUrl: String? = null
    var avControlUrl: String? = null

    val parser = XmlPullParserFactory.newInstance().newPullParser()
    parser.setInput(StringReader(xml))
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          when (parser.name.lowercase()) {
            "service" -> {
              inService = true
              currentServiceType = null
              currentControlUrl = null
            }
            "friendlyname" -> if (!inService && friendlyName == null) friendlyName = parser.nextText().trim()
            "modelname" -> if (!inService && modelName == null) modelName = parser.nextText().trim()
            "udn" -> if (!inService && udn == null) udn = parser.nextText().trim()
            "servicetype" -> if (inService) currentServiceType = parser.nextText().trim()
            "controlurl" -> if (inService) currentControlUrl = parser.nextText().trim()
          }
        }
        XmlPullParser.END_TAG -> {
          if (parser.name.equals("service", ignoreCase = true)) {
            if (currentServiceType?.contains("AVTransport", ignoreCase = true) == true &&
              !currentControlUrl.isNullOrBlank()
            ) {
              avControlUrl = currentControlUrl
            }
            inService = false
          }
        }
      }
      event = parser.next()
    }

    val controlPath = avControlUrl ?: return null
    val resolvedControlUrl = URL(url, controlPath).toString()
    return DlnaDevice(
      udn = udn ?: resolvedControlUrl,
      friendlyName = friendlyName ?: url.host,
      modelName = modelName,
      avTransportControlUrl = resolvedControlUrl,
    )
  }

  suspend fun castMedia(
    context: Context,
    device: DlnaDevice,
    mediaUri: String,
    title: String,
    mimeType: String? = null,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val streamUrl =
          if (mediaUri.startsWith("http://") || mediaUri.startsWith("https://")) {
            stopLocalServer()
            mediaUri
          } else {
            val lanIp = findLanIpv4Address() ?: throw IllegalStateException("Connect to Wi-Fi to cast local media")
            stopLocalServer()
            val server = LocalCastHttpServer(context.applicationContext, mediaUri, mimeType ?: guessMimeType(mediaUri))
            server.start()
            localServer = server
            "http://$lanIp:${server.port}/media"
          }

        val escapedUri = escapeXml(streamUrl)
        val escapedTitle = escapeXml(title.ifBlank { "mpvHz Player" })
        val didl =
          escapeXml(
            "<DIDL-Lite xmlns=\"urn:schemas-upnp-org:metadata-1-0/DIDL-Lite/\" " +
              "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
              "xmlns:upnp=\"urn:schemas-upnp-org:metadata-1-0/upnp/\">" +
              "<item id=\"0\" parentID=\"-1\" restricted=\"1\">" +
              "<dc:title>$escapedTitle</dc:title>" +
              "<res protocolInfo=\"http-get:*:${mimeType ?: guessMimeType(mediaUri)}:*\">$escapedUri</res>" +
              "<upnp:class>object.item.videoItem</upnp:class>" +
              "</item></DIDL-Lite>",
          )

        sendSoapAction(
          controlUrl = device.avTransportControlUrl,
          action = "SetAVTransportURI",
          bodyXml =
            "<u:SetAVTransportURI xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">" +
              "<InstanceID>0</InstanceID>" +
              "<CurrentURI>$escapedUri</CurrentURI>" +
              "<CurrentURIMetaData>$didl</CurrentURIMetaData>" +
              "</u:SetAVTransportURI>",
        )
        sendSoapAction(
          controlUrl = device.avTransportControlUrl,
          action = "Play",
          bodyXml =
            "<u:Play xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">" +
              "<InstanceID>0</InstanceID><Speed>1</Speed>" +
              "</u:Play>",
        )
        _activeDevice.value = device
      }
    }

  suspend fun pause(device: DlnaDevice): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        sendSoapAction(
          controlUrl = device.avTransportControlUrl,
          action = "Pause",
          bodyXml =
            "<u:Pause xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">" +
              "<InstanceID>0</InstanceID>" +
              "</u:Pause>",
        )
      }
    }

  suspend fun resume(device: DlnaDevice): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        sendSoapAction(
          controlUrl = device.avTransportControlUrl,
          action = "Play",
          bodyXml =
            "<u:Play xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">" +
              "<InstanceID>0</InstanceID><Speed>1</Speed>" +
              "</u:Play>",
        )
      }
    }

  suspend fun stop(): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val device = _activeDevice.value
        _activeDevice.value = null
        stopLocalServer()
        if (device != null) {
          sendSoapAction(
            controlUrl = device.avTransportControlUrl,
            action = "Stop",
            bodyXml =
              "<u:Stop xmlns:u=\"urn:schemas-upnp-org:service:AVTransport:1\">" +
                "<InstanceID>0</InstanceID>" +
                "</u:Stop>",
          )
        }
      }
    }

  private fun stopLocalServer() {
    runCatching { localServer?.stop() }
    localServer = null
  }

  private fun sendSoapAction(
    controlUrl: String,
    action: String,
    bodyXml: String,
  ) {
    val envelope =
      "<?xml version=\"1.0\" encoding=\"utf-8\"?>" +
        "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" " +
        "s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
        "<s:Body>$bodyXml</s:Body></s:Envelope>"
    val payload = envelope.toByteArray(Charsets.UTF_8)
    val conn =
      (URL(controlUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 3000
        readTimeout = 3000
        setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"")
        setRequestProperty("SOAPACTION", "\"urn:schemas-upnp-org:service:AVTransport:1#$action\"")
      }
    try {
      conn.outputStream.use { it.write(payload) }
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IllegalStateException("DLNA $action failed (HTTP $code)")
      }
    } finally {
      conn.disconnect()
    }
  }

  private fun findLanIpv4Addresses(): List<InetAddress> {
    val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
    val preferred = mutableListOf<InetAddress>()
    val others = mutableListOf<InetAddress>()
    for (iface in interfaces) {
      if (!iface.isUp || iface.isLoopback) continue
      val name = iface.name.lowercase()
      val isLanIface = name.startsWith("wlan") || name.startsWith("eth") || name.startsWith("ap")
      for (addr in iface.inetAddresses) {
        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
          if (isLanIface) preferred += addr else others += addr
        }
      }
    }
    return preferred + others
  }

  private fun findLanIpv4Address(): String? = findLanIpv4Addresses().firstOrNull()?.hostAddress

  private fun guessMimeType(uri: String): String {
    val ext = uri.substringBefore('?').substringAfterLast('.', "").lowercase()
    return when (ext) {
      "mp4", "m4v" -> "video/mp4"
      "mkv" -> "video/x-matroska"
      "webm" -> "video/webm"
      "avi" -> "video/x-msvideo"
      "mp3" -> "audio/mpeg"
      "flac" -> "audio/flac"
      "m4a", "aac" -> "audio/mp4"
      "wav" -> "audio/wav"
      else -> "video/*"
    }
  }

  private fun escapeXml(input: String): String =
    input
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&apos;")

  private class LocalCastHttpServer(
    private val context: Context,
    private val mediaUri: String,
    private val mimeType: String,
  ) {
    private val serverSocket = ServerSocket(0)
    private val pool = Executors.newCachedThreadPool()
    @Volatile private var running = true
    val port: Int = serverSocket.localPort

    fun start() {
      pool.execute {
        while (running && !serverSocket.isClosed) {
          val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
          pool.execute { handleClient(client) }
        }
      }
    }

    fun stop() {
      running = false
      runCatching { serverSocket.close() }
      pool.shutdownNow()
    }

    private fun handleClient(socket: Socket) {
      try {
        socket.use { s ->
          val input = BufferedInputStream(s.getInputStream())
          val headers = readHeaders(input) ?: return
          val firstLine = headers.firstOrNull().orEmpty()
          val isHead = firstLine.startsWith("HEAD", ignoreCase = true)
          val rangeHeader = headers.firstOrNull { it.startsWith("Range:", ignoreCase = true) }

          val out = s.getOutputStream()
          if (mediaUri.startsWith("content://")) {
            serveContentUri(Uri.parse(mediaUri), out, isHead)
          } else {
            val filePath = if (mediaUri.startsWith("file://")) Uri.parse(mediaUri).path ?: mediaUri else mediaUri
            serveFile(File(filePath), rangeHeader, out, isHead)
          }
        }
      } catch (e: Exception) {
        // Normal when a DLNA receiver closes the connection early (e.g. probe, seek, or stop).
        Log.d(TAG, "DLNA HTTP client closed: ${e.message}")
      }
    }

    private fun serveFile(
      file: File,
      rangeHeader: String?,
      out: OutputStream,
      isHead: Boolean,
    ) {
      if (!file.exists() || !file.isFile) {
        out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n".toByteArray())
        return
      }
      val total = file.length()
      var start = 0L
      var end = (total - 1).coerceAtLeast(0L)
      var partial = false

      if (rangeHeader != null) {
        val spec = rangeHeader.substringAfter("bytes=", "").trim()
        val parts = spec.split("-")
        val reqStart = parts.getOrNull(0)?.toLongOrNull()
        val reqEnd = parts.getOrNull(1)?.toLongOrNull()
        if (reqStart != null) {
          start = reqStart.coerceIn(0L, total - 1)
          end = (reqEnd ?: (total - 1)).coerceIn(start, total - 1)
          partial = true
        }
      }

      val length = (end - start + 1).coerceAtLeast(0L)
      val status = if (partial) "206 Partial Content" else "200 OK"
      val headerText =
        buildString {
          append("HTTP/1.1 $status\r\n")
          append("Content-Type: $mimeType\r\n")
          append("Accept-Ranges: bytes\r\n")
          append("Content-Length: $length\r\n")
          if (partial) append("Content-Range: bytes $start-$end/$total\r\n")
          append("Connection: close\r\n\r\n")
        }
      out.write(headerText.toByteArray(Charsets.UTF_8))
      if (isHead || length == 0L) return

      RandomAccessFile(file, "r").use { raf ->
        raf.seek(start)
        val buffer = ByteArray(64 * 1024)
        var remaining = length
        while (remaining > 0) {
          val read = raf.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
          if (read <= 0) break
          out.write(buffer, 0, read)
          remaining -= read
        }
      }
      out.flush()
    }

    private fun serveContentUri(
      uri: Uri,
      out: OutputStream,
      isHead: Boolean,
    ) {
      val headerText =
        "HTTP/1.1 200 OK\r\nContent-Type: $mimeType\r\nConnection: close\r\n\r\n"
      out.write(headerText.toByteArray(Charsets.UTF_8))
      if (isHead) return
      context.contentResolver.openInputStream(uri)?.use { stream ->
        stream.copyTo(out, 64 * 1024)
      }
      out.flush()
    }

    private fun readHeaders(input: InputStream): List<String>? {
      val baos = ByteArrayOutputStream()
      var prev = -1
      var curr: Int
      while (input.read().also { curr = it } != -1) {
        baos.write(curr)
        val bytes = baos.toByteArray()
        val n = bytes.size
        if (n >= 4 &&
          bytes[n - 4] == '\r'.code.toByte() &&
          bytes[n - 3] == '\n'.code.toByte() &&
          bytes[n - 2] == '\r'.code.toByte() &&
          bytes[n - 1] == '\n'.code.toByte()
        ) {
          return String(bytes, Charsets.UTF_8).lines().filter { it.isNotBlank() }
        }
        if (baos.size() > 8192) break
        prev = curr
      }
      return null
    }
  }
}
