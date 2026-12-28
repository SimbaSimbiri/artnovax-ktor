package com.simbiri.data.repository

import com.simbiri.data.database.entity.progress.EmotionReadingTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.common.EmotionReadingId
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.EmotionPhase
import com.simbiri.domain.model.progress.EmotionReading
import com.simbiri.domain.model.progress.EmotionSource
import com.simbiri.domain.repository.EmotionReadingRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.andWhere
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.selectAll

class EmotionReadingRepoImpl(
    private val db: Database,
) : EmotionReadingRepository {

    override suspend fun saveReadings(
        userId: UserId,
        runId: TherapySessionRunId,
        readings: List<EmotionReading>,
        maxPerRun: Int,
    ): ResultType<Unit, DataError> = query("saveEmotionReadings", userId) {
        // Locked so that simultaneous requests cannot exceed the limit.
        TherapySessionRunTable.selectAll()
            .where { (TherapySessionRunTable.id eq runId.value) and (TherapySessionRunTable.userId eq userId.value) }
            .forUpdate()
            .singleOrNull()
            ?: return@query ResultType.Failure(DataError.NotFound)

        val storedIds = EmotionReadingTable.select(EmotionReadingTable.id)
            .where { EmotionReadingTable.runId eq runId.value }
            .map { row -> row[EmotionReadingTable.id] }
            .toSet()
        val newReadings = readings.filter { it.id.value !in storedIds }

        if (storedIds.size + newReadings.size > maxPerRun) {
            return@query ResultType.Failure(
                DataError.Conflict("A run can have at most $maxPerRun emotion readings. Send averages instead.")
            )
        }

        EmotionReadingTable.batchInsert(newReadings, ignore = true) { reading ->
            this[EmotionReadingTable.id] = reading.id.value
            this[EmotionReadingTable.runId] = runId.value
            this[EmotionReadingTable.emotionSource] = reading.source.name
            this[EmotionReadingTable.phase] = reading.phase.name
            this[EmotionReadingTable.valence] = reading.valence
            this[EmotionReadingTable.arousal] = reading.arousal
            this[EmotionReadingTable.confidence] = reading.confidence
            this[EmotionReadingTable.capturedAt] = reading.capturedAt
        }
        ResultType.Success(Unit)
    }

    override suspend fun getReadings(
        userId: UserId,
        runId: TherapySessionRunId?,
    ): ResultType<List<EmotionReading>, DataError> = query("getEmotionReadings", userId) {
        ResultType.Success(
            (EmotionReadingTable innerJoin TherapySessionRunTable).selectAll()
                .where { TherapySessionRunTable.userId eq userId.value }
                .apply { runId?.let { id -> andWhere { EmotionReadingTable.runId eq id.value } } }
                .orderBy(EmotionReadingTable.capturedAt)
                .map { row ->
                    EmotionReading(
                        id = EmotionReadingId(row[EmotionReadingTable.id]),
                        runId = TherapySessionRunId(row[EmotionReadingTable.runId]),
                        source = EmotionSource.valueOf(row[EmotionReadingTable.emotionSource]),
                        phase = EmotionPhase.valueOf(row[EmotionReadingTable.phase]),
                        valence = row[EmotionReadingTable.valence],
                        arousal = row[EmotionReadingTable.arousal],
                        confidence = row[EmotionReadingTable.confidence],
                        capturedAt = row[EmotionReadingTable.capturedAt],
                    )
                }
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
}
