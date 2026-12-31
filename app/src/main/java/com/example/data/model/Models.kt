package com.example.data.model

import androidx.compose.runtime.Immutable

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String = "",
    val durationMs: Long = 0L,
    val source: String = "jiosaavn",
    val lyrics: String? = null
) {
    /** True when the track is expected to stream natively via ExoPlayer (non-YouTube fallback catalog). */
    val isNativeStream: Boolean
        get() = !id.startsWith("deezer__") &&
            !source.equals("deezer", ignoreCase = true) &&
            !source.equals("youtube", ignoreCase = true)
}

@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String
)

@Immutable
data class UserPlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val createdAt: Long = 0L,
    val tracks: List<Track> = emptyList()
) {
    val coverUrl: String
        get() = tracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
}

enum class AddToPlaylistResult {
    ADDED,
    ALREADY_EXISTS
}

@Immutable
data class MediaCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String,
    val type: MediaItemType,
    val track: Track? = null
)

enum class MediaItemType {
    TRACK,
    ALBUM,
    PLAYLIST,
    ARTIST
}

@Immutable
data class HomeShelf(
    val id: String,
    val title: String,
    val items: List<MediaCardItem>
)

@Immutable
data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val albums: List<MediaCardItem> = emptyList(),
    val artists: List<MediaCardItem> = emptyList(),
    val playlists: List<MediaCardItem> = emptyList()
) {
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
}

@Immutable
data class DetailCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String,
    val type: MediaItemType,
    val tracks: List<Track>
)

@Immutable
data class UserSession(
    val isAuthenticated: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val cookieHeader: String = ""
)

@Immutable
data class LocalProfile(
    val displayName: String = "",
    val favoriteGenres: List<String> = emptyList(),
    val onboarded: Boolean = false
)

@Immutable
data class ListeningStats(
    val tracksPlayed: Int = 0,
    val totalListeningMs: Long = 0L,
    val likedCount: Int = 0,
    val playlistCount: Int = 0
)

enum class SleepTimerOption(val label: String, val durationMs: Long) {
    OFF("Off", 0L),
    MIN_15("15 min", 15L * 60_000L),
    MIN_30("30 min", 30L * 60_000L),
    MIN_45("45 min", 45L * 60_000L),
    MIN_60("60 min", 60L * 60_000L),
    END_OF_TRACK("End of current track", -1L)
}

@Immutable
data class ReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val downloadUrl: String,
    val htmlUrl: String
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class Available(val release: ReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface StreamResolution {
    data class DirectAudio(
        val url: String,
        val matchedTitle: String? = null,
        val matchedArtist: String? = null,
        val matchedDurationMs: Long? = null
    ) : StreamResolution
    data class YouTube(val videoId: String) : StreamResolution
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

enum class ActiveEngine {
    NONE,
    EXOPLAYER,
    YOUTUBE
}

@Immutable
data class PlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isReconnecting: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val activeEngine: ActiveEngine = ActiveEngine.NONE,
    val activeStreamSource: String = "NONE",
    val activeYouTubeVideoId: String? = null,
    val lyrics: String? = null,
    val syncedLyrics: List<LyricLine> = emptyList(),
    val isInstrumentalLyrics: Boolean = false,
    val isLoadingLyrics: Boolean = false,
    val lyricsError: String? = null,
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepTimerRemainingMs: Long = 0L,
    val errorMessage: String? = null
)

sealed interface PlaybackUiEvent {
    data class Message(val text: String) : PlaybackUiEvent
}

enum class NavTab {
    HOME,
    SEARCH,
    LIBRARY,
    SETTINGS
}

enum class DisplayViewMode {
    LIST,
    GRID
}
