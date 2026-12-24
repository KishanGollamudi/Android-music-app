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

sealed interface StreamResolution {
    data class DirectAudio(val url: String) : StreamResolution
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
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val activeEngine: ActiveEngine = ActiveEngine.NONE,
    val activeYouTubeVideoId: String? = null,
    val lyrics: String? = null,
    val syncedLyrics: List<LyricLine> = emptyList(),
    val isLoadingLyrics: Boolean = false,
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
