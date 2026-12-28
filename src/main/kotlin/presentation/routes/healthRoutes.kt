package com.simbiri.presentation.routes

import com.simbiri.domain.health.DatabaseHealth
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.serialization.Serializable

const val HEALTH_PATH = "/health"

@Serializable
data class HealthResponseDto(
    val status: String,
)

/**
 * Tells the hosting platform whether this instance can serve requests.
 */
fun Route.healthRoutes(
    databaseHealth: DatabaseHealth,
) {
    get(HEALTH_PATH) {
        if (databaseHealth.isReachable()) {
            call.respond(HttpStatusCode.OK, HealthResponseDto("UP"))
        } else {
            call.respond(HttpStatusCode.ServiceUnavailable, HealthResponseDto("DOWN"))
        }
    }
}
