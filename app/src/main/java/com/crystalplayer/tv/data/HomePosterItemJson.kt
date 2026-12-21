package com.crystalplayer.tv.data

import com.crystalplayer.tv.home.HomePosterItem
import org.json.JSONObject

fun HomePosterItem.toJsonString(): String = JSONObject().apply {
    put("id", id)
    put("title", title)
    put("posterUrl", posterUrl)
    put("backdropUrl", backdropUrl ?: "")
    put("meta", meta)
    put("ratings", ratings)
    put("synopsis", synopsis)
    put("streamUrl", streamUrl ?: "")
    put("trailerSource", trailerSource ?: "")
    put("progressPercent", progressPercent ?: 0)
}.toString()

fun homePosterItemFromJson(raw: String?): HomePosterItem? {
    if (raw.isNullOrBlank()) return null
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
    return HomePosterItem(
        id = id,
        title = json.optString("title"),
        posterUrl = json.optString("posterUrl"),
        backdropUrl = json.optString("backdropUrl").ifBlank { null },
        meta = json.optString("meta"),
        ratings = json.optString("ratings"),
        synopsis = json.optString("synopsis"),
        streamUrl = json.optString("streamUrl").ifBlank { null },
        trailerSource = json.optString("trailerSource").ifBlank { null },
        progressPercent = json.optInt("progressPercent", 0).takeIf { it > 0 }
    )
}
