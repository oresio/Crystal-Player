package com.crystalplayer.tv.ui

import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.bumptech.glide.Glide
import com.crystalplayer.tv.BuildConfig
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.OmdbClient
import com.crystalplayer.tv.data.TmdbClient
import com.crystalplayer.tv.data.XtreamCatalogSource
import com.crystalplayer.tv.data.XtreamCredentials as CatalogXtreamCredentials
import com.crystalplayer.tv.data.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.home.HomeFragment
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.home.HomeRepository
import com.crystalplayer.tv.home.HomeViewModel

class TvShellActivity : AppCompatActivity(), HomeFragment.Host {

    private lateinit var topBar: CrystalTopBarView
    private lateinit var watchStore: WatchProgressStore
    private lateinit var playbackLauncher: PlaybackLauncher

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
            onOpenSeries = { seriesItem ->
                // TODO: abrir ecrã de temporadas/episódios (Xtream get_series_info)
            }
        )

        topBar = findViewById(R.id.crystal_top_bar)
        topBar.bindCallbacks(
            onTabSelected = { tab ->
                when (tab) {
                    CrystalTopBarView.Tab.INICIO -> showFragment(HomeFragment())
                    CrystalTopBarView.Tab.TV -> Unit
                    CrystalTopBarView.Tab.FILMES -> Unit
                    CrystalTopBarView.Tab.SERIES -> Unit
                }
            },
            onSearchClick = { /* TODO: abrir pesquisa */ },
            onProfileClick = { /* TODO: abrir perfil / credenciais Xtream */ }
        )

        if (savedInstanceState == null) {
            topBar.setSelectedTab(CrystalTopBarView.Tab.INICIO)
            showFragment(HomeFragment())
        }
    }

    private fun showFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.screen_container, fragment)
            .commit()
    }

    override fun loadPosterImage(target: ImageView, url: String) {
        val imageUrl = url.trim()
        if (imageUrl.isBlank()) {
            Glide.with(target).clear(target)
            target.setImageDrawable(null)
            target.visibility = ImageView.INVISIBLE
            return
        }
        target.visibility = ImageView.VISIBLE
        Glide.with(target)
            .load(imageUrl)
            .centerCrop()
            .into(target)
    }

    override fun onOpenMediaItem(item: HomePosterItem) {
        playbackLauncher.open(item)
    }

    override fun provideHomeViewModel(): HomeViewModel = homeViewModel
}
