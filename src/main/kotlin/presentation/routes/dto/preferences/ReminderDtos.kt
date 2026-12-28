package com.simbiri.presentation.routes.dto.preferences

import com.simbiri.domain.model.preferences.ReminderFrequency
import com.simbiri.domain.model.preferences.ReminderSchedule
import com.simbiri.domain.model.preferences.ReminderSettings
import com.simbiri.presentation.routes.dto.InvalidField
import com.simbiri.presentation.routes.dto.parsing
import kotlinx.serialization.Serializable
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Times are local and use the format HH:mm, such as 19:30.
 */
@Serializable
data class ReminderSettingsDto(
    val reminderEnabled: Boolean,
    val frequency: ReminderFrequency,

    /** Only used for weekly reminders. */
    val weeklyDay: DayOfWeek = DayOfWeek.SUNDAY,
    val reminderTime: String,

    /** May pass midnight. Equal times turn quiet hours off. */
    val quietFrom: String,
    val quietUntil: String,

    /** One message after seven days without practice. */
    val nudgeEnabled: Boolean,

    /** Such as Africa/Nairobi. */
    val timeZone: String,
)

@Serializable
data class ReminderScheduleDto(
    val settings: ReminderSettingsDto,

    /** When to show the next notification of each kind, or null for none. */
    val nextReminderAt: String?,
    val nextNudgeAt: String?,
)

private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

fun ReminderSettingsDto.toSettingsOrFailure() = parsing {
    ReminderSettings(
        isReminderEnabled = reminderEnabled,
        frequency = frequency,
        weeklyDay = weeklyDay,
        reminderTime = localTime("reminderTime", reminderTime),
        quietFrom = localTime("quietFrom", quietFrom),
        quietUntil = localTime("quietUntil", quietUntil),
        isNudgeEnabled = nudgeEnabled,
        timeZone = zone(timeZone),
    )
}

fun ReminderSchedule.toResponseDto() = ReminderScheduleDto(
    settings = settings.toDto(),
    nextReminderAt = nextReminderAt?.toString(),
    nextNudgeAt = nextNudgeAt?.toString(),
)

fun ReminderSettings.toDto() = ReminderSettingsDto(
    reminderEnabled = isReminderEnabled,
    frequency = frequency,
    weeklyDay = weeklyDay,
    reminderTime = reminderTime.format(TIME_FORMAT),
    quietFrom = quietFrom.format(TIME_FORMAT),
    quietUntil = quietUntil.format(TIME_FORMAT),
    nudgeEnabled = isNudgeEnabled,
    timeZone = timeZone.id,
)

private fun localTime(
    field: String,
    value: String,
): LocalTime = try {
    LocalTime.parse(value, TIME_FORMAT)
} catch (_: DateTimeException) {
    throw InvalidField("$field must use the format HH:mm, such as 19:30.")
}

private fun zone(
    value: String,
): ZoneId = try {
    ZoneId.of(value)
} catch (_: DateTimeException) {
    throw InvalidField("timeZone must be a time-zone name such as Africa/Nairobi.")
}
