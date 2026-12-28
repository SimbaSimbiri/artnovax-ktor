package com.simbiri.domain.model.community

import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId

/**
 * A pending request to join an APPROVAL community.
 *
 * Requests are deleted once approved, rejected, or withdrawn.
 */
data class CommunityJoinRequest(
    val communityId: CommunityId,
    val userId: UserId,
    val requestedAt: Timestamp,
)
