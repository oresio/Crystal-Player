package com.crystalplayer.tv.data

import com.crystalplayer.tv.BuildConfig
import com.crystalplayer.tv.home.HomePosterItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class ExternalRatings(
    val imdb: String? = null,
    val rottenTomatoes: String? = null
)

class TmdbClient(
    private val accessToken: String = BuildConfig.TMDB_ACCESS_TOKEN,
    private val apiKey: String = BuildConfig.TMDB_API_KEY,
    private val baseUrl: String = BuildConfig.TMDB_BASE_URL
) {
    suspend fun getTrendingMovies(limit: Int = 30): List<HomePosterItem> =
        fetchTrending(mediaType = "movie", limit = limit, timeWindow = "week")

    suspend fun getDailyTrendingMovies(limit: Int = 30): List<HomePosterItem> =
        fetchTrending(mediaType = "movie", limit = limit, timeWindow = "day")

    suspend fun getTrendingSeries(limit: Int = 30): List<HomePosterItem> =
        fetchTrending(mediaType = "tv", limit = limit, timeWindow = "week")

    suspend fun getDailyTrendingSeries(limit: Int = 30): List<HomePosterItem> =
        fetchTrending(mediaType = "tv", limit = limit, timeWindow = "day")

    private suspend fun fetchTrending(mediaType: String, limit: Int, timeWindow: String = "week"): List<HomePosterItem> =
        withContext(Dispatchers.IO) {
            val separator = if (baseUrl.endsWith("/")) "" else "/"
            val authQuery = if (accessToken.isBlank() && apiKey.isNotBlank()) "?api_key=$apiKey" else ""
            val url = URL("${baseUrl}${separator}trending/$mediaType/$timeWindow$authQuery")

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/json")
                if (accessToken.isNotBlank()) {
                    setRequestProperty("Authorization", "Bearer $accessToken")
                }
            }

            try {
                if (conn.responseCode !in 200..299) return@withContext emptyList()
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val results = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()

                buildList {
                    val count = minOf(results.length(), limit)
                    for (i in 0 until count) {
                        val obj = results.getJSONObject(i)
                        val title = obj.optString("title").ifBlank { obj.optString("name") }
                        val posterPath = obj.optString("poster_path").takeIf { it.isNotBlank() } ?: continue
                        val backdropPath = obj.optString("backdrop_path").takeIf { it.isNotBlank() }
                        val vote = obj.optDouble("vote_average", 0.0)
                        val year = (obj.optString("release_date").ifBlank { obj.optString("first_air_date") })
                            .take(4)

                        add(
                            HomePosterItem(
                                id = obj.optInt("id").toString(),
                                title = title,
                                posterUrl = "https://image.tmdb.org/t/p/w500$posterPath",
                                backdropUrl = backdropPath?.let { "https://image.tmdb.org/t/p/w1280$it" },
                                meta = listOfNotNull(year.ifBlank { null }, "TMDB").joinToString(" • "),
                                ratings = if (vote > 0.0) "TMDB ${String.format("%.1f", vote)}" else "",
                                synopsis = obj.optString("overview"),
                                tmdbId = obj.optInt("id").takeIf { it > 0 }?.toString(),
                                year = year.ifBlank { null }
                            )
                        )
                    }
                }
            } finally {
                conn.disconnect()
            }
        }
}

class OmdbClient(
    private val apiKey: String = BuildConfig.OMDB_API_KEY,
    private val baseUrl: String = BuildConfig.OMDB_BASE_URL
) {
    suspend fun fetchRatings(title: String, year: String? = null): ExternalRatings? =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank() || title.isBlank()) return@withContext null

            val encodedTitle = URLEncoder.encode(title, "UTF-8")
            val yearParam = year?.takeIf { it.length == 4 }?.let { "&y=$it" } ?: ""
            val url = URL("$baseUrl?apikey=$apiKey&t=$encodedTitle$yearParam")

            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5_000
                readTimeout = 6_000
            }

            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(body)
                if (!json.optString("Response").equals("True", ignoreCase = true)) {
                    return@withContext null
                }

                var rt: String? = null
                val ratings = json.optJSONArray("Ratings")
                if (ratings != null) {
                    for (i in 0 until ratings.length()) {
                        val r = ratings.getJSONObject(i)
                        if (r.optString("Source") == "Rotten Tomatoes") {
                            rt = r.optString("Value")
                        }
                    }
                }

                ExternalRatings(
                    imdb = json.optString("imdbRating").takeIf { it.isNotBlank() && it != "N/A" },
                    rottenTomatoes = rt
                )
            } finally {
                conn.disconnect()
            }
        }
}
