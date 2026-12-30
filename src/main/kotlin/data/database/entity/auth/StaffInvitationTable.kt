package com.simbiri.data.database.entity.auth

import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

object StaffInvitationTable : Table("staff_invitations") {
    val id = uuid("id")

    /** Normalized, like the addresses of users. */
    val emailAddress = varchar("email_address", 255).uniqueIndex()
    val userType = integer("user_type")
    val codeHash = varchar("code_hash", 512)
    val attempts = integer("attempts")
    val createdAt = timestamp("created_at")
    val expiresAt = timestamp("expires_at")

    override val primaryKey = PrimaryKey(id)
}
