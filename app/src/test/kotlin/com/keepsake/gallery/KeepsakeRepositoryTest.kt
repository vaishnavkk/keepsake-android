package com.keepsake.gallery

import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.local.AlbumPhotoCrossRef
import com.keepsake.gallery.data.local.CustomAlbumDao
import com.keepsake.gallery.data.local.CustomAlbumEntity
import com.keepsake.gallery.data.local.PhotoMetaDao
import com.keepsake.gallery.data.local.PhotoMetaEntity
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KeepsakeRepositoryTest {

    private lateinit var photoMetaDao: InMemoryPhotoMetaDao
    private lateinit var customAlbumDao: InMemoryCustomAlbumDao
    private lateinit var repository: KeepsakeRepository

    @Before
    fun setUp() {
        photoMetaDao = InMemoryPhotoMetaDao()
        customAlbumDao = InMemoryCustomAlbumDao()
        repository = KeepsakeRepository(
            mediaStoreRepository = null,
            photoMetaDao = photoMetaDao,
            customAlbumDao = customAlbumDao,
        )
    }

    @Test
    fun customAlbums_createTogglePhotosRenameAndDelete() = runTest {
        val albumId = repository.createAlbum("Kyoto Trip")
        assertEquals(1, repository.customAlbums.first().size)
        assertEquals("Kyoto Trip", repository.customAlbums.first().first().name)

        val added = repository.togglePhotoInAlbum(albumId, 101L)
        assertTrue(added)
        assertEquals(listOf(101L), customAlbumDao.observePhotoIdsInAlbum(albumId).first())
        assertEquals(101L, repository.customAlbums.first().first().coverMediaStoreId)

        repository.renameAlbum(albumId, "Kyoto Autumn")
        assertEquals("Kyoto Autumn", repository.customAlbums.first().first().name)

        val removed = repository.togglePhotoInAlbum(albumId, 101L)
        assertFalse(removed)
        assertTrue(customAlbumDao.observePhotoIdsInAlbum(albumId).first().isEmpty())
        assertNull(repository.customAlbums.first().first().coverMediaStoreId)

        repository.togglePhotoInAlbum(albumId, 202L)
        repository.deleteAlbum(albumId)
        assertTrue(repository.customAlbums.first().isEmpty())
        assertTrue(repository.albumCrossRefs.first().isEmpty())
    }

    @Test
    fun userTags_togglePresetAndAddRemoveCustomTagsDeduplicated() = runTest {
        repository.toggleUserTag(55L, "Friends")
        repository.toggleUserTag(55L, "Happy")
        repository.addUserTag(55L, "Sunset")
        repository.addUserTag(55L, "sunset") // case-insensitive duplicate ignored

        val meta = photoMetaDao.getMeta(55L)!!
        assertEquals(listOf("Friends", "Happy", "Sunset"), KeepsakeRepository.parseTags(meta.userTags))

        repository.toggleUserTag(55L, "Friends")
        repository.removeUserTag(55L, "Sunset")

        val after = photoMetaDao.getMeta(55L)!!
        assertEquals(listOf("Happy"), KeepsakeRepository.parseTags(after.userTags))
    }

    @Test
    fun suppression_excludesFromGoodVibesAndMemoryEchoAndRestoresCleanly() = runTest {
        val photos = listOf(samplePhoto(1L), samplePhoto(2L))
        repository.toggleUserTag(1L, "Happy")
        repository.toggleUserTag(2L, "Landscape")

        // Before suppression: photo 1 is in Good Vibes and selected for Memory Echo
        var metaById = repository.allPhotoMeta.first().associateBy { it.mediaStoreId }
        assertTrue(KeepsakeRepository.matchesVibeCollection(VibeCategory.HAPPY, metaById[1L]))
        assertEquals(1L, KeepsakeRepository.selectMemoryEchoPhoto(photos, metaById)?.id)

        // Suppress photo 1 ("Not a good vibe")
        repository.setSuppressed(1L, suppressed = true)
        metaById = repository.allPhotoMeta.first().associateBy { it.mediaStoreId }
        assertFalse(KeepsakeRepository.matchesVibeCollection(VibeCategory.HAPPY, metaById[1L]))
        assertEquals(2L, KeepsakeRepository.selectMemoryEchoPhoto(photos, metaById)?.id)
        assertEquals(listOf(1L), repository.suppressedPhotoMeta.first().map { it.mediaStoreId })

        // Restore photo 1
        repository.setSuppressed(1L, suppressed = false)
        metaById = repository.allPhotoMeta.first().associateBy { it.mediaStoreId }
        assertTrue(KeepsakeRepository.matchesVibeCollection(VibeCategory.HAPPY, metaById[1L]))
        assertEquals(1L, KeepsakeRepository.selectMemoryEchoPhoto(photos, metaById)?.id)
        assertTrue(repository.suppressedPhotoMeta.first().isEmpty())
    }

    @Test
    fun favorite_togglesAndPersistsInPhotoMeta() = runTest {
        assertTrue(repository.toggleFavorite(77L))
        assertTrue(photoMetaDao.getMeta(77L)?.isFavorite == true)
        assertFalse(repository.toggleFavorite(77L))
        assertFalse(photoMetaDao.getMeta(77L)?.isFavorite == true)
    }

    private fun samplePhoto(id: Long) = PhotoItem(
        id = id,
        uriString = "content://media/external/images/media/$id",
        displayName = "IMG_$id.jpg",
        dateAddedSeconds = 1000L + id,
        dateTakenMillis = 1000_000L + id,
        bucketId = 1L,
        bucketName = "Camera",
        relativePath = "DCIM/Camera/",
        width = 1200,
        height = 900,
        sizeBytes = 2048L,
        mimeType = "image/jpeg",
        vibeCategory = VibeCategory.LANDSCAPE,
    )
}

private class InMemoryPhotoMetaDao : PhotoMetaDao {
    private val rows = MutableStateFlow<Map<Long, PhotoMetaEntity>>(emptyMap())

    override fun observeAllMeta(): Flow<List<PhotoMetaEntity>> =
        rows.map { it.values.toList() }

    override fun observeSuppressedMeta(): Flow<List<PhotoMetaEntity>> =
        rows.map { map -> map.values.filter { it.isSuppressed }.sortedByDescending { it.updatedAt } }

    override suspend fun getMeta(mediaStoreId: Long): PhotoMetaEntity? =
        rows.value[mediaStoreId]

    override suspend fun upsertMeta(meta: PhotoMetaEntity) {
        rows.value = rows.value + (meta.mediaStoreId to meta)
    }

    override suspend fun updateSuppressed(mediaStoreId: Long, suppressed: Boolean, updatedAt: Long) {
        val current = rows.value[mediaStoreId] ?: return
        rows.value = rows.value + (mediaStoreId to current.copy(isSuppressed = suppressed, updatedAt = updatedAt))
    }

    override suspend fun updateUserTags(mediaStoreId: Long, userTags: String, updatedAt: Long) {
        val current = rows.value[mediaStoreId] ?: return
        rows.value = rows.value + (mediaStoreId to current.copy(userTags = userTags, updatedAt = updatedAt))
    }
}

private class InMemoryCustomAlbumDao : CustomAlbumDao {
    private var nextId = 1L
    private val albums = MutableStateFlow<List<CustomAlbumEntity>>(emptyList())
    private val refs = MutableStateFlow<List<AlbumPhotoCrossRef>>(emptyList())

    override fun observeAllAlbums(): Flow<List<CustomAlbumEntity>> =
        albums.map { it.sortedByDescending { a -> a.createdAt } }

    override fun observeAllCrossRefs(): Flow<List<AlbumPhotoCrossRef>> =
        refs.map { it.sortedByDescending { r -> r.addedAt } }

    override fun observePhotoIdsInAlbum(albumId: Long): Flow<List<Long>> =
        refs.map { list -> list.filter { it.albumId == albumId }.sortedByDescending { it.addedAt }.map { it.mediaStoreId } }

    override suspend fun insertAlbum(album: CustomAlbumEntity): Long {
        val id = if (album.id == 0L) nextId++ else album.id
        albums.value = albums.value.filterNot { it.id == id } + album.copy(id = id)
        return id
    }

    override suspend fun renameAlbum(albumId: Long, newName: String) {
        albums.value = albums.value.map { if (it.id == albumId) it.copy(name = newName) else it }
    }

    override suspend fun updateCover(albumId: Long, coverMediaStoreId: Long?) {
        albums.value = albums.value.map {
            if (it.id == albumId) it.copy(coverMediaStoreId = coverMediaStoreId) else it
        }
    }

    override suspend fun deleteAlbumById(albumId: Long) {
        albums.value = albums.value.filterNot { it.id == albumId }
        refs.value = refs.value.filterNot { it.albumId == albumId }
    }

    override suspend fun addPhotoToAlbum(crossRef: AlbumPhotoCrossRef) {
        if (refs.value.none { it.albumId == crossRef.albumId && it.mediaStoreId == crossRef.mediaStoreId }) {
            refs.value = refs.value + crossRef
        }
    }

    override suspend fun removePhotoFromAlbum(albumId: Long, mediaStoreId: Long) {
        refs.value = refs.value.filterNot { it.albumId == albumId && it.mediaStoreId == mediaStoreId }
    }

    override suspend fun getCrossRef(albumId: Long, mediaStoreId: Long): AlbumPhotoCrossRef? =
        refs.value.firstOrNull { it.albumId == albumId && it.mediaStoreId == mediaStoreId }

    override suspend fun getLatestPhotoIdInAlbum(albumId: Long): Long? =
        refs.value.filter { it.albumId == albumId }.maxByOrNull { it.addedAt }?.mediaStoreId
}
