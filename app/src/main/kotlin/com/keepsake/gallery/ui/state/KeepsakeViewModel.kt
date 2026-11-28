package com.keepsake.gallery.ui.state

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class KeepsakeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = MediaStoreRepository(application.applicationContext)
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        KeepsakeUiState(
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, false),
            gridColumns = prefs.getInt(KEY_GRID_COLUMNS, 3).coerceIn(3, 10),
            showTagFilterBar = prefs.getBoolean(KEY_SHOW_TAG_BAR, true),
            reminderEnabled = prefs.getBoolean(KEY_REMINDER_ENABLED, true),
            reminderFrequency = if (prefs.getString(KEY_REMINDER_FREQ, "DAILY") == "WEEKEND") {
                ReminderFrequency.WEEKEND
            } else {
                ReminderFrequency.DAILY
            },
            reminderTimeLabel = prefs.getString(KEY_REMINDER_TIME, "9:00 AM") ?: "9:00 AM",
        )
    )
    val uiState: StateFlow<KeepsakeUiState> = _uiState.asStateFlow()

    fun onPermissionUpdated(granted: Boolean) {
        _uiState.update { it.copy(hasMediaPermission = granted) }
        if (granted) {
            refreshPhotos()
        } else {
            _uiState.update {
                it.copy(
                    isLoadingPhotos = false,
                    allPhotos = emptyList(),
                    deviceFolders = repository.buildDeviceFolders(emptyList()),
                )
            }
        }
    }

    fun refreshPhotos() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPhotos = true) }
            val loaded = repository.loadDevicePhotos()
            val folders = repository.buildDeviceFolders(loaded)
            _uiState.update { state ->
                state.copy(
                    isLoadingPhotos = false,
                    allPhotos = loaded,
                    deviceFolders = folders,
                )
            }
        }
    }

    fun selectTab(tab: KeepsakeTab) {
        _uiState.update { state ->
            val nextPrev = if (tab != KeepsakeTab.SETTINGS && tab != KeepsakeTab.ALBUM_DETAIL) {
                tab
            } else {
                state.previousNonSettingsTab
            }
            state.copy(
                activeTab = tab,
                previousNonSettingsTab = nextPrev,
                quickDensityOpen = if (tab == KeepsakeTab.GALLERY) state.quickDensityOpen else false,
                albumDetailTarget = if (tab == KeepsakeTab.ALBUM_DETAIL) state.albumDetailTarget else null,
            )
        }
    }

    fun toggleSettings() {
        val current = _uiState.value
        if (current.activeTab == KeepsakeTab.SETTINGS) {
            selectTab(current.previousNonSettingsTab)
        } else {
            selectTab(KeepsakeTab.SETTINGS)
        }
    }

    fun setDarkTheme(dark: Boolean) {
        prefs.edit().putBoolean(KEY_DARK_THEME, dark).apply()
        _uiState.update { it.copy(isDarkTheme = dark) }
    }

    fun setGridColumns(cols: Int) {
        val clamped = cols.coerceIn(3, 10)
        prefs.edit().putInt(KEY_GRID_COLUMNS, clamped).apply()
        _uiState.update { it.copy(gridColumns = clamped) }
    }

    fun toggleQuickDensity() {
        _uiState.update { it.copy(quickDensityOpen = !it.quickDensityOpen) }
    }

    fun setShowTagFilterBar(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_TAG_BAR, show).apply()
        _uiState.update { it.copy(showTagFilterBar = show) }
    }

    fun selectFilterTag(tag: GalleryFilterTag) {
        _uiState.update { it.copy(activeFilterTag = tag) }
    }

    fun updateAlbumSearch(query: String) {
        _uiState.update { it.copy(albumSearchQuery = query) }
    }

    fun openVibeCollection(vibe: VibeCategory) {
        val photos = _uiState.value.photosForVibe(vibe)
        _uiState.update {
            it.copy(
                activeTab = KeepsakeTab.ALBUM_DETAIL,
                albumDetailTarget = AlbumDetailTarget(
                    title = vibe.displayName,
                    subtitle = "Vibe Collection",
                    photos = photos,
                ),
            )
        }
    }

    fun openDeviceOrCustomAlbum(album: AlbumCollection) {
        val photos = if (album.isDeviceFolder && album.folderKey != null) {
            _uiState.value.allPhotos.filter {
                MediaStoreRepository.normalizeDeviceBucket(it) == album.folderKey
            }
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                activeTab = KeepsakeTab.ALBUM_DETAIL,
                albumDetailTarget = AlbumDetailTarget(
                    title = album.name,
                    subtitle = if (album.isDeviceFolder) "Device Folder" else "Curated Placeholder",
                    photos = photos,
                ),
            )
        }
    }

    fun navigateBackFromAlbumDetail() {
        selectTab(KeepsakeTab.ALBUMS)
    }

    fun openCreateAlbumDialog(show: Boolean) {
        _uiState.update { it.copy(showCreateAlbumDialog = show) }
    }

    fun createPlaceholderAlbum(name: String, tag: String) {
        val trimmedName = name.trim()
        if (trimmedName.isBlank()) return
        val trimmedTag = tag.trim().ifBlank { "Curated" }
        val newAlbum = AlbumCollection(
            id = "placeholder-${System.currentTimeMillis()}",
            name = trimmedName,
            tag = trimmedTag,
            isDeviceFolder = false,
            isAccentTag = true,
            photoCount = 0,
        )
        _uiState.update {
            it.copy(
                placeholderAlbums = listOf(newAlbum) + it.placeholderAlbums,
                showCreateAlbumDialog = false,
                toastMessage = "Created album \"$trimmedName\" (UI placeholder)",
            )
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply()
        _uiState.update { it.copy(reminderEnabled = enabled) }
    }

    fun setReminderFrequency(freq: ReminderFrequency) {
        val nextTime = if (freq == ReminderFrequency.DAILY) "9:00 AM" else "10:00 AM"
        prefs.edit()
            .putString(KEY_REMINDER_FREQ, freq.name)
            .putString(KEY_REMINDER_TIME, nextTime)
            .apply()
        _uiState.update {
            it.copy(
                reminderFrequency = freq,
                reminderTimeLabel = nextTime,
            )
        }
    }

    fun cycleReminderTime() {
        val options = listOf("8:00 AM", "9:00 AM", "10:00 AM", "6:00 PM", "8:30 PM")
        val currentIdx = options.indexOf(_uiState.value.reminderTimeLabel)
        val next = options[(currentIdx + 1) % options.size]
        prefs.edit().putString(KEY_REMINDER_TIME, next).apply()
        _uiState.update { it.copy(reminderTimeLabel = next) }
    }

    fun openLightbox(photo: PhotoItem, list: List<PhotoItem>) {
        val safeList = if (list.isEmpty()) listOf(photo) else list
        val index = safeList.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        _uiState.update {
            it.copy(
                lightboxSession = LightboxSession(
                    photos = safeList,
                    initialIndex = index,
                )
            )
        }
        ensureExifLoaded(photo)
    }

    fun closeLightbox() {
        _uiState.update { it.copy(lightboxSession = null) }
    }

    fun selectFilterPreset(photoId: Long, preset: FilterPreset) {
        _uiState.update { state ->
            state.copy(
                selectedFilterByPhotoId = state.selectedFilterByPhotoId + (photoId to preset)
            )
        }
    }

    fun ensureExifLoaded(photo: PhotoItem) {
        if (_uiState.value.exifCache.containsKey(photo.id)) return
        viewModelScope.launch {
            val exif = repository.loadExifForPhoto(photo)
            _uiState.update { state ->
                state.copy(exifCache = state.exifCache + (photo.id to exif))
            }
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    companion object {
        private const val PREFS_NAME = "keepsake_prefs_m1"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_SHOW_TAG_BAR = "show_tag_bar"
        private const val KEY_REMINDER_ENABLED = "reminder_enabled"
        private const val KEY_REMINDER_FREQ = "reminder_freq"
        private const val KEY_REMINDER_TIME = "reminder_time"
    }
}
