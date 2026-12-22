package com.crystalplayer.tv.data

import com.crystalplayer.tv.home.HomePosterItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class XtreamCredentials(val baseUrl: String, val username: String, val password: String)
data class XtreamCatalogCategory(val id: String, val name: String)

sealed class XtreamResult<out T> {
    data class Success<T>(val data: T) : XtreamResult<T>()
    data object AuthError : XtreamResult<Nothing>()
    data class HttpError(val code: Int, val message: String) : XtreamResult<Nothing>()
    data class NetworkError(val cause: String) : XtreamResult<Nothing>()
    data class ParseError(val cause: String) : XtreamResult<Nothing>()
}

data class XtreamEpgItem(
    val id: String,
    val title: String,
    val description: String,
    val startTimestamp: Long,
    val endTimestamp: Long
)

data class XtreamLiveChannel(
    val streamId: String,
    val name: String,
    val streamIcon: String?,
    val streamUrl: String,
    val epgChannelId: String?
)

interface CatalogSource {
    suspend fun getRecentMovies(limit: Int = 30): List<HomePosterItem>
    suspend fun getRecentSeries(limit: Int = 30): List<HomePosterItem>
    suspend fun getRecentMoviesResult(limit: Int): XtreamResult<List<HomePosterItem>> =
        XtreamResult.Success(getRecentMovies(limit))
    suspend fun getRecentSeriesResult(limit: Int): XtreamResult<List<HomePosterItem>> =
        XtreamResult.Success(getRecentSeries(limit))
}

class XtreamCatalogSource(
    private val creds: XtreamCredentials,
    private val epgCacheTtlMs: Long = DEFAULT_EPG_CACHE_TTL_MS
) : CatalogSource {

    private data class CachedEpg(val expiresAt: Long, val result: XtreamResult<List<XtreamEpgItem>>)
    private val epgCache = ConcurrentHashMap<String, CachedEpg>()

    suspend fun getCategoriesResult(series: Boolean): XtreamResult<List<XtreamCatalogCategory>> = withContext(Dispatchers.IO) {
        when (val response = fetchArray(if (series) "get_series_categories" else "get_vod_categories")) {
            is XtreamResult.Success -> XtreamResult.Success(response.data.toJsonObjects().mapNotNull { obj ->
                val id = obj.optString("category_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                XtreamCatalogCategory(id, obj.optString("category_name").ifBlank { "Categoria $id" })
            })
            else -> response.castFailure()
        }
    }

    override suspend fun getRecentMovies(limit: Int): List<HomePosterItem> =
        when (val result = getRecentMoviesResult(limit)) {
            is XtreamResult.Success -> result.data
            else -> emptyList()
        }

    override suspend fun getRecentSeries(limit: Int): List<HomePosterItem> =
        when (val result = getRecentSeriesResult(limit)) {
            is XtreamResult.Success -> result.data
            else -> emptyList()
        }

    override suspend fun getRecentMoviesResult(limit: Int): XtreamResult<List<HomePosterItem>> =
        withContext(Dispatchers.IO) {
            when (val response = fetchArray("get_vod_streams")) {
                is XtreamResult.Success -> {
                    val root = creds.baseUrl.trimEnd('/')
                    val rawItems = response.data.toJsonObjects()
                    val timestamps = rawItems.map { it.optString("added").toLongOrNull() ?: 0L }
                    val hasAddedTimestamps = timestamps.any { it > 0L }
                    val items = rawItems
                        .mapIndexed { idx, obj -> idx to obj }
                        .let { indexed ->
                            if (hasAddedTimestamps) indexed.sortedByDescending { it.second.optString("added").toLongOrNull() ?: 0L }
                            else indexed.reversed()
                        }
                        .take(limit.coerceAtLeast(0))
                        .mapIndexed { idx, pair ->
                            val obj = pair.second
                            val streamId = obj.optString("stream_id").ifBlank { idx.toString() }
                            val addedTimestamp = obj.optString("added").toLongOrNull() ?: 0L
                            val ext = obj.optString("container_extension").ifBlank { "mp4" }
                            HomePosterItem(
                                id = "xtream_vod_$streamId",
                                title = obj.optString("name").trim(),
                                posterUrl = obj.optString("stream_icon"),
                                meta = listOfNotNull(obj.optString("year").takeIf { it.isNotBlank() }, "Xtream").joinToString(" • "),
                                ratings = obj.optString("rating").takeIf { it.isNotBlank() && it != "0" }?.let { "★ $it" } ?: "",
                                synopsis = obj.optString("plot"),
                                tmdbId = obj.optString("tmdb_id").takeIf { it.isNotBlank() && it != "0" && it != "null" },
                                year = obj.optString("year").takeIf { it.isNotBlank() && it != "null" },
                                addedTimestampSec = addedTimestamp,
                                categoryId = obj.optString("category_id").takeIf { it.isNotBlank() && it != "null" },
                                streamUrl = "$root/movie/${enc(creds.username)}/${enc(creds.password)}/$streamId.$ext"
                            )
                        }
                    XtreamResult.Success(items)
                }
                else -> response.castFailure()
            }
        }

    override suspend fun getRecentSeriesResult(limit: Int): XtreamResult<List<HomePosterItem>> =
        withContext(Dispatchers.IO) {
            when (val response = fetchArray("get_series")) {
                is XtreamResult.Success -> {
                    val rawItems = response.data.toJsonObjects()
                    val hasAddedTimestamps = rawItems.any { (it.optString("added").toLongOrNull() ?: it.optString("last_modified").toLongOrNull() ?: 0L) > 0L }
                    val items = rawItems
                        .mapIndexed { idx, obj -> idx to obj }
                        .let { indexed ->
                            if (hasAddedTimestamps) indexed.sortedByDescending { it.second.optString("added").toLongOrNull() ?: it.second.optString("last_modified").toLongOrNull() ?: 0L }
                            else indexed.reversed()
                        }
                        .take(limit.coerceAtLeast(0))
                        .mapIndexed { idx, pair ->
                            val obj = pair.second
                            val seriesId = obj.optString("series_id").ifBlank { idx.toString() }
                            val addedTimestamp = obj.optString("added").toLongOrNull() ?: obj.optString("last_modified").toLongOrNull() ?: 0L
                            HomePosterItem(
                                id = "xtream_series_$seriesId",
                                title = obj.optString("name").trim(),
                                posterUrl = obj.optString("cover"),
                                backdropUrl = obj.optJSONArray("backdrop_path")?.optString(0),
                                meta = listOfNotNull(obj.optString("releaseDate").take(4).takeIf { it.isNotBlank() }, "Xtream").joinToString(" • "),
                                ratings = obj.optString("rating").takeIf { it.isNotBlank() && it != "0" }?.let { "★ $it" } ?: "",
                                synopsis = obj.optString("plot"),
                                tmdbId = obj.optString("tmdb_id").takeIf { it.isNotBlank() && it != "0" && it != "null" },
                                year = obj.optString("releaseDate").take(4).takeIf { it.isNotBlank() },
                                addedTimestampSec = addedTimestamp,
                                categoryId = obj.optString("category_id").takeIf { it.isNotBlank() && it != "null" }
                            )
                        }
                    XtreamResult.Success(items)
                }
                else -> response.castFailure()
            }
        }

    suspend fun getLiveStreamsResult(): XtreamResult<List<XtreamLiveChannel>> =
        withContext(Dispatchers.IO) {
            when (val response = fetchArray("get_live_streams")) {
                is XtreamResult.Success -> {
                    val root = creds.baseUrl.trimEnd('/')
                    val channels = response.data.toJsonObjects().mapNotNull { obj ->
                        val id = obj.optString("stream_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        XtreamLiveChannel(
                            streamId = id,
                            name = obj.optString("name").trim().ifBlank { "Canal $id" },
                            streamIcon = obj.optString("stream_icon").takeIf { it.isNotBlank() && it != "null" },
                            streamUrl = "$root/live/${enc(creds.username)}/${enc(creds.password)}/$id.ts",
                            epgChannelId = obj.optString("epg_channel_id").takeIf { it.isNotBlank() && it != "null" }
                        )
                    }
                    XtreamResult.Success(channels)
                }
                else -> response.castFailure()
            }
        }

    suspend fun getShortEpgResult(
        streamId: String,
        limit: Int = 4
    ): XtreamResult<List<XtreamEpgItem>> = withContext(Dispatchers.IO) {
        val id = streamId.trim()
        if (id.isEmpty()) return@withContext XtreamResult.ParseError("stream_id vazio")
        val now = System.currentTimeMillis()
        epgCache[id]?.takeIf { it.expiresAt > now }?.let { return@withContext it.result }

        val result = when (val response = fetchArray("get_short_epg", "stream_id" to id, "limit" to limit.coerceIn(1, 20).toString())) {
            is XtreamResult.Success -> {
                val programs = response.data.toJsonObjects().map { obj ->
                    XtreamEpgItem(
                        id = obj.optString("id"),
                        title = obj.optString("title").ifBlank { "Sem informação EPG" },
                        description = obj.optString("description"),
                        startTimestamp = obj.optLong("start_timestamp", 0L).let { if (it > 10_000_000_000L) it / 1000L else it },
                        endTimestamp = obj.optLong("stop_timestamp", 0L).let { if (it > 10_000_000_000L) it / 1000L else it }
                    )
                }
                XtreamResult.Success(programs)
            }
            else -> response.castFailure()
        }
        // Cacheia respostas válidas por um período curto; erros não ficam presos em cache.
        if (result is XtreamResult.Success) {
            epgCache[id] = CachedEpg(now + epgCacheTtlMs, result)
        }
        result
    }

    private fun fetchArray(action: String, vararg params: Pair<String, String>): XtreamResult<JSONArray> {
        val root = creds.baseUrl.trimEnd('/')
        val query = buildList {
            add("username=${enc(creds.username)}")
            add("password=${enc(creds.password)}")
            add("action=${enc(action)}")
            params.forEach { (key, value) -> add("${enc(key)}=${enc(value)}") }
        }.joinToString("&")
        val conn = try {
            (URL("$root/player_api.php?$query").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7_000
                readTimeout = 12_000
            }
        } catch (e: Exception) {
            return XtreamResult.NetworkError(e.message ?: "Falha ao criar ligação")
        }

        return try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 401 || code == 403) {
                XtreamResult.AuthError
            } else if (code !in 200..299) {
                val authFailure = runCatching {
                    JSONObject(body).optJSONObject("user_info")?.optInt("auth", 1) == 0
                }.getOrDefault(false)
                if (authFailure) XtreamResult.AuthError
                else XtreamResult.HttpError(code, body.take(240).ifBlank { "Resposta HTTP $code" })
            } else {
                try {
                    XtreamResult.Success(JSONArray(body))
                } catch (e: Exception) {
                    val authFailure = runCatching {
                        JSONObject(body).optJSONObject("user_info")?.optInt("auth", 1) == 0
                    }.getOrDefault(false)
                    if (authFailure) XtreamResult.AuthError
                    else XtreamResult.ParseError(e.message ?: "JSON inválido para $action")
                }
            }
        } catch (e: Exception) {
            XtreamResult.NetworkError(e.message ?: "Erro de rede")
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JSONArray.toJsonObjects(): List<JSONObject> =
        List(length()) { i -> optJSONObject(i) }.filterNotNull()

    private fun <T> XtreamResult<*>.castFailure(): XtreamResult<T> = when (this) {
        is XtreamResult.AuthError -> XtreamResult.AuthError
        is XtreamResult.HttpError -> XtreamResult.HttpError(code, message)
        is XtreamResult.NetworkError -> XtreamResult.NetworkError(cause)
        is XtreamResult.ParseError -> XtreamResult.ParseError(cause)
        is XtreamResult.Success -> XtreamResult.ParseError("Resposta inesperada")
    }

    companion object {
        const val DEFAULT_EPG_CACHE_TTL_MS = 60_000L
    }
}
