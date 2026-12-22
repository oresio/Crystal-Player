package com.crystalplayer.tv.xtream

import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class XtreamClient(
    private val connectTimeoutMs: Int = 8000,
    private val readTimeoutMs: Int = 12000
) {
    suspend fun authenticate(creds: XtreamCredentials): Boolean = withContext(Dispatchers.IO) {
        val authUrl = creds.baseUrl() + "/player_api.php?username=" + enc(creds.username) + "&password=" + enc(creds.password)
        val conn = open(authUrl)
        try {
            if (conn.responseCode !in 200..299) return@withContext false
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(body).optJSONObject("user_info")?.optInt("auth", 0) == 1
        } catch (_: Exception) {
            false
        } finally {
            conn.disconnect()
        }
    }

    /** Streams XMLTV to an AtomicFile so an interrupted download never replaces the last valid cache. */
    suspend fun fetchXmlTvEpg(creds: XtreamCredentials, destination: File): Boolean =
        withContext(Dispatchers.IO) {
            val url = creds.baseUrl() + "/xmltv.php?username=" +
                enc(creds.username) + "&password=" + enc(creds.password)
            val conn = open(url, readTimeoutMs * 3)
            val atomic = AtomicFile(destination)
            var output: java.io.FileOutputStream? = null
            try {
                if (conn.responseCode !in 200..299) return@withContext false
                output = atomic.startWrite()
                BufferedInputStream(conn.inputStream).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    var count: Int
                    while (input.read(buffer).also { count = it } != -1) {
                        output.write(buffer, 0, count)
                        total += count
                    }
                    if (total == 0L) {
                        atomic.failWrite(output)
                        output = null
                        return@withContext false
                    }
                }
                output.fd.sync()
                output.close()
                output = null
                val prefix = destination.inputStream().bufferedReader().use { reader ->
                    val chars = CharArray(4096)
                    val count = reader.read(chars)
                    if (count > 0) String(chars, 0, count) else ""
                }
                if (!prefix.contains("<tv")) {
                    destination.delete()
                    return@withContext false
                }
                atomic.finishWrite(null)
                true
            } catch (_: Exception) {
                output?.let { atomic.failWrite(it) }
                false
            } finally {
                conn.disconnect()
            }
        }

    suspend fun fetchShortEpg(creds: XtreamCredentials, streamId: Int, limit: Int = 10): JSONArray =
        withContext(Dispatchers.IO) {
            if (streamId <= 0) return@withContext JSONArray()
            val payload = fetchObject(
                creds.playerApiUrl("get_short_epg", "stream_id=$streamId&limit=$limit")
            )
            payload?.optJSONArray("epg_listings") ?: JSONArray()
        }

    suspend fun fetchLiveStreams(c: XtreamCredentials) = fetchArray(c.playerApiUrl("get_live_streams")).mapNotNull { o ->
        val id = o.optInt("stream_id", -1)
        if (id <= 0) return@mapNotNull null
        MediaCatalogItem(
            "live_$id", id, MediaKind.LIVE,
            o.optString("name").ifBlank { "Canal $id" },
            genres = o.optString("category_name").takeIf { it.isNotBlank() },
            epgChannelId = o.optString("epg_channel_id").takeIf { it.isNotBlank() && it != "null" },
            techBadge = "AO VIVO",
            backdropLandscapeUrl = pickLandscapeBackdrop(o),
            posterPortraitUrl = cleanUrl(o.optString("stream_icon")),
            streamUrl = streamUrl(c, "live", id.toString(), "ts")
        )
    }

    suspend fun fetchVodStreams(c: XtreamCredentials) = fetchArray(c.playerApiUrl("get_vod_streams")).mapNotNull { o ->
        val id = o.optInt("stream_id", -1)
        if (id <= 0) return@mapNotNull null
        val ext = o.optString("container_extension").ifBlank { "mp4" }
            .filter { it.isLetterOrDigit() }.ifBlank { "mp4" }
        MediaCatalogItem(
            "vod_$id", id, MediaKind.VOD,
            o.optString("name").ifBlank { "Filme $id" },
            year = o.optString("year").takeIf { it.isNotBlank() },
            genres = o.optString("genre").takeIf { it.isNotBlank() },
            techBadge = ext.uppercase(),
            backdropLandscapeUrl = pickLandscapeBackdrop(o),
            posterPortraitUrl = cleanUrl(o.optString("stream_icon")),
            streamUrl = streamUrl(c, "movie", id.toString(), ext)
        )
    }

    suspend fun fetchSeries(c: XtreamCredentials) = fetchArray(c.playerApiUrl("get_series")).mapNotNull { o ->
        val id = o.optInt("series_id", -1)
        if (id <= 0) return@mapNotNull null
        MediaCatalogItem(
            "series_$id", id, MediaKind.SERIES,
            o.optString("name").ifBlank { "Série $id" },
            overview = o.optString("plot").takeIf { it.isNotBlank() },
            year = o.optString("releaseDate").take(4).takeIf { it.length == 4 },
            genres = o.optString("genre").takeIf { it.isNotBlank() },
            backdropLandscapeUrl = pickLandscapeBackdrop(o),
            posterPortraitUrl = cleanUrl(o.optString("cover")),
            streamUrl = ""
        )
    }

    private fun open(url: String, timeout: Int = readTimeoutMs) =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = timeout
            requestMethod = "GET"
            setRequestProperty("User-Agent", "CrystalPlayer-TV/1.0")
            setRequestProperty("Accept", "application/json, application/xml, text/xml, */*")
        }

    private suspend fun fetchObject(url: String): JSONObject? = withContext(Dispatchers.IO) {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) return@withContext null
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetchArray(url: String): List<JSONObject> = withContext(Dispatchers.IO) {
        val conn = open(url)
        try {
            if (conn.responseCode !in 200..299) return@withContext emptyList()
            val array = JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
            List(array.length()) { array.optJSONObject(it) }.filterNotNull()
        } catch (_: Exception) {
            emptyList()
        } finally {
            conn.disconnect()
        }
    }

    private fun streamUrl(c: XtreamCredentials, type: String, id: String, ext: String) =
        c.baseUrl() + "/" + type + "/" + c.streamPathSegment(c.username) + "/" +
            c.streamPathSegment(c.password) + "/" + id + "." + ext

    private fun pickLandscapeBackdrop(o: JSONObject): String? {
        for (value in listOf(o.opt("backdrop_path"), o.opt("backdrop"))) {
            val list = when (value) {
                is JSONArray -> (0 until value.length()).map { value.optString(it) }
                is String -> {
                    val raw = value.trim()
                    if (raw.startsWith("[")) runCatching { JSONArray(raw) }.getOrNull()
                        ?.let { array -> (0 until array.length()).map { array.optString(it) } }.orEmpty()
                    else listOf(raw)
                }
                else -> emptyList()
            }
            list.firstNotNullOfOrNull(::cleanUrl)?.let { return it }
        }
        return null
    }

    private fun cleanUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf {
            it.isNotEmpty() && it != "[]" && it != "null" && !it.startsWith("data:")
        } ?: return null
        val lower = value.lowercase()
        if (lower.contains("poster") || lower.contains("portrait") || lower.contains("cover_vertical")) return null
        return runCatching { URL(value) }.getOrNull()
            ?.let { parsed -> value.takeIf { parsed.protocol == "http" || parsed.protocol == "https" } }
    }

    private fun enc(value: String): String =
        java.net.URLEncoder.encode(value, Charsets.UTF_8.name())
}
