package com.crystalplayer.tv.xtream

sealed interface CatalogLoadState<out T> {
    data object Loading : CatalogLoadState<Nothing>
    data class Success<T>(val items: List<T>) : CatalogLoadState<T>
    data class Empty(val message: String = "Sem conteúdos disponíveis") : CatalogLoadState<Nothing>
    data class Error(
        val kind: FailureKind,
        val message: String,
        val httpCode: Int? = null
    ) : CatalogLoadState<Nothing>

    enum class FailureKind { HTTP, TIMEOUT, NETWORK, PARSE, AUTH }
}

data class XtreamCatalogBundle(
    val live: CatalogLoadState<MediaCatalogItem> = CatalogLoadState.Loading,
    val vod: CatalogLoadState<MediaCatalogItem> = CatalogLoadState.Loading,
    val series: CatalogLoadState<MediaCatalogItem> = CatalogLoadState.Loading
)
