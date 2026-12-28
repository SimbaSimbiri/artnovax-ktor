package com.simbiri.data.database.entity.preferences

import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.time
import org.jetbrains.exposed.sql.javatime.timestamp

object ReminderSettingsTable : Table("reminder_settings") {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val isReminderEnabled = bool("is_reminder_enabled")
    val frequency = varchar("frequency", 16)
    val weeklyDay = varchar("weekly_day", 16)
    val reminderTime = time("reminder_time")
    val quietFrom = time("quiet_from")
    val quietUntil = time("quiet_until")
    val isNudgeEnabled = bool("is_nudge_enabled")
    val timeZone = varchar("time_zone", 64)
    val updatedAt = timestamp("updated_at")

    override val primaryKey = PrimaryKey(userId)
}
