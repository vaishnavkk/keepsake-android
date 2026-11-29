package com.keepsake.gallery.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.PhotoExif
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * Queries real device images from Android MediaStore and reads EXIF metadata on demand.
 */
class MediaStoreRepository(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    suspend fun loadDevicePhotos(): List<PhotoItem> = withContext(Dispatchers.IO) {
        var latest = emptyList<PhotoItem>()
        observeDevicePhotosChunked(initialChunkSize = Int.MAX_VALUE).collect { latest = it }
        latest
    }

    /**
     * Lightweight MediaStore ID-only query for fast delta scan checks on startup.
     */
    suspend fun getDevicePhotoIds(): List<Long> = withContext(Dispatchers.IO) {
        val ids = mutableListOf<Long>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(MediaStore.Images.Media._ID)
        try {
            contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                while (cursor.moveToNext()) {
                    ids += cursor.getLong(idCol)
                }
            }
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        ids
    }

    /**
     * Streams device photos on [Dispatchers.IO], emitting the first [initialChunkSize] items
     * immediately so the Gallery grid renders fast, then emitting the complete list once loaded.
     */
    fun observeDevicePhotosChunked(initialChunkSize: Int = 120): Flow<List<PhotoItem>> = flow {
        val photos = mutableListOf<PhotoItem>()
        var emittedInitial = false
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.DATE_TAKEN)
            add(MediaStore.Images.Media.BUCKET_ID)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        try {
            contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val dateTakenCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_TAKEN)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val displayName = cursor.getString(nameCol) ?: "IMG_$id.jpg"
                    val dateAdded = cursor.getLong(dateAddedCol)
                    val dateTaken = if (dateTakenCol >= 0) cursor.getLong(dateTakenCol) else 0L
                    val bucketId = if (bucketIdCol >= 0) cursor.getLong(bucketIdCol) else 0L
                    val bucketName = if (bucketNameCol >= 0) {
                        cursor.getString(bucketNameCol).orEmpty().ifBlank { "Camera" }
                    } else {
                        "Camera"
                    }
                    val relativePath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val width = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val height = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else "image/jpeg"

                    val vibe = assignMilestone1Vibe(
                        id = id,
                        width = width,
                        height = height,
                        bucketName = bucketName,
                        displayName = displayName,
                    )

                    photos += PhotoItem(
                        id = id,
                        uriString = contentUri.toString(),
                        displayName = displayName,
                        dateAddedSeconds = dateAdded,
                        dateTakenMillis = if (dateTaken > 0L) dateTaken else dateAdded * 1000L,
                        bucketId = bucketId,
                        bucketName = bucketName,
                        relativePath = relativePath,
                        width = width,
                        height = height,
                        sizeBytes = sizeBytes,
                        mimeType = mimeType,
                        vibeCategory = vibe,
                    )

                    if (!emittedInitial && photos.size >= initialChunkSize) {
                        emittedInitial = true
                        emit(photos.toList())
                    }
                }
            }
        } catch (_: SecurityException) {
            emit(emptyList())
            return@flow
        } catch (_: IllegalArgumentException) {
            emit(emptyList())
            return@flow
        } catch (_: IllegalStateException) {
            emit(emptyList())
            return@flow
        }

        emit(photos.toList())
    }.flowOn(Dispatchers.IO)

    suspend fun loadExifForPhoto(photo: PhotoItem): PhotoExif = withContext(Dispatchers.IO) {
        var make = ""
        var model = ""
        var focal = ""
        var fNumber = ""
        var exposure = ""
        var iso = ""
        var exifDate = ""

        try {
            contentResolver.openInputStream(photo.uri)?.use { stream ->
                val exif = ExifInterface(stream)
                make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
                model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
                focal = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH).orEmpty().trim()
                fNumber = exif.getAttribute(ExifInterface.TAG_F_NUMBER).orEmpty().trim()
                exposure = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME).orEmpty().trim()
                iso = exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY).orEmpty().trim()
                exifDate = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).orEmpty().trim()
            }
        } catch (_: Exception) {
            // Gracefully fall back to MediaStore fields
        }

        val cameraLabel = when {
            model.isNotBlank() && make.isNotBlank() && !model.startsWith(make, ignoreCase = true) -> "$make $model"
            model.isNotBlank() -> model
            make.isNotBlank() -> make
            else -> "Device Camera"
        }

        val parts = mutableListOf<String>()
        formatFocalLength(focal)?.let { parts.add(it) }
        if (fNumber.isNotBlank()) parts.add("ƒ/$fNumber")
        formatExposureTime(exposure)?.let { parts.add(it) }
        if (iso.isNotBlank()) parts.add("ISO $iso")
        val exposureSummary = if (parts.isNotEmpty()) {
            parts.joinToString(" · ")
        } else {
            val mp = if (photo.width > 0 && photo.height > 0) {
                String.format(Locale.US, "%.1f MP", (photo.width * photo.height) / 1_000_000f)
            } else {
                "Archival Print"
            }
            "$mp · ${photo.mimeType.substringAfter('/').uppercase(Locale.US)}"
        }

        val resolution = if (photo.width > 0 && photo.height > 0) {
            "${photo.width} × ${photo.height} · ${photo.mimeType.substringAfter('/').uppercase(Locale.US)}"
        } else {
            photo.mimeType.substringAfter('/').uppercase(Locale.US).ifBlank { "IMAGE" }
        }

        val dateFormatted = exifDate.takeIf { it.isNotBlank() }?.let { raw ->
            parseExifDate(raw)
        } ?: formatTimestamp(photo.dateTakenMillis)

        PhotoExif(
            camera = cameraLabel,
            lens = if (parts.isNotEmpty()) cameraLabel else "Native Optical Capture",
            exposureSummary = exposureSummary,
            resolution = resolution,
            folderName = photo.bucketName,
            fileName = photo.displayName,
            dateFormatted = dateFormatted,
        )
    }

    fun buildDeviceFolders(photos: List<PhotoItem>): List<AlbumCollection> {
        val groupedByBucket = photos.groupBy { normalizeDeviceBucket(it) }

        val downloadsPhotos = groupedByBucket["Downloads"].orEmpty()
        val screenshotsPhotos = groupedByBucket["Screenshots"].orEmpty()

        val coreDeviceFolders = listOf(
            AlbumCollection(
                id = "device-downloads",
                name = "Downloads",
                tag = "Device",
                isDeviceFolder = true,
                photoCount = downloadsPhotos.size,
                coverUri = downloadsPhotos.firstOrNull()?.uri,
                folderKey = "Downloads",
            ),
            AlbumCollection(
                id = "device-screenshots",
                name = "Screenshots",
                tag = "Device",
                isDeviceFolder = true,
                photoCount = screenshotsPhotos.size,
                coverUri = screenshotsPhotos.firstOrNull()?.uri,
                folderKey = "Screenshots",
            ),
        )

        val additionalFolders = groupedByBucket
            .filterKeys { it != "Downloads" && it != "Screenshots" }
            .entries
            .sortedByDescending { it.value.size }
            .mapIndexed { idx, (bucket, list) ->
                val slug = bucket.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-')
                AlbumCollection(
                    id = "folder_${idx}_${slug.ifEmpty { "bucket" }}",
                    name = bucket,
                    tag = "Device",
                    isDeviceFolder = true,
                    photoCount = list.size,
                    coverUri = list.firstOrNull()?.uri,
                    folderKey = bucket,
                )
            }

        return coreDeviceFolders + additionalFolders
    }

    companion object {
        fun normalizeDeviceBucket(photo: PhotoItem): String {
            val bucketLower = photo.bucketName.lowercase(Locale.US)
            val pathLower = photo.relativePath.lowercase(Locale.US)
            return when {
                bucketLower.contains("download") || pathLower.contains("download") -> "Downloads"
                bucketLower.contains("screenshot") || pathLower.contains("screenshot") -> "Screenshots"
                else -> photo.bucketName.ifBlank { "Camera" }
            }
        }

        private fun assignMilestone1Vibe(
            id: Long,
            width: Int,
            height: Int,
            bucketName: String,
            displayName: String,
        ): VibeCategory {
            val lower = "${bucketName.lowercase(Locale.US)} ${displayName.lowercase(Locale.US)}"
            return when {
                lower.contains("screenshot") || lower.contains("abstract") -> VibeCategory.ABSTRACT
                width > height && width > 0 -> VibeCategory.LANDSCAPE
                height > width && (id % 2L == 0L) -> VibeCategory.FRIENDS
                id % 4L == 0L -> VibeCategory.ABSTRACT
                id % 3L == 0L -> VibeCategory.SOLO
                id % 2L == 0L -> VibeCategory.FRIENDS
                else -> VibeCategory.LANDSCAPE
            }
        }

        fun formatTimestamp(millis: Long): String {
            val safeMillis = if (millis > 0L) millis else System.currentTimeMillis()
            val formatter = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
            return formatter.format(Date(safeMillis))
        }

        fun formatShortDate(millis: Long): String {
            val safeMillis = if (millis > 0L) millis else System.currentTimeMillis()
            val formatter = SimpleDateFormat("MMM d, yyyy", Locale.US)
            return formatter.format(Date(safeMillis))
        }

        private fun parseExifDate(raw: String): String? {
            return try {
                val parser = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
                val parsed = parser.parse(raw) ?: return null
                SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US).format(parsed)
            } catch (_: Exception) {
                null
            }
        }

        private fun formatFocalLength(raw: String): String? {
            if (raw.isBlank()) return null
            return if (raw.contains('/')) {
                val parts = raw.split('/')
                val num = parts.getOrNull(0)?.toDoubleOrNull() ?: return null
                val den = parts.getOrNull(1)?.toDoubleOrNull()?.takeIf { it != 0.0 } ?: return null
                "${(num / den).toInt()}mm"
            } else {
                raw.toDoubleOrNull()?.let { "${it.toInt()}mm" }
            }
        }

        private fun formatExposureTime(raw: String): String? {
            if (raw.isBlank()) return null
            val sec = raw.toDoubleOrNull() ?: return null
            if (sec <= 0.0) return null
            return if (sec < 1.0) {
                val denom = (1.0 / sec).toInt().coerceAtLeast(1)
                "1/${denom}s"
            } else {
                String.format(Locale.US, "%.1fs", sec)
            }
        }
    }
}
