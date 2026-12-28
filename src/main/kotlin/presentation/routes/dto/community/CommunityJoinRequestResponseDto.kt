package com.simbiri.presentation.routes.dto.community

import com.simbiri.domain.model.community.CommunityJoinRequest
import kotlinx.serialization.Serializable

@Serializable
data class CommunityJoinRequestResponseDto(
    val communityId: String,
    val userId: String,
    val requestedAt: String,
)

fun CommunityJoinRequest.toResponseDto(): CommunityJoinRequestResponseDto =
    CommunityJoinRequestResponseDto(
        communityId = communityId.value.toString(),
        userId = userId.value.toString(),
        requestedAt = requestedAt.toString(),
    )
