package com.simbiri.presentation.routes

import com.simbiri.application.safety.CloseContentReportUseCase
import com.simbiri.application.safety.GetContentReportsUseCase
import com.simbiri.application.safety.GetCrisisResourcesUseCase
import com.simbiri.application.safety.ManageCrisisResourcesUseCase
import com.simbiri.application.safety.ReportContentUseCase
import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.parsing
import com.simbiri.presentation.routes.dto.safety.ContentReportDecisionDto
import com.simbiri.presentation.routes.dto.safety.ContentReportRequestDto
import com.simbiri.presentation.routes.dto.safety.CrisisResourceUpsertDto
import com.simbiri.presentation.routes.dto.safety.toCreatedDto
import com.simbiri.presentation.routes.dto.safety.toCrisisResource
import com.simbiri.presentation.routes.dto.safety.toDto
import com.simbiri.presentation.routes.dto.safety.toManagedDto
import com.simbiri.presentation.routes.dto.uuid
import com.simbiri.presentation.routes.path.ContentReportsRoutesPath
import com.simbiri.presentation.routes.path.CrisisResourcesRoutesPath
import com.simbiri.presentation.routes.path.ManagedContentReportsRoutesPath
import com.simbiri.presentation.routes.path.ManagedCrisisResourcesRoutesPath
import com.simbiri.presentation.utils.respondPrivately
import com.simbiri.presentation.utils.respondWithDataError
import com.simbiri.presentation.utils.then
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.delete
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.resources.put
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import java.time.Clock
import java.util.UUID

/**
 * Public, because nobody in a crisis should have to sign in first.
 */
fun Route.crisisResourceRoutes(
    getCrisisResourcesUseCase: GetCrisisResourcesUseCase,
) {

    // GET /crisis-resources?country={ISO code}
    get<CrisisResourcesRoutesPath> { path ->
        when (val result = getCrisisResourcesUseCase(path.country?.trim()?.uppercase())) {
            is ResultType.Success -> call.respond(HttpStatusCode.OK, result.data.map { it.toDto() })
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }
}

/**
 * Must be mounted inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.safetyRoutes(
    manageCrisisResourcesUseCase: ManageCrisisResourcesUseCase,
    reportContentUseCase: ReportContentUseCase,
    getContentReportsUseCase: GetContentReportsUseCase,
    closeContentReportUseCase: CloseContentReportUseCase,
    clock: Clock,
) {

    // GET /management/crisis-resources
    get<ManagedCrisisResourcesRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(manageCrisisResourcesUseCase.getAll(userId)) { resources ->
            resources.map { it.toManagedDto(clock.instant()) }
        }
    }

    // POST /management/crisis-resources
    post<ManagedCrisisResourcesRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val resource = call.receive<CrisisResourceUpsertDto>().toCrisisResource(UUID.randomUUID(), clock.instant())

        when (val result = manageCrisisResourcesUseCase.create(userId, resource)) {
            is ResultType.Success -> call.respond(HttpStatusCode.Created, result.data.toManagedDto(clock.instant()))
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // PUT /management/crisis-resources/{resourceId}
    put<ManagedCrisisResourcesRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val request = call.receive<CrisisResourceUpsertDto>()

        respondPrivately(
            parsing { uuid("resourceId", path.resourceId) }.then { id ->
                manageCrisisResourcesUseCase.update(userId, request.toCrisisResource(id, clock.instant()))
            }
        ) { it.toManagedDto(clock.instant()) }
    }

    // DELETE /management/crisis-resources/{resourceId}
    delete<ManagedCrisisResourcesRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@delete
        val result = parsing { uuid("resourceId", path.resourceId) }
            .then { id -> manageCrisisResourcesUseCase.delete(userId, id) }

        when (result) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // POST /therapy-sessions/{therapySessionId}/reports
    post<ContentReportsRoutesPath> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val request = call.receive<ContentReportRequestDto>()
        val result = parsing { TherapySessionId(uuid("therapySessionId", path.therapySessionId)) }
            .then { reportContentUseCase(userId, it, request.reason, request.details) }

        when (result) {
            is ResultType.Success -> call.respond(HttpStatusCode.Created, result.data.toCreatedDto())
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // GET /management/content-reports?status={status}
    get<ManagedContentReportsRoutesPath> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(
            Page.ofOrFailure(path.limit, path.offset).then { getContentReportsUseCase(userId, path.status, it) }
        ) { reports -> reports.map { it.toDto() } }
    }

    // PUT /management/content-reports/{reportId}
    put<ManagedContentReportsRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val status = call.receive<ContentReportDecisionDto>().status
        val result = parsing { uuid("reportId", path.reportId) }
            .then { id -> closeContentReportUseCase(userId, id, status) }

        when (result) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }
}
