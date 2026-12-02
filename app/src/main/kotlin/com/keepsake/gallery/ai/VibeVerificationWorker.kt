package com.keepsake.gallery.ai

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.keepsake.gallery.KeepsakeApplication
import com.keepsake.gallery.data.local.PhotoMetaEntity
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Pass-2 background worker that performs two-way cross-verification on Pass-1 indexed photos:
 * 1) Audits accepted front-page photos at 768px OCR to catch false positives (posters, food, text).
 * 2) Audits rejected camera-EXIF photos at 640px with ACCURATE face detection + animal/landscape
 *    checks to rescue false negatives (angled faces, low-light pets).
 */
class VibeVerificationWorker(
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
        val unverified = photos.filter { photo ->
            val meta = existingById[photo.id]
            meta != null &&
                meta.updatedAt > 0L &&
                !meta.isSuppressed &&
                meta.verificationState == PhotoMetaEntity.VERIFICATION_UNVERIFIED
        }

        if (unverified.isEmpty()) {
            setProgress(workDataOf(KEY_VERIFIED to photos.size, KEY_TOTAL to photos.size))
            return Result.success()
        }

        val total = unverified.size
        var verifiedCount = 0
        setProgress(workDataOf(KEY_VERIFIED to 0, KEY_TOTAL to total))

        val classifier = VibeClassifier()
        try {
            unverified.chunked(AUDIT_BATCH_SIZE).forEach { chunk ->
                if (isStopped) return Result.success()

                val audited = withContext(Dispatchers.Default) {
                    chunk.map { photo ->
                        async {
                            val meta = existingById[photo.id] ?: return@async null
                            val pathHint = "${photo.relativePath} ${photo.bucketName}".trim()
                            val wasAccepted = meta.isVerifiedGoodVibe

                            val result = if (wasAccepted) {
                                runCatching {
                                    classifier.auditAcceptedPhoto(
                                        context = applicationContext,
                                        uri = photo.uri,
                                        relativePathOrBucket = pathHint,
                                        isSuppressed = meta.isSuppressed,
                                    )
                                }.getOrNull()
                            } else {
                                runCatching {
                                    classifier.auditRejectedCameraPhoto(
                                        context = applicationContext,
                                        uri = photo.uri,
                                        relativePathOrBucket = pathHint,
                                        isSuppressed = meta.isSuppressed,
                                    )
                                }.getOrNull()
                            }

                            Triple(meta, wasAccepted, result)
                        }
                    }.awaitAll().filterNotNull()
                }

                for ((meta, wasAccepted, result) in audited) {
                    if (result != null) {
                        val nextState = if (result.isVerifiedGoodVibe) {
                            PhotoMetaEntity.VERIFICATION_PASS
                        } else {
                            PhotoMetaEntity.VERIFICATION_REJECT
                        }
                        repository.saveAiClassification(
                            mediaStoreId = meta.mediaStoreId,
                            aiTags = result.aiTags,
                            vibeScore = result.vibeScore,
                            isVerifiedGoodVibe = result.isVerifiedGoodVibe,
                            verificationState = nextState,
                        )
                    } else {
                        val fallbackState = if (wasAccepted) {
                            PhotoMetaEntity.VERIFICATION_PASS
                        } else {
                            PhotoMetaEntity.VERIFICATION_REJECT
                        }
                        repository.saveAiClassification(
                            mediaStoreId = meta.mediaStoreId,
                            aiTags = com.keepsake.gallery.data.KeepsakeRepository.parseTags(meta.aiTags),
                            vibeScore = meta.vibeScore,
                            isVerifiedGoodVibe = meta.isVerifiedGoodVibe,
                            verificationState = fallbackState,
                        )
                    }
                }

                verifiedCount += audited.size
                setProgress(workDataOf(KEY_VERIFIED to verifiedCount, KEY_TOTAL to total))
                delay(40L)
                yield()
            }
        } finally {
            classifier.close()
        }

        return Result.success(
            workDataOf(
                KEY_VERIFIED to verifiedCount,
                KEY_TOTAL to total,
            )
        )
    }

    companion object {
        const val WORK_NAME = "keepsake_two_way_verification"
        const val KEY_VERIFIED = "verified"
        const val KEY_TOTAL = "total"
        private const val AUDIT_BATCH_SIZE = 2

        fun enqueueAfterPass1(context: Context): UUID {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()

            val request = OneTimeWorkRequestBuilder<VibeVerificationWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
            return request.id
        }
    }
}
