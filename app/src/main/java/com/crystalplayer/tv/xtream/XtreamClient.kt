package com.crystalplayer.tv.xtream

import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.CancellationException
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
            val code = conn.responseCode
            if (code !in 200..299) {
                val detail = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                throw XtreamHttpException(code, detail?.take(240).orEmpty())
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val payload = try {
                JSONObject(body)
            } catch (error: org.json.JSONException) {
                throw XtreamParseException("Resposta de autenticação Xtream inválida.", error)
            }
            payload.optJSONObject("user_info")?.optInt("auth", 0) == 1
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
                val stream = atomic.startWrite()
                output = stream
                val prefix = java.io.ByteArrayOutputStream(4096)
                BufferedInputStream(conn.inputStream).use { input ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    var count: Int
                    while (input.read(buffer).also { count = it } != -1) {
                        stream.write(buffer, 0, count)
                        if (prefix.size() < 4096) {
                            prefix.write(buffer, 0, minOf(count, 4096 - prefix.size()))
                        }
                        total += count
                    }
                    if (total == 0L || !prefix.toString(Charsets.UTF_8.name()).contains("<tv")) {
                        atomic.failWrite(stream)
                        output = null
                        return@withContext false
                    }
                }
                atomic.finishWrite(stream)
                output = null
                true
            } catch (cancelled: CancellationException) {
                output?.let { atomic.failWrite(it) }
                output = null
                throw cancelled
            } catch (_: Exception) {
                output?.let { atomic.failWrite(it) }
                output = null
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
            payload.optJSONArray("epg_listings") ?: JSONArray()
        }

    suspend fun fetchLiveStreams(c: XtreamCredentials) = mapCatalog("get_live_streams", fetchArray(c.playerApiUrl("get_live_streams"), "get_live_streams")) { o ->
        val id = o.optInt("stream_id", -1)
        if (id <= 0) return@mapCatalog null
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

    suspend fun fetchVodStreams(c: XtreamCredentials) = mapCatalog("get_vod_streams", fetchArray(c.playerApiUrl("get_vod_streams"), "get_vod_streams")) { o ->
        val id = o.optInt("stream_id", -1)
        if (id <= 0) return@mapCatalog null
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

    suspend fun fetchSeriesInfo(c: XtreamCredentials, seriesId: Int): SeriesInfo? {
        if (seriesId <= 0) return null
        val root = fetchObject(c.playerApiUrl("get_series_info", "series_id=$seriesId"))
        val episodesObject = root.optJSONObject("episodes") ?: return null
        val seasons = mutableListOf<SeriesSeason>()
        val seasonKeys = episodesObject.keys()
        while (seasonKeys.hasNext()) {
            val seasonKey = seasonKeys.next()
            val seasonNumber = seasonKey.toIntOrNull() ?: continue
            val array = episodesObject.optJSONArray(seasonKey) ?: continue
            val episodes = buildList {
                for (index in 0 until array.length()) {
                    val episode = array.optJSONObject(index) ?: continue
                    val episodeId = episode.optInt("id", -1)
                    if (episodeId <= 0) continue
                    val ext = episode.optString("container_extension").ifBlank { "mp4" }
                        .filter { it.isLetterOrDigit() }.ifBlank { "mp4" }
                    add(
                        SeriesEpisode(
                            id = episodeId,
                            season = episode.optInt("season", seasonNumber),
                            episodeNum = episode.optInt("episode_num", index + 1),
                            title = episode.optString("title").ifBlank { "Episódio ${index + 1}" },
                            containerExtension = ext
                        )
                    )
                }
            }.sortedWith(compareBy<SeriesEpisode> { it.episodeNum }.thenBy { it.id })
            if (episodes.isNotEmpty()) seasons += SeriesSeason(seasonNumber, episodes)
        }
        return SeriesInfo(seriesId, seasons.sortedBy { it.season }).takeIf { it.seasons.isNotEmpty() }
    }

    fun buildSeriesEpisodeUrl(c: XtreamCredentials, episode: SeriesEpisode): String =
        streamUrl(c, "series", episode.id.toString(), episode.containerExtension)

    suspend fun fetchSeries(c: XtreamCredentials) = mapCatalog("get_series", fetchArray(c.playerApiUrl("get_series"), "get_series")) { o ->
        val id = o.optInt("series_id", -1)
        if (id <= 0) return@mapCatalog null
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

    private suspend fun fetchObject(url: String): JSONObject = withContext(Dispatchers.IO) {
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val detail = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                throw XtreamHttpException(code, detail?.take(240).orEmpty())
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            try {
                JSONObject(body)
            } catch (error: org.json.JSONException) {
                throw XtreamParseException("Resposta JSON inválida do servidor Xtream.", error)
            }
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetchArray(url: String, action: String): List<JSONObject> = withContext(Dispatchers.IO) {
        val conn = open(url)
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val detail = runCatching { conn.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                Log.w(TAG, "catalog_http_error action=$action http=$code")
                throw XtreamHttpException(code, detail?.take(240).orEmpty())
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val array = try {
                JSONArray(body)
            } catch (error: org.json.JSONException) {
                Log.e(TAG, "catalog_parse_error action=$action response_bytes=${body.toByteArray(Charsets.UTF_8).size}")
                throw XtreamParseException("Resposta JSON inválida do catálogo.", error)
            }
            val records = List(array.length()) { array.optJSONObject(it) }
            val objects = records.filterNotNull()
            val invalidEntries = records.size - objects.size
            Log.i(TAG, "catalog_response action=$action http=$code raw_count=${array.length()} object_count=${objects.size} non_object_count=$invalidEntries")
            if (array.length() == 0) {
                Log.i(TAG, "catalog_response_empty action=$action source=server")
            } else if (objects.isEmpty()) {
                Log.w(TAG, "catalog_response_invalid action=$action reason=no_json_objects raw_count=${array.length()}")
                throw XtreamParseException("O catálogo $action não contém registos JSON válidos.")
            } else if (invalidEntries > 0) {
                Log.w(TAG, "catalog_response_partial_invalid action=$action non_object_count=$invalidEntries")
            }
            objects
        } finally {
            conn.disconnect()
        }
    }

    private fun mapCatalog(
        action: String,
        records: List<JSONObject>,
        mapper: (JSONObject) -> MediaCatalogItem?
    ): List<MediaCatalogItem> {
        var dropped = 0
        val mapped = records.mapNotNull { record ->
            mapper(record) ?: run {
                dropped += 1
                null
            }
        }
        Log.i(TAG, "catalog_mapping action=$action source_count=${records.size} mapped_count=${mapped.size} dropped_count=$dropped")
        if (records.isNotEmpty() && mapped.isEmpty()) {
            Log.w(TAG, "catalog_mapping_invalid action=$action reason=all_records_dropped source_count=${records.size}")
            throw XtreamParseException("O catálogo $action recebeu registos, mas nenhum tem um identificador válido.")
        }
        if (dropped > 0) {
            Log.w(TAG, "catalog_mapping_partial action=$action dropped_count=$dropped")
        }
        return mapped
    }

    private companion object {
        const val TAG = "CrystalXtream"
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


class XtreamHttpException(val statusCode: Int, detail: String) :
    java.io.IOException("Erro HTTP " + statusCode + if (detail.isBlank()) "" else ": " + detail)

class XtreamParseException(message: String, cause: Throwable? = null) :
    java.io.IOException(message, cause)
