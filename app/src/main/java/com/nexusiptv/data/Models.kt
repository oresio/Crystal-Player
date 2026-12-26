package com.nexusiptv.data

data class XtreamCredentials(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = ""
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()
    fun normalizedUrl(): String = serverUrl.trim().trimEnd('/') + "/"
}
data class LiveStream(val stream_id: Int, val name: String, val stream_icon: String? = null, val category_id: String? = null)
data class VodStream(val stream_id: Int, val name: String, val stream_icon: String? = null, val container_extension: String? = "mp4", val rating: String? = null)
data class SeriesItem(val series_id: Int, val name: String, val cover: String? = null, val plot: String? = null)
data class MediaCardItem(val id: String, val title: String, val backdropUrl: String, val clearLogoUrl: String? = null, val streamUrl: String, val badge: String? = null, val isLive: Boolean = false)
data class TmdbSearchResponse(val results: List<TmdbTitle> = emptyList())
data class TmdbTitle(val id: Int, val title: String? = null, val name: String? = null, val backdrop_path: String? = null, val overview: String? = null)
data class TmdbImagesResponse(val logos: List<TmdbLogo> = emptyList())
data class TmdbLogo(val file_path: String, val iso_639_1: String? = null)
data class OmdbResponse(val Title: String? = null, val imdbRating: String? = null, val Plot: String? = null)
