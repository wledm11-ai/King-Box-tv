package com.streambox.tv.subtitles

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * OpenSubtitles REST client (api.opensubtitles.com/api/v1), rebuilt from
 * the original repository. The API key comes from Settings only — no key
 * is baked into the app. Downloads are normalised to SRT (VTT/ASS
 * conversion, windows-1256 fallback for Arabic files) so the player can
 * attach them as a sidecar subtitle.
 */
class OpenSubtitlesRepository(private val apiKey: String) {

    companion object {
        private const val BASE_URL = "https://api.opensubtitles.com/api/v1"
        private const val USER_AGENT = "StreamBox v0.1.0"
        private const val CONNECT_TIMEOUT_MS = 12000
        private const val READ_TIMEOUT_MS = 20000
    }

    private fun languageCode(language: String): String =
        when (language.trim().lowercase()) {
            "arabic", "ar" -> "ar"
            "english", "en" -> "en"
            "french", "fr" -> "fr"
            "spanish", "es" -> "es"
            "german", "de" -> "de"
            "turkish", "tr" -> "tr"
            "italian", "it" -> "it"
            "portuguese", "pt" -> "pt"
            else -> language.trim().lowercase().take(2).ifBlank { "en" }
        }

    private fun cleanTitle(title: String): String {
        var cleaned = title
        cleaned = cleaned.replace(Regex("""\.(mkv|mp4|avi|mov|ts)$""", RegexOption.IGNORE_CASE), "")
        cleaned = cleaned.replace(Regex("""[\._]+"""), " ")
        cleaned = cleaned.replace(
            Regex(
                """\b(1080p|720p|2160p|4k|bluray|brrip|webrip|web-dl|hdtv|x264|x265|hevc|aac|dts)\b""",
                RegexOption.IGNORE_CASE
            ),
            " "
        )
        return cleaned.replace(Regex("""\s+"""), " ").trim()
    }

    private fun executeRequest(
        url: String,
        method: String,
        jsonBody: String? = null
    ): String {
        if (apiKey.isBlank()) {
            throw IllegalStateException(
                "OpenSubtitles API key is missing. Add it in Settings."
            )
        }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Api-Key", apiKey)
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            if (jsonBody != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { out ->
                    out.write(jsonBody.toByteArray(Charsets.UTF_8))
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: ""
            if (code !in 200..299) {
                throw IllegalStateException(
                    "OpenSubtitles HTTP $code" +
                        if (body.isNotBlank()) ": ${body.take(160)}" else ""
                )
            }
            return body
        } finally {
            conn.disconnect()
        }
    }

    suspend fun search(
        title: String,
        language: String,
        season: Int? = null,
        episode: Int? = null,
        year: Int? = null
    ): List<OnlineSubtitleItem> = withContext(Dispatchers.IO) {
        val params = ArrayList<String>()
        params.add("query=" + URLEncoder.encode(cleanTitle(title), "UTF-8"))
        params.add("languages=" + URLEncoder.encode(languageCode(language), "UTF-8"))
        if (season != null) params.add("season_number=$season")
        if (episode != null) params.add("episode_number=$episode")
        if (year != null && year > 0) params.add("year=$year")
        val url = BASE_URL + "/subtitles?" + params.joinToString("&")
        val raw = executeRequest(url, "GET")
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return@withContext emptyList()
        }
        val data = root.optJSONArray("data") ?: return@withContext emptyList()
        val out = ArrayList<OnlineSubtitleItem>()
        for (i in 0 until data.length()) {
            val item = data.optJSONObject(i) ?: continue
            val attrs = item.optJSONObject("attributes") ?: continue
            val files = attrs.optJSONArray("files")
            val fileObj = files?.optJSONObject(0)
            val fileId = fileObj?.optLong("file_id", -1L) ?: -1L
            if (fileId <= 0L) continue
            val fileName = fileObj?.optString("file_name")?.trim()
                ?.ifBlank { null } ?: "subtitle_$fileId.srt"
            val release = attrs.optString("release").trim().ifBlank { fileName }
            val lang = attrs.optString("language").trim()
                .ifBlank { languageCode(language) }
            out.add(
                OnlineSubtitleItem(
                    id = item.optString("id").ifBlank { "sub_$i" },
                    fileId = fileId.toString(),
                    title = fileName,
                    language = lang,
                    downloadCount = attrs.optInt("download_count", 0),
                    rating = attrs.optDouble("ratings", 0.0),
                    release = release,
                    format = detectFormat(fileName)
                )
            )
        }
        out.sortedByDescending { it.downloadCount }
    }

    suspend fun download(
        context: Context,
        item: OnlineSubtitleItem
    ): DownloadedSubtitle = withContext(Dispatchers.IO) {
        val payload = JSONObject()
        payload.put("file_id", item.fileId.toLongOrNull() ?: item.fileId)
        val metaRaw = executeRequest(
            BASE_URL + "/download",
            "POST",
            payload.toString()
        )
        val meta = try {
            JSONObject(metaRaw)
        } catch (e: Exception) {
            throw IllegalStateException("Invalid download response")
        }
        val link = meta.optString("link").trim()
        if (link.isBlank()) {
            throw IllegalStateException("No download link returned")
        }
        val bytes = downloadBytes(link)
        val srtText = normalizeToSrt(bytes)
            ?: throw IllegalStateException("Downloaded subtitle is not readable")
        val dir = File(context.cacheDir, "subtitles")
        if (!dir.exists()) dir.mkdirs()
        val safeName = item.title
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .removeSuffix(".srt").removeSuffix(".vtt").removeSuffix(".ass")
            .ifBlank { "subtitle_${item.fileId}" }
        val file = File(dir, "$safeName.srt")
        file.writeText(srtText, Charsets.UTF_8)
        DownloadedSubtitle(
            filePath = file.absolutePath,
            title = item.title,
            language = item.language
        )
    }

    suspend fun testConnection(): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext "Missing API key"
        }
        // A tiny search validates the key without needing a login.
        val url = BASE_URL + "/subtitles?query=test&languages=en"
        executeRequest(url, "GET")
        "Connected"
    }

    private fun downloadBytes(link: String): ByteArray {
        var currentUrl = link
        var redirects = 0
        while (true) {
            val conn = URL(currentUrl).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "GET"
                conn.instanceFollowRedirects = false
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.setRequestProperty("User-Agent", USER_AGENT)
                val code = conn.responseCode
                if (code in intArrayOf(301, 302, 303, 307, 308) && redirects < 5) {
                    val location = conn.getHeaderField("Location")
                    if (location.isNullOrBlank()) {
                        throw IllegalStateException("HTTP $code redirect without location")
                    }
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
                if (code !in 200..299) {
                    throw IllegalStateException("Subtitle download HTTP $code")
                }
                val stream = conn.inputStream
                    ?: throw IllegalStateException("Empty subtitle download")
                return stream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun detectFormat(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.endsWith(".vtt") -> "vtt"
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> "ass"
            else -> "srt"
        }
    }

    /**
     * Decode (UTF-8 strict, windows-1256 fallback for Arabic SRTs) and
     * convert VTT/ASS to SRT. Returns null when no timed cues are found.
     */
    private fun normalizeToSrt(bytes: ByteArray): String? {
        val text = decodeText(bytes).trimStart('\uFEFF')
        val converted = when {
            text.contains("WEBVTT", ignoreCase = true) -> vttToSrt(text)
            text.contains("[Script Info]", ignoreCase = true) -> assToSrt(text)
            else -> text
        }
        return if (converted.contains("-->")) converted else null
    }

    private fun decodeText(bytes: ByteArray): String {
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (e: CharacterCodingException) {
            String(bytes, Charset.forName("windows-1256"))
        }
    }

    private fun vttToSrt(text: String): String {
        val sb = StringBuilder()
        var index = 1
        val blocks = text.replace("\r\n", "\n").split(Regex("\n\n+"))
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }
                .filter { it.isNotEmpty() }
            val timingIndex = lines.indexOfFirst { it.contains("-->") }
            if (timingIndex < 0) continue
            val timing = lines[timingIndex]
                .replace('.', ',')
                .replace(Regex("""\s+(align|position|line|size|vertical):\S+"""), "")
            val cueText = lines.drop(timingIndex + 1)
                .joinToString("\n")
                .replace(Regex("<[^>]+>"), "")
            if (cueText.isBlank()) continue
            sb.append(index++).append('\n')
            sb.append(timing).append('\n')
            sb.append(cueText).append("\n\n")
        }
        return sb.toString()
    }

    private fun assToSrt(text: String): String {
        fun parseAssTime(value: String): Long {
            val parts = value.trim().split(":")
            if (parts.size != 3) return 0L
            val hours = parts[0].toLongOrNull() ?: 0L
            val minutes = parts[1].toLongOrNull() ?: 0L
            val secParts = parts[2].split(".")
            val seconds = secParts.getOrNull(0)?.toLongOrNull() ?: 0L
            val centis = secParts.getOrNull(1)?.padEnd(2, '0')?.take(2)
                ?.toLongOrNull() ?: 0L
            return ((hours * 60 + minutes) * 60 + seconds) * 1000 + centis * 10
        }

        fun formatSrtTime(ms: Long): String {
            val hours = ms / 3600000
            val minutes = (ms % 3600000) / 60000
            val seconds = (ms % 60000) / 1000
            val millis = ms % 1000
            return String.format(
                Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis
            )
        }

        val cues = ArrayList<Triple<Long, Long, String>>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("Dialogue:", ignoreCase = true)) continue
            // Format: Layer, Start, End, Style, Name, MarginL, MarginR,
            // MarginV, Effect, Text (text itself may contain commas).
            val fields = line.substringAfter(':').split(",", limit = 10)
            if (fields.size < 10) continue
            val cueText = fields[9]
                .replace(Regex("""\{[^}]*\}"""), "")
                .replace("\\N", "\n")
                .replace("\\n", "\n")
                .trim()
            if (cueText.isBlank()) continue
            cues.add(
                Triple(parseAssTime(fields[1]), parseAssTime(fields[2]), cueText)
            )
        }
        val sb = StringBuilder()
        cues.sortedBy { it.first }.forEachIndexed { i, cue ->
            sb.append(i + 1).append('\n')
            sb.append(formatSrtTime(cue.first))
                .append(" --> ")
                .append(formatSrtTime(cue.second))
                .append('\n')
            sb.append(cue.third).append("\n\n")
        }
        return sb.toString()
    }
}
