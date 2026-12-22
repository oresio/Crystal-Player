package com.crystalplayer.tv.data.xtream

data class XtreamEpisode(
    val id: String,
    val title: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val streamUrl: String,
    val durationText: String? = null,
    val overview: String? = null,
    val stillUrl: String? = null
)

data class XtreamSeason(
    val seasonNumber: Int,
    val name: String,
    val episodes: List<XtreamEpisode>
)

data class XtreamSeriesDetail(
    val seriesId: String,
    val title: String,
    val overview: String?,
    val backdropUrl: String?,
    val posterUrl: String?,
    val seasons: List<XtreamSeason>
)
