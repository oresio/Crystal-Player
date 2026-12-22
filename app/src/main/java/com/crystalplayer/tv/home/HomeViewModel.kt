package com.crystalplayer.tv.home

import androidx.lifecycle.ViewModel
import com.crystalplayer.tv.home.SearchCatalogSession
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val feed: HomeFeedData = HomeFeedData(),
    val heroItem: HomePosterItem? = null,
    val errorMessage: String? = null,
    val catalogState: CatalogLoadState<HomeFeedData> = CatalogLoadState.Loading,
    val warningMessage: String? = null,
    val isAuthError: Boolean = false
)

class HomeViewModel(private val repository: HomeRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    private var omdbJob: Job? = null

    fun loadHome() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = true, errorMessage = null, warningMessage = null,
                catalogState = CatalogLoadState.Loading, isAuthError = false
            )
            when (val result = runCatching { repository.loadHomeFeedState(HomeRow.MAX_POSTERS_PER_ROW) }
                .getOrElse { CatalogLoadState.Error(it.message ?: "Falha ao carregar o catálogo.") }) {
                is CatalogLoadState.Error -> _uiState.value = _uiState.value.copy(
                    isLoading = false, errorMessage = result.message, isAuthError = result.isAuthError,
                    catalogState = result
                )
                is CatalogLoadState.Ready -> {
                    val data = result.data
                    SearchCatalogSession.update(data.xtreamRecentMovies, data.xtreamRecentSeries)
                    val initialHero = data.tmdbTopMovies.firstOrNull()
                        ?: data.continueWatching.firstOrNull()
                        ?: data.xtreamRecentMovies.firstOrNull()
                        ?: data.tmdbTopSeries.firstOrNull()
                        ?: data.xtreamRecentSeries.firstOrNull()
                    _uiState.value = HomeUiState(
                        isLoading = false, feed = data, heroItem = initialHero,
                        catalogState = result, warningMessage = result.warningMessage
                    )
                    initialHero?.let { requestOmdbEnrichment(it) }
                }
                CatalogLoadState.Loading -> Unit
            }
        }
    }

    fun onPosterFocused(item: HomePosterItem) {
        _uiState.value = _uiState.value.copy(heroItem = item)
        requestOmdbEnrichment(item)
    }

    fun refreshContinueWatching() {
        loadHome()
    }

    private fun requestOmdbEnrichment(item: HomePosterItem) {
        omdbJob?.cancel()
        omdbJob = viewModelScope.launch {
            delay(350L)
            val year = item.meta.split("•").firstOrNull()?.trim()?.takeIf { it.length == 4 }
            val ratings = runCatching { repository.enrichRatings(item.title, year) }.getOrNull()
                ?: return@launch
            val currentHero = _uiState.value.heroItem ?: return@launch
            if (currentHero.id != item.id) return@launch
            val formatted = buildList {
                if (item.ratings.isNotBlank()) add(item.ratings)
                ratings.imdb?.let { add("IMDb $it") }
                ratings.rottenTomatoes?.let { add("RT $it") }
            }.distinct().joinToString("  •  ")
            if (formatted.isNotBlank()) _uiState.value =
                _uiState.value.copy(heroItem = currentHero.copy(ratings = formatted))
        }
    }
}
