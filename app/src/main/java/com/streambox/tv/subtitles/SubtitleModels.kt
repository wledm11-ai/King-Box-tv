package com.streambox.tv.subtitles

data class OnlineSubtitleItem(
    val id: String,
    val fileId: String,
    val title: String,
    val language: String,
    val downloadCount: Int = 0,
    val rating: Double = 0.0,
    val release: String = "",
    val format: String = "srt"
)

data class DownloadedSubtitle(
    val filePath: String,
    val title: String,
    val language: String
)
