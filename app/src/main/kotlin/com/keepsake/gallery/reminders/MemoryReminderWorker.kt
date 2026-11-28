package com.keepsake.gallery.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.keepsake.gallery.KeepsakeApplication
import com.keepsake.gallery.MainActivity
import com.keepsake.gallery.R
import com.keepsake.gallery.ai.VibeClassifier

/**
 * Selects an eligible non-suppressed memory honoring the 14-day cooldown,
 * posts a rich BigPictureStyle notification deep-linking to LightboxScreen,
 * and reschedules the next reminder occurrence when enabled.
 */
class MemoryReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? KeepsakeApplication ?: return Result.failure()
        val isTest = inputData.getBoolean(KEY_IS_TEST, false)
        val settings = ReminderPreferences.load(applicationContext)

        if (!isTest && !settings.remindersEnabled) {
            return Result.success()
        }

        ensureNotificationChannel(applicationContext)

        val nowMillis = System.currentTimeMillis()
        val photo = app.repository.selectReminderPhoto(nowMillis)
        if (photo != null && hasNotificationPermission(applicationContext)) {
            val bitmap = VibeClassifier.loadDownsampledBitmap(
                context = applicationContext,
                uri = photo.uri,
                maxDim = 1024,
            )
            val line = MEMORY_LINES[(photo.id % MEMORY_LINES.size).toInt().coerceAtLeast(0)]
            val intent = Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_REMINDER_MEDIA_STORE_ID, photo.id)
            }
            val pendingIntent = PendingIntent.getActivity(
                applicationContext,
                photo.id.toInt(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(applicationContext, REMINDER_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_keepsake_notification)
                .setContentTitle("Keepsake Memory")
                .setContentText(line)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)

            if (bitmap != null) {
                builder
                    .setLargeIcon(bitmap)
                    .setStyle(
                        NotificationCompat.BigPictureStyle()
                            .bigPicture(bitmap)
                            .bigLargeIcon(null as Bitmap?)
                            .setBigContentTitle("Keepsake Memory")
                            .setSummaryText(line),
                    )
            }

            try {
                NotificationManagerCompat.from(applicationContext).notify(
                    NOTIFICATION_ID_BASE + (photo.id and 0xFF).toInt(),
                    builder.build(),
                )
            } catch (_: SecurityException) {
                // Permission may have been revoked between check and dispatch.
            }
        }

        if (!isTest && settings.remindersEnabled) {
            ReminderScheduler.scheduleNext(applicationContext, settings, replaceExisting = true)
        }

        return Result.success()
    }

    companion object {
        const val REMINDER_CHANNEL_ID = "keepsake_memories"
        const val REMINDER_CHANNEL_NAME = "Good Vibe Memories"
        const val EXTRA_REMINDER_MEDIA_STORE_ID = "extra_reminder_media_store_id"
        const val KEY_IS_TEST = "is_test_reminder"
        private const val NOTIFICATION_ID_BASE = 4100

        private val MEMORY_LINES = listOf(
            "A good day worth revisiting",
            "From your archive — take a moment to smile",
            "Good vibes from your gallery",
            "Quiet frames stay with you longer",
        )

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val channel = NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    REMINDER_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = "Daily and weekend good vibe photo memories from your archive"
                }
                manager.createNotificationChannel(channel)
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }
    }
}
