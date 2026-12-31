package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.NaadaApplication
import com.example.data.model.AddToPlaylistResult
import com.example.data.model.DetailCollection
import com.example.data.model.DisplayViewMode
import com.example.data.model.HomeShelf
import com.example.data.model.ListeningStats
import com.example.data.model.LocalProfile
import com.example.data.model.MediaCardItem
import com.example.data.model.MediaItemType
import com.example.data.model.NavTab
import com.example.data.model.PlaybackState
import com.example.data.model.PlaybackUiEvent
import com.example.data.model.ReleaseInfo
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.data.model.UpdateCheckState
import com.example.data.model.UserPlaylist
import com.example.data.model.UserSession
import com.example.data.remote.NaadaApiException
import com.example.player.AudioCacheManager
import com.example.player.StreamMatchValidator
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SongPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.withContext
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
    private val updateChecker = container.updateChecker
    private val audioCacheManager = container.audioCacheManager
    val playbackController = container.playbackController
    private val colorEngine = container.dynamicColorEngine

    val playbackState: StateFlow<PlaybackState> = playbackController.state
    val playbackEvents: SharedFlow<PlaybackUiEvent> = playbackController.events

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    val session: StateFlow<UserSession> = repository.sessionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSession())

    val localProfile: StateFlow<LocalProfile> = repository.localProfileFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LocalProfile())

    val listeningStats: StateFlow<ListeningStats> = repository.listeningStatsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ListeningStats())

    val audioCacheCapMb: StateFlow<Int> = repository.audioCacheCapMbFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 512)

    val pinnedTrackIds: StateFlow<Set<String>> = repository.pinnedTrackIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val trendingLanguage: StateFlow<String> = repository.trendingLanguageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "All")

    val activeTheme: StateFlow<AccentPreset> = repository.themeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AccentPreset.DYNAMIC)

    val viewMode: StateFlow<DisplayViewMode> = repository.viewModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DisplayViewMode.LIST)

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

    private val _showOnboarding = MutableStateFlow(false)
    val showOnboarding: StateFlow<Boolean> = _showOnboarding.asStateFlow()

    private val _audioCacheSizeMb = MutableStateFlow(0f)
    val audioCacheSizeMb: StateFlow<Float> = _audioCacheSizeMb.asStateFlow()

    private val _audioCacheSizeLabel = MutableStateFlow("0 B")
    val audioCacheSizeLabel: StateFlow<String> = _audioCacheSizeLabel.asStateFlow()

    private val _trendingTracks = MutableStateFlow<List<Track>>(emptyList())
    val trendingTracks: StateFlow<List<Track>> = _trendingTracks.asStateFlow()

    private val _trendingLoading = MutableStateFlow(false)
    val trendingLoading: StateFlow<Boolean> = _trendingLoading.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val trendingLanguageCache = mutableMapOf<String, List<Track>>()
    private var trendingJob: Job? = null

    private val _updateState = MutableStateFlow<UpdateCheckState>(UpdateCheckState.Idle)
    val updateState: StateFlow<UpdateCheckState> = _updateState.asStateFlow()

    private val _updateBannerDismissed = MutableStateFlow(false)
    val updateBannerDismissed: StateFlow<Boolean> = _updateBannerDismissed.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow<ReleaseInfo?>(null)
    val showUpdateDialog: StateFlow<ReleaseInfo?> = _showUpdateDialog.asStateFlow()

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

    private val _showRecentlyPlayed = MutableStateFlow(false)
    val showRecentlyPlayed: StateFlow<Boolean> = _showRecentlyPlayed.asStateFlow()

    private val _discoverFocusSignal = MutableStateFlow(0)
    val discoverFocusSignal: StateFlow<Int> = _discoverFocusSignal.asStateFlow()

    private val _selectedGenre = MutableStateFlow<String?>(null)
    val selectedGenre: StateFlow<String?> = _selectedGenre.asStateFlow()

    private var searchJob: Job? = null
    private var homeJob: Job? = null
    private var lastExecutedQuery: String = ""

    init {
        observeUnauthorizedEvents()
        bootstrap()
        observeDynamicPalette()
        observeSearchQuery()
        observeSearchSuggestions()
    }

    private fun observeUnauthorizedEvents() {
        viewModelScope.launch {
            repository.unauthorizedEvents.collect {
                // Keep local profile & curated starter home accessible — never force cloud login.
                _homeError.value = null
                _homeLoading.value = false
                _isSyncingHome.value = false
                if (_homeShelves.value.isEmpty()) {
                    _showStarterFallback.value = true
                }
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

            // Read local onboarding profile and prune any legacy duplicate/oversized history rows.
            val profile = repository.getLocalProfile()
            _showOnboarding.value = !profile.onboarded
            launch(Dispatchers.IO) { repository.pruneRecentHistoryOnLaunch() }

            // Immediately hydrate cached Home shelves while backend sync runs.
            val cached = repository.getCachedHomeShelves()
            if (cached.isNotEmpty()) {
                _homeShelves.value = cached
                _homeLoading.value = false
            }

            // Silently check cloud session if any, then load Home feed (falling back cleanly to starter shelves).
            repository.checkSession()
            _showLogin.value = false
            loadHome()

            // Refresh live cache usage and run a silent GitHub Releases update check once per launch.
            refreshAudioCacheSize()
            launch { loadTrendingForLanguage(trendingLanguage.value, forceRefresh = false) }
            launch { checkForUpdates(manual = false) }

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

    fun searchByTag(tag: String, asGenre: Boolean = false) {
        _showRecentlyPlayed.value = false
        val targetQuery = if (asGenre) StreamMatchValidator.formatChipQuery(tag) else tag
        if (asGenre) {
            _selectedGenre.value = tag
        } else {
            _selectedGenre.value = null
        }
        selectTab(NavTab.SEARCH)
        submitSearch(targetQuery, saveToHistory = true)
    }

    fun openDiscoverMoods(initialGenre: String? = null) {
        _showRecentlyPlayed.value = false
        _selectedGenre.value = initialGenre
        if (initialGenre == null) {
            // Clear query so the Moods & Genres browser is front and center.
            _searchQuery.value = ""
            lastExecutedQuery = ""
            searchJob?.cancel()
            _searchResults.value = SearchResults()
            _searchSuggestions.value = emptyList()
            _searchError.value = null
            _isSearching.value = false
        }
        _discoverFocusSignal.value = _discoverFocusSignal.value + 1
        selectTab(NavTab.SEARCH)
        if (!initialGenre.isNullOrBlank()) {
            submitSearch(StreamMatchValidator.formatChipQuery(initialGenre), saveToHistory = true)
        }
    }

    fun selectGenre(genre: String?) {
        _selectedGenre.value = genre
        if (genre.isNullOrBlank()) {
            _searchQuery.value = ""
            lastExecutedQuery = ""
            searchJob?.cancel()
            _searchResults.value = SearchResults()
            _searchSuggestions.value = emptyList()
            _searchError.value = null
            _isSearching.value = false
            _discoverFocusSignal.value = _discoverFocusSignal.value + 1
        } else {
            submitSearch(StreamMatchValidator.formatChipQuery(genre), saveToHistory = true)
        }
    }

    fun selectTrendingLanguage(language: String) {
        val cleaned = language.trim().ifBlank { "All" }
        viewModelScope.launch { repository.setTrendingLanguage(cleaned) }
        loadTrendingForLanguage(cleaned, forceRefresh = false)
    }

    private fun loadTrendingForLanguage(language: String, forceRefresh: Boolean) {
        val key = language.trim().ifBlank { "All" }
        val cached = trendingLanguageCache[key]
        if (!forceRefresh && !cached.isNullOrEmpty()) {
            _trendingTracks.value = cached
            _trendingLoading.value = false
            return
        }
        trendingJob?.cancel()
        trendingJob = viewModelScope.launch {
            _trendingLoading.value = true
            val query = if (key.equals("All", ignoreCase = true)) {
                "Trending hit songs"
            } else {
                StreamMatchValidator.formatChipQuery(key)
            }
            repository.search(query, saveToHistory = false)
                .onSuccess { res ->
                    val filtered = res.tracks
                        .filterNot { StreamMatchValidator.isNonMusicUpload(it.title, it.artist, it.durationMs) }
                        .ifEmpty { res.tracks }
                        .sortedByDescending {
                            StreamMatchValidator.musicQualityScore(it.title, it.artist, it.durationMs)
                        }
                        .take(10)
                    if (filtered.isNotEmpty()) {
                        trendingLanguageCache[key] = filtered
                        _trendingTracks.value = filtered
                    }
                }
            _trendingLoading.value = false
        }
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
                    if (_homeShelves.value.isEmpty()) {
                        _showStarterFallback.value = true
                    }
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
                        searchJob = launch { executeSearch(trimmed, saveToHistory = false) }
                    }
                }
        }
    }

    @OptIn(FlowPreview::class)
    private fun observeSearchSuggestions() {
        viewModelScope.launch {
            _searchQuery
                .map { it.trim() }
                .debounce(180L)
                .distinctUntilChanged()
                .collect { trimmed ->
                    if (trimmed.length < 2) {
                        _searchSuggestions.value = emptyList()
                        return@collect
                    }
                    val pool = linkedSetOf<String>()
                    recentSearches.value.forEach { if (it.contains(trimmed, ignoreCase = true)) pool.add(it) }
                    val localTracks = likedTracks.value + recentTracks.value +
                        userPlaylists.value.flatMap { it.tracks } +
                        _homeShelves.value.flatMap { shelf -> shelf.items.mapNotNull { it.track } }
                    localTracks.forEach { tr ->
                        if (tr.title.contains(trimmed, ignoreCase = true)) pool.add(tr.title)
                        if (tr.artist.contains(trimmed, ignoreCase = true)) pool.add(tr.artist)
                    }
                    pool.add("$trimmed songs")
                    pool.add("$trimmed album")
                    pool.add("$trimmed hit songs")
                    _searchSuggestions.value = pool
                        .filterNot { it.equals(trimmed, ignoreCase = true) }
                        .take(5)
                }
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
        if (newQuery.isBlank()) {
            lastExecutedQuery = ""
            searchJob?.cancel()
            _searchResults.value = SearchResults()
            _searchSuggestions.value = emptyList()
            _searchError.value = null
            _isSearching.value = false
            _selectedGenre.value = null
        }
    }

    fun submitSearch(query: String, saveToHistory: Boolean = true) {
        _searchQuery.value = query
        _searchSuggestions.value = emptyList()
        val trimmed = query.trim()
        searchJob?.cancel()
        if (trimmed.isBlank()) {
            lastExecutedQuery = ""
            return
        }
        lastExecutedQuery = trimmed
        searchJob = viewModelScope.launch { executeSearch(trimmed, saveToHistory = saveToHistory) }
    }

    fun recordActiveSearchIfNeeded() {
        val trimmed = _searchQuery.value.trim()
        if (trimmed.isNotBlank()) {
            viewModelScope.launch { repository.recordRecentSearch(trimmed) }
        }
    }

    private suspend fun executeSearch(query: String, saveToHistory: Boolean) {
        _isSearching.value = true
        _searchError.value = null
        repository.search(query, saveToHistory = saveToHistory)
            .onSuccess { results ->
                // Stable sort places JioSaavn Native tracks first while preserving relevance order.
                val sortedTracks = results.tracks
                    .sortedByDescending {
                        (if (it.isNativeStream) 1000 else 0) +
                            StreamMatchValidator.musicQualityScore(it.title, it.artist, it.durationMs)
                    }
                _searchResults.value = results.copy(tracks = sortedTracks)
                playbackController.prefetchTopSearchResults(sortedTracks, limit = 3)
            }
            .onFailure { error ->
                val rawMessage = error.message.orEmpty()
                val isAuthError = (error is NaadaApiException && error.statusCode == 401) ||
                    rawMessage.contains("session expired", ignoreCase = true) ||
                    rawMessage.contains("please sign in", ignoreCase = true)
                _searchError.value = if (isAuthError || rawMessage.isBlank()) {
                    "Couldn't load search results right now. Please try again."
                } else {
                    rawMessage
                }
            }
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

    /**
     * Ensures the Albums or Artists search tabs trigger a fresh NewPipe/fallback lookup if
     * the user opens them while the current query's list is still empty.
     */
    fun ensureSearchTabPopulated(tab: String) {
        val currentQuery = _searchQuery.value.trim()
        if (currentQuery.isBlank() || _isSearching.value) return
        val current = _searchResults.value
        when (tab) {
            "Albums" -> if (current.albums.isEmpty()) {
                viewModelScope.launch {
                    _isSearching.value = true
                    val albums = repository.searchAlbums(currentQuery)
                    if (_searchQuery.value.trim().equals(currentQuery, ignoreCase = true) && albums.isNotEmpty()) {
                        _searchResults.value = _searchResults.value.copy(albums = albums)
                    }
                    _isSearching.value = false
                }
            }
            "Artists" -> if (current.artists.isEmpty()) {
                viewModelScope.launch {
                    _isSearching.value = true
                    val artists = repository.searchArtists(currentQuery)
                    if (_searchQuery.value.trim().equals(currentQuery, ignoreCase = true) && artists.isNotEmpty()) {
                        _searchResults.value = _searchResults.value.copy(artists = artists)
                    }
                    _isSearching.value = false
                }
            }
        }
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
                        MediaItemType.ALBUM -> repository.fetchAlbum(
                            id = item.id,
                            fallbackTitle = item.title,
                            fallbackArtworkUrl = item.artworkUrl
                        )
                        MediaItemType.PLAYLIST -> repository.fetchPlaylist(
                            id = item.id,
                            fallbackTitle = item.title,
                            fallbackArtworkUrl = item.artworkUrl
                        )
                        MediaItemType.ARTIST -> repository.fetchArtist(
                            id = item.id,
                            fallbackName = item.title,
                            fallbackArtworkUrl = item.artworkUrl
                        )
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

    fun setViewMode(mode: DisplayViewMode) {
        viewModelScope.launch { repository.setViewMode(mode) }
    }

    fun toggleViewMode() {
        val next = if (viewMode.value == DisplayViewMode.LIST) DisplayViewMode.GRID else DisplayViewMode.LIST
        setViewMode(next)
    }

    fun setRecentlyPlayedVisible(visible: Boolean) {
        _showRecentlyPlayed.value = visible
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            repository.clearLocalCache()
            val freedBytes = audioCacheManager.clearNonPinnedCache(pinnedTrackIds.value)
            refreshAudioCacheSize()
            val freedLabel = AudioCacheManager.formatCacheSizeLabel(freedBytes)
            val offlineSuffix = if (pinnedTrackIds.value.isNotEmpty()) " (offline songs kept)" else ""
            _toastMessage.tryEmit("Cleared $freedLabel cached audio$offlineSuffix")
        }
    }

    fun completeOnboarding(displayName: String, favoriteGenres: List<String>) {
        viewModelScope.launch {
            val cleanedName = displayName.trim().ifBlank { "Listener" }
            repository.saveLocalProfile(
                displayName = cleanedName,
                favoriteGenres = favoriteGenres,
                onboarded = true
            )
            _showOnboarding.value = false
            _toastMessage.tryEmit("Welcome, $cleanedName!")
        }
    }

    fun skipOnboarding() {
        viewModelScope.launch {
            repository.saveLocalProfile(
                displayName = "",
                favoriteGenres = emptyList(),
                onboarded = true
            )
            _showOnboarding.value = false
        }
    }

    fun updateLocalProfile(displayName: String, favoriteGenres: List<String>) {
        viewModelScope.launch {
            repository.saveLocalProfile(
                displayName = displayName.trim(),
                favoriteGenres = favoriteGenres,
                onboarded = true
            )
            _toastMessage.tryEmit("Profile updated")
        }
    }

    fun setAudioCacheCapMb(capMb: Int) {
        viewModelScope.launch {
            repository.setAudioCacheCapMb(capMb)
            audioCacheManager.setMaxCacheSizeMb(capMb)
            refreshAudioCacheSize()
            _toastMessage.tryEmit(
                if (capMb >= 1024) "Offline cache limit set to ${capMb / 1024} GB"
                else "Offline cache limit set to $capMb MB"
            )
        }
    }

    fun refreshAudioCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val nonPinnedBytes = audioCacheManager.getNonPinnedCacheSizeBytes(pinnedTrackIds.value)
            _audioCacheSizeMb.value = nonPinnedBytes / (1024f * 1024f)
            _audioCacheSizeLabel.value = AudioCacheManager.formatCacheSizeLabel(nonPinnedBytes)
        }
    }

    fun toggleOfflinePin(track: Track) {
        val alreadyPinned = track.id in pinnedTrackIds.value
        viewModelScope.launch {
            if (alreadyPinned) {
                playbackController.removeOfflineTrack(track.id)
                refreshAudioCacheSize()
                _toastMessage.tryEmit("Removed offline copy of ${track.title}")
            } else {
                _toastMessage.tryEmit("Saving ${track.title} for offline…")
                playbackController.pinTrackForOffline(track)
                    .onSuccess {
                        refreshAudioCacheSize()
                        _toastMessage.tryEmit("Saved \"${track.title}\" for offline")
                    }
                    .onFailure { err ->
                        _toastMessage.tryEmit(err.message ?: "Could not save offline copy")
                    }
            }
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        repository.exportBackupJson()
    }

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            repository.importBackupJson(rawJson)
                .onSuccess { payload ->
                    val plCount = payload.playlists.size
                    val likeCount = payload.likedTracks.size
                    val plWord = if (plCount == 1) "playlist" else "playlists"
                    val likeWord = if (likeCount == 1) "liked song" else "liked songs"
                    _toastMessage.tryEmit("Restored $plCount $plWord & $likeCount $likeWord")
                }
                .onFailure { err ->
                    _toastMessage.tryEmit(err.message ?: "Invalid backup file")
                }
        }
    }

    fun checkForUpdates(manual: Boolean) {
        if (_updateState.value is UpdateCheckState.Checking) return
        viewModelScope.launch {
            if (manual) {
                _updateState.value = UpdateCheckState.Checking
            }
            val currentVersion = BuildConfig.VERSION_NAME
            updateChecker.fetchLatestRelease(currentVersion)
                .onSuccess { release ->
                    if (release != null) {
                        _updateState.value = UpdateCheckState.Available(release)
                        _updateBannerDismissed.value = false
                        if (manual) {
                            _showUpdateDialog.value = release
                        }
                    } else {
                        _updateState.value = UpdateCheckState.UpToDate(currentVersion)
                        if (manual) {
                            _toastMessage.tryEmit("You're on the latest version (v$currentVersion)")
                        }
                    }
                }
                .onFailure { err ->
                    val message = err.message ?: "Could not check for updates"
                    if (manual) {
                        _updateState.value = UpdateCheckState.Error(message)
                        _toastMessage.tryEmit(message)
                    } else {
                        _updateState.value = UpdateCheckState.Idle
                    }
                }
        }
    }

    fun dismissUpdateBanner() {
        _updateBannerDismissed.value = true
    }

    fun openUpdateDialog(release: ReleaseInfo) {
        _showUpdateDialog.value = release
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = null
    }

    fun showToast(message: String) {
        _toastMessage.tryEmit(message)
    }

    fun setNowPlayingVisible(visible: Boolean) {
        _showNowPlaying.value = visible
    }

    fun setSettingsVisible(visible: Boolean) {
        _showSettings.value = visible
        if (visible) {
            refreshAudioCacheSize()
        }
    }
}
