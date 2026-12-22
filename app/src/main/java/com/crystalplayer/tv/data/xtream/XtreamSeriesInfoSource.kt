package com.crystalplayer.tv.data.xtream

import com.crystalplayer.tv.data.XtreamResult
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class XtreamSeriesInfoSource(
    private val cacheTtlMs: Long = 5 * 60_000L
) {
    private data class CacheEntry(val expiresAt: Long, val value: XtreamResult<XtreamSeriesDetail>)
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun fetchSeriesInfo(
        creds: XtreamCredentials,
        seriesId: String,
        fallbackTitle: String,
        fallbackBackdrop: String?,
        fallbackPoster: String?
    ): XtreamResult<XtreamSeriesDetail> {
        val id = seriesId.trim()
        if (id.isEmpty()) return XtreamResult.ParseError("ID da série vazio.")
        val cacheKey = "${creds.serverUrl.trimEnd('/')}|${creds.username}|$id"
        cache[cacheKey]?.takeIf { it.expiresAt > System.currentTimeMillis() }?.let { return it.value }
        val base = creds.serverUrl.trim().trimEnd('/')
        val u = enc(creds.username.trim())
        val p = enc(creds.password.trim())
        val idEnc = enc(id)
        var conn: HttpURLConnection? = null
        val result = try {
            conn = (URL("$base/player_api.php?username=$u&password=$p&action=get_series_info&series_id=$idEnc")
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 15_000
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code == 401 || code == 403) {
                XtreamResult.AuthError
            } else if (code !in 200..299) {
                XtreamResult.HttpError(code, "Falha HTTP $code ao consultar temporadas.")
            } else {
                val body = conn.inputStream.bufferedReader().use { it.readText() }.trim()
                if (!body.startsWith("{")) {
                    XtreamResult.ParseError("Resposta inválida de get_series_info.")
                } else {
                    val root = JSONObject(body)
                    val info = root.optJSONObject("info")
                    val episodesObj = root.optJSONObject("episodes") ?: JSONObject()
                    val seasons = buildList {
                        val keys = episodesObj.keys().asSequence().mapNotNull { it.toIntOrNull() }.sorted().toList()
                        for (seasonNumber in keys) {
                            val array = episodesObj.optJSONArray(seasonNumber.toString()) ?: continue
                            val episodes = buildList {
                                for (index in 0 until array.length()) {
                                    val ep = array.optJSONObject(index) ?: continue
                                    val epId = ep.optString("id").trim()
                                    if (epId.isEmpty()) continue
                                    val episodeNumber = ep.optInt("episode_num", index + 1)
                                    val epInfo = ep.optJSONObject("info")
                                    val extension = ep.optString("container_extension").ifBlank { "mkv" }
                                    add(XtreamEpisode(
                                        id = epId,
                                        title = ep.optString("title").ifBlank { "Episódio $episodeNumber" },
                                        seasonNumber = seasonNumber,
                                        episodeNumber = episodeNumber,
                                        streamUrl = "$base/series/$u/$p/$epId.$extension",
                                        durationText = epInfo?.optString("duration")?.takeIf(String::isNotBlank),
                                        overview = epInfo?.optString("plot")?.takeIf(String::isNotBlank),
                                        stillUrl = epInfo?.optString("movie_image")?.takeIf(String::isNotBlank)
                                    ))
                                }
                            }.sortedBy { it.episodeNumber }
                            if (episodes.isNotEmpty()) add(XtreamSeason(seasonNumber, "Temporada $seasonNumber", episodes))
                        }
                    }
                    XtreamResult.Success(XtreamSeriesDetail(
                        seriesId = id,
                        title = info?.optString("name")?.takeIf(String::isNotBlank) ?: fallbackTitle,
                        overview = info?.optString("plot")?.takeIf(String::isNotBlank),
                        backdropUrl = info?.optJSONArray("backdrop_path")?.optString(0)?.takeIf(String::isNotBlank) ?: fallbackBackdrop,
                        posterUrl = info?.optString("cover")?.takeIf(String::isNotBlank) ?: fallbackPoster,
                        seasons = seasons
                    ))
                }
            }
        } catch (e: Exception) {
            XtreamResult.NetworkError("Erro de rede ao carregar temporadas e episódios: ${e.message ?: "desconhecido"}")
        } finally {
            conn?.disconnect()
        }
        if (result is XtreamResult.Success) cache[cacheKey] = CacheEntry(System.currentTimeMillis() + cacheTtlMs, result)
        return result
    }

    fun clearCache() = cache.clear()
    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")
}
