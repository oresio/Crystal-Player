package com.crystalplayer.tv.home

import java.text.Normalizer

data class HomeSectionsModel(
    val trendingMoviesInList: List<HomePosterItem>,
    val trendingSeriesInList: List<HomePosterItem>,
    val latestMoviesInList: List<HomePosterItem>,
    val latestSeriesInList: List<HomePosterItem>
)

private fun normalizeKey(title: String, year: String?): String {
    val clean = Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()
    return if (!year.isNullOrBlank()) "$clean|$year" else clean
}

private fun matchTrending(source: List<HomePosterItem>, trending: List<HomePosterItem>, limit: Int): List<HomePosterItem> {
    val byTmdb = source.mapNotNull { item -> item.tmdbId?.trim()?.takeIf(String::isNotBlank)?.let { it to item } }.toMap()
    val byTitle = source.associateBy { normalizeKey(it.title, it.year ?: it.meta.split("•").firstOrNull()?.trim()) }
    val matched = linkedMapOf<String, HomePosterItem>()
    trending.forEach { ref ->
        val hit = ref.tmdbId?.let { byTmdb[it.trim()] }
            ?: byTitle[normalizeKey(ref.title, ref.year)]
        if (hit != null) matched.putIfAbsent(hit.id, hit)
    }
    return matched.values.take(limit)
}

fun buildHomeSections(
    movies: List<HomePosterItem>,
    series: List<HomePosterItem>,
    trendingMoviesTmdb: List<HomePosterItem>,
    trendingSeriesTmdb: List<HomePosterItem>,
    limitPerRow: Int = 20
): HomeSectionsModel {
    fun latest(items: List<HomePosterItem>): List<HomePosterItem> {
        val hasTimestamps = items.any { it.addedTimestampSec > 0L }
        return (if (hasTimestamps) items.sortedByDescending { it.addedTimestampSec } else items.asReversed())
            .take(limitPerRow)
    }
    return HomeSectionsModel(
        trendingMoviesInList = matchTrending(movies, trendingMoviesTmdb, limitPerRow),
        trendingSeriesInList = matchTrending(series, trendingSeriesTmdb, limitPerRow),
        latestMoviesInList = latest(movies),
        latestSeriesInList = latest(series)
    )
}
