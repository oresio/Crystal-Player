package com.crystalplayer.tv.home

import com.crystalplayer.tv.data.CatalogSource
import com.crystalplayer.tv.data.ExternalRatings
import com.crystalplayer.tv.data.OmdbClient
import com.crystalplayer.tv.data.TmdbClient
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.data.XtreamResult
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
        when (val state = loadHomeFeedState(limitPerRow)) {
            is CatalogLoadState.Ready -> state.data
            is CatalogLoadState.Error -> throw IllegalStateException(state.message)
            CatalogLoadState.Loading -> HomeFeedData()
        }

    suspend fun loadHomeFeedState(
        limitPerRow: Int = HomeRow.MAX_POSTERS_PER_ROW
    ): CatalogLoadState<HomeFeedData> = withContext(Dispatchers.IO) {
        supervisorScope {
            val continueJob = async { runCatching { watchProgressStore.getContinueWatching(limitPerRow) } }
            val tmdbMoviesJob = async { runCatching { tmdbClient.getTrendingMovies(limitPerRow) } }
            val tmdbSeriesJob = async { runCatching { tmdbClient.getTrendingSeries(limitPerRow) } }

            val moviesJob = async {
                catalogSource?.let { source ->
                    runCatching { source.getRecentMoviesResult(limitPerRow) }
                        .getOrElse { XtreamResult.NetworkError(it.message ?: "Falha ao carregar filmes Xtream") }
                } ?: XtreamResult.NetworkError("Não existem credenciais Xtream configuradas.")
            }
            val seriesJob = async {
                catalogSource?.let { source ->
                    runCatching { source.getRecentSeriesResult(limitPerRow) }
                        .getOrElse { XtreamResult.NetworkError(it.message ?: "Falha ao carregar séries Xtream") }
                } ?: XtreamResult.NetworkError("Não existem credenciais Xtream configuradas.")
            }

            val continueItems = continueJob.await().getOrDefault(emptyList()).take(limitPerRow)
            val tmdbMovies = tmdbMoviesJob.await().getOrDefault(emptyList()).take(limitPerRow)
            val tmdbSeries = tmdbSeriesJob.await().getOrDefault(emptyList()).take(limitPerRow)
            val movieResult = moviesJob.await()
            val seriesResult = seriesJob.await()

            val movies = (movieResult as? XtreamResult.Success)?.data.orEmpty().take(limitPerRow)
            val series = (seriesResult as? XtreamResult.Success)?.data.orEmpty().take(limitPerRow)
            val feed = HomeFeedData(
                continueWatching = continueItems,
                tmdbTopMovies = tmdbMovies,
                tmdbTopSeries = tmdbSeries,
                xtreamRecentMovies = movies,
                xtreamRecentSeries = series
            )

            val hasAnyContent = continueItems.isNotEmpty() || tmdbMovies.isNotEmpty() ||
                tmdbSeries.isNotEmpty() || movies.isNotEmpty() || series.isNotEmpty()
            if (!hasAnyContent) {
                val failure = listOf(movieResult, seriesResult).firstNotNullOfOrNull { it.toCatalogError() }
                return@supervisorScope CatalogLoadState.Error(
                    failure?.first ?: "Não foi possível carregar o catálogo.",
                    failure?.second ?: false
                )
            }

            val warnings = buildList {
                movieResult.toWarning("filmes")?.let(::add)
                seriesResult.toWarning("séries")?.let(::add)
                if (tmdbMoviesJob.await().isFailure && tmdbSeriesJob.await().isFailure) {
                    add("Não foi possível atualizar os destaques TMDB.")
                }
            }
            CatalogLoadState.Ready(feed, warnings.joinToString(" ").ifBlank { null })
        }
    }

    suspend fun enrichRatings(title: String, year: String? = null): ExternalRatings? =
        omdbClient.fetchRatings(title, year)
}

private fun XtreamResult<List<HomePosterItem>>.toCatalogError(): Pair<String, Boolean>? = when (this) {
    is XtreamResult.AuthError -> "A autenticação Xtream falhou. Verifica as credenciais." to true
    is XtreamResult.HttpError -> "Erro Xtream HTTP $code: $message" to false
    is XtreamResult.NetworkError -> "Falha de rede Xtream: $cause" to false
    is XtreamResult.ParseError -> "Resposta Xtream inválida: $cause" to false
    is XtreamResult.Success -> null
}

private fun XtreamResult<List<HomePosterItem>>.toWarning(label: String): String? =
    toCatalogError()?.first?.let { "Falha ao carregar $label: $it" }
