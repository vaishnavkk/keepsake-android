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

    @Test
    fun aiClassification_preservesUserChoicesAndPrioritizesVerifiedGoodVibe() = runTest {
        val photos = listOf(samplePhoto(10L), samplePhoto(20L), samplePhoto(30L))

        // User already favorited & tagged photo 10 and suppressed photo 30
        repository.toggleFavorite(10L)
        repository.addUserTag(10L, "Kyoto")
        repository.setSuppressed(30L, suppressed = true)

        // Run AI classification on photo 10 (happy solo) and photo 20 (higher vibeScore)
        repository.saveAiClassification(
            mediaStoreId = 10L,
            aiTags = listOf("Solo", "Happy"),
            vibeScore = 0.72f,
            isVerifiedGoodVibe = true,
        )
        repository.saveAiClassification(
            mediaStoreId = 20L,
            aiTags = listOf("Friends", "Happy"),
            vibeScore = 0.91f,
            isVerifiedGoodVibe = true,
        )
        // Even if AI thinks photo 30 is happy, suppressed must force isVerifiedGoodVibe = false
        repository.saveAiClassification(
            mediaStoreId = 30L,
            aiTags = listOf("Friends", "Happy"),
            vibeScore = 0.99f,
            isVerifiedGoodVibe = true,
        )

        val meta10 = photoMetaDao.getMeta(10L)!!
        assertTrue(meta10.isFavorite)
        assertEquals(listOf("Kyoto"), KeepsakeRepository.parseTags(meta10.userTags))
        assertEquals(listOf("Solo", "Happy"), KeepsakeRepository.parseTags(meta10.aiTags))
        assertTrue(meta10.isVerifiedGoodVibe)

        val meta30 = photoMetaDao.getMeta(30L)!!
        assertTrue(meta30.isSuppressed)
        assertFalse(meta30.isVerifiedGoodVibe)

        val metaById = repository.allPhotoMeta.first().associateBy { it.mediaStoreId }
        // Effective tags include both user + AI tags
        assertEquals(listOf("Kyoto", "Solo", "Happy"), KeepsakeRepository.effectiveTags(meta10))
        // Suppressed photo 30 is excluded from Happy / Good Vibes despite AI Happy tag
        assertFalse(KeepsakeRepository.matchesVibeCollection(VibeCategory.HAPPY, meta30))
        assertTrue(KeepsakeRepository.matchesVibeCollection(VibeCategory.FRIENDS, metaById[20L]))
        // Memory Echo prioritizes highest-vibeScore verified non-suppressed photo (20L)
        assertEquals(20L, KeepsakeRepository.selectMemoryEchoPhoto(photos, metaById)?.id)
    }

    @Test
    fun selectReminderPhoto_excludesSuppressedPrioritizesVerifiedAndEnforces14DayCooldown() = runTest {
        val photos = listOf(samplePhoto(101L), samplePhoto(102L), samplePhoto(103L), samplePhoto(104L))
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_800_000_000_000L

        // 101: highest score, verified good vibe, BUT suppressed -> must NEVER be picked
        repository.saveAiClassification(101L, listOf("Friends", "Happy"), vibeScore = 0.99f, isVerifiedGoodVibe = true)
        repository.setSuppressed(101L, suppressed = true)

        // 102: verified good vibe, reminded 2 days ago (within 14-day cooldown)
        repository.saveAiClassification(102L, listOf("Happy"), vibeScore = 0.92f, isVerifiedGoodVibe = true)
        photoMetaDao.upsertMeta(photoMetaDao.getMeta(102L)!!.copy(lastRemindedAt = now - 2 * dayMs))

        // 103: verified good vibe, reminded 16 days ago (past 14-day cooldown)
        repository.saveAiClassification(103L, listOf("Solo", "Happy"), vibeScore = 0.78f, isVerifiedGoodVibe = true)
        photoMetaDao.upsertMeta(photoMetaDao.getMeta(103L)!!.copy(lastRemindedAt = now - 16 * dayMs))

        // 104: NOT verified, never reminded (lower priority than verified 103)
        repository.saveAiClassification(104L, listOf("Landscape"), vibeScore = 0.50f, isVerifiedGoodVibe = false)

        // First pick: 103L (verified + past 14-day cooldown; 102 is in cooldown, 101 is suppressed)
        val firstPick = repository.selectReminderPhoto(nowMillis = now, availablePhotos = photos)
        assertEquals(103L, firstPick?.id)
        assertEquals(now, photoMetaDao.getMeta(103L)?.lastRemindedAt)

        // Now add a brand new never-reminded verified photo 105L; next pick at now + 1 day prefers lastRemindedAt == 0L
        val photosWithNew = photos + samplePhoto(105L)
        repository.saveAiClassification(105L, listOf("Friends", "Happy"), vibeScore = 0.75f, isVerifiedGoodVibe = true)
        val nextDay = now + 1 * dayMs
        val secondPick = repository.selectReminderPhoto(nowMillis = nextDay, availablePhotos = photosWithNew)
        assertEquals(105L, secondPick?.id)
        assertEquals(nextDay, photoMetaDao.getMeta(105L)?.lastRemindedAt)
    }

    @Test
    fun selectReminderPhoto_skipsRecentPhotosAndPicksOlderVerifiedThrowback() = runTest {
        val dayMs = 24L * 60L * 60L * 1000L
        val now = 1_800_000_000_000L

        val recent5Days = samplePhoto(201L).copy(dateTakenMillis = now - 5 * dayMs)
        val recent13Days = samplePhoto(202L).copy(dateTakenMillis = now - 13 * dayMs)
        val throwback45Days = samplePhoto(203L).copy(dateTakenMillis = now - 45 * dayMs)

        repository.saveAiClassification(
            mediaStoreId = 201L,
            aiTags = listOf("People", "Happy"),
            vibeScore = 0.98f,
            isVerifiedGoodVibe = true,
            verificationState = PhotoMetaEntity.VERIFICATION_PASS,
        )
        repository.saveAiClassification(
            mediaStoreId = 202L,
            aiTags = listOf("People", "Happy"),
            vibeScore = 0.96f,
            isVerifiedGoodVibe = true,
            verificationState = PhotoMetaEntity.VERIFICATION_PASS,
        )
        repository.saveAiClassification(
            mediaStoreId = 203L,
            aiTags = listOf("Landscape"),
            vibeScore = 0.72f,
            isVerifiedGoodVibe = true,
            verificationState = PhotoMetaEntity.VERIFICATION_PASS,
        )

        // Only < 14 day photos -> must return null
        val tooRecentOnly = repository.selectReminderPhoto(
            nowMillis = now,
            availablePhotos = listOf(recent5Days, recent13Days),
        )
        assertNull(tooRecentOnly)

        // With 45-day throwback present -> skips 5-day and 13-day photos and picks 203L
        val selected = repository.selectReminderPhoto(
            nowMillis = now,
            availablePhotos = listOf(recent5Days, recent13Days, throwback45Days),
        )
        assertEquals(203L, selected?.id)
    }

    @Test
    fun randomRefinementBatch_prioritizesBorderlineAndUnverifiedAndPreservesUserCuration() = runTest {
        val photos = (1L..25L).map { samplePhoto(it) }
        // 1..10: high-confidence already-verified photos (vibeScore = 0.92f)
        for (id in 1L..10L) {
            repository.saveAiClassification(
                mediaStoreId = id,
                aiTags = listOf("People", "Happy"),
                vibeScore = 0.92f,
                isVerifiedGoodVibe = true,
                verificationState = PhotoMetaEntity.VERIFICATION_PASS,
            )
        }
        // 11..15: borderline-scored photos (0.55f)
        for (id in 11L..15L) {
            repository.saveAiClassification(
                mediaStoreId = id,
                aiTags = listOf("People"),
                vibeScore = 0.55f,
                isVerifiedGoodVibe = false,
                verificationState = PhotoMetaEntity.VERIFICATION_PASS,
            )
        }
        // 16..20: unverified photos (VERIFICATION_UNVERIFIED)
        for (id in 16L..20L) {
            repository.addUserTag(id, "KeepTag")
            repository.saveAiClassification(
                mediaStoreId = id,
                aiTags = listOf("Landscape"),
                vibeScore = 0.70f,
                isVerifiedGoodVibe = true,
                verificationState = PhotoMetaEntity.VERIFICATION_UNVERIFIED,
            )
        }
        // 21: suppressed -> must NEVER be selected
        repository.setSuppressed(21L, suppressed = true)
        // 22..25: unindexed (no meta in Room)

        val metaById = repository.allPhotoMeta.first().associateBy { it.mediaStoreId }
        val batch = KeepsakeRepository.selectRandomRefinementBatch(
            photos = photos,
            metaById = metaById,
            batchSize = 14,
            random = kotlin.random.Random(42),
        )

        assertEquals(14, batch.size)
        val batchIds = batch.map { it.id }.toSet()
        // Suppressed photo 21 is excluded
        assertFalse(21L in batchIds)
        // All 14 items come from the borderline/unverified/unindexed pool (11..20, 22..25)
        assertTrue(batchIds.all { it in 11L..20L || it in 22L..25L })

        // Verify refinement update preserves userTags and isFavorite
        repository.toggleFavorite(16L)
        repository.saveAiClassification(
            mediaStoreId = 16L,
            aiTags = listOf("Landscape", "Happy"),
            vibeScore = 0.82f,
            isVerifiedGoodVibe = true,
            verificationState = PhotoMetaEntity.VERIFICATION_PASS,
        )
        val refined16 = photoMetaDao.getMeta(16L)!!
        assertTrue(refined16.isFavorite)
        assertEquals(listOf("KeepTag"), KeepsakeRepository.parseTags(refined16.userTags))
        assertEquals(PhotoMetaEntity.VERIFICATION_PASS, refined16.verificationState)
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

    override suspend fun getAllMetaOnce(): List<PhotoMetaEntity> =
        rows.value.values.toList()

    override suspend fun getIndexedMediaStoreIds(): List<Long> =
        rows.value.values.filter { it.updatedAt > 0L }.map { it.mediaStoreId }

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

    override suspend fun resetAllUpdatedTimestamps() {
        rows.value = rows.value.mapValues { (_, meta) -> meta.copy(updatedAt = 0L) }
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
