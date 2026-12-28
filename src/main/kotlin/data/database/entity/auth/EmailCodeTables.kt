package com.simbiri.data.database.entity.auth

import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

/**
 * At most one emailed code per user, with limits on attempts and requests.
 */
abstract class EmailCodeTable(
    name: String,
) : Table(name) {
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val codeHash = varchar("code_hash", 512)
    val expiresAt = timestamp("expires_at")
    val failedAttempts = integer("failed_attempts")
    val requestedAt = timestamp("requested_at")
    val windowStartedAt = timestamp("window_started_at")
    val requestsInWindow = integer("requests_in_window")

    override val primaryKey = PrimaryKey(userId)
}

object PasswordResetCodeTable : EmailCodeTable("password_reset_codes")

object EmailVerificationCodeTable : EmailCodeTable("email_verification_codes")
