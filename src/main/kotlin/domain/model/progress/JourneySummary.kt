package com.simbiri.domain.model.progress

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.therapy.TherapyRunStatus
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The parts of a run needed to summarize a user's journey.
 */
data class JourneyEntry(
    val status: TherapyRunStatus,
    val startedAt: Timestamp,
    val startUtcOffsetMinutes: Int,
    val activeSeconds: Int,
    val moodBefore: Int?,
    val moodAfter: Int?,
) {
    val localDate: LocalDate
        get() = startedAt.atOffset(ZoneOffset.ofTotalSeconds(startUtcOffsetMinutes * 60)).toLocalDate()
}

data class MoodChange(
    val startedAt: Timestamp,
    val before: Int,
    val after: Int,
)

data class JourneySummary(
    val startedRuns: Int,
    val completedRuns: Int,
    val totalActiveSeconds: Long,
    val currentStreakDays: Int,
    val longestStreakDays: Int,

    /** Null until a run has both moods. */
    val averageMoodChange: Double?,

    /** The most recent runs with both moods, oldest first. */
    val moodTrend: List<MoodChange>,
) {

    companion object {
        private const val MOOD_TREND_SIZE = 30

        /**
         * A streak counts consecutive local dates with a completed run. It
         * stays current until a full day is missed, so it does not appear
         * lost before the user had a chance to practice today.
         */
        fun from(
            entries: List<JourneyEntry>,
            today: LocalDate,
        ): JourneySummary {
            val completed = entries.filter { it.status == TherapyRunStatus.COMPLETED }
            val streaks = streaks(completed.map { it.localDate }.distinct().sorted())
            val moodChanges = entries.sortedBy { it.startedAt }.mapNotNull { entry ->
                if (entry.moodBefore == null || entry.moodAfter == null) {
                    null
                } else {
                    MoodChange(entry.startedAt, entry.moodBefore, entry.moodAfter)
                }
            }

            return JourneySummary(
                startedRuns = entries.size,
                completedRuns = completed.size,
                totalActiveSeconds = entries.sumOf { it.activeSeconds.toLong() },
                currentStreakDays = streaks.lastOrNull()
                    ?.takeIf { streak -> streak.last() >= today.minusDays(1) }
                    ?.size ?: 0,
                longestStreakDays = streaks.maxOfOrNull { it.size } ?: 0,
                averageMoodChange = moodChanges.takeIf { it.isNotEmpty() }
                    ?.map { it.after - it.before }
                    ?.average(),
                moodTrend = moodChanges.takeLast(MOOD_TREND_SIZE),
            )
        }

        private fun streaks(
            sortedDates: List<LocalDate>,
        ): List<List<LocalDate>> =
            sortedDates.fold(mutableListOf<MutableList<LocalDate>>()) { streaks, date ->
                val current = streaks.lastOrNull()

                if (current != null && current.last().plusDays(1) == date) {
                    current += date
                } else {
                    streaks += mutableListOf(date)
                }
                streaks
            }
    }
}
