package com.crystalplayer.tv.data

import com.crystalplayer.tv.home.HomePosterItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class XtreamCredentials(
    val baseUrl: String,
    val username: String,
    val password: String
)

interface CatalogSource {
    suspend fun getRecentMovies(limit: Int = 30): List<HomePosterItem>
    suspend fun getRecentSeries(limit: Int = 30): List<HomePosterItem>
}

class XtreamCatalogSource(
    private val creds: XtreamCredentials
) : CatalogSource {

    override suspend fun getRecentMovies(limit: Int): List<HomePosterItem> =
        withContext(Dispatchers.IO) {
            val array = fetchArray("get_vod_streams") ?: return@withContext emptyList()
            val sorted = array.toJsonObjects()
                .sortedByDescending { it.optLong("added", 0L) }
                .take(limit)

            val root = creds.baseUrl.trimEnd('/')
            sorted.mapIndexed { idx, obj ->
                val streamId = obj.optString("stream_id").ifBlank { idx.toString() }
                val ext = obj.optString("container_extension").ifBlank { "mp4" }
                HomePosterItem(
                    id = "xtream_vod_$streamId",
                    title = obj.optString("name").trim(),
                    posterUrl = obj.optString("stream_icon"),
                    meta = listOfNotNull(
                        obj.optString("year").takeIf { it.isNotBlank() },
                        "Xtream"
                    ).joinToString(" • "),
                    ratings = obj.optString("rating").takeIf { it.isNotBlank() && it != "0" }
                        ?.let { "★ $it" } ?: "",
                    synopsis = obj.optString("plot"),
                    trailerSource = "$root/movie/${enc(creds.username)}/${enc(creds.password)}/$streamId.$ext"
                )
            }
        }

    override suspend fun getRecentSeries(limit: Int): List<HomePosterItem> =
        withContext(Dispatchers.IO) {
            val array = fetchArray("get_series") ?: return@withContext emptyList()
            val sorted = array.toJsonObjects()
                .sortedByDescending { it.optLong("last_modified", 0L) }
                .take(limit)

            sorted.mapIndexed { idx, obj ->
                val seriesId = obj.optString("series_id").ifBlank { idx.toString() }
                HomePosterItem(
                    id = "xtream_series_$seriesId",
                    title = obj.optString("name").trim(),
                    posterUrl = obj.optString("cover"),
                    backdropUrl = obj.optJSONArray("backdrop_path")?.optString(0),
                    meta = listOfNotNull(
                        obj.optString("releaseDate").take(4).takeIf { it.isNotBlank() },
                        "Xtream"
                    ).joinToString(" • "),
                    ratings = obj.optString("rating").takeIf { it.isNotBlank() && it != "0" }
                        ?.let { "★ $it" } ?: "",
                    synopsis = obj.optString("plot")
                )
            }
        }

    private fun fetchArray(action: String): JSONArray? {
        val root = creds.baseUrl.trimEnd('/')
        val url = URL(
            "$root/player_api.php?username=${enc(creds.username)}&password=${enc(creds.password)}&action=$action"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 7_000
            readTimeout = 12_000
        }
        return try {
            if (conn.responseCode !in 200..299) null
            else JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JSONArray.toJsonObjects(): List<JSONObject> =
        List(length()) { i -> optJSONObject(i) }.filterNotNull()
}
