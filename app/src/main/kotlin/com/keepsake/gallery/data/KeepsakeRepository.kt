package com.keepsake.gallery.data

import com.keepsake.gallery.data.local.AlbumPhotoCrossRef
import com.keepsake.gallery.data.local.CustomAlbumDao
import com.keepsake.gallery.data.local.CustomAlbumEntity
import com.keepsake.gallery.data.local.PhotoMetaDao
import com.keepsake.gallery.data.local.PhotoMetaEntity
import com.keepsake.gallery.data.model.AlbumCollection
import com.keepsake.gallery.data.model.PhotoExif
import com.keepsake.gallery.data.model.PhotoItem
import com.keepsake.gallery.data.model.VibeCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Single source of truth coordinating MediaStore device photos and Room persistence.
 */
class KeepsakeRepository(
    private val mediaStoreRepository: MediaStoreRepository?,
    private val photoMetaDao: PhotoMetaDao,
    private val customAlbumDao: CustomAlbumDao,
) {
    val allPhotoMeta: Flow<List<PhotoMetaEntity>> = photoMetaDao.observeAllMeta()
    val suppressedPhotoMeta: Flow<List<PhotoMetaEntity>> = photoMetaDao.observeSuppressedMeta()
    val customAlbums: Flow<List<CustomAlbumEntity>> = customAlbumDao.observeAllAlbums()
    val albumCrossRefs: Flow<List<AlbumPhotoCrossRef>> = customAlbumDao.observeAllCrossRefs()

    suspend fun loadDevicePhotos(): List<PhotoItem> =
        mediaStoreRepository?.loadDevicePhotos().orEmpty()

    suspend fun getDevicePhotoIds(): List<Long> =
        mediaStoreRepository?.getDevicePhotoIds().orEmpty()

    suspend fun getIndexedMediaStoreIds(): List<Long> =
        photoMetaDao.getIndexedMediaStoreIds()

    suspend fun resetAiScanTimestamps() =
        photoMetaDao.resetAllUpdatedTimestamps()

    fun observeDevicePhotosChunked(initialChunkSize: Int = 120): Flow<List<PhotoItem>> =
        mediaStoreRepository?.observeDevicePhotosChunked(initialChunkSize) ?: flowOf(emptyList())

    suspend fun loadExifForPhoto(photo: PhotoItem): PhotoExif? =
        mediaStoreRepository?.loadExifForPhoto(photo)

    fun buildDeviceFolders(photos: List<PhotoItem>): List<AlbumCollection> =
        mediaStoreRepository?.buildDeviceFolders(photos).orEmpty()

    suspend fun createAlbum(name: String, initialMediaStoreId: Long? = null): Long {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Album name must not be blank" }
        val now = System.currentTimeMillis()
        val albumId = customAlbumDao.insertAlbum(
            CustomAlbumEntity(
                name = cleanName,
                coverMediaStoreId = initialMediaStoreId,
                createdAt = now,
            )
        )
        if (initialMediaStoreId != null) {
            customAlbumDao.addPhotoToAlbum(
                AlbumPhotoCrossRef(
                    albumId = albumId,
                    mediaStoreId = initialMediaStoreId,
                    addedAt = now,
                )
            )
        }
        return albumId
    }

    suspend fun renameAlbum(albumId: Long, newName: String) {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return
        customAlbumDao.renameAlbum(albumId, cleanName)
    }

    suspend fun deleteAlbum(albumId: Long) {
        customAlbumDao.deleteAlbumById(albumId)
    }

    /**
     * Toggles [mediaStoreId] membership in [albumId]. Returns true if added, false if removed.
     */
    suspend fun togglePhotoInAlbum(albumId: Long, mediaStoreId: Long): Boolean {
        val existing = customAlbumDao.getCrossRef(albumId, mediaStoreId)
        return if (existing != null) {
            customAlbumDao.removePhotoFromAlbum(albumId, mediaStoreId)
            val fallbackCover = customAlbumDao.getLatestPhotoIdInAlbum(albumId)
            customAlbumDao.updateCover(albumId, fallbackCover)
            false
        } else {
            customAlbumDao.addPhotoToAlbum(
                AlbumPhotoCrossRef(
                    albumId = albumId,
                    mediaStoreId = mediaStoreId,
                    addedAt = System.currentTimeMillis(),
                )
            )
            customAlbumDao.updateCover(albumId, mediaStoreId)
            true
        }
    }

    suspend fun removePhotoFromAlbum(albumId: Long, mediaStoreId: Long) {
        customAlbumDao.removePhotoFromAlbum(albumId, mediaStoreId)
        val fallbackCover = customAlbumDao.getLatestPhotoIdInAlbum(albumId)
        customAlbumDao.updateCover(albumId, fallbackCover)
    }

    suspend fun toggleUserTag(mediaStoreId: Long, tag: String): List<String> {
        val cleanTag = tag.trim()
        if (cleanTag.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val current = photoMetaDao.getMeta(mediaStoreId)
        val currentTags = parseTags(current?.userTags)
        val updatedTags = if (currentTags.any { it.equals(cleanTag, ignoreCase = true) }) {
            currentTags.filterNot { it.equals(cleanTag, ignoreCase = true) }
        } else {
            currentTags + cleanTag
        }
        val csv = formatTags(updatedTags)
        val nextMeta = (current ?: PhotoMetaEntity(mediaStoreId = mediaStoreId)).copy(
            userTags = csv,
            updatedAt = now,
        )
        photoMetaDao.upsertMeta(nextMeta)
        return updatedTags
    }

    suspend fun addUserTag(mediaStoreId: Long, tag: String): List<String> {
        val cleanTag = tag.trim()
        if (cleanTag.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val current = photoMetaDao.getMeta(mediaStoreId)
        val currentTags = parseTags(current?.userTags)
        if (currentTags.any { it.equals(cleanTag, ignoreCase = true) }) {
            return currentTags
        }
        val updatedTags = currentTags + cleanTag
        val nextMeta = (current ?: PhotoMetaEntity(mediaStoreId = mediaStoreId)).copy(
            userTags = formatTags(updatedTags),
            updatedAt = now,
        )
        photoMetaDao.upsertMeta(nextMeta)
        return updatedTags
    }

    suspend fun removeUserTag(mediaStoreId: Long, tag: String): List<String> {
        val cleanTag = tag.trim()
        val now = System.currentTimeMillis()
        val current = photoMetaDao.getMeta(mediaStoreId) ?: return emptyList()
        val updatedTags = parseTags(current.userTags).filterNot { it.equals(cleanTag, ignoreCase = true) }
        photoMetaDao.upsertMeta(
            current.copy(
                userTags = formatTags(updatedTags),
                updatedAt = now,
            )
        )
        return updatedTags
    }

    suspend fun setSuppressed(mediaStoreId: Long, suppressed: Boolean) {
        val now = System.currentTimeMillis()
        val current = photoMetaDao.getMeta(mediaStoreId)
        if (current == null) {
            photoMetaDao.upsertMeta(
                PhotoMetaEntity(
                    mediaStoreId = mediaStoreId,
                    isSuppressed = suppressed,
                    updatedAt = now,
                )
            )
        } else {
            photoMetaDao.upsertMeta(
                current.copy(
                    isSuppressed = suppressed,
                    updatedAt = now,
                )
            )
        }
    }

    suspend fun getAllPhotoMetaOnce(): List<PhotoMetaEntity> =
        photoMetaDao.getAllMetaOnce()

    /**
     * Persists Stage 1/2 AI results without overwriting user curation choices
     * (userTags, isFavorite, isSuppressed, lastRemindedAt).
     */
    suspend fun saveAiClassification(
        mediaStoreId: Long,
        aiTags: List<String>,
        vibeScore: Float,
        isVerifiedGoodVibe: Boolean,
        verificationState: Int = PhotoMetaEntity.VERIFICATION_UNVERIFIED,
    ) {
        val now = System.currentTimeMillis()
        val current = photoMetaDao.getMeta(mediaStoreId)
        val isSuppressed = current?.isSuppressed == true
        val safeVerified = if (isSuppressed) false else isVerifiedGoodVibe
        val safeVerificationState = if (isSuppressed) {
            PhotoMetaEntity.VERIFICATION_REJECT
        } else {
            verificationState
        }
        val nextMeta = (current ?: PhotoMetaEntity(mediaStoreId = mediaStoreId)).copy(
            aiTags = formatTags(aiTags),
            vibeScore = vibeScore,
            isVerifiedGoodVibe = safeVerified,
            verificationState = safeVerificationState,
            updatedAt = now,
        )
        photoMetaDao.upsertMeta(nextMeta)
    }

    suspend fun toggleFavorite(mediaStoreId: Long): Boolean {
        val now = System.currentTimeMillis()
        val current = photoMetaDao.getMeta(mediaStoreId)
        val nextFav = !(current?.isFavorite ?: false)
        val nextMeta = (current ?: PhotoMetaEntity(mediaStoreId = mediaStoreId)).copy(
            isFavorite = nextFav,
            updatedAt = now,
        )
        photoMetaDao.upsertMeta(nextMeta)
        return nextFav
    }

    /**
     * Selects the best non-suppressed reminder photo honoring verified good vibes and the 14-day cooldown,
     * and stamps [PhotoMetaEntity.lastRemindedAt] = [nowMillis] in Room.
     */
    suspend fun selectReminderPhoto(
        nowMillis: Long = System.currentTimeMillis(),
        availablePhotos: List<PhotoItem>? = null,
    ): PhotoItem? {
        val photos = availablePhotos ?: loadDevicePhotos()
        if (photos.isEmpty()) return null

        val metaById = photoMetaDao.getAllMetaOnce().associateBy { it.mediaStoreId }
        val selected = selectBestReminderCandidate(photos, metaById, nowMillis) ?: return null

        val existing = metaById[selected.id]
        photoMetaDao.upsertMeta(
            (existing ?: PhotoMetaEntity(mediaStoreId = selected.id)).copy(
                lastRemindedAt = nowMillis,
            )
        )
        return selected
    }

    companion object {
        val PRESET_TAGS = listOf("Happy", "Friends", "Landscape", "Solo", "Abstract")
        private val MEMORY_FRONT_PAGE_TAGS = setOf(
            "people",
            "animals",
            "landscape",
            "solo",
            "friends",
            "happy",
        )
        const val REMINDER_COOLDOWN_MS = 14L * 24L * 60L * 60L * 1000L
        const val THROWBACK_MIN_AGE_MS = 14L * 24L * 60L * 60L * 1000L
        const val THROWBACK_PREFERRED_AGE_MS = 30L * 24L * 60L * 60L * 1000L
        const val THROWBACK_ONE_YEAR_MS = 365L * 24L * 60L * 60L * 1000L

        fun parseTags(csv: String?): List<String> {
            if (csv.isNullOrBlank()) return emptyList()
            val seen = LinkedHashMap<String, String>()
            csv.split(',').forEach { raw ->
                val trimmed = raw.trim()
                if (trimmed.isNotEmpty()) {
                    val key = trimmed.lowercase()
                    if (!seen.containsKey(key)) {
                        seen[key] = trimmed
                    }
                }
            }
            return seen.values.toList()
        }

        fun formatTags(tags: List<String>): String {
            val seen = LinkedHashMap<String, String>()
            tags.forEach { raw ->
                val trimmed = raw.trim()
                if (trimmed.isNotEmpty()) {
                    val key = trimmed.lowercase()
                    if (!seen.containsKey(key)) {
                        seen[key] = trimmed
                    }
                }
            }
            return seen.values.joinToString(",")
        }

        fun effectiveTags(meta: PhotoMetaEntity?): List<String> {
            if (meta == null) return emptyList()
            val combined = parseTags(meta.userTags) + parseTags(meta.aiTags)
            val seen = LinkedHashMap<String, String>()
            combined.forEach { t ->
                val key = t.lowercase()
                if (!seen.containsKey(key)) seen[key] = t
            }
            return seen.values.toList()
        }

        fun matchesVibeCollection(
            vibe: VibeCategory,
            meta: PhotoMetaEntity?,
        ): Boolean {
            if (meta == null) return false
            val tags = effectiveTags(meta)
            return when (vibe) {
                VibeCategory.HAPPY -> {
                    !meta.isSuppressed && (
                        meta.isVerifiedGoodVibe ||
                            tags.any {
                                it.equals("Happy", ignoreCase = true) ||
                                    it.equals("Good Vibes", ignoreCase = true)
                            }
                    )
                }
                else -> tags.any { it.equals(vibe.displayName, ignoreCase = true) }
            }
        }

        fun selectMemoryEchoPhoto(
            photos: List<PhotoItem>,
            metaById: Map<Long, PhotoMetaEntity>,
        ): PhotoItem? {
            val eligible = photos.filter { photo ->
                metaById[photo.id]?.isSuppressed != true
            }
            if (eligible.isEmpty()) return null

            // Prioritize AI-verified good vibes (excluding suppressed), ranked by highest vibeScore
            val verifiedGoodVibe = eligible
                .filter { metaById[it.id]?.isVerifiedGoodVibe == true }
                .maxByOrNull { metaById[it.id]?.vibeScore ?: 0f }
            if (verifiedGoodVibe != null) return verifiedGoodVibe

            // Secondary priority: user-tagged Happy / Good Vibes
            val userHappyCandidate = eligible.firstOrNull { photo ->
                val meta = metaById[photo.id]
                meta != null && matchesVibeCollection(VibeCategory.HAPPY, meta)
            }
            if (userHappyCandidate != null) return userHappyCandidate

            // Graceful fallback while scanning hasn't completed yet
            return eligible.lastOrNull()?.takeIf { eligible.size > 4 } ?: eligible.firstOrNull()
        }

        fun isMemoryFrontPageEligible(meta: PhotoMetaEntity?): Boolean {
            // Gracefully show unindexed photos until their first AI scan completes
            if (meta == null || (meta.updatedAt == 0L && meta.aiTags.isEmpty())) return true
            if (meta.isSuppressed) return false
            if (meta.verificationState == PhotoMetaEntity.VERIFICATION_REJECT) return false
            if (meta.isVerifiedGoodVibe) return true
            return effectiveTags(meta).any { it.lowercase() in MEMORY_FRONT_PAGE_TAGS }
        }

        fun selectRandomRefinementBatch(
            photos: List<PhotoItem>,
            metaById: Map<Long, PhotoMetaEntity>,
            batchSize: Int = 20,
            random: kotlin.random.Random = kotlin.random.Random.Default,
        ): List<PhotoItem> {
            if (photos.isEmpty() || batchSize <= 0) return emptyList()
            val nonSuppressed = photos.filter { metaById[it.id]?.isSuppressed != true }
            if (nonSuppressed.isEmpty()) return emptyList()

            val borderlineOrUnverified = nonSuppressed.filter { photo ->
                val meta = metaById[photo.id]
                meta == null ||
                    meta.verificationState == PhotoMetaEntity.VERIFICATION_UNVERIFIED ||
                    meta.vibeScore in 0.40f..0.75f
            }.shuffled(random)

            if (borderlineOrUnverified.size >= batchSize) {
                return borderlineOrUnverified.take(batchSize)
            }

            val selectedIds = borderlineOrUnverified.mapTo(HashSet()) { it.id }
            val remaining = nonSuppressed
                .filter { it.id !in selectedIds }
                .shuffled(random)
                .take(batchSize - borderlineOrUnverified.size)

            return borderlineOrUnverified + remaining
        }

        fun selectMemoryEchoPool(
            photos: List<PhotoItem>,
            metaById: Map<Long, PhotoMetaEntity>,
        ): List<PhotoItem> {
            val eligible = photos.filter { photo ->
                val meta = metaById[photo.id]
                meta?.isSuppressed != true &&
                    meta?.verificationState != PhotoMetaEntity.VERIFICATION_REJECT
            }
            if (eligible.isEmpty()) return emptyList()

            val verified = eligible.filter { metaById[it.id]?.isVerifiedGoodVibe == true }
            if (verified.isNotEmpty()) return verified

            val cleanMemories = eligible.filter { photo ->
                val meta = metaById[photo.id]
                meta != null && effectiveTags(meta).any { it.lowercase() in MEMORY_FRONT_PAGE_TAGS }
            }
            if (cleanMemories.isNotEmpty()) return cleanMemories

            return eligible
        }

        fun selectBestReminderCandidate(
            photos: List<PhotoItem>,
            metaById: Map<Long, PhotoMetaEntity>,
            nowMillis: Long,
        ): PhotoItem? {
            // Strictly enforce throwback-only: at least 14 days older than nowMillis
            val throwbackPhotos = photos.filter { photo ->
                val meta = metaById[photo.id]
                val effectiveTs = if (photo.dateTakenMillis > 0L) {
                    photo.dateTakenMillis
                } else {
                    photo.dateAddedSeconds * 1000L
                }
                val ageMs = nowMillis - effectiveTs
                meta?.isSuppressed != true &&
                    meta?.isVerifiedGoodVibe == true &&
                    meta.verificationState != PhotoMetaEntity.VERIFICATION_REJECT &&
                    effectiveTs > 0L &&
                    ageMs >= THROWBACK_MIN_AGE_MS
            }
            if (throwbackPhotos.isEmpty()) return null

            // Prefer Pass-2 VERIFIED_PASS; only fall back to Pass-1 VERIFIED_UNVERIFIED if Pass-2 hasn't finished
            val pass2Verified = throwbackPhotos.filter {
                metaById[it.id]?.verificationState == PhotoMetaEntity.VERIFICATION_PASS
            }
            val verifiedPool = if (pass2Verified.isNotEmpty()) pass2Verified else throwbackPhotos

            // Prefer 30+ days old (and ~1 year throwback) when available
            val olderMemories = verifiedPool.filter { photo ->
                val effectiveTs = if (photo.dateTakenMillis > 0L) photo.dateTakenMillis else photo.dateAddedSeconds * 1000L
                (nowMillis - effectiveTs) >= THROWBACK_PREFERRED_AGE_MS
            }
            val agePrioritizedPool = if (olderMemories.isNotEmpty()) olderMemories else verifiedPool

            val outsideCooldown = agePrioritizedPool.filter { photo ->
                val last = metaById[photo.id]?.lastRemindedAt ?: 0L
                last == 0L || (nowMillis - last) >= REMINDER_COOLDOWN_MS
            }
            val candidatePool = if (outsideCooldown.isNotEmpty()) outsideCooldown else agePrioritizedPool

            return candidatePool.minWithOrNull(
                compareBy<PhotoItem>(
                    { metaById[it.id]?.lastRemindedAt ?: 0L },
                    { photo ->
                        val effectiveTs = if (photo.dateTakenMillis > 0L) photo.dateTakenMillis else photo.dateAddedSeconds * 1000L
                        val ageMs = nowMillis - effectiveTs
                        if (ageMs >= THROWBACK_ONE_YEAR_MS) 0 else 1
                    },
                    { -(metaById[it.id]?.vibeScore ?: 0f) },
                )
            )
        }
    }
}
