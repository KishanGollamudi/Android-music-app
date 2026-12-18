package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LikedSongDao {
    @Query("SELECT * FROM liked_songs WHERE isDeleted = 0 ORDER BY likedAt DESC")
    fun observeLikedSongs(): Flow<List<LikedSongEntity>>

    @Query("SELECT id FROM liked_songs WHERE isDeleted = 0")
    fun observeLikedSongIds(): Flow<List<String>>

    @Query("SELECT * FROM liked_songs WHERE id = :songId LIMIT 1")
    suspend fun getById(songId: String): LikedSongEntity?

    @Query("SELECT * FROM liked_songs WHERE pendingSync = 1")
    suspend fun getPendingSync(): List<LikedSongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: LikedSongEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<LikedSongEntity>)

    @Query("DELETE FROM liked_songs WHERE id = :songId")
    suspend fun hardDelete(songId: String)

    @Query("DELETE FROM liked_songs WHERE pendingSync = 0")
    suspend fun clearSynced()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylist(playlistId: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE pendingSync = 1")
    suspend fun getPendingPlaylists(): List<PlaylistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylists(playlists: List<PlaylistEntity>)

    @Query("UPDATE playlists SET isDeleted = 1, pendingSync = 1, updatedAt = :now WHERE id = :playlistId")
    suspend fun markDeleted(playlistId: String, now: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun hardDeletePlaylist(playlistId: String)

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId AND isDeleted = 0 ORDER BY position ASC, addedAt ASC")
    fun observePlaylistSongs(playlistId: String): Flow<List<PlaylistSongEntity>>

    @Query("SELECT * FROM playlist_songs WHERE isDeleted = 0 ORDER BY position ASC, addedAt ASC")
    fun observeAllPlaylistSongs(): Flow<List<PlaylistSongEntity>>

    @Query("SELECT * FROM playlist_songs WHERE playlistId = :playlistId AND isDeleted = 0 ORDER BY position ASC, addedAt ASC")
    suspend fun getPlaylistSongs(playlistId: String): List<PlaylistSongEntity>

    @Query("SELECT COUNT(*) FROM playlist_songs WHERE playlistId = :playlistId AND isDeleted = 0")
    suspend fun getSongCount(playlistId: String): Int

    @Query("SELECT * FROM playlist_songs WHERE pendingSync = 1")
    suspend fun getPendingPlaylistSongs(): List<PlaylistSongEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistSong(song: PlaylistSongEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistSongs(songs: List<PlaylistSongEntity>)

    @Query("UPDATE playlist_songs SET isDeleted = 1, pendingSync = 1 WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun markSongRemoved(playlistId: String, songId: String)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun hardDeletePlaylistSong(playlistId: String, songId: String)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND pendingSync = 0")
    suspend fun clearSyncedSongsForPlaylist(playlistId: String)
}

@Dao
interface SavedLibraryDao {
    @Query("SELECT * FROM saved_albums ORDER BY savedAt DESC")
    fun observeSavedAlbums(): Flow<List<SavedAlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbum(album: SavedAlbumEntity)

    @Query("DELETE FROM saved_albums WHERE id = :id")
    suspend fun removeAlbum(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM saved_albums WHERE id = :id)")
    fun observeIsAlbumSaved(id: String): Flow<Boolean>

    @Query("SELECT * FROM saved_artists ORDER BY savedAt DESC")
    fun observeSavedArtists(): Flow<List<SavedArtistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtist(artist: SavedArtistEntity)

    @Query("DELETE FROM saved_artists WHERE id = :id")
    suspend fun removeArtist(id: String)

    @Query("SELECT EXISTS(SELECT 1 FROM saved_artists WHERE id = :id)")
    fun observeIsArtistSaved(id: String): Flow<Boolean>
}
