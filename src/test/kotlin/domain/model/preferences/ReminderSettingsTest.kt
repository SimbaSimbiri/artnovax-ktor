package com.simbiri.domain.model.preferences

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReminderSettingsTest {
    // Monday, 28 December 2026, 18:00 in Nairobi.
    private val now = Instant.parse("2026-12-28T15:00:00Z")
    private val daily = ReminderSettings.DEFAULT.copy(
        isReminderEnabled = true,
        isNudgeEnabled = true,
        timeZone = ZoneId.of("Africa/Nairobi"),
    )

    @Test
    fun `nothing is scheduled until the user opts in`() {
        assertNull(ReminderSettings.DEFAULT.nextReminder(now, null))
        assertNull(ReminderSettings.DEFAULT.nextNudge(now, now))
    }

    @Test
    fun `daily reminders use the local time`() {
        assertEquals(Instant.parse("2026-12-28T16:00:00Z"), daily.nextReminder(now, null))

        val afterToday = Instant.parse("2026-12-28T16:00:00Z")
        assertEquals(Instant.parse("2026-12-29T16:00:00Z"), daily.nextReminder(afterToday, null))
    }

    @Test
    fun `days with practice are skipped`() {
        val practicedToday = Instant.parse("2026-12-27T21:30:00Z") // already the 28th in Nairobi
        assertEquals(Instant.parse("2026-12-29T16:00:00Z"), daily.nextReminder(now, practicedToday))

        val practicedYesterday = Instant.parse("2026-12-27T20:30:00Z")
        assertEquals(Instant.parse("2026-12-28T16:00:00Z"), daily.nextReminder(now, practicedYesterday))
    }

    @Test
    fun `weekly reminders wait for their day`() {
        val weekly = daily.copy(frequency = ReminderFrequency.WEEKLY, weeklyDay = DayOfWeek.SUNDAY)
        assertEquals(Instant.parse("2027-01-03T16:00:00Z"), weekly.nextReminder(now, null))

        val onMondays = weekly.copy(weeklyDay = DayOfWeek.MONDAY)
        assertEquals(Instant.parse("2027-01-04T16:00:00Z"), onMondays.nextReminder(now, lastPracticedAt = now))
    }

    @Test
    fun `local time is kept when clocks change`() {
        val berlin = daily.copy(timeZone = ZoneId.of("Europe/Berlin"))

        assertEquals(
            Instant.parse("2027-03-27T18:00:00Z"),
            berlin.nextReminder(Instant.parse("2027-03-27T12:00:00Z"), null),
        )
        assertEquals(
            Instant.parse("2027-03-28T17:00:00Z"),
            berlin.nextReminder(Instant.parse("2027-03-28T12:00:00Z"), null),
        )
    }

    @Test
    fun `each break leads to one nudge after seven days`() {
        assertNull(daily.nextNudge(now, lastPracticedAt = null))

        val practiced = Instant.parse("2026-12-22T08:00:00Z")
        val nudge = Instant.parse("2026-12-29T16:00:00Z")
        assertEquals(nudge, daily.nextNudge(now, practiced))
        assertNull(daily.nextNudge(nudge, practiced))
        assertEquals(Instant.parse("2027-01-04T16:00:00Z"), daily.nextNudge(now, lastPracticedAt = now))
    }

    @Test
    fun `quiet hours may pass midnight or be off`() {
        fun quiet(time: String, from: String = "22:00", until: String = "07:00") = daily.copy(
            reminderTime = LocalTime.parse(time), quietFrom = LocalTime.parse(from), quietUntil = LocalTime.parse(until),
        ).isReminderInQuietHours

        assertEquals(listOf(true, true, true), listOf(quiet("22:00"), quiet("00:30"), quiet("06:59")))
        assertEquals(listOf(false, false), listOf(quiet("21:59"), quiet("07:00")))
        assertEquals(true, quiet("13:00", "12:00", "14:00"))
        assertEquals(false, quiet("14:00", "12:00", "14:00"))
        assertEquals(false, quiet("03:00", "00:00", "00:00"))
    }
}
