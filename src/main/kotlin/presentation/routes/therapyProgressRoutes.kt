package com.simbiri.presentation.routes

import com.simbiri.application.progress.DeleteTherapyRunUseCase
import com.simbiri.application.progress.GetJourneySummaryUseCase
import com.simbiri.application.progress.GetTherapyRunUseCase
import com.simbiri.application.progress.GetTherapyRunsUseCase
import com.simbiri.application.progress.GetWellbeingChecksUseCase
import com.simbiri.application.progress.RecordWellbeingCheckUseCase
import com.simbiri.application.progress.SyncTherapyRunUseCase
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.progress.TherapyRunSyncDto
import com.simbiri.presentation.routes.dto.progress.WellbeingCheckDto
import com.simbiri.presentation.routes.dto.progress.parseRunIdOrFailure
import com.simbiri.presentation.routes.dto.progress.parseStartedBeforeOrFailure
import com.simbiri.presentation.routes.dto.progress.parseTimeZoneOrFailure
import com.simbiri.presentation.routes.dto.progress.toResponseDto
import com.simbiri.presentation.routes.dto.progress.toRunOrFailure
import com.simbiri.presentation.routes.dto.progress.toWellbeingCheckOrFailure
import com.simbiri.presentation.routes.path.JourneyRoutesPath
import com.simbiri.presentation.routes.path.TherapyRunsRoutesPath
import com.simbiri.presentation.routes.path.WellbeingChecksRoutesPath
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.delete
import io.ktor.server.resources.get
import io.ktor.server.resources.put
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext

/**
 * Private progress of the authenticated user. Must be mounted inside
 * authenticate(JWT_AUTH_PROVIDER).
 *
 * Users only ever reach their own records; no role grants access to others'.
 */
fun Route.therapyProgressRoutes(
    syncTherapyRunUseCase: SyncTherapyRunUseCase,
    getTherapyRunsUseCase: GetTherapyRunsUseCase,
    getTherapyRunUseCase: GetTherapyRunUseCase,
    deleteTherapyRunUseCase: DeleteTherapyRunUseCase,
    getJourneySummaryUseCase: GetJourneySummaryUseCase,
    recordWellbeingCheckUseCase: RecordWellbeingCheckUseCase,
    getWellbeingChecksUseCase: GetWellbeingChecksUseCase,
) {

    // PUT /me/therapy-runs/{runId}, where the client generates runId
    put<TherapyRunsRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val run = call.receive<TherapyRunSyncDto>().toRunOrFailure(path.runId, userId)

        respondPrivately(run.then { syncTherapyRunUseCase(it) }) { it.toResponseDto() }
    }

    // GET /me/therapy-runs?limit={1..100}&startedBefore={time}
    get<TherapyRunsRoutesPath> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get
        val startedBefore = parseStartedBeforeOrFailure(path.startedBefore)

        respondPrivately(
            startedBefore.then { getTherapyRunsUseCase(userId, startedBefore = it, limit = path.limit) }
        ) { runs -> runs.map { it.toResponseDto() } }
    }

    // GET /me/therapy-runs/{runId}
    get<TherapyRunsRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(
            parseRunIdOrFailure(path.runId).then { getTherapyRunUseCase(userId, it) }
        ) { it.toResponseDto() }
    }

    // DELETE /me/therapy-runs/{runId}
    delete<TherapyRunsRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@delete

        when (val result = parseRunIdOrFailure(path.runId).then { deleteTherapyRunUseCase(userId, it) }) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // GET /me/journey?timeZone={name}
    get<JourneyRoutesPath> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(
            parseTimeZoneOrFailure(path.timeZone).then { getJourneySummaryUseCase(userId, it) }
        ) { it.toResponseDto() }
    }

    // PUT /me/wellbeing-checks/{checkId}, where the client generates checkId
    put<WellbeingChecksRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val check = call.receive<WellbeingCheckDto>().toWellbeingCheckOrFailure(path.checkId, userId)

        respondPrivately(check.then { recordWellbeingCheckUseCase(it) }) { it.toResponseDto() }
    }

    // GET /me/wellbeing-checks
    get<WellbeingChecksRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(getWellbeingChecksUseCase(userId)) { checks -> checks.map { it.toResponseDto() } }
    }
}

private suspend fun <A, B> ResultType<A, DataError>.then(
    next: suspend (A) -> ResultType<B, DataError>,
): ResultType<B, DataError> = when (this) {
    is ResultType.Success -> next(data)
    is ResultType.Failure -> this
}

/**
 * Health-related responses must not be stored by caches.
 */
private suspend inline fun <T, reified R : Any> RoutingContext.respondPrivately(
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
