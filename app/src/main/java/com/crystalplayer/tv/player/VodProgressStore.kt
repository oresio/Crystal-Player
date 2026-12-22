package com.crystalplayer.tv.player

import android.content.Context

class VodProgressStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("crystal_vod_progress", Context.MODE_PRIVATE)

    fun getPositionMs(mediaId: String): Long {
        val pos = prefs.getLong("pos_$mediaId", 0L)
        val dur = prefs.getLong("dur_$mediaId", 0L)
        if (pos < 15_000L) return 0L
        if (dur > 0L && pos >= (dur * 0.95).toLong()) return 0L
        return pos
    }

    fun savePosition(mediaId: String, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        prefs.edit().putLong("pos_$mediaId", positionMs.coerceAtLeast(0L))
            .putLong("dur_$mediaId", durationMs).apply()
    }

    fun clear(mediaId: String) {
        prefs.edit().remove("pos_$mediaId").remove("dur_$mediaId").apply()
    }
}
