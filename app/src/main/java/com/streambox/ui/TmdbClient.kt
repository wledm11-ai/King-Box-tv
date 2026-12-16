package com.streambox.ui

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class TmdbActor(
    val id: Int,
    val name: String,
    val character: String,
    val profileUrl: String
)

data class TmdbTrendingItem(
    val title: String,
    val backdropUrl: String,
    val rating: Double = 0.0,
    val year: String = "",
    val adult: Boolean = false
)

data class TmdbCredit(
    val title: String,
    val year: Int,
    val isSeries: Boolean
)

data class TmdbTitleInfo(
    val overview: String = "",
    val backdropUrl: String = "",
    val cast: List<TmdbActor> = emptyList(),
    val trailerKey: String = "",
    val genres: String = "",
    val runtimeMin: Int = 0,
    val certification: String = "",
    val voteAverage: Double = 0.0
)

/**
 * Minimal TMDB client for details pages: overview, backdrop, cast
 * circles, and an actor's filmography (matched against the user's
 * own subscription catalogue by the caller).
 */
object TmdbClient {

    private fun get(apiKey: String, path: String): JSONObject? {
        val separator = if (path.contains("?")) "&" else "?"
        val url = if (apiKey.length > 40) {
            "https://api.themoviedb.org/3$path"
        } else {
            "https://api.themoviedb.org/3$path${separator}api_key=$apiKey"
        }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        if (apiKey.length > 40) {
            conn.setRequestProperty("Authorization", "Bearer $apiKey")
        }
        return try {
            if (conn.responseCode !in 200..299) {
                null
            } else {
                val text = BufferedReader(
                    InputStreamReader(conn.inputStream, Charsets.UTF_8)
                ).readText()
                JSONObject(text)
            }
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun cleanTitle(title: String): String = title
        // Provider prefixes made of short codes before a colon, like
        // "4K-AR: ", "AR-AS-S: ", "AR-SHAM: ", "IN-PI: ", "NF: ".
        // Real titles with a colon ("Mission: Impossible") survive
        // because their first word is longer than five letters.
        .replace(
            Regex(
                "^\\s*[A-Za-z0-9]{1,5}([-_ ][A-Za-z0-9]{1,5}){0,3}\\s*:\\s*"
            ),
            ""
        )
        // Trailing country/language code like "(KR)" or "(TR)".
        .replace(
            Regex(
                "(?i)\\s*\\((kr|tr|ar|en|fr|es|in|pk|eg|sa|ae|us|gb|de|it|jp|cn|hi|ur)\\)\\s*$"
            ),
            ""
        )
        .replace(Regex("""\((19|20)\d{2}\)"""), " ")
        .replace(
            Regex(
                "(?i)\\b(1080p|720p|480p|2160p|4k|bluray|web[- ]?dl|webrip|hdrip|x264|x265|hevc|arabic|multi|sub|dubbed)\\b"
            ),
            " "
        )
        .replace(Regex("""[._\[\]()|]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    suspend fun titleInfo(
        apiKey: String,
        title: String,
        year: String,
        isSeries: Boolean
    ): TmdbTitleInfo = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext TmdbTitleInfo()
        val kind = if (isSeries) "tv" else "movie"
        val query = URLEncoder.encode(cleanTitle(title), "UTF-8")
        val yearParam = if (year.length == 4) {
            if (isSeries) "&first_air_date_year=$year" else "&year=$year"
        } else {
            ""
        }
        var search = get(apiKey, "/search/$kind?query=$query$yearParam")
        var results = search?.optJSONArray("results")
        if (results == null || results.length() == 0) {
            // Provider years are often wrong/future; retry without year.
            search = get(apiKey, "/search/$kind?query=$query")
            results = search?.optJSONArray("results")
        }
        if (results == null || results.length() == 0) {
            return@withContext TmdbTitleInfo()
        }
        // Pick the result whose name actually matches, not blindly
        // the first one TMDB returns.
        val wanted = cleanTitle(title).lowercase()
        var first = results.optJSONObject(0)
            ?: return@withContext TmdbTitleInfo()
        for (i in 0 until results.length()) {
            val candidate = results.optJSONObject(i) ?: continue
            val candidateName = candidate.optString("name")
                .ifBlank { candidate.optString("title") }
                .lowercase()
            if (candidateName == wanted) {
                first = candidate
                break
            }
        }
        val id = first.optInt("id", 0)
        if (id == 0) return@withContext TmdbTitleInfo()
        val overview = first.optString("overview", "")
        val backdropPath = first.optString("backdrop_path", "")
        val backdropUrl = if (backdropPath.isNotBlank()) {
            "https://image.tmdb.org/t/p/w1280$backdropPath"
        } else {
            ""
        }
        val credits = get(apiKey, "/$kind/$id/credits")
        val castArray = credits?.optJSONArray("cast")
        val cast = ArrayList<TmdbActor>()
        if (castArray != null) {
            for (i in 0 until minOf(castArray.length(), 15)) {
                val obj = castArray.optJSONObject(i) ?: continue
                val profilePath = obj.optString("profile_path", "")
                cast.add(
                    TmdbActor(
                        id = obj.optInt("id", 0),
                        name = obj.optString("name", ""),
                        character = obj.optString("character", ""),
                        profileUrl = if (profilePath.isNotBlank()) {
                            "https://image.tmdb.org/t/p/w185$profilePath"
                        } else {
                            ""
                        }
                    )
                )
            }
        }
        var trailerKey = ""
        val videos = get(apiKey, "/$kind/$id/videos")
        val videoArray = videos?.optJSONArray("results")
        if (videoArray != null) {
            for (i in 0 until videoArray.length()) {
                val v = videoArray.optJSONObject(i) ?: continue
                if (v.optString("site") == "YouTube" &&
                    v.optString("type") == "Trailer"
                ) {
                    trailerKey = v.optString("key", "")
                    break
                }
            }
            if (trailerKey.isBlank()) {
                for (i in 0 until videoArray.length()) {
                    val v = videoArray.optJSONObject(i) ?: continue
                    if (v.optString("site") == "YouTube") {
                        trailerKey = v.optString("key", "")
                        break
                    }
                }
            }
        }
        var genres = ""
        var runtimeMin = 0
        var certification = ""
        val details = get(apiKey, "/$kind/$id")
        if (details != null) {
            val genreArray = details.optJSONArray("genres")
            if (genreArray != null) {
                val names = ArrayList<String>()
                for (i in 0 until minOf(genreArray.length(), 3)) {
                    genreArray.optJSONObject(i)?.optString("name")
                        ?.takeIf { it.isNotBlank() }?.let { names.add(it) }
                }
                genres = names.joinToString(", ")
            }
            runtimeMin = details.optInt("runtime", 0)
            if (runtimeMin == 0) {
                val runtimes = details.optJSONArray("episode_run_time")
                if (runtimes != null && runtimes.length() > 0) {
                    runtimeMin = runtimes.optInt(0, 0)
                }
            }
        }
        if (!isSeries) {
            val releases = get(apiKey, "/movie/$id/release_dates")
            val releaseArray = releases?.optJSONArray("results")
            if (releaseArray != null) {
                for (i in 0 until releaseArray.length()) {
                    val entry = releaseArray.optJSONObject(i) ?: continue
                    if (entry.optString("iso_3166_1") != "US") continue
                    val dates = entry.optJSONArray("release_dates")
                    if (dates != null) {
                        for (j in 0 until dates.length()) {
                            val cert = dates.optJSONObject(j)
                                ?.optString("certification", "") ?: ""
                            if (cert.isNotBlank()) {
                                certification = cert
                                break
                            }
                        }
                    }
                    if (certification.isNotBlank()) break
                }
            }
        }
        TmdbTitleInfo(
            overview = overview,
            backdropUrl = backdropUrl,
            cast = cast.filter { it.id != 0 && it.name.isNotBlank() },
            trailerKey = trailerKey,
            genres = genres,
            runtimeMin = runtimeMin,
            certification = certification,
            voteAverage = first.optDouble("vote_average", 0.0)
        )
    }

    /** This week's trending titles, in TMDB rank order. */
    suspend fun trendingTitles(apiKey: String): List<String> =
        trendingItems(apiKey, "all").map { it.title }

    /** Trending movies ("movie") or series ("tv") with backdrops. */
    suspend fun trendingItems(
        apiKey: String,
        kind: String
    ): List<TmdbTrendingItem> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext emptyList()
        // Three pages: filtering to the subscription needs a wide net
        // to fill a full Top 10.
        val allResults = buildList {
            for (page in 1..3) {
                val json = get(apiKey, "/trending/$kind/week?page=$page")
                    ?: break
                val pageResults = json.optJSONArray("results") ?: break
                for (i in 0 until pageResults.length()) {
                    pageResults.optJSONObject(i)?.let { add(it) }
                }
            }
        }
        buildList {
            for (i in allResults.indices) {
                val results = allResults
                val item = results[i]
                val title = item.optString("title")
                    .ifBlank { item.optString("name") }
                val backdrop = item.optString("backdrop_path")
                if (title.isNotBlank()) {
                    add(
                        TmdbTrendingItem(
                            title = title,
                            backdropUrl = if (backdrop.isNotBlank()) {
                                "https://image.tmdb.org/t/p/w1280$backdrop"
                            } else {
                                ""
                            },
                            rating = item.optDouble("vote_average"),
                            year = item.optString("release_date")
                                .ifBlank { item.optString("first_air_date") }
                                .take(4),
                            adult = item.optBoolean("adult")
                        )
                    )
                }
            }
        }
    }

    /** Most popular right now (not the Home Top 10): popular + daily
     *  trending, two pages each. */
    suspend fun popularItems(
        apiKey: String,
        kind: String
    ): List<TmdbTrendingItem> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext emptyList()
        val paths = listOf(
            "/$kind/popular?page=1",
            "/trending/$kind/day?page=1",
            "/$kind/popular?page=2"
        )
        val seen = mutableSetOf<String>()
        buildList {
            for (path in paths) {
                val json = get(apiKey, path) ?: continue
                val results = json.optJSONArray("results") ?: continue
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val title = item.optString("title")
                        .ifBlank { item.optString("name") }
                    val backdrop = item.optString("backdrop_path")
                    if (title.isBlank() || backdrop.isBlank()) continue
                    if (!seen.add(title.lowercase())) continue
                    add(
                        TmdbTrendingItem(
                            title = title,
                            backdropUrl =
                                "https://image.tmdb.org/t/p/w1280$backdrop",
                            rating = item.optDouble("vote_average"),
                            year = item.optString("release_date")
                                .ifBlank { item.optString("first_air_date") }
                                .take(4),
                            adult = item.optBoolean("adult")
                        )
                    )
                }
            }
        }
    }

    /** All movie/series credits this person acted in, per TMDB. */
    suspend fun personTitles(apiKey: String, personId: Int): List<TmdbCredit> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() || personId == 0) return@withContext emptyList()
            val credits = get(apiKey, "/person/$personId/combined_credits")
                ?: return@withContext emptyList()
            val castArray = credits.optJSONArray("cast")
                ?: return@withContext emptyList()
            val result = ArrayList<TmdbCredit>()
            for (i in 0 until castArray.length()) {
                val obj = castArray.optJSONObject(i) ?: continue
                val isSeries = obj.optString("media_type") == "tv"
                val date = obj.optString("release_date")
                    .ifBlank { obj.optString("first_air_date") }
                val year = date.take(4).toIntOrNull() ?: 0
                val title = obj.optString("title", "")
                    .ifBlank { obj.optString("name", "") }
                if (title.isNotBlank()) {
                    result.add(TmdbCredit(title, year, isSeries))
                }
                val original = obj.optString("original_title", "")
                    .ifBlank { obj.optString("original_name", "") }
                if (original.isNotBlank() && original != title) {
                    result.add(TmdbCredit(original, year, isSeries))
                }
            }
            result
        }
}
