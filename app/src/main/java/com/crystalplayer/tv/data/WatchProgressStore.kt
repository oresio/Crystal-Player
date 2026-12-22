package com.crystalplayer.tv.data

import android.content.Context
import com.crystalplayer.tv.home.HomePosterItem
import org.json.JSONObject

class WatchProgressStore(context: Context) {
    private val prefs = context.getSharedPreferences("crystal_watch_progress", Context.MODE_PRIVATE)

    fun saveProgress(item: HomePosterItem, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0L) return
        val percent = ((positionMs * 100L) / durationMs).toInt().coerceIn(0, 100)
        val obj = JSONObject().apply {
            put("id", item.id); put("title", item.title); put("posterUrl", item.posterUrl)
            put("backdropUrl", item.backdropUrl ?: ""); put("streamUrl", item.streamUrl ?: "")
            put("trailerSource", item.trailerSource ?: ""); put("meta", item.meta)
            put("ratings", item.ratings); put("synopsis", item.synopsis)
            put("positionMs", positionMs); put("durationMs", durationMs)
            put("percent", percent); put("updatedAt", System.currentTimeMillis())
        }
        prefs.edit().putString(item.id, obj.toString()).apply()
    }

    fun clear() { prefs.edit().clear().apply() }

    fun getPositionMs(itemId: String): Long {
        val raw = prefs.getString(itemId, null) ?: return 0L
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return 0L
        if (json.optInt("percent", 0) >= 97) return 0L
        return json.optLong("positionMs", 0L).coerceAtLeast(0L)
    }

    fun getContinueWatching(limit: Int = 30): List<HomePosterItem> =
        prefs.all.values.mapNotNull { raw ->
            val str = raw as? String ?: return@mapNotNull null
            runCatching { JSONObject(str) }.getOrNull()
        }.filter { it.optInt("percent", 0) in 1..96 }
            .sortedByDescending { it.optLong("updatedAt", 0L) }.take(limit)
            .map { obj ->
                HomePosterItem(
                    id = obj.optString("id"), title = obj.optString("title"),
                    posterUrl = obj.optString("posterUrl"),
                    backdropUrl = obj.optString("backdropUrl").ifBlank { null },
                    meta = obj.optString("meta"), ratings = obj.optString("ratings"),
                    synopsis = obj.optString("synopsis"),
                    streamUrl = obj.optString("streamUrl").ifBlank { null },
                    trailerSource = obj.optString("trailerSource").ifBlank { null },
                    progressPercent = obj.optInt("percent", 0)
                )
            }
}
