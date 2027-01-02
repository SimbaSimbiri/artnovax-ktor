package com.simbiri.domain.model.therapy

import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.progress.Feeling

/**
 * One user's attempt at a specific version of a therapy session.
 *
 * Moods, tension and rating range from 1 (lowest) to 5. They and the feelings
 * are always optional.
 */
data class TherapySessionRun(
    val id: TherapySessionRunId,
    val userId: UserId,
    val therapySessionId: TherapySessionId,
    val status: TherapyRunStatus,
    val startedAt: Timestamp,

    /**
     * The user's UTC offset at the start. Gives the local date for streaks
     * and the local time of day for recommendations.
     */
    val startUtcOffsetMinutes: Int,
    val endedAt: Timestamp?,
    val moodBefore: Int?,
    val moodAfter: Int?,
    val rating: Int?,
    val reflectionNote: String?,
    val feelingsBefore: Set<Feeling> = emptySet(),
    val feelingsAfter: Set<Feeling> = emptySet(),

    /** How tense the body feels. */
    val tensionBefore: Int? = null,
    val tensionAfter: Int? = null,
    val modules: List<TherapyModuleProgress>,
    val clientUpdatedAt: Timestamp,
) {
    val activeSeconds: Int
        get() = modules.sumOf { module -> module.activeSeconds }
}

enum class TherapyRunStatus {
    IN_PROGRESS,
    COMPLETED,
    ABANDONED,
}

/**
 * A run with the title of its session, which users cannot look up themselves
 * once that version is archived.
 */
data class TherapyRunRecord(
    val run: TherapySessionRun,
    val sessionTitle: String,
)
