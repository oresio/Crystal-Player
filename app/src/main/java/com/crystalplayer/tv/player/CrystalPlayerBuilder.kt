package com.crystalplayer.tv.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer

fun buildCrystalPlayer(
    context: Context,
    prefs: PlaybackPreferences,
    isLive: Boolean
): ExoPlayer {
    val loadControl = DefaultLoadControl.Builder().apply {
        if (isLive) {
            val b = prefs.liveBuffer
            setBufferDurationsMs(b.minBufferMs, b.maxBufferMs, b.playbackMs, b.rebufferMs)
        } else {
            setBufferDurationsMs(5_000, 30_000, 2_000, 4_000)
        }
        setPrioritizeTimeOverSizeThresholds(true)
    }.build()

    return ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .build()
        .apply { videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT }
}
