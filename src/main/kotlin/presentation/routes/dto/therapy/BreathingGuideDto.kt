package com.simbiri.presentation.routes.dto.therapy

import com.simbiri.domain.model.therapy.BreathingGuide
import com.simbiri.domain.model.therapy.BreathingShape
import kotlinx.serialization.Serializable

@Serializable
data class BreathingGuideDto(
    val shape: BreathingShape,
    val inhaleSeconds: Int,
    val holdSeconds: Int = 0,
    val exhaleSeconds: Int,
    /** Holding after breathing out. */
    val restSeconds: Int = 0,
)

fun BreathingGuideDto.toDomain() = BreathingGuide(shape, inhaleSeconds, holdSeconds, exhaleSeconds, restSeconds)

fun BreathingGuide.toDto() = BreathingGuideDto(shape, inhaleSeconds, holdSeconds, exhaleSeconds, restSeconds)
