package com.keepsake.gallery.ui.state

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Size
import com.keepsake.gallery.KeepsakeApplication
import com.keepsake.gallery.ai.VibeIndexingWorker
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.local.AlbumPhotoCrossRef
import com.keepsake.gallery.data.local.CustomAlbumEntity
import com.keepsake.gallery.data.local.PhotoMetaEntity
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.CustomAlbumSummary
import com.keepsake.gallery.data.model.FilterPreset
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import com.keepsake.gallery.reminders.ReminderCadence
import com.keepsake.gallery.reminders.ReminderPreferences
import com.keepsake.gallery.reminders.ReminderScheduler
import com.keepsake.gallery.reminders.ReminderSettings
import com.keepsake.gallery.ui.components.buildThumbnailRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
class KeepsakeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: KeepsakeRepository = (application as KeepsakeApplication).repository
    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val initialReminder = ReminderPreferences.load(application)
    private var pendingDeepLinkMediaId: Long? = null

    private val _uiState = MutableStateFlow(
        KeepsakeUiState(
            isDarkTheme = prefs.getBoolean(KEY_DARK_THEME, false),
            gridColumns = prefs.getInt(KEY_GRID_COLUMNS, 3).coerceIn(3, 10),
            showTagFilterBar = prefs.getBoolean(KEY_SHOW_TAG_BAR, true),
            memoriesOnlyEnabled = prefs.getBoolean(KEY_MEMORIES_ONLY, true),
            reminderEnabled = initialReminder.remindersEnabled,
            reminderCadence = initialReminder.reminderCadence,
            reminderHour = initialReminder.reminderHour,
            reminderMinute = initialReminder.reminderMinute,
        )
    )
    val uiState: StateFlow<KeepsakeUiState> = _uiState.asStateFlow()

    private val devicePhotosFlow = MutableStateFlow<List<PhotoItem>>(emptyList())
    private var refreshJob: Job? = null

    private data class CombinedArchiveData(
        val metaById: Map<Long, PhotoMetaEntity>,
        val summaries: List<CustomAlbumSummary>,
        val photos: List<PhotoItem>,
        val deviceFolders: List<AlbumCollection>,
    )

    init {
        viewModelScope.launch {
            combine(
                devicePhotosFlow,
                repository.allPhotoMeta.debounce(400L),
                repository.customAlbums,
                repository.albumCrossRefs,
            ) { photos, metaList, albums, crossRefs ->
                val metaById = metaList.associateBy { it.mediaStoreId }
                val photoById = photos.associateBy { it.id }
                val refsByAlbum = crossRefs.groupBy { it.albumId }
                val summaries = buildAlbumSummaries(albums, refsByAlbum, photoById)
                val folders = repository.buildDeviceFolders(photos)
                CombinedArchiveData(
                    metaById = metaById,
                    summaries = summaries,
                    photos = photos,
                    deviceFolders = folders,
                )
            }.flowOn(Dispatchers.Default).collect { combined ->
                _uiState.update { state ->
                    val updatedDetail = state.albumDetailTarget?.let { target ->
                        if (target.kind == AlbumDetailKind.CUSTOM) {
                            val matchingAlbum = combined.summaries.firstOrNull { it.id == target.customAlbumId }
                            if (matchingAlbum != null) {
                                target.copy(title = matchingAlbum.name)
                            } else {
                                null
                            }
                        } else {
                            target
                        }
                    }
                    val nextTab = if (state.activeTab == KeepsakeTab.ALBUM_DETAIL && updatedDetail == null) {
                        KeepsakeTab.ALBUMS
                    } else {
                        state.activeTab
                    }
                    val validFilter = if (
                        state.activeFilterTag == KeepsakeUiState.FILTER_ALL ||
                        KeepsakeRepository.PRESET_TAGS.any { it.equals(state.activeFilterTag, ignoreCase = true) } ||
                        combined.metaById.values.any { m ->
                            KeepsakeRepository.effectiveTags(m).any { it.equals(state.activeFilterTag, ignoreCase = true) }
                        }
                    ) {
                        state.activeFilterTag
                    } else {
                        KeepsakeUiState.FILTER_ALL
                    }

                    state.copy(
                        allPhotos = combined.photos,
                        photoMetaById = combined.metaById,
                        customAlbums = combined.summaries,
                        deviceFolders = combined.deviceFolders,
                        albumDetailTarget = updatedDetail,
                        activeTab = nextTab,
                        activeFilterTag = validFilter,
                    )
                }
            }
        }

        viewModelScope.launch {
            var wasRunning = false
            WorkManager.getInstance(application)
                .getWorkInfosForUniqueWorkFlow(VibeIndexingWorker.IMMEDIATE_WORK_NAME)
                .collect { infos ->
                    val info = infos.firstOrNull()
                    val running = info?.state == WorkInfo.State.RUNNING || info?.state == WorkInfo.State.ENQUEUED
                    val processed = info?.progress?.getInt(VibeIndexingWorker.KEY_PROCESSED, 0) ?: 0
                    val total = info?.progress?.getInt(VibeIndexingWorker.KEY_TOTAL, 0) ?: 0
                    _uiState.update {
                        it.copy(
                            isAiScanning = running,
                            aiScanProcessed = if (running) processed else 0,
                            aiScanTotal = if (running) total else 0,
                        )
                    }
                    if (wasRunning && info?.state == WorkInfo.State.SUCCEEDED) {
                        showToast("On-device AI curation updated")
                    }
                    wasRunning = running
                }
        }
    }

    private fun buildAlbumSummaries(
        albums: List<CustomAlbumEntity>,
        refsByAlbum: Map<Long, List<AlbumPhotoCrossRef>>,
        photoById: Map<Long, PhotoItem>,
    ): List<CustomAlbumSummary> {
        return albums.map { album ->
            val refs = refsByAlbum[album.id].orEmpty()
            val presentIds = refs.map { it.mediaStoreId }.filter { photoById.containsKey(it) }
            val coverUri = album.coverMediaStoreId?.let { photoById[it]?.uri }
                ?: presentIds.firstOrNull()?.let { photoById[it]?.uri }
            CustomAlbumSummary(
                id = album.id,
                name = album.name,
                photoCount = presentIds.size,
                coverUri = coverUri,
                photoIds = presentIds,
            )
        }
    }

    fun onPermissionUpdated(granted: Boolean) {
        _uiState.update { it.copy(hasMediaPermission = granted) }
        if (granted) {
            refreshPhotos()
        } else {
            devicePhotosFlow.value = emptyList()
            _uiState.update {
                it.copy(
                    isLoadingPhotos = false,
                    deviceFolders = repository.buildDeviceFolders(emptyList()),
                )
            }
        }
    }

    fun refreshPhotos() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingPhotos = it.allPhotos.isEmpty()) }
            var warmedUp = false
            var firstInstallChecked = false
            repository.observeDevicePhotosChunked(initialChunkSize = 120).collect { chunk ->
                devicePhotosFlow.value = chunk
                _uiState.update { it.copy(isLoadingPhotos = false) }
                if (!warmedUp && chunk.isNotEmpty()) {
                    warmedUp = true
                    warmUpInitialThumbnailsAndEcho(chunk)
                }
                if (!firstInstallChecked && chunk.isNotEmpty()) {
                    firstInstallChecked = true
                    launch(Dispatchers.IO) {
                        if (repository.getIndexedMediaStoreIds().isEmpty()) {
                            VibeIndexingWorker.enqueueImmediateScan(getApplication())
                        }
                    }
                }
                val deepLinkId = pendingDeepLinkMediaId
                if (deepLinkId != null) {
                    val match = chunk.firstOrNull { it.id == deepLinkId }
                    if (match != null) {
                        pendingDeepLinkMediaId = null
                        openLightbox(match, chunk)
                    }
                }
            }
            pendingDeepLinkMediaId = null
        }
    }

    private fun warmUpInitialThumbnailsAndEcho(photos: List<PhotoItem>) {
        val app = getApplication<KeepsakeApplication>()
        val cols = _uiState.value.gridColumns
        val metaById = _uiState.value.photoMetaById
        viewModelScope.launch(Dispatchers.IO) {
            val loader = app.imageLoader
            photos.take(30).forEach { photo ->
                loader.enqueue(buildThumbnailRequest(app, photo, cols))
            }
            KeepsakeRepository.selectMemoryEchoPool(photos, metaById).take(5).forEach { echoPhoto ->
                loader.enqueue(
                    ImageRequest.Builder(app)
                        .data(echoPhoto.uri)
                        .size(Size(1080, 1080))
                        .precision(Precision.INEXACT)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build()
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

    fun toggleMemoriesOnly() {
        val next = !_uiState.value.memoriesOnlyEnabled
        prefs.edit().putBoolean(KEY_MEMORIES_ONLY, next).apply()
        _uiState.update { it.copy(memoriesOnlyEnabled = next) }
    }

    fun selectFilterTag(tag: String) {
        _uiState.update { it.copy(activeFilterTag = tag) }
    }

    fun updateAlbumSearch(query: String) {
        _uiState.update { it.copy(albumSearchQuery = query) }
    }

    fun openVibeCollection(vibe: VibeCategory) {
        val subtitle = if (vibe == VibeCategory.HAPPY) "Good Vibes Collection" else "Vibe Collection"
        val title = if (vibe == VibeCategory.HAPPY) "Good Vibes" else vibe.displayName
        _uiState.update {
            it.copy(
                activeTab = KeepsakeTab.ALBUM_DETAIL,
                albumDetailTarget = AlbumDetailTarget(
                    kind = AlbumDetailKind.VIBE,
                    title = title,
                    subtitle = subtitle,
                    vibeCategory = vibe,
                ),
            )
        }
    }

    fun openDeviceFolder(album: AlbumCollection) {
        _uiState.update {
            it.copy(
                activeTab = KeepsakeTab.ALBUM_DETAIL,
                albumDetailTarget = AlbumDetailTarget(
                    kind = AlbumDetailKind.DEVICE,
                    title = album.name,
                    subtitle = "Device Folder",
                    folderKey = album.folderKey,
                ),
            )
        }
    }

    fun openCustomAlbum(album: CustomAlbumSummary) {
        _uiState.update {
            it.copy(
                activeTab = KeepsakeTab.ALBUM_DETAIL,
                albumDetailTarget = AlbumDetailTarget(
                    kind = AlbumDetailKind.CUSTOM,
                    title = album.name,
                    subtitle = "Custom Album",
                    customAlbumId = album.id,
                ),
            )
        }
    }

    fun navigateBackFromAlbumDetail() {
        selectTab(KeepsakeTab.ALBUMS)
    }

    fun openCreateAlbumDialog(show: Boolean, attachPhotoId: Long? = null) {
        _uiState.update {
            it.copy(
                showCreateAlbumDialog = show,
                createAlbumForPhotoId = if (show) attachPhotoId else null,
            )
        }
    }

    fun createCustomAlbum(name: String, attachPhotoId: Long? = null) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            repository.createAlbum(trimmed, initialMediaStoreId = attachPhotoId)
            _uiState.update {
                it.copy(
                    showCreateAlbumDialog = false,
                    createAlbumForPhotoId = null,
                    undoSuppressPhotoId = null,
                    toastMessage = if (attachPhotoId != null) {
                        "Created \"$trimmed\" & added photo"
                    } else {
                        "Created album \"$trimmed\""
                    },
                )
            }
        }
    }

    fun renameCustomAlbum(albumId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            repository.renameAlbum(albumId, trimmed)
            showToast("Renamed album to \"$trimmed\"")
        }
    }

    fun deleteCustomAlbum(albumId: Long) {
        viewModelScope.launch {
            repository.deleteAlbum(albumId)
            _uiState.update {
                it.copy(
                    albumDetailTarget = null,
                    activeTab = KeepsakeTab.ALBUMS,
                    undoSuppressPhotoId = null,
                    toastMessage = "Album deleted",
                )
            }
        }
    }

    fun togglePhotoInAlbum(albumId: Long, albumName: String, mediaStoreId: Long) {
        viewModelScope.launch {
            val added = repository.togglePhotoInAlbum(albumId, mediaStoreId)
            showToast(if (added) "Added to $albumName" else "Removed from $albumName")
        }
    }

    fun removePhotoFromAlbum(albumId: Long, mediaStoreId: Long) {
        viewModelScope.launch {
            repository.removePhotoFromAlbum(albumId, mediaStoreId)
            showToast("Removed from album")
        }
    }

    fun toggleUserTag(mediaStoreId: Long, tag: String) {
        viewModelScope.launch {
            repository.toggleUserTag(mediaStoreId, tag)
        }
    }

    fun addUserTag(mediaStoreId: Long, tag: String) {
        val trimmed = tag.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            repository.addUserTag(mediaStoreId, trimmed)
            showToast("Tagged \"$trimmed\"")
        }
    }

    fun removeUserTag(mediaStoreId: Long, tag: String) {
        viewModelScope.launch {
            repository.removeUserTag(mediaStoreId, tag)
        }
    }

    fun suppressPhoto(mediaStoreId: Long) {
        viewModelScope.launch {
            repository.setSuppressed(mediaStoreId, suppressed = true)
            _uiState.update {
                it.copy(
                    undoSuppressPhotoId = mediaStoreId,
                    toastMessage = "Hidden from Good Vibes & Memory Echo",
                )
            }
        }
    }

    fun restorePhoto(mediaStoreId: Long) {
        viewModelScope.launch {
            repository.setSuppressed(mediaStoreId, suppressed = false)
            _uiState.update {
                it.copy(
                    undoSuppressPhotoId = null,
                    toastMessage = "Restored to Good Vibes",
                )
            }
        }
    }

    fun undoSuppression() {
        val photoId = _uiState.value.undoSuppressPhotoId ?: return
        restorePhoto(photoId)
    }

    fun toggleFavorite(mediaStoreId: Long) {
        viewModelScope.launch {
            val isFav = repository.toggleFavorite(mediaStoreId)
            showToast(if (isFav) "Added to Favorites" else "Removed from Favorites")
        }
    }

    fun setReminderEnabled(enabled: Boolean) {
        val current = _uiState.value
        val nextSettings = ReminderSettings(
            remindersEnabled = enabled,
            reminderCadence = current.reminderCadence,
            reminderHour = current.reminderHour,
            reminderMinute = current.reminderMinute,
        )
        ReminderPreferences.save(getApplication(), nextSettings)
        ReminderScheduler.scheduleNext(getApplication(), nextSettings, replaceExisting = true)
        _uiState.update { it.copy(reminderEnabled = enabled) }
    }

    fun setReminderCadence(cadence: ReminderCadence) {
        val current = _uiState.value
        val defaultHour = if (cadence == ReminderCadence.DAILY) 9 else 10
        val nextSettings = ReminderSettings(
            remindersEnabled = current.reminderEnabled,
            reminderCadence = cadence,
            reminderHour = defaultHour,
            reminderMinute = 0,
        )
        ReminderPreferences.save(getApplication(), nextSettings)
        ReminderScheduler.scheduleNext(getApplication(), nextSettings, replaceExisting = true)
        _uiState.update {
            it.copy(
                reminderCadence = cadence,
                reminderHour = defaultHour,
                reminderMinute = 0,
            )
        }
    }

    fun setReminderTime(hour: Int, minute: Int) {
        val current = _uiState.value
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val nextSettings = ReminderSettings(
            remindersEnabled = current.reminderEnabled,
            reminderCadence = current.reminderCadence,
            reminderHour = safeHour,
            reminderMinute = safeMinute,
        )
        ReminderPreferences.save(getApplication(), nextSettings)
        ReminderScheduler.scheduleNext(getApplication(), nextSettings, replaceExisting = true)
        _uiState.update {
            it.copy(
                reminderHour = safeHour,
                reminderMinute = safeMinute,
            )
        }
    }

    fun sendTestReminder() {
        if (!_uiState.value.hasMediaPermission) {
            showToast("Grant photo access to test memory reminders")
            return
        }
        ReminderScheduler.sendTestReminderNow(getApplication())
        showToast("Sending test memory notification...")
    }

    fun openPhotoFromReminderIntent(mediaStoreId: Long) {
        if (mediaStoreId <= 0L) return
        val photos = devicePhotosFlow.value
        val match = photos.firstOrNull { it.id == mediaStoreId }
        if (match != null) {
            pendingDeepLinkMediaId = null
            openLightbox(match, photos)
        } else {
            pendingDeepLinkMediaId = mediaStoreId
        }
    }

    fun openLightbox(photo: PhotoItem, list: List<PhotoItem>) {
        val safeList = when {
            list.any { it.id == photo.id } -> list
            _uiState.value.allPhotos.any { it.id == photo.id } -> _uiState.value.allPhotos
            else -> listOf(photo)
        }
        val index = safeList.indexOfFirst { it.id == photo.id }.coerceAtLeast(0)
        _uiState.update {
            it.copy(
                lightboxSession = LightboxSession(
                    photos = safeList,
                    targetMediaStoreId = photo.id,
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
            val exif = repository.loadExifForPhoto(photo) ?: return@launch
            _uiState.update { state ->
                state.copy(exifCache = state.exifCache + (photo.id to exif))
            }
        }
    }

    fun showToast(message: String) {
        _uiState.update {
            it.copy(
                undoSuppressPhotoId = null,
                toastMessage = message,
            )
        }
    }

    fun clearToast() {
        _uiState.update {
            it.copy(
                undoSuppressPhotoId = null,
                toastMessage = null,
            )
        }
    }

    fun triggerAiScanNow() {
        if (_uiState.value.isAiScanning) return
        if (!_uiState.value.hasMediaPermission) {
            showToast("Grant photo access to scan memories")
            return
        }
        _uiState.update {
            it.copy(
                isAiScanning = true,
                aiScanProcessed = 0,
                aiScanTotal = it.allPhotos.size,
            )
        }
        VibeIndexingWorker.enqueueImmediateScan(getApplication())
    }

    fun triggerRescanAll() {
        if (_uiState.value.isAiScanning) return
        if (!_uiState.value.hasMediaPermission) {
            showToast("Grant photo access to scan memories")
            return
        }
        viewModelScope.launch {
            repository.resetAiScanTimestamps()
            _uiState.update {
                it.copy(
                    isAiScanning = true,
                    aiScanProcessed = 0,
                    aiScanTotal = it.allPhotos.size,
                )
            }
            VibeIndexingWorker.enqueueRescanAll(getApplication())
        }
    }

    companion object {
        private const val PREFS_NAME = "keepsake_prefs_m1"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_GRID_COLUMNS = "grid_columns"
        private const val KEY_SHOW_TAG_BAR = "show_tag_bar"
        private const val KEY_MEMORIES_ONLY = "memories_only"
    }
}
