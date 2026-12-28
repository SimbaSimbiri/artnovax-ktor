package com.simbiri.data.database.entity.safety

import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object CrisisResourceTable : Table("crisis_resources") {
    val id = uuid("id")
    val countryCode = varchar("country_code", 2).nullable()
    val name = varchar("name", 150)
    val description = varchar("description", 500)
    val phone = varchar("phone", 30).nullable()
    val textNumber = varchar("text_number", 30).nullable()
    val website = varchar("website", 255).nullable()
    val availability = varchar("availability", 100)
    val sortOrder = integer("sort_order")
    val verifiedAt = timestamp("verified_at")

    override val primaryKey = PrimaryKey(id)

    init {
        index("idx_crisis_resources_country", isUnique = false, countryCode)
    }
}

object ContentReportTable : Table("content_reports") {
    val id = uuid("id")
    val reporterId = uuid("reporter_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val therapySessionId = uuid("therapy_session_id").references(TherapySessionTable.id)
    val reason = varchar("reason", 32)
    val details = text("details").nullable()
    val status = varchar("status", 16)
    val createdAt = timestamp("created_at")
    val closedAt = timestamp("closed_at").nullable()

    override val primaryKey = PrimaryKey(id)

    init {
        index("idx_content_reports_reporter", isUnique = false, reporterId)
        index("idx_content_reports_status_created", isUnique = false, status, createdAt)
    }
}
