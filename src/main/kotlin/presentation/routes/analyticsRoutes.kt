package com.simbiri.presentation.routes

import com.simbiri.application.analytics.GetAnalyticsSummaryUseCase
import com.simbiri.application.analytics.RecordAnalyticsEventsUseCase
import com.simbiri.application.progress.GetEmotionReadingsUseCase
import com.simbiri.application.progress.RecordEmotionReadingsUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.analytics.AnalyticsEventsDto
import com.simbiri.presentation.routes.dto.analytics.toDto
import com.simbiri.presentation.routes.dto.analytics.toEventsOrFailure
import com.simbiri.presentation.routes.dto.progress.EmotionReadingsDto
import com.simbiri.presentation.routes.dto.progress.parseRunIdOrFailure
import com.simbiri.presentation.routes.dto.progress.toDto
import com.simbiri.presentation.routes.dto.progress.toReadingsOrFailure
import com.simbiri.presentation.routes.path.AnalyticsEventsRoutesPath
import com.simbiri.presentation.routes.path.AnalyticsSummaryRoutesPath
import com.simbiri.presentation.routes.path.TherapyRunsRoutesPath
import com.simbiri.presentation.utils.respondPrivately
import com.simbiri.presentation.utils.respondWithDataError
import com.simbiri.presentation.utils.then
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

/**
 * Data collected only with consent. Must be mounted inside
 * authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.analyticsRoutes(
    recordAnalyticsEventsUseCase: RecordAnalyticsEventsUseCase,
    getAnalyticsSummaryUseCase: GetAnalyticsSummaryUseCase,
    recordEmotionReadingsUseCase: RecordEmotionReadingsUseCase,
    getEmotionReadingsUseCase: GetEmotionReadingsUseCase,
) {

    // POST /me/analytics-events
    post<AnalyticsEventsRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val events = call.receive<AnalyticsEventsDto>().toEventsOrFailure()

        when (val result = events.then { recordAnalyticsEventsUseCase(userId, it) }) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // GET /management/analytics?days={1..365}
    get<AnalyticsSummaryRoutesPath> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(getAnalyticsSummaryUseCase(userId, path.days)) { it.toDto(path.days) }
    }

    // POST /me/therapy-runs/{runId}/emotions
    post<TherapyRunsRoutesPath.Emotions> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val request = call.receive<EmotionReadingsDto>()
        val result = parseRunIdOrFailure(path.runId).then { runId ->
            request.toReadingsOrFailure(runId).then { recordEmotionReadingsUseCase(userId, runId, it) }
        }

        when (result) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // GET /me/therapy-runs/{runId}/emotions
    get<TherapyRunsRoutesPath.Emotions> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(
            parseRunIdOrFailure(path.runId).then { getEmotionReadingsUseCase(userId, it) }
        ) { readings -> readings.map { it.toDto() } }
    }
}
