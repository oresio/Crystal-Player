package com.crystalplayer.tv.home

import com.crystalplayer.tv.data.CatalogSource
import com.crystalplayer.tv.data.ExternalRatings
import com.crystalplayer.tv.data.OmdbClient
import com.crystalplayer.tv.data.TmdbClient
import com.crystalplayer.tv.data.WatchProgressStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext

data class HomeFeedData(
    val continueWatching: List<HomePosterItem> = emptyList(),
    val tmdbTopMovies: List<HomePosterItem> = emptyList(),
    val tmdbTopSeries: List<HomePosterItem> = emptyList(),
    val xtreamRecentMovies: List<HomePosterItem> = emptyList(),
    val xtreamRecentSeries: List<HomePosterItem> = emptyList()
)

class HomeRepository(
    private val tmdbClient: TmdbClient,
    private val omdbClient: OmdbClient,
    private val catalogSource: CatalogSource?,
    private val watchProgressStore: WatchProgressStore
) {
    suspend fun loadHomeFeed(limitPerRow: Int = HomeRow.MAX_POSTERS_PER_ROW): HomeFeedData =
        withContext(Dispatchers.IO) {
            supervisorScope {
                val continueJob = async { watchProgressStore.getContinueWatching(limitPerRow) }
                val tmdbMoviesJob = async { runCatching { tmdbClient.getTrendingMovies(limitPerRow) }.getOrDefault(emptyList()) }
                val tmdbSeriesJob = async { runCatching { tmdbClient.getTrendingSeries(limitPerRow) }.getOrDefault(emptyList()) }
                val xtreamMoviesJob = async {
                    catalogSource?.let { runCatching { it.getRecentMovies(limitPerRow) }.getOrDefault(emptyList()) }.orEmpty()
                }
                val xtreamSeriesJob = async {
                    catalogSource?.let { runCatching { it.getRecentSeries(limitPerRow) }.getOrDefault(emptyList()) }.orEmpty()
                }
                HomeFeedData(
                    continueWatching = continueJob.await().take(limitPerRow),
                    tmdbTopMovies = tmdbMoviesJob.await().take(limitPerRow),
                    tmdbTopSeries = tmdbSeriesJob.await().take(limitPerRow),
                    xtreamRecentMovies = xtreamMoviesJob.await().take(limitPerRow),
                    xtreamRecentSeries = xtreamSeriesJob.await().take(limitPerRow)
                )
            }
        }

    suspend fun enrichRatings(title: String, year: String? = null): ExternalRatings? =
        runCatching { omdbClient.fetchRatings(title, year) }.getOrNull()
}
