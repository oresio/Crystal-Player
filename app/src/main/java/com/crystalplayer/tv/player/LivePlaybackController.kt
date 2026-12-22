package com.crystalplayer.tv.player

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.epg.ChannelEpgNowNext
import com.crystalplayer.tv.xtream.MediaCatalogItem

class LivePlaybackController(
    context: Context,
    private val playerView: PlayerView,
    private val overlayRoot: View,
    private val onRequestChannelList: () -> Unit,
    private val onExitPlayer: () -> Unit
) {
    private val appContext = context.applicationContext
    private val trackSelector = DefaultTrackSelector(context)
    private var player: ExoPlayer? = null
    private var queue: List<MediaCatalogItem> = emptyList()
    private var currentIndex = -1
    private var released = false
    private var nextTrackType = C.TRACK_TYPE_AUDIO

    private val tvTitle = overlayRoot.findViewById<TextView>(R.id.tvLiveChannelTitle)
    private val tvNowNext = overlayRoot.findViewById<TextView>(R.id.tvLiveNowNext)
    private val btnChannels = overlayRoot.findViewById<TextView>(R.id.btnLiveChannels)
    private val btnTracks = overlayRoot.findViewById<TextView>(R.id.btnLiveTracks)
    private val btnClose = overlayRoot.findViewById<TextView>(R.id.btnLiveClose)

    init {
        listOf(btnChannels, btnTracks, btnClose).forEach { button ->
            button.setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.06f else 1f)
                    .scaleY(if (focused) 1.06f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
            }
        }
        btnChannels.setOnClickListener { onRequestChannelList() }
        btnTracks.setOnClickListener {
            val requested = nextTrackType
            val changed = cycleTrack(requested)
            nextTrackType = if (requested == C.TRACK_TYPE_AUDIO) C.TRACK_TYPE_TEXT else C.TRACK_TYPE_AUDIO
            if (!changed) {
                val fallback = if (requested == C.TRACK_TYPE_AUDIO) C.TRACK_TYPE_TEXT else C.TRACK_TYPE_AUDIO
                cycleTrack(fallback)
                nextTrackType = requested
            }
        }
        btnClose.setOnClickListener { stopAndExit() }
    }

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
        queue = items.filter { it.streamUrl.isNotBlank() }
        currentIndex = queue.indexOfFirst { it.id == queue.getOrNull(currentIndex)?.id }
    }

    fun playChannel(item: MediaCatalogItem, epgNowNext: ChannelEpgNowNext? = null, showOverlayBriefly: Boolean = true) {
        if (item.streamUrl.isBlank()) return
        currentIndex = queue.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: currentIndex
        val exo = ensurePlayer()
        exo.setMediaItem(MediaItem.fromUri(item.streamUrl))
        exo.prepare()
        exo.playWhenReady = true
        bindOverlayMetadata(item, epgNowNext)
        if (showOverlayBriefly) showOverlay(null)
    }

    fun updateEpg(item: MediaCatalogItem, epg: ChannelEpgNowNext?) {
        if (queue.getOrNull(currentIndex)?.id == item.id) bindOverlayMetadata(item, epg)
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val visible = overlayRoot.visibility == View.VISIBLE
        return when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (!visible) { showOverlay(btnChannels); true } else false
            }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { stepChannel(1); true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { stepChannel(-1); true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (visible) { stepChannel(if (event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1); true } else false
            }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (visible) { hideOverlay(); true } else { stopAndExit(); true }
            }
            else -> false
        }
    }

    fun showOverlay(focusButton: View? = btnChannels) {
        overlayRoot.visibility = View.VISIBLE
        focusButton?.requestFocus()
    }

    fun hideOverlay() {
        overlayRoot.visibility = View.GONE
        playerView.requestFocus()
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

    private fun stopAndExit() {
        player?.stop()
        hideOverlay()
        onExitPlayer()
    }

    private fun stepChannel(delta: Int) {
        if (queue.isEmpty()) return
        val next = if (currentIndex < 0) 0 else (currentIndex + delta + queue.size) % queue.size
        currentIndex = next
        playChannel(queue[next], showOverlayBriefly = true)
    }

    private fun cycleTrack(type: Int): Boolean {
        val exo = player ?: return false
        val groups = exo.currentTracks.groups.filter { it.type == type && it.isSupported }
        if (groups.isEmpty()) return false
        val selected = groups.indexOfFirst { it.isSelected }
        val next = (selected + 1) % groups.size
        trackSelector.parameters = trackSelector.buildUponParameters()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(TrackSelectionOverride(groups[next].mediaTrackGroup, 0))
            .build()
        return true
    }

    private fun bindOverlayMetadata(item: MediaCatalogItem, epg: ChannelEpgNowNext?) {
        tvTitle.text = item.title
        val current = epg?.current?.title?.let { "A decorrer: $it" }
        val next = epg?.next?.title?.let { "A seguir: $it" }
        tvNowNext.text = listOfNotNull(current, next).joinToString("  •  ")
            .ifBlank { item.genres ?: "Sem informação de EPG" }
    }
}
