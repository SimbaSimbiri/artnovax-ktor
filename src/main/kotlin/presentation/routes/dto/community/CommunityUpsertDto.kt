package com.simbiri.presentation.routes.dto.community

import com.simbiri.presentation.routes.dto.social.SocialLinkUpsertDto
import kotlinx.serialization.Serializable

@Serializable
data class CommunityUpsertDto(
    /**
     * Optional. New communities belong to the authenticated user; on update,
     * a different value transfers ownership.
     */
    val ownerId: String? = null,
    val name: String,
    val description: String,
    val profileUrl: String? = null,
    val chatBackgroundUrl: String? = null,
    val tagline: String,
    val privateEvents: Boolean = true,
    val privatePosts: Boolean = true,
    val category: String? = null,
    val joinPermission: Int,
    /**
     * Only honored for community administrators.
     */
    val approved: Boolean? = null,
    val socialLinks: List<SocialLinkUpsertDto> = emptyList(),
)