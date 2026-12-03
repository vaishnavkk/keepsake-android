package com.keepsake.gallery.ai

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.keepsake.gallery.KeepsakeApplication
import com.keepsake.gallery.data.KeepsakeRepository
import com.keepsake.gallery.data.local.PhotoMetaEntity
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.yield

/**
 * Periodic battery- and idle-safe background worker that:
 * 1) Scans any new unindexed photos first (delta).
 * 2) Selects a random batch of 20 existing photos—prioritizing borderline-scored
 *    (0.40f..0.75f) and unverified photos—and re-evaluates them using the
 *    high-accuracy refinement pipeline while strictly preserving userTags,
 *    isFavorite, and isSuppressed.
 */
class VibeRefinementWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KeepsakeApplication ?: return Result.failure()
        val repository = app.repository
        val photos = repository.loadDevicePhotos()
        if (photos.isEmpty()) {
            return Result.success()
        }

        val existingById = repository.getAllPhotoMetaOnce().associateBy { it.mediaStoreId }
        val classifier = VibeClassifier()
        var deltaScanned = 0
        var refinedCount = 0

        try {
            // 1. Scan any new unindexed photos first (delta)
            val newPhotos = photos.filter { photo ->
                val meta = existingById[photo.id]
                meta == null || meta.updatedAt == 0L
            }
            for (photo in newPhotos) {
                if (isStopped) return Result.success()
                val existing = existingById[photo.id]
                val pathHint = "${photo.relativePath} ${photo.bucketName}".trim()
                val result = runCatching {
                    classifier.classifyUri(
                        context = applicationContext,
                        uri = photo.uri,
                        relativePathOrBucket = pathHint,
                        isSuppressed = existing?.isSuppressed == true,
                    )
                }.getOrNull()
                if (result != null) {
                    repository.saveAiClassification(
                        mediaStoreId = photo.id,
                        aiTags = result.aiTags,
                        vibeScore = result.vibeScore,
                        isVerifiedGoodVibe = result.isVerifiedGoodVibe,
                        verificationState = PhotoMetaEntity.VERIFICATION_UNVERIFIED,
                    )
                    deltaScanned++
                }
                delay(40L)
                yield()
            }

            // 2. Re-evaluate a random batch of 20 existing photos (borderline/unverified first)
            val updatedMetaById = repository.getAllPhotoMetaOnce().associateBy { it.mediaStoreId }
            val batch = KeepsakeRepository.selectRandomRefinementBatch(
                photos = photos,
                metaById = updatedMetaById,
                batchSize = REFINEMENT_BATCH_SIZE,
            )
            for (photo in batch) {
                if (isStopped) return Result.success()
                val existing = updatedMetaById[photo.id]
                val pathHint = "${photo.relativePath} ${photo.bucketName}".trim()
                val refined = runCatching {
                    classifier.evaluateForRefinement(
                        context = applicationContext,
                        uri = photo.uri,
                        relativePathOrBucket = pathHint,
                        isSuppressed = existing?.isSuppressed == true,
                    )
                }.getOrNull()
                if (refined != null) {
                    val state = if (refined.isVerifiedGoodVibe) {
                        PhotoMetaEntity.VERIFICATION_PASS
                    } else {
                        PhotoMetaEntity.VERIFICATION_REJECT
                    }
                    repository.saveAiClassification(
                        mediaStoreId = photo.id,
                        aiTags = refined.aiTags,
                        vibeScore = refined.vibeScore,
                        isVerifiedGoodVibe = refined.isVerifiedGoodVibe,
                        verificationState = state,
                    )
                    refinedCount++
                }
                delay(50L)
                yield()
            }
        } finally {
            classifier.close()
        }

        return Result.success(
            workDataOf(
                KEY_DELTA_SCANNED to deltaScanned,
                KEY_REFINED to refinedCount,
            )
        )
    }

    companion object {
        const val WORK_NAME = "keepsake_periodic_vibe_refinement"
        const val KEY_DELTA_SCANNED = "delta_scanned"
        const val KEY_REFINED = "refined"
        const val REFINEMENT_BATCH_SIZE = 20

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresDeviceIdle(true)
                .build()

            val request = PeriodicWorkRequestBuilder<VibeRefinementWorker>(
                16,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
