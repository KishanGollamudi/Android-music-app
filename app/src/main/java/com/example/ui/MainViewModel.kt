package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MehfilApplication
import com.example.data.local.AppSettings
import com.example.data.model.AlbumSummary
import com.example.data.model.ArtistSummary
import com.example.data.model.DetailData
import com.example.data.model.DetailType
import com.example.data.model.HomeData
import com.example.data.model.LyricsData
import com.example.data.model.PlaylistSummary
import com.example.data.model.SearchResults
import com.example.data.model.Track
import com.example.data.model.UserSession
import com.example.player.PlaybackUiState
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.SongPalette
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object Checking : AuthUiState
    data class Unauthenticated(
        val isLoading: Boolean = false,
        val error: String? = null
    ) : AuthUiState

    data class Authenticated(val session: UserSession) : AuthUiState
}

sealed interface UiContentState<out T> {
    data object Loading : UiContentState<Nothing>
    data class Success<T>(val data: T) : UiContentState<T>
    data class Error(val message: String) : UiContentState<Nothing>
}

data class LyricsUiState(
    val trackId: String? = null,
    val isLoading: Boolean = false,
    val data: LyricsData = LyricsData(),
    val error: String? = null
)

@OptIn(FlowPreview::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as MehfilApplication).container
    private val repository = container.repository
    val playerController = container.playerController
    private val colorEngine = container.dynamicColorEngine

    val playbackState: StateFlow<PlaybackUiState> = playerController.state

    private val _songPalette = MutableStateFlow(SongPalette.NeutralFallback)
    val songPalette: StateFlow<SongPalette> = _songPalette.asStateFlow()

    private val _authState = MutableStateFlow<AuthUiState>(AuthUiState.Checking)
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _homeState = MutableStateFlow<UiContentState<HomeData>>(UiContentState.Loading)
    val homeState: StateFlow<UiContentState<HomeData>> = _homeState.asStateFlow()

    private val _selectedHomeMood = MutableStateFlow("All")
    val selectedHomeMood: StateFlow<String> = _selectedHomeMood.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchState = MutableStateFlow<UiContentState<SearchResults>?>(null)
    val searchState: StateFlow<UiContentState<SearchResults>?> = _searchState.asStateFlow()

    private val _selectedRadioTag = MutableStateFlow("All")
    val selectedRadioTag: StateFlow<String> = _selectedRadioTag.asStateFlow()

    private val _liveRadioState = MutableStateFlow<UiContentState<List<Track>>>(UiContentState.Loading)
    val liveRadioState: StateFlow<UiContentState<List<Track>>> = _liveRadioState.asStateFlow()

    private val _detailState = MutableStateFlow<UiContentState<DetailData>>(UiContentState.Loading)
    val detailState: StateFlow<UiContentState<DetailData>> = _detailState.asStateFlow()

    private val _lyricsState = MutableStateFlow(LyricsUiState())
    val lyricsState: StateFlow<LyricsUiState> = _lyricsState.asStateFlow()

    private val _snackMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackMessage: SharedFlow<String> = _snackMessage.asSharedFlow()

    val likedSongs: StateFlow<List<Track>> = repository.likedSongsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val likedSongIds: StateFlow<Set<String>> = repository.likedSongIdsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val playlists: StateFlow<List<PlaylistSummary>> = repository.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedAlbums: StateFlow<List<AlbumSummary>> = repository.savedAlbumsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedArtists: StateFlow<List<ArtistSummary>> = repository.savedArtistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = repository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    init {
        observeArtworkForDynamicPalette()
        observeSessionBoot()
        observeSessionExpiry()
        observeDebouncedSearch()
        observeTrackForLyrics()
        viewModelScope.launch {
            playerController.playbackErrors.collect { msg ->
                _snackMessage.tryEmit(msg)
            }
        }
    }

    private fun observeArtworkForDynamicPalette() {
        viewModelScope.launch {
            combine(
                playbackState.map { it.currentTrack?.artworkUrl }.distinctUntilChanged(),
                settings.map { it.accentPreset }.distinctUntilChanged()
            ) { artUrl, preset ->
                artUrl to preset
            }.collectLatest { (artUrl, preset) ->
                _songPalette.value = colorEngine.extractPalette(
                    artworkUrl = artUrl,
                    fallbackPreset = preset,
                    baseUrl = settings.value.serverBaseUrl
                )
            }
        }
    }

    private fun observeSessionBoot() {
        viewModelScope.launch {
            val session = repository.sessionFlow.first()
            if (session.isAuthenticated) {
                val stillValid = repository.verifyActiveSession()
                if (stillValid) {
                    _authState.value = AuthUiState.Authenticated(session)
                    bootstrapAuthenticatedData()
                } else {
                    repository.logout()
                    _authState.value = AuthUiState.Unauthenticated(
                        error = "Session expired. Please sign in again."
                    )
                }
            } else {
                _authState.value = AuthUiState.Unauthenticated()
            }
        }
    }

    private fun observeSessionExpiry() {
        viewModelScope.launch {
            repository.sessionExpiredFlow.collect {
                if (_authState.value is AuthUiState.Authenticated) {
                    repository.logout()
                    _authState.value = AuthUiState.Unauthenticated(
                        error = "Your session expired. Please sign in again."
                    )
                }
            }
        }
    }

    private fun observeDebouncedSearch() {
        viewModelScope.launch {
            _searchQuery
                .debounce(380L)
                .distinctUntilChanged()
                .collectLatest { query ->
                    val trimmed = query.trim()
                    if (trimmed.isEmpty()) {
                        _searchState.value = null
                    } else {
                        performSearch(trimmed)
                    }
                }
        }
    }

    private fun observeTrackForLyrics() {
        viewModelScope.launch {
            playbackState
                .map { it.currentTrack }
                .distinctUntilChanged { old, new -> old?.id == new?.id }
                .collectLatest { track ->
                    if (track == null || track.isLiveRadio) {
                        _lyricsState.value = LyricsUiState()
                    } else {
                        loadLyricsForTrack(track)
                    }
                }
        }
    }

    fun login(
        username: String,
        password: String,
        isRegister: Boolean,
        customServerUrl: String?
    ) {
        if (username.isBlank() || password.isBlank()) {
            _authState.value = AuthUiState.Unauthenticated(
                error = "Please enter your username and password."
            )
            return
        }
        viewModelScope.launch {
            _authState.value = AuthUiState.Unauthenticated(isLoading = true)
            repository.login(username, password, isRegister, customServerUrl)
                .onSuccess { session ->
                    _authState.value = AuthUiState.Authenticated(session)
                    bootstrapAuthenticatedData()
                }
                .onFailure { err ->
                    _authState.value = AuthUiState.Unauthenticated(
                        isLoading = false,
                        error = err.message ?: "Unable to sign in."
                    )
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            playerController.stopAndClear()
            repository.logout()
            _authState.value = AuthUiState.Unauthenticated()
        }
    }

    private fun bootstrapAuthenticatedData() {
        loadHome()
        loadLiveRadio(_selectedRadioTag.value)
        viewModelScope.launch {
            repository.syncAllWithBackend()
        }
    }

    fun loadHome() {
        viewModelScope.launch {
            _homeState.value = UiContentState.Loading
            repository.fetchHome()
                .onSuccess { _homeState.value = UiContentState.Success(it) }
                .onFailure { err ->
                    _homeState.value = UiContentState.Error(
                        err.message ?: "Failed to load Mehfil home"
                    )
                }
        }
    }

    fun selectHomeMood(mood: String) {
        _selectedHomeMood.value = mood
        if (mood == "All") return
        launchMoodRadio(mood)
    }

    fun launchMoodRadio(moodTag: String) {
        viewModelScope.launch {
            _snackMessage.tryEmit("Starting $moodTag Radio…")
            repository.fetchMoodRadio(moodTag)
                .onSuccess { tracks ->
                    if (tracks.isNotEmpty()) {
                        playerController.playQueue(
                            tracks = tracks,
                            startIndex = 0,
                            radioSourceTitle = "$moodTag Radio"
                        )
                    } else {
                        _snackMessage.tryEmit("No tracks found for $moodTag right now")
                    }
                }
                .onFailure {
                    _snackMessage.tryEmit("Could not start $moodTag Radio")
                }
        }
    }

    fun startSongRadio(track: Track) {
        viewModelScope.launch {
            _snackMessage.tryEmit("Building radio from ${track.title}…")
            repository.fetchRadioForSong(track.id)
                .onSuccess { tracks ->
                    val queue = if (tracks.any { it.id == track.id }) tracks else listOf(track) + tracks
                    playerController.playQueue(
                        tracks = queue,
                        startIndex = 0,
                        radioSourceTitle = "${track.title} Radio"
                    )
                }
                .onFailure {
                    playerController.playTrack(track)
                }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearchNow() {
        val q = _searchQuery.value.trim()
        if (q.isNotEmpty()) {
            viewModelScope.launch { performSearch(q) }
        }
    }

    private suspend fun performSearch(query: String) {
        _searchState.value = UiContentState.Loading
        repository.search(query)
            .onSuccess { _searchState.value = UiContentState.Success(it) }
            .onFailure { err ->
                _searchState.value = UiContentState.Error(err.message ?: "Search failed")
            }
    }

    fun loadLiveRadio(tag: String) {
        _selectedRadioTag.value = tag
        viewModelScope.launch {
            _liveRadioState.value = UiContentState.Loading
            repository.fetchLiveRadio(tag)
                .onSuccess { _liveRadioState.value = UiContentState.Success(it) }
                .onFailure { err ->
                    _liveRadioState.value = UiContentState.Error(
                        err.message ?: "Could not load live stations"
                    )
                }
        }
    }

    fun loadDetail(id: String, type: DetailType) {
        viewModelScope.launch {
            _detailState.value = UiContentState.Loading
            repository.fetchDetail(id, type)
                .onSuccess { _detailState.value = UiContentState.Success(it) }
                .onFailure { err ->
                    _detailState.value = UiContentState.Error(
                        err.message ?: "Unable to load details"
                    )
                }
        }
    }

    fun loadLyricsForTrack(track: Track) {
        viewModelScope.launch {
            _lyricsState.value = LyricsUiState(trackId = track.id, isLoading = true)
            repository.fetchLyrics(track)
                .onSuccess { data ->
                    _lyricsState.value = LyricsUiState(
                        trackId = track.id,
                        isLoading = false,
                        data = data
                    )
                }
                .onFailure { err ->
                    _lyricsState.value = LyricsUiState(
                        trackId = track.id,
                        isLoading = false,
                        error = err.message ?: "Lyrics not available"
                    )
                }
        }
    }

    fun toggleLike(track: Track) {
        viewModelScope.launch {
            val liked = repository.toggleLike(track)
            _snackMessage.tryEmit(
                if (liked) "Saved \"${track.title}\" to Liked Songs"
                else "Removed \"${track.title}\" from Liked Songs"
            )
        }
    }

    fun createPlaylist(name: String, trackToAdd: Track? = null) {
        viewModelScope.launch {
            val pl = repository.createPlaylist(name)
            if (trackToAdd != null) {
                repository.addSongToPlaylist(pl.id, trackToAdd)
                _snackMessage.tryEmit("Added to \"$name\"")
            } else {
                _snackMessage.tryEmit("Created playlist \"$name\"")
            }
        }
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, track)
            val plName = playlists.value.find { it.id == playlistId }?.name ?: "Playlist"
            _snackMessage.tryEmit("Added \"${track.title}\" to $plName")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, songId: String) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
            _snackMessage.tryEmit("Removed song from playlist")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _snackMessage.tryEmit("Playlist deleted")
        }
    }

    fun toggleSaveAlbum(album: AlbumSummary, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSaveAlbum(album, currentlySaved)
            _snackMessage.tryEmit(
                if (!currentlySaved) "Saved album to Library"
                else "Removed album from Library"
            )
        }
    }

    fun toggleSaveArtist(artist: ArtistSummary, currentlySaved: Boolean) {
        viewModelScope.launch {
            repository.toggleSaveArtist(artist, currentlySaved)
            _snackMessage.tryEmit(
                if (!currentlySaved) "Following ${artist.name}"
                else "Unfollowed ${artist.name}"
            )
        }
    }

    fun observeIsAlbumSaved(id: String) = repository.observeIsAlbumSaved(id)
    fun observeIsArtistSaved(id: String) = repository.observeIsArtistSaved(id)

    fun updateSettings(
        highQuality: Boolean,
        cellular: Boolean,
        baseUrl: String,
        accentPreset: AccentPreset
    ) {
        viewModelScope.launch {
            container.sessionStore.updateSettings(highQuality, cellular, baseUrl, accentPreset)
            container.authInterceptor.cachedBaseUrl = baseUrl.trim()
            _snackMessage.tryEmit("Settings saved")
        }
    }

    fun updateAccentPreset(preset: AccentPreset) {
        viewModelScope.launch {
            container.sessionStore.updateAccentPreset(preset)
        }
    }
}
