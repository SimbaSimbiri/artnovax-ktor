package com.simbiri.data.database.entity.progress

import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object EmotionReadingTable : Table("emotion_readings") {
    val id = uuid("id")
    val runId = uuid("run_id").references(TherapySessionRunTable.id, onDelete = ReferenceOption.CASCADE)
    val emotionSource = varchar("source", 16)
    val phase = varchar("phase", 16)
    val valence = double("valence")
    val arousal = double("arousal")
    val confidence = double("confidence")
    val capturedAt = timestamp("captured_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index("idx_emotion_readings_run", isUnique = false, runId)
    }
}
