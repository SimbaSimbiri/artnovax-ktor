package com.simbiri.application.recommendation

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.model.recommendation.CurrentState
import com.simbiri.domain.model.recommendation.RecommendationContext
import com.simbiri.domain.model.recommendation.RecommendationResult
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.model.therapy.TherapySession
import com.simbiri.domain.recommendation.SessionRecommender
import com.simbiri.domain.recommendation.SessionSafetyFilter
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock
import java.time.Duration
import java.time.ZoneId
import java.util.Locale

/**
 * Recommends published sessions.
 *
 * Practice history is only read after consent to personalization. The latest
 * wellbeing check and avoided content are always respected for safety.
 */
class GetRecommendationsUseCase(
    private val contentRepository: TherapyContentRepository,
    private val progressRepository: TherapyProgressRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val recommender: SessionRecommender,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
        timeZone: ZoneId,
        currentMood: Int?,
        locale: String?,
        limit: Int,
    ): ResultType<RecommendationResult, DataError> {
        if (limit !in 1..MAX_LIMIT) {
            return ResultType.Failure(DataError.ValidationError("limit must be between 1 and $MAX_LIMIT."))
        }
        if (currentMood != null && currentMood !in 1..5) {
            return ResultType.Failure(DataError.ValidationError("mood must be between 1 and 5."))
        }

        val sessions = when (
            val result = contentRepository.getTherapySessions(status = TherapyContentStatus.PUBLISHED)
        ) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }
        val consents = when (val result = preferencesRepository.getConsents(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }
        val avoidedContent = when (val result = preferencesRepository.getAvoidedContent(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }
        val latestCheck = when (val result = progressRepository.getWellbeingChecks(userId, limit = 1)) {
            is ResultType.Success -> result.data.firstOrNull()
            is ResultType.Failure -> return result
        }
        val isPersonalized = consents[ConsentType.PERSONALIZATION]?.isGranted == true
        val history = if (isPersonalized) {
            when (val result = progressRepository.getPracticeHistory(userId, HISTORY_SIZE)) {
                is ResultType.Success -> result.data
                is ResultType.Failure -> return result
            }
        } else {
            emptyList()
        }

        val now = clock.instant()
        val state = CurrentState.of(history, since = now - STATE_VALIDITY)
        val context = RecommendationContext(
            now = now,
            localHour = now.atZone(timeZone).hour,
            currentMood = currentMood ?: state?.mood,
            isSupportSuggested = latestCheck != null && latestCheck.isSupportSuggested &&
                    latestCheck.takenAt > now - CHECK_VALIDITY,
            avoidedContent = avoidedContent,
            history = history,
            currentState = state,
        )
        val candidates = SessionSafetyFilter.filter(sessions, context).preferLanguageOf(locale)

        return ResultType.Success(
            RecommendationResult(
                recommenderVersion = recommender.version,
                isPersonalized = isPersonalized,
                isSupportSuggested = context.isSupportSuggested,
                recommendations = recommender.rank(candidates, context).take(limit),
            )
        )
    }

    /**
     * Keeps sessions in the user's language, or all of them when there are
     * none, because some content is better than an empty screen.
     */
    private fun List<TherapySession>.preferLanguageOf(
        locale: String?,
    ): List<TherapySession> {
        val language = locale?.let(::languageOf) ?: return this

        return filter { languageOf(it.locale) == language }.ifEmpty { this }
    }

    private fun languageOf(
        locale: String,
    ): String = Locale.forLanguageTag(locale).language

    private companion object {
        const val MAX_LIMIT = 50
        const val HISTORY_SIZE = 50

        /** Feelings change, so older answers say little about now. */
        val STATE_VALIDITY: Duration = Duration.ofHours(12)

        /** PHQ-2 describes the last two weeks. */
        val CHECK_VALIDITY: Duration = Duration.ofDays(14)
    }
}
