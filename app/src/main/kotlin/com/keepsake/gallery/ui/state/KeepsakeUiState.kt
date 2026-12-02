package com.keepsake.gallery.ui.state

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.data.local.PhotoMetaEntity
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.CustomAlbumSummary
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoExif
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import com.keepsake.gallery.reminders.ReminderCadence
import com.keepsake.gallery.reminders.ReminderPreferences

enum class KeepsakeTab(val headerTitle: String) {
    GALLERY("GALLERY"),
    ALBUMS("ALBUMS"),
    SETTINGS("SETTINGS"),
    ALBUM_DETAIL("ALBUM"),
}

enum class AlbumDetailKind {
    VIBE,
    DEVICE,
    CUSTOM,
}

@Immutable
data class AlbumDetailTarget(
    val kind: AlbumDetailKind,
    val title: String,
    val subtitle: String,
    val vibeCategory: VibeCategory? = null,
    val folderKey: String? = null,
    val customAlbumId: Long? = null,
)

@Immutable
data class LightboxSession(
    val photos: List<PhotoItem>,
    val targetMediaStoreId: Long,
    val initialIndex: Int,
    val sessionNonce: Long = System.nanoTime(),
)

@Immutable
data class KeepsakeUiState(
    val isDarkTheme: Boolean = false,
    val activeTab: KeepsakeTab = KeepsakeTab.GALLERY,
    val previousNonSettingsTab: KeepsakeTab = KeepsakeTab.GALLERY,
    val gridColumns: Int = 3,
    val quickDensityOpen: Boolean = false,
    val showTagFilterBar: Boolean = true,
    val memoriesOnlyEnabled: Boolean = true,
    val activeFilterTag: String = FILTER_ALL,
    val albumSearchQuery: String = "",
    val reminderEnabled: Boolean = true,
    val reminderCadence: ReminderCadence = ReminderCadence.DAILY,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val hasMediaPermission: Boolean = false,
    val isLoadingPhotos: Boolean = false,
    val allPhotos: List<PhotoItem> = emptyList(),
    val photoMetaById: Map<Long, PhotoMetaEntity> = emptyMap(),
    val customAlbums: List<CustomAlbumSummary> = emptyList(),
    val deviceFolders: List<AlbumCollection> = emptyList(),
    val albumDetailTarget: AlbumDetailTarget? = null,
    val showCreateAlbumDialog: Boolean = false,
    val createAlbumForPhotoId: Long? = null,
    val lightboxSession: LightboxSession? = null,
    val selectedFilterByPhotoId: Map<Long, FilterPreset> = emptyMap(),
    val exifCache: Map<Long, PhotoExif> = emptyMap(),
    val toastMessage: String? = null,
    val undoSuppressPhotoId: Long? = null,
    val isAiScanning: Boolean = false,
    val aiScanProcessed: Int = 0,
    val aiScanTotal: Int = 0,
) {
    val suppressedCount: Int
        get() = photoMetaById.values.count { it.isSuppressed }

    val analyzedPhotosCount: Int
        get() = allPhotos.count { photo ->
            val meta = photoMetaById[photo.id]
            meta != null && (meta.updatedAt > 0L || meta.aiTags.isNotEmpty() || meta.vibeScore > 0f || meta.isVerifiedGoodVibe)
        }

    val crossVerifiedPhotosCount: Int
        get() = allPhotos.count { photo ->
            val meta = photoMetaById[photo.id]
            meta != null && meta.verificationState != PhotoMetaEntity.VERIFICATION_UNVERIFIED
        }

    val reminderTimeLabel: String
        get() = ReminderPreferences.formatTimeLabel(reminderHour, reminderMinute)

    val suppressedPhotos: List<PhotoItem>
        get() = allPhotos.filter { photoMetaById[it.id]?.isSuppressed == true }

    val availableGalleryTags: List<String>
        get() {
            val seen = LinkedHashMap<String, String>()
            seen["all"] = FILTER_ALL
            KeepsakeRepository.PRESET_TAGS.forEach { seen[it.lowercase()] = it }
            photoMetaById.values.forEach { meta ->
                KeepsakeRepository.effectiveTags(meta).forEach { tag ->
                    val key = tag.lowercase()
                    if (!seen.containsKey(key)) seen[key] = tag
                }
            }
            return seen.values.toList()
        }

    val allCustomTagsInRoom: List<String>
        get() {
            val presetSet = KeepsakeRepository.PRESET_TAGS.map { it.lowercase() }.toSet()
            val seen = LinkedHashMap<String, String>()
            photoMetaById.values.forEach { meta ->
                KeepsakeRepository.effectiveTags(meta).forEach { tag ->
                    val key = tag.lowercase()
                    if (!presetSet.contains(key) && !seen.containsKey(key)) {
                        seen[key] = tag
                    }
                }
            }
            return seen.values.toList()
        }

    val filteredGalleryPhotos: List<PhotoItem>
        get() {
            if (activeFilterTag.equals(FILTER_ALL, ignoreCase = true)) {
                return if (memoriesOnlyEnabled) {
                    allPhotos.filter { KeepsakeRepository.isMemoryFrontPageEligible(photoMetaById[it.id]) }
                } else {
                    allPhotos
                }
            }
            if (activeFilterTag.equals(VibeCategory.HAPPY.displayName, ignoreCase = true)) {
                return photosForVibe(VibeCategory.HAPPY)
            }
            return allPhotos.filter { photo ->
                KeepsakeRepository.effectiveTags(photoMetaById[photo.id])
                    .any { it.equals(activeFilterTag, ignoreCase = true) }
            }
        }

    fun countForFilter(tag: String): Int {
        if (tag.equals(FILTER_ALL, ignoreCase = true)) {
            return if (memoriesOnlyEnabled) {
                allPhotos.count { KeepsakeRepository.isMemoryFrontPageEligible(photoMetaById[it.id]) }
            } else {
                allPhotos.size
            }
        }
        if (tag.equals(VibeCategory.HAPPY.displayName, ignoreCase = true)) {
            return photosForVibe(VibeCategory.HAPPY).size
        }
        return allPhotos.count { photo ->
            KeepsakeRepository.effectiveTags(photoMetaById[photo.id])
                .any { it.equals(tag, ignoreCase = true) }
        }
    }

    fun tagsForPhoto(photoId: Long): List<String> =
        KeepsakeRepository.parseTags(photoMetaById[photoId]?.userTags)

    fun isSuppressed(photoId: Long): Boolean =
        photoMetaById[photoId]?.isSuppressed == true

    fun isFavorite(photoId: Long): Boolean =
        photoMetaById[photoId]?.isFavorite == true

    fun photosForVibe(vibe: VibeCategory): List<PhotoItem> =
        allPhotos.filter { photo ->
            KeepsakeRepository.matchesVibeCollection(vibe, photoMetaById[photo.id])
        }

    fun coverUriForVibe(vibe: VibeCategory): Uri? = photosForVibe(vibe).firstOrNull()?.uri

    fun photosForAlbumDetail(target: AlbumDetailTarget): List<PhotoItem> {
        return when (target.kind) {
            AlbumDetailKind.VIBE -> {
                val vibe = target.vibeCategory ?: return emptyList()
                photosForVibe(vibe)
            }
            AlbumDetailKind.DEVICE -> {
                val folder = target.folderKey ?: return emptyList()
                allPhotos.filter { MediaStoreRepository.normalizeDeviceBucket(it) == folder }
            }
            AlbumDetailKind.CUSTOM -> {
                val album = customAlbums.firstOrNull { it.id == target.customAlbumId } ?: return emptyList()
                val byId = allPhotos.associateBy { it.id }
                album.photoIds.mapNotNull { byId[it] }
            }
        }
    }

    val memoryEchoPhoto: PhotoItem?
        get() = KeepsakeRepository.selectMemoryEchoPhoto(allPhotos, photoMetaById)

    val memoryEchoPool: List<PhotoItem>
        get() = KeepsakeRepository.selectMemoryEchoPool(allPhotos, photoMetaById)

    companion object {
        const val FILTER_ALL = "All"
    }
}
