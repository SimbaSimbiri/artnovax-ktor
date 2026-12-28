package com.simbiri.data.database.entity.preferences

import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.dao.id.LongIdTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object UserConsentTable : LongIdTable("user_consents") {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val consentType = varchar("consent_type", 40)
    val isGranted = bool("is_granted")
    val decidedAt = timestamp("decided_at")

    init {
        index("idx_user_consents_user", isUnique = false, userId)
    }
}

object UserAvoidedContentTable : Table("user_avoided_content") {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val contraindication = varchar("contraindication", 64)

    override val primaryKey = PrimaryKey(userId, contraindication, name = "pk_user_avoided_content")
}
