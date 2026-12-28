package com.simbiri.presentation.routes.dto.preferences

import com.simbiri.domain.model.preferences.ConsentDecision
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.model.therapy.TherapyContraindication
import kotlinx.serialization.Serializable

@Serializable
data class ConsentDecisionDto(
    val granted: Boolean,
)

@Serializable
data class ConsentResponseDto(
    val type: ConsentType,
    val granted: Boolean,

    /** Null when the user has not been asked yet. */
    val decidedAt: String?,

    /** Do not prompt before this time after a refusal. */
    val mayAskAgainAt: String?,
)

@Serializable
data class ContentPreferencesDto(
    val avoid: Set<TherapyContraindication>,
)

fun ConsentDecision.toResponseDto() = ConsentResponseDto(
    type = type,
    granted = isGranted,
    decidedAt = decidedAt.toString(),
    mayAskAgainAt = mayAskAgainAt?.toString(),
)

/**
 * Lists every type, so clients can show the ones not decided yet.
 */
fun Map<ConsentType, ConsentDecision>.toResponseDtos(): List<ConsentResponseDto> =
    ConsentType.entries.map { type ->
        this[type]?.toResponseDto()
            ?: ConsentResponseDto(type, granted = false, decidedAt = null, mayAskAgainAt = null)
    }
