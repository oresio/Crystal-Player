package com.crystalplayer.tv.ui.shell

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import android.util.Log
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.media3.ui.PlayerView
import androidx.appcompat.app.AlertDialog
import com.bumptech.glide.Glide
import com.crystalplayer.tv.player.VodPlaybackController
import com.crystalplayer.tv.player.VodProgressStore
import com.crystalplayer.tv.xtream.XtreamClient
import com.crystalplayer.tv.xtream.XtreamCredentialsStore
import com.crystalplayer.tv.xtream.SeriesSeason
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.epg.EpgCacheRepository
import com.crystalplayer.tv.player.LivePlaybackController
import com.crystalplayer.tv.xtream.MediaCatalogItem
import com.crystalplayer.tv.xtream.MediaKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.launch
import com.crystalplayer.tv.xtream.CatalogLoadState
import com.crystalplayer.tv.xtream.XtreamCatalogBundle
import com.crystalplayer.tv.xtream.XtreamHttpException
import com.crystalplayer.tv.xtream.XtreamParseException
import java.net.SocketTimeoutException
import java.io.IOException
import kotlinx.coroutines.withContext

class CrystalShellActivity : AppCompatActivity() {
    private lateinit var heroController: HeroBannerController
    private lateinit var sectionsAdapter: ShellSectionAdapter
    private var focusedItem: MediaCatalogItem? = null
    private var liveBucket = CategoryBucket()
    private var vodBucket = CategoryBucket()
    private var seriesBucket = CategoryBucket()
    private var activeTab: ShellTab = ShellTab.HOME
    private var lastFocusedTab: ShellTab = ShellTab.HOME
    private lateinit var trayRecycler: RecyclerView
    private var focusedCardView: View? = null
    private var liveController: LivePlaybackController? = null
    private var liveLayer: FrameLayout? = null
    private var vodController: VodPlaybackController? = null
    private var vodLayer: FrameLayout? = null
    private val xtreamClient by lazy { XtreamClient() }
    private val credentialsStore by lazy { XtreamCredentialsStore(this) }
    private val epgRepo by lazy { EpgCacheRepository(cacheDir) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_crystal_shell)
        setupNavigation()
        setupTray()
        heroController = HeroBannerController(findViewById<ConstraintLayout>(R.id.heroBannerRoot), lifecycleScope)
        heroController.bind(HeroBannerUiModel("initial", getString(R.string.app_name), backdropLandscapeUrl = null))
        bindExplicitDpadNavigation()
        findViewById<View>(R.id.navHome).requestFocus()
        loadCachedEpg()
        loadXtreamCatalog()
    }

    private fun setupNavigation() {
        val tabs = listOf(
            findViewById<View>(R.id.navHome),
            findViewById<View>(R.id.navTv),
            findViewById<View>(R.id.navMovies),
            findViewById<View>(R.id.navSeries)
        )
        tabs.forEachIndexed { index, view ->
            view.isSelected = index == 0
            view.setOnFocusChangeListener { target, focused ->
                target.animate().scaleX(if (focused) 1.05f else 1f)
                    .scaleY(if (focused) 1.05f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
                if (focused) {
                    lastFocusedTab = tabForView(target.id)
                }
            }
            view.setOnClickListener {
                tabs.forEachIndexed { selected, tab -> tab.isSelected = selected == index }
                onSectionSelected(index)
            }
        }
        findViewById<TextView>(R.id.btnSearch).setOnFocusChangeListener { view, focused ->
            view.animate().scaleX(if (focused) 1.05f else 1f)
                .scaleY(if (focused) 1.05f else 1f).setDuration(120L).start()
        }
    }

    private fun setupTray() {
        trayRecycler = findViewById(R.id.shellTrayContainer)
        trayRecycler.layoutManager = LinearLayoutManager(this, RecyclerView.VERTICAL, false)
        trayRecycler.itemAnimator = null
        trayRecycler.clipChildren = false
        trayRecycler.clipToPadding = false
        trayRecycler.isFocusable = false
        trayRecycler.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        val sharedPool = RecyclerView.RecycledViewPool()
        sectionsAdapter = ShellSectionAdapter(
            sharedPool,
            onItemFocused = { item ->
                focusedCardView = trayRecycler.findFocus() ?: focusedCardView
                bindHeroFromItem(item)
            },
            onItemPlay = ::onItemPlay,
            epgLookup = ::epgForItem,
            onRetry = ::loadXtreamCatalog,
            onBoundaryFocus = ::onSectionBoundaryFocus
        )
        trayRecycler.adapter = sectionsAdapter
    }

    fun submitCatalogItems(items: List<MediaCatalogItem>) {
        liveBucket = bucketFromItems(items.filter { it.kind == MediaKind.LIVE })
        vodBucket = bucketFromItems(items.filter { it.kind == MediaKind.VOD })
        seriesBucket = bucketFromItems(items.filter { it.kind == MediaKind.SERIES })
        renderShellState()
    }

    private fun bucketFromItems(items: List<MediaCatalogItem>) = CategoryBucket(
        items = items.distinctBy { it.id },
        status = if (items.isEmpty()) CategoryStatus.EMPTY else CategoryStatus.LOADED
    )

    private fun loadXtreamCatalog() {
        liveBucket = liveBucket.copy(status = CategoryStatus.LOADING, lastError = null, isStale = liveBucket.items.isNotEmpty())
        vodBucket = vodBucket.copy(status = CategoryStatus.LOADING, lastError = null, isStale = vodBucket.items.isNotEmpty())
        seriesBucket = seriesBucket.copy(status = CategoryStatus.LOADING, lastError = null, isStale = seriesBucket.items.isNotEmpty())
        renderShellState()

        lifecycleScope.launch {
            val creds = try {
                withContext(Dispatchers.IO) { credentialsStore.read() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (creds == null) {
                setAllCategoryErrors("Adiciona as credenciais Xtream para carregar esta categoria.")
                renderShellState()
                return@launch
            }

            val authenticated = try {
                xtreamClient.authenticate(creds)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = if (error is XtreamHttpException && error.statusCode in setOf(401, 403)) {
                    "Autenticação recusada pelo servidor. Confirma servidor, utilizador e palavra-passe."
                } else {
                    error.message?.takeIf { it.isNotBlank() } ?: "Não foi possível contactar o servidor Xtream."
                }
                setAllCategoryErrors(message)
                renderShellState()
                return@launch
            }
            if (!authenticated) {
                setAllCategoryErrors("Autenticação recusada pelo servidor. Confirma servidor, utilizador e palavra-passe.")
                renderShellState()
                return@launch
            }

            val bundle = supervisorScope {
                val live = async(Dispatchers.IO) { loadCatalogState("LIVE") { xtreamClient.fetchLiveStreams(creds) } }
                val vod = async(Dispatchers.IO) { loadCatalogState("VOD") { xtreamClient.fetchVodStreams(creds) } }
                val series = async(Dispatchers.IO) { loadCatalogState("SERIES") { xtreamClient.fetchSeries(creds) } }
                XtreamCatalogBundle(live.await(), vod.await(), series.await())
            }

            liveBucket = reduceBucket(liveBucket, bundle.live)
            vodBucket = reduceBucket(vodBucket, bundle.vod)
            seriesBucket = reduceBucket(seriesBucket, bundle.series)
            renderShellState()
            if (focusedItem == null) {
                (liveBucket.items + vodBucket.items + seriesBucket.items).firstOrNull()?.let(::bindHeroFromItem)
            }
        }
    }

    private fun setAllCategoryErrors(message: String) {
        liveBucket = liveBucket.copy(status = CategoryStatus.ERROR, lastError = message, isStale = liveBucket.items.isNotEmpty())
        vodBucket = vodBucket.copy(status = CategoryStatus.ERROR, lastError = message, isStale = vodBucket.items.isNotEmpty())
        seriesBucket = seriesBucket.copy(status = CategoryStatus.ERROR, lastError = message, isStale = seriesBucket.items.isNotEmpty())
    }

    private suspend fun loadCatalogState(
        category: String,
        fetch: suspend () -> List<MediaCatalogItem>
    ): CatalogLoadState<MediaCatalogItem> = try {
        val items = fetch()
        if (items.isEmpty()) {
            Log.i(SHELL_TAG, "catalog_state category=$category state=EMPTY item_count=0")
            CatalogLoadState.Empty()
        } else {
            Log.i(SHELL_TAG, "catalog_state category=$category state=SUCCESS item_count=${items.size}")
            CatalogLoadState.Success(items)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        val kind = when (error) {
            is XtreamHttpException -> if (error.statusCode in setOf(401, 403)) {
                CatalogLoadState.FailureKind.AUTH
            } else {
                CatalogLoadState.FailureKind.HTTP
            }
            is SocketTimeoutException -> CatalogLoadState.FailureKind.TIMEOUT
            is XtreamParseException, is org.json.JSONException -> CatalogLoadState.FailureKind.PARSE
            is IOException -> CatalogLoadState.FailureKind.NETWORK
            else -> CatalogLoadState.FailureKind.NETWORK
        }
        Log.w(
            SHELL_TAG,
            "catalog_state category=$category state=ERROR failure=${kind.name} http=${(error as? XtreamHttpException)?.statusCode ?: 0}"
        )
        CatalogLoadState.Error(
            kind,
            error.message?.takeIf { it.isNotBlank() } ?: "Falha ao carregar catálogo ($kind).",
            (error as? XtreamHttpException)?.statusCode
        )
    }

    private fun reduceBucket(
        previous: CategoryBucket,
        state: CatalogLoadState<MediaCatalogItem>
    ): CategoryBucket = when (state) {
        is CatalogLoadState.Success -> if (state.items.isNotEmpty()) {
            CategoryBucket(state.items.distinctBy { it.id }, CategoryStatus.LOADED)
        } else {
            previous.copy(status = CategoryStatus.EMPTY, lastError = null, isStale = previous.items.isNotEmpty())
        }
        is CatalogLoadState.Empty -> previous.copy(
            status = CategoryStatus.EMPTY,
            lastError = state.message,
            isStale = previous.items.isNotEmpty()
        )
        is CatalogLoadState.Error -> previous.copy(
            status = CategoryStatus.ERROR,
            lastError = state.message,
            isStale = previous.items.isNotEmpty()
        )
        CatalogLoadState.Loading -> previous.copy(
            status = CategoryStatus.LOADING,
            lastError = null,
            isStale = previous.items.isNotEmpty()
        )
    }

    private fun bindExplicitDpadNavigation() {
        listOf(R.id.navHome, R.id.navTv, R.id.navMovies, R.id.navSeries).forEach { id ->
            findViewById<View>(id).nextFocusDownId = R.id.shellTrayContainer
        }
    }

    private fun onSectionBoundaryFocus(direction: Int) {
        val candidateTab = if (direction == View.FOCUS_UP) lastFocusedTab else activeTab
        val target = findViewById<View>(navViewId(candidateTab))
            ?.takeIf { it.isShown && it.isFocusable && it.isEnabled }
            ?: findViewById<View>(R.id.navHome)
                ?.takeIf { it.isShown && it.isFocusable && it.isEnabled }
        target?.requestFocus()
    }

    private fun navViewId(tab: ShellTab): Int = when (tab) {
        ShellTab.HOME -> R.id.navHome
        ShellTab.LIVE -> R.id.navTv
        ShellTab.VOD -> R.id.navMovies
        ShellTab.SERIES -> R.id.navSeries
    }

    private fun tabForView(viewId: Int): ShellTab = when (viewId) {
        R.id.navTv -> ShellTab.LIVE
        R.id.navMovies -> ShellTab.VOD
        R.id.navSeries -> ShellTab.SERIES
        else -> ShellTab.HOME
    }

    private fun renderShellState() {
        val hero = findViewById<View>(R.id.heroBannerRoot)
        hero.visibility = if (activeTab == ShellTab.LIVE) View.GONE else View.VISIBLE

        val sections = when (activeTab) {
            ShellTab.HOME -> listOf(
                ShellSection("LIVE", liveBucket),
                ShellSection("Filmes", vodBucket),
                ShellSection("Séries", seriesBucket)
            )
            ShellTab.LIVE -> listOf(ShellSection("Live TV", liveBucket))
            ShellTab.VOD -> listOf(ShellSection("Filmes", vodBucket))
            ShellTab.SERIES -> listOf(ShellSection("Séries", seriesBucket))
        }
        sectionsAdapter.submitSections(sections)

        val heroItem = when (activeTab) {
            ShellTab.HOME -> (liveBucket.items + vodBucket.items + seriesBucket.items).firstOrNull()
            ShellTab.LIVE -> liveBucket.items.firstOrNull()
            ShellTab.VOD -> vodBucket.items.firstOrNull()
            ShellTab.SERIES -> seriesBucket.items.firstOrNull()
        }
        if (heroItem != null) bindHeroFromItem(heroItem)
        else if (activeTab != ShellTab.LIVE) heroController.bind(HeroBannerUiModel("empty", "", backdropLandscapeUrl = null))

        val selectedId = when (activeTab) {
            ShellTab.HOME -> R.id.navHome
            ShellTab.LIVE -> R.id.navTv
            ShellTab.VOD -> R.id.navMovies
            ShellTab.SERIES -> R.id.navSeries
        }
        listOf(R.id.navHome, R.id.navTv, R.id.navMovies, R.id.navSeries).forEach { id ->
            findViewById<View>(id).isSelected = id == selectedId
        }
        listOf(R.id.navHome, R.id.navTv, R.id.navMovies, R.id.navSeries).forEach { id ->
            findViewById<View>(id).nextFocusDownId = R.id.shellTrayContainer
        }
    }

    private fun loadCachedEpg() {
        lifecycleScope.launch {
            val count = withContext(Dispatchers.IO) { epgRepo.loadFromCache() }
            sectionsAdapter.refreshEpg()
            if (count > 0) {
                focusedItem?.let(::bindHeroFromItem)
                focusedItem?.let { liveController?.updateEpg(it, epgForItem(it)) }
            }
        }
    }

    private fun epgForItem(item: MediaCatalogItem): ChannelEpgNowNext? {
        if (item.kind != MediaKind.LIVE) return null
        val keys = listOfNotNull(item.epgChannelId?.takeIf { it.isNotBlank() }, item.streamId.toString()).distinct()
        return keys.asSequence().map { epgRepo.nowNextFor(it) }
            .firstOrNull { it.current != null || it.next != null }
    }

    private fun bindHeroFromItem(item: MediaCatalogItem) {
        focusedItem = item
        val baseOverview = item.overview
        val nowNext = epgForItem(item)
        val epgLines = if (item.kind == MediaKind.LIVE && nowNext != null) {
            listOfNotNull(
                nowNext.current?.let { getString(R.string.hero_epg_current, it.title) },
                nowNext.next?.let { getString(R.string.hero_epg_next, it.title) }
            ).joinToString("  •  ")
        } else null
        val overview = epgLines?.takeIf { it.isNotBlank() } ?: baseOverview
        heroController.bind(
            HeroBannerUiModel(
                item.id, item.title, overview,
                item.backdropLandscapeUrl, item.clearLogoUrl,
                item.year, item.genres, item.techBadge
            )
        )
    }

    private fun onItemPlay(item: MediaCatalogItem) {
        when (item.kind) {
            MediaKind.LIVE -> openLivePlayer(item)
            MediaKind.VOD -> openVodPlayer(item)
            MediaKind.SERIES -> openSeriesEpisodePicker(item)
        }
    }

    private fun openVodPlayer(item: MediaCatalogItem, episodeSubtitle: String? = null) {
        closeLivePlayer()
        closeVodPlayer()
        val shellRoot = findViewById<View>(R.id.shellRoot)
        val root = findViewById<ViewGroup>(android.R.id.content)
        val layer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            useController = false
            keepScreenOn = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        }
        layer.addView(playerView)
        val overlay = layoutInflater.inflate(R.layout.view_crystal_vod_overlay, layer, false)
        layer.addView(overlay)
        root.addView(layer)
        shellRoot.visibility = View.GONE
        vodLayer = layer
        vodController = VodPlaybackController(
            this, playerView, overlay, VodProgressStore(this)
        ) {
            closeVodPlayer()
            focusedCardView?.requestFocus()
        }.also { controller -> controller.play(item, episodeSubtitle) }
        layer.requestFocus()
    }

    private fun openSeriesEpisodePicker(series: MediaCatalogItem) {
        val creds = runCatching { credentialsStore.read() }.getOrNull()
        if (creds == null) {
            Toast.makeText(this, R.string.xtream_no_credentials, Toast.LENGTH_SHORT).show()
            focusedCardView?.requestFocus()
            return
        }
        Toast.makeText(this, "A carregar temporadas e episódios...", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val info = try {
                withContext(Dispatchers.IO) {
                    xtreamClient.fetchSeriesInfo(creds, series.streamId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (isFinishing || isDestroyed) return@launch
                val message = when (error) {
                    is XtreamHttpException -> if (error.statusCode in setOf(401, 403)) {
                        "Autenticação Xtream recusada. Confirma as credenciais."
                    } else {
                        "Erro HTTP ${error.statusCode} ao carregar os episódios."
                    }
                    is SocketTimeoutException -> "Tempo limite ao carregar os episódios."
                    is XtreamParseException -> error.message ?: "Resposta inválida do servidor Xtream."
                    is IOException -> error.message ?: "Falha de rede ao carregar os episódios."
                    else -> error.message ?: "Não foi possível carregar os episódios."
                }
                Toast.makeText(this@CrystalShellActivity, message, Toast.LENGTH_LONG).show()
                focusedCardView?.requestFocus()
                return@launch
            }
            if (isFinishing || isDestroyed) return@launch
            if (info == null || info.seasons.isEmpty()) {
                Toast.makeText(this@CrystalShellActivity, "Não existem episódios disponíveis.", Toast.LENGTH_LONG).show()
                focusedCardView?.requestFocus()
                return@launch
            }
            showSeasonPicker(series, info.seasons)
        }
    }

    private fun showSeasonPicker(series: MediaCatalogItem, seasons: List<SeriesSeason>) {
        val labels = seasons.map { "Temporada ${it.season}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(series.title)
            .setItems(labels) { dialog, which ->
                dialog.dismiss()
                showEpisodePicker(series, seasons[which])
            }
            .setOnCancelListener { focusedCardView?.requestFocus() }
            .show()
    }

    private fun showEpisodePicker(series: MediaCatalogItem, season: SeriesSeason) {
        val episodes = season.episodes
        if (episodes.isEmpty()) {
            focusedCardView?.requestFocus()
            return
        }
        val labels = episodes.map { episode ->
            "E%02d · %s".format(java.util.Locale.ROOT, episode.episodeNum, episode.title)
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Temporada ${season.season}")
            .setItems(labels) { dialog, which ->
                val episode = episodes[which]
                val creds = runCatching { credentialsStore.read() }.getOrNull() ?: return@setItems
                val streamUrl = xtreamClient.buildSeriesEpisodeUrl(creds, episode)
                val item = MediaCatalogItem(
                    id = "series_${series.streamId}_episode_${episode.id}",
                    streamId = episode.id,
                    kind = MediaKind.VOD,
                    title = series.title,
                    overview = series.overview,
                    year = series.year,
                    genres = series.genres,
                    backdropLandscapeUrl = series.backdropLandscapeUrl,
                    posterPortraitUrl = series.posterPortraitUrl,
                    streamUrl = streamUrl
                )
                dialog.dismiss()
                openVodPlayer(item, "S%02dE%02d · %s".format(java.util.Locale.ROOT, episode.season, episode.episodeNum, episode.title))
            }
            .setOnCancelListener { focusedCardView?.requestFocus() }
            .show()
    }

    private fun closeVodPlayer() {
        vodController?.release()
        vodController = null
        vodLayer?.let { (it.parent as? ViewGroup)?.removeView(it) }
        vodLayer = null
        findViewById<View>(R.id.shellRoot).visibility = View.VISIBLE
    }

    private fun openLivePlayer(item: MediaCatalogItem) {
        closeLivePlayer()
        val shellRoot = findViewById<View>(R.id.shellRoot)
        val root = findViewById<ViewGroup>(android.R.id.content)
        val layer = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            isFocusable = true
            isFocusableInTouchMode = true
        }
        val playerView = PlayerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
            )
            useController = false
            keepScreenOn = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        }
        layer.addView(playerView)
        val overlay = layoutInflater.inflate(R.layout.view_crystal_live_overlay, layer, false)
        layer.addView(overlay)
        val drawer = layoutInflater.inflate(R.layout.view_crystal_live_channel_drawer, layer, false)
        layer.addView(drawer)
        root.addView(layer)
        shellRoot.visibility = View.GONE
        liveLayer = layer
        liveController = LivePlaybackController(
            this,
            playerView,
            overlay,
            drawer,
            drawer.findViewById(R.id.rvLiveChannels),
            ::epgForItem,
            onExitPlayer = {
                closeLivePlayer()
                focusedCardView?.requestFocus()
            }
        ).also { controller ->
            val liveQueue = liveBucket.items
                .filter { it.kind == MediaKind.LIVE && it.streamUrl.isNotBlank() }
                .ifEmpty { listOf(item).filter { it.kind == MediaKind.LIVE && it.streamUrl.isNotBlank() } }
            controller.setQueue(liveQueue)
            controller.playChannel(item, epgForItem(item))
        }
        layer.requestFocus()
    }

    private fun closeLivePlayer() {
        liveController?.release()
        liveController = null
        liveLayer?.let { (it.parent as? ViewGroup)?.removeView(it) }
        liveLayer = null
        findViewById<View>(R.id.shellRoot).visibility = View.VISIBLE
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (liveController?.handleKeyEvent(event) == true) return true
        if (vodController?.handleKeyEvent(event) == true) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        vodController?.onPause()
        super.onPause()
    }

    override fun onStop() {
        vodController?.onStop()
        closeLivePlayer()
        closeVodPlayer()
        super.onStop()
    }

    private fun onSectionSelected(index: Int) {
        activeTab = when (index) {
            1 -> ShellTab.LIVE
            2 -> ShellTab.VOD
            3 -> ShellTab.SERIES
            else -> ShellTab.HOME
        }
        renderShellState()
    }

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        closeLivePlayer()
        closeVodPlayer()
        if (::heroController.isInitialized) heroController.release()
        super.onDestroy()
    }

    private companion object {
        const val SHELL_TAG = "CrystalShell"
    }
}