package com.keepsake.gallery

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.local.KeepsakeDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KeepsakeDatabaseTest {

    private lateinit var db: KeepsakeDatabase
    private lateinit var repository: KeepsakeRepository

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, KeepsakeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = KeepsakeRepository(
            mediaStoreRepository = null,
            photoMetaDao = db.photoMetaDao(),
            customAlbumDao = db.customAlbumDao(),
        )
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun roomDao_crudAlbumsTagsAndSuppression() = runBlocking {
        val albumId = repository.createAlbum("Weekend Film", initialMediaStoreId = 42L)
        assertEquals(1, db.customAlbumDao().observeAllAlbums().first().size)
        assertEquals(listOf(42L), db.customAlbumDao().observePhotoIdsInAlbum(albumId).first())

        repository.toggleUserTag(42L, "Happy")
        repository.setSuppressed(42L, true)
        val meta = db.photoMetaDao().getMeta(42L)!!
        assertTrue(meta.isSuppressed)
        assertFalse(KeepsakeRepository.matchesVibeCollection(com.keepsake.gallery.data.model.VibeCategory.HAPPY, meta))

        repository.deleteAlbum(albumId)
        assertTrue(db.customAlbumDao().observeAllCrossRefs().first().isEmpty())
    }
}
