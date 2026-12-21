package com.crystalplayer.tv.home

enum class HomeRowType {
    CONTINUE_WATCHING,
    TMDB_TOP_MOVIES,
    TMDB_TOP_SERIES,
    IPTV_RECENT_MOVIES,
    IPTV_RECENT_SERIES
}

data class HomePosterItem(
    val id: String,
    val title: String,
    val posterUrl: String,
    val backdropUrl: String? = null,
    val meta: String = "",
    val ratings: String = "",
    val synopsis: String = "",
    val trailerSource: String? = null,
    val progressPercent: Int? = null // 0..100 apenas para "Continuar a ver"
)

data class HomeRow(
    val type: HomeRowType,
    val title: String,
    val items: List<HomePosterItem>
) {
    // Garante o limite máximo de 30 posters por carrossel
    val limitedItems: List<HomePosterItem>
        get() = items.take(MAX_POSTERS_PER_ROW)

    companion object {
        const val MAX_POSTERS_PER_ROW = 30
    }
}
