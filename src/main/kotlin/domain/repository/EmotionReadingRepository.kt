package com.simbiri.domain.repository

import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.EmotionReading
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

interface EmotionReadingRepository {

    /**
     * Adds readings to one of the user's runs and ignores those already
     * received. Returns Conflict when the run would exceed maxPerRun.
     */
    suspend fun saveReadings(
        userId: UserId,
        runId: TherapySessionRunId,
        readings: List<EmotionReading>,
        maxPerRun: Int,
    ): ResultType<Unit, DataError>

    /**
     * Returns readings in the order they were captured, for one run or for
     * all runs of the user.
     */
    suspend fun getReadings(
        userId: UserId,
        runId: TherapySessionRunId? = null,
    ): ResultType<List<EmotionReading>, DataError>
}
