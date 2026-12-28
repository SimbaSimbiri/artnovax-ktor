package com.simbiri.application.community

import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.Community
import com.simbiri.domain.model.community.JoinPermission
import com.simbiri.domain.model.social.SocialLink

/**
 * Client-supplied values for creating or updating a community.
 *
 * ownerId and approved are only requests: use cases decide the persisted
 * values after checking what the authenticated user may do. Null means the
 * client expressed no preference; updates then keep the current value.
 */
data class CommunityWriteRequest(
    val ownerId: UserId?,
    val approved: Boolean?,
    val name: String,
    val description: String,
    val profileUrl: String?,
    val joinPermission: JoinPermission,
    val chatBackgroundUrl: String?,
    val tagline: String,
    val privateEvents: Boolean,
    val privatePosts: Boolean,
    val category: String?,
    val socialLinks: List<SocialLink>?,
    val showSocialLinks: Boolean?,
) {

    fun toCommunity(
        id: CommunityId?,
        ownerId: UserId,
        approved: Boolean,
        socialLinks: List<SocialLink> = this.socialLinks.orEmpty(),
        showSocialLinks: Boolean = this.showSocialLinks ?: true,
    ): Community = Community(
        id = id,
        ownerId = ownerId,
        name = name,
        description = description,
        profileUrl = profileUrl,
        memberCount = 0,
        joinPermission = joinPermission,
        chatBackgroundUrl = chatBackgroundUrl,
        tagline = tagline,
        privateEvents = privateEvents,
        privatePosts = privatePosts,
        category = category,
        approved = approved,
        socialLinks = socialLinks,
        showSocialLinks = showSocialLinks,
    )
}
