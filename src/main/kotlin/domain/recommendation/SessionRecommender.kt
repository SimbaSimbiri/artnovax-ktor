package com.simbiri.domain.recommendation

import com.simbiri.domain.model.recommendation.Recommendation
import com.simbiri.domain.model.recommendation.RecommendationContext
import com.simbiri.domain.model.therapy.TherapySession

/**
 * Ranks sessions for a user, best first.
 *
 * Candidates have already passed SessionSafetyFilter, so an implementation
 * such as a trained model cannot bring back unsuitable content.
 */
interface SessionRecommender {

    /** Identifies the logic behind a result when comparing recommenders. */
    val version: String

    fun rank(
        candidates: List<TherapySession>,
        context: RecommendationContext,
    ): List<Recommendation>
}
