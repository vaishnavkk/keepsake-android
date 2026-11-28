package com.keepsake.gallery

import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import com.keepsake.gallery.ui.state.GalleryFilterTag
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
    fun filterTags_filterByBucketAndOrientation() {
        val photos = listOf(
            samplePhoto(1L, bucket = "Downloads", width = 1200, height = 800),
            samplePhoto(2L, bucket = "Screenshots", width = 1080, height = 2400),
            samplePhoto(3L, bucket = "Camera", width = 3000, height = 4000),
        )
        val state = KeepsakeUiState(
            allPhotos = photos,
            activeFilterTag = GalleryFilterTag.DOWNLOADS,
        )
        assertEquals(1, state.filteredGalleryPhotos.size)
        assertEquals(1L, state.filteredGalleryPhotos.first().id)

        val portraitState = state.copy(activeFilterTag = GalleryFilterTag.PORTRAIT)
        assertEquals(2, portraitState.filteredGalleryPhotos.size)
    }

    @Test
    fun filterPresets_produceExpectedMatrices() {
        assertNull(FilterPreset.ORIGINAL.toColorMatrix())
        assertNotNull(FilterPreset.WARM_FILM.toColorMatrix())
        assertNotNull(FilterPreset.CRISP_BW.toColorMatrix())
        assertNotNull(FilterPreset.SOFT_MATTE.toColorMatrix())
    }
}
