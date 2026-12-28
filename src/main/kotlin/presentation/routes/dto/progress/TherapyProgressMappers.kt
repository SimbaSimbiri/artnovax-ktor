package com.simbiri.presentation.routes.dto.progress

import com.simbiri.domain.model.common.TherapyModuleId
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.common.WellbeingCheckId
import com.simbiri.domain.model.progress.JourneySummary
import com.simbiri.domain.model.progress.WellbeingCheck
import com.simbiri.domain.model.therapy.TherapyModuleProgress
import com.simbiri.domain.model.therapy.TherapyRunRecord
import com.simbiri.domain.model.therapy.TherapySessionRun
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID

fun TherapyRunSyncDto.toRunOrFailure(
    rawRunId: String,
    userId: UserId,
): ResultType<TherapySessionRun, DataError> = parsing {
    val start = time("startedAt", startedAt)

    TherapySessionRun(
        id = TherapySessionRunId(uuid("runId", rawRunId)),
        userId = userId,
        therapySessionId = TherapySessionId(uuid("therapySessionId", therapySessionId)),
        status = status,
        startedAt = start.toInstant(),
        startUtcOffsetMinutes = start.offset.totalSeconds / 60,
        endedAt = endedAt?.let { time("endedAt", it).toInstant() },
        moodBefore = moodBefore,
        moodAfter = moodAfter,
        rating = rating,
        reflectionNote = reflectionNote?.trim()?.takeIf { it.isNotEmpty() },
        modules = modules.mapIndexed { index, module ->
            TherapyModuleProgress(
                therapyModuleId = TherapyModuleId(
                    uuid("modules[$index].therapyModuleId", module.therapyModuleId)
                ),
                status = module.status,
                activeSeconds = module.activeSeconds,
                clientUpdatedAt = time("modules[$index].updatedAt", module.updatedAt).toInstant(),
            )
        },
        clientUpdatedAt = time("updatedAt", updatedAt).toInstant(),
    )
}

fun WellbeingCheckDto.toWellbeingCheckOrFailure(
    rawCheckId: String,
    userId: UserId,
): ResultType<WellbeingCheck, DataError> = parsing {
    WellbeingCheck(
        id = WellbeingCheckId(uuid("checkId", rawCheckId)),
        userId = userId,
        littleInterest = littleInterest,
        feelingDown = feelingDown,
        takenAt = time("takenAt", takenAt).toInstant(),
    )
}

fun parseRunIdOrFailure(
    rawRunId: String,
): ResultType<TherapySessionRunId, DataError> = parsing {
    TherapySessionRunId(uuid("runId", rawRunId))
}

fun parseStartedBeforeOrFailure(
    rawTime: String?,
) = parsing { rawTime?.let { time("startedBefore", it).toInstant() } }

fun parseTimeZoneOrFailure(
    rawTimeZone: String,
): ResultType<ZoneId, DataError> = parsing {
    try {
        ZoneId.of(rawTimeZone)
    } catch (_: DateTimeException) {
        throw InvalidField("timeZone must be a time-zone name such as Africa/Nairobi.")
    }
}

fun TherapyRunRecord.toResponseDto() = TherapyRunResponseDto(
    id = run.id.value.toString(),
    therapySessionId = run.therapySessionId.value.toString(),
    sessionTitle = sessionTitle,
    status = run.status,
    startedAt = run.startedAt
        .atOffset(ZoneOffset.ofTotalSeconds(run.startUtcOffsetMinutes * 60))
        .toString(),
    endedAt = run.endedAt?.toString(),
    activeSeconds = run.activeSeconds,
    moodBefore = run.moodBefore,
    moodAfter = run.moodAfter,
    rating = run.rating,
    reflectionNote = run.reflectionNote,
    modules = run.modules.map { module ->
        TherapyModuleProgressDto(
            therapyModuleId = module.therapyModuleId.value.toString(),
            status = module.status,
            activeSeconds = module.activeSeconds,
            updatedAt = module.clientUpdatedAt.toString(),
        )
    },
    updatedAt = run.clientUpdatedAt.toString(),
)

fun JourneySummary.toResponseDto() = JourneyResponseDto(
    startedRuns = startedRuns,
    completedRuns = completedRuns,
    totalActiveSeconds = totalActiveSeconds,
    currentStreakDays = currentStreakDays,
    longestStreakDays = longestStreakDays,
    averageMoodChange = averageMoodChange,
    moodTrend = moodTrend.map { MoodChangeDto(it.startedAt.toString(), it.before, it.after) },
)

fun WellbeingCheck.toResponseDto() = WellbeingCheckResponseDto(
    id = id.value.toString(),
    littleInterest = littleInterest,
    feelingDown = feelingDown,
    total = total,
    takenAt = takenAt.toString(),
    supportSuggested = isSupportSuggested,
)

private class InvalidField(
    override val message: String,
) : IllegalArgumentException(message)

private fun <T> parsing(
    block: () -> T,
): ResultType<T, DataError> =
    try {
        ResultType.Success(block())
    } catch (e: InvalidField) {
        ResultType.Failure(DataError.ValidationError(e.message))
    }

private fun uuid(
    field: String,
    value: String,
): UUID = try {
    UUID.fromString(value)
} catch (_: IllegalArgumentException) {
    throw InvalidField("$field must be a valid UUID.")
}

/** Milliseconds are kept because the database cannot store nanoseconds. */
private fun time(
    field: String,
    value: String,
): OffsetDateTime = try {
    OffsetDateTime.parse(value).truncatedTo(ChronoUnit.MILLIS)
} catch (_: DateTimeException) {
    throw InvalidField("$field must be an ISO-8601 time with an offset, such as 2026-12-28T20:15:00+03:00.")
}
