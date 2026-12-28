package com.simbiri.data.database.entity.analytics

import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

/**
 * The only link between a user and their analytics events.
 */
object AnalyticsIdentityTable : Table("analytics_identities") {
    val analyticsId = uuid("analytics_id")
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)

    override val primaryKey = PrimaryKey(analyticsId)

    init {
        uniqueIndex("uq_analytics_identities_user", userId)
    }
}

object AnalyticsEventTable : Table("analytics_events") {
    val id = uuid("id")
    val analyticsId = uuid("analytics_id")
        .references(AnalyticsIdentityTable.analyticsId, onDelete = ReferenceOption.CASCADE)
    val eventType = varchar("event_type", 32)
    val occurredAt = timestamp("occurred_at")

    /** Not a foreign key, so analytics never prevents deleting content. */
    val therapySessionId = uuid("therapy_session_id")
    val interruptionReason = varchar("interruption_reason", 32).nullable()
    val isCompleted = bool("is_completed").nullable()
    val recommenderVersion = varchar("recommender_version", 32).nullable()
    val listPosition = integer("list_position").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index("idx_analytics_events_identity", isUnique = false, analyticsId)
        index("idx_analytics_events_occurred", isUnique = false, occurredAt)
    }
}
