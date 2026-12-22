package com.crystalplayer.tv.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.crystalplayer.tv.R
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.data.homePosterItemFromJson
import com.crystalplayer.tv.data.toJsonString
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.player.WatchProgressTracker

class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private var progressTracker: WatchProgressTracker? = null
    private lateinit var playerView: PlayerView
    private lateinit var watchStore: WatchProgressStore
    private var mediaItemData: HomePosterItem? = null
    private var startPositionMs: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        playerView = findViewById(R.id.player_view)
        playerView.requestFocus()
        watchStore = WatchProgressStore(applicationContext)
        mediaItemData = homePosterItemFromJson(intent.getStringExtra(EXTRA_MEDIA_JSON))
        startPositionMs = intent.getLongExtra(EXTRA_START_POSITION_MS, 0L).coerceAtLeast(0L)
        mediaItemData?.let { item ->
            progressTracker = WatchProgressTracker(watchStore, item, { player })
        }
    }

    override fun onStart() {
        super.onStart()
        initializePlayer()
        progressTracker?.start()
    }

    override fun onPause() {
        progressTracker?.stopAndSave()
        player?.pause()
        super.onPause()
    }

    override fun onStop() {
        progressTracker?.stopAndSave()
        releasePlayer()
        super.onStop()
    }

    private fun initializePlayer() {
        if (player != null) return
        val streamUrl = mediaItemData?.streamUrl ?: intent.getStringExtra(EXTRA_STREAM_URL)
        if (streamUrl.isNullOrBlank()) {
            finish()
            return
        }
        player = ExoPlayer.Builder(this).build().also { exo ->
            playerView.player = exo
            exo.setMediaItem(MediaItem.fromUri(streamUrl))
            if (startPositionMs > 0L) exo.seekTo(startPositionMs)
            exo.prepare()
            exo.playWhenReady = true
        }
    }

    private fun releasePlayer() {
        playerView.player = null
        player?.release()
        player = null
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            player?.let { if (it.isPlaying) it.pause() else it.play() }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    companion object {
        const val EXTRA_STREAM_URL = "extra_stream_url"
        const val EXTRA_MEDIA_JSON = "extra_media_json"
        const val EXTRA_START_POSITION_MS = "extra_start_position_ms"

        fun newIntent(context: Context, item: HomePosterItem, startPositionMs: Long = 0L): Intent =
            Intent(context, PlayerActivity::class.java).apply {
                putExtra(EXTRA_STREAM_URL, item.streamUrl)
                putExtra(EXTRA_MEDIA_JSON, item.toJsonString())
                putExtra(EXTRA_START_POSITION_MS, startPositionMs)
            }
    }
}
