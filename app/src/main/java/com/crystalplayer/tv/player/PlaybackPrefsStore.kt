package com.crystalplayer.tv.player

import android.content.Context
import androidx.media3.ui.AspectRatioFrameLayout

enum class ResizeModePref(val media3Mode: Int, val label: String) {
    FIT(AspectRatioFrameLayout.RESIZE_MODE_FIT, "Fit"),
    FILL(AspectRatioFrameLayout.RESIZE_MODE_FILL, "Fill"),
    ZOOM(AspectRatioFrameLayout.RESIZE_MODE_ZOOM, "Zoom");

    companion object {
        fun fromStorage(raw: String?): ResizeModePref = when (raw?.uppercase()) {
            "FILL" -> FILL
            "ZOOM" -> ZOOM
            else -> FIT
        }
    }
}

enum class LiveBufferPref(
    val minBufferMs: Int,
    val maxBufferMs: Int,
    val playbackMs: Int,
    val rebufferMs: Int
) {
    LOW(1_500, 5_000, 1_000, 2_000),
    MODERATE(3_000, 12_000, 1_500, 3_000),
    HIGH(6_000, 25_000, 2_500, 4_000);

    companion object {
        fun fromStorage(raw: String?): LiveBufferPref = when (raw?.uppercase()) {
            "LOW", "CURTO" -> LOW
            "HIGH", "ALTO", "LONGO" -> HIGH
            else -> MODERATE
        }
    }
}

data class PlaybackPreferences(
    val resizeMode: ResizeModePref,
    val liveBuffer: LiveBufferPref,
    val resumeEnabled: Boolean
)

class PlaybackPrefsStore(context: Context) {
    // Read the same settings edited by SettingsFragment.
    private val settings = context.getSharedPreferences("crystal_settings", Context.MODE_PRIVATE)
    // Keep resume positions separate from UI preferences.
    private val positions = context.getSharedPreferences("crystal_playback_positions", Context.MODE_PRIVATE)

    fun read(): PlaybackPreferences = PlaybackPreferences(
        resizeMode = ResizeModePref.fromStorage(settings.getString("resize", "Fit")),
        liveBuffer = LiveBufferPref.fromStorage(settings.getString("buffer_live", "Moderado")),
        resumeEnabled = settings.getBoolean("resume", true)
    )

    fun getResumePositionMs(mediaKey: String): Long =
        if (mediaKey.isBlank()) 0L else positions.getLong("pos_$mediaKey", 0L).coerceAtLeast(0L)

    fun saveResumePositionMs(mediaKey: String, positionMs: Long, durationMs: Long) {
        if (!read().resumeEnabled || mediaKey.isBlank()) return
        val editor = positions.edit()
        val nearEnd = durationMs > 0L && positionMs >= (durationMs * 0.95).toLong()
        if (positionMs < 15_000L || nearEnd) editor.remove("pos_$mediaKey")
        else editor.putLong("pos_$mediaKey", positionMs)
        editor.apply()
    }

    fun clearResumePosition(mediaKey: String) {
        if (mediaKey.isNotBlank()) positions.edit().remove("pos_$mediaKey").apply()
    }

    fun clearAllResumePositions() {
        positions.edit().clear().apply()
    }
}
