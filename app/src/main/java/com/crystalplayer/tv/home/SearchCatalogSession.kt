package com.crystalplayer.tv.home

import com.crystalplayer.tv.data.xtream.LiveChannelsSession

/** Cache em memória do catálogo da conta Xtream ativa; nunca inclui fontes externas. */
object SearchCatalogSession {
    @Volatile private var movies: List<HomePosterItem> = emptyList()
    @Volatile private var series: List<HomePosterItem> = emptyList()

    fun update(movies: List<HomePosterItem>, series: List<HomePosterItem>) {
        this.movies = movies.toList()
        this.series = series.toList()
    }

    fun movieItems(): List<HomePosterItem> = movies
    fun seriesItems(): List<HomePosterItem> = series

    fun clear() {
        movies = emptyList()
        series = emptyList()
        LiveChannelsSession.clear()
    }
}