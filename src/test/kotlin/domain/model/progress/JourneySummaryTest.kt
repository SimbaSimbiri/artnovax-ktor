package com.simbiri.domain.model.progress

import com.simbiri.domain.model.therapy.TherapyRunStatus
import java.time.LocalDate
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JourneySummaryTest {
    private val today = LocalDate.parse("2026-12-28")

    @Test
    fun `a new user has an empty journey`() {
        assertEquals(
            JourneySummary(0, 0, 0, 0, 0, averageMoodChange = null, moodTrend = emptyList()),
            JourneySummary.from(emptyList(), today),
        )
    }

    @Test
    fun `streaks count consecutive days with a completed run`() {
        val summary = JourneySummary.from(
            listOf(
                run("2026-12-20T10:00:00Z"),
                run("2026-12-21T10:00:00Z"),
                run("2026-12-22T10:00:00Z"),
                run("2026-12-26T10:00:00Z", status = TherapyRunStatus.ABANDONED),
                run("2026-12-27T08:00:00Z"),
                run("2026-12-27T20:00:00Z"),
            ),
            today,
        )

        assertEquals(1, summary.currentStreakDays)
        assertEquals(3, summary.longestStreakDays)
        assertEquals(6, summary.startedRuns)
        assertEquals(5, summary.completedRuns)
        assertEquals(360, summary.totalActiveSeconds)
    }

    @Test
    fun `a streak ends after a full missed day`() {
        val summary = JourneySummary.from(listOf(run("2026-12-26T10:00:00Z")), today)

        assertEquals(0, summary.currentStreakDays)
        assertEquals(1, summary.longestStreakDays)
    }

    @Test
    fun `streak days follow the user's local date`() {
        // 27 December in UTC, but already 28 December in Nairobi.
        val runs = listOf(run("2026-12-27T12:00:00+03:00"), run("2026-12-28T01:00:00+03:00"))

        assertEquals(2, JourneySummary.from(runs, today).currentStreakDays)
    }

    @Test
    fun `mood changes need both moods`() {
        val summary = JourneySummary.from(
            listOf(
                run("2026-12-28T10:00:00Z", before = 2, after = 5),
                run("2026-12-27T10:00:00Z", before = 3, after = 2),
                run("2026-12-26T10:00:00Z", before = 1),
            ),
            today,
        )

        assertEquals(1.0, summary.averageMoodChange)
        assertEquals(listOf(3 to 2, 2 to 5), summary.moodTrend.map { it.before to it.after })
        assertNull(JourneySummary.from(listOf(run("2026-12-28T10:00:00Z", before = 1)), today).averageMoodChange)
    }

    private fun run(
        startedAt: String,
        status: TherapyRunStatus = TherapyRunStatus.COMPLETED,
        before: Int? = null,
        after: Int? = null,
    ): JourneyEntry {
        val start = OffsetDateTime.parse(startedAt)

        return JourneyEntry(status, start.toInstant(), start.offset.totalSeconds / 60, 60, before, after)
    }
}
