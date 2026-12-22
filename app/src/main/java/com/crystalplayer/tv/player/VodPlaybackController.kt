package com.crystalplayer.tv.player

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.TimeBar
import com.crystalplayer.tv.R
import com.crystalplayer.tv.xtream.MediaCatalogItem
import java.util.Locale

class VodPlaybackController(
    context: Context,
    private val playerView: PlayerView,
    private val overlayRoot: View,
    private val progressStore: VodProgressStore,
    private val onExitPlayer: () -> Unit
) {
    private val appContext = context.applicationContext
    val trackSelector = DefaultTrackSelector(context)
    private var player: ExoPlayer? = null
    private var currentItem: MediaCatalogItem? = null
    private var overlayReturnFocus: View? = null
    private var released = false

    private val title = overlayRoot.findViewById<TextView?>(R.id.tvTitle)
    private val subtitle = overlayRoot.findViewById<TextView?>(R.id.tvSubtitle)
    private val elapsed = overlayRoot.findViewById<TextView?>(R.id.tvElapsed)
    private val playPause = overlayRoot.findViewById<ImageButton?>(R.id.btnPlayPause)
    private val rewind = overlayRoot.findViewById<TextView?>(R.id.btnRew10)
    private val forward = overlayRoot.findViewById<TextView?>(R.id.btnFwd10)
    private val back = overlayRoot.findViewById<ImageButton?>(R.id.btnBack)
    private val tracks = overlayRoot.findViewById<View?>(R.id.btnVodTracks)
    private val timeBar = overlayRoot.findViewById<DefaultTimeBar?>(R.id.vodTimeBar)

    init {
        listOfNotNull<View>(playPause, rewind, forward, back, tracks).forEach { control ->
            control.setOnFocusChangeListener { view, focused ->
                view.animate().scaleX(if (focused) 1.05f else 1f)
                    .scaleY(if (focused) 1.05f else 1f)
                    .translationZ(if (focused) 10f else 0f).setDuration(120L).start()
            }
        }
        playPause?.setOnClickListener { togglePlayPause() }
        rewind?.setOnClickListener { seekBy(-10_000L) }
        forward?.setOnClickListener { seekBy(10_000L) }
        back?.setOnClickListener { saveAndExit() }
        tracks?.setOnClickListener {
            player?.let { active -> TrackSelectionDialog(context, active, trackSelector).show() }
        }
        overlayRoot.findViewById<View?>(R.id.btnPrev)?.setOnClickListener { seekBy(-30_000L) }
        overlayRoot.findViewById<View?>(R.id.btnNext)?.setOnClickListener { seekBy(30_000L) }
        timeBar?.addListener(object : TimeBar.OnScrubListener {
            override fun onScrubStart(timeBar: TimeBar, position: Long) { }
            override fun onScrubMove(timeBar: TimeBar, position: Long) { elapsed?.text = formatTime(position) }
            override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                if (!canceled) player?.seekTo(position)
            }
        })
    }

    fun play(item: MediaCatalogItem, episodeSubtitle: String? = null) {
        if (released || item.streamUrl.isBlank()) return
        persistProgress()
        currentItem = item
        title?.text = item.title
        overlayRoot.findViewById<android.widget.ImageView?>(R.id.ivArtwork)?.let { artwork ->
            com.bumptech.glide.Glide.with(artwork).clear(artwork)
            val art = item.posterPortraitUrl ?: item.backdropLandscapeUrl
            if (!art.isNullOrBlank()) com.bumptech.glide.Glide.with(artwork).load(art).into(artwork)
        }
        subtitle?.text = episodeSubtitle ?: item.year ?: item.genres.orEmpty()
        subtitle?.visibility = if (subtitle?.text.isNullOrBlank()) View.GONE else View.VISIBLE
        val exo = ensurePlayer()
        exo.setMediaItem(MediaItem.fromUri(item.streamUrl))
        exo.prepare()
        val resume = progressStore.getPositionMs(item.id)
        if (resume > 0L) exo.seekTo(resume)
        exo.playWhenReady = true
        overlayRoot.visibility = View.VISIBLE
        playPause?.requestFocus()
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN) return false
        val visible = overlayRoot.visibility == View.VISIBLE
        return when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                if (visible) { overlayRoot.clearFocus(); overlayRoot.findFocus()?.clearFocus(); overlayRoot.visibility = View.GONE; playerView.requestFocus() }
                else saveAndExit()
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                if (!visible) { overlayRoot.visibility = View.VISIBLE; playPause?.requestFocus(); true }
                else false
            }
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlayPause(); true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { player?.play(); true }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> { player?.pause(); true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-10_000L); true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(30_000L); true }
            KeyEvent.KEYCODE_DPAD_LEFT -> if (!visible) { seekBy(-10_000L); true } else false
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (!visible) { seekBy(10_000L); true } else false
            else -> false
        }
    }

    fun onPause() = persistProgress()
    fun onStop() = persistProgress()

    fun release() {
        if (released) return
        persistProgress()
        released = true
        playerView.player = null
        player?.run { playWhenReady = false; stop(); clearMediaItems(); release() }
        player = null
    }

    private fun ensurePlayer(): ExoPlayer {
        player?.let { return it }
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("CrystalPlayer-TV/1.0 Xtream")
            .setAllowCrossProtocolRedirects(true)
        return ExoPlayer.Builder(appContext).setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http)).build().also { exo ->
                exo.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        playPause?.setImageResource(if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
                    }
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_ENDED) currentItem?.let { completed -> progressStore.clear(completed.id) }
                    }
                })
                playerView.player = exo
                player = exo
            }
    }

    private fun togglePlayPause() {
        val exo = player ?: return
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    private fun seekBy(delta: Long) {
        val exo = player ?: return
        val duration = exo.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        exo.seekTo((exo.currentPosition + delta).coerceIn(0L, duration))
        overlayRoot.visibility = View.VISIBLE
    }

    private fun persistProgress() {
        val item = currentItem ?: return
        val exo = player ?: return
        val duration = exo.duration
        if (duration > 0L && exo.playbackState != Player.STATE_ENDED) {
            progressStore.savePosition(item.id, exo.currentPosition, duration)
        }
    }

    private fun saveAndExit() {
        persistProgress()
        player?.stop()
        overlayRoot.clearFocus()
        overlayRoot.findFocus()?.clearFocus()
        overlayRoot.visibility = View.GONE
        onExitPlayer()
    }

    private fun formatTime(ms: Long): String {
        val seconds = (ms / 1000L).coerceAtLeast(0L)
        val hours = seconds / 3600L
        return if (hours > 0) String.format(Locale.US, "%d:%02d:%02d", hours, (seconds % 3600) / 60, seconds % 60)
        else String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }
}
