package com.example.data.model

import com.squareup.moshi.JsonClass

enum class RepeatMode {
    OFF, ALL, ONE
}

enum class DetailType {
    ALBUM, ARTIST, PLAYLIST
}

@JsonClass(generateAdapter = true)
data class UserSession(
    val username: String = "",
    val displayName: String = "",
    val email: String = "",
    val avatarUrl: String? = null,
    val token: String? = null,
    val cookieHeader: String? = null,
    val isAuthenticated: Boolean = false
)

@JsonClass(generateAdapter = true)
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumId: String? = null,
    val artistId: String? = null,
    val artworkUrl: String? = null,
    val streamUrl: String? = null,
    val durationSec: Int = 0,
    val year: String? = null,
    val language: String? = null,
    val isLiveRadio: Boolean = false,
    val radioTag: String? = null
) {
    fun resolvedStreamUrl(baseUrl: String): String? {
        val cleanBase = baseUrl.ifBlank { "https://mehfil-fm.onrender.com" }.trimEnd('/')
        if (!streamUrl.isNullOrBlank()) {
            val trimmed = streamUrl.trim()
            if (trimmed.contains("/api/stream/") && trimmed.contains("deezer__")) return null
            return when {
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
                trimmed.startsWith("/") -> "$cleanBase$trimmed"
                else -> "$cleanBase/$trimmed"
            }
        }
        return null
    }

    fun resolvedArtworkUrl(baseUrl: String): String? {
        if (artworkUrl.isNullOrBlank()) return null
        val cleanBase = baseUrl.ifBlank { "https://mehfil-fm.onrender.com" }.trimEnd('/')
        val trimmed = artworkUrl.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("/") -> "$cleanBase$trimmed"
            else -> "$cleanBase/$trimmed"
        }
    }
}

@JsonClass(generateAdapter = true)
data class AlbumSummary(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val year: String? = null,
    val type: DetailType = DetailType.ALBUM
)

@JsonClass(generateAdapter = true)
data class ArtistSummary(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val artworkUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class PlaylistSummary(
    val id: String,
    val name: String,
    val description: String = "",
    val artworkUrl: String? = null,
    val songCount: Int = 0,
    val isUserCreated: Boolean = false,
    val tracks: List<Track> = emptyList()
)

@JsonClass(generateAdapter = true)
data class HomeSection(
    val title: String,
    val albums: List<AlbumSummary> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList()
)

data class HomeData(
    val featuredTrack: Track? = null,
    val featuredAlbum: AlbumSummary? = null,
    val newReleases: List<AlbumSummary> = emptyList(),
    val trendingAlbums: List<AlbumSummary> = emptyList(),
    val topCharts: List<PlaylistSummary> = emptyList(),
    val curatedPlaylists: List<PlaylistSummary> = emptyList(),
    val popularSongs: List<Track> = emptyList()
)

data class SearchResults(
    val topResultTrack: Track? = null,
    val topResultAlbum: AlbumSummary? = null,
    val topResultArtist: ArtistSummary? = null,
    val songs: List<Track> = emptyList(),
    val albums: List<AlbumSummary> = emptyList(),
    val artists: List<ArtistSummary> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList()
)

data class DetailData(
    val id: String,
    val type: DetailType,
    val title: String,
    val subtitle: String,
    val description: String = "",
    val artworkUrl: String? = null,
    val tracks: List<Track> = emptyList(),
    val albums: List<AlbumSummary> = emptyList()
)

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class LyricsData(
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String = "",
    val source: String = ""
)

data class MoodCategory(
    val id: String,
    val label: String,
    val subtitle: String,
    val radioTag: String
)

object MehfilMoods {
    val allMoods = listOf(
        MoodCategory("shaadi", "Shaadi", "Dhol, sangeet & dance floor anthems", "shaadi"),
        MoodCategory("devotional", "Devotional", "Bhajans, aarti & sacred morning calm", "devotional"),
        MoodCategory("dandia", "Dandia", "Garba rhythms & festive nights", "dandia"),
        MoodCategory("bhojpuri", "Bhojpuri", "High-energy folk & regional hits", "bhojpuri"),
        MoodCategory("corporate_majdoor", "Corporate Majdoor", "Focus beats & late-shift survival", "corporate majdoor"),
        MoodCategory("anime_kitchen", "Anime Kitchen", "Lo-fi city pop & cozy cooking vibes", "anime kitchen"),
        MoodCategory("highway_night", "Highway Night", "Midnight drives & atmospheric synth", "highway night"),
        MoodCategory("monsoon", "Monsoon", "Rainy window acoustic & soulful melodies", "monsoon")
    )
}
