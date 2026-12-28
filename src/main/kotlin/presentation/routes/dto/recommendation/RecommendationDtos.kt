package com.simbiri.presentation.routes.dto.recommendation

import com.simbiri.domain.model.recommendation.RecommendationReason
import com.simbiri.domain.model.recommendation.RecommendationResult
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.presentation.routes.dto.therapy.published.PublishedTherapySessionSummaryResponseDto
import com.simbiri.presentation.routes.dto.therapy.published.toPublishedSummaryResponseDto
import kotlinx.serialization.Serializable

@Serializable
data class RecommendationsResponseDto(
    val recommenderVersion: String,
    val personalized: Boolean,

    /** Show crisis resources alongside the recommendations when true. */
    val supportSuggested: Boolean,
    val recommendations: List<RecommendationDto>,
)

@Serializable
data class RecommendationDto(
    val session: PublishedTherapySessionSummaryResponseDto,
    val reasons: List<RecommendationReasonDto>,
)

/**
 * Clients translate the code into "why recommended" text.
 */
@Serializable
data class RecommendationReasonDto(
    val code: RecommendationReason.Code,
    val goal: TherapyGoal?,
)

fun RecommendationResult.toResponseDto() = RecommendationsResponseDto(
    recommenderVersion = recommenderVersion,
    personalized = isPersonalized,
    supportSuggested = isSupportSuggested,
    recommendations = recommendations.map { recommendation ->
        RecommendationDto(
            session = recommendation.session.toPublishedSummaryResponseDto(),
            reasons = recommendation.reasons.map { RecommendationReasonDto(it.code, it.goal) },
        )
    },
)
