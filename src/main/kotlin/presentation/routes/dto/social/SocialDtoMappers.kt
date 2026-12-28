package com.simbiri.presentation.routes.dto.social

import com.simbiri.domain.model.social.SocialLink
import com.simbiri.domain.model.social.SocialLinkFactory

fun SocialLink.toResponseDto(): SocialLinkResponseDto =
    SocialLinkResponseDto(
        platformName = platform.name,
        username = username,
        completeUrl = completeUrl,
    )

// req to domain mappers
fun SocialLinkUpsertDto.toDomain(): SocialLink? =
    SocialLinkFactory.createOrNull(
        platformId = platformId,
        username = username,
    )
