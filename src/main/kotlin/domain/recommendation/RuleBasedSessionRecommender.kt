package com.simbiri.domain.recommendation

import com.simbiri.domain.model.progress.Feeling
import com.simbiri.domain.model.recommendation.CurrentState
import com.simbiri.domain.model.recommendation.PracticeHistoryEntry
import com.simbiri.domain.model.recommendation.Recommendation
import com.simbiri.domain.model.recommendation.RecommendationContext
import com.simbiri.domain.model.recommendation.RecommendationReason
import com.simbiri.domain.model.recommendation.RecommendationReason.Code
import com.simbiri.domain.model.therapy.TherapeuticPriority
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapyRunStatus
import com.simbiri.domain.model.therapy.TherapySession
import java.time.Duration

/**
 * Ranks sessions with simple, explainable rules.
 *
 * Mental-health content always precedes art-skill content, and gentle
 * content comes first when the user is struggling. Within those groups a
 * score combines current feelings, what helped before, ratings, completion, time of day, and
 * variety. The weights are starting points, not clinically validated values.
 */
class RuleBasedSessionRecommender : SessionRecommender {

    override val version = "rules-2"

    override fun rank(
        candidates: List<TherapySession>,
        context: RecommendationContext,
    ): List<Recommendation> {
        val needsGentleContent = SessionSafetyFilter.needsGentleContent(context)
        val goalHistory = TherapyGoal.entries.associateWith { goal ->
            context.history.filter { goal in it.goals }
        }

        return candidates
            .map { session -> score(session, context, goalHistory, needsGentleContent) }
            .sortedWith(
                compareBy<Scored> { it.session.therapeuticPriority != TherapeuticPriority.MENTAL_HEALTH }
                    .thenBy { needsGentleContent && it.session.intensity != TherapyIntensity.GENTLE }
                    .thenByDescending { it.score }
                    .thenByDescending { it.session.publishedAt }
                    .thenBy { it.session.id?.value }
            )
            .map { scored -> Recommendation(scored.session, scored.reasons.take(MAX_REASONS)) }
    }

    private fun score(
        session: TherapySession,
        context: RecommendationContext,
        goalHistory: Map<TherapyGoal, List<PracticeHistoryEntry>>,
        needsGentleContent: Boolean,
    ): Scored {
        var score = 0.0
        val reasons = mutableListOf<RecommendationReason>()

        if (needsGentleContent && session.intensity == TherapyIntensity.GENTLE) {
            reasons += RecommendationReason(Code.GENTLE_FOR_NOW)
        }

        session.goalTags.filter { it in helpfulGoals(context.currentState) }.minOrNull()?.let { goal ->
            score += FEELINGS_BONUS
            reasons += RecommendationReason(Code.FITS_FEELINGS, goal)
        }

        val sessionRuns = context.history.filter { it.seriesId == session.seriesId }
        val averageRating = sessionRuns.mapNotNull { it.rating }.averageOrNull()
        if (averageRating != null) {
            score += (averageRating - NEUTRAL_RATING) * RATING_WEIGHT
            if (averageRating >= HIGH_RATING) reasons += RecommendationReason(Code.RATED_HIGHLY)
        }

        session.goalTags
            .map { goal -> goal to moodEffect(goalHistory.getValue(goal)) }
            .maxByOrNull { (_, effect) -> effect }
            ?.let { (goal, effect) ->
                score += effect
                if (effect >= NOTICEABLE_MOOD_EFFECT) {
                    reasons += RecommendationReason(Code.GOAL_HELPED_BEFORE, goal)
                }
            }

        session.goalTags
            .mapNotNull { goal -> completionRate(goalHistory.getValue(goal)) }
            .averageOrNull()
            ?.let { rate -> score += (rate - NEUTRAL_COMPLETION_RATE) * COMPLETION_WEIGHT }

        session.goalTags.firstOrNull { it in goalsFor(context.localHour) }?.let { goal ->
            score += TIME_OF_DAY_BONUS
            reasons += RecommendationReason(Code.FITS_TIME_OF_DAY, goal)
        }

        if (context.history.isNotEmpty() && sessionRuns.isEmpty()) {
            score += NEW_SESSION_BONUS
            reasons += RecommendationReason(Code.NEW_FOR_YOU)
        }

        if (sessionRuns.any { it.status == TherapyRunStatus.COMPLETED && it.startedAt > context.now - RECENTLY }) {
            score -= RECENTLY_COMPLETED_PENALTY
        }

        if (reasons.isEmpty()) {
            reasons += RecommendationReason(Code.SUPPORTS_GOAL, session.goalTags.minOrNull())
        }

        return Scored(session, score, reasons)
    }

    /**
     * The average mood change, pulled towards zero while there are few runs
     * so that one good or bad day does not dominate.
     */
    private fun moodEffect(
        runs: List<PracticeHistoryEntry>,
    ): Double {
        val changes = runs.mapNotNull { it.moodChange }

        return changes.sum().toDouble() / (changes.size + MOOD_EVIDENCE_NEEDED)
    }

    private fun completionRate(
        runs: List<PracticeHistoryEntry>,
    ): Double? {
        val finished = runs.filter { it.status != TherapyRunStatus.IN_PROGRESS }

        return finished.takeIf { it.isNotEmpty() }
            ?.let { it.count { run -> run.status == TherapyRunStatus.COMPLETED }.toDouble() / it.size }
    }

    /**
     * What may help right now. These pairs need the review of a psychologist
     * and only change the order of sessions.
     */
    private fun helpfulGoals(
        state: CurrentState?,
    ): Set<TherapyGoal> {
        if (state == null) return emptySet()
        val forBody = if ((state.tension ?: 0) >= HIGH_TENSION) {
            setOf(TherapyGoal.RELAXATION, TherapyGoal.GROUNDING)
        } else {
            emptySet()
        }
        return state.feelings.flatMapTo(forBody.toMutableSet()) { feeling ->
            when (feeling) {
                Feeling.STRESSED, Feeling.OVERWHELMED -> setOf(TherapyGoal.STRESS_RELIEF, TherapyGoal.RELAXATION)
                Feeling.ANXIOUS -> setOf(TherapyGoal.GROUNDING, TherapyGoal.RELAXATION)
                Feeling.TIRED -> setOf(TherapyGoal.RELAXATION, TherapyGoal.SLEEP_SUPPORT)
                Feeling.SAD, Feeling.LONELY -> setOf(TherapyGoal.EMOTIONAL_PROCESSING, TherapyGoal.SELF_EXPRESSION)
                Feeling.ANGRY -> setOf(TherapyGoal.STRESS_RELIEF, TherapyGoal.SELF_EXPRESSION)
                Feeling.NUMB -> setOf(TherapyGoal.GROUNDING, TherapyGoal.MINDFULNESS)
                Feeling.CALM, Feeling.CONTENT, Feeling.HOPEFUL, Feeling.GRATEFUL, Feeling.ENERGETIC -> emptySet()
            }
        }
    }

    private fun goalsFor(
        localHour: Int,
    ): Set<TherapyGoal> = when (localHour) {
        in 5..10 -> setOf(TherapyGoal.FOCUS, TherapyGoal.MINDFULNESS)
        in 20..23, in 0..4 -> setOf(TherapyGoal.SLEEP_SUPPORT, TherapyGoal.RELAXATION)
        else -> emptySet()
    }

    private fun List<Number>.averageOrNull(): Double? =
        if (isEmpty()) null else sumOf { it.toDouble() } / size

    private class Scored(
        val session: TherapySession,
        val score: Double,
        val reasons: List<RecommendationReason>,
    )

    private companion object {
        const val MAX_REASONS = 2
        const val NEUTRAL_RATING = 3
        const val HIGH_RATING = 4
        const val RATING_WEIGHT = 0.5
        const val MOOD_EVIDENCE_NEEDED = 2
        const val NOTICEABLE_MOOD_EFFECT = 0.5
        const val NEUTRAL_COMPLETION_RATE = 0.5
        const val COMPLETION_WEIGHT = 0.5
        const val HIGH_TENSION = 4
        const val FEELINGS_BONUS = 0.75
        const val TIME_OF_DAY_BONUS = 0.5
        const val NEW_SESSION_BONUS = 0.25
        const val RECENTLY_COMPLETED_PENALTY = 1.5
        val RECENTLY: Duration = Duration.ofDays(2)
    }
}
