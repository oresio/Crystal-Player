package com.crystalplayer.tv.ui

import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.home.HomePosterItem
import com.crystalplayer.tv.ui.player.CrystalPlayerActivity

class PlaybackLauncher(
    private val context: Context,
    private val watchStore: WatchProgressStore,
    private val playerLauncher: ActivityResultLauncher<Intent>,
    private val onOpenSeries: (HomePosterItem) -> Unit
) {
    fun open(item: HomePosterItem) {
        val streamUrl = item.streamUrl
        if (!streamUrl.isNullOrBlank()) {
            val resumeMs = watchStore.getPositionMs(item.id)
            val intent = Intent(context, CrystalPlayerActivity::class.java).apply {
                putExtra(CrystalPlayerActivity.EXTRA_IS_LIVE, false)
                putExtra(CrystalPlayerActivity.EXTRA_STREAM_URL, streamUrl)
                putExtra(CrystalPlayerActivity.EXTRA_TITLE, item.title)
                putExtra(CrystalPlayerActivity.EXTRA_META_OR_EPG, "")
                putExtra(CrystalPlayerActivity.EXTRA_CONTENT_ID, item.id)
                putExtra(CrystalPlayerActivity.EXTRA_ARTWORK_URL, item.posterUrl)
                putExtra(CrystalPlayerActivity.EXTRA_RESUME_POSITION_MS, resumeMs)
            }
            playerLauncher.launch(intent)
        } else {
            onOpenSeries(item)
        }
    }
}
