package com.simbiri.application.community.context

import com.simbiri.domain.model.community.Community
import com.simbiri.domain.model.community.CommunityParticipantRole
import com.simbiri.domain.model.user.User

data class CommunityContext(
    val actor: User,
    val community: Community,
    /**
     * Role of the actor inside this community, or null for non-members.
     */
    val actorRole: CommunityParticipantRole?,
)
