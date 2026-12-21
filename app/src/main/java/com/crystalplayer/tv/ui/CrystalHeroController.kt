package com.crystalplayer.tv.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.ui.PlayerView

data class HeroMediaItem(
    val title: String,
    val meta: String,
    val ratings: String,
    val synopsis: String,
    val posterUrl: String,
    val trailerUrl: String?
)

class CrystalHeroController(
    private val context: Context,
    private val posterView: ImageView,
    private val trailerView: PlayerView,
    private val titleView: TextView,
    private val metaView: TextView,
    private val ratingsView: TextView,
    private val synopsisView: TextView,
    private val loadPoster: (ImageView, String) -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var trailerPlayer: ExoPlayer? = null
    private var currentItem: HeroMediaItem? = null
    private var trailerStarted = false

    private val openTrailerRunnable = Runnable {
        val url = currentItem?.trailerUrl
        if (!url.isNullOrBlank()) {
            startTrailerCrossfade(url)
        }
    }

    fun bind(item: HeroMediaItem) {
        currentItem = item
        cancelTrailerTimer()
        resetToPoster()

        titleView.text = item.title
        metaView.text = item.meta
        ratingsView.text = item.ratings
        synopsisView.text = item.synopsis
        loadPoster(posterView, item.posterUrl)

        if (!item.trailerUrl.isNullOrBlank()) {
            handler.postDelayed(openTrailerRunnable, TRAILER_DELAY_MS)
        }
    }

    private fun startTrailerCrossfade(trailerUrl: String) {
        val player = trailerPlayer ?: ExoPlayer.Builder(context).build().also { exo ->
            exo.repeatMode = Player.REPEAT_MODE_ONE
            exo.volume = 0f // Silencioso no hero até o utilizador abrir o player
            exo.addAnalyticsListener(object : AnalyticsListener {
                override fun onRenderedFirstFrame(
                    eventTime: AnalyticsListener.EventTime,
                    output: Any,
                    renderTimeMs: Long
                ) {
                    if (trailerStarted) return
                    trailerStarted = true
                    trailerView.visibility = View.VISIBLE
                    trailerView.animate()
                        .alpha(1f)
                        .setDuration(550L)
                        .start()
                    posterView.animate()
                        .alpha(0.15f)
                        .setDuration(550L)
                        .start()
                }
            })
            trailerView.player = exo
            trailerPlayer = exo
        }

        player.setMediaItem(MediaItem.fromUri(trailerUrl))
        player.prepare()
        player.playWhenReady = true
    }

    private fun resetToPoster() {
        trailerStarted = false
        trailerView.animate().cancel()
        posterView.animate().cancel()
        trailerView.alpha = 0f
        trailerView.visibility = View.INVISIBLE
        posterView.alpha = 1f
        trailerPlayer?.stop()
    }

    fun pauseTrailer() {
        cancelTrailerTimer()
        trailerPlayer?.pause()
    }

    fun release() {
        cancelTrailerTimer()
        trailerView.player = null
        trailerPlayer?.release()
        trailerPlayer = null
    }

    private fun cancelTrailerTimer() {
        handler.removeCallbacks(openTrailerRunnable)
    }

    companion object {
        private const val TRAILER_DELAY_MS = 5_000L
    }
}
