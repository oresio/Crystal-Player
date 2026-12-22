package com.crystalplayer.tv.home

enum class HomeRowType {
    CONTINUE_WATCHING, TMDB_TOP_MOVIES, TMDB_TOP_SERIES, IPTV_RECENT_MOVIES, IPTV_RECENT_SERIES
}

data class HomePosterItem(
    val id: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String? = null,
    val meta: String = "",
    val ratings: String = "",
    val synopsis: String = "",
    val streamUrl: String? = null,
    val trailerSource: String? = null,
    val progressPercent: Int? = null,
    val tmdbId: String? = null,
    val year: String? = null,
    val addedTimestampSec: Long = 0L,
    val categoryId: String? = null
)

data class HomeRow(val type: HomeRowType, val title: String, val items: List<HomePosterItem>) {
    val limitedItems: List<HomePosterItem> get() = items.take(MAX_POSTERS_PER_ROW)
    companion object { const val MAX_POSTERS_PER_ROW = 30 }
}
