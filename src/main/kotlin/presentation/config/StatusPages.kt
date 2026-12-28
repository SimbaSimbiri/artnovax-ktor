package com.simbiri.presentation.config

import com.simbiri.presentation.utils.respondWithServerError
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.defaultExceptionStatusCode
import io.ktor.server.plugins.requestvalidation.RequestValidationException
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import kotlinx.coroutines.CancellationException

fun Application.configureStatusPages() {
    // this will work hand in hand to deal with incoming invalid json requests to the database
    install(StatusPages) {
        status(HttpStatusCode.TooManyRequests) { call, status ->
            call.respond(
                status = status,
                message = mapOf(
                    "error" to "TOO_MANY_REQUESTS",
                    "message" to "Too many requests. Try again after the time in the Retry-After header.",
                ),
            )
        }

        exception<RequestValidationException> { call, cause ->
            call.respond(message = cause.reasons.joinToString(), status = HttpStatusCode.BadRequest)
        }

        /*
         * Last resort for exceptions no layer converted into a DataError.
         * Ktor's own request errors, such as malformed JSON, keep their
         * 4xx status but not their internal message.
         */
        exception<Throwable> { call, cause ->
            if (cause is CancellationException) {
                throw cause
            }

            val requestErrorStatus = defaultExceptionStatusCode(cause)
                ?.takeIf { status -> status.value in 400..499 }

            if (requestErrorStatus != null) {
                call.respond(
                    status = requestErrorStatus,
                    message = mapOf(
                        "error" to "INVALID_REQUEST",
                        "message" to "The request could not be processed: ${requestErrorStatus.description}.",
                    ),
                )
            } else {
                call.respondWithServerError(
                    code = "INTERNAL_ERROR",
                    details = "Unhandled exception.",
                    exception = cause,
                )
            }
        }
    }
}
