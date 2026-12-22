package com.crystalplayer.tv.ui.series

import com.crystalplayer.tv.home.HomePosterItem

data class SeriesPosterItem(
    val seriesId: String,
    val title: String,
    val posterUrl: String?,
    val backdropUrl: String?,
    val rankBadge: Int? = null,
    val source: HomePosterItem
)

data class SeriesFeedRow(
    val stableId: String,
    val title: String,
    val items: List<SeriesPosterItem>
)
