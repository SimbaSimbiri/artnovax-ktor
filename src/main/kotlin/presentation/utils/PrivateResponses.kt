package com.simbiri.presentation.utils

import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.RoutingContext

/**
 * Continues with the next step only when this one succeeded.
 */
suspend fun <A, B> ResultType<A, DataError>.then(
    next: suspend (A) -> ResultType<B, DataError>,
): ResultType<B, DataError> = when (this) {
    is ResultType.Success -> next(data)
    is ResultType.Failure -> this
}

/**
 * Responds with private data, such as health information, that caches must
 * not store.
 */
suspend inline fun <T, reified R : Any> RoutingContext.respondPrivately(
    result: ResultType<T, DataError>,
    toDto: (T) -> R,
) {
    when (result) {
        is ResultType.Success -> {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respond(HttpStatusCode.OK, toDto(result.data))
        }

        is ResultType.Failure -> respondWithDataError(result.error)
    }
}
