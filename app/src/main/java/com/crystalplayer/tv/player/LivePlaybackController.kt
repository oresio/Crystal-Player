package com.crystalplayer.tv.player

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.xtream.MediaCatalogItem

class LivePlaybackController(
    context: Context,
    private val playerView: PlayerView,
    private val overlayRoot: View,
    private val drawerRoot: View,
    private val channelList: RecyclerView,
    private val epgLookup: (MediaCatalogItem) -> ChannelEpgNowNext?,
    private val onExitPlayer: () -> Unit
) {
    private val appContext = context.applicationContext
    val trackSelector = DefaultTrackSelector(context)
    private var player: ExoPlayer? = null
    private var queue: List<MediaCatalogItem> = emptyList()
    private var currentIndex = -1
    private var released = false
    private var overlayReturnFocus: View? = null

    private val tvTitle = overlayRoot.findViewById<TextView>(R.id.tvLiveChannelTitle)
    private val tvNowNext = overlayRoot.findViewById<TextView>(R.id.tvLiveNowNext)
    private val btnChannels = overlayRoot.findViewById<TextView>(R.id.btnLiveChannels)
    private val btnTracks = overlayRoot.findViewById<TextView>(R.id.btnLiveTracks)
    private val btnClose = overlayRoot.findViewById<TextView>(R.id.btnLiveClose)
    private val channelAdapter = LiveChannelAdapter(epgLookup, ::selectFromDrawer)

    init {
        channelList.layoutManager = LinearLayoutManager(context, RecyclerView.VERTICAL, false)
        channelList.adapter = channelAdapter
        listOf(btnChannels, btnTracks, btnClose).forEach { button ->
            button.setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.06f else 1f)
                    .scaleY(if (focused) 1.06f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
            }
        }
        btnChannels.setOnClickListener { openChannelDrawer() }
        btnTracks.setOnClickListener {
            val active = player ?: return@setOnClickListener
            TrackSelectionDialog(context, active, trackSelector).show()
        }
        btnClose.setOnClickListener { stopAndExit() }
    }

    val currentPlayer: ExoPlayer?
        get() = player

    fun ensurePlayer(): ExoPlayer {
        check(!released) { "LivePlaybackController has been released" }
        player?.let { return it }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("CrystalPlayer-TV/1.0 Xtream")
            .setAllowCrossProtocolRedirects(true)
        return ExoPlayer.Builder(appContext)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
            .also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        tvNowNext.text = "Erro no stream: ${error.errorCodeName}"
                        showOverlay(btnChannels)
                    }
                })
                playerView.player = exo
                player = exo
            }
    }

    fun setQueue(items: List<MediaCatalogItem>) {
        val currentId = queue.getOrNull(currentIndex)?.id
        queue = items.filter { it.streamUrl.isNotBlank() }
        currentIndex = queue.indexOfFirst { it.id == currentId }
        channelAdapter.submit(queue, queue.getOrNull(currentIndex)?.id)
    }

    fun playChannel(item: MediaCatalogItem, epgNowNext: ChannelEpgNowNext? = null, showOverlayBriefly: Boolean = true) {
        if (item.streamUrl.isBlank()) return
        currentIndex = queue.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: currentIndex
        channelAdapter.select(item.id)
        val exo = ensurePlayer()
        exo.setMediaItem(MediaItem.fromUri(item.streamUrl))
        exo.prepare()
        exo.playWhenReady = true
        bindOverlayMetadata(item, epgNowNext)
        if (showOverlayBriefly) showOverlay(null)
    }

    fun updateEpg(item: MediaCatalogItem, epg: ChannelEpgNowNext?) {
        if (queue.getOrNull(currentIndex)?.id == item.id) bindOverlayMetadata(item, epg)
        channelAdapter.notifyDataSetChanged()
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val drawerVisible = drawerRoot.visibility == View.VISIBLE
        val overlayVisible = overlayRoot.visibility == View.VISIBLE
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> when {
                drawerVisible -> { closeChannelDrawer(); true }
                overlayVisible -> { hideOverlay(); true }
                else -> { stopAndExit(); true }
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (!drawerVisible && !overlayVisible) { showOverlay(btnChannels); true } else false
            }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { stepChannel(1); true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { stepChannel(-1); true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (drawerVisible) false
                else if (overlayVisible) { stepChannel(if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1); true }
                else false
            }
            else -> false
        }
    }

    fun showOverlay(focusButton: View? = btnChannels) {
        drawerRoot.visibility = View.GONE
        overlayRoot.visibility = View.VISIBLE
        focusButton?.requestFocus()
    }

    fun hideOverlay() {
        overlayRoot.clearFocus()
        overlayRoot.findFocus()?.clearFocus()
        overlayRoot.visibility = View.GONE
        playerView.requestFocus()
    }

    fun openChannelDrawer() {
        if (queue.isEmpty()) return
        overlayReturnFocus = overlayRoot.findFocus() ?: btnChannels
        overlayRoot.visibility = View.GONE
        drawerRoot.visibility = View.VISIBLE
        channelAdapter.submit(queue, queue.getOrNull(currentIndex)?.id)
        channelList.post {
            val position = currentIndex.coerceAtLeast(0)
            channelList.scrollToPosition(position)
            channelList.post {
                channelList.findViewHolderForAdapterPosition(position)?.itemView?.requestFocus()
                    ?: channelList.requestFocus()
            }
        }
    }

    fun closeChannelDrawer() {
        drawerRoot.clearFocus()
        drawerRoot.findFocus()?.clearFocus()
        drawerRoot.visibility = View.GONE
        overlayRoot.visibility = View.VISIBLE
        (overlayReturnFocus ?: btnChannels).requestFocus()
        overlayReturnFocus = null
    }

    fun release() {
        if (released) return
        released = true
        playerView.player = null
        player?.run {
            playWhenReady = false
            stop()
            clearMediaItems()
            release()
        }
        player = null
    }

    private fun selectFromDrawer(item: MediaCatalogItem) {
        playChannel(item, epgLookup(item), showOverlayBriefly = false)
        drawerRoot.clearFocus()
        drawerRoot.findFocus()?.clearFocus()
        drawerRoot.visibility = View.GONE
        overlayRoot.visibility = View.VISIBLE
        btnChannels.requestFocus()
    }

    private fun stopAndExit() {
        player?.stop()
        drawerRoot.clearFocus()
        overlayRoot.clearFocus()
        drawerRoot.visibility = View.GONE
        overlayRoot.visibility = View.GONE
        onExitPlayer()
    }

    private fun stepChannel(delta: Int) {
        if (queue.isEmpty()) return
        val next = if (currentIndex < 0) 0 else (currentIndex + delta + queue.size) % queue.size
        currentIndex = next
        playChannel(queue[next], epgLookup(queue[next]), showOverlayBriefly = true)
    }

    private fun bindOverlayMetadata(item: MediaCatalogItem, epg: ChannelEpgNowNext?) {
        tvTitle.text = item.title
        val current = epg?.current?.title?.let { "A decorrer: $it" }
        val next = epg?.next?.title?.let { "A seguir: $it" }
        tvNowNext.text = listOfNotNull(current, next).joinToString("  •  ")
            .ifBlank { item.genres ?: "Sem informação de EPG" }
    }
}
