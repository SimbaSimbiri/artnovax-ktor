package com.simbiri.data.repository

import com.simbiri.data.database.entity.progress.TherapyModuleProgressTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.entity.progress.WellbeingCheckTable
import com.simbiri.data.database.entity.therapy.TherapySessionGoalTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.common.TherapyModuleId
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.TherapySessionSeriesId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.common.WellbeingCheckId
import com.simbiri.domain.model.progress.Feeling
import com.simbiri.domain.model.progress.JourneyEntry
import com.simbiri.domain.model.progress.WellbeingCheck
import com.simbiri.domain.model.recommendation.PracticeHistoryEntry
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyModuleProgress
import com.simbiri.domain.model.therapy.TherapyModuleProgressStatus
import com.simbiri.domain.model.therapy.TherapyRunRecord
import com.simbiri.domain.model.therapy.TherapyRunStatus
import com.simbiri.domain.model.therapy.TherapySessionRun
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.andWhere
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.statements.UpdateBuilder
import org.jetbrains.exposed.sql.update
import java.time.Clock
import java.util.UUID

class TherapyProgressRepoImpl(
    private val db: Database,
    private val clock: Clock,
) : TherapyProgressRepository {

    override suspend fun saveRun(
        runId: TherapySessionRunId,
        userId: UserId,
        resolve: (stored: TherapySessionRun?) -> ResultType<TherapySessionRun, DataError>,
    ): ResultType<TherapySessionRun, DataError> = query("saveTherapyRun", userId) {
        // Locked so that two devices cannot overwrite each other's changes.
        val storedRow = TherapySessionRunTable.selectAll()
            .where { TherapySessionRunTable.id eq runId.value }
            .forUpdate()
            .singleOrNull()

        if (storedRow != null && storedRow[TherapySessionRunTable.userId] != userId.value) {
            return@query ResultType.Failure(DataError.NotFound)
        }

        val stored = storedRow?.toRun(loadModules(listOf(runId.value))[runId.value].orEmpty())
        val run = when (val resolved = resolve(stored)) {
            is ResultType.Success -> resolved.data
            is ResultType.Failure -> return@query resolved
        }
        val now = clock.instant()

        if (stored == null) {
            TherapySessionRunTable.insert { row ->
                row[id] = runId.value
                row[TherapySessionRunTable.userId] = userId.value
                row[therapySessionId] = run.therapySessionId.value
                row[createdAt] = now
                row.setMutableValues(run, now)
            }
        } else {
            TherapySessionRunTable.update({ TherapySessionRunTable.id eq runId.value }) { row ->
                row.setMutableValues(run, now)
            }
            TherapyModuleProgressTable.deleteWhere { TherapyModuleProgressTable.runId eq runId.value }
        }

        TherapyModuleProgressTable.batchInsert(run.modules) { module ->
            this[TherapyModuleProgressTable.runId] = runId.value
            this[TherapyModuleProgressTable.therapyModuleId] = module.therapyModuleId.value
            this[TherapyModuleProgressTable.status] = module.status.name
            this[TherapyModuleProgressTable.activeSeconds] = module.activeSeconds
            this[TherapyModuleProgressTable.clientUpdatedAt] = module.clientUpdatedAt
        }

        ResultType.Success(run)
    }

    override suspend fun getRuns(
        userId: UserId,
        startedBefore: Timestamp?,
        limit: Int,
    ): ResultType<List<TherapyRunRecord>, DataError> = query("getTherapyRuns", userId) {
        val rows = (TherapySessionRunTable innerJoin TherapySessionTable).selectAll()
            .where { TherapySessionRunTable.userId eq userId.value }
            .apply {
                startedBefore?.let { before -> andWhere { TherapySessionRunTable.startedAt less before } }
            }
            .orderBy(TherapySessionRunTable.startedAt, SortOrder.DESC)
            .limit(limit)
            .toList()

        ResultType.Success(rows.toRecords())
    }

    override suspend fun getRun(
        runId: TherapySessionRunId,
        userId: UserId,
    ): ResultType<TherapyRunRecord, DataError> = query("getTherapyRun", userId) {
        (TherapySessionRunTable innerJoin TherapySessionTable).selectAll()
            .where { (TherapySessionRunTable.id eq runId.value) and (TherapySessionRunTable.userId eq userId.value) }
            .toList()
            .toRecords()
            .singleOrNull()
            ?.let { record -> ResultType.Success(record) }
            ?: ResultType.Failure(DataError.NotFound)
    }

    override suspend fun deleteRun(
        runId: TherapySessionRunId,
        userId: UserId,
    ): ResultType<Unit, DataError> = query("deleteTherapyRun", userId) {
        val deletedCount = TherapySessionRunTable.deleteWhere {
            (TherapySessionRunTable.id eq runId.value) and (TherapySessionRunTable.userId eq userId.value)
        }

        if (deletedCount == 0) ResultType.Failure(DataError.NotFound) else ResultType.Success(Unit)
    }

    override suspend fun getJourneyEntries(
        userId: UserId,
    ): ResultType<List<JourneyEntry>, DataError> = query("getJourneyEntries", userId) {
        ResultType.Success(
            TherapySessionRunTable
                .select(
                    TherapySessionRunTable.status,
                    TherapySessionRunTable.startedAt,
                    TherapySessionRunTable.startUtcOffsetMinutes,
                    TherapySessionRunTable.activeSeconds,
                    TherapySessionRunTable.moodBefore,
                    TherapySessionRunTable.moodAfter,
                )
                .where { TherapySessionRunTable.userId eq userId.value }
                .map { row ->
                    JourneyEntry(
                        status = TherapyRunStatus.valueOf(row[TherapySessionRunTable.status]),
                        startedAt = row[TherapySessionRunTable.startedAt],
                        startUtcOffsetMinutes = row[TherapySessionRunTable.startUtcOffsetMinutes],
                        activeSeconds = row[TherapySessionRunTable.activeSeconds],
                        moodBefore = row[TherapySessionRunTable.moodBefore],
                        moodAfter = row[TherapySessionRunTable.moodAfter],
                    )
                }
        )
    }

    override suspend fun getPracticeHistory(
        userId: UserId,
        limit: Int,
    ): ResultType<List<PracticeHistoryEntry>, DataError> = query("getPracticeHistory", userId) {
        val rows = (TherapySessionRunTable innerJoin TherapySessionTable).selectAll()
            .where { TherapySessionRunTable.userId eq userId.value }
            .orderBy(TherapySessionRunTable.startedAt, SortOrder.DESC)
            .limit(limit)
            .toList()
        val sessionIds = rows.map { row -> row[TherapySessionRunTable.therapySessionId] }.distinct()
        val goalsBySessionId = TherapySessionGoalTable.selectAll()
            .where { TherapySessionGoalTable.therapySessionId inList sessionIds }
            .groupBy(
                keySelector = { row -> row[TherapySessionGoalTable.therapySessionId] },
                valueTransform = { row -> TherapyGoal.valueOf(row[TherapySessionGoalTable.goal]) },
            )

        ResultType.Success(
            rows.map { row ->
                PracticeHistoryEntry(
                    seriesId = TherapySessionSeriesId(row[TherapySessionTable.seriesId]),
                    goals = goalsBySessionId[row[TherapySessionRunTable.therapySessionId]].orEmpty().toSet(),
                    status = TherapyRunStatus.valueOf(row[TherapySessionRunTable.status]),
                    startedAt = row[TherapySessionRunTable.startedAt],
                    startUtcOffsetMinutes = row[TherapySessionRunTable.startUtcOffsetMinutes],
                    moodBefore = row[TherapySessionRunTable.moodBefore],
                    moodAfter = row[TherapySessionRunTable.moodAfter],
                    rating = row[TherapySessionRunTable.rating],
                    feelingsBefore = row[TherapySessionRunTable.feelingsBefore].toFeelings(),
                    feelingsAfter = row[TherapySessionRunTable.feelingsAfter].toFeelings(),
                    tensionBefore = row[TherapySessionRunTable.tensionBefore],
                    tensionAfter = row[TherapySessionRunTable.tensionAfter],
                )
            }
        )
    }

    override suspend fun saveWellbeingCheck(
        check: WellbeingCheck,
    ): ResultType<WellbeingCheck, DataError> = query("saveWellbeingCheck", check.userId) {
        val stored = WellbeingCheckTable.selectAll()
            .where { WellbeingCheckTable.id eq check.id.value }
            .singleOrNull()
            ?.toWellbeingCheck()

        when {
            stored == null -> {
                WellbeingCheckTable.insert { row ->
                    row[id] = check.id.value
                    row[userId] = check.userId.value
                    row[littleInterest] = check.littleInterest
                    row[feelingDown] = check.feelingDown
                    row[takenAt] = check.takenAt
                    row[createdAt] = clock.instant()
                }
                ResultType.Success(check)
            }

            stored.userId != check.userId -> ResultType.Failure(DataError.NotFound)
            else -> ResultType.Success(stored)
        }
    }

    override suspend fun getWellbeingChecks(
        userId: UserId,
        limit: Int,
    ): ResultType<List<WellbeingCheck>, DataError> = query("getWellbeingChecks", userId) {
        ResultType.Success(
            WellbeingCheckTable.selectAll()
                .where { WellbeingCheckTable.userId eq userId.value }
                .orderBy(WellbeingCheckTable.takenAt, SortOrder.DESC)
                .limit(limit)
                .map { row -> row.toWellbeingCheck() }
        )
    }

    private suspend fun <T> query(
        operation: String,
        userId: UserId,
        block: () -> ResultType<T, DataError>,
    ): ResultType<T, DataError> =
        try {
            db.dbQuery { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultType.Failure(databaseError(operation, e, details = "userId=${userId.value}"))
        }

    private fun List<ResultRow>.toRecords(): List<TherapyRunRecord> {
        val modulesByRunId = loadModules(map { row -> row[TherapySessionRunTable.id].value })

        return map { row ->
            TherapyRunRecord(
                run = row.toRun(modulesByRunId[row[TherapySessionRunTable.id].value].orEmpty()),
                sessionTitle = row[TherapySessionTable.title],
            )
        }
    }

    private fun loadModules(
        runIds: List<UUID>,
    ): Map<UUID, List<TherapyModuleProgress>> =
        TherapyModuleProgressTable.selectAll()
            .where { TherapyModuleProgressTable.runId inList runIds }
            .groupBy(
                keySelector = { row -> row[TherapyModuleProgressTable.runId] },
                valueTransform = { row ->
                    TherapyModuleProgress(
                        therapyModuleId = TherapyModuleId(row[TherapyModuleProgressTable.therapyModuleId]),
                        status = TherapyModuleProgressStatus.valueOf(row[TherapyModuleProgressTable.status]),
                        activeSeconds = row[TherapyModuleProgressTable.activeSeconds],
                        clientUpdatedAt = row[TherapyModuleProgressTable.clientUpdatedAt],
                    )
                },
            )

    private fun UpdateBuilder<*>.setMutableValues(
        run: TherapySessionRun,
        now: Timestamp,
    ) {
        this[TherapySessionRunTable.status] = run.status.name
        this[TherapySessionRunTable.startedAt] = run.startedAt
        this[TherapySessionRunTable.startUtcOffsetMinutes] = run.startUtcOffsetMinutes
        this[TherapySessionRunTable.endedAt] = run.endedAt
        this[TherapySessionRunTable.activeSeconds] = run.activeSeconds
        this[TherapySessionRunTable.moodBefore] = run.moodBefore
        this[TherapySessionRunTable.moodAfter] = run.moodAfter
        this[TherapySessionRunTable.feelingsBefore] = run.feelingsBefore.encoded()
        this[TherapySessionRunTable.feelingsAfter] = run.feelingsAfter.encoded()
        this[TherapySessionRunTable.tensionBefore] = run.tensionBefore
        this[TherapySessionRunTable.tensionAfter] = run.tensionAfter
        this[TherapySessionRunTable.rating] = run.rating
        this[TherapySessionRunTable.reflectionNote] = run.reflectionNote
        this[TherapySessionRunTable.clientUpdatedAt] = run.clientUpdatedAt
        this[TherapySessionRunTable.updatedAt] = now
    }

    private fun ResultRow.toRun(
        modules: List<TherapyModuleProgress>,
    ) = TherapySessionRun(
        id = TherapySessionRunId(this[TherapySessionRunTable.id].value),
        userId = UserId(this[TherapySessionRunTable.userId]),
        therapySessionId = TherapySessionId(this[TherapySessionRunTable.therapySessionId]),
        status = TherapyRunStatus.valueOf(this[TherapySessionRunTable.status]),
        startedAt = this[TherapySessionRunTable.startedAt],
        startUtcOffsetMinutes = this[TherapySessionRunTable.startUtcOffsetMinutes],
        endedAt = this[TherapySessionRunTable.endedAt],
        moodBefore = this[TherapySessionRunTable.moodBefore],
        moodAfter = this[TherapySessionRunTable.moodAfter],
        rating = this[TherapySessionRunTable.rating],
        reflectionNote = this[TherapySessionRunTable.reflectionNote],
        feelingsBefore = this[TherapySessionRunTable.feelingsBefore].toFeelings(),
        feelingsAfter = this[TherapySessionRunTable.feelingsAfter].toFeelings(),
        tensionBefore = this[TherapySessionRunTable.tensionBefore],
        tensionAfter = this[TherapySessionRunTable.tensionAfter],
        modules = modules,
        clientUpdatedAt = this[TherapySessionRunTable.clientUpdatedAt],
    )

    private fun Set<Feeling>.encoded(): String? = if (isEmpty()) null else joinToString(",") { it.name }

    private fun String?.toFeelings(): Set<Feeling> = Feeling.known(this?.split(",").orEmpty())

    private fun ResultRow.toWellbeingCheck() = WellbeingCheck(
        id = WellbeingCheckId(this[WellbeingCheckTable.id].value),
        userId = UserId(this[WellbeingCheckTable.userId]),
        littleInterest = this[WellbeingCheckTable.littleInterest],
        feelingDown = this[WellbeingCheckTable.feelingDown],
        takenAt = this[WellbeingCheckTable.takenAt],
    )
}
