package com.keepsake.gallery.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoMetaDao {

    @Query("SELECT * FROM photo_meta")
    fun observeAllMeta(): Flow<List<PhotoMetaEntity>>

    @Query("SELECT * FROM photo_meta")
    suspend fun getAllMetaOnce(): List<PhotoMetaEntity>

    @Query("SELECT mediaStoreId FROM photo_meta WHERE updatedAt > 0")
    suspend fun getIndexedMediaStoreIds(): List<Long>

    @Query("SELECT * FROM photo_meta WHERE isSuppressed = 1 ORDER BY updatedAt DESC")
    fun observeSuppressedMeta(): Flow<List<PhotoMetaEntity>>

    @Query("SELECT * FROM photo_meta WHERE mediaStoreId = :mediaStoreId LIMIT 1")
    suspend fun getMeta(mediaStoreId: Long): PhotoMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMeta(meta: PhotoMetaEntity)

    @Query("UPDATE photo_meta SET isSuppressed = :suppressed, updatedAt = :updatedAt WHERE mediaStoreId = :mediaStoreId")
    suspend fun updateSuppressed(mediaStoreId: Long, suppressed: Boolean, updatedAt: Long)

    @Query("UPDATE photo_meta SET userTags = :userTags, updatedAt = :updatedAt WHERE mediaStoreId = :mediaStoreId")
    suspend fun updateUserTags(mediaStoreId: Long, userTags: String, updatedAt: Long)

    @Query("UPDATE photo_meta SET updatedAt = 0, verificationState = 0")
    suspend fun resetAllUpdatedTimestamps()
}

@Dao
interface CustomAlbumDao {

    @Query("SELECT * FROM custom_albums ORDER BY createdAt DESC")
    fun observeAllAlbums(): Flow<List<CustomAlbumEntity>>

    @Query("SELECT * FROM album_photo_cross_ref ORDER BY addedAt DESC")
    fun observeAllCrossRefs(): Flow<List<AlbumPhotoCrossRef>>

    @Query("SELECT mediaStoreId FROM album_photo_cross_ref WHERE albumId = :albumId ORDER BY addedAt DESC")
    fun observePhotoIdsInAlbum(albumId: Long): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbum(album: CustomAlbumEntity): Long

    @Query("UPDATE custom_albums SET name = :newName WHERE id = :albumId")
    suspend fun renameAlbum(albumId: Long, newName: String)

    @Query("UPDATE custom_albums SET coverMediaStoreId = :coverMediaStoreId WHERE id = :albumId")
    suspend fun updateCover(albumId: Long, coverMediaStoreId: Long?)

    @Query("DELETE FROM custom_albums WHERE id = :albumId")
    suspend fun deleteAlbumById(albumId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPhotoToAlbum(crossRef: AlbumPhotoCrossRef)

    @Query("DELETE FROM album_photo_cross_ref WHERE albumId = :albumId AND mediaStoreId = :mediaStoreId")
    suspend fun removePhotoFromAlbum(albumId: Long, mediaStoreId: Long)

    @Query("SELECT * FROM album_photo_cross_ref WHERE albumId = :albumId AND mediaStoreId = :mediaStoreId LIMIT 1")
    suspend fun getCrossRef(albumId: Long, mediaStoreId: Long): AlbumPhotoCrossRef?

    @Query("SELECT mediaStoreId FROM album_photo_cross_ref WHERE albumId = :albumId ORDER BY addedAt DESC LIMIT 1")
    suspend fun getLatestPhotoIdInAlbum(albumId: Long): Long?
}
