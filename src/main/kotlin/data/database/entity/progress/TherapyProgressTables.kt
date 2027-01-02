package com.simbiri.data.database.entity.progress

import com.simbiri.data.database.entity.therapy.TherapyModuleTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.dao.id.UUIDTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object TherapySessionRunTable : UUIDTable("therapy_session_runs") {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val therapySessionId = uuid("therapy_session_id").references(TherapySessionTable.id)
    val status = varchar("status", 16)
    val startedAt = timestamp("started_at")
    val startUtcOffsetMinutes = integer("start_utc_offset_minutes")
    val endedAt = timestamp("ended_at").nullable()
    val activeSeconds = integer("active_seconds")
    val moodBefore = integer("mood_before").nullable()
    val moodAfter = integer("mood_after").nullable()
    val feelingsBefore = varchar("feelings_before", 100).nullable()
    val feelingsAfter = varchar("feelings_after", 100).nullable()
    val tensionBefore = integer("tension_before").nullable()
    val tensionAfter = integer("tension_after").nullable()
    val rating = integer("rating").nullable()
    val reflectionNote = text("reflection_note").nullable()
    val clientUpdatedAt = timestamp("client_updated_at")
    val createdAt = timestamp("created_at")
    val updatedAt = timestamp("updated_at")

    init {
        index("idx_therapy_session_runs_user_started", isUnique = false, userId, startedAt)
    }
}

object TherapyModuleProgressTable : Table("therapy_module_progress") {
    val runId = uuid("run_id").references(TherapySessionRunTable.id, onDelete = ReferenceOption.CASCADE)
    val therapyModuleId = uuid("therapy_module_id").references(TherapyModuleTable.id)
    val status = varchar("status", 16)
    val activeSeconds = integer("active_seconds")
    val clientUpdatedAt = timestamp("client_updated_at")

    override val primaryKey = PrimaryKey(runId, therapyModuleId, name = "pk_therapy_module_progress")
}

object WellbeingCheckTable : UUIDTable("wellbeing_checks") {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val littleInterest = integer("little_interest")
    val feelingDown = integer("feeling_down")
    val takenAt = timestamp("taken_at")
    val createdAt = timestamp("created_at")

    init {
        index("idx_wellbeing_checks_user_taken", isUnique = false, userId, takenAt)
    }
}
