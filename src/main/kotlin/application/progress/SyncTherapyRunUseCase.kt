package com.simbiri.application.progress

import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.model.therapy.TherapyRunRecord
import com.simbiri.domain.model.therapy.TherapySessionRun
import com.simbiri.domain.policy.progress.TherapyRunPolicy
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

/**
 * Starts, updates, or finishes a run and returns the stored result, which
 * may include newer changes from another device.
 *
 * Archived content is accepted because a newer version may be published while
 * a user practices offline.
 */
class SyncTherapyRunUseCase(
    private val progressRepository: TherapyProgressRepository,
    private val contentRepository: TherapyContentRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        run: TherapySessionRun,
    ): ResultType<TherapyRunRecord, DataError> {
        val session = when (val result = contentRepository.getTherapySessionById(run.therapySessionId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        if (session.status != TherapyContentStatus.PUBLISHED && session.status != TherapyContentStatus.ARCHIVED) {
            return ResultType.Failure(DataError.NotFound)
        }

        TherapyRunPolicy.validate(run, session, clock.instant())?.let { error ->
            return ResultType.Failure(error)
        }

        return when (
            val result = progressRepository.saveRun(run.id, run.userId) { stored ->
                TherapyRunPolicy.merge(stored, run, session)
            }
        ) {
            is ResultType.Success -> ResultType.Success(TherapyRunRecord(result.data, session.title))
            is ResultType.Failure -> result
        }
    }
}
