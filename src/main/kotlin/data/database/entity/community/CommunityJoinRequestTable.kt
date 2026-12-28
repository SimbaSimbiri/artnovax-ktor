package com.simbiri.data.database.entity.community

import com.simbiri.data.database.entity.user.UserTable
import org.jetbrains.exposed.sql.ReferenceOption
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.javatime.timestamp

/**
 * Pending requests only; one per user and community.
 */
object CommunityJoinRequestTable : Table("community_join_requests") {
    val communityId = uuid("community_id").references(CommunityTable.id, onDelete = ReferenceOption.CASCADE)
    val userId = uuid("user_id").references(UserTable.id, onDelete = ReferenceOption.CASCADE)
    val requestedAt = timestamp("requested_at")

    override val primaryKey = PrimaryKey(communityId, userId, name = "pk_community_join_requests")
}
