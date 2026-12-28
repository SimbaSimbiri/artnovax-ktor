package com.simbiri.presentation.routes.dto

import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/**
 * Stops a parsing block with a message for the client.
 */
class InvalidField(
    override val message: String,
) : IllegalArgumentException(message)

fun <T> parsing(
    block: () -> T,
): ResultType<T, DataError> =
    try {
        ResultType.Success(block())
    } catch (e: InvalidField) {
        ResultType.Failure(DataError.ValidationError(e.message))
    }

fun uuid(
    field: String,
    value: String,
): UUID = try {
    UUID.fromString(value)
} catch (_: IllegalArgumentException) {
    throw InvalidField("$field must be a valid UUID.")
}

/** Milliseconds are kept because the database cannot store nanoseconds. */
fun time(
    field: String,
    value: String,
): OffsetDateTime = try {
    OffsetDateTime.parse(value).truncatedTo(ChronoUnit.MILLIS)
} catch (_: DateTimeException) {
    throw InvalidField("$field must be an ISO-8601 time with an offset, such as 2026-12-28T20:15:00+03:00.")
}
