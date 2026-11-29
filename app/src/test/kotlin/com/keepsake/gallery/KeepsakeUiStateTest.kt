package com.keepsake.gallery

import com.keepsake.gallery.data.local.PhotoMetaEntity
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import com.keepsake.gallery.ui.state.KeepsakeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KeepsakeUiStateTest {

    private fun samplePhoto(
        id: Long,
        bucket: String = "Camera",
        width: Int = 4000,
        height: Int = 3000,
        vibe: VibeCategory = VibeCategory.LANDSCAPE,
    ) = PhotoItem(
        id = id,
        uriString = "content://media/external/images/media/$id",
        displayName = "IMG_$id.jpg",
        dateAddedSeconds = System.currentTimeMillis() / 1000L,
        dateTakenMillis = System.currentTimeMillis(),
        bucketId = 1L,
        bucketName = bucket,
        relativePath = "DCIM/$bucket/",
        width = width,
        height = height,
        sizeBytes = 1024L,
        mimeType = "image/jpeg",
        vibeCategory = vibe,
    )

    @Test
    fun galleryFilterTags_filterByRoomMetaTagsAndExcludeSuppressedFromHappy() {
        val photos = listOf(
            samplePhoto(1L),
            samplePhoto(2L),
            samplePhoto(3L),
        )
        val metaMap = mapOf(
            1L to PhotoMetaEntity(mediaStoreId = 1L, userTags = "Happy,Friends"),
            2L to PhotoMetaEntity(mediaStoreId = 2L, userTags = "Happy", isSuppressed = true),
            3L to PhotoMetaEntity(mediaStoreId = 3L, userTags = "Sunset,Landscape"),
        )
        val memoriesState = KeepsakeUiState(
            allPhotos = photos,
            photoMetaById = metaMap,
            activeFilterTag = KeepsakeUiState.FILTER_ALL,
            memoriesOnlyEnabled = true,
        )
        assertEquals(listOf(1L, 3L), memoriesState.filteredGalleryPhotos.map { it.id })

        val allState = memoriesState.copy(memoriesOnlyEnabled = false)
        assertEquals(3, allState.filteredGalleryPhotos.size)

        val happyState = allState.copy(activeFilterTag = "Happy")
        assertEquals(listOf(1L), happyState.filteredGalleryPhotos.map { it.id })

        val customTagState = allState.copy(activeFilterTag = "Sunset")
        assertEquals(listOf(3L), customTagState.filteredGalleryPhotos.map { it.id })
        assertEquals(1, allState.suppressedCount)
    }

    @Test
    fun memoryEcho_excludesSuppressedPhotos() {
        val photos = listOf(samplePhoto(10L), samplePhoto(20L))
        val state = KeepsakeUiState(
            allPhotos = photos,
            photoMetaById = mapOf(
                10L to PhotoMetaEntity(mediaStoreId = 10L, userTags = "Happy", isSuppressed = true),
                20L to PhotoMetaEntity(mediaStoreId = 20L, userTags = "Landscape", isSuppressed = false),
            ),
        )
        assertEquals(20L, state.memoryEchoPhoto?.id)
    }

    @Test
    fun filterPresets_produceExpectedMatrices() {
        assertNull(FilterPreset.ORIGINAL.toColorMatrix())
        assertNotNull(FilterPreset.WARM_FILM.toColorMatrix())
        assertNotNull(FilterPreset.CRISP_BW.toColorMatrix())
        assertNotNull(FilterPreset.SOFT_MATTE.toColorMatrix())
    }
}
