package com.simbiri.application.progress

import com.simbiri.application.preferences.ConsentGuard
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.EmotionReading
import com.simbiri.domain.policy.progress.ProgressTimePolicy
import com.simbiri.domain.repository.EmotionReadingRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

class RecordEmotionReadingsUseCase(
    private val emotionReadingRepository: EmotionReadingRepository,
    private val consentGuard: ConsentGuard,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
        runId: TherapySessionRunId,
        readings: List<EmotionReading>,
    ): ResultType<Unit, DataError> {
        val now = clock.instant()
        val problem = when {
            readings.isEmpty() || readings.size > MAX_PER_RUN ->
                "Send between 1 and $MAX_PER_RUN readings."

            readings.any { it.valence !in -1.0..1.0 || it.arousal !in -1.0..1.0 } ->
                "valence and arousal must be between -1 and 1."

            readings.any { it.confidence !in 0.0..1.0 } ->
                "confidence must be between 0 and 1."

            readings.any { ProgressTimePolicy.isInFuture(it.capturedAt, now) } ->
                "capturedAt cannot be in the future."

            else -> null
        }
        if (problem != null) {
            return ResultType.Failure(DataError.ValidationError(problem))
        }

        consentGuard.check(userId, readings.map { it.source.requiredConsent }.toSet())?.let { error ->
            return ResultType.Failure(error)
        }

        return emotionReadingRepository.saveReadings(userId, runId, readings, MAX_PER_RUN)
    }

    private companion object {
        /** Enough for averages per module, not for a recording of a face. */
        const val MAX_PER_RUN = 60
    }
}

class GetEmotionReadingsUseCase(
    private val emotionReadingRepository: EmotionReadingRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
        runId: TherapySessionRunId,
    ): ResultType<List<EmotionReading>, DataError> = emotionReadingRepository.getReadings(userId, runId)
}
