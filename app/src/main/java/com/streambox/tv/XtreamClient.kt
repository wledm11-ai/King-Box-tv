package com.streambox.tv

import android.util.JsonReader
import android.util.JsonToken
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Shared HTTP fetch used by the Xtream and M3U clients: manual redirect
 * following (providers often redirect http -> https or to a CDN host),
 * VLC user-agent (many panels reject unknown agents), generous read
 * timeout for huge catalogues.
 *
 * Large responses are consumed as a stream via [withStream] so the whole
 * body is never held in memory (huge provider catalogues OOM'd the app
 * when read as text + org.json arrays). [fetchText] is only for small
 * responses (auth, series info, vod info).
 */
internal object HttpFetch {

    private const val USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"
    private const val CONNECT_TIMEOUT_MS = 10000
    private const val READ_TIMEOUT_MS = 45000

    fun <T> withStream(targetUrl: String, block: (InputStream) -> T): T {
        var currentUrl = targetUrl
        var redirects = 0
        var browserUaRetry = false
        while (true) {
            val conn = URL(currentUrl).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.instanceFollowRedirects = false
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty(
                "User-Agent",
                if (browserUaRetry) {
                    "Mozilla/5.0 (Linux; Android 12; Shield Android TV) " +
                        "AppleWebKit/537.36 (KHTML, like Gecko) " +
                        "Chrome/120.0 Safari/537.36"
                } else {
                    USER_AGENT
                }
            )
            conn.setRequestProperty("Accept", "*/*")
            val code = conn.responseCode
            if (code in intArrayOf(301, 302, 303, 307, 308) && redirects < 5) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("HTTP $code redirect without location")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                redirects++
                continue
            }
            try {
                if (code !in 200..299) {
                    if (!browserUaRetry && code != 401 && code != 404) {
                        browserUaRetry = true
                        conn.disconnect()
                        continue
                    }
                    throw IllegalStateException(
                        "HTTP $code — check the URL, port and subscription"
                    )
                }
                val stream = conn.inputStream
                    ?: throw IllegalStateException("Empty response")
                return stream.use { block(it) }
            } finally {
                conn.disconnect()
            }
        }
    }

    fun fetchText(targetUrl: String): String = withStream(targetUrl) { stream ->
        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
            reader.readText().trimStart('\uFEFF')
        }
    }
}

/** URL helpers rebuilt from the original XtreamUrlHelper. */
internal object XtreamUrls {

    fun normalizeServerUrl(rawUrl: String): String {
        var trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed = "http://$trimmed"
        }
        val playerApiIdx = trimmed.indexOf("/player_api.php", ignoreCase = true)
        if (playerApiIdx > 0) trimmed = trimmed.substring(0, playerApiIdx)
        val getPhpIdx = trimmed.indexOf("/get.php", ignoreCase = true)
        if (getPhpIdx > 0) trimmed = trimmed.substring(0, getPhpIdx)
        return trimmed.trimEnd('/')
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8")

    fun playerApiUrl(
        serverUrl: String,
        username: String,
        password: String,
        action: String? = null,
        extraParams: Map<String, String> = emptyMap()
    ): String {
        val base = normalizeServerUrl(serverUrl) +
            "/player_api.php?username=" + encode(username.trim()) +
            "&password=" + encode(password)
        val sb = StringBuilder(base)
        if (!action.isNullOrBlank()) {
            sb.append("&action=").append(encode(action))
        }
        for ((key, value) in extraParams) {
            sb.append("&").append(encode(key)).append("=").append(encode(value))
        }
        return sb.toString()
    }

    fun liveStreamUrl(
        serverUrl: String,
        username: String,
        password: String,
        streamId: String
    ): String = normalizeServerUrl(serverUrl) + "/live/" +
        encode(username.trim()) + "/" + encode(password) + "/" + streamId + ".m3u8"

    fun movieStreamUrl(
        serverUrl: String,
        username: String,
        password: String,
        streamId: String,
        extension: String
    ): String = normalizeServerUrl(serverUrl) + "/movie/" +
        encode(username.trim()) + "/" + encode(password) + "/" + streamId +
        extensionSuffix(extension)

    fun seriesStreamUrl(
        serverUrl: String,
        username: String,
        password: String,
        episodeId: String,
        extension: String
    ): String = normalizeServerUrl(serverUrl) + "/series/" +
        encode(username.trim()) + "/" + encode(password) + "/" + episodeId +
        extensionSuffix(extension)

    private fun extensionSuffix(extension: String): String {
        val ext = extension.trim().removePrefix(".")
        return if (ext.isBlank()) ".mp4" else ".$ext"
    }
}

/**
 * Xtream Codes player_api client. The big category/stream lists are
 * stream-parsed with [JsonReader] straight off the HTTP stream and
 * reading stops at the caps, so a huge catalogue never materialises as
 * response text + a JSONArray in memory. Caps keep the retained lists
 * bounded on the Shield.
 */
internal object XtreamClient {

    const val MAX_CHANNELS = 60000
    const val MAX_MOVIES = 120000
    const val MAX_SERIES = 60000
    private const val MAX_CATEGORIES = 10000

    private fun scalar(obj: JSONObject, key: String): String {
        if (!obj.has(key) || obj.isNull(key)) return ""
        return obj.optString(key).trim()
    }

    private fun formatExpiry(raw: String): String {
        if (raw.isBlank()) return ""
        val epoch = raw.toLongOrNull()
        if (epoch != null && epoch > 0) {
            val millis = if (epoch > 9999999999L) epoch else epoch * 1000
            return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                .format(Date(millis))
        }
        return raw
    }

    fun parseAccountInfo(raw: String): AccountInfo {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) {
            throw IllegalStateException("Invalid server response")
        }
        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            throw IllegalStateException("Invalid server response")
        }
        val userInfo = root.optJSONObject("user_info")
            ?: throw IllegalStateException("Login failed: check server, username and password")
        val auth = userInfo.optInt("auth", 0)
        val status = scalar(userInfo, "status")
        if (auth == 0 && status.isBlank()) {
            throw IllegalStateException("Login failed: check username and password")
        }
        return AccountInfo(
            status = status.ifBlank { "Active" },
            expiryDate = formatExpiry(scalar(userInfo, "exp_date")),
            maxConnections = scalar(userInfo, "max_connections").toIntOrNull(),
            activeConnections = scalar(userInfo, "active_connections").toIntOrNull(),
            isTrial = scalar(userInfo, "is_trial") == "1"
        )
    }

    suspend fun test(server: String, username: String, password: String): AccountInfo =
        withContext(Dispatchers.IO) {
            val url = XtreamUrls.playerApiUrl(server, username, password)
            parseAccountInfo(HttpFetch.fetchText(url))
        }

    // ---------------------------------------------------- streaming JSON

    /** JsonReader over [stream], skipping a UTF-8 BOM if present. */
    private fun jsonReader(stream: InputStream): JsonReader {
        val buffered = BufferedInputStream(stream, 64 * 1024)
        buffered.mark(3)
        val bom = ByteArray(3)
        val read = buffered.read(bom)
        val isBom = read == 3 &&
            bom[0] == 0xEF.toByte() && bom[1] == 0xBB.toByte() &&
            bom[2] == 0xBF.toByte()
        if (!isBom) buffered.reset()
        return JsonReader(InputStreamReader(buffered, Charsets.UTF_8))
    }

    /** Reads one scalar value as text; nested values are skipped. */
    private fun readScalar(reader: JsonReader): String = when (reader.peek()) {
        JsonToken.STRING, JsonToken.NUMBER -> reader.nextString().trim()
        JsonToken.BOOLEAN -> reader.nextBoolean().toString()
        JsonToken.NULL -> {
            reader.nextNull()
            ""
        }
        else -> {
            reader.skipValue()
            ""
        }
    }

    /**
     * Reads one JSON object, keeping only [wantedKeys] scalar fields.
     * Everything else (nested info/backdrop arrays etc.) is skipped
     * without allocating.
     */
    private fun readFields(
        reader: JsonReader,
        wantedKeys: Set<String>
    ): Map<String, String> {
        val fields = HashMap<String, String>(wantedKeys.size)
        reader.beginObject()
        while (reader.hasNext()) {
            val key = reader.nextName()
            if (key in wantedKeys) {
                fields[key] = readScalar(reader)
            } else {
                reader.skipValue()
            }
        }
        reader.endObject()
        return fields
    }

    /**
     * Streams a top-level JSON array from [url], transforming each object
     * with [transform] (return null to drop it) and stopping as soon as
     * [cap] items are kept — the rest of the body is never read.
     * A non-array or unparseable body yields an empty list, matching the
     * old fetchArray behaviour.
     */
    private fun <T> streamArray(
        url: String,
        cap: Int,
        wantedKeys: Set<String>,
        transform: (Map<String, String>) -> T?
    ): List<T> {
        return try {
            HttpFetch.withStream(url) { stream ->
                val reader = jsonReader(stream)
                if (reader.peek() != JsonToken.BEGIN_ARRAY) {
                    return@withStream emptyList()
                }
                val out = ArrayList<T>()
                reader.beginArray()
                while (reader.hasNext() && out.size < cap) {
                    if (reader.peek() != JsonToken.BEGIN_OBJECT) {
                        reader.skipValue()
                        continue
                    }
                    val item = transform(readFields(reader, wantedKeys))
                    if (item != null) out.add(item)
                }
                // Cap reached or array exhausted: close without draining
                // the remainder of a huge response.
                runCatching { reader.close() }
                out
            }
        } catch (e: OutOfMemoryError) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun fetchCategories(
        server: String,
        username: String,
        password: String,
        action: String,
        kind: IPTVContentKind,
        sourceId: String
    ): List<Category> = streamArray(
        url = XtreamUrls.playerApiUrl(server, username, password, action),
        cap = MAX_CATEGORIES,
        wantedKeys = setOf("category_id", "category_name")
    ) { fields ->
        val id = fields["category_id"].orEmpty()
        val name = fields["category_name"].orEmpty()
        if (id.isBlank() || name.isBlank()) {
            null
        } else {
            Category(
                id = id,
                name = name,
                kind = kind,
                sourceId = sourceId,
                sourceType = IPTVSourceType.XTREAM
            )
        }
    }

    private fun categoryNameMap(categories: List<Category>): Map<String, String> =
        categories.associate { it.id to it.name }

    /** id -> same id instance, so 30k items share category id strings. */
    private fun canonicalCategoryIds(
        categories: List<Category>
    ): Map<String, String> = categories.associate { it.id to it.id }

    suspend fun fetchCatalogue(source: IPTVSource, password: String): Catalogue =
        withContext(Dispatchers.IO) {
            val server = XtreamUrls.normalizeServerUrl(source.serverUrl)
            val user = source.username
            if (server.isBlank() || user.isBlank() || password.isBlank()) {
                throw IllegalStateException("Missing Xtream server, username or password")
            }

            // Auth first: a bad login should fail fast with a clear message.
            CatalogueState.progress = "Signing in…"
            val accountInfo = parseAccountInfo(
                HttpFetch.fetchText(XtreamUrls.playerApiUrl(server, user, password))
            )

            CatalogueState.progress = "Loading categories…"
            val categoryResults = coroutineScope {
                val live = async(Dispatchers.IO) {
                    fetchCategories(
                        server, user, password,
                        "get_live_categories", IPTVContentKind.LIVE, source.id
                    )
                }
                val movies = async(Dispatchers.IO) {
                    fetchCategories(
                        server, user, password,
                        "get_vod_categories", IPTVContentKind.MOVIE, source.id
                    )
                }
                val series = async(Dispatchers.IO) {
                    fetchCategories(
                        server, user, password,
                        "get_series_categories", IPTVContentKind.SERIES, source.id
                    )
                }
                Triple(live.await(), movies.await(), series.await())
            }
            val liveCategories = categoryResults.first
            val movieCategories = categoryResults.second
            val seriesCategories = categoryResults.third
            val liveNames = categoryNameMap(liveCategories)
            val movieNames = categoryNameMap(movieCategories)
            val seriesNames = categoryNameMap(seriesCategories)
            val liveIds = canonicalCategoryIds(liveCategories)
            val movieIds = canonicalCategoryIds(movieCategories)
            val seriesIds = canonicalCategoryIds(seriesCategories)

            CatalogueState.progress = "Loading channels, movies and series…"
            val streamResults = coroutineScope {
            val channelsDeferred = async(Dispatchers.IO) { streamArray(
                url = XtreamUrls.playerApiUrl(
                    server, user, password, "get_live_streams"
                ),
                cap = MAX_CHANNELS,
                wantedKeys = setOf(
                    "stream_id", "name", "category_id", "category_name",
                    "epg_channel_id", "stream_icon"
                )
            ) { fields ->
                val streamId = fields["stream_id"].orEmpty()
                val name = fields["name"].orEmpty()
                if (streamId.isBlank() || name.isBlank()) {
                    null
                } else {
                    val categoryId = fields["category_id"].orEmpty()
                    LiveChannel(
                        id = streamId,
                        name = name,
                        streamUrl = XtreamUrls.liveStreamUrl(
                            server, user, password, streamId
                        ),
                        sourceId = source.id,
                        sourceType = IPTVSourceType.XTREAM,
                        categoryId = liveIds[categoryId] ?: categoryId,
                        groupTitle = liveNames[categoryId]
                            ?: fields["category_name"].orEmpty(),
                        tvgId = fields["epg_channel_id"].orEmpty(),
                        tvgName = name,
                        tvgLogo = fields["stream_icon"].orEmpty()
                    )
                }
            }

            }
            val moviesDeferred = async(Dispatchers.IO) { streamArray(
                url = XtreamUrls.playerApiUrl(
                    server, user, password, "get_vod_streams"
                ),
                cap = MAX_MOVIES,
                wantedKeys = setOf(
                    "stream_id", "name", "category_id", "category_name",
                    "container_extension", "stream_icon", "rating", "added"
                )
            ) { fields ->
                val streamId = fields["stream_id"].orEmpty()
                val name = fields["name"].orEmpty()
                if (streamId.isBlank() || name.isBlank()) {
                    null
                } else {
                    val categoryId = fields["category_id"].orEmpty()
                    val ext = fields["container_extension"]
                        .orEmpty().ifBlank { "mp4" }
                    Movie(
                        id = streamId,
                        title = name,
                        streamUrl = XtreamUrls.movieStreamUrl(
                            server, user, password, streamId, ext
                        ),
                        sourceId = source.id,
                        sourceType = IPTVSourceType.XTREAM,
                        categoryId = movieIds[categoryId] ?: categoryId,
                        groupTitle = movieNames[categoryId]
                            ?: fields["category_name"].orEmpty(),
                        posterUrl = fields["stream_icon"].orEmpty(),
                        year = extractYear(name),
                        rating = fields["rating"].orEmpty(),
                        containerExtension = ext,
                        addedEpochSec = fields["added"]
                            .orEmpty().toLongOrNull() ?: 0L
                    )
                }
            }

            }
            val seriesDeferred = async(Dispatchers.IO) { streamArray(
                url = XtreamUrls.playerApiUrl(server, user, password, "get_series"),
                cap = MAX_SERIES,
                wantedKeys = setOf(
                    "series_id", "name", "category_id", "category_name",
                    "cover", "plot", "releaseDate", "release_date",
                    "rating", "last_modified", "added"
                )
            ) { fields ->
                val seriesId = fields["series_id"].orEmpty()
                val name = fields["name"].orEmpty()
                if (seriesId.isBlank() || name.isBlank()) {
                    null
                } else {
                    val categoryId = fields["category_id"].orEmpty()
                    Series(
                        id = seriesId,
                        title = name,
                        sourceId = source.id,
                        sourceType = IPTVSourceType.XTREAM,
                        categoryId = seriesIds[categoryId] ?: categoryId,
                        groupTitle = seriesNames[categoryId]
                            ?: fields["category_name"].orEmpty(),
                        posterUrl = fields["cover"].orEmpty(),
                        plot = fields["plot"].orEmpty(),
                        releaseDate = fields["releaseDate"].orEmpty()
                            .ifBlank { fields["release_date"].orEmpty() },
                        rating = fields["rating"].orEmpty(),
                        addedEpochSec = fields["last_modified"]
                            .orEmpty().toLongOrNull()
                            ?: fields["added"].orEmpty().toLongOrNull() ?: 0L
                    )
                }
            }

            }
            val channels = channelsDeferred.await()
            CatalogueState.progress =
                "Channels loaded: ${channels.size}. Loading movies…"
            val movies = moviesDeferred.await()
            CatalogueState.progress =
                "Movies loaded: ${movies.size}. Loading series…"
            val seriesList = seriesDeferred.await()
            CatalogueState.progress =
                "Series loaded: ${seriesList.size}. Finishing…"
            Triple(channels, movies, seriesList)
            }
            val channels = streamResults.first
            val movies = streamResults.second
            val seriesList = streamResults.third

            val updatedSource = source.copy(
                serverUrl = server,
                connectionStatus = IPTVConnectionStatus.CONNECTED,
                lastStatusMessage = "Connected",
                lastUpdatedEpochMs = System.currentTimeMillis(),
                accountInfo = accountInfo
            )
            Catalogue(
                source = updatedSource,
                liveCategories = liveCategories,
                movieCategories = movieCategories,
                seriesCategories = seriesCategories,
                channels = channels,
                movies = movies,
                series = seriesList,
                loadedAtEpochMs = System.currentTimeMillis()
            )
        }

    suspend fun fetchEpisodes(
        source: IPTVSource,
        password: String,
        series: Series
    ): List<Episode> = withContext(Dispatchers.IO) {
        val server = XtreamUrls.normalizeServerUrl(source.serverUrl)
        val url = XtreamUrls.playerApiUrl(
            server, source.username, password,
            action = "get_series_info",
            extraParams = mapOf("series_id" to series.id)
        )
        val raw = HttpFetch.fetchText(url).trim()
        if (!raw.startsWith("{")) return@withContext emptyList()
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return@withContext emptyList()
        }
        val episodesObj = root.optJSONObject("episodes")
            ?: return@withContext emptyList()
        val out = ArrayList<Episode>()
        val seasonKeys = episodesObj.keys()
        while (seasonKeys.hasNext()) {
            val seasonKey = seasonKeys.next()
            val seasonNum = seasonKey.toIntOrNull() ?: 1
            val arr = episodesObj.optJSONArray(seasonKey) ?: continue
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val episodeId = scalar(obj, "id")
                if (episodeId.isBlank()) continue
                val ext = scalar(obj, "container_extension").ifBlank { "mp4" }
                val episodeNum = scalar(obj, "episode_num").toIntOrNull() ?: (i + 1)
                val title = scalar(obj, "title")
                    .ifBlank { "Episode $episodeNum" }
                out.add(
                    Episode(
                        id = episodeId,
                        title = title,
                        streamUrl = XtreamUrls.seriesStreamUrl(
                            server, source.username, password, episodeId, ext
                        ),
                        season = scalar(obj, "season").toIntOrNull() ?: seasonNum,
                        episode = episodeNum,
                        containerExtension = ext,
                        imageUrl = obj.optJSONObject("info")
                            ?.let { scalar(it, "movie_image") }
                            .orEmpty()
                            .ifBlank { scalar(obj, "cover") }
                    )
                )
            }
        }
        out.sortedWith(compareBy({ it.season }, { it.episode }))
    }

    suspend fun fetchSeriesPlot(
        source: IPTVSource,
        password: String,
        series: Series
    ): String = withContext(Dispatchers.IO) {
        val server = XtreamUrls.normalizeServerUrl(source.serverUrl)
        val url = XtreamUrls.playerApiUrl(
            server, source.username, password,
            action = "get_series_info",
            extraParams = mapOf("series_id" to series.id)
        )
        val raw = HttpFetch.fetchText(url).trim()
        if (!raw.startsWith("{")) return@withContext ""
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return@withContext ""
        }
        val info = root.optJSONObject("info") ?: return@withContext ""
        scalar(info, "plot").ifBlank { scalar(info, "description") }
    }

    suspend fun fetchMoviePlot(
        source: IPTVSource,
        password: String,
        movie: Movie
    ): String = withContext(Dispatchers.IO) {
        val server = XtreamUrls.normalizeServerUrl(source.serverUrl)
        val url = XtreamUrls.playerApiUrl(
            server, source.username, password,
            action = "get_vod_info",
            extraParams = mapOf("vod_id" to movie.id)
        )
        val raw = HttpFetch.fetchText(url).trim()
        if (!raw.startsWith("{")) return@withContext ""
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            return@withContext ""
        }
        val info = root.optJSONObject("info") ?: return@withContext ""
        scalar(info, "plot").ifBlank { scalar(info, "description") }
    }

    private fun extractYear(title: String): String {
        val match = Regex("""\((19|20)\d{2}\)""").find(title) ?: return ""
        return match.value.trim('(', ')')
    }
}

suspend fun testXtream(
    server: String,
    username: String,
    password: String
): AccountInfo = XtreamClient.test(server, username, password)
