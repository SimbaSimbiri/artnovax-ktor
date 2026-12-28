package com.simbiri.application.progress

import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.TherapyRunRecord
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

class GetTherapyRunsUseCase(
    private val progressRepository: TherapyProgressRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
        startedBefore: Timestamp?,
        limit: Int,
    ): ResultType<List<TherapyRunRecord>, DataError> {
        if (limit !in 1..MAX_LIMIT) {
            return ResultType.Failure(DataError.ValidationError("limit must be between 1 and $MAX_LIMIT."))
        }

        return progressRepository.getRuns(userId, startedBefore, limit)
    }

    private companion object {
        const val MAX_LIMIT = 100
    }
}

class GetTherapyRunUseCase(
    private val progressRepository: TherapyProgressRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
        runId: TherapySessionRunId,
    ): ResultType<TherapyRunRecord, DataError> = progressRepository.getRun(runId, userId)
}

class DeleteTherapyRunUseCase(
    private val progressRepository: TherapyProgressRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
        runId: TherapySessionRunId,
    ): ResultType<Unit, DataError> = progressRepository.deleteRun(runId, userId)
}
