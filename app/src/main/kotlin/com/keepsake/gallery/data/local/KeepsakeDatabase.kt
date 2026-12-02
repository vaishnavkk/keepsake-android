package com.keepsake.gallery.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PhotoMetaEntity::class,
        CustomAlbumEntity::class,
        AlbumPhotoCrossRef::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class KeepsakeDatabase : RoomDatabase() {
    abstract fun photoMetaDao(): PhotoMetaDao
    abstract fun customAlbumDao(): CustomAlbumDao

    companion object {
        @Volatile
        private var instance: KeepsakeDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE photo_meta ADD COLUMN verificationState INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        fun getInstance(context: Context): KeepsakeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KeepsakeDatabase::class.java,
                    "keepsake_archive.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
