package com.crystalplayer.tv.ui.movies

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.TmdbClient
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.data.XtreamCatalogCategory
import com.crystalplayer.tv.data.XtreamCatalogSource
import com.crystalplayer.tv.data.XtreamCredentials
import com.crystalplayer.tv.data.XtreamResult
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.home.HomePosterItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface MoviesHeroHost {
    fun onMovieHeroItemFocused(item: MoviePosterItem)
    fun onOpenMoviePlayback(item: MoviePosterItem)
}

class MoviesFragment : Fragment() {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingFocusRunnable: Runnable? = null
    private var lastDispatchedHeroId: String? = null
    private var rvFeed: RecyclerView? = null
    private var progressBar: ProgressBar? = null
    private var adapter: MoviesFeedAdapter? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_movies_feed, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        rvFeed = view.findViewById(R.id.rvMoviesVerticalFeed)
        progressBar = view.findViewById(R.id.pbMoviesLoading)
        adapter = MoviesFeedAdapter(
            onItemFocused = ::scheduleHeroUpdate,
            onItemClicked = { item -> findHost()?.onOpenMoviePlayback(item) }
        )
        rvFeed?.layoutManager = LinearLayoutManager(requireContext())
        rvFeed?.adapter = adapter
        rvFeed?.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        loadMoviesFeed()
    }

    private fun loadMoviesFeed() {
        val appContext = requireContext().applicationContext
        val credentials = XtreamCredentialsStore(appContext).load()
        if (credentials == null) {
            progressBar?.visibility = View.GONE
            Toast.makeText(requireContext(), "Configura uma conta Xtream para carregar filmes.", Toast.LENGTH_LONG).show()
            return
        }
        progressBar?.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val source = XtreamCatalogSource(XtreamCredentials(credentials.serverUrl, credentials.username, credentials.password))
                val categories = source.getCategoriesResult(false)
                val catalog = source.getRecentMoviesResult(Int.MAX_VALUE)
                val dailyTrending = runCatching { TmdbClient().getDailyTrendingMovies(100) }.getOrDefault(emptyList())
                val continueWatching = runCatching { WatchProgressStore(appContext).getContinueWatching(Int.MAX_VALUE) }
                    .getOrDefault(emptyList()).filter { it.id.startsWith("xtream_vod_") }
                MoviesLoadResult(categories, catalog, dailyTrending, continueWatching)
            }
            if (!isAdded) return@launch
            progressBar?.visibility = View.GONE
            when (val catalog = result.catalog) {
                is XtreamResult.Success -> {
                    val allMovies = catalog.data.map { item ->
                        item.copy(tmdbId = item.tmdbId?.takeIf { it.isNotBlank() })
                    }
                    val categoryRows = (result.categories as? XtreamResult.Success)?.data.orEmpty()
                    val posters = allMovies.map { it.toMoviePoster() }
                    val byCategory = categoryRows.associate { category ->
                        category.id to posters.filter { it.source.categoryId == category.id }
                    }
                    val dailyOrder = result.dailyTrending.mapNotNull { it.tmdbId?.toIntOrNull() }
                    val continueIds = result.continueWatching.map { it.id.removePrefix("xtream_vod_") }
                    val recentIds = allMovies.map { it.id.removePrefix("xtream_vod_") }
                    val rows = MoviesFeedBuilder.build(
                        allMovies = posters,
                        categories = categoryRows.map { it.id to it.name },
                        moviesByCategory = byCategory,
                        tmdbDailyOrder = dailyOrder,
                        continueWatchingIds = continueIds,
                        recentIds = recentIds
                    )
                    adapter?.submitRows(rows)
                    val initial = rows.firstOrNull()?.items?.firstOrNull()
                    if (initial != null && lastDispatchedHeroId == null) dispatchHeroUpdate(initial)
                    if (rows.isEmpty()) Toast.makeText(requireContext(), "Não existem filmes no catálogo Xtream.", Toast.LENGTH_LONG).show()
                }
                XtreamResult.AuthError -> Toast.makeText(requireContext(), "A autenticação Xtream falhou.", Toast.LENGTH_LONG).show()
                is XtreamResult.HttpError -> Toast.makeText(requireContext(), "Erro Xtream HTTP ${catalog.code}.", Toast.LENGTH_LONG).show()
                is XtreamResult.NetworkError -> Toast.makeText(requireContext(), catalog.cause, Toast.LENGTH_LONG).show()
                is XtreamResult.ParseError -> Toast.makeText(requireContext(), catalog.cause, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun HomePosterItem.toMoviePoster(rank: Int? = null): MoviePosterItem {
        val id = id.removePrefix("xtream_vod_")
        return MoviePosterItem(
            streamId = id,
            title = title,
            posterUrl = posterUrl.takeIf { it.isNotBlank() },
            backdropUrl = backdropUrl,
            clearLogoUrl = null,
            tmdbId = tmdbId?.toIntOrNull(),
            ratingText = ratings.takeIf { it.isNotBlank() },
            rankBadge = rank,
            source = this
        )
    }

    private data class MoviesLoadResult(
        val categories: XtreamResult<List<XtreamCatalogCategory>>,
        val catalog: XtreamResult<List<HomePosterItem>>,
        val dailyTrending: List<HomePosterItem>,
        val continueWatching: List<HomePosterItem>
    )

    private fun scheduleHeroUpdate(item: MoviePosterItem) {
        pendingFocusRunnable?.let(handler::removeCallbacks)
        val runnable = Runnable { dispatchHeroUpdate(item) }
        pendingFocusRunnable = runnable
        handler.postDelayed(runnable, 300L)
    }

    private fun dispatchHeroUpdate(item: MoviePosterItem) {
        if (lastDispatchedHeroId == item.streamId) return
        lastDispatchedHeroId = item.streamId
        findHost()?.onMovieHeroItemFocused(item)
    }

    private fun findHost(): MoviesHeroHost? =
        (activity as? MoviesHeroHost) ?: (parentFragment as? MoviesHeroHost)

    override fun onDestroyView() {
        pendingFocusRunnable?.let(handler::removeCallbacks)
        pendingFocusRunnable = null
        adapter?.clearScrollStates()
        rvFeed?.adapter = null
        rvFeed = null
        progressBar = null
        adapter = null
        super.onDestroyView()
    }
}
