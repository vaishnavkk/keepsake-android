package com.keepsake.gallery

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.keepsake.gallery.ai.VibeIndexingWorker
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.MediaStoreRepository
import com.keepsake.gallery.data.local.KeepsakeDatabase
import com.keepsake.gallery.reminders.MemoryReminderWorker
import com.keepsake.gallery.reminders.ReminderScheduler
import com.keepsake.gallery.ui.components.MediaStoreThumbnailFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Configures a shared Coil ImageLoader, lazy Room-backed KeepsakeRepository,
 * and periodic battery-safe on-device AI curation.
 */
class KeepsakeApplication : Application(), ImageLoaderFactory {

    val database: KeepsakeDatabase by lazy { KeepsakeDatabase.getInstance(this) }

    val repository: KeepsakeRepository by lazy {
        KeepsakeRepository(
            mediaStoreRepository = MediaStoreRepository(applicationContext),
            photoMetaDao = database.photoMetaDao(),
            customAlbumDao = database.customAlbumDao(),
        )
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        MemoryReminderWorker.ensureNotificationChannel(this)
        ReminderScheduler.scheduleNext(this, replaceExisting = false)
        appScope.launch {
            val deviceIds = repository.getDevicePhotoIds()
            if (deviceIds.isNotEmpty()) {
                val indexedIds = repository.getIndexedMediaStoreIds().toHashSet()
                if (deviceIds.any { it !in indexedIds }) {
                    VibeIndexingWorker.schedulePeriodic(this@KeepsakeApplication)
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(MediaStoreThumbnailFetcher.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("keepsake_image_cache"))
                    .maxSizeBytes(128L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .build()
    }
}
