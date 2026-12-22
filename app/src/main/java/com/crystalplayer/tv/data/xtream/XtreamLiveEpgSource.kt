package com.crystalplayer.tv.data.xtream

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

sealed class XtreamLiveResult<out T> {
    data class Success<T>(val data: T) : XtreamLiveResult<T>()
    data class AuthError(val message: String) : XtreamLiveResult<Nothing>()
    data class NetworkError(val message: String, val cause: Throwable? = null) : XtreamLiveResult<Nothing>()
}

data class XtreamLiveChannel(
    val id: String,
    val number: String,
    val name: String,
    val logoUrl: String?,
    val streamUrl: String,
    val epgChannelId: String?,
    val categoryId: String? = null
)

data class XtreamLiveCategory(val id: String, val name: String)

data class XtreamEpgSummary(
    val title: String,
    val range: String,
    val progress: Int,
    val synopsis: String = "",
    val nextTitle: String = "Sem dados",
    val nextRange: String = "",
    val laterTitle: String = "Sem dados",
    val laterRange: String = "",
    val fetchedAtMs: Long = System.currentTimeMillis()
)

class XtreamLiveEpgSource {

    private val epgCache = ConcurrentHashMap<String, XtreamEpgSummary>()
    private val epgTtlMs = 5 * 60 * 1000L

    fun fetchLiveStreams(creds: XtreamCredentials): XtreamLiveResult<List<XtreamLiveChannel>> {
        val base = creds.serverUrl.trim().trimEnd('/')
        val u = URLEncoder.encode(creds.username.trim(), "UTF-8")
        val p = URLEncoder.encode(creds.password.trim(), "UTF-8")
        val endpoint = "$base/player_api.php?username=$u&password=$p&action=get_live_streams"

        return when (val res = getJsonArray(endpoint)) {
            is XtreamLiveResult.AuthError -> res
            is XtreamLiveResult.NetworkError -> res
            is XtreamLiveResult.Success -> {
                val arr = res.data
                val channels = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val streamId = obj.optString("stream_id").trim()
                        if (streamId.isEmpty()) continue

                        val numInt = obj.optInt("num", i + 1)
                        val name = obj.optString("name").ifBlank { "Canal $streamId" }
                        val icon = obj.optString("stream_icon").takeIf { it.isNotBlank() && it != "null" }
                        val epgId = obj.optString("epg_channel_id").takeIf { it.isNotBlank() && it != "null" }
                        val streamUrl = "$base/live/$u/$p/$streamId.ts"

                        add(
                            XtreamLiveChannel(
                                id = streamId,
                                number = numInt.toString().padStart(3, '0'),
                                name = name,
                                logoUrl = icon,
                                streamUrl = streamUrl,
                                epgChannelId = epgId,
                                categoryId = obj.optString("category_id").takeIf { it.isNotBlank() && it != "null" }
                            )
                        )
                    }
                }
                XtreamLiveResult.Success(channels)
            }
        }
    }

    fun fetchLiveCategories(creds: XtreamCredentials): XtreamLiveResult<List<XtreamLiveCategory>> {
        val base = creds.serverUrl.trim().trimEnd('/')
        val u = URLEncoder.encode(creds.username.trim(), "UTF-8")
        val p = URLEncoder.encode(creds.password.trim(), "UTF-8")
        val endpoint = "$base/player_api.php?username=$u&password=$p&action=get_live_categories"
        return when (val res = getJsonArray(endpoint)) {
            is XtreamLiveResult.AuthError -> res
            is XtreamLiveResult.NetworkError -> res
            is XtreamLiveResult.Success -> XtreamLiveResult.Success(buildList {
                for (i in 0 until res.data.length()) {
                    val obj = res.data.optJSONObject(i) ?: continue
                    val id = obj.optString("category_id").takeIf { it.isNotBlank() } ?: continue
                    add(XtreamLiveCategory(id, obj.optString("category_name").ifBlank { "Categoria $id" }))
                }
            })
        }
    }

    fun fetchShortEpg(
        creds: XtreamCredentials,
        streamId: String,
        forceRefresh: Boolean = false
    ): XtreamLiveResult<XtreamEpgSummary> {
        val id = streamId.trim()
        if (id.isEmpty()) return XtreamLiveResult.NetworkError("Identificador de canal vazio.")
        val now = System.currentTimeMillis()
        val cached = epgCache[id]
        if (!forceRefresh && cached != null && (now - cached.fetchedAtMs) < epgTtlMs) {
            return XtreamLiveResult.Success(cached)
        }

        val base = creds.serverUrl.trim().trimEnd('/')
        val u = URLEncoder.encode(creds.username.trim(), "UTF-8")
        val p = URLEncoder.encode(creds.password.trim(), "UTF-8")
        val idEnc = URLEncoder.encode(id, "UTF-8")
        val endpoint = "$base/player_api.php?username=$u&password=$p&action=get_short_epg&stream_id=$idEnc"

        return when (val res = getJsonObject(endpoint)) {
            is XtreamLiveResult.AuthError -> res
            is XtreamLiveResult.NetworkError -> res
            is XtreamLiveResult.Success -> {
                val listings = res.data.optJSONArray("epg_listings")
                val summary = parseCurrentListing(listings, now)
                epgCache[id] = summary
                XtreamLiveResult.Success(summary)
            }
        }
    }

    fun clearEpgCache() = epgCache.clear()

    private fun parseCurrentListing(listings: JSONArray?, nowMs: Long): XtreamEpgSummary {
        if (listings == null || listings.length() == 0) {
            return XtreamEpgSummary("Sem programação EPG", "--:-- - --:--", 0)
        }
        val nowSec = nowMs / 1000L
        val entries = (0 until listings.length()).mapNotNull { listings.optJSONObject(it) }
            .sortedBy { it.optLong("start_timestamp", 0L) }
        val currentIndex = entries.indexOfFirst { item ->
            val start = item.optLong("start_timestamp", 0L)
            val stop = item.optLong("stop_timestamp", 0L)
            start > 0L && stop > start && nowSec in start..stop
        }
        val current = if (currentIndex >= 0) entries[currentIndex] else entries.firstOrNull()
        val next = if (currentIndex >= 0) entries.getOrNull(currentIndex + 1) else entries.firstOrNull { it.optLong("start_timestamp", 0L) > nowSec }
        val later = if (currentIndex >= 0) entries.getOrNull(currentIndex + 2) else null
        fun timeRange(item: JSONObject?): String {
            if (item == null) return ""
            val start = item.optLong("start_timestamp", 0L)
            val stop = item.optLong("stop_timestamp", 0L)
            if (start <= 0L || stop <= start) return ""
            val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
            return "${fmt.format(Date(start * 1000L))} - ${fmt.format(Date(stop * 1000L))}"
        }
        fun decoded(item: JSONObject?, key: String): String =
            decodeBase64IfNeeded(item?.optString(key).orEmpty()).ifBlank { "Sem dados" }
        val startSec = current?.optLong("start_timestamp", 0L) ?: 0L
        val stopSec = current?.optLong("stop_timestamp", 0L) ?: 0L
        val progress = if (startSec > 0L && stopSec > startSec) {
            (((nowSec - startSec).toDouble() / (stopSec - startSec).toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 0
        return XtreamEpgSummary(
            title = decoded(current, "title").takeIf { it != "Sem dados" } ?: "Emissão em direto",
            range = timeRange(current).ifBlank { "--:-- - --:--" },
            progress = progress,
            synopsis = decoded(current, "description").takeIf { it != "Sem dados" }.orEmpty(),
            nextTitle = decoded(next, "title"),
            nextRange = timeRange(next),
            laterTitle = decoded(later, "title"),
            laterRange = timeRange(later)
        )
    }

    private fun decodeBase64IfNeeded(value: String): String {
        if (value.isBlank()) return value
        return try {
            val decoded = String(Base64.decode(value, Base64.DEFAULT), Charsets.UTF_8)
            if (decoded.any { it.isLetterOrDigit() } && decoded.all { !it.isISOControl() || it == '\n' }) decoded.trim()
            else value.trim()
        } catch (_: Exception) {
            value.trim()
        }
    }

    private fun getJsonArray(endpoint: String): XtreamLiveResult<JSONArray> =
        when (val bodyRes = readHttpBody(endpoint)) {
            is XtreamLiveResult.AuthError -> bodyRes
            is XtreamLiveResult.NetworkError -> bodyRes
            is XtreamLiveResult.Success -> {
                val trimmed = bodyRes.data.trim()
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    val auth = obj.optJSONObject("user_info")?.optInt("auth", 1) ?: 1
                    if (auth == 0) XtreamLiveResult.AuthError("Credenciais Xtream inválidas.")
                    else XtreamLiveResult.NetworkError("Resposta inesperada do servidor Xtream.")
                } else if (!trimmed.startsWith("[")) {
                    XtreamLiveResult.NetworkError("JSON de canais inválido.")
                } else {
                    runCatching { JSONArray(trimmed) }
                        .fold({ XtreamLiveResult.Success(it) }, { XtreamLiveResult.NetworkError("JSON de canais inválido.", it) })
                }
            }
        }

    private fun getJsonObject(endpoint: String): XtreamLiveResult<JSONObject> =
        when (val bodyRes = readHttpBody(endpoint)) {
            is XtreamLiveResult.AuthError -> bodyRes
            is XtreamLiveResult.NetworkError -> bodyRes
            is XtreamLiveResult.Success -> {
                val trimmed = bodyRes.data.trim()
                if (!trimmed.startsWith("{")) XtreamLiveResult.NetworkError("Resposta EPG inválida.")
                else runCatching { JSONObject(trimmed) }
                    .fold({ XtreamLiveResult.Success(it) }, { XtreamLiveResult.NetworkError("JSON EPG inválido.", it) })
            }
        }

    private fun readHttpBody(endpoint: String): XtreamLiveResult<String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 15_000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code == 401 || code == 403) {
                XtreamLiveResult.AuthError("Acesso recusado pelo servidor Xtream (HTTP $code).")
            } else if (code !in 200..299) {
                XtreamLiveResult.NetworkError("Falha HTTP $code ao consultar o Xtream.")
            } else {
                XtreamLiveResult.Success(conn.inputStream.bufferedReader().use { it.readText() })
            }
        } catch (e: Exception) {
            XtreamLiveResult.NetworkError("Erro de rede ao contactar o servidor Xtream.", e)
        } finally {
            conn?.disconnect()
        }
    }
}
