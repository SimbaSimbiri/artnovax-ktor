package com.simbiri.data.database.entity.auth

import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object PasswordResetCodeTable : Table("password_reset_codes") {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val codeHash = varchar("code_hash", 512)
    val expiresAt = timestamp("expires_at")
    val failedAttempts = integer("failed_attempts")
    val requestedAt = timestamp("requested_at")
    val windowStartedAt = timestamp("window_started_at")
    val requestsInWindow = integer("requests_in_window")

    override val primaryKey = PrimaryKey(userId)
}
