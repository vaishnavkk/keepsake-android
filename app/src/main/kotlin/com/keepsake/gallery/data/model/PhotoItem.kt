package com.keepsake.gallery.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ColorMatrix

/**
 * Represents a device image loaded from Android MediaStore.
 */
@Immutable
data class PhotoItem(
    val id: Long,
    val uriString: String,
    val displayName: String,
    val dateAddedSeconds: Long,
    val dateTakenMillis: Long,
    val bucketId: Long,
    val bucketName: String,
    val relativePath: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val vibeCategory: VibeCategory,
) {
    val mediaStoreId: Long
        get() = id

    val uri: Uri
        get() = Uri.parse(uriString)

    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height.toFloat() else 1f

    val isLandscape: Boolean
        get() = width > height && width > 0

    val isPortrait: Boolean
        get() = height > width && height > 0
}

/**
 * Lazy-loaded EXIF exposure metadata for the Lightbox Info sheet and pill.
 */
@Immutable
data class PhotoExif(
    val camera: String,
    val lens: String,
    val exposureSummary: String,
    val resolution: String,
    val folderName: String,
    val fileName: String,
    val dateFormatted: String,
)

/**
 * Milestone 2 Vibe Collections (Happy / Good Vibes, Friends, Landscape, Solo, Abstract).
 */
enum class VibeCategory(val displayName: String) {
    HAPPY("Happy"),
    FRIENDS("Friends"),
    LANDSCAPE("Landscape"),
    SOLO("Solo"),
    ABSTRACT("Abstract"),
}

/**
 * Custom Room album summary with live cover and photo count.
 */
@Immutable
data class CustomAlbumSummary(
    val id: Long,
    val name: String,
    val photoCount: Int,
    val coverUri: Uri? = null,
    val photoIds: List<Long> = emptyList(),
)

/**
 * Device folder descriptor shown in Albums tab.
 */
@Immutable
data class AlbumCollection(
    val id: String,
    val name: String,
    val tag: String,
    val isDeviceFolder: Boolean,
    val isAccentTag: Boolean = false,
    val photoCount: Int,
    val coverUri: Uri? = null,
    val folderKey: String? = null,
)

/**
 * 1-tap Lightbox color filter presets with native Compose ColorMatrix transforms.
 */
enum class FilterPreset(
    val label: String,
    val fullName: String,
) {
    ORIGINAL("Original", "Original Balance"),
    WARM_FILM("Warm Film", "Warm Film (Portra 400)"),
    CRISP_BW("Crisp B&W", "Crisp B&W (Tri-X 400)"),
    SOFT_MATTE("Soft Matte", "Soft Matte Print");

    fun toColorMatrix(): ColorMatrix? {
        return when (this) {
            ORIGINAL -> null
            WARM_FILM -> {
                // Warm sepia undertone + boosted saturation + gentle contrast
                ColorMatrix(
                    floatArrayOf(
                        1.10f, 0.08f, 0.00f, 0f, 8f,
                        0.02f, 1.03f, 0.00f, 0f, 2f,
                        -0.02f, 0.00f, 0.88f, 0f, -6f,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
            }
            CRISP_BW -> {
                // High-contrast monochrome
                val sat = ColorMatrix().apply { setToSaturation(0f) }
                val contrast = 1.24f
                val offset = (-0.5f * contrast + 0.5f) * 255f - 4f
                val cMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, offset,
                        0f, contrast, 0f, 0f, offset,
                        0f, 0f, contrast, 0f, offset,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
                cMatrix.timesAssign(sat)
                cMatrix
            }
            SOFT_MATTE -> {
                // Lifted shadows, slightly reduced contrast and saturation
                val sat = ColorMatrix().apply { setToSaturation(0.84f) }
                val contrast = 0.88f
                val offset = ((-0.5f * contrast + 0.5f) * 255f) + 12f
                val cMatrix = ColorMatrix(
                    floatArrayOf(
                        contrast, 0f, 0f, 0f, offset,
                        0f, contrast, 0f, 0f, offset,
                        0f, 0f, contrast, 0f, offset,
                        0f, 0f, 0f, 1f, 0f,
                    )
                )
                cMatrix.timesAssign(sat)
                cMatrix
            }
        }
    }
}
