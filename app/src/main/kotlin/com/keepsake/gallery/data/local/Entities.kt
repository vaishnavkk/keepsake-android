package com.keepsake.gallery.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "photo_meta")
data class PhotoMetaEntity(
    @PrimaryKey
    val mediaStoreId: Long,
    val aiTags: String = "",
    val userTags: String = "",
    val vibeScore: Float = 0f,
    val isVerifiedGoodVibe: Boolean = false,
    val isSuppressed: Boolean = false,
    val isFavorite: Boolean = false,
    val lastRemindedAt: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    val verificationState: Int = VERIFICATION_UNVERIFIED,
) {
    companion object {
        const val VERIFICATION_UNVERIFIED = 0
        const val VERIFICATION_PASS = 1
        const val VERIFICATION_REJECT = 2
    }
}

@Entity(tableName = "custom_albums")
data class CustomAlbumEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val coverMediaStoreId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "album_photo_cross_ref",
    primaryKeys = ["albumId", "mediaStoreId"],
    foreignKeys = [
        ForeignKey(
            entity = CustomAlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index(value = ["mediaStoreId"])],
)
data class AlbumPhotoCrossRef(
    val albumId: Long,
    val mediaStoreId: Long,
    val addedAt: Long = System.currentTimeMillis(),
)
