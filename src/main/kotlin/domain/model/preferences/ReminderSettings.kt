package com.simbiri.domain.model.preferences

import com.simbiri.domain.model.common.Timestamp
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class ReminderFrequency {
    DAILY,
    WEEKLY,
}

/**
 * When the app may remind a user to practice. Both kinds of notification
 * are off until the user turns them on.
 */
data class ReminderSettings(
    val isReminderEnabled: Boolean,
    val frequency: ReminderFrequency,

    /** Only used for weekly reminders. */
    val weeklyDay: DayOfWeek,
    val reminderTime: LocalTime,

    /** Quiet hours may pass midnight. Equal times mean there are none. */
    val quietFrom: LocalTime,
    val quietUntil: LocalTime,

    /** One gentle message after a week without practice. */
    val isNudgeEnabled: Boolean,
    val timeZone: ZoneId,
) {
    /**
     * Whether the chosen time falls into the quiet hours, which would make
     * the reminder break its own rule.
     */
    val isReminderInQuietHours: Boolean
        get() = when {
            quietFrom == quietUntil -> false
            quietFrom < quietUntil -> reminderTime >= quietFrom && reminderTime < quietUntil
            else -> reminderTime >= quietFrom || reminderTime < quietUntil
        }

    /**
     * The next reminder after now, or null while reminders are off. A day on
     * which the user already practiced is skipped.
     */
    fun nextReminder(
        now: Timestamp,
        lastPracticedAt: Timestamp?,
    ): Timestamp? {
        if (!isReminderEnabled) {
            return null
        }

        val today = now.atZone(timeZone).toLocalDate()
        val practicedOn = lastPracticedAt?.atZone(timeZone)?.toLocalDate()

        return generateSequence(today) { it.plusDays(1) }
            .filter { frequency == ReminderFrequency.DAILY || it.dayOfWeek == weeklyDay }
            .filter { it != practicedOn }
            .map { ZonedDateTime.of(it, reminderTime, timeZone).toInstant() }
            .first { it > now }
    }

    /**
     * When to nudge after a break, at the usual reminder time. Null while
     * nudges are off, before the first practice, and once the time has
     * passed, so that each break leads to one nudge at most.
     */
    fun nextNudge(
        now: Timestamp,
        lastPracticedAt: Timestamp?,
    ): Timestamp? {
        if (!isNudgeEnabled || lastPracticedAt == null) {
            return null
        }

        val date = lastPracticedAt.atZone(timeZone).toLocalDate().plusDays(DAYS_BEFORE_NUDGE)

        return ZonedDateTime.of(date, reminderTime, timeZone).toInstant().takeIf { it > now }
    }

    companion object {
        private const val DAYS_BEFORE_NUDGE = 7L

        val DEFAULT = ReminderSettings(
            isReminderEnabled = false,
            frequency = ReminderFrequency.DAILY,
            weeklyDay = DayOfWeek.SUNDAY,
            reminderTime = LocalTime.of(19, 0),
            quietFrom = LocalTime.of(22, 0),
            quietUntil = LocalTime.of(7, 0),
            isNudgeEnabled = false,
            timeZone = ZoneId.of("UTC"),
        )
    }
}

/**
 * Settings with the times the device should schedule notifications for.
 */
data class ReminderSchedule(
    val settings: ReminderSettings,
    val nextReminderAt: Timestamp?,
    val nextNudgeAt: Timestamp?,
)
