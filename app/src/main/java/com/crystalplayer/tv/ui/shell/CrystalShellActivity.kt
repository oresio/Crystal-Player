package com.crystalplayer.tv.ui.shell

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.media3.ui.PlayerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.epg.EpgCacheRepository
import com.crystalplayer.tv.player.LivePlaybackController
import com.crystalplayer.tv.ui.catalog.MediaTrayAdapter
import com.crystalplayer.tv.xtream.MediaCatalogItem
import com.crystalplayer.tv.xtream.MediaKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CrystalShellActivity : AppCompatActivity() {
    private lateinit var heroController: HeroBannerController
    private lateinit var trayAdapter: MediaTrayAdapter
    private var focusedItem: MediaCatalogItem? = null
    private var catalogItems: List<MediaCatalogItem> = emptyList()
    private var focusedCardView: View? = null
    private var liveController: LivePlaybackController? = null
    private var liveLayer: FrameLayout? = null
    private val epgRepo by lazy { EpgCacheRepository(cacheDir) }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContentView(R.layout.activity_crystal_shell)
        BarGlassBlurHelper.applyCapsuleBlur(findViewById(R.id.ivNavCapsuleBlurBg))
        setupNavigation()
        setupTray()
        heroController = HeroBannerController(findViewById<ConstraintLayout>(R.id.heroBannerRoot), lifecycleScope)
        heroController.bind(HeroBannerUiModel("initial", getString(R.string.app_name), backdropLandscapeUrl = null))
        findViewById<View>(R.id.navHome).requestFocus()
        loadCachedEpg()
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
        val container = findViewById<FrameLayout>(R.id.shellTrayContainer)
        val recycler = RecyclerView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 150.dp())
            layoutManager = LinearLayoutManager(this@CrystalShellActivity, RecyclerView.HORIZONTAL, false)
            clipChildren = false
            clipToPadding = false
            setPadding(4.dp(), 4.dp(), 4.dp(), 8.dp())
            isFocusable = false
        }
        trayAdapter = MediaTrayAdapter({ item -> focusedCardView = recycler.findFocus() ?: focusedCardView; bindHeroFromItem(item) }, ::onItemPlay, ::epgForItem)
        recycler.adapter = trayAdapter
        container.addView(recycler)
    }

    fun submitCatalogItems(items: List<MediaCatalogItem>) {
        catalogItems = items.toList()
        trayAdapter.submitList(items)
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
        if (item.kind != MediaKind.LIVE) {
            Toast.makeText(this, getString(R.string.media_play_not_ready), Toast.LENGTH_SHORT).show()
            return
        }
        openLivePlayer(item)
    }

    private fun openLivePlayer(item: MediaCatalogItem) {
        closeLivePlayer()
        val root = findViewById<FrameLayout>(R.id.shellRoot)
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
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        closeLivePlayer()
        super.onStop()
    }

    private fun onSectionSelected(index: Int) {
        /* Xtream catalog section binding remains a separate data-flow step. */
    }

    private fun Int.dp() = (this * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        closeLivePlayer()
        if (::heroController.isInitialized) heroController.release()
        BarGlassBlurHelper.clearBlur(findViewById(R.id.ivNavCapsuleBlurBg))
        super.onDestroy()
    }
}