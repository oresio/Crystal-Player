package com.crystalplayer.tv.ui.catalog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.TmdbClient
import com.crystalplayer.tv.data.XtreamCatalogCategory
import com.crystalplayer.tv.data.XtreamCatalogSource
import com.crystalplayer.tv.data.XtreamCredentials
import com.crystalplayer.tv.data.XtreamResult
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.home.HomeFragment
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.home.HomeRow
import com.crystalplayer.tv.home.HomeRowType
import com.crystalplayer.tv.home.HomeRowsAdapter
import com.crystalplayer.tv.home.buildHomeSections
import com.crystalplayer.tv.ui.home.HeroBannerBinder
import com.crystalplayer.tv.ui.home.HeroBannerItem
import com.crystalplayer.tv.ui.home.HeroTrailerSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

abstract class XtreamMediaFragment : Fragment() {
    protected abstract val isSeriesScreen: Boolean
    protected abstract val screenTitle: String
    private var heroBinder: HeroBannerBinder? = null
    private var rows: RecyclerView? = null
    private var categoryContainer: LinearLayout? = null
    private var stateView: TextView? = null
    private var allItems: List<HomePosterItem> = emptyList()
    private var categories: List<XtreamCatalogCategory> = emptyList()
    private var selectedCategory: String? = null
    private var host: HomeFragment.Host? = null
    private var heroItems: List<HomePosterItem> = emptyList()
    private var trendingItems: List<HomePosterItem> = emptyList()
    private var heroFocusJob: Job? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_catalog_media, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        host = activity as? HomeFragment.Host
        rows = view.findViewById(R.id.rv_catalog_rows)
        categoryContainer = view.findViewById(R.id.catalog_categories)
        stateView = view.findViewById(R.id.tv_catalog_state)
        rows?.layoutManager = LinearLayoutManager(requireContext())
        heroBinder = HeroBannerBinder(
            root = view.findViewById(R.id.hero_include),
            autoRotate = false,
            onWatch = { selected -> heroItems.firstOrNull { it.id == selected.id }?.let(::openItem) },
            onDetails = { selected -> heroItems.firstOrNull { it.id == selected.id }?.let(::openItem) },
        )
        loadCatalog()
    }

    private fun loadCatalog() {
        val saved = XtreamCredentialsStore(requireContext()).load()
        if (saved == null) { showState("Configura uma conta Xtream para carregar $screenTitle."); return }
        val xtream = XtreamCatalogSource(XtreamCredentials(saved.serverUrl, saved.username, saved.password))
        showState("A carregar $screenTitle…")
        viewLifecycleOwner.lifecycleScope.launch {
            val categoryResult = withContext(Dispatchers.IO) { xtream.getCategoriesResult(isSeriesScreen) }
            val catalogResult = withContext(Dispatchers.IO) {
                if (isSeriesScreen) xtream.getRecentSeriesResult(1000) else xtream.getRecentMoviesResult(1000)
            }
            trendingItems = runCatching {
                withContext(Dispatchers.IO) {
                    if (isSeriesScreen) TmdbClient().getTrendingSeries(100) else TmdbClient().getTrendingMovies(100)
                }
            }.getOrDefault(emptyList())
            categories = (categoryResult as? XtreamResult.Success)?.data.orEmpty()
            when (catalogResult) {
                is XtreamResult.Success -> {
                    allItems = catalogResult.data
                    renderCategories()
                    renderRows()
                    if (allItems.isEmpty()) showState("A lista Xtream não contém $screenTitle.")
                    else {
                        stateView?.visibility = View.GONE
                        rows?.visibility = View.VISIBLE
                    }
                }
                XtreamResult.AuthError -> showState("A autenticação Xtream falhou. Verifica a conta.")
                is XtreamResult.HttpError -> showState("Erro HTTP ${catalogResult.code}: ${catalogResult.message}")
                is XtreamResult.NetworkError -> showState(catalogResult.cause)
                is XtreamResult.ParseError -> showState(catalogResult.cause)
            }
        }
    }

    private fun renderCategories() {
        val container = categoryContainer ?: return
        container.removeAllViews()
        addCategoryButton(container, "Todos", null)
        categories.forEach { addCategoryButton(container, it.name, it.id) }
    }

    private fun addCategoryButton(container: LinearLayout, label: String, id: String?) {
        val button = TextView(requireContext()).apply {
            text = label
            setTextColor(if (selectedCategory == id) 0xFF38BDF8.toInt() else 0xFFF8FAFC.toInt())
            textSize = 14f
            isFocusable = true
            isClickable = true
            setPadding(dp(16), dp(9), dp(16), dp(9))
            setOnClickListener {
                selectedCategory = id
                renderCategories()
                renderRows()
            }
        }
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.marginEnd = dp(8)
        container.addView(button, lp)
    }

    private fun renderRows() {
        val filtered = selectedCategory?.let { id -> allItems.filter { it.categoryId == id } } ?: allItems
        val sections = buildHomeSections(
            movies = if (isSeriesScreen) emptyList() else filtered,
            series = if (isSeriesScreen) filtered else emptyList(),
            trendingMoviesTmdb = if (isSeriesScreen) emptyList() else trendingItems,
            trendingSeriesTmdb = if (isSeriesScreen) trendingItems else emptyList(),
            limitPerRow = 30
        )
        val ranked = if (isSeriesScreen) sections.trendingSeriesInList else sections.trendingMoviesInList
        val latest = if (isSeriesScreen) sections.latestSeriesInList else sections.latestMoviesInList
        val label = if (isSeriesScreen) "Séries" else "Filmes"
        val rowsData = listOf(
            HomeRow(if (isSeriesScreen) HomeRowType.TMDB_TOP_SERIES else HomeRowType.TMDB_TOP_MOVIES, "Mais vistos da semana · $label", ranked),
            HomeRow(if (isSeriesScreen) HomeRowType.IPTV_RECENT_SERIES else HomeRowType.IPTV_RECENT_MOVIES, "Últimos adicionados", latest)
        ).filter { it.items.isNotEmpty() }
        heroItems = (ranked + latest).distinctBy { it.id }.take(5)
        val banner = heroItems.map { item ->
            HeroBannerItem(
                id = item.id, title = item.title, backdropUrl = item.backdropUrl ?: item.posterUrl,
                clearLogoUrl = null, trailerThumbUrl = null, year = item.year.orEmpty(), genres = "",
                tmdbRating = item.ratings.takeIf { it.contains("TMDB", true) },
                imdbRating = item.ratings.takeIf { it.contains("IMDb", true) },
                scorePercent = item.ratings.takeIf { it.contains("%") }, synopsis = item.synopsis,
                trailer = item.trailerSource?.takeIf { it.isNotBlank() }?.let(::HeroTrailerSource)
            )
        }
        heroBinder?.bind(banner)
        rows?.adapter = HomeRowsAdapter(rowsData,
            loadImage = { image, url -> host?.loadPosterImage(image, url) },
            onItemFocused = { focused ->
                heroFocusJob?.cancel()
                heroFocusJob = viewLifecycleOwner.lifecycleScope.launch {
                    delay(300L)
                    if (!isAdded) return@launch
                    val index = heroItems.indexOfFirst { it.id == focused.id }
                    if (index >= 0) heroBinder?.showIndex(index)
                }
            },
            onItemClicked = ::openItem
        )
    }

    private fun openItem(item: HomePosterItem) { host?.onOpenMediaItem(item) }

    private fun showState(message: String) {
        stateView?.text = message
        stateView?.visibility = View.VISIBLE
        rows?.visibility = View.GONE
        rows?.adapter = null
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        heroFocusJob?.cancel()
        heroFocusJob = null
        heroBinder?.release()
        heroBinder = null
        rows = null
        categoryContainer = null
        stateView = null
        host = null
        allItems = emptyList()
        categories = emptyList()
        heroItems = emptyList()
        trendingItems = emptyList()
        selectedCategory = null
        super.onDestroyView()
    }
}
