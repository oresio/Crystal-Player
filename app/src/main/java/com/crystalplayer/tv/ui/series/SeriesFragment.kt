package com.crystalplayer.tv.ui.series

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
import com.crystalplayer.tv.home.buildHomeSections
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

interface SeriesHeroHost {
    fun onSeriesHeroItemFocused(item: SeriesPosterItem)
    fun onOpenSeriesDetails(item: SeriesPosterItem)
}

class SeriesFragment : Fragment() {
    private val handler = Handler(Looper.getMainLooper())
    private var pendingFocusRunnable: Runnable? = null
    private var lastDispatchedHeroId: String? = null
    private var rvFeed: RecyclerView? = null
    private var progressBar: ProgressBar? = null
    private var adapter: SeriesFeedAdapter? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_series_feed, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        rvFeed = view.findViewById(R.id.rvSeriesVerticalFeed)
        progressBar = view.findViewById(R.id.pbSeriesLoading)
        adapter = SeriesFeedAdapter(
            onItemFocused = ::scheduleHeroUpdate,
            onItemClicked = { item -> findHost()?.onOpenSeriesDetails(item) }
        )
        rvFeed?.layoutManager = LinearLayoutManager(requireContext())
        rvFeed?.adapter = adapter
        rvFeed?.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        loadSeriesFeed()
    }

    private fun loadSeriesFeed() {
        val credentials = XtreamCredentialsStore(requireContext()).load()
        if (credentials == null) {
            progressBar?.visibility = View.GONE
            Toast.makeText(requireContext(), "Configura uma conta Xtream para carregar séries.", Toast.LENGTH_LONG).show()
            return
        }
        progressBar?.visibility = View.VISIBLE
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val source = XtreamCatalogSource(XtreamCredentials(credentials.serverUrl, credentials.username, credentials.password))
                val categories = source.getCategoriesResult(true)
                val catalog = source.getRecentSeriesResult(Int.MAX_VALUE)
                val dailyTrending = runCatching { TmdbClient().getDailyTrendingSeries(100) }.getOrDefault(emptyList())
                val continueWatching = runCatching { WatchProgressStore(requireContext()).getContinueWatching(Int.MAX_VALUE) }
                    .getOrDefault(emptyList()).filter { it.id.startsWith("xtream_series_") || it.id.startsWith("series_") }
                FeedLoadResult(categories, catalog, dailyTrending, continueWatching)
            }
            if (!isAdded) return@launch
            progressBar?.visibility = View.GONE
            when (val catalog = result.catalog) {
                is XtreamResult.Success -> {
                    val allSeries = catalog.data
                    val categories = (result.categories as? XtreamResult.Success)?.data.orEmpty()
                    val sections = buildHomeSections(
                        movies = emptyList(),
                        series = allSeries,
                        trendingMoviesTmdb = emptyList(),
                        trendingSeriesTmdb = result.dailyTrending,
                        limitPerRow = Int.MAX_VALUE
                    )
                    val topTen = sections.trendingSeriesInList.take(10).mapIndexed { index, item -> item.toSeriesPoster(index + 1) }
                    val continueItems = result.continueWatching.map { saved ->
                        val seriesId = when {
                            saved.id.startsWith("xtream_series_") -> saved.id.removePrefix("xtream_series_")
                            saved.id.startsWith("series_") -> saved.id.removePrefix("series_").substringBefore("_episode_")
                            else -> ""
                        }
                        val current = allSeries.firstOrNull { it.id == "xtream_series_$seriesId" } ?: saved.copy(
                            id = "xtream_series_$seriesId",
                            title = saved.title.substringBefore(" · T").ifBlank { saved.title }
                        )
                        current.toSeriesPoster()
                    }
                    val latest = sections.latestSeriesInList.map { it.toSeriesPoster() }
                    val rows = buildList {
                        if (topTen.isNotEmpty()) add(SeriesFeedRow("tmdb_daily_top10", "Top 10 séries do dia · TMDb", topTen))
                        if (continueItems.isNotEmpty()) add(SeriesFeedRow("continue_watching_series", "Continuar a ver", continueItems))
                        if (latest.isNotEmpty()) add(SeriesFeedRow("latest_series", "Mais recentes", latest))
                        categories.forEach { category ->
                            val items = allSeries.asSequence()
                                .filter { it.categoryId == category.id }
                                .map { it.toSeriesPoster() }
                                .toList()
                            if (items.isNotEmpty()) add(SeriesFeedRow("category_${category.id}", category.name, items))
                        }
                    }
                    adapter?.submitRows(rows)
                    val initial = rows.firstOrNull()?.items?.firstOrNull()
                    if (initial != null && lastDispatchedHeroId == null) dispatchHeroUpdate(initial)
                    if (rows.isEmpty()) Toast.makeText(requireContext(), "Não existem séries no catálogo Xtream.", Toast.LENGTH_LONG).show()
                }
                XtreamResult.AuthError -> Toast.makeText(requireContext(), "A autenticação Xtream falhou.", Toast.LENGTH_LONG).show()
                is XtreamResult.HttpError -> Toast.makeText(requireContext(), "Erro Xtream HTTP ${catalog.code}.", Toast.LENGTH_LONG).show()
                is XtreamResult.NetworkError -> Toast.makeText(requireContext(), catalog.cause, Toast.LENGTH_LONG).show()
                is XtreamResult.ParseError -> Toast.makeText(requireContext(), catalog.cause, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun HomePosterItem.toSeriesPoster(rank: Int? = null) = SeriesPosterItem(
        seriesId = id.removePrefix("xtream_series_"),
        title = title,
        posterUrl = posterUrl.takeIf { it.isNotBlank() },
        backdropUrl = backdropUrl,
        rankBadge = rank,
        source = this
    )

    private data class FeedLoadResult(
        val categories: XtreamResult<List<XtreamCatalogCategory>>,
        val catalog: XtreamResult<List<HomePosterItem>>,
        val dailyTrending: List<HomePosterItem>,
        val continueWatching: List<HomePosterItem>
    )

    fun scheduleHeroUpdate(item: SeriesPosterItem) {
        pendingFocusRunnable?.let(handler::removeCallbacks)
        val runnable = Runnable { dispatchHeroUpdate(item) }
        pendingFocusRunnable = runnable
        handler.postDelayed(runnable, 300L)
    }

    private fun dispatchHeroUpdate(item: SeriesPosterItem) {
        if (lastDispatchedHeroId == item.seriesId) return
        lastDispatchedHeroId = item.seriesId
        findHost()?.onSeriesHeroItemFocused(item)
    }

    private fun findHost(): SeriesHeroHost? =
        (activity as? SeriesHeroHost) ?: (parentFragment as? SeriesHeroHost)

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
