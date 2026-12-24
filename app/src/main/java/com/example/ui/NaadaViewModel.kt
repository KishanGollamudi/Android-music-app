package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.NaadaApplication
import com.example.data.model.AddToPlaylistResult
import com.example.data.model.DetailCollection
import com.example.data.model.HomeShelf
import com.example.data.model.MediaCardItem
import com.example.data.model.MediaItemType
import com.example.data.model.NavTab
import com.example.data.model.PlaybackState
import com.example.data.model.PlaybackUiEvent
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.data.model.UserPlaylist
import com.example.data.model.UserSession
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SongPalette
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class NaadaViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as NaadaApplication).container
    private val repository = container.repository
    val playbackController = container.playbackController
    private val colorEngine = container.dynamicColorEngine

    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val playbackEvents: SharedFlow<PlaybackUiEvent> = playbackController.events

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val session: StateFlow<UserSession> = repository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSession())

    val activeTheme: StateFlow<AccentPreset> = repository.themeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccentPreset.IRIS)

    val recentSearches: StateFlow<List<String>> = repository.recentSearchesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentTracks: StateFlow<List<Track>> = repository.recentTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedTracks: StateFlow<List<Track>> = repository.likedTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedIds: StateFlow<Set<String>> = likedTracks
        .map { list -> list.mapTo(hashSetOf()) { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val userPlaylists: StateFlow<List<UserPlaylist>> = repository.userPlaylistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _playlistTargetTrack = MutableStateFlow<Track?>(null)
    val playlistTargetTrack: StateFlow<Track?> = _playlistTargetTrack.asStateFlow()

    private val _songPalette = MutableStateFlow(SongPalette.NeutralFallback)
    val songPalette: StateFlow<SongPalette> = _songPalette.asStateFlow()

    private val _showSplash = MutableStateFlow(true)
    val showSplash: StateFlow<Boolean> = _showSplash.asStateFlow()

    private val _isWakingServer = MutableStateFlow(false)
    val isWakingServer: StateFlow<Boolean> = _isWakingServer.asStateFlow()

    private val _showLogin = MutableStateFlow(false)
    val showLogin: StateFlow<Boolean> = _showLogin.asStateFlow()

    private val _loginLoading = MutableStateFlow(false)
    val loginLoading: StateFlow<Boolean> = _loginLoading.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _activeTab = MutableStateFlow(NavTab.HOME)
    val activeTab: StateFlow<NavTab> = _activeTab.asStateFlow()

    private val _homeShelves = MutableStateFlow<List<HomeShelf>>(emptyList())
    val homeShelves: StateFlow<List<HomeShelf>> = _homeShelves.asStateFlow()

    private val _homeLoading = MutableStateFlow(true)
    val homeLoading: StateFlow<Boolean> = _homeLoading.asStateFlow()

    private val _isSyncingHome = MutableStateFlow(false)
    val isSyncingHome: StateFlow<Boolean> = _isSyncingHome.asStateFlow()

    private val _showStarterFallback = MutableStateFlow(false)
    val showStarterFallback: StateFlow<Boolean> = _showStarterFallback.asStateFlow()

    private val _homeError = MutableStateFlow<String?>(null)
    val homeError: StateFlow<String?> = _homeError.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow(SearchResults())
    val searchResults: StateFlow<SearchResults> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _nativeOnlyFilter = MutableStateFlow(false)
    val nativeOnlyFilter: StateFlow<Boolean> = _nativeOnlyFilter.asStateFlow()

    private val _detailCollection = MutableStateFlow<DetailCollection?>(null)
    val detailCollection: StateFlow<DetailCollection?> = _detailCollection.asStateFlow()

    private val _detailLoading = MutableStateFlow(false)
    val detailLoading: StateFlow<Boolean> = _detailLoading.asStateFlow()

    private val _detailError = MutableStateFlow<String?>(null)
    val detailError: StateFlow<String?> = _detailError.asStateFlow()

    private val _showNowPlaying = MutableStateFlow(false)
    val showNowPlaying: StateFlow<Boolean> = _showNowPlaying.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private var searchJob: Job? = null
    private var homeJob: Job? = null
    private var lastExecutedQuery: String = ""

    init {
        observeUnauthorizedEvents()
        bootstrap()
        observeDynamicPalette()
        observeSearchQuery()
    }

    private fun observeUnauthorizedEvents() {
        viewModelScope.launch {
            repository.unauthorizedEvents.collect {
                homeJob?.cancel()
                _homeError.value = null
                _homeLoading.value = false
                _isSyncingHome.value = false
                _detailError.value = null
                _detailLoading.value = false
                _searchError.value = null
                _isSearching.value = false
                _showSettings.value = false
                _showNowPlaying.value = false
                _homeShelves.value = emptyList()
                _showStarterFallback.value = false
                _showLogin.value = true
            }
        }
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val wakingJob = launch {
                delay(2800L)
                if (_showSplash.value) _isWakingServer.value = true
            }

            // Immediately hydrate cached Home shelves while auth check runs.
            val cached = repository.getCachedHomeShelves()
            if (cached.isNotEmpty()) {
                _homeShelves.value = cached
                _homeLoading.value = false
            }

            // Check session first so logged-out users land straight on LoginScreen without a 401 flash.
            val sessionResult = repository.checkSession()
            val isAuthenticated = sessionResult.getOrNull()?.isAuthenticated == true
            if (isAuthenticated) {
                _showLogin.value = false
                loadHome()
            } else {
                _homeLoading.value = false
                _homeError.value = null
                _homeShelves.value = emptyList()
                _showLogin.value = true
            }

            val elapsed = System.currentTimeMillis() - startMs
            if (elapsed < 1500L) {
                delay(1500L - elapsed)
            }
            wakingJob.cancel()
            _isWakingServer.value = false
            _showSplash.value = false
        }
    }

    private fun observeDynamicPalette() {
        viewModelScope.launch {
            activeTheme.collect { preset ->
                val art = playbackState.value.currentTrack?.artworkUrl
                _songPalette.value = colorEngine.extractPalette(art, preset)
            }
        }
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack?.artworkUrl }
                .collect { art ->
                    _songPalette.value = colorEngine.extractPalette(art, activeTheme.value)
                }
        }
    }

    fun selectTab(tab: NavTab) {
        _detailCollection.value = null
        _detailLoading.value = false
        _detailError.value = null
        if (tab == NavTab.SETTINGS) {
            _activeTab.value = NavTab.SETTINGS
        } else {
            _activeTab.value = tab
        }
    }

    fun searchByTag(tag: String) {
        selectTab(NavTab.SEARCH)
        submitSearch(tag)
    }

    fun loadHome(forceRefresh: Boolean = false) {
        homeJob?.cancel()
        homeJob = viewModelScope.launch {
            _homeError.value = null
            // 1. Render cached feed immediately before hitting the network.
            if (_homeShelves.value.isEmpty()) {
                val cached = repository.getCachedHomeShelves()
                if (cached.isNotEmpty()) {
                    _homeShelves.value = cached
                    _showStarterFallback.value = false
                    _homeLoading.value = false
                }
            }

            val hasVisibleContent = _homeShelves.value.isNotEmpty()
            _homeLoading.value = !hasVisibleContent && !forceRefresh
            _isSyncingHome.value = true

            // 2. If cold start takes >4s with no cache yet, reveal curated starter shelves gracefully.
            val fallbackTimer = launch {
                delay(4000L)
                if (_homeShelves.value.isEmpty()) {
                    _homeLoading.value = false
                    _showStarterFallback.value = true
                }
            }

            // 3. Auto-retry /api/home up to 3 times with exponential backoff (never retrying 401).
            val backoffs = longArrayOf(1500L, 3000L, 6000L)
            var loaded = false
            for (attempt in 0..backoffs.size) {
                val result = repository.fetchHome()
                val shelves = result.getOrNull()
                if (shelves != null && shelves.isNotEmpty()) {
                    _homeShelves.value = shelves
                    _showStarterFallback.value = false
                    _homeLoading.value = false
                    _homeError.value = null
                    repository.cacheHomeShelves(shelves)
                    loaded = true
                    break
                }

                val err = result.exceptionOrNull()
                val status = (err as? com.example.data.remote.NaadaApiException)?.statusCode
                if (status == 401) {
                    fallbackTimer.cancel()
                    _isSyncingHome.value = false
                    _homeLoading.value = false
                    _homeError.value = null
                    _homeShelves.value = emptyList()
                    _showLogin.value = true
                    return@launch
                }

                if (attempt < backoffs.size) {
                    // Show curated fallback immediately after first empty/failed attempt if no cache.
                    if (_homeShelves.value.isEmpty()) {
                        _homeLoading.value = false
                        _showStarterFallback.value = true
                    }
                    delay(backoffs[attempt])
                }
            }

            fallbackTimer.cancel()
            _homeLoading.value = false
            _isSyncingHome.value = false
            if (!loaded && _homeShelves.value.isEmpty()) {
                _showStarterFallback.value = true
            }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchQuery() {
        viewModelScope.launch {
            _searchQuery
                .map { it.trim() }
                .debounce(350L)
                .distinctUntilChanged()
                .collect { trimmed ->
                    if (trimmed.isBlank()) {
                        lastExecutedQuery = ""
                        searchJob?.cancel()
                        _searchResults.value = SearchResults()
                        _searchError.value = null
                        _isSearching.value = false
                    } else if (trimmed != lastExecutedQuery) {
                        lastExecutedQuery = trimmed
                        searchJob?.cancel()
                        searchJob = launch { executeSearch(trimmed) }
                    }
                }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
        if (newQuery.isBlank()) {
            lastExecutedQuery = ""
            searchJob?.cancel()
            _searchResults.value = SearchResults()
            _searchError.value = null
            _isSearching.value = false
        }
    }

    fun submitSearch(query: String) {
        _searchQuery.value = query
        val trimmed = query.trim()
        searchJob?.cancel()
        if (trimmed.isBlank()) {
            lastExecutedQuery = ""
            return
        }
        lastExecutedQuery = trimmed
        searchJob = viewModelScope.launch { executeSearch(trimmed) }
    }

    private suspend fun executeSearch(query: String) {
        _isSearching.value = true
        _searchError.value = null
        repository.search(query)
            .onSuccess { results ->
                // Stable sort places JioSaavn Native tracks first while preserving relevance order.
                _searchResults.value = results.copy(
                    tracks = results.tracks.sortedByDescending { it.isNativeStream }
                )
            }
            .onFailure { _searchError.value = it.message ?: "Search failed. Please try again." }
        _isSearching.value = false
    }

    fun deleteRecentSearch(query: String) {
        viewModelScope.launch { repository.deleteRecentSearch(query) }
    }

    fun toggleNativeOnlyFilter() {
        _nativeOnlyFilter.value = !_nativeOnlyFilter.value
    }

    fun setNativeOnlyFilter(enabled: Boolean) {
        _nativeOnlyFilter.value = enabled
    }

    fun openCard(item: MediaCardItem) {
        when (item.type) {
            MediaItemType.TRACK -> item.track?.let { playTrack(it) }
            MediaItemType.ALBUM, MediaItemType.PLAYLIST, MediaItemType.ARTIST -> {
                viewModelScope.launch {
                    _detailCollection.value = null
                    _detailError.value = null
                    _detailLoading.value = true
                    val result = when (item.type) {
                        MediaItemType.ALBUM -> repository.fetchAlbum(item.id)
                        MediaItemType.PLAYLIST -> repository.fetchPlaylist(item.id)
                        MediaItemType.ARTIST -> repository.fetchArtist(item.id)
                        else -> return@launch
                    }
                    result
                        .onSuccess { _detailCollection.value = it }
                        .onFailure { _detailError.value = it.message ?: "Unable to load details." }
                    _detailLoading.value = false
                }
            }
        }
    }

    fun closeDetail() {
        _detailCollection.value = null
        _detailLoading.value = false
        _detailError.value = null
    }

    fun playTrack(track: Track, queue: List<Track>? = null) {
        playbackController.playTrack(track, queue)
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            val liked = repository.toggleLike(track)
            _toastMessage.tryEmit(if (liked) "Saved to Liked Songs" else "Removed from Liked Songs")
        }
    }

    fun openAddToPlaylist(track: Track) {
        _playlistTargetTrack.value = track
    }

    fun dismissAddToPlaylist() {
        _playlistTargetTrack.value = null
    }

    fun createPlaylist(name: String, description: String = "", addTrackAfter: Track? = null) {
        viewModelScope.launch {
            repository.createPlaylist(name, description)
                .onSuccess { created ->
                    if (addTrackAfter != null) {
                        repository.addTrackToPlaylist(created.id, addTrackAfter)
                        _playlistTargetTrack.value = null
                        _toastMessage.tryEmit("Added to ${created.name}")
                    } else {
                        _toastMessage.tryEmit("Created \"${created.name}\"")
                    }
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(err.message ?: "Could not create playlist")
                }
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String = "") {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, name, description)
                .onSuccess { _toastMessage.tryEmit("Updated \"$name\"") }
                .onFailure { err -> _toastMessage.tryEmit(err.message ?: "Could not rename playlist") }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _toastMessage.tryEmit("Playlist deleted")
        }
    }

    fun addTrackToPlaylist(playlist: UserPlaylist, track: Track) {
        viewModelScope.launch {
            val result = repository.addTrackToPlaylist(playlist.id, track)
            _playlistTargetTrack.value = null
            val message = when (result) {
                AddToPlaylistResult.ADDED -> "Added to ${playlist.name}"
                AddToPlaylistResult.ALREADY_EXISTS -> "Already in ${playlist.name}"
            }
            _toastMessage.tryEmit(message)
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            _toastMessage.tryEmit("Removed from playlist")
        }
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            _loginLoading.value = true
            _loginError.value = null
            repository.login(username, password)
                .onSuccess {
                    _showLogin.value = false
                    loadHome()
                }
                .onFailure { err ->
                    _loginError.value = err.message ?: "Invalid credentials"
                }
            _loginLoading.value = false
        }
    }

    fun dismissLogin() {
        _showLogin.value = false
        _loginError.value = null
    }

    fun signOutOrOpenLogin() {
        viewModelScope.launch {
            if (session.value.isAuthenticated) {
                repository.logout()
                _toastMessage.tryEmit("Signed out")
            }
            _showSettings.value = false
            _showLogin.value = true
        }
    }

    fun setTheme(preset: AccentPreset) {
        viewModelScope.launch { repository.setTheme(preset) }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearLocalCache()
            _toastMessage.tryEmit("Recent cache cleared")
        }
    }

    fun setNowPlayingVisible(visible: Boolean) {
        _showNowPlaying.value = visible
    }

    fun setSettingsVisible(visible: Boolean) {
        _showSettings.value = visible
    }
}
