package com.crystalplayer.tv.home

import androidx.lifecycle.ViewModel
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
    val errorMessage: String? = null
)

class HomeViewModel(private val repository: HomeRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    private var omdbJob: Job? = null

    fun loadHome() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, errorMessage = null)
            val data = repository.loadHomeFeed(HomeRow.MAX_POSTERS_PER_ROW)
            val initialHero = data.tmdbTopMovies.firstOrNull()
                ?: data.continueWatching.firstOrNull()
                ?: data.xtreamRecentMovies.firstOrNull()
                ?: data.tmdbTopSeries.firstOrNull()
                ?: data.xtreamRecentSeries.firstOrNull()
            _uiState.value = HomeUiState(isLoading = false, feed = data, heroItem = initialHero)
            initialHero?.let { requestOmdbEnrichment(it) }
        }
    }

    fun onPosterFocused(item: HomePosterItem) {
        _uiState.value = _uiState.value.copy(heroItem = item)
        requestOmdbEnrichment(item)
    }

    fun refreshContinueWatching() {
        viewModelScope.launch {
            val updated = repository.loadHomeFeed(HomeRow.MAX_POSTERS_PER_ROW)
            _uiState.value = _uiState.value.copy(feed = updated)
        }
    }

    private fun requestOmdbEnrichment(item: HomePosterItem) {
        omdbJob?.cancel()
        omdbJob = viewModelScope.launch {
            delay(350L)
            val year = item.meta.split("•").firstOrNull()?.trim()?.takeIf { it.length == 4 }
            val ratings = repository.enrichRatings(item.title, year) ?: return@launch
            val currentHero = _uiState.value.heroItem ?: return@launch
            if (currentHero.id != item.id) return@launch
            val formatted = buildList {
                if (item.ratings.isNotBlank()) add(item.ratings)
                ratings.imdb?.let { add("IMDb $it") }
                ratings.rottenTomatoes?.let { add("RT $it") }
            }.joinToString("  •  ")
            if (formatted.isNotBlank()) _uiState.value =
                _uiState.value.copy(heroItem = currentHero.copy(ratings = formatted))
        }
    }
}
