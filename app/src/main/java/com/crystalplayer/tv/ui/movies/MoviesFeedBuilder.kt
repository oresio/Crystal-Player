package com.crystalplayer.tv.ui.movies

data class MoviePosterItem(
    val streamId: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val clearLogoUrl: String?,
    val tmdbId: Int? = null,
    val ratingText: String? = null,
    val rankBadge: Int? = null,
    val source: com.crystalplayer.tv.home.HomePosterItem
)

sealed class MoviesFeedRow(open val stableId: String) {
    abstract val title: String
    abstract val items: List<MoviePosterItem>
    data class TopTenDaily(override val title: String = "Top 10 diário · TMDb", override val items: List<MoviePosterItem>) : MoviesFeedRow("row_movies_top10_tmdb")
    data class ContinueWatching(override val title: String = "Continuar a ver", override val items: List<MoviePosterItem>) : MoviesFeedRow("row_movies_continue_watching")
    data class RecentlyAdded(override val title: String = "Mais recentes", override val items: List<MoviePosterItem>) : MoviesFeedRow("row_movies_recently_added")
    data class DirectoryRow(val categoryId: String, override val title: String, override val items: List<MoviePosterItem>) : MoviesFeedRow("movie_dir_$categoryId")
}

object MoviesFeedBuilder {
    fun build(
        allMovies: List<MoviePosterItem>,
        categories: List<Pair<String, String>>,
        moviesByCategory: Map<String, List<MoviePosterItem>>,
        tmdbDailyOrder: List<Int>,
        continueWatchingIds: List<String>,
        recentIds: List<String>
    ): List<MoviesFeedRow> {
        val byId = allMovies.associateBy { it.streamId }
        val byTmdb = allMovies.mapNotNull { item -> item.tmdbId?.let { it to item } }.toMap()
        val top10 = tmdbDailyOrder.mapNotNull { byTmdb[it] }.distinctBy { it.streamId }
            .take(10).mapIndexed { index, item -> item.copy(rankBadge = index + 1) }
        val continueItems = continueWatchingIds.mapNotNull { byId[it] }
        val recentItems = recentIds.mapNotNull { byId[it] }
        return buildList {
            if (top10.isNotEmpty()) add(MoviesFeedRow.TopTenDaily(items = top10))
            if (continueItems.isNotEmpty()) add(MoviesFeedRow.ContinueWatching(items = continueItems))
            if (recentItems.isNotEmpty()) add(MoviesFeedRow.RecentlyAdded(items = recentItems))
            categories.forEach { (id, name) ->
                val directory = moviesByCategory[id].orEmpty()
                if (directory.isNotEmpty()) add(MoviesFeedRow.DirectoryRow(id, name, directory))
            }
        }
    }
}