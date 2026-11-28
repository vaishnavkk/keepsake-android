package com.keepsake.gallery.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PhotoMetaEntity::class,
        CustomAlbumEntity::class,
        AlbumPhotoCrossRef::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class KeepsakeDatabase : RoomDatabase() {
    abstract fun photoMetaDao(): PhotoMetaDao
    abstract fun customAlbumDao(): CustomAlbumDao

    companion object {
        @Volatile
        private var instance: KeepsakeDatabase? = null

        fun getInstance(context: Context): KeepsakeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KeepsakeDatabase::class.java,
                    "keepsake_archive.db",
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
