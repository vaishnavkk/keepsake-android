package com.keepsake.gallery.ai

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.keepsake.gallery.KeepsakeApplication
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Background WorkManager worker that runs on-device ML Kit classification + cross-verification
 * in small batches without interrupting UI responsiveness or overwriting user curation choices.
 */
class VibeIndexingWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KeepsakeApplication ?: return Result.failure()
        val repository = app.repository
        val forceUnscored = inputData.getBoolean(KEY_SCAN_UNSCORED, false)
        val forceRescanAll = inputData.getBoolean(KEY_FORCE_RESCAN_ALL, false)

        val photos = repository.loadDevicePhotos()
        if (photos.isEmpty()) {
            setProgress(workDataOf(KEY_PROCESSED to 0, KEY_TOTAL to 0))
            return Result.success()
        }

        val existingById = repository.getAllPhotoMetaOnce().associateBy { it.mediaStoreId }
        val pending = photos.filter { photo ->
            val meta = existingById[photo.id]
            when {
                forceRescanAll -> true
                meta == null -> true
                meta.aiTags.isEmpty() && meta.updatedAt == 0L -> true
                meta.updatedAt == 0L -> true
                forceUnscored && meta.aiTags.isEmpty() && meta.vibeScore == 0f && !meta.isVerifiedGoodVibe -> true
                else -> false
            }
        }

        if (pending.isEmpty()) {
            setProgress(workDataOf(KEY_PROCESSED to photos.size, KEY_TOTAL to photos.size))
            return Result.success()
        }

        val isManualRun = forceUnscored || forceRescanAll
        val total = pending.size
        var processed = 0
        setProgress(workDataOf(KEY_PROCESSED to 0, KEY_TOTAL to total))

        val classifier = VibeClassifier()
        try {
            pending.chunked(CONCURRENT_BATCH_SIZE).forEach { chunk ->
                if (isStopped) return Result.success()

                val classified = withContext(Dispatchers.Default) {
                    chunk.map { photo ->
                        async {
                            val existing = existingById[photo.id]
                            val pathHint = "${photo.relativePath} ${photo.bucketName}".trim()
                            val result = runCatching {
                                classifier.classifyUri(
                                    context = applicationContext,
                                    uri = photo.uri,
                                    relativePathOrBucket = pathHint,
                                    isSuppressed = existing?.isSuppressed == true,
                                )
                            }.getOrElse {
                                VibeClassificationResult(
                                    aiTags = emptyList(),
                                    vibeScore = 0f,
                                    isVerifiedGoodVibe = false,
                                )
                            }
                            photo.id to result
                        }
                    }.awaitAll()
                }

                for ((mediaStoreId, result) in classified) {
                    repository.saveAiClassification(
                        mediaStoreId = mediaStoreId,
                        aiTags = result.aiTags,
                        vibeScore = result.vibeScore,
                        isVerifiedGoodVibe = result.isVerifiedGoodVibe,
                    )
                }

                processed += classified.size
                setProgress(workDataOf(KEY_PROCESSED to processed, KEY_TOTAL to total))
                if (!isManualRun) {
                    delay(50L)
                }
                yield()
            }
        } finally {
            classifier.close()
        }

        VibeVerificationWorker.enqueueAfterPass1(applicationContext)

        return Result.success(
            workDataOf(
                KEY_PROCESSED to processed,
                KEY_TOTAL to total,
            )
        )
    }

    companion object {
        const val CLASSIFIER_VERSION = 4
        const val PERIODIC_WORK_NAME = "keepsake_periodic_vibe_indexing"
        const val IMMEDIATE_WORK_NAME = "keepsake_immediate_vibe_scan"
        const val KEY_PROCESSED = "processed"
        const val KEY_TOTAL = "total"
        const val KEY_SCAN_UNSCORED = "scan_unscored"
        const val KEY_FORCE_RESCAN_ALL = "force_rescan_all"
        private const val CONCURRENT_BATCH_SIZE = 3

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresDeviceIdle(true)
                .build()

            val request = PeriodicWorkRequestBuilder<VibeIndexingWorker>(
                12,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun enqueueImmediateScan(context: Context): UUID {
            val request = OneTimeWorkRequestBuilder<VibeIndexingWorker>()
                .setInputData(workDataOf(KEY_SCAN_UNSCORED to true))
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
            return request.id
        }

        fun enqueueRescanAll(context: Context): UUID {
            val request = OneTimeWorkRequestBuilder<VibeIndexingWorker>()
                .setInputData(workDataOf(KEY_FORCE_RESCAN_ALL to true))
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
            return request.id
        }
    }
}
