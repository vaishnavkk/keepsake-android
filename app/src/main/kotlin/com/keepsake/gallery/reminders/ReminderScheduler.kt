package com.keepsake.gallery.reminders

import android.content.Context
import android.content.SharedPreferences
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class ReminderCadence(val label: String) {
    DAILY("Daily"),
    WEEKENDS("Weekends"),
}

data class ReminderSettings(
    val remindersEnabled: Boolean = true,
    val reminderCadence: ReminderCadence = ReminderCadence.DAILY,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
) {
    val formattedTimeLabel: String
        get() = ReminderPreferences.formatTimeLabel(reminderHour, reminderMinute)
}

object ReminderPreferences {
    const val PREFS_NAME = "keepsake_prefs_m1"
    private const val KEY_REMINDERS_ENABLED = "reminders_enabled"
    private const val KEY_LEGACY_ENABLED = "reminder_enabled"
    private const val KEY_REMINDER_CADENCE = "reminder_cadence"
    private const val KEY_LEGACY_FREQ = "reminder_freq"
    private const val KEY_REMINDER_HOUR = "reminder_hour"
    private const val KEY_REMINDER_MINUTE = "reminder_minute"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(context: Context): ReminderSettings {
        val sp = prefs(context)
        val enabled = when {
            sp.contains(KEY_REMINDERS_ENABLED) -> sp.getBoolean(KEY_REMINDERS_ENABLED, true)
            sp.contains(KEY_LEGACY_ENABLED) -> sp.getBoolean(KEY_LEGACY_ENABLED, true)
            else -> true
        }
        val rawCadence = sp.getString(KEY_REMINDER_CADENCE, null)
            ?: sp.getString(KEY_LEGACY_FREQ, null)
        val cadence = when (rawCadence?.uppercase(Locale.US)) {
            "WEEKENDS", "WEEKEND" -> ReminderCadence.WEEKENDS
            else -> ReminderCadence.DAILY
        }
        val defaultHour = if (cadence == ReminderCadence.WEEKENDS && !sp.contains(KEY_REMINDER_HOUR)) 10 else 9
        val hour = sp.getInt(KEY_REMINDER_HOUR, defaultHour).coerceIn(0, 23)
        val minute = sp.getInt(KEY_REMINDER_MINUTE, 0).coerceIn(0, 59)
        return ReminderSettings(
            remindersEnabled = enabled,
            reminderCadence = cadence,
            reminderHour = hour,
            reminderMinute = minute,
        )
    }

    fun save(context: Context, settings: ReminderSettings) {
        prefs(context).edit()
            .putBoolean(KEY_REMINDERS_ENABLED, settings.remindersEnabled)
            .putString(KEY_REMINDER_CADENCE, settings.reminderCadence.name)
            .putInt(KEY_REMINDER_HOUR, settings.reminderHour.coerceIn(0, 23))
            .putInt(KEY_REMINDER_MINUTE, settings.reminderMinute.coerceIn(0, 59))
            .apply()
    }

    fun formatTimeLabel(hour: Int, minute: Int): String {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val isPm = safeHour >= 12
        val hour12 = when {
            safeHour == 0 -> 12
            safeHour > 12 -> safeHour - 12
            else -> safeHour
        }
        val suffix = if (isPm) "PM" else "AM"
        return String.format(Locale.US, "%d:%02d %s", hour12, safeMinute, suffix)
    }
}

/**
 * Calculates exact initial delays for DAILY vs. WEEKENDS schedules and manages WorkManager jobs.
 */
object ReminderScheduler {
    const val UNIQUE_REMINDER_WORK = "keepsake_memory_reminder"
    const val UNIQUE_TEST_REMINDER_WORK = "keepsake_test_memory_reminder"

    /**
     * Returns the millisecond delay from [now] to the next valid trigger time at [hour]:[minute].
     * For [ReminderCadence.DAILY], chooses today if still strictly in the future, otherwise tomorrow.
     * For [ReminderCadence.WEEKENDS], advances to the next Saturday or Sunday strictly in the future.
     */
    fun calculateDelayMillis(
        now: ZonedDateTime,
        cadence: ReminderCadence,
        hour: Int,
        minute: Int,
    ): Long {
        val nextTrigger = calculateNextTrigger(now, cadence, hour, minute)
        return Duration.between(now, nextTrigger).toMillis().coerceAtLeast(1_000L)
    }

    fun calculateNextTrigger(
        now: ZonedDateTime,
        cadence: ReminderCadence,
        hour: Int,
        minute: Int,
    ): ZonedDateTime {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        var candidate = now.withHour(safeHour).withMinute(safeMinute).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) {
            candidate = candidate.plusDays(1)
        }
        if (cadence == ReminderCadence.WEEKENDS) {
            while (candidate.dayOfWeek != DayOfWeek.SATURDAY && candidate.dayOfWeek != DayOfWeek.SUNDAY) {
                candidate = candidate.plusDays(1)
            }
        }
        return candidate
    }

    fun scheduleNext(
        context: Context,
        settings: ReminderSettings = ReminderPreferences.load(context),
        replaceExisting: Boolean = true,
    ) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!settings.remindersEnabled) {
            workManager.cancelUniqueWork(UNIQUE_REMINDER_WORK)
            return
        }

        val delayMillis = calculateDelayMillis(
            now = ZonedDateTime.now(),
            cadence = settings.reminderCadence,
            hour = settings.reminderHour,
            minute = settings.reminderMinute,
        )

        val request = OneTimeWorkRequestBuilder<MemoryReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_REMINDER_WORK,
            if (replaceExisting) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_REMINDER_WORK)
    }

    fun sendTestReminderNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<MemoryReminderWorker>()
            .setInputData(workDataOf(MemoryReminderWorker.KEY_IS_TEST to true))
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_TEST_REMINDER_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
