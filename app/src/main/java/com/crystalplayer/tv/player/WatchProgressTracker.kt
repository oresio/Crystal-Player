package com.crystalplayer.tv.player

import android.os.Handler
import android.os.Looper
import androidx.media3.exoplayer.ExoPlayer
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.home.HomePosterItem

class WatchProgressTracker(
    private val store: WatchProgressStore,
    private val item: HomePosterItem,
    private val playerProvider: () -> ExoPlayer?,
    private val intervalMs: Long = 10_000L
) {
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val tickRunnable = object : Runnable {
        override fun run() {
            saveNow()
            if (running) handler.postDelayed(this, intervalMs)
        }
    }

    fun start() {
        if (running) return
        running = true
        handler.postDelayed(tickRunnable, intervalMs)
    }

    fun stopAndSave() {
        running = false
        handler.removeCallbacks(tickRunnable)
        saveNow()
    }

    fun saveNow() {
        val currentPlayer = playerProvider() ?: return
        val duration = currentPlayer.duration
        val position = currentPlayer.currentPosition
        if (duration > 0L && position >= 0L) store.saveProgress(item, position, duration)
    }
}
