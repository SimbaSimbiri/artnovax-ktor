package com.simbiri.domain.policy.progress

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.progress.Feeling
import com.simbiri.domain.model.therapy.TherapyModuleProgressStatus
import com.simbiri.domain.model.therapy.TherapyRunStatus
import com.simbiri.domain.model.therapy.TherapySession
import com.simbiri.domain.model.therapy.TherapySessionRun
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Duration

/**
 * Rules for recording runs that devices may send late, repeatedly, or out of
 * order.
 */
object TherapyRunPolicy {

    private const val MAX_REFLECTION_LENGTH = 5_000
    private const val MAX_MODULE_ACTIVE_SECONDS = 86_400
    private val SCALE = 1..5

    fun validate(
        run: TherapySessionRun,
        session: TherapySession,
        now: Timestamp,
    ): DataError.ValidationError? {
        val modulesById = session.modules.associateBy { it.id }
        val timestamps = listOfNotNull(run.startedAt, run.endedAt, run.clientUpdatedAt) +
                run.modules.map { it.clientUpdatedAt }

        return when {
            timestamps.any { ProgressTimePolicy.isInFuture(it, now) } ->
                invalid("Times cannot be in the future.")

            (run.status == TherapyRunStatus.IN_PROGRESS) != (run.endedAt == null) ->
                invalid("endedAt is required for finished runs and not allowed for runs in progress.")

            run.endedAt != null && run.endedAt < run.startedAt ->
                invalid("endedAt cannot be before startedAt.")

            listOfNotNull(run.moodBefore, run.moodAfter, run.tensionBefore, run.tensionAfter, run.rating)
                .any { it !in SCALE } ->
                invalid("Moods, tension and rating must be between ${SCALE.first} and ${SCALE.last}.")

            maxOf(run.feelingsBefore.size, run.feelingsAfter.size) > Feeling.MAX_CHOSEN ->
                invalid("At most ${Feeling.MAX_CHOSEN} feelings can be chosen at a time.")

            (run.reflectionNote?.length ?: 0) > MAX_REFLECTION_LENGTH ->
                invalid("reflectionNote cannot exceed $MAX_REFLECTION_LENGTH characters.")

            run.modules.distinctBy { it.therapyModuleId }.size != run.modules.size ->
                invalid("Each module may appear only once.")

            run.modules.any { it.therapyModuleId !in modulesById } ->
                invalid("Every module must belong to the therapy session.")

            run.modules.any { it.activeSeconds !in 0..MAX_MODULE_ACTIVE_SECONDS } ->
                invalid("Module activeSeconds must be between 0 and $MAX_MODULE_ACTIVE_SECONDS.")

            run.modules.any {
                it.status == TherapyModuleProgressStatus.SKIPPED &&
                        modulesById[it.therapyModuleId]?.isSkippable != true
            } -> invalid("Only skippable modules may be skipped.")

            else -> null
        }
    }

    /**
     * Combines a stored run with a version sent by a device. The newest
     * change wins separately for the run itself and for each module, so
     * nothing recorded on another device is lost.
     */
    fun merge(
        stored: TherapySessionRun?,
        incoming: TherapySessionRun,
        session: TherapySession,
    ): ResultType<TherapySessionRun, DataError> {
        val merged = if (stored == null) {
            incoming
        } else {
            if (stored.therapySessionId != incoming.therapySessionId) {
                return ResultType.Failure(
                    DataError.Conflict("This run belongs to a different therapy session.")
                )
            }

            val newest = if (incoming.clientUpdatedAt > stored.clientUpdatedAt) incoming else stored

            if (stored.status == TherapyRunStatus.COMPLETED && newest.status != TherapyRunStatus.COMPLETED) {
                return ResultType.Failure(
                    DataError.Conflict("A completed run cannot be reopened. Start a new run instead.")
                )
            }

            newest.copy(
                startedAt = stored.startedAt,
                startUtcOffsetMinutes = stored.startUtcOffsetMinutes,
                modules = (stored.modules + incoming.modules)
                    .groupBy { it.therapyModuleId }
                    .map { (_, versions) -> versions.maxBy { it.clientUpdatedAt } },
            )
        }

        val finishedModuleIds = merged.modules
            .filter { it.status != TherapyModuleProgressStatus.STARTED }
            .map { it.therapyModuleId }
            .toSet()

        if (merged.status == TherapyRunStatus.COMPLETED && session.modules.any { it.id !in finishedModuleIds }) {
            return ResultType.Failure(
                invalid("A run is only complete once every module is completed or skipped.")
            )
        }

        return ResultType.Success(merged)
    }

    private fun invalid(
        reason: String,
    ) = DataError.ValidationError("Therapy run validation failed. $reason")
}

object ProgressTimePolicy {

    private val CLOCK_TOLERANCE = Duration.ofMinutes(5)

    /**
     * Allows for slightly fast device clocks. Later times are rejected
     * because they would win every future conflict.
     */
    fun isInFuture(
        time: Timestamp,
        now: Timestamp,
    ): Boolean = time > now + CLOCK_TOLERANCE
}
