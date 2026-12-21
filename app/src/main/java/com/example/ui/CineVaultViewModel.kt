package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaCatalogRepository
import com.example.data.RecommendationEngine
import com.example.data.ThemePreferenceRepository
import com.example.data.UserVaultRepository
import com.example.model.CatalogTaxonomy
import com.example.model.MediaItem
import com.example.model.MediaReview
import com.example.model.MediaType
import com.example.model.RatingBreakdown
import com.example.model.RecommendationItem
import com.example.model.ThemeMode
import com.example.model.UserProfile
import com.example.model.WatchHistoryEntry
import com.example.model.WatchStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DiscoveryUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val featured: MediaItem? = null,
    val newLaunches: List<MediaItem> = emptyList(),
    val popularByYear: Map<String, List<MediaItem>> = emptyMap(),
    val availableYears: List<String> = emptyList(),
    val selectedYear: String = "",
    val isYearLoading: Boolean = false,
    val isFilterLoading: Boolean = false,
    val allTimePopular: List<MediaItem> = emptyList(),
    val indianCinema: List<MediaItem> = emptyList(),
    val freeToStream: List<MediaItem> = emptyList(),
    val selectedGenre: String = "All",
    val availableGenres: List<String> = CatalogTaxonomy.ALL_GENRES,
    val selectedLanguage: String = "All",
    val availableLanguages: List<String> = CatalogTaxonomy.languageNames(),
)

data class SearchUiState(
    val query: String = "",
    val filterType: MediaType? = null,
    val selectedLanguage: String = "All",
    val selectedGenre: String = "All",
    val isSearching: Boolean = false,
    val results: List<MediaItem> = emptyList(),
    val hasSearched: Boolean = false,
)

data class DetailUiState(
    val isLoading: Boolean = true,
    val media: MediaItem? = null,
    val isCastLoading: Boolean = false,
    val reviewsState: UiState<List<MediaReview>> = UiState.Loading,
    val ratingBreakdown: RatingBreakdown = RatingBreakdown.fromReviews(emptyList()),
    val errorMessage: String? = null,
    val isSubmittingReview: Boolean = false,
)

@OptIn(FlowPreview::class)
class CineVaultViewModel(
    private val catalogRepository: MediaCatalogRepository,
    private val vaultRepository: UserVaultRepository,
    private val themeRepository: ThemePreferenceRepository,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = themeRepository.themeMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ThemeMode.DARK,
        )

    private val _discoveryState = MutableStateFlow(DiscoveryUiState())
    val discoveryState: StateFlow<DiscoveryUiState> = _discoveryState.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _detailState = MutableStateFlow(DetailUiState())
    val detailState: StateFlow<DetailUiState> = _detailState.asStateFlow()

    private val _catalogPool = MutableStateFlow<List<MediaItem>>(emptyList())

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = vaultRepository.observeUserProfile()
        .catch { error ->
            if (error is CancellationException) throw error
            Log.w(TAG, "Error observing user profile", error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )

    val watchHistoryState: StateFlow<UiState<List<WatchHistoryEntry>>> =
        vaultRepository.observeWatchHistory()
            .map<List<WatchHistoryEntry>, UiState<List<WatchHistoryEntry>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing watch history", error)
                emit(UiState.Error(error.message ?: "Failed to load watch history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val userReviewsState: StateFlow<UiState<List<MediaReview>>> =
        vaultRepository.observeUserReviews()
            .map<List<MediaReview>, UiState<List<MediaReview>>> { UiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing user reviews", error)
                emit(UiState.Error(error.message ?: "Failed to load your reviews"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading,
            )

    val recommendations: StateFlow<List<RecommendationItem>> = combine(
        _catalogPool,
        watchHistoryState,
        userProfile,
    ) { pool, historyUi, profile ->
        val history = (historyUi as? UiState.Success)?.data.orEmpty()
        val favGenres = profile?.favoriteGenres.orEmpty()
        RecommendationEngine.buildRecommendations(
            candidates = pool,
            history = history,
            favoriteGenres = favGenres,
            limit = 24,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList(),
    )

    private val searchQueryFlow = MutableStateFlow("")
    private val searchFilterFlow = MutableStateFlow<MediaType?>(null)
    private val searchLanguageFlow = MutableStateFlow("All")
    private val searchGenreFlow = MutableStateFlow("All")
    private var detailReviewsJob: Job? = null
    private var discoveryFilterJob: Job? = null
    private var manualSearchJob: Job? = null
    private var lastFetchedPersonalGenres: List<String> = emptyList()

    init {
        viewModelScope.launch {
            vaultRepository.ensureUserProfile()
        }
        loadDiscoveryFeed()
        observeDebouncedSearch()
        observeHistoryForDynamicRecommendations()
    }

    fun loadDiscoveryFeed() {
        viewModelScope.launch {
            _discoveryState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val feed = catalogRepository.fetchDiscoveryFeed()
                val discoveredGenres = feed.allFetched
                    .flatMap { it.genres }
                    .distinct()
                val mergedGenres = (CatalogTaxonomy.ALL_GENRES + discoveredGenres).distinct()

                val discoveredLanguages = feed.allFetched
                    .map { it.language }
                    .filter { it.isNotBlank() }
                    .distinct()
                val mergedLanguages = (CatalogTaxonomy.languageNames() + discoveredLanguages).distinct()

                val defaultYear = feed.availableYears.firstOrNull { year ->
                    feed.popularByYear[year].orEmpty().isNotEmpty()
                } ?: feed.availableYears.firstOrNull().orEmpty()

                _catalogPool.value = catalogRepository.getAllCachedMedia()
                _discoveryState.value = DiscoveryUiState(
                    isLoading = false,
                    errorMessage = if (feed.allFetched.isEmpty()) "Couldn't reach movie databases. Tap retry." else null,
                    featured = feed.featured,
                    newLaunches = feed.newLaunches,
                    popularByYear = feed.popularByYear,
                    availableYears = feed.availableYears,
                    selectedYear = defaultYear,
                    isYearLoading = false,
                    isFilterLoading = false,
                    allTimePopular = feed.allTimePopular,
                    indianCinema = feed.indianCinema,
                    freeToStream = feed.freeToStream,
                    selectedGenre = "All",
                    availableGenres = mergedGenres,
                    selectedLanguage = "All",
                    availableLanguages = mergedLanguages,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Discovery feed failed", e)
                _discoveryState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to auto-fetch titles.",
                    )
                }
            }
        }
    }

    fun selectDiscoveryGenre(genre: String) {
        val lang = _discoveryState.value.selectedLanguage
        _discoveryState.update { it.copy(selectedGenre = genre) }
        autoFetchDiscoveryFilterIfNeeded(genre = genre, language = lang)
    }

    fun selectDiscoveryLanguage(language: String) {
        val genre = _discoveryState.value.selectedGenre
        _discoveryState.update { it.copy(selectedLanguage = language) }
        autoFetchDiscoveryFilterIfNeeded(genre = genre, language = language)
    }

    private fun autoFetchDiscoveryFilterIfNeeded(genre: String, language: String) {
        if (genre == "All" && language == "All") return
        val cachedMatches = catalogRepository.getAllCachedMedia().count { item ->
            CatalogTaxonomy.matchesGenre(item, genre) && CatalogTaxonomy.matchesLanguage(item, language)
        }
        if (cachedMatches >= 14) return

        discoveryFilterJob?.cancel()
        discoveryFilterJob = viewModelScope.launch {
            _discoveryState.update { it.copy(isFilterLoading = true) }
            try {
                val updatedFeed = catalogRepository.fetchForGenreAndLanguage(genre, language)
                _catalogPool.value = catalogRepository.getAllCachedMedia()
                _discoveryState.update { state ->
                    state.copy(
                        newLaunches = updatedFeed.newLaunches,
                        popularByYear = updatedFeed.popularByYear,
                        availableYears = updatedFeed.availableYears,
                        allTimePopular = updatedFeed.allTimePopular,
                        indianCinema = updatedFeed.indianCinema,
                        freeToStream = updatedFeed.freeToStream,
                        isFilterLoading = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _discoveryState.update { it.copy(isFilterLoading = false) }
            }
        }
    }

    fun selectDiscoveryYear(year: String) {
        val current = _discoveryState.value
        _discoveryState.update { it.copy(selectedYear = year) }
        val existingCount = current.popularByYear[year].orEmpty().count { item ->
            CatalogTaxonomy.matchesGenre(item, current.selectedGenre) &&
                CatalogTaxonomy.matchesLanguage(item, current.selectedLanguage)
        }
        if (existingCount < 8) {
            viewModelScope.launch {
                _discoveryState.update { it.copy(isYearLoading = true) }
                try {
                    val updatedFeed = catalogRepository.fetchPopularForYear(
                        year = year,
                        language = current.selectedLanguage,
                        genre = current.selectedGenre,
                    )
                    _catalogPool.value = catalogRepository.getAllCachedMedia()
                    _discoveryState.update { state ->
                        state.copy(
                            newLaunches = updatedFeed.newLaunches,
                            popularByYear = updatedFeed.popularByYear,
                            availableYears = updatedFeed.availableYears,
                            allTimePopular = updatedFeed.allTimePopular,
                            indianCinema = updatedFeed.indianCinema,
                            freeToStream = updatedFeed.freeToStream,
                            isYearLoading = false,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _discoveryState.update { it.copy(isYearLoading = false) }
                }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query) }
        searchQueryFlow.value = query
    }

    fun updateSearchFilter(filter: MediaType?) {
        _searchState.update { it.copy(filterType = filter) }
        searchFilterFlow.value = filter
    }

    fun updateSearchLanguage(language: String) {
        _searchState.update { it.copy(selectedLanguage = language) }
        searchLanguageFlow.value = language
    }

    fun updateSearchGenre(genre: String) {
        _searchState.update { it.copy(selectedGenre = genre) }
        searchGenreFlow.value = genre
    }

    fun executeImmediateSearch() {
        val state = _searchState.value
        val query = state.query.trim()
        if (query.isEmpty() && state.selectedLanguage == "All" && state.selectedGenre == "All") return
        manualSearchJob?.cancel()
        manualSearchJob = viewModelScope.launch {
            performSearch(query, state.filterType, state.selectedLanguage, state.selectedGenre)
        }
    }

    private fun observeDebouncedSearch() {
        viewModelScope.launch {
            combine(
                searchQueryFlow.debounce(280L).distinctUntilChanged(),
                searchFilterFlow,
                searchLanguageFlow,
                searchGenreFlow,
            ) { query, filter, language, genre ->
                SearchParams(query.trim(), filter, language, genre)
            }.collectLatest { params ->
                if (params.query.isEmpty() && params.language == "All" && params.genre == "All") {
                    _searchState.update {
                        it.copy(isSearching = false, results = emptyList(), hasSearched = false)
                    }
                } else {
                    performSearch(params.query, params.filter, params.language, params.genre)
                }
            }
        }
    }

    private suspend fun performSearch(
        query: String,
        filter: MediaType?,
        language: String,
        genre: String,
    ) {
        _searchState.update { it.copy(isSearching = true) }
        try {
            val results = catalogRepository.searchTitles(
                query = query,
                filterType = filter,
                language = language,
                genre = genre,
            )
            _catalogPool.value = catalogRepository.getAllCachedMedia()
            _searchState.update {
                it.copy(isSearching = false, results = results, hasSearched = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Search error: ${e.message}")
            _searchState.update {
                it.copy(isSearching = false, hasSearched = true)
            }
        }
    }

    private data class SearchParams(
        val query: String,
        val filter: MediaType?,
        val language: String,
        val genre: String,
    )

    private fun observeHistoryForDynamicRecommendations() {
        viewModelScope.launch {
            combine(watchHistoryState, userProfile) { historyUi, profile ->
                val history = (historyUi as? UiState.Success)?.data.orEmpty()
                val favs = profile?.favoriteGenres.orEmpty()
                RecommendationEngine.extractTopGenres(history, favs)
            }.distinctUntilChanged().collect { topGenres ->
                if (topGenres.isNotEmpty() && topGenres != lastFetchedPersonalGenres) {
                    lastFetchedPersonalGenres = topGenres
                    try {
                        catalogRepository.fetchCandidatesByGenres(topGenres)
                        _catalogPool.value = catalogRepository.getAllCachedMedia()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }

    fun openMediaDetail(mediaId: String) {
        val cached = catalogRepository.getCachedMedia(mediaId)
        _detailState.value = DetailUiState(
            isLoading = cached == null,
            media = cached,
            isCastLoading = true,
            reviewsState = UiState.Loading,
        )

        viewModelScope.launch {
            try {
                val enriched = catalogRepository.getMediaDetailWithCast(mediaId)
                _catalogPool.value = catalogRepository.getAllCachedMedia()
                _detailState.update {
                    it.copy(
                        isLoading = false,
                        isCastLoading = false,
                        media = enriched ?: it.media,
                        errorMessage = if (enriched == null && it.media == null) "Title details could not be loaded." else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _detailState.update {
                    it.copy(
                        isLoading = false,
                        isCastLoading = false,
                        errorMessage = e.localizedMessage ?: "Unable to fetch cast details.",
                    )
                }
            }
        }

        detailReviewsJob?.cancel()
        detailReviewsJob = viewModelScope.launch {
            vaultRepository.observeReviewsForMedia(mediaId)
                .map<List<MediaReview>, UiState<List<MediaReview>>> { UiState.Success(it) }
                .catch { error ->
                    if (error is CancellationException) throw error
                    Log.w(TAG, "Error observing reviews for $mediaId", error)
                    emit(UiState.Error(error.message ?: "Failed to load reviews"))
                }
                .collect { state ->
                    val reviews = (state as? UiState.Success)?.data.orEmpty()
                    _detailState.update {
                        it.copy(
                            reviewsState = state,
                            ratingBreakdown = RatingBreakdown.fromReviews(reviews),
                        )
                    }
                }
        }
    }

    fun saveWatchStatus(media: MediaItem, status: WatchStatus, userRating: Int = 0) {
        viewModelScope.launch {
            val result = vaultRepository.upsertWatchEntry(media, status, userRating)
            result.onSuccess {
                val label = if (status == WatchStatus.WATCHED) "Logged to Watch History" else "Saved to Watchlist"
                _snackbarMessage.value = "$label · ${media.title}"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Couldn't update your vault."
            }
        }
    }

    fun removeWatchEntry(mediaId: String, title: String) {
        viewModelScope.launch {
            val result = vaultRepository.removeWatchEntry(mediaId)
            result.onSuccess {
                _snackbarMessage.value = "Removed $title from your vault"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Couldn't remove title."
            }
        }
    }

    fun submitReview(
        media: MediaItem,
        rating: Int,
        headline: String,
        body: String,
        containsSpoilers: Boolean,
        onComplete: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _detailState.update { it.copy(isSubmittingReview = true) }
            val result = vaultRepository.submitReview(
                media = media,
                rating = rating,
                headline = headline,
                body = body,
                containsSpoilers = containsSpoilers,
            )
            if (result.isSuccess) {
                vaultRepository.upsertWatchEntry(media, WatchStatus.WATCHED, rating)
                _snackbarMessage.value = "Review published for ${media.title}"
                onComplete()
            } else {
                _snackbarMessage.value = result.exceptionOrNull()?.localizedMessage ?: "Failed to publish review."
            }
            _detailState.update { it.copy(isSubmittingReview = false) }
        }
    }

    fun deleteReview(reviewId: String) {
        viewModelScope.launch {
            val result = vaultRepository.deleteReview(reviewId)
            result.onSuccess {
                _snackbarMessage.value = "Review deleted"
            }.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Failed to delete review."
            }
        }
    }

    fun toggleFavoriteGenre(genre: String) {
        viewModelScope.launch {
            val current = userProfile.value?.favoriteGenres.orEmpty()
            val updated = if (genre in current) current - genre else (current + genre).take(10)
            val result = vaultRepository.updateFavoriteGenres(updated)
            result.onFailure { err ->
                _snackbarMessage.value = err.localizedMessage ?: "Couldn't update favorite genres."
            }
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            vaultRepository.updateDisplayName(name)
                .onSuccess { _snackbarMessage.value = "Display name updated" }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            themeRepository.setThemeMode(mode)
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        detailReviewsJob?.cancel()
    }

    private companion object {
        const val TAG = "CineVaultVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
