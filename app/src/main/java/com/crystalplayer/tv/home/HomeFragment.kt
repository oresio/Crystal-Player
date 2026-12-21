package com.crystalplayer.tv.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.ui.CrystalHeroController
import com.crystalplayer.tv.ui.HeroMediaItem

class HomeFragment(
    private val loadImage: (ImageView, String) -> Unit,
    private val onOpenItem: (HomePosterItem) -> Unit
) : Fragment() {

    private var heroController: CrystalHeroController? = null
    private lateinit var rowsRecycler: RecyclerView
    private lateinit var scrollView: NestedScrollView

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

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
            loadPoster = loadImage
        )

        // Pausa o trailer automaticamente quando o utilizador desce pelos carrosséis
        scrollView.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ ->
                if (scrollY > 180) {
                    heroController?.pauseTrailer()
                }
            }
        )
    }

    fun submitData(
        continueWatching: List<HomePosterItem>,
        tmdbTopMovies: List<HomePosterItem>,
        tmdbTopSeries: List<HomePosterItem>,
        iptvRecentMovies: List<HomePosterItem>,
        iptvRecentSeries: List<HomePosterItem>
    ) {
        val rows = listOf(
            HomeRow(HomeRowType.CONTINUE_WATCHING, "Continuar a ver", continueWatching),
            HomeRow(HomeRowType.TMDB_TOP_MOVIES, "Mais vistos no TMDB • Filmes", tmdbTopMovies),
            HomeRow(HomeRowType.TMDB_TOP_SERIES, "Mais vistos no TMDB • Séries", tmdbTopSeries),
            HomeRow(HomeRowType.IPTV_RECENT_MOVIES, "Filmes recentes (IPTV)", iptvRecentMovies),
            HomeRow(HomeRowType.IPTV_RECENT_SERIES, "Séries recentes (IPTV)", iptvRecentSeries)
        ).filter { it.items.isNotEmpty() }

        rowsRecycler.adapter = HomeRowsAdapter(
            rows = rows,
            loadImage = loadImage,
            onItemFocused = { item -> updateHeroFromItem(item) },
            onItemClicked = onOpenItem
        )

        // Inicializa o Hero com o primeiro item disponível
        rows.firstOrNull()?.limitedItems?.firstOrNull()?.let { first ->
            updateHeroFromItem(first)
        }
    }

    private fun updateHeroFromItem(item: HomePosterItem) {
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
    }
}
