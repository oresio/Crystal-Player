package com.crystalplayer.tv.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.ui.CrystalHeroController
import com.crystalplayer.tv.ui.HeroMediaItem
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    interface Host {
        fun loadPosterImage(target: ImageView, url: String)
        fun onOpenMediaItem(item: HomePosterItem)
        fun provideHomeViewModel(): HomeViewModel
    }

    private var heroController: CrystalHeroController? = null
    private lateinit var rowsRecycler: RecyclerView
    private lateinit var scrollView: NestedScrollView
    private var lastFeedSignature: Int? = null
    private var lastHeroSignature: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val host = parentFragment as? Host ?: activity as? Host
            ?: error("Activity ou parentFragment tem de implementar HomeFragment.Host")

        scrollView = view.findViewById(R.id.home_scroll)
        rowsRecycler = view.findViewById(R.id.rv_home_rows)
        rowsRecycler.layoutManager = LinearLayoutManager(requireContext())

        val heroRoot = view.findViewById<View>(R.id.hero_include)
        heroController = CrystalHeroController(
            context = requireContext(),
            posterView = heroRoot.findViewById(R.id.iv_hero_poster),
            trailerView = heroRoot.findViewById(R.id.pv_hero_trailer),
            titleView = heroRoot.findViewById(R.id.tv_hero_title),
            metaView = heroRoot.findViewById(R.id.tv_hero_meta),
            ratingsView = heroRoot.findViewById(R.id.tv_hero_ratings),
            synopsisView = heroRoot.findViewById(R.id.tv_hero_synopsis),
            loadPoster = host::loadPosterImage
        )

        scrollView.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                if (scrollY > 180) heroController?.pauseTrailer()
            }
        )

        val viewModel = host.provideHomeViewModel()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    val feed = state.feed
                    val signature = listOf(
                        feed.continueWatching.map { it.id to it.progressPercent },
                        feed.tmdbTopMovies.map { it.id },
                        feed.tmdbTopSeries.map { it.id },
                        feed.xtreamRecentMovies.map { it.id },
                        feed.xtreamRecentSeries.map { it.id }
                    ).hashCode()

                    if (signature != lastFeedSignature) {
                        lastFeedSignature = signature
                        submitRows(feed, host, viewModel::onPosterFocused)
                    }

                    state.heroItem?.let { hero ->
                        val heroSig = "${hero.id}|${hero.ratings}|${hero.trailerSource}"
                        if (heroSig != lastHeroSignature) {
                            lastHeroSignature = heroSig
                            updateHero(hero)
                        }
                    }
                }
            }
        }

        if (savedInstanceState == null) viewModel.loadHome()
    }

    private fun submitRows(
        feed: HomeFeedData,
        host: Host,
        onFocused: (HomePosterItem) -> Unit
    ) {
        val rows = listOf(
            HomeRow(HomeRowType.CONTINUE_WATCHING, "Continuar a ver", feed.continueWatching),
            HomeRow(HomeRowType.TMDB_TOP_MOVIES, "Mais vistos no TMDB • Filmes", feed.tmdbTopMovies),
            HomeRow(HomeRowType.TMDB_TOP_SERIES, "Mais vistos no TMDB • Séries", feed.tmdbTopSeries),
            HomeRow(HomeRowType.IPTV_RECENT_MOVIES, "Filmes recentes (Xtream)", feed.xtreamRecentMovies),
            HomeRow(HomeRowType.IPTV_RECENT_SERIES, "Séries recentes (Xtream)", feed.xtreamRecentSeries)
        ).filter { it.items.isNotEmpty() }

        rowsRecycler.adapter = HomeRowsAdapter(
            rows = rows,
            loadImage = host::loadPosterImage,
            onItemFocused = onFocused,
            onItemClicked = host::onOpenMediaItem
        )
    }

    private fun updateHero(item: HomePosterItem) {
        heroController?.bind(
            HeroMediaItem(
                title = item.title,
                meta = item.meta,
                ratings = item.ratings,
                synopsis = item.synopsis,
                posterUrl = item.backdropUrl ?: item.posterUrl,
                trailerUrl = item.trailerSource
            )
        )
    }

    override fun onPause() {
        super.onPause()
        heroController?.pauseTrailer()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        heroController?.release()
        heroController = null
        lastFeedSignature = null
        lastHeroSignature = null
    }
}
