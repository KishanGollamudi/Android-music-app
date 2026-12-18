package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LikedSongEntity::class,
        PlaylistEntity::class,
        PlaylistSongEntity::class,
        SavedAlbumEntity::class,
        SavedArtistEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class MehfilDatabase : RoomDatabase() {
    abstract fun likedSongDao(): LikedSongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun savedLibraryDao(): SavedLibraryDao

    companion object {
        @Volatile
        private var INSTANCE: MehfilDatabase? = null

        fun getInstance(context: Context): MehfilDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MehfilDatabase::class.java,
                    "mehfil_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
