package com.simbiri.data.repository

import com.simbiri.data.database.entity.analytics.AnalyticsEventTable
import com.simbiri.data.database.entity.analytics.AnalyticsIdentityTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.analytics.AnalyticsEvent
import com.simbiri.domain.model.analytics.AnalyticsEventType
import com.simbiri.domain.model.analytics.AnalyticsSummary
import com.simbiri.domain.model.analytics.InterruptionReason
import com.simbiri.domain.model.analytics.RecommenderUsage
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.AnalyticsRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Column
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.SqlExpressionBuilder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.count
import org.jetbrains.exposed.sql.countDistinct
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insertIgnore
import org.jetbrains.exposed.sql.selectAll
import java.util.UUID

class AnalyticsRepoImpl(
    private val db: Database,
) : AnalyticsRepository {

    override suspend fun saveEvents(
        userId: UserId,
        events: List<AnalyticsEvent>,
    ): ResultType<Unit, DataError> = query("saveAnalyticsEvents") {
        AnalyticsIdentityTable.insertIgnore { row ->
            row[analyticsId] = UUID.randomUUID()
            row[AnalyticsIdentityTable.userId] = userId.value
        }
        val identity = AnalyticsIdentityTable.selectAll()
            .where { AnalyticsIdentityTable.userId eq userId.value }
            .single()[AnalyticsIdentityTable.analyticsId]

        AnalyticsEventTable.batchInsert(events, ignore = true) { event ->
            this[AnalyticsEventTable.id] = event.id
            this[AnalyticsEventTable.analyticsId] = identity
            this[AnalyticsEventTable.eventType] = event.type.name
            this[AnalyticsEventTable.occurredAt] = event.occurredAt
            this[AnalyticsEventTable.therapySessionId] = event.therapySessionId.value
            this[AnalyticsEventTable.interruptionReason] = event.interruptionReason?.name
            this[AnalyticsEventTable.isCompleted] = event.isCompleted
            this[AnalyticsEventTable.recommenderVersion] = event.recommenderVersion
            this[AnalyticsEventTable.listPosition] = event.listPosition
        }
        Unit
    }

    override suspend fun getEvents(
        userId: UserId,
    ): ResultType<List<AnalyticsEvent>, DataError> = query("getAnalyticsEvents") {
        (AnalyticsEventTable innerJoin AnalyticsIdentityTable).selectAll()
            .where { AnalyticsIdentityTable.userId eq userId.value }
            .orderBy(AnalyticsEventTable.occurredAt)
            .map { row ->
                AnalyticsEvent(
                    id = row[AnalyticsEventTable.id],
                    type = AnalyticsEventType.valueOf(row[AnalyticsEventTable.eventType]),
                    occurredAt = row[AnalyticsEventTable.occurredAt],
                    therapySessionId = TherapySessionId(row[AnalyticsEventTable.therapySessionId]),
                    interruptionReason = row[AnalyticsEventTable.interruptionReason]?.let(InterruptionReason::valueOf),
                    isCompleted = row[AnalyticsEventTable.isCompleted],
                    recommenderVersion = row[AnalyticsEventTable.recommenderVersion],
                    listPosition = row[AnalyticsEventTable.listPosition],
                )
            }
    }

    override suspend fun summarize(
        since: Timestamp,
    ): ResultType<AnalyticsSummary, DataError> = query("summarizeAnalytics") {
        val users = AnalyticsEventTable.analyticsId.countDistinct()
        val shown = countBy(AnalyticsEventTable.recommenderVersion, since, AnalyticsEventType.RECOMMENDATION_SHOWN)
        val opened = countBy(AnalyticsEventTable.recommenderVersion, since, AnalyticsEventType.RECOMMENDATION_OPENED)

        AnalyticsSummary(
            users = AnalyticsEventTable.select(users)
                .where { AnalyticsEventTable.occurredAt greaterEq since }
                .single()[users].toInt(),
            sessionsStarted = count(since, AnalyticsEventType.SESSION_STARTED),
            sessionsCompleted = count(since, AnalyticsEventType.SESSION_ENDED) {
                AnalyticsEventTable.isCompleted eq true
            },
            interruptions = countBy(
                AnalyticsEventTable.interruptionReason, since, AnalyticsEventType.SESSION_INTERRUPTED,
            ).mapKeys { (reason, _) -> InterruptionReason.valueOf(reason) },
            recommenders = (shown.keys + opened.keys).sorted().map { version ->
                RecommenderUsage(version, shown[version] ?: 0, opened[version] ?: 0)
            },
        )
    }

    override suspend fun deleteEventsBefore(
        time: Timestamp,
    ): ResultType<Int, DataError> = query("deleteOldAnalyticsEvents") {
        AnalyticsEventTable.deleteWhere { occurredAt less time }
    }

    private fun count(
        since: Timestamp,
        type: AnalyticsEventType,
        condition: SqlExpressionBuilder.() -> Op<Boolean> = { Op.TRUE },
    ): Long = AnalyticsEventTable.selectAll()
        .where {
            (AnalyticsEventTable.occurredAt greaterEq since) and
                    (AnalyticsEventTable.eventType eq type.name) and condition()
        }
        .count()

    private fun countBy(
        column: Column<String?>,
        since: Timestamp,
        type: AnalyticsEventType,
    ): Map<String, Long> {
        val total = AnalyticsEventTable.id.count()

        return AnalyticsEventTable.select(column, total)
            .where {
                (AnalyticsEventTable.occurredAt greaterEq since) and (AnalyticsEventTable.eventType eq type.name)
            }
            .groupBy(column)
            .mapNotNull { row -> row[column]?.let { value -> value to row[total] } }
            .toMap()
    }

    /** Errors leave out the user, so logs do not link them to analytics. */
    private suspend fun <T> query(
        operation: String,
        block: () -> T,
    ): ResultType<T, DataError> =
        try {
            ResultType.Success(db.dbQuery { block() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultType.Failure(databaseError(operation, e))
        }
}
