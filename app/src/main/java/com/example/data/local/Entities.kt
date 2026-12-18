package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track

@Entity(tableName = "liked_songs")
data class LikedSongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val artistId: String?,
    val artworkUrl: String?,
    val streamUrl: String?,
    val durationSec: Int,
    val year: String?,
    val language: String?,
    val likedAt: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false,
    val isDeleted: Boolean = false
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        artistId = artistId,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        durationSec = durationSec,
        year = year,
        language = language
    )

    companion object {
        fun fromTrack(track: Track, pendingSync: Boolean = true, isDeleted: Boolean = false) =
            LikedSongEntity(
                id = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                albumId = track.albumId,
                artistId = track.artistId,
                artworkUrl = track.artworkUrl,
                streamUrl = track.streamUrl,
                durationSec = track.durationSec,
                year = track.year,
                language = track.language,
                likedAt = System.currentTimeMillis(),
                pendingSync = pendingSync,
                isDeleted = isDeleted
            )
    }
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val artworkUrl: String?,
    val isUserCreated: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false,
    val isDeleted: Boolean = false
) {
    fun toSummary(songCount: Int, tracks: List<Track> = emptyList()): PlaylistSummary =
        PlaylistSummary(
            id = id,
            name = name,
            description = description,
            artworkUrl = artworkUrl ?: tracks.firstOrNull()?.artworkUrl,
            songCount = songCount,
            isUserCreated = isUserCreated,
            tracks = tracks
        )
}

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId"],
    indices = [Index("playlistId"), Index("songId")]
)
data class PlaylistSongEntity(
    val playlistId: String,
    val songId: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: String?,
    val artistId: String?,
    val artworkUrl: String?,
    val streamUrl: String?,
    val durationSec: Int,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis(),
    val pendingSync: Boolean = false,
    val isDeleted: Boolean = false
) {
    fun toTrack(): Track = Track(
        id = songId,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        artistId = artistId,
        artworkUrl = artworkUrl,
        streamUrl = streamUrl,
        durationSec = durationSec
    )

    companion object {
        fun fromTrack(
            playlistId: String,
            track: Track,
            position: Int,
            pendingSync: Boolean = true
        ) = PlaylistSongEntity(
            playlistId = playlistId,
            songId = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            albumId = track.albumId,
            artistId = track.artistId,
            artworkUrl = track.artworkUrl,
            streamUrl = track.streamUrl,
            durationSec = track.durationSec,
            position = position,
            addedAt = System.currentTimeMillis(),
            pendingSync = pendingSync,
            isDeleted = false
        )
    }
}

@Entity(tableName = "saved_albums")
data class SavedAlbumEntity(
    @PrimaryKey val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val year: String?,
    val savedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "saved_artists")
data class SavedArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subtitle: String,
    val artworkUrl: String?,
    val savedAt: Long = System.currentTimeMillis()
)
