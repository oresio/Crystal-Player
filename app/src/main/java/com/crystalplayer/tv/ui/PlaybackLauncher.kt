package com.crystalplayer.tv.ui

import android.content.Context
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import com.crystalplayer.tv.data.WatchProgressStore
import com.crystalplayer.tv.home.HomePosterItem

class PlaybackLauncher(
    private val context: Context,
    private val watchStore: WatchProgressStore,
    private val playerLauncher: ActivityResultLauncher<Intent>,
    private val onOpenSeries: (HomePosterItem) -> Unit
) {
    fun open(item: HomePosterItem) {
        if (!item.streamUrl.isNullOrBlank()) {
            val resumeMs = watchStore.getPositionMs(item.id)
            playerLauncher.launch(PlayerActivity.newIntent(context, item, resumeMs))
        } else {
            onOpenSeries(item)
        }
    }
}
