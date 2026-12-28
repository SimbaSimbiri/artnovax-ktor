package com.simbiri.application.progress

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.JourneySummary
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

class GetJourneySummaryUseCase(
    private val progressRepository: TherapyProgressRepository,
    private val clock: Clock,
) {

    /**
     * timeZone is where the user is now, which decides what "today" means
     * for the current streak.
     */
    suspend operator fun invoke(
        userId: UserId,
        timeZone: ZoneId,
    ): ResultType<JourneySummary, DataError> =
        when (val result = progressRepository.getJourneyEntries(userId)) {
            is ResultType.Success -> ResultType.Success(
                JourneySummary.from(
                    entries = result.data,
                    today = LocalDate.ofInstant(clock.instant(), timeZone),
                )
            )

            is ResultType.Failure -> result
        }
}
