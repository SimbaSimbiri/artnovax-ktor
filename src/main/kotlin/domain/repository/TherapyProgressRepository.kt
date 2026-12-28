package com.simbiri.domain.repository

import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.JourneyEntry
import com.simbiri.domain.model.progress.WellbeingCheck
import com.simbiri.domain.model.recommendation.PracticeHistoryEntry
import com.simbiri.domain.model.therapy.TherapyRunRecord
import com.simbiri.domain.model.therapy.TherapySessionRun
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Stores users' private therapy progress.
 *
 * Every operation is limited to one user. Records of other users are
 * reported as NotFound.
 */
interface TherapyProgressRepository {

    /**
     * Atomically replaces the stored run, or null, with the result of
     * resolve. Nothing is written when resolve fails.
     */
    suspend fun saveRun(
        runId: TherapySessionRunId,
        userId: UserId,
        resolve: (stored: TherapySessionRun?) -> ResultType<TherapySessionRun, DataError>,
    ): ResultType<TherapySessionRun, DataError>

    /**
     * Returns runs started before the given time, newest first.
     */
    suspend fun getRuns(
        userId: UserId,
        startedBefore: Timestamp?,
        limit: Int,
    ): ResultType<List<TherapyRunRecord>, DataError>

    suspend fun getRun(
        runId: TherapySessionRunId,
        userId: UserId,
    ): ResultType<TherapyRunRecord, DataError>

    suspend fun deleteRun(
        runId: TherapySessionRunId,
        userId: UserId,
    ): ResultType<Unit, DataError>

    suspend fun getJourneyEntries(
        userId: UserId,
    ): ResultType<List<JourneyEntry>, DataError>

    /**
     * Returns the latest runs with their sessions' goals, newest first.
     */
    suspend fun getPracticeHistory(
        userId: UserId,
        limit: Int,
    ): ResultType<List<PracticeHistoryEntry>, DataError>

    /**
     * Stores a check once. Sending it again returns the stored answers.
     */
    suspend fun saveWellbeingCheck(
        check: WellbeingCheck,
    ): ResultType<WellbeingCheck, DataError>

    /**
     * Returns checks, newest first.
     */
    suspend fun getWellbeingChecks(
        userId: UserId,
        limit: Int,
    ): ResultType<List<WellbeingCheck>, DataError>
}
