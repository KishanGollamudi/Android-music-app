package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.Track
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_tracks")
data class RecentTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String,
    val durationMs: Long,
    val source: String,
    val playedAt: Long = System.currentTimeMillis()
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
        source = source
    )

    companion object {
        fun fromTrack(track: Track): RecentTrackEntity = RecentTrackEntity(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
            source = track.source,
            playedAt = System.currentTimeMillis()
        )
    }
}

@Entity(tableName = "liked_tracks")
data class LikedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUrl: String,
    val durationMs: Long,
    val source: String,
    val likedAt: Long = System.currentTimeMillis()
) {
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUrl,
        durationMs = durationMs,
        source = source
    )

    companion object {
        fun fromTrack(track: Track): LikedTrackEntity = LikedTrackEntity(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUrl = track.artworkUrl,
            durationMs = track.durationMs,
            source = track.source,
            likedAt = System.currentTimeMillis()
        )
    }
}

@Dao
interface NaadaDao {
    @Query("SELECT * FROM recent_searches ORDER BY timestamp DESC LIMIT 12")
    fun observeRecentSearches(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecentSearch(entity: RecentSearchEntity)

    @Query("DELETE FROM recent_searches WHERE query = :query")
    suspend fun deleteRecentSearch(query: String)

    @Query("DELETE FROM recent_searches")
    suspend fun clearRecentSearches()

    @Query("SELECT * FROM recent_tracks ORDER BY playedAt DESC LIMIT 40")
    fun observeRecentTracks(): Flow<List<RecentTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecentTrack(entity: RecentTrackEntity)

    @Query("DELETE FROM recent_tracks")
    suspend fun clearRecentTracks()

    @Query("SELECT * FROM liked_tracks ORDER BY likedAt DESC")
    fun observeLikedTracks(): Flow<List<LikedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLikedTrack(entity: LikedTrackEntity)

    @Query("DELETE FROM liked_tracks WHERE id = :trackId")
    suspend fun deleteLikedTrack(trackId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM liked_tracks WHERE id = :trackId)")
    suspend fun isTrackLiked(trackId: String): Boolean
}

@Database(
    entities = [RecentSearchEntity::class, RecentTrackEntity::class, LikedTrackEntity::class],
    version = 1,
    exportSchema = false
)
abstract class NaadaDatabase : RoomDatabase() {
    abstract fun naadaDao(): NaadaDao

    companion object {
        @Volatile
        private var INSTANCE: NaadaDatabase? = null

        fun getInstance(context: Context): NaadaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NaadaDatabase::class.java,
                    "naada_cache.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
