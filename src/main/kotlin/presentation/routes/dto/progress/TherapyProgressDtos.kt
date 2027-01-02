package com.simbiri.presentation.routes.dto.progress

import com.simbiri.domain.model.therapy.TherapyModuleProgressStatus
import com.simbiri.domain.model.therapy.TherapyRunStatus
import kotlinx.serialization.Serializable

/**
 * The complete state of a run on the device. Omitted optional values are
 * treated as empty.
 *
 * Times use ISO-8601 with an offset. startedAt should carry the user's local
 * offset, for example 2026-12-28T20:15:00+03:00.
 */
@Serializable
data class TherapyRunSyncDto(
    val therapySessionId: String,
    val status: TherapyRunStatus,
    val startedAt: String,
    val endedAt: String? = null,
    val moodBefore: Int? = null,
    val moodAfter: Int? = null,
    val rating: Int? = null,
    val reflectionNote: String? = null,

    /** Up to three names of Feeling. Unknown ones are ignored. */
    val feelingsBefore: List<String> = emptyList(),
    val feelingsAfter: List<String> = emptyList(),

    /** From 1 (very relaxed) to 5 (very tense). */
    val tensionBefore: Int? = null,
    val tensionAfter: Int? = null,
    val modules: List<TherapyModuleProgressDto> = emptyList(),

    /** When the user last changed the run itself, not a module. */
    val updatedAt: String,
)

@Serializable
data class TherapyModuleProgressDto(
    val therapyModuleId: String,
    val status: TherapyModuleProgressStatus,
    val activeSeconds: Int,
    val updatedAt: String,
)

@Serializable
data class TherapyRunResponseDto(
    val id: String,
    val therapySessionId: String,
    val sessionTitle: String,
    val status: TherapyRunStatus,
    val startedAt: String,
    val endedAt: String?,
    val activeSeconds: Int,
    val moodBefore: Int?,
    val moodAfter: Int?,
    val rating: Int?,
    val reflectionNote: String?,
    val feelingsBefore: List<String>,
    val feelingsAfter: List<String>,
    val tensionBefore: Int?,
    val tensionAfter: Int?,
    val modules: List<TherapyModuleProgressDto>,
    val updatedAt: String,
)

@Serializable
data class JourneyResponseDto(
    val startedRuns: Int,
    val completedRuns: Int,
    val totalActiveSeconds: Long,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val averageMoodChange: Double?,
    val moodTrend: List<MoodChangeDto>,
)

@Serializable
data class MoodChangeDto(
    val startedAt: String,
    val before: Int,
    val after: Int,
)

/**
 * PHQ-2 answers from 0 (not at all) to 3 (nearly every day).
 */
@Serializable
data class WellbeingCheckDto(
    val littleInterest: Int,
    val feelingDown: Int,
    val takenAt: String,
)

@Serializable
data class WellbeingCheckResponseDto(
    val id: String,
    val littleInterest: Int,
    val feelingDown: Int,
    val total: Int,
    val takenAt: String,

    /** Show crisis resources and suggest gentler sessions when true. */
    val supportSuggested: Boolean,
)
