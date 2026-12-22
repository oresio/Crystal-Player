package com.crystalplayer.tv.ui

import android.os.Bundle
import android.content.Intent
import android.widget.FrameLayout
import android.widget.ImageView
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.lifecycleScope
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.crystalplayer.tv.BuildConfig
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.OmdbClient
import com.crystalplayer.tv.data.TmdbClient
import com.crystalplayer.tv.data.XtreamCatalogSource
import com.crystalplayer.tv.data.XtreamCredentials as CatalogXtreamCredentials
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.xtream.XtreamLiveEpgSource
import com.crystalplayer.tv.data.xtream.XtreamLiveResult
import com.crystalplayer.tv.data.xtream.LiveChannelsSession
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.home.LiveTvFragment
import com.crystalplayer.tv.home.HomeFragment
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.ui.search.SearchFragment
import com.crystalplayer.tv.ui.movies.MoviesFragment
import com.crystalplayer.tv.ui.movies.MoviesHeroHost
import com.crystalplayer.tv.ui.movies.MoviePosterItem
import com.crystalplayer.tv.ui.series.SeriesFragment
import com.crystalplayer.tv.ui.series.SeriesHeroHost
import com.crystalplayer.tv.ui.series.SeriesPosterItem
import com.crystalplayer.tv.ui.home.HeroBannerBinder
import com.crystalplayer.tv.ui.home.HeroBannerItem
import com.crystalplayer.tv.ui.settings.SettingsFragment
import com.crystalplayer.tv.home.HomeRepository
import com.crystalplayer.tv.home.HomeViewModel
import com.crystalplayer.tv.ui.player.CrystalPlayerActivity
import com.crystalplayer.tv.ui.player.LiveChannelItem
import com.crystalplayer.tv.ui.series.SeriesDetailsActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TvShellActivity : AppCompatActivity(), HomeFragment.Host, SeriesHeroHost, MoviesHeroHost {

    private lateinit var topBar: CrystalTopBarView
    private lateinit var watchStore: WatchProgressStore
    private lateinit var playbackLauncher: PlaybackLauncher
    private var seriesHeroBinder: HeroBannerBinder? = null
    private lateinit var seriesHeroHostView: View
    private val liveEpgSource = XtreamLiveEpgSource()

    private val homeViewModel: HomeViewModel by lazy {
        val repo = HomeRepository(
            tmdbClient = TmdbClient(),
            omdbClient = OmdbClient(),
            catalogSource = XtreamCredentialsStore(applicationContext).load()?.let { credentials ->
                XtreamCatalogSource(
                    CatalogXtreamCredentials(
                        baseUrl = credentials.serverUrl,
                        username = credentials.username,
                        password = credentials.password
                    )
                )
            },
            watchProgressStore = watchStore
        )
        ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HomeViewModel(repo) as T
        })[HomeViewModel::class.java]
    }

    private val playerActivityLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            homeViewModel.refreshContinueWatching()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_tv_shell)

        val root = findViewById<FrameLayout>(R.id.tv_shell_root)
        CrystalEdgeToEdge.apply(window, root)

        watchStore = WatchProgressStore(applicationContext)
        playbackLauncher = PlaybackLauncher(
            context = this,
            watchStore = watchStore,
            playerLauncher = playerActivityLauncher,
            onOpenSeries = { seriesItem -> openSeriesDetails(seriesItem) }
        )

        topBar = findViewById(R.id.crystal_top_bar)
        seriesHeroHostView = findViewById(R.id.series_hero_host)
        seriesHeroBinder = HeroBannerBinder(seriesHeroHostView, lifecycleScope)
        val contentContainer = findViewById<View>(R.id.screen_container)
        contentContainer.setPadding(
            contentContainer.paddingLeft,
            0,
            contentContainer.paddingRight,
            contentContainer.paddingBottom
        )
        topBar.bringToFront()
        topBar.bindCallbacks(
            onTabSelected = { tab ->
                when (tab) {
                    CrystalTopBarView.Tab.INICIO -> showFragment(HomeFragment())
                    CrystalTopBarView.Tab.TV -> showFragment(LiveTvFragment())
                    CrystalTopBarView.Tab.FILMES -> showFragment(MoviesFragment())
                    CrystalTopBarView.Tab.SERIES -> showFragment(SeriesFragment())
                }
            },
            onSearchClick = { showFragment(SearchFragment()) },
            onProfileClick = { showFragment(SettingsFragment()) }
        )

        if (savedInstanceState == null) {
            topBar.setSelectedTab(CrystalTopBarView.Tab.INICIO)
            showFragment(HomeFragment())
        }
    }

    private fun openLiveTv() {
        val credentials = XtreamCredentialsStore(applicationContext).load()
        if (credentials == null) {
            showLiveTvError("Não existem credenciais Xtream guardadas.")
            return
        }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { liveEpgSource.fetchLiveStreams(credentials) }
            when (result) {
                is XtreamLiveResult.Success -> {
                    if (result.data.isEmpty()) {
                        showLiveTvError("O servidor Xtream não devolveu canais.")
                        return@launch
                    }
                    LiveChannelsSession.updateChannels(result.data)
                    val first = result.data.first()
                    val playerIntent = Intent(this@TvShellActivity, CrystalPlayerActivity::class.java).apply {
                        putExtra(CrystalPlayerActivity.EXTRA_IS_LIVE, true)
                        putExtra(CrystalPlayerActivity.EXTRA_STREAM_URL, first.streamUrl)
                        putExtra(CrystalPlayerActivity.EXTRA_TITLE, first.name)
                        putExtra(CrystalPlayerActivity.EXTRA_META_OR_EPG, "A carregar EPG...")
                        putExtra(CrystalPlayerActivity.EXTRA_ARTWORK_URL, first.logoUrl)
                    }
                    playerActivityLauncher.launch(playerIntent)
                }
                is XtreamLiveResult.AuthError -> showLiveTvError(result.message, retry = true)
                is XtreamLiveResult.NetworkError -> showLiveTvError(result.message, retry = true)
            }
        }
    }

    private fun showLiveTvError(message: String, retry: Boolean = false) {
        val builder = AlertDialog.Builder(this).setTitle("Live TV").setMessage(message)
            .setNegativeButton("Fechar", null)
        if (retry) builder.setPositiveButton("Tentar novamente") { _, _ -> openLiveTv() }
        builder.show()
    }

    private fun showFragment(fragment: Fragment) {
        val hasHeroFeed = fragment is SeriesFragment || fragment is MoviesFragment
        seriesHeroHostView.visibility = if (hasHeroFeed) View.VISIBLE else View.GONE
        val content = findViewById<View>(R.id.screen_container)
        (content.layoutParams as? FrameLayout.LayoutParams)?.let { params ->
            params.topMargin = if (hasHeroFeed) (390 * resources.displayMetrics.density).toInt() else 0
            content.layoutParams = params
        }
        topBar.bringToFront()
        supportFragmentManager.beginTransaction()
            .replace(R.id.screen_container, fragment)
            .commit()
    }

    override fun loadPosterImage(target: ImageView, url: String) {
        val imageUrl = url.trim()
        if (imageUrl.isBlank()) {
            Glide.with(target.context).clear(target)
            target.setImageDrawable(null)
            target.setTag(R.id.tag_poster_url, null)
            target.visibility = android.view.View.INVISIBLE
            return
        }
        target.visibility = android.view.View.VISIBLE
        target.setTag(R.id.tag_poster_url, imageUrl)
        Glide.with(target.context)
            .load(imageUrl)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .placeholder(R.drawable.bg_crystal_input)
            .error(R.drawable.bg_crystal_input)
            .centerCrop()
            .into(target)
    }

    override fun onOpenMediaItem(item: HomePosterItem) {
        if (item.id.startsWith("xtream_series_")) openSeriesDetails(item)
        else playbackLauncher.open(item)
    }

    private fun openSeriesDetails(item: HomePosterItem) {
        val seriesId = item.id.removePrefix("xtream_series_").takeIf { it != item.id }.orEmpty()
        if (seriesId.isBlank()) {
            AlertDialog.Builder(this).setTitle("Séries")
                .setMessage("Não foi possível identificar a série no catálogo Xtream.")
                .setPositiveButton("Fechar", null).show()
            return
        }
        startActivity(Intent(this, SeriesDetailsActivity::class.java).apply {
            putExtra(SeriesDetailsActivity.EXTRA_SERIES_ID, seriesId)
            putExtra(SeriesDetailsActivity.EXTRA_TITLE, item.title)
            putExtra(SeriesDetailsActivity.EXTRA_BACKDROP, item.backdropUrl)
            putExtra(SeriesDetailsActivity.EXTRA_POSTER, item.posterUrl)
        })
    }


    override fun onSeriesHeroItemFocused(item: SeriesPosterItem) {
        val source = item.source
        val hero = HeroBannerItem(
            id = source.id,
            title = source.title,
            backdropUrl = source.backdropUrl,
            clearLogoUrl = null,
            year = source.year.orEmpty(),
            genres = "",
            tmdbRating = source.ratings.takeIf { it.contains("TMDB", true) },
            imdbRating = source.ratings.takeIf { it.contains("IMDb", true) },
            scorePercent = source.ratings.takeIf { it.contains("%") },
            synopsis = source.synopsis,
            posterUrl = source.posterUrl
        )
        seriesHeroBinder?.bind(listOf(hero))
    }

    override fun onOpenSeriesDetails(item: SeriesPosterItem) {
        openSeriesDetails(item.source)
    }


    override fun onMovieHeroItemFocused(item: MoviePosterItem) {
        val source = item.source
        val hero = HeroBannerItem(
            id = source.id,
            title = source.title,
            backdropUrl = source.backdropUrl,
            clearLogoUrl = item.clearLogoUrl,
            year = source.year.orEmpty(),
            genres = "",
            tmdbRating = source.ratings.takeIf { it.contains("TMDB", true) },
            imdbRating = source.ratings.takeIf { it.contains("IMDb", true) },
            scorePercent = source.ratings.takeIf { it.contains("%") },
            synopsis = source.synopsis,
            posterUrl = source.posterUrl
        )
        seriesHeroBinder?.bind(listOf(hero))
    }

    override fun onOpenMoviePlayback(item: MoviePosterItem) {
        playbackLauncher.open(item.source)
    }

    override fun onDestroy() {
        seriesHeroBinder?.release()
        seriesHeroBinder = null
        super.onDestroy()
    }

    override fun provideHomeViewModel(): HomeViewModel = homeViewModel
}
