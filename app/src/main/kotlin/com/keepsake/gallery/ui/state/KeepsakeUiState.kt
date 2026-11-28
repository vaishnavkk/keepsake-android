package com.keepsake.gallery.ui.state

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoExif
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory

enum class KeepsakeTab(val headerTitle: String) {
    GALLERY("GALLERY"),
    ALBUMS("ALBUMS"),
    SETTINGS("SETTINGS"),
    ALBUM_DETAIL("ALBUM"),
}

enum class GalleryFilterTag(val label: String) {
    ALL("All"),
    THIS_WEEK("This Week"),
    LANDSCAPE("Landscape"),
    PORTRAIT("Portrait"),
    DOWNLOADS("Downloads"),
    SCREENSHOTS("Screenshots"),
}

enum class ReminderFrequency(val label: String, val scheduleSummary: String) {
    DAILY("Daily", "Every day at 9:00 AM"),
    WEEKEND("Weekend", "Sat & Sun at 10:00 AM"),
}

@Immutable
data class AlbumDetailTarget(
    val title: String,
    val subtitle: String,
    val photos: List<PhotoItem>,
)

@Immutable
data class LightboxSession(
    val photos: List<PhotoItem>,
    val initialIndex: Int,
)

@Immutable
data class KeepsakeUiState(
    val isDarkTheme: Boolean = false,
    val activeTab: KeepsakeTab = KeepsakeTab.GALLERY,
    val previousNonSettingsTab: KeepsakeTab = KeepsakeTab.GALLERY,
    val gridColumns: Int = 3,
    val quickDensityOpen: Boolean = false,
    val showTagFilterBar: Boolean = true,
    val activeFilterTag: GalleryFilterTag = GalleryFilterTag.ALL,
    val albumSearchQuery: String = "",
    val reminderEnabled: Boolean = true,
    val reminderFrequency: ReminderFrequency = ReminderFrequency.DAILY,
    val reminderTimeLabel: String = "9:00 AM",
    val hasMediaPermission: Boolean = false,
    val isLoadingPhotos: Boolean = false,
    val allPhotos: List<PhotoItem> = emptyList(),
    val deviceFolders: List<AlbumCollection> = emptyList(),
    val placeholderAlbums: List<AlbumCollection> = emptyList(),
    val albumDetailTarget: AlbumDetailTarget? = null,
    val showCreateAlbumDialog: Boolean = false,
    val lightboxSession: LightboxSession? = null,
    val selectedFilterByPhotoId: Map<Long, FilterPreset> = emptyMap(),
    val exifCache: Map<Long, PhotoExif> = emptyMap(),
    val toastMessage: String? = null,
) {
    val filteredGalleryPhotos: List<PhotoItem>
        get() = when (activeFilterTag) {
            GalleryFilterTag.ALL -> allPhotos
            GalleryFilterTag.THIS_WEEK -> {
                val oneWeekAgoSec = (System.currentTimeMillis() / 1000L) - (7L * 24L * 3600L)
                allPhotos.filter { it.dateAddedSeconds >= oneWeekAgoSec }
            }
            GalleryFilterTag.LANDSCAPE -> allPhotos.filter { it.isLandscape }
            GalleryFilterTag.PORTRAIT -> allPhotos.filter { it.isPortrait }
            GalleryFilterTag.DOWNLOADS -> allPhotos.filter {
                it.bucketName.contains("download", ignoreCase = true) ||
                    it.relativePath.contains("download", ignoreCase = true)
            }
            GalleryFilterTag.SCREENSHOTS -> allPhotos.filter {
                it.bucketName.contains("screenshot", ignoreCase = true) ||
                    it.relativePath.contains("screenshot", ignoreCase = true)
            }
        }

    fun countForFilter(tag: GalleryFilterTag): Int {
        return when (tag) {
            GalleryFilterTag.ALL -> allPhotos.size
            GalleryFilterTag.THIS_WEEK -> {
                val oneWeekAgoSec = (System.currentTimeMillis() / 1000L) - (7L * 24L * 3600L)
                allPhotos.count { it.dateAddedSeconds >= oneWeekAgoSec }
            }
            GalleryFilterTag.LANDSCAPE -> allPhotos.count { it.isLandscape }
            GalleryFilterTag.PORTRAIT -> allPhotos.count { it.isPortrait }
            GalleryFilterTag.DOWNLOADS -> allPhotos.count {
                it.bucketName.contains("download", ignoreCase = true) ||
                    it.relativePath.contains("download", ignoreCase = true)
            }
            GalleryFilterTag.SCREENSHOTS -> allPhotos.count {
                it.bucketName.contains("screenshot", ignoreCase = true) ||
                    it.relativePath.contains("screenshot", ignoreCase = true)
            }
        }
    }

    fun photosForVibe(vibe: VibeCategory): List<PhotoItem> =
        allPhotos.filter { it.vibeCategory == vibe }

    val memoryEchoPhoto: PhotoItem?
        get() = allPhotos.lastOrNull()?.takeIf { allPhotos.size > 4 } ?: allPhotos.firstOrNull()

    fun coverUriForVibe(vibe: VibeCategory): Uri? = photosForVibe(vibe).firstOrNull()?.uri
}
