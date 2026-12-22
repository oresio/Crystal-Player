package com.crystalplayer.tv.home

sealed class CatalogLoadState<out T> {
    data object Loading : CatalogLoadState<Nothing>()
    data class Ready<T>(val data: T, val warningMessage: String? = null) : CatalogLoadState<T>()
    data class Error(val message: String, val isAuthError: Boolean = false) : CatalogLoadState<Nothing>()
}
