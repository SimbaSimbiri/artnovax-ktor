package com.simbiri.presentation.routes.dto.social

import kotlinx.serialization.Serializable

/**
 * username is the complete http(s) address for the website platform.
 */
@Serializable
data class SocialLinkUpsertDto(
    val platformId: Int,
    val username: String,
)
