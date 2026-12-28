package com.simbiri.application.progress

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.WellbeingCheck
import com.simbiri.domain.policy.progress.ProgressTimePolicy
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

class RecordWellbeingCheckUseCase(
    private val progressRepository: TherapyProgressRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        check: WellbeingCheck,
    ): ResultType<WellbeingCheck, DataError> {
        if (check.littleInterest !in PHQ_ANSWERS || check.feelingDown !in PHQ_ANSWERS) {
            return ResultType.Failure(
                DataError.ValidationError("Answers must be between ${PHQ_ANSWERS.first} and ${PHQ_ANSWERS.last}.")
            )
        }

        if (ProgressTimePolicy.isInFuture(check.takenAt, clock.instant())) {
            return ResultType.Failure(DataError.ValidationError("takenAt cannot be in the future."))
        }

        return progressRepository.saveWellbeingCheck(check)
    }

    private companion object {
        val PHQ_ANSWERS = 0..3
    }
}

class GetWellbeingChecksUseCase(
    private val progressRepository: TherapyProgressRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<List<WellbeingCheck>, DataError> =
        progressRepository.getWellbeingChecks(userId, MAX_CHECKS)

    private companion object {
        const val MAX_CHECKS = 100
    }
}
