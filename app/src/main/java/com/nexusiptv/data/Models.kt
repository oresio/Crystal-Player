package com.nexusiptv.data

import com.google.gson.annotations.SerializedName

data class XtreamCredentials(
    val serverUrl: String = "",
    val username: String = "",
    val password: String = ""
) {
    val isConfigured: Boolean
        get() = serverUrl.isNotBlank() && username.isNotBlank() && password.isNotBlank()

    fun normalizedUrl(): String = serverUrl.trim().trimEnd('/') + "/"
}

// ---------- LIVE TV & CATCH-UP ----------
data class LiveStream(
    val stream_id: Int,
    val name: String,
    val stream_icon: String? = null,
    val category_id: String? = null,
    val tv_archive: Int? = 0,
    val tv_archive_duration: Int? = 0
)

data class EpgResponse(
    val epg_listings: List<EpgProgram> = emptyList()
)

data class EpgProgram(
    val id: String? = null,
    val title: String? = null,
    val description: String? = null,
    val start: String? = null,
    val end: String? = null,
    val start_timestamp: String? = null,
    val stop_timestamp: String? = null,
    val has_archive: Int? = 0
)

// ---------- VOD ----------
data class VodStream(
    val stream_id: Int,
    val name: String,
    val stream_icon: String? = null,
    val container_extension: String? = "mp4",
    val rating: String? = null
)

// ---------- SÉRIES -> TEMPORADAS -> EPISÓDIOS ----------
data class SeriesItem(
    val series_id: Int,
    val name: String,
    val cover: String? = null,
    val plot: String? = null,
    val rating: String? = null
)

data class SeriesInfoResponse(
    val seasons: List<SeasonMeta>? = emptyList(),
    val info: SeriesDetailInfo? = null,
    val episodes: Map<String, List<EpisodeItem>>? = emptyMap()
)

data class SeasonMeta(
    val season_number: Int = 1,
    val name: String? = null,
    val cover: String? = null
)

data class SeriesDetailInfo(
    val name: String? = null,
    val plot: String? = null,
    val cover: String? = null,
    val backdrop_path: List<String>? = emptyList(),
    val rating: String? = null
)

data class EpisodeItem(
    val id: String,
    val episode_num: Int = 1,
    val title: String? = null,
    val container_extension: String? = "mp4",
    val season: Int? = 1,
    val info: EpisodeInfo? = null
)

data class EpisodeInfo(
    val movie_image: String? = null,
    val plot: String? = null,
    val duration: String? = null
)

// ---------- UI CARD ----------
data class MediaCardItem(
    val id: String,
    val title: String,
    val backdropUrl: String,
    val clearLogoUrl: String? = null,
    val streamUrl: String,
    val badge: String? = null,
    val subtitle: String? = null,
    val imdbRating: String? = null,
    val isLive: Boolean = false,
    val seriesId: Int? = null,
    val streamId: Int? = null,
    val hasArchive: Boolean = false,
    val archiveDurationDays: Int = 0
)

// ---------- TMDB & OMDB ----------
data class TmdbSearchResponse(val results: List<TmdbTitle> = emptyList())
data class TmdbTitle(
    val id: Int,
    val media_type: String? = null,
    val title: String? = null,
    val name: String? = null,
    val backdrop_path: String? = null,
    val overview: String? = null
)
data class TmdbImagesResponse(val logos: List<TmdbLogo> = emptyList())
data class TmdbLogo(val file_path: String, val iso_639_1: String? = null)

data class OmdbResponse(
    val Title: String? = null,
    val imdbRating: String? = null,
    val Plot: String? = null
)

data class EnrichedMetadata(
    val backdropUrl: String? = null,
    val clearLogoUrl: String? = null,
    val imdbRating: String? = null,
    val overview: String? = null
)
