package com.simbiri.domain.model.account

import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.community.CommunityParticipantRole

data class OwnedCommunity(
    val id: CommunityId,
    val name: String,
    val otherMemberCount: Int,
)

/**
 * What deleting an account would do right now.
 */
data class AccountDeletionPlan(
    val ownedCommunities: List<OwnedCommunity>,

    /** Therapy content stays available, without any details of its author. */
    val authoredContentCount: Int,
) {
    /**
     * Communities other people still use. They must be transferred or
     * deleted first, so that nobody loses one unexpectedly.
     */
    val blockingCommunities: List<OwnedCommunity>
        get() = ownedCommunities.filter { it.otherMemberCount > 0 }

    /** Communities nobody else belongs to, which are deleted as well. */
    val deletedCommunities: List<OwnedCommunity>
        get() = ownedCommunities.filter { it.otherMemberCount == 0 }

    val canDelete: Boolean
        get() = blockingCommunities.isEmpty()
}

/**
 * A user's membership of a community, or pending request to join it when
 * role is null.
 */
data class CommunityInvolvement(
    val communityId: CommunityId,
    val communityName: String,
    val role: CommunityParticipantRole?,
    val since: Timestamp,
)
