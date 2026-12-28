package com.simbiri.presentation.utils

import com.simbiri.domain.util.DataError
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.response.respond
import io.ktor.server.routing.RoutingContext
import java.util.UUID

/**
 * Converts a DataError into its HTTP response.
 *
 * Client mistakes are explained to the client. Server failures are logged in
 * full, and the client only receives an errorId that identifies the log entry.
 */
suspend fun RoutingContext.respondWithDataError(errorType: DataError) {
    when (errorType) {
        is DataError.DatabaseError -> call.respondWithServerError(
            code = "DATABASE_ERROR",
            details = "operation=${errorType.operation}, cause=${errorType.cause}",
        )

        is DataError.UnknownError -> call.respondWithServerError(
            code = "UNKNOWN_ERROR",
            details = "cause=${errorType.cause}",
        )

        DataError.NotFound -> respondWithClientError(
            status = HttpStatusCode.NotFound,
            code = "NOT_FOUND",
            message = "The resource with the specified id/attribute does not exist.",
        )

        is DataError.ValidationError -> respondWithClientError(
            status = HttpStatusCode.BadRequest,
            code = "VALIDATION_ERROR",
            message = errorType.message,
        )

        is DataError.Conflict -> respondWithClientError(
            status = HttpStatusCode.Conflict,
            code = "CONFLICT",
            message = errorType.message,
        )

        is DataError.Forbidden -> respondWithClientError(
            status = HttpStatusCode.Forbidden,
            code = errorType.code,
            message = errorType.message,
        )

        is DataError.ForeignKeyViolation -> respondWithClientError(
            status = HttpStatusCode.BadRequest,
            code = "FOREIGN_KEY_VIOLATION",
            message = errorType.message,
        )

        is DataError.DuplicateResource -> respondWithClientError(
            status = HttpStatusCode.Conflict,
            code = "DUPLICATE_RESOURCE",
            message = errorType.message,
        )
    }
}

/**
 * Logs a server failure and responds without exposing its details.
 */
suspend fun ApplicationCall.respondWithServerError(
    code: String,
    details: String,
    exception: Throwable? = null,
) {
    val errorId = UUID.randomUUID().toString()

    application.log.error("Request failed. errorId=$errorId, code=$code, $details", exception)

    respond(
        status = HttpStatusCode.InternalServerError,
        message = mapOf(
            "error" to code,
            "message" to "An unexpected server error occurred.",
            "errorId" to errorId,
        ),
    )
}

private suspend fun RoutingContext.respondWithClientError(
    status: HttpStatusCode,
    code: String,
    message: String,
) {
    call.respond(
        status = status,
        message = mapOf(
            "error" to code,
            "message" to message,
        ),
    )
}
