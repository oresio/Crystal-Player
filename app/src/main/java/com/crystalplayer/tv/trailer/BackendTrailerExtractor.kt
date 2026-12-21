package com.crystalplayer.tv.trailer

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

class BackendTrailerExtractor(
    private val endpointBaseUrl: String,
    private val maxHeight: Int = 1080,
    private val connectTimeoutMs: Int = 5_000,
    private val readTimeoutMs: Int = 7_000
) : TrailerExtractor {

    private val cache = ConcurrentHashMap<String, ExtractedTrailer>()

    override suspend fun resolveTrailer(videoIdOrUrl: String): ExtractedTrailer? {
        val videoId = YouTubeIdParser.extractVideoId(videoIdOrUrl) ?: return null
        val now = System.currentTimeMillis()

        cache[videoId]?.let { cached ->
            if (cached.expiresAtEpochMs > now + 30_000L) {
                return cached
            } else {
                cache.remove(videoId)
            }
        }

        return withContext(Dispatchers.IO) {
            val url = URL("$endpointBaseUrl?id=$videoId&maxHeight=$maxHeight")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty("Accept", "application/json")
            }

            try {
                if (conn.responseCode !in 200..299) {
                    throw IOException("HTTP ${conn.responseCode} ao resolver trailer $videoId")
                }

                val body = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val json = JSONObject(body)
                val streamUrl = json.optString("url").takeIf { it.isNotBlank() } ?: return@withContext null
                val ttlSec = json.optLong("ttlSec", 600L).coerceAtLeast(60L)
                val isAdaptive = json.optBoolean("hls", false) || streamUrl.contains(".m3u8") || streamUrl.contains(".mpd")

                val result = ExtractedTrailer(
                    videoId = videoId,
                    streamUrl = streamUrl,
                    expiresAtEpochMs = System.currentTimeMillis() + ttlSec * 1000L,
                    isAdaptiveHlsOrDash = isAdaptive
                )
                cache[videoId] = result
                result
            } finally {
                conn.disconnect()
            }
        }
    }

    fun clearCache() = cache.clear()
}
