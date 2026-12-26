package com.nexusiptv.data

import com.nexusiptv.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface XtreamApi {
    @GET("player_api.php")
    suspend fun getLiveStreams(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_live_streams"
    ): List<LiveStream>

    @GET("player_api.php")
    suspend fun getShortEpg(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("stream_id") streamId: Int,
        @Query("limit") limit: Int = 20,
        @Query("action") action: String = "get_short_epg"
    ): EpgResponse

    @GET("player_api.php")
    suspend fun getVodStreams(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_vod_streams"
    ): List<VodStream>

    @GET("player_api.php")
    suspend fun getSeries(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("action") action: String = "get_series"
    ): List<SeriesItem>

    @GET("player_api.php")
    suspend fun getSeriesInfo(
        @Query("username") user: String,
        @Query("password") pass: String,
        @Query("series_id") seriesId: Int,
        @Query("action") action: String = "get_series_info"
    ): SeriesInfoResponse
}

interface TmdbApi {
    @GET("search/multi")
    suspend fun search(
        @Query("query") query: String,
        @Query("language") language: String = "pt-PT",
        @Query("api_key") apiKey: String = BuildConfig.TMDB_API_KEY
    ): TmdbSearchResponse

    @GET("{type}/{id}/images")
    suspend fun getImages(
        @Path("type") type: String, // "movie" ou "tv"
        @Path("id") id: Int,
        @Query("include_image_language") langs: String = "pt,en,null",
        @Query("api_key") apiKey: String = BuildConfig.TMDB_API_KEY
    ): TmdbImagesResponse
}

interface OmdbApi {
    @GET("/")
    suspend fun getByTitle(
        @Query("t") title: String,
        @Query("apikey") apiKey: String = BuildConfig.OMDB_API_KEY
    ): OmdbResponse
}

object NetworkClient {
    private val tmdbClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val req = chain.request().newBuilder().apply {
                if (BuildConfig.TMDB_ACCESS_TOKEN.isNotBlank()) {
                    addHeader("Authorization", "Bearer ${BuildConfig.TMDB_ACCESS_TOKEN}")
                }
            }.build()
            chain.proceed(req)
        }.build()

    val tmdb: TmdbApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.themoviedb.org/3/")
            .client(tmdbClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(TmdbApi::class.java)
    }

    val omdb: OmdbApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.omdbapi.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(OmdbApi::class.java)
    }

    fun xtream(baseUrl: String): XtreamApi =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(XtreamApi::class.java)
}

/** Constrói URL de Catch-up (timeshift.php) compatível com Xtream Codes */
fun buildCatchupUrl(
    creds: XtreamCredentials,
    streamId: Int,
    startFormatted: String, // ex: "2026-12-26:20-00"
    durationMinutes: Int
): String {
    val base = creds.normalizedUrl()
    return "${base}streaming/timeshift.php?username=${creds.username}&password=${creds.password}&stream=$streamId&duration=$durationMinutes&start=$startFormatted"
}
