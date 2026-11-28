package com.keepsake.gallery

import com.keepsake.gallery.reminders.ReminderCadence
import com.keepsake.gallery.reminders.ReminderPreferences
import com.keepsake.gallery.reminders.ReminderScheduler
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderSchedulerTest {

    private val zone = ZoneId.of("UTC")

    @Test
    fun dailyCadence_picksSameDayIfBeforeTargetAndNextDayIfPastTarget() {
        val mondayMorning = ZonedDateTime.of(2026, 11, 30, 8, 15, 0, 0, zone) // Monday 08:15
        assertEquals(DayOfWeek.MONDAY, mondayMorning.dayOfWeek)

        val sameDayTarget = ReminderScheduler.calculateNextTrigger(
            now = mondayMorning,
            cadence = ReminderCadence.DAILY,
            hour = 9,
            minute = 0,
        )
        assertEquals(ZonedDateTime.of(2026, 11, 30, 9, 0, 0, 0, zone), sameDayTarget)
        assertEquals(
            45L * 60L * 1000L,
            ReminderScheduler.calculateDelayMillis(mondayMorning, ReminderCadence.DAILY, 9, 0),
        )

        val mondayAfterNine = ZonedDateTime.of(2026, 11, 30, 9, 5, 0, 0, zone)
        val nextDayTarget = ReminderScheduler.calculateNextTrigger(
            now = mondayAfterNine,
            cadence = ReminderCadence.DAILY,
            hour = 9,
            minute = 0,
        )
        assertEquals(ZonedDateTime.of(2026, 12, 1, 9, 0, 0, 0, zone), nextDayTarget)
    }

    @Test
    fun weekendsCadence_advancesToSaturdayOrSundayAtConfiguredTime() {
        val wednesday = ZonedDateTime.of(2026, 12, 2, 14, 0, 0, 0, zone) // Wednesday
        assertEquals(DayOfWeek.WEDNESDAY, wednesday.dayOfWeek)

        val nextWeekend = ReminderScheduler.calculateNextTrigger(
            now = wednesday,
            cadence = ReminderCadence.WEEKENDS,
            hour = 10,
            minute = 30,
        )
        assertEquals(DayOfWeek.SATURDAY, nextWeekend.dayOfWeek)
        assertEquals(ZonedDateTime.of(2026, 12, 5, 10, 30, 0, 0, zone), nextWeekend)

        val saturdayAfternoon = ZonedDateTime.of(2026, 12, 5, 15, 0, 0, 0, zone)
        val sundayTrigger = ReminderScheduler.calculateNextTrigger(
            now = saturdayAfternoon,
            cadence = ReminderCadence.WEEKENDS,
            hour = 10,
            minute = 30,
        )
        assertEquals(DayOfWeek.SUNDAY, sundayTrigger.dayOfWeek)
        assertEquals(ZonedDateTime.of(2026, 12, 6, 10, 30, 0, 0, zone), sundayTrigger)

        val sundayNight = ZonedDateTime.of(2026, 12, 6, 20, 0, 0, 0, zone)
        val followingSaturday = ReminderScheduler.calculateNextTrigger(
            now = sundayNight,
            cadence = ReminderCadence.WEEKENDS,
            hour = 10,
            minute = 30,
        )
        assertEquals(DayOfWeek.SATURDAY, followingSaturday.dayOfWeek)
        assertEquals(ZonedDateTime.of(2026, 12, 12, 10, 30, 0, 0, zone), followingSaturday)
    }

    @Test
    fun formatTimeLabel_formats12HourClocksCleanly() {
        assertEquals("9:00 AM", ReminderPreferences.formatTimeLabel(9, 0))
        assertEquals("12:00 PM", ReminderPreferences.formatTimeLabel(12, 0))
        assertEquals("8:30 PM", ReminderPreferences.formatTimeLabel(20, 30))
        assertEquals("12:05 AM", ReminderPreferences.formatTimeLabel(0, 5))
    }
}
