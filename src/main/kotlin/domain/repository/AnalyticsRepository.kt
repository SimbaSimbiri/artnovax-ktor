package com.simbiri.domain.repository

import com.simbiri.domain.model.analytics.AnalyticsEvent
import com.simbiri.domain.model.analytics.AnalyticsSummary
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

interface AnalyticsRepository {

    /**
     * Stores events under the user's random analytics id. Events that were
     * already received are ignored.
     */
    suspend fun saveEvents(
        userId: UserId,
        events: List<AnalyticsEvent>,
    ): ResultType<Unit, DataError>

    /**
     * Returns the user's own events, oldest first.
     */
    suspend fun getEvents(
        userId: UserId,
    ): ResultType<List<AnalyticsEvent>, DataError>

    suspend fun summarize(
        since: Timestamp,
    ): ResultType<AnalyticsSummary, DataError>

    /**
     * Returns how many events were deleted.
     */
    suspend fun deleteEventsBefore(
        time: Timestamp,
    ): ResultType<Int, DataError>
}
