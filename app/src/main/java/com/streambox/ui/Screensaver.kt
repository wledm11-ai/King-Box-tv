package com.streambox.ui

import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URL
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Screensaver settings, stored separately from the main settings. */
object ScreensaverPrefs {
    private fun prefs(context: Context) =
        context.getSharedPreferences("streambox_screensaver", Context.MODE_PRIVATE)

    /** Minutes of inactivity before it starts; 0 = never. */
    fun delayMinutes(context: Context): Int =
        prefs(context).getInt("delay_min", 10)

    fun setDelayMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt("delay_min", minutes).apply()
    }

    fun showSubscription(context: Context): Boolean =
        prefs(context).getBoolean("show_subscription", true)

    fun setShowSubscription(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_subscription", value).apply()
    }

    fun showTmdb(context: Context): Boolean =
        prefs(context).getBoolean("show_tmdb", true)

    fun setShowTmdb(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_tmdb", value).apply()
    }

    fun showCustomPhotos(context: Context): Boolean =
        prefs(context).getBoolean("show_custom", true)

    fun setShowCustomPhotos(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_custom", value).apply()
    }

    fun showWeather(context: Context): Boolean =
        prefs(context).getBoolean("show_weather", true)

    fun setShowWeather(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_weather", value).apply()
    }

    fun showClock(context: Context): Boolean =
        prefs(context).getBoolean("show_clock", true)

    fun setShowClock(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_clock", value).apply()
    }
}

/** Live state shared between the root, the players and the overlay. */
object ScreensaverState {
    var lastInteractionMs by mutableLongStateOf(System.currentTimeMillis())
    var visible by mutableStateOf(false)
    var playingCount by mutableIntStateOf(0)

    fun touch() {
        lastInteractionMs = System.currentTimeMillis()
    }
}

data class ScreensaverSlide(
    val imageUrl: String,
    val title: String,
    val rating: Double,
    val year: String
)

/**
 * Family filter: a title or folder containing any of these words
 * (English or Arabic) never reaches the screensaver. TMDB items
 * flagged adult are dropped before this check as well.
 */
private val blockedWords = listOf(
    "adult", "xxx", "porn", "erotic", "erotica", "nude", "nudity",
    "sex", "sexy", "sexual", "playboy", "penthouse", "hustler",
    "hardcore", "softcore", "fetish", "bdsm", "strip", "stripper",
    "escort", "hooker", "prostitut", "milf", "onlyfans", "camgirl",
    "lesbian", "gay porn", "18+", "+18", "x-rated", "rated x",
    "للكبار", "اباحي", "إباحي", "جنس", "جنسي", "عاري", "عري",
    "فضيحة", "مثير", "اغراء", "إغراء", "رقص شرقي", "بدون حذف"
)

fun isFamilySafe(title: String, category: String = ""): Boolean {
    val text = (title + " " + category).lowercase()
    return blockedWords.none { word ->
        if (word.all { it.isLetter() && it.code < 128 }) {
            // Whole-word match for Latin words so "Sex" blocks but
            // "Essex" or "Sexton" do not.
            Regex("(?<![a-z])" + Regex.escape(word) + "(?![a-z])")
                .containsMatchIn(text)
        } else {
            text.contains(word)
        }
    }
}

data class WeatherInfo(val city: String, val tempC: Double, val code: Int)

fun weatherLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1, 2 -> "Partly cloudy"
    3 -> "Cloudy"
    45, 48 -> "Fog"
    51, 53, 55, 56, 57 -> "Drizzle"
    61, 63, 65, 66, 67, 80, 81, 82 -> "Rain"
    71, 73, 75, 77, 85, 86 -> "Snow"
    95, 96, 99 -> "Thunderstorm"
    else -> ""
}

/**
 * Current weather for wherever the box is, detected from its public
 * IP (city level only). No API key needed for either service.
 */
suspend fun fetchWeather(): WeatherInfo? = withContext(Dispatchers.IO) {
    runCatching {
        val ipJson = httpGetJson(
            "http://ip-api.com/json/?fields=status,city,lat,lon"
        ) ?: return@runCatching null
        if (ipJson.optString("status") != "success") return@runCatching null
        val city = ipJson.optString("city")
        val lat = ipJson.optDouble("lat")
        val lon = ipJson.optDouble("lon")
        val weather = httpGetJson(
            "https://api.open-meteo.com/v1/forecast?latitude=$lat" +
                "&longitude=$lon&current=temperature_2m,weather_code"
        ) ?: return@runCatching null
        val current = weather.optJSONObject("current")
            ?: return@runCatching null
        WeatherInfo(
            city = city,
            tempC = current.optDouble("temperature_2m"),
            code = current.optInt("weather_code")
        )
    }.getOrNull()
}

private fun httpGetJson(url: String): JSONObject? {
    val conn = URL(url).openConnection() as HttpURLConnection
    conn.connectTimeout = 8_000
    conn.readTimeout = 10_000
    conn.setRequestProperty("Accept", "application/json")
    if (conn.responseCode !in 200..299) return null
    val text = conn.inputStream.bufferedReader().use { it.readText() }
    return JSONObject(text)
}

/** Folder holding the user's own screensaver photos. */
fun screensaverPhotoDir(context: Context): File =
    File(context.filesDir, "screensaver_photos").apply { mkdirs() }

fun customPhotoFiles(context: Context): List<File> =
    screensaverPhotoDir(context)
        .listFiles { file -> file.isFile && file.length() > 0 }
        ?.sortedBy { it.name }
        ?: emptyList()

/**
 * QR photo upload: the TV serves a small page, the phone picks
 * photos, they are sent as base64 and saved on the box.
 * Runs only while the upload dialog is open.
 */
class PhotoUploadServer(
    private val context: Context,
    private val onSaved: () -> Unit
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
        client.soTimeout = 30_000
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
                // One photo, capped at roughly 12 MB of base64.
                if (contentLength in 1..16_000_000) {
                    val body = CharArray(contentLength)
                    var read = 0
                    while (read < contentLength) {
                        val n = reader.read(body, read, contentLength - read)
                        if (n < 0) break
                        read += n
                    }
                    val data = String(body, 0, read)
                        .substringAfter(",", "")
                    if (data.isNotBlank()) {
                        runCatching {
                            val bytes = Base64.decode(data, Base64.DEFAULT)
                            val file = File(
                                screensaverPhotoDir(context),
                                "photo_${System.currentTimeMillis()}.jpg"
                            )
                            file.writeBytes(bytes)
                            onSaved()
                        }
                    }
                }
                respond(out, "OK")
            } else {
                respond(out, uploadPage())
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

    private fun uploadPage(): String = """
        <!DOCTYPE html>
        <html><head><meta name="viewport"
        content="width=device-width, initial-scale=1">
        <title>Stream Box Photos</title>
        <style>
        body{background:#0F0E22;color:#fff;font-family:sans-serif;
        text-align:center;padding:32px 18px}
        h1{font-size:24px} p{color:#D5D2E6}
        label{display:inline-block;background:#2EE6E0;color:#0B1020;
        font-weight:bold;padding:16px 28px;border-radius:28px;
        font-size:18px;margin-top:18px}
        input{display:none} #status{margin-top:22px;color:#2EE6E0}
        </style></head><body>
        <h1>STREAM BOX</h1>
        <p>Choose photos for the screensaver.<br>
        اختر صوراً لشاشة التوقف</p>
        <label for="picker">Choose photos / اختر الصور</label>
        <input id="picker" type="file" accept="image/*" multiple>
        <div id="status"></div>
        <script>
        document.getElementById('picker').addEventListener('change',
        async function(e){
          var files = e.target.files;
          var status = document.getElementById('status');
          for (var i = 0; i < files.length; i++) {
            status.textContent = 'Sending ' + (i+1) + ' / ' +
              files.length + ' ...';
            var data = await new Promise(function(resolve){
              var r = new FileReader();
              r.onload = function(){ resolve(r.result); };
              r.readAsDataURL(files[i]);
            });
            await fetch('/upload', {method:'POST', body:data});
          }
          status.textContent = 'Done ✓ تم الإرسال';
        });
        </script></body></html>
    """.trimIndent()
}

private fun localIpAddress(): String? = runCatching {
    NetworkInterface.getNetworkInterfaces().toList()
        .flatMap { it.inetAddresses.toList() }
        .firstOrNull {
            it is Inet4Address && !it.isLoopbackAddress &&
                it.isSiteLocalAddress
        }?.hostAddress
}.getOrNull()
