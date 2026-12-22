package com.crystalplayer.tv.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.ui.home.HeroBannerBinder
import com.crystalplayer.tv.ui.home.HeroBannerItem
import com.crystalplayer.tv.ui.home.SectionsAdapter
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {
    interface Host {
        fun loadPosterImage(target: ImageView, url: String)
        fun onOpenMediaItem(item: HomePosterItem)
        fun provideHomeViewModel(): HomeViewModel
    }

    private var heroBinder: HeroBannerBinder? = null
    private var heroItems: List<HeroBannerItem> = emptyList()
    private var sourceItems: List<HomePosterItem> = emptyList()
    private lateinit var rowsRecycler: RecyclerView
    private var lastFeedSignature: Int? = null
    private var lastHeroSignature: String? = null
    private var lastCatalogNotice: String? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val host = parentFragment as? Host ?: activity as? Host
            ?: error("Activity ou parentFragment tem de implementar HomeFragment.Host")
        rowsRecycler = view.findViewById(R.id.rv_home_rows)
        rowsRecycler.layoutManager = LinearLayoutManager(requireContext())

        heroBinder = HeroBannerBinder(
            root = view.findViewById(R.id.hero_include),
            onWatch = { selected -> sourceItems.firstOrNull { it.id == selected.id }?.let(host::onOpenMediaItem) },
            onDetails = { selected ->
                sourceItems.firstOrNull { it.id == selected.id }?.let(host::onOpenMediaItem)
            },
            onTrailerClick = {}
rystalplayer.tv.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.ui.home.HeroBannerBinder
import com.crystalplayer.tv.ui.home.HeroBannerItem
import com.crystalplayer.tv.ui.home.SectionsAdapter
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {
    interface Host {
        fun loadPosterImage(target: ImageView, url: String)
        fun onOpenMediaItem(item: HomePosterItem)
        fun provideHomeViewModel(): HomeViewModel
    }

    private var heroBinder: HeroBannerBinder? = null
    private var heroItems: List<HeroBannerItem> = emptyList()
    private var sourceItems: List<HomePosterItem> = emptyList()
    private lateinit var rowsRecycler: RecyclerView
    private var lastFeedSignature: Int? = null
    private var lastHeroSignature: String? = null
    private var lastCatalogNotice: String? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val host = parentFragment as? Host ?: activity as? Host
            ?: error("Activity ou parentFragment tem de implementar HomeFragment.Host")
        rowsRecycler = view.findViewById(R.id.rv_home_rows)
        rowsRecycler.layoutManager = LinearLayoutManager(requireContext())

        heroBinder = HeroBannerBinder(
            root = view.findViewById(R.id.hero_include),
            onWatch = { selected -> sourceItems.firstOrNull { it.id == selected.id }?.let(host::onOpenMediaItem) },
            onDetails = { selected ->
                sourceItems.firstOrNull { it.id == selected.id }?.let(host::onOpenMediaItem)
            },
            onTrailerClick = { selected ->
                val item = sourceItems.firstOrNull { it.id == selected.id }
                if (item?.trailerSource.isNullOrBlank()) {
                    android.widget.Toast.makeText(requireContext(), "Trailer indisponível para este título.", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(requireContext(), "Fonte de trailer ainda não reproduzível neste cartão.", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )

        val viewModel = host.provideHomeViewModel()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val notice = state.errorMessage ?: state.warningMessage
                    if (!notice.isNullOrBlank() && notice != lastCatalogNotice) {
                        lastCatalogNotice = notice
                        AlertDialog.Builder(requireContext())
                            .setTitle(if (state.isAuthError) "Autenticação Xtream" else if (state.errorMessage != null) "Catálogo" else "Aviso")
                            .setMessage(notice)
                            .setNegativeButton("Fechar", null)
                            .apply { if (state.errorMessage != null) setPositiveButton("Tentar novamente") { _, _ -> viewModel.loadHome() } }
                            .show()
                    } else if (notice.isNullOrBlank()) {
                        lastCatalogNotice = null
                    }
                    val feed = state.feed
                    val signature = listOf(feed.continueWatching.map { it.id to it.progressPercent },
                        feed.tmdbTopMovies.map { it.id }, feed.tmdbTopSeries.map { it.id },
                        feed.xtreamRecentMovies.map { it.id }, feed.xtreamRecentSeries.map { it.id }).hashCode()
                    if (signature != lastFeedSignature) {
                        lastFeedSignature = signature
                        val sections = buildHomeSections(
                            movies = feed.xtreamRecentMovies,
                            series = feed.xtreamRecentSeries,
                            trendingMoviesTmdb = feed.tmdbTopMovies,
                            trendingSeriesTmdb = feed.tmdbTopSeries,
                            limitPerRow = 20
                        )
                        val candidates = (sections.trendingMoviesInList + sections.trendingSeriesInList +
                            sections.latestMoviesInList + sections.latestSeriesInList)
                            .distinctBy { it.id }.take(5)
                        sourceItems = candidates
                        heroItems = candidates.map(::toHeroBannerItem)
                        heroBinder?.bind(heroItems)
                        submitRows(sections, host) { item ->
                            viewModel.onPosterFocused(item)
                            val index = sourceItems.indexOfFirst { it.id == item.id }
                            if (index >= 0) heroBinder?.showIndex(index)
                        }
                    }
                    state.heroItem?.let { hero ->
                        val index = sourceItems.indexOfFirst { it.id == hero.id }
                        if (index >= 0) heroBinder?.showIndex(index)
                    }
                }
            }
        }
        if (savedInstanceState == null) viewModel.loadHome()
    }

    private fun toHeroBannerItem(item: HomePosterItem) = HeroBannerItem(
        id = item.id, title = item.title, backdropUrl = item.backdropUrl ?: item.posterUrl,
        clearLogoUrl = null, trailerThumbUrl = item.backdropUrl ?: item.posterUrl,
        year = item.meta.split("•").firstOrNull()?.trim()?.takeIf { it.length == 4 }.orEmpty(),
        genres = "", quality = "", audio = "",
        tmdbRating = item.ratings.takeIf { it.contains("TMDB", true) },
        imdbRating = item.ratings.takeIf { it.contains("IMDb", true) },
        scorePercent = item.ratings.takeIf { it.contains("%") }, synopsis = item.synopsis, trailerSource = item.trailerSource
    )

    private fun submitRows(
        sections: HomeSectionsModel,
        host: Host,
        onFocused: (HomePosterItem) -> Unit
    ) {
        val rows = listOf(
            HomeRow(HomeRowType.TMDB_TOP_MOVIES, "Filmes mais vistos da semana", sections.trendingMoviesInList),
            HomeRow(HomeRowType.TMDB_TOP_SERIES, "Séries mais vistas da semana", sections.trendingSeriesInList),
            HomeRow(HomeRowType.IPTV_RECENT_MOVIES, "Últimos filmes adicionados", sections.latestMoviesInList),
            HomeRow(HomeRowType.IPTV_RECENT_SERIES, "Últimas séries adicionadas", sections.latestSeriesInList)
        ).filter { it.items.isNotEmpty() }

        rowsRecycler.layoutManager = LinearLayoutManager(
            requireContext(), LinearLayoutManager.VERTICAL, false
        )
        rowsRecycler.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        rowsRecycler.adapter = SectionsAdapter(
            onItemClick = host::onOpenMediaItem,
            onItemFocused = onFocused
        ).also { it.submitSections(rows) }
    }

    override fun onDestroyView() {
        heroBinder?.release()
        heroBinder = null
        heroItems = emptyList()
        sourceItems = emptyList()
        lastFeedSignature = null
        lastHeroSignature = null
        lastCatalogNotice = null
        super.onDestroyView()
    }
}