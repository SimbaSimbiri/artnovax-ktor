package com.simbiri.domain.recommendation

import com.simbiri.domain.model.recommendation.RecommendationContext
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapySession

/**
 * Removes sessions that may be unsuitable for the user right now.
 *
 * This applies to every recommender and does not depend on consent to
 * personalization.
 */
object SessionSafetyFilter {

    private const val LOW_MOOD = 2

    private val EMOTIONALLY_DEMANDING = setOf(
        TherapyContraindication.HIGH_EMOTIONAL_INTENSITY,
        TherapyContraindication.TRAUMA_RELATED_CONTENT,
        TherapyContraindication.GRIEF_RELATED_CONTENT,
    )

    fun needsGentleContent(
        context: RecommendationContext,
    ): Boolean = context.isSupportSuggested || (context.currentMood ?: Int.MAX_VALUE) <= LOW_MOOD

    fun filter(
        sessions: List<TherapySession>,
        context: RecommendationContext,
    ): List<TherapySession> {
        val needsGentleContent = needsGentleContent(context)
        val excluded = if (needsGentleContent) {
            context.avoidedContent + EMOTIONALLY_DEMANDING
        } else {
            context.avoidedContent
        }

        return sessions.filter { session ->
            session.contraindications.none { it in excluded } &&
                    !(needsGentleContent && session.intensity == TherapyIntensity.INTENSE)
        }
    }
}
