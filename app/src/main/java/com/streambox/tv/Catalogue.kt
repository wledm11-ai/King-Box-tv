package com.streambox.tv

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object CatalogueState {
    var catalogue: Catalogue? by mutableStateOf(null)
    var loading: Boolean by mutableStateOf(true)
    var error: String? by mutableStateOf(null)
    var progress: String by mutableStateOf("")
}

/**
 * Loads the active source's catalogue with a 24-hour disk cache keyed by
 * source id + the source's last-updated stamp, so a refreshed/edited
 * source never serves a stale cache. Cache lives in
 * filesDir/catalogue_cache_v4/<sourceId>.json and is stream-written /
 * stream-read (JsonWriter/JsonReader) — building a whole JSONObject +
 * toString, or readText of the cache file, OOM'd on huge catalogues.
 */
object CatalogueLoader {

    private const val CACHE_DIR_NAME = "catalogue_cache_v4"
    private const val CACHE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

    suspend fun loadActive(context: Context, force: Boolean = false) {
        val sources = StreamBoxStore.sources(context)
        val activeId = StreamBoxStore.activeSourceId(context)
        val source = sources.firstOrNull { it.id == activeId }
            ?: sources.firstOrNull()
        if (source == null) {
            CatalogueState.catalogue = null
            CatalogueState.loading = false
            CatalogueState.error =
                "No connection yet. Add an Xtream or M3U source in Settings."
            return
        }
        CatalogueState.loading = true
        CatalogueState.error = null
        CatalogueState.progress = "Connecting to server…"
        try {
            if (!force) {
                // A damaged/huge cache must never hang the app on
                // "loading": give it 15s, then load from the server.
                val cached = withTimeoutOrNull(15_000L) {
                    withContext(Dispatchers.IO) {
                        readCache(context, source)
                    }
                }
                if (cached != null &&
                    System.currentTimeMillis() - cached.loadedAtEpochMs <
                    CACHE_MAX_AGE_MS
                ) {
                    CatalogueState.catalogue = cached
                    CatalogueState.loading = false
                    return
                }
            }
            val fresh = loadSource(context, source)
            CatalogueState.catalogue = fresh
            CatalogueState.error = null
        } catch (e: CancellationException) {
            throw e
        } catch (e: OutOfMemoryError) {
            // Don't retry into a second OOM; surface it and stay alive.
            CatalogueState.error =
                "Catalogue too large for device memory. Try again or " +
                    "use a smaller playlist."
        } catch (e: Exception) {
            // Fall back to a stale cache rather than an empty app.
            val stale = withTimeoutOrNull(15_000L) {
                withContext(Dispatchers.IO) {
                    readCache(context, source)
                }
            }
            if (stale != null) {
                CatalogueState.catalogue = stale
                CatalogueState.error = null
            } else {
                CatalogueState.error = e.message ?: "Failed to load catalogue"
            }
        } finally {
            CatalogueState.loading = false
            CatalogueState.progress = ""
        }
    }

    suspend fun loadSource(context: Context, source: IPTVSource): Catalogue {
        val catalogue = when (source.type) {
            IPTVSourceType.XTREAM -> XtreamClient.fetchCatalogue(
                source,
                StreamBoxStore.password(context, source.id)
            )
            IPTVSourceType.M3U -> M3uParser.fetchCatalogue(source)
        }
        // Persist refreshed status/account info without touching password.
        StreamBoxStore.saveSource(context, catalogue.source)
        // Cache in the background: with a huge catalogue the cache
        // write can take minutes on box storage, and the user should
        // not stare at a loading screen for it.
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            runCatching { writeCache(context, catalogue) }
        }
        return catalogue
    }

    suspend fun fetchEpisodes(context: Context, series: Series): List<Episode> {
        val source = resolveSource(context, series.sourceId)
            ?: return emptyList()
        return when (source.type) {
            IPTVSourceType.XTREAM -> XtreamClient.fetchEpisodes(
                source,
                StreamBoxStore.password(context, source.id),
                series
            )
            IPTVSourceType.M3U -> {
                if (series.streamUrl.isBlank()) {
                    emptyList()
                } else {
                    listOf(
                        Episode(
                            id = series.id,
                            title = series.title,
                            streamUrl = series.streamUrl
                        )
                    )
                }
            }
        }
    }

    suspend fun fetchMoviePlot(context: Context, movie: Movie): String {
        val source = resolveSource(context, movie.sourceId) ?: return ""
        return when (source.type) {
            IPTVSourceType.XTREAM -> try {
                XtreamClient.fetchMoviePlot(
                    source,
                    StreamBoxStore.password(context, source.id),
                    movie
                )
            } catch (e: Exception) {
                ""
            }
            IPTVSourceType.M3U -> ""
        }
    }

    suspend fun fetchSeriesPlot(context: Context, series: Series): String {
        val source = resolveSource(context, series.sourceId) ?: return ""
        return when (source.type) {
            IPTVSourceType.XTREAM -> try {
                XtreamClient.fetchSeriesPlot(
                    source,
                    StreamBoxStore.password(context, source.id),
                    series
                )
            } catch (e: Exception) {
                ""
            }
            IPTVSourceType.M3U -> ""
        }
    }

    private fun resolveSource(context: Context, sourceId: String): IPTVSource? {
        val sources = StreamBoxStore.sources(context)
        return sources.firstOrNull { it.id == sourceId }
            ?: CatalogueState.catalogue?.source
            ?: sources.firstOrNull()
    }

    // ------------------------------------------------------------ disk cache

    private fun cacheFile(context: Context, sourceId: String): File {
        val dir = File(context.filesDir, CACHE_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        val safeId = sourceId.replace(Regex("[^A-Za-z0-9_.-]"), "_")
        return File(dir, "$safeId.json")
    }

    private fun writeCache(context: Context, catalogue: Catalogue) {
        val target = cacheFile(context, catalogue.source.id)
        val temp = File(target.parentFile, target.name + ".tmp")
        try {
            BufferedOutputStream(FileOutputStream(temp), 64 * 1024).use { out ->
                val writer = JsonWriter(
                    OutputStreamWriter(out, Charsets.UTF_8)
                )
                writer.beginObject()
                writer.name("sourceId").value(catalogue.source.id)
                writer.name("sourceUpdatedEpochMs")
                    .value(catalogue.source.lastUpdatedEpochMs ?: 0L)
                writer.name("loadedAtEpochMs").value(catalogue.loadedAtEpochMs)
                writeCategories(writer, "liveCategories", catalogue.liveCategories)
                writeCategories(writer, "movieCategories", catalogue.movieCategories)
                writeCategories(writer, "seriesCategories", catalogue.seriesCategories)

                writer.name("channels").beginArray()
                for (c in catalogue.channels.take(XtreamClient.MAX_CHANNELS)) {
                    writer.beginObject()
                    writer.name("id").value(c.id)
                    writer.name("name").value(c.name)
                    writer.name("streamUrl").value(c.streamUrl)
                    writer.name("categoryId").value(c.categoryId)
                    writer.name("groupTitle").value(c.groupTitle)
                    writer.name("tvgId").value(c.tvgId)
                    writer.name("tvgName").value(c.tvgName)
                    writer.name("tvgLogo").value(c.tvgLogo)
                    writer.endObject()
                }
                writer.endArray()

                writer.name("movies").beginArray()
                for (m in catalogue.movies.take(XtreamClient.MAX_MOVIES)) {
                    writer.beginObject()
                    writer.name("id").value(m.id)
                    writer.name("title").value(m.title)
                    writer.name("streamUrl").value(m.streamUrl)
                    writer.name("categoryId").value(m.categoryId)
                    writer.name("groupTitle").value(m.groupTitle)
                    writer.name("posterUrl").value(m.posterUrl)
                    writer.name("year").value(m.year)
                    writer.name("rating").value(m.rating)
                    writer.name("containerExtension").value(m.containerExtension)
                    writer.name("addedEpochSec").value(m.addedEpochSec)
                    writer.endObject()
                }
                writer.endArray()

                writer.name("series").beginArray()
                for (s in catalogue.series.take(XtreamClient.MAX_SERIES)) {
                    writer.beginObject()
                    writer.name("id").value(s.id)
                    writer.name("title").value(s.title)
                    writer.name("streamUrl").value(s.streamUrl)
                    writer.name("categoryId").value(s.categoryId)
                    writer.name("groupTitle").value(s.groupTitle)
                    writer.name("posterUrl").value(s.posterUrl)
                    writer.name("plot").value(s.plot)
                    writer.name("releaseDate").value(s.releaseDate)
                    writer.name("rating").value(s.rating)
                    writer.name("addedEpochSec").value(s.addedEpochSec)
                    writer.endObject()
                }
                writer.endArray()

                writer.endObject()
                writer.flush()
            }
            // Atomic-ish replace so a crash mid-write can't corrupt cache.
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        } catch (e: Exception) {
            // Cache is best-effort; a failed write must not break loading.
            runCatching { temp.delete() }
        } catch (e: OutOfMemoryError) {
            runCatching { temp.delete() }
        }
    }

    private fun writeCategories(
        writer: JsonWriter,
        name: String,
        categories: List<Category>
    ) {
        writer.name(name).beginArray()
        for (c in categories) {
            writer.beginObject()
            writer.name("id").value(c.id)
            writer.name("name").value(c.name)
            writer.name("kind").value(c.kind.name)
            writer.endObject()
        }
        writer.endArray()
    }

    // ------------------------------------------------------- cache reading

    private fun readScalar(reader: JsonReader): String =
        when (reader.peek()) {
            JsonToken.STRING, JsonToken.NUMBER -> reader.nextString()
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

    private fun readFields(reader: JsonReader): Map<String, String> {
        val fields = HashMap<String, String>()
        reader.beginObject()
        while (reader.hasNext()) {
            fields[reader.nextName()] = readScalar(reader)
        }
        reader.endObject()
        return fields
    }

    private fun <T> readArray(
        reader: JsonReader,
        cap: Int,
        transform: (Map<String, String>) -> T?
    ): List<T> {
        if (reader.peek() != JsonToken.BEGIN_ARRAY) {
            reader.skipValue()
            return emptyList()
        }
        val out = ArrayList<T>()
        reader.beginArray()
        while (reader.hasNext()) {
            if (out.size >= cap || reader.peek() != JsonToken.BEGIN_OBJECT) {
                reader.skipValue()
                continue
            }
            transform(readFields(reader))?.let { out.add(it) }
        }
        reader.endArray()
        return out
    }

    private fun readCategories(
        reader: JsonReader,
        source: IPTVSource
    ): List<Category> = readArray(reader, Int.MAX_VALUE) { fields ->
        val kind = try {
            IPTVContentKind.valueOf(fields["kind"].orEmpty())
        } catch (e: Exception) {
            IPTVContentKind.LIVE
        }
        Category(
            id = fields["id"].orEmpty(),
            name = fields["name"].orEmpty(),
            kind = kind,
            sourceId = source.id,
            sourceType = source.type
        )
    }

    private fun readCache(context: Context, source: IPTVSource): Catalogue? {
        val file = cacheFile(context, source.id)
        if (!file.exists() || file.length() == 0L) return null
        return try {
            BufferedInputStream(FileInputStream(file), 64 * 1024).use { input ->
                val reader = JsonReader(
                    InputStreamReader(input, Charsets.UTF_8)
                )
                if (reader.peek() != JsonToken.BEGIN_OBJECT) return null
                var cachedSourceId = ""
                var cachedUpdated = 0L
                var loadedAt = 0L
                var liveCategories: List<Category> = emptyList()
                var movieCategories: List<Category> = emptyList()
                var seriesCategories: List<Category> = emptyList()
                var channels: List<LiveChannel> = emptyList()
                var movies: List<Movie> = emptyList()
                var seriesList: List<Series> = emptyList()

                reader.beginObject()
                while (reader.hasNext()) {
                    when (reader.nextName()) {
                        "sourceId" -> cachedSourceId = readScalar(reader)
                        "sourceUpdatedEpochMs" ->
                            cachedUpdated = readScalar(reader).toLongOrNull() ?: 0L
                        "loadedAtEpochMs" ->
                            loadedAt = readScalar(reader).toLongOrNull() ?: 0L
                        "liveCategories" ->
                            liveCategories = readCategories(reader, source)
                        "movieCategories" ->
                            movieCategories = readCategories(reader, source)
                        "seriesCategories" ->
                            seriesCategories = readCategories(reader, source)
                        "channels" -> channels = readArray(
                            reader, XtreamClient.MAX_CHANNELS
                        ) { f ->
                            LiveChannel(
                                id = f["id"].orEmpty(),
                                name = f["name"].orEmpty(),
                                streamUrl = f["streamUrl"].orEmpty(),
                                sourceId = source.id,
                                sourceType = source.type,
                                categoryId = f["categoryId"].orEmpty(),
                                groupTitle = f["groupTitle"].orEmpty(),
                                tvgId = f["tvgId"].orEmpty(),
                                tvgName = f["tvgName"].orEmpty(),
                                tvgLogo = f["tvgLogo"].orEmpty()
                            )
                        }
                        "movies" -> movies = readArray(
                            reader, XtreamClient.MAX_MOVIES
                        ) { f ->
                            Movie(
                                id = f["id"].orEmpty(),
                                title = f["title"].orEmpty(),
                                streamUrl = f["streamUrl"].orEmpty(),
                                sourceId = source.id,
                                sourceType = source.type,
                                categoryId = f["categoryId"].orEmpty(),
                                groupTitle = f["groupTitle"].orEmpty(),
                                posterUrl = f["posterUrl"].orEmpty(),
                                year = f["year"].orEmpty(),
                                rating = f["rating"].orEmpty(),
                                containerExtension = f["containerExtension"]
                                    .orEmpty().ifBlank { "mp4" },
                                addedEpochSec = f["addedEpochSec"]
                                    .orEmpty().toLongOrNull() ?: 0L
                            )
                        }
                        "series" -> seriesList = readArray(
                            reader, XtreamClient.MAX_SERIES
                        ) { f ->
                            Series(
                                id = f["id"].orEmpty(),
                                title = f["title"].orEmpty(),
                                streamUrl = f["streamUrl"].orEmpty(),
                                sourceId = source.id,
                                sourceType = source.type,
                                categoryId = f["categoryId"].orEmpty(),
                                groupTitle = f["groupTitle"].orEmpty(),
                                posterUrl = f["posterUrl"].orEmpty(),
                                plot = f["plot"].orEmpty(),
                                releaseDate = f["releaseDate"].orEmpty(),
                                rating = f["rating"].orEmpty(),
                                addedEpochSec = f["addedEpochSec"]
                                    .orEmpty().toLongOrNull() ?: 0L
                            )
                        }
                        else -> reader.skipValue()
                    }
                }
                reader.endObject()

                if (cachedSourceId != source.id) return null
                val sourceUpdated = source.lastUpdatedEpochMs ?: 0L
                // A source edited/refreshed after the cache was written
                // invalidates it; an untouched source keeps using it.
                if (sourceUpdated > cachedUpdated && cachedUpdated != 0L) {
                    return null
                }
                Catalogue(
                    source = source,
                    liveCategories = liveCategories,
                    movieCategories = movieCategories,
                    seriesCategories = seriesCategories,
                    channels = channels,
                    movies = movies,
                    series = seriesList,
                    loadedAtEpochMs = loadedAt
                )
            }
        } catch (e: Exception) {
            runCatching { file.delete() }
            null
        } catch (e: OutOfMemoryError) {
            runCatching { file.delete() }
            null
        }
    }
}
