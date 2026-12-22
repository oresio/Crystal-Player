package com.crystalplayer.tv.ui.search

import java.text.Normalizer

enum class SearchMediaType { MOVIE, SERIES, LIVE_TV }
enum class SearchFilterTab { ALL, MOVIES, SERIES, LIVE_TV }

data class SearchableEntry(
    val id: String,
    val title: String,
    val year: String?,
    val type: SearchMediaType,
    val imageUrl: String?,
    val streamUrl: String?
)

private fun normalizeSearchText(raw: String): String =
    Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

fun filterUserCatalog(
    movies: List<SearchableEntry>,
    series: List<SearchableEntry>,
    liveChannels: List<SearchableEntry>,
    query: String,
    tab: SearchFilterTab,
    maxResults: Int = 90
): List<SearchableEntry> {
    val q = normalizeSearchText(query)
    val pool = when (tab) {
        SearchFilterTab.ALL -> movies + series + liveChannels
        SearchFilterTab.MOVIES -> movies
        SearchFilterTab.SERIES -> series
        SearchFilterTab.LIVE_TV -> liveChannels
    }
    if (q.isEmpty()) return pool.take(maxResults)
    return pool.filter { item ->
        normalizeSearchText(item.title).contains(q) ||
            (item.year?.contains(q, ignoreCase = true) == true)
    }.take(maxResults)
}