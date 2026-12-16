package com.streambox.ui

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URLDecoder
import kotlin.concurrent.thread

data class QrSubscription(
    val type: String,
    val name: String,
    val serverUrl: String,
    val username: String,
    val password: String,
    val playlistUrl: String
)

/**
 * Phone pairing: the TV serves a small form page on the local network,
 * the phone scans the QR, fills the subscription, and posts it back.
 * Runs only while the QR dialog is open.
 */
class QrPairingServer(
    private val onReceived: (QrSubscription) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    @Volatile private var running = false

    fun start(): String? {
        val ip = localIpAddress() ?: return null
        val socket = ServerSocket(0)
        serverSocket = socket
        running = true
        thread(isDaemon = true) {
            while (running) {
                val client = runCatching { socket.accept() }.getOrNull()
                    ?: break
                thread(isDaemon = true) { handle(client) }
            }
        }
        return "http://$ip:${socket.localPort}/"
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handle(client: java.net.Socket) {
        client.soTimeout = 10_000
        client.use { socket ->
            val reader = BufferedReader(
                InputStreamReader(socket.getInputStream())
            )
            val requestLine = reader.readLine() ?: return
            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.lowercase().startsWith("content-length:")) {
                    contentLength = line.substringAfter(":")
                        .trim().toIntOrNull() ?: 0
                }
            }
            val out = socket.getOutputStream()
            if (requestLine.startsWith("POST")) {
                if (contentLength > 65_536) return
                val body = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = reader.read(body, read, contentLength - read)
                    if (n < 0) break
                    read += n
                }
                val params = String(body, 0, read).split("&")
                    .mapNotNull {
                        val parts = it.split("=", limit = 2)
                        if (parts.size == 2) {
                            parts[0] to URLDecoder.decode(parts[1], "UTF-8")
                        } else {
                            null
                        }
                    }.toMap()
                onReceived(
                    QrSubscription(
                        type = params["type"] ?: "xtream",
                        name = params["name"]?.ifBlank { "My Subscription" }
                            ?: "My Subscription",
                        serverUrl = params["server"] ?: "",
                        username = params["username"] ?: "",
                        password = params["password"] ?: "",
                        playlistUrl = params["playlist"] ?: ""
                    )
                )
                respond(out, successPage())
            } else {
                respond(out, formPage())
            }
        }
    }

    private fun respond(out: java.io.OutputStream, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        out.write(
            ("HTTP/1.1 200 OK\r\n" +
                "Content-Type: text/html; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray()
        )
        out.write(bytes)
        out.flush()
    }

    private fun localIpAddress(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull {
                it is Inet4Address && !it.isLoopbackAddress &&
                    it.isSiteLocalAddress
            }?.hostAddress
    }.getOrNull()

    private fun formPage(): String = """
        <!DOCTYPE html><html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Stream Box</title>
        <style>
        body{font-family:sans-serif;background:#0F0E22;color:#fff;
        margin:0;padding:24px}
        h1{font-size:22px}label{display:block;margin:14px 0 6px;
        color:#D5D2E6;font-size:14px}
        input,select{width:100%;padding:12px;border-radius:10px;
        border:1px solid #2EE6E0;background:#1A1438;color:#fff;
        font-size:16px;box-sizing:border-box}
        button{width:100%;padding:14px;margin-top:22px;border:0;
        border-radius:24px;background:linear-gradient(90deg,#2EE6E0,#E83FD8);
        color:#0B1020;font-size:17px;font-weight:bold}
        </style></head><body>
        <h1>STREAM BOX — Add subscription</h1>
        <form method="POST">
        <label>Type</label>
        <select name="type" id="type" onchange="toggle()">
        <option value="xtream">Xtream Codes</option>
        <option value="m3u">M3U Playlist</option></select>
        <label>Name</label>
        <input name="name" placeholder="My Subscription">
        <div id="xtream">
        <label>Server URL</label>
        <input name="server" placeholder="http://server:port">
        <label>Username</label><input name="username">
        <label>Password</label>
        <input name="password" type="password">
        </div>
        <div id="m3u" style="display:none">
        <label>Playlist URL</label>
        <input name="playlist" placeholder="http://.../playlist.m3u">
        </div>
        <button type="submit">Send to TV</button>
        </form>
        <script>
        function toggle(){
          var t=document.getElementById('type').value;
          document.getElementById('xtream').style.display=
            t=='xtream'?'block':'none';
          document.getElementById('m3u').style.display=
            t=='m3u'?'block':'none';
        }
        </script></body></html>
    """.trimIndent()

    private fun successPage(): String = """
        <!DOCTYPE html><html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Stream Box</title>
        <style>body{font-family:sans-serif;background:#0F0E22;color:#fff;
        text-align:center;padding:60px 24px}</style></head><body>
        <h1>Sent to TV ✓</h1>
        <p>Check your TV — the subscription is loading.</p>
        </body></html>
    """.trimIndent()
}

fun qrBitmap(content: String, size: Int = 512): Bitmap {
    val matrix = QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, size, size
    )
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bitmap.setPixel(
                x, y,
                if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            )
        }
    }
    return bitmap
}
