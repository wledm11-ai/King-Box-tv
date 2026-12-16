package com.streambox.tv

enum class IPTVSourceType { XTREAM, M3U }

enum class IPTVContentKind { LIVE, MOVIE, SERIES }

enum class IPTVConnectionStatus { UNKNOWN, CONNECTED, FAILED }

enum class SavedEntryKind { MOVIE, SERIES, CHANNEL }

data class AccountInfo(
    val status: String = "",
    val expiryDate: String = "",
    val maxConnections: Int? = null,
    val activeConnections: Int? = null,
    val isTrial: Boolean? = null
)

data class IPTVSource(
    val id: String,
    val name: String,
    val type: IPTVSourceType,
    val serverUrl: String = "",
    val username: String = "",
    val playlistUrl: String = "",
    val connectionStatus: IPTVConnectionStatus = IPTVConnectionStatus.UNKNOWN,
    val lastStatusMessage: String = "",
    val lastUpdatedEpochMs: Long? = null,
    val accountInfo: AccountInfo? = null
)

data class Category(
    val id: String,
    val name: String,
    val kind: IPTVContentKind,
    val sourceId: String,
    val sourceType: IPTVSourceType
)

data class LiveChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val sourceId: String,
    val sourceType: IPTVSourceType,
    val categoryId: String = "",
    val groupTitle: String = "",
    val tvgId: String = "",
    val tvgName: String = "",
    val tvgLogo: String = ""
)

data class Movie(
    val id: String,
    val title: String,
    val streamUrl: String,
    val sourceId: String,
    val sourceType: IPTVSourceType,
    val categoryId: String = "",
    val groupTitle: String = "",
    val posterUrl: String = "",
    val year: String = "",
    val rating: String = "",
    val containerExtension: String = "mp4",
    val addedEpochSec: Long = 0
)

data class Series(
    val id: String,
    val title: String,
    val streamUrl: String = "",
    val sourceId: String,
    val sourceType: IPTVSourceType,
    val categoryId: String = "",
    val groupTitle: String = "",
    val posterUrl: String = "",
    val plot: String = "",
    val releaseDate: String = "",
    val rating: String = "",
    val addedEpochSec: Long = 0
)

data class Episode(
    val id: String,
    val title: String,
    val streamUrl: String,
    val season: Int = 1,
    val episode: Int = 1,
    val containerExtension: String = "mp4",
    val imageUrl: String = ""
)

data class SavedWatchlistEntry(
    val id: String,
    val kind: SavedEntryKind,
    val title: String,
    val subtitle: String = "",
    val category: String = "",
    val imageUrl: String = "",
    val year: String = "",
    val progress: Float = 0f
)

data class UserProfileData(
    val id: String,
    val name: String,
    val avatarCode: String = "",
    val accentHex: Long = 0xFF00E5FF,
    val favorites: List<SavedWatchlistEntry> = emptyList(),
    val watchProgress: Map<String, Float> = emptyMap()
)

data class StreamBoxSettingsState(
    val language: String = "English",
    val fontSize: String = "Medium",
    val accentTheme: String = "Cyan",
    val autoPlayNext: Boolean = true,
    val resumePlayback: Boolean = true,
    val hardwareDecoding: Boolean = true,
    val subtitlesEnabled: Boolean = true,
    val subtitleLanguage: String = "Arabic",
    val subtitleFontSize: String = "Medium",
    val subtitleTextColor: String = "White",
    val subtitleBgColor: String = "Black",
    val subtitlePosition: String = "Bottom",
    val subtitleDelayMs: Int = 0,
    val subtitleShadow: String = "Outline",
    val openSubtitlesApiKey: String = "",
    val openSubtitlesUsername: String = "",
    val openSubtitlesStatus: String = "",
    val tmdbApiKey: String = "",
    val tmdbStatus: String = "",
    val cardSize: String = "Normal",
    val cardShape: String = "Poster",
    val localFavoritesNotesCount: Int = 0
)

data class Catalogue(
    val source: IPTVSource,
    val liveCategories: List<Category> = emptyList(),
    val movieCategories: List<Category> = emptyList(),
    val seriesCategories: List<Category> = emptyList(),
    val channels: List<LiveChannel> = emptyList(),
    val movies: List<Movie> = emptyList(),
    val series: List<Series> = emptyList(),
    val loadedAtEpochMs: Long = 0
)
