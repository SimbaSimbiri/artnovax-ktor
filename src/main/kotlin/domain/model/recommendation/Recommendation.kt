package com.simbiri.domain.model.recommendation

import com.simbiri.domain.model.common.TherapySessionSeriesId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.progress.Feeling
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyRunStatus
import com.simbiri.domain.model.therapy.TherapySession

/**
 * A past run together with what its session was meant to support.
 */
data class PracticeHistoryEntry(
    val seriesId: TherapySessionSeriesId,
    val goals: Set<TherapyGoal>,
    val status: TherapyRunStatus,
    val startedAt: Timestamp,
    val startUtcOffsetMinutes: Int,
    val moodBefore: Int?,
    val moodAfter: Int?,
    val rating: Int?,
    val feelingsBefore: Set<Feeling> = emptySet(),
    val feelingsAfter: Set<Feeling> = emptySet(),
    val tensionBefore: Int? = null,
    val tensionAfter: Int? = null,
) {
    val moodChange: Int?
        get() = if (moodBefore == null || moodAfter == null) null else moodAfter - moodBefore
}

/** How the user said they feel, without any guessing. */
data class CurrentState(
    val mood: Int?,
    val feelings: Set<Feeling>,
    val tension: Int?,
) {
    companion object {
        /**
         * From the latest run, as long as it was recent. What was said after
         * the session counts more than what was said before it.
         */
        fun of(
            history: List<PracticeHistoryEntry>,
            since: Timestamp,
        ): CurrentState? = history.filter { it.startedAt >= since }.maxByOrNull { it.startedAt }?.let { run ->
            CurrentState(
                mood = run.moodAfter ?: run.moodBefore,
                feelings = run.feelingsAfter.ifEmpty { run.feelingsBefore },
                tension = run.tensionAfter ?: run.tensionBefore,
            )
        }
    }
}

/**
 * What a recommender may know about the user.
 *
 * history is empty unless the user consented to personalization.
 */
data class RecommendationContext(
    val now: Timestamp,
    val localHour: Int,
    val currentMood: Int?,
    val isSupportSuggested: Boolean,
    val avoidedContent: Set<TherapyContraindication>,
    val history: List<PracticeHistoryEntry>,

    /** Null when the user said nothing lately, or did not consent to personalization. */
    val currentState: CurrentState? = null,
)

data class Recommendation(
    val session: TherapySession,
    val reasons: List<RecommendationReason>,
)

/**
 * Why a session is recommended. Clients turn the code into localized text;
 * goal is set where the code refers to one.
 */
data class RecommendationReason(
    val code: Code,
    val goal: TherapyGoal? = null,
) {
    enum class Code {
        /** Gentle content because of a low mood or wellbeing check. */
        GENTLE_FOR_NOW,

        /** The goal suits what the user said about their feelings or body. */
        FITS_FEELINGS,

        /** Sessions with this goal improved the user's mood before. */
        GOAL_HELPED_BEFORE,

        /** The user rated this session highly. */
        RATED_HIGHLY,

        /** The goal suits the time of day. */
        FITS_TIME_OF_DAY,

        /** The user has not tried this session yet. */
        NEW_FOR_YOU,

        /** What the session is generally meant to support. */
        SUPPORTS_GOAL,
    }
}

data class RecommendationResult(
    val recommenderVersion: String,
    val isPersonalized: Boolean,
    val isSupportSuggested: Boolean,
    val recommendations: List<Recommendation>,
)
