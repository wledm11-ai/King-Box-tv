package com.streambox.tv

import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * M3U/M3U8 playlist parser rebuilt from the original M3uPlaylistParser:
 * #EXTINF attributes (tvg-id, tvg-name, tvg-logo, group-title) and the
 * same live/movie/series classification heuristics (group title keywords
 * in English/Arabic, /movie/ and /series/ URL segments).
 *
 * The playlist is consumed line-by-line straight off the HTTP stream and
 * entries are classified as they arrive — the whole playlist text and an
 * intermediate entry list are never held in memory (huge playlists OOM'd
 * the app). Retained lists stay bounded by the XtreamClient caps.
 */
internal object M3uParser {

    private data class ExtInfMeta(
        val tvgId: String = "",
        val tvgName: String = "",
        val tvgLogo: String = "",
        val groupTitle: String = "",
        val displayName: String = ""
    )

    private fun extractAttribute(attributesPart: String, key: String): String {
        val pattern = Regex(
            Regex.escape(key) + "\\s*=\\s*\"([^\"]*)\"",
            RegexOption.IGNORE_CASE
        )
        return pattern.find(attributesPart)?.groupValues?.getOrNull(1)?.trim() ?: ""
    }

    private fun parseExtInf(line: String): ExtInfMeta {
        val commaIndex = line.indexOf(',')
        val attributesPart = if (commaIndex >= 0) {
            line.substring(0, commaIndex)
        } else {
            line
        }
        val displayName = if (commaIndex >= 0) {
            line.substring(commaIndex + 1).trim()
        } else {
            ""
        }
        return ExtInfMeta(
            tvgId = extractAttribute(attributesPart, "tvg-id"),
            tvgName = extractAttribute(attributesPart, "tvg-name"),
            tvgLogo = extractAttribute(attributesPart, "tvg-logo"),
            groupTitle = extractAttribute(attributesPart, "group-title"),
            displayName = displayName
        )
    }

    private fun classify(groupTitle: String, url: String): IPTVContentKind {
        val g = groupTitle.lowercase()
        val u = url.lowercase()
        if (g.contains("series") || g.contains("shows") ||
            g.contains("مسلسلات") || u.contains("/series/")
        ) {
            return IPTVContentKind.SERIES
        }
        if (g.contains("movie") || g.contains("vod") || g.contains("films") ||
            g.contains("أفلام") || u.contains("/movie/")
        ) {
            return IPTVContentKind.MOVIE
        }
        return IPTVContentKind.LIVE
    }

    private fun stableId(prefix: String, url: String, name: String): String {
        val hash = (url + "|" + name).hashCode().toUInt().toString(16)
        return prefix + hash
    }

    private fun extensionOf(url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val ext = path.substringAfterLast('.', "").lowercase()
        return if (ext.length in 2..5 && ext.all { it.isLetterOrDigit() }) {
            ext
        } else {
            "mp4"
        }
    }

    private fun extractYear(title: String): String {
        val match = Regex("""\((19|20)\d{2}\)""").find(title) ?: return ""
        return match.value.trim('(', ')')
    }

    /**
     * Streams [reader] line-by-line, classifying each entry as its URL
     * line arrives. Stops retaining past the caps but keeps scanning
     * only until every list is full, then returns without reading the
     * rest of a huge playlist.
     */
    fun parse(reader: BufferedReader, source: IPTVSource): Catalogue {
        val channels = ArrayList<LiveChannel>()
        val movies = ArrayList<Movie>()
        val seriesList = ArrayList<Series>()
        val liveGroups = LinkedHashSet<String>()
        val movieGroups = LinkedHashSet<String>()
        val seriesGroups = LinkedHashSet<String>()
        // Canonical group instances so items share group strings.
        val canonicalGroups = HashMap<String, String>()

        fun canonicalGroup(group: String): String =
            canonicalGroups.getOrPut(group) { group }

        var entriesSeen = 0
        var pending: ExtInfMeta? = null
        while (true) {
            val rawLine = reader.readLine() ?: break
            val line = rawLine.trim().trimStart('\uFEFF')
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXTINF", ignoreCase = true) -> {
                    pending = parseExtInf(line)
                }
                line.startsWith("#") -> {
                    // #EXTM3U, #EXTVLCOPT, #KODIPROP etc: ignore.
                }
                else -> {
                    val meta = pending ?: ExtInfMeta(displayName = line)
                    pending = null
                    entriesSeen++
                    val name = meta.displayName.ifBlank { meta.tvgName }
                        .ifBlank { "Unknown" }
                    val group = canonicalGroup(
                        meta.groupTitle.ifBlank { "Other" }
                    )
                    when (classify(meta.groupTitle, line)) {
                        IPTVContentKind.LIVE -> {
                            if (channels.size < XtreamClient.MAX_CHANNELS) {
                                liveGroups.add(group)
                                channels.add(
                                    LiveChannel(
                                        id = meta.tvgId.ifBlank {
                                            stableId("m3u_live_", line, name)
                                        },
                                        name = name,
                                        streamUrl = line,
                                        sourceId = source.id,
                                        sourceType = IPTVSourceType.M3U,
                                        categoryId = group,
                                        groupTitle = group,
                                        tvgId = meta.tvgId,
                                        tvgName = meta.tvgName.ifBlank { name },
                                        tvgLogo = meta.tvgLogo
                                    )
                                )
                            }
                        }
                        IPTVContentKind.MOVIE -> {
                            if (movies.size < XtreamClient.MAX_MOVIES) {
                                movieGroups.add(group)
                                movies.add(
                                    Movie(
                                        id = stableId("m3u_movie_", line, name),
                                        title = name,
                                        streamUrl = line,
                                        sourceId = source.id,
                                        sourceType = IPTVSourceType.M3U,
                                        categoryId = group,
                                        groupTitle = group,
                                        posterUrl = meta.tvgLogo,
                                        year = extractYear(name),
                                        containerExtension = extensionOf(line)
                                    )
                                )
                            }
                        }
                        IPTVContentKind.SERIES -> {
                            if (seriesList.size < XtreamClient.MAX_SERIES) {
                                seriesGroups.add(group)
                                seriesList.add(
                                    Series(
                                        id = stableId("m3u_series_", line, name),
                                        title = name,
                                        streamUrl = line,
                                        sourceId = source.id,
                                        sourceType = IPTVSourceType.M3U,
                                        categoryId = group,
                                        groupTitle = group,
                                        posterUrl = meta.tvgLogo
                                    )
                                )
                            }
                        }
                    }
                    if (channels.size >= XtreamClient.MAX_CHANNELS &&
                        movies.size >= XtreamClient.MAX_MOVIES &&
                        seriesList.size >= XtreamClient.MAX_SERIES
                    ) {
                        break
                    }
                }
            }
        }
        if (entriesSeen == 0) {
            throw IllegalStateException("No channels found in playlist")
        }

        fun categories(
            groups: Set<String>,
            kind: IPTVContentKind
        ): List<Category> = groups.map { group ->
            Category(
                id = group,
                name = group,
                kind = kind,
                sourceId = source.id,
                sourceType = IPTVSourceType.M3U
            )
        }

        val updatedSource = source.copy(
            connectionStatus = IPTVConnectionStatus.CONNECTED,
            lastStatusMessage = "Connected",
            lastUpdatedEpochMs = System.currentTimeMillis()
        )
        return Catalogue(
            source = updatedSource,
            liveCategories = categories(liveGroups, IPTVContentKind.LIVE),
            movieCategories = categories(movieGroups, IPTVContentKind.MOVIE),
            seriesCategories = categories(seriesGroups, IPTVContentKind.SERIES),
            channels = channels,
            movies = movies,
            series = seriesList,
            loadedAtEpochMs = System.currentTimeMillis()
        )
    }

    suspend fun fetchCatalogue(source: IPTVSource): Catalogue =
        withContext(Dispatchers.IO) {
            val url = source.playlistUrl.trim()
            if (url.isBlank()) {
                throw IllegalStateException("Missing M3U playlist URL")
            }
            HttpFetch.withStream(url) { stream ->
                BufferedReader(
                    InputStreamReader(stream, Charsets.UTF_8),
                    64 * 1024
                ).use { reader -> parse(reader, source) }
            }
        }

    suspend fun test(url: String): Int = withContext(Dispatchers.IO) {
        HttpFetch.withStream(url.trim()) { stream ->
            var count = 0
            var pendingExtInf = false
            BufferedReader(
                InputStreamReader(stream, Charsets.UTF_8),
                64 * 1024
            ).use { reader ->
                while (true) {
                    val rawLine = reader.readLine() ?: break
                    val line = rawLine.trim()
                    if (line.startsWith("#EXTINF", ignoreCase = true)) {
                        pendingExtInf = true
                    } else if (line.isNotEmpty() && !line.startsWith("#")) {
                        count++
                        pendingExtInf = false
                    }
                }
            }
            if (count == 0 && !pendingExtInf) {
                throw IllegalStateException("No channels found in playlist")
            }
            count
        }
    }
}

suspend fun testM3u(url: String): Int = M3uParser.test(url)
