package com.simbiri.application.analytics

import com.simbiri.application.preferences.ConsentGuard
import com.simbiri.domain.model.analytics.AnalyticsEvent
import com.simbiri.domain.model.analytics.AnalyticsEventType
import com.simbiri.domain.model.analytics.AnalyticsSummary
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.policy.progress.ProgressTimePolicy
import com.simbiri.domain.repository.AnalyticsRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock
import java.time.Duration
import java.time.ZoneOffset

class RecordAnalyticsEventsUseCase(
    private val analyticsRepository: AnalyticsRepository,
    private val consentGuard: ConsentGuard,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
        events: List<AnalyticsEvent>,
    ): ResultType<Unit, DataError> {
        validate(events)?.let { problem ->
            return ResultType.Failure(DataError.ValidationError(problem))
        }
        consentGuard.check(userId, setOf(ConsentType.ANALYTICS))?.let { error ->
            return ResultType.Failure(error)
        }

        return analyticsRepository.saveEvents(userId, events)
    }

    private fun validate(
        events: List<AnalyticsEvent>,
    ): String? {
        val now = clock.instant()

        return when {
            events.size !in 1..MAX_BATCH_SIZE -> "Send between 1 and $MAX_BATCH_SIZE events at a time."
            events.any { ProgressTimePolicy.isInFuture(it.occurredAt, now) } -> "Events cannot be in the future."
            else -> events.firstNotNullOfOrNull(::problemWith)
        }
    }

    /** Each type has exactly the fields that describe it. */
    private fun problemWith(
        event: AnalyticsEvent,
    ): String? {
        val isInterruption = event.type == AnalyticsEventType.SESSION_INTERRUPTED
        val isEnd = event.type == AnalyticsEventType.SESSION_ENDED
        val isRecommendation = event.type == AnalyticsEventType.RECOMMENDATION_SHOWN ||
                event.type == AnalyticsEventType.RECOMMENDATION_OPENED

        return when {
            (event.interruptionReason != null) != isInterruption ->
                "interruptionReason is required for SESSION_INTERRUPTED only."

            (event.isCompleted != null) != isEnd ->
                "completed is required for SESSION_ENDED only."

            (event.recommenderVersion != null) != isRecommendation ->
                "recommenderVersion is required for recommendation events only."

            event.listPosition != null && (!isRecommendation || event.listPosition < 0) ->
                "position is only for recommendation events and starts at 0."

            (event.recommenderVersion?.length ?: 1) !in 1..MAX_VERSION_LENGTH ->
                "recommenderVersion must have 1 to $MAX_VERSION_LENGTH characters."

            else -> null
        }
    }

    private companion object {
        const val MAX_BATCH_SIZE = 100
        const val MAX_VERSION_LENGTH = 32
    }
}

class GetAnalyticsSummaryUseCase(
    private val userRepository: UserRepository,
    private val analyticsRepository: AnalyticsRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        actorId: UserId,
        days: Int,
    ): ResultType<AnalyticsSummary, DataError> {
        val actor = when (val result = userRepository.getUserById(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        return when {
            !actor.isActive || !actor.type.canViewAnalytics ->
                ResultType.Failure(DataError.Forbidden("Only administrators may view analytics."))

            days !in 1..MAX_DAYS ->
                ResultType.Failure(DataError.ValidationError("days must be between 1 and $MAX_DAYS."))

            else -> analyticsRepository.summarize(since = clock.instant() - Duration.ofDays(days.toLong()))
        }
    }

    private companion object {
        const val MAX_DAYS = 365
    }
}

/**
 * Deletes events older than the promised 13 months.
 */
class DeleteOldAnalyticsUseCase(
    private val analyticsRepository: AnalyticsRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(): ResultType<Int, DataError> =
        analyticsRepository.deleteEventsBefore(
            clock.instant().atOffset(ZoneOffset.UTC).minusMonths(RETENTION_MONTHS).toInstant()
        )

    private companion object {
        const val RETENTION_MONTHS = 13L
    }
}
