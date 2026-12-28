package com.simbiri.domain.policy.community

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.Community

/**
 * Controls which parts of a community are shown to a viewer.
 */
object CommunityVisibilityPolicy {

    /**
     * Social links are for signed-in users only. The owner decides whether
     * others see them, and always sees them to be able to edit them.
     *
     * viewerId is null for signed-out visitors.
     */
    fun canSeeSocialLinks(
        community: Community,
        viewerId: UserId?,
    ): Boolean = viewerId != null &&
            (community.showSocialLinks || viewerId == community.ownerId)
}
