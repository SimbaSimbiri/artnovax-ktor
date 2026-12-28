package com.simbiri.presentation.routes

import com.simbiri.application.recommendation.GetRecommendationsUseCase
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.progress.parseTimeZoneOrFailure
import com.simbiri.presentation.routes.dto.recommendation.toResponseDto
import com.simbiri.presentation.routes.path.RecommendationsRoutesPath
import com.simbiri.presentation.utils.respondPrivately
import com.simbiri.presentation.utils.then
import io.ktor.server.resources.get
import io.ktor.server.routing.Route

/**
 * Must be mounted inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.recommendationRoutes(
    getRecommendationsUseCase: GetRecommendationsUseCase,
) {

    // GET /me/recommendations?limit={1..50}&mood={1..5}&timeZone={name}&locale={tag}
    get<RecommendationsRoutesPath> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(
            parseTimeZoneOrFailure(path.timeZone).then { timeZone ->
                getRecommendationsUseCase(
                    userId = userId,
                    timeZone = timeZone,
                    currentMood = path.mood,
                    locale = path.locale,
                    limit = path.limit,
                )
            }
        ) { it.toResponseDto() }
    }
}
