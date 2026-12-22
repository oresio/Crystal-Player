package com.crystalplayer.tv.ui.shell

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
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
import com.crystalplayer.tv.ui.catalog.MediaTrayAdapter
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
    private lateinit var trayAdapter: MediaTrayAdapter
    private var focusedItem: MediaCatalogItem? = null
    private var catalogItems: List<MediaCatalogItem> = emptyList()
    private var allCatalogItems: List<MediaCatalogItem> = emptyList()
    private var selectedSection: Int = 0
    private lateinit var catalogStatus: TextView
    private lateinit var trayRecycler: RecyclerView
    private lateinit var heroWatch: TextView
    private lateinit var heroDetails: TextView
    private var activeNavView: View? = null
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
        setupHeroActions()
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
            if (index == 0) activeNavView = view
            view.setOnFocusChangeListener { target, focused ->
                target.animate().scaleX(if (focused) 1.05f else 1f)
                    .scaleY(if (focused) 1.05f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
                if (focused) {
                    activeNavView = target
                    if (::heroWatch.isInitialized && ::heroDetails.isInitialized) {
                        heroWatch.nextFocusUpId = target.id
                        heroDetails.nextFocusUpId = target.id
                    }
                }
            }
            view.setOnClickListener {
                activeNavView = view
                tabs.forEachIndexed { selected, tab -> tab.isSelected = selected == index }
                onSectionSelected(index)
            }
        }
        findViewById<TextView>(R.id.btnSearch).setOnFocusChangeListener { view, focused ->
            view.animate().scaleX(if (focused) 1.05f else 1f)
                .scaleY(if (focused) 1.05f else 1f).setDuration(120L).start()
        }
    }

    private fun setupHeroActions() {
        val watch = findViewById<TextView>(R.id.btnHeroWatch)
        val details = findViewById<TextView>(R.id.btnHeroDetails)
        heroWatch = watch
        heroDetails = details
        listOf(watch, details).forEach { button ->
            button.setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.06f else 1f)
                    .scaleY(if (focused) 1.06f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
            }
        }
        watch.setOnClickListener { focusedItem?.let(::onItemPlay) }
        details.setOnClickListener {
            val item = focusedItem ?: return@setOnClickListener
            val detailsText = listOfNotNull(item.year, item.genres, item.overview)
                .filter { it.isNotBlank() }.joinToString("\\n\\n")
                .ifBlank { "Não existe informação adicional disponível." }
            AlertDialog.Builder(this)
                .setTitle(item.title)
                .setMessage(detailsText)
                .setPositiveButton("Fechar", null)
                .show()
        }
    }

    private fun setupTray() {
        val container = findViewById<FrameLayout>(R.id.shellTrayContainer)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            clipChildren = false
            clipToPadding = false
        }
        val heading = TextView(this).apply {
            text = "Mais Vistos"
            setTextColor(getColor(R.color.crystal_text_primary))
            textSize = 19f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(4.dp(), 0, 0, 6.dp())
            isFocusable = false
        }
        catalogStatus = TextView(this).apply {
            id = View.generateViewId()
            setTextColor(getColor(R.color.crystal_text_secondary))
            textSize = 13f
            setPadding(4.dp(), 2.dp(), 4.dp(), 8.dp())
            visibility = View.GONE
            isFocusable = true
            isClickable = true
            setOnClickListener { loadXtreamCatalog() }
            setOnFocusChangeListener { view, focused ->
                view.alpha = if (focused) 1f else 0.82f
            }
        }
        val recycler = RecyclerView(this).apply {
            id = View.generateViewId()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 150.dp())
            layoutManager = LinearLayoutManager(this@CrystalShellActivity, RecyclerView.HORIZONTAL, false)
            clipChildren = false
            clipToPadding = false
            itemAnimator = null
            setPadding(4.dp(), 4.dp(), 4.dp(), 10.dp())
            isFocusable = false
        }
        trayRecycler = recycler
        trayAdapter = MediaTrayAdapter({ item -> focusedCardView = recycler.findFocus() ?: focusedCardView; bindHeroFromItem(item) }, ::onItemPlay, ::epgForItem)
        recycler.adapter = trayAdapter
        content.addView(heading)
        content.addView(catalogStatus)
        content.addView(recycler)
        container.addView(content)
    }

    fun submitCatalogItems(items: List<MediaCatalogItem>) {
        allCatalogItems = items.distinctBy { it.id }
        renderCatalogSection()
    }

    private fun loadXtreamCatalog() {
        lifecycleScope.launch {
            val creds = try {
                withContext(Dispatchers.IO) { credentialsStore.read() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (creds == null) {
                catalogStatus.text = "Adiciona as credenciais Xtream para carregar os canais e conteúdos."
                catalogStatus.visibility = View.VISIBLE
                updateTrayFocusTargets()
                return@launch
            }
            catalogStatus.text = "A carregar LIVE, Filmes e Séries..."
            catalogStatus.visibility = View.VISIBLE
            updateTrayFocusTargets()
            val authenticated = try {
                xtreamClient.authenticate(creds)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                catalogStatus.text = if (error is XtreamHttpException && error.statusCode in setOf(401, 403)) {
                    "Autenticação recusada pelo servidor. Confirma servidor, utilizador e palavra-passe."
                } else {
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "Não foi possível contactar o servidor Xtream."
                }
                catalogStatus.visibility = View.VISIBLE
                updateTrayFocusTargets()
                return@launch
            }
            if (!authenticated) {
                catalogStatus.text = "Autenticação recusada pelo servidor. Confirma servidor, utilizador e palavra-passe."
                catalogStatus.visibility = View.VISIBLE
                updateTrayFocusTargets()
                return@launch
            }

            val bundle = supervisorScope {
                val live = async(Dispatchers.IO) { loadCatalogState { xtreamClient.fetchLiveStreams(creds) } }
                val vod = async(Dispatchers.IO) { loadCatalogState { xtreamClient.fetchVodStreams(creds) } }
                val series = async(Dispatchers.IO) { loadCatalogState { xtreamClient.fetchSeries(creds) } }
                XtreamCatalogBundle(live.await(), vod.await(), series.await())
            }

            val previous = allCatalogItems
            val updated = mutableListOf<MediaCatalogItem>()
            appendCatalogState(updated, bundle.live, MediaKind.LIVE, previous)
            appendCatalogState(updated, bundle.vod, MediaKind.VOD, previous)
            appendCatalogState(updated, bundle.series, MediaKind.SERIES, previous)
            allCatalogItems = updated.distinctBy { it.id }
            renderCatalogSection()
            if (focusedItem == null) allCatalogItems.firstOrNull()?.let(::bindHeroFromItem)

            val categoryStates = listOf(
                "LIVE" to bundle.live,
                "Filmes" to bundle.vod,
                "Séries" to bundle.series
            )
            val errors = categoryStates.mapNotNull { (label, state) ->
                (state as? CatalogLoadState.Error)?.let { "$label: ${it.message}" }
            }
            val emptyCategories = categoryStates
                .filter { (_, state) -> state is CatalogLoadState.Empty }
                .map { (label, _) -> label }
            val statusMessages = errors.toMutableList()
            if (emptyCategories.isNotEmpty()) {
                statusMessages += "Sem resultados Xtream em: ${emptyCategories.joinToString(", ")}."
            }
            if (statusMessages.isNotEmpty()) {
                catalogStatus.text = statusMessages.joinToString("  •  ") +
                    if (allCatalogItems.isNotEmpty()) "  ·  Os conteúdos anteriormente carregados foram mantidos." else ""
                catalogStatus.visibility = View.VISIBLE
            } else {
                catalogStatus.visibility = View.GONE
            }
            updateTrayFocusTargets()
        }
    }

    private suspend fun loadCatalogState(
        fetch: suspend () -> List<MediaCatalogItem>
    ): CatalogLoadState<MediaCatalogItem> = try {
        val items = fetch()
        if (items.isEmpty()) CatalogLoadState.Empty()
        else CatalogLoadState.Success(items)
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
        CatalogLoadState.Error(
            kind,
            error.message?.takeIf { it.isNotBlank() } ?: "Falha ao carregar catálogo ($kind).",
            (error as? XtreamHttpException)?.statusCode
        )
    }

    private fun appendCatalogState(
        target: MutableList<MediaCatalogItem>,
        state: CatalogLoadState<MediaCatalogItem>,
        kind: MediaKind,
        previous: List<MediaCatalogItem>
    ) {
        when (state) {
            is CatalogLoadState.Success -> target += state.items
            is CatalogLoadState.Error,
            is CatalogLoadState.Empty,
            CatalogLoadState.Loading -> target += previous.filter { it.kind == kind }
        }
    }

    private fun bindExplicitDpadNavigation() {
        val navItems = listOf(R.id.navHome, R.id.navTv, R.id.navMovies, R.id.navSeries)
        navItems.forEach { id ->
            findViewById<View>(id).nextFocusDownId = heroWatch.id
        }
        heroWatch.nextFocusUpId = (activeNavView ?: findViewById<View>(R.id.navHome)).id
        heroDetails.nextFocusUpId = (activeNavView ?: findViewById<View>(R.id.navHome)).id
        heroWatch.nextFocusRightId = heroDetails.id
        heroDetails.nextFocusLeftId = heroWatch.id
        heroWatch.nextFocusDownId = trayRecycler.id
        heroDetails.nextFocusDownId = trayRecycler.id
        trayRecycler.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) {
                view.nextFocusUpId = trayUpTargetId()
            }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        updateTrayFocusTargets()
    }

    private fun trayUpTargetId(): Int =
        if (catalogStatus.visibility == View.VISIBLE && catalogStatus.isFocusable) {
            catalogStatus.id
        } else {
            (activeNavView ?: findViewById<View>(R.id.navHome)).id
        }

    private fun updateTrayFocusTargets() {
        val targetId = trayUpTargetId()
        for (index in 0 until trayRecycler.childCount) {
            trayRecycler.getChildAt(index).nextFocusUpId = targetId
        }
        val downTarget = if (catalogItems.isEmpty() && catalogStatus.visibility == View.VISIBLE) {
            catalogStatus.id
        } else {
            trayRecycler.id
        }
        heroWatch.nextFocusDownId = downTarget
        heroDetails.nextFocusDownId = downTarget
    }

    private fun renderCatalogSection() {
        val filtered = when (selectedSection) {
            1 -> allCatalogItems.filter { it.kind == MediaKind.LIVE }
            2 -> allCatalogItems.filter { it.kind == MediaKind.VOD }
            3 -> allCatalogItems.filter { it.kind == MediaKind.SERIES }
            else -> allCatalogItems
        }
        catalogItems = filtered
        trayAdapter.submitList(filtered)
        if (filtered.isEmpty() && allCatalogItems.isNotEmpty()) {
            catalogStatus.text = "Não existem itens nesta secção. Seleciona para atualizar."
            catalogStatus.visibility = View.VISIBLE
        }
        updateTrayFocusTargets()
    }

    private fun loadCachedEpg() {
        lifecycleScope.launch {
            val count = withContext(Dispatchers.IO) { epgRepo.loadFromCache() }
            trayAdapter.refreshEpg()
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
        val root = findViewById<ViewGroup>(R.id.shellRoot)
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
    }

    private fun openLivePlayer(item: MediaCatalogItem) {
        closeLivePlayer()
        val root = findViewById<ViewGroup>(R.id.shellRoot)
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
            val liveQueue = catalogItems.filter { it.kind == MediaKind.LIVE && it.streamUrl.isNotBlank() }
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
        selectedSection = index
        activeNavView = when (index) { 1 -> findViewById(R.id.navTv); 2 -> findViewById(R.id.navMovies); 3 -> findViewById(R.id.navSeries); else -> findViewById(R.id.navHome) }
        heroWatch.nextFocusUpId = activeNavView!!.id
        heroDetails.nextFocusUpId = activeNavView!!.id
        renderCatalogSection()
    }

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        closeLivePlayer()
        closeVodPlayer()
        if (::heroController.isInitialized) heroController.release()
        super.onDestroy()
    }
}