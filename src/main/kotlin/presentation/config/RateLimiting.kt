package com.simbiri.presentation.config

import com.simbiri.presentation.auth.authenticatedUserIdOrNull
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.plugins.origin
import io.ktor.server.plugins.ratelimit.RateLimit
import io.ktor.server.plugins.ratelimit.RateLimitName
import kotlin.time.Duration.Companion.minutes

/** Login, registration, and token endpoints, limited per address. */
val AUTHENTICATION_RATE_LIMIT = RateLimitName("authentication")

/** Everything that requires signing in, limited per user. */
val USER_RATE_LIMIT = RateLimitName("user")

/**
 * Requests allowed per minute.
 *
 * The address limit is generous because schools, offices, and mobile
 * networks put many people behind one address.
 */
data class RateLimits(
    val perAddress: Int = 600,
    val authenticationPerAddress: Int = 20,
    val perUser: Int = 300,
)

/**
 * Counts are kept in memory, so each instance of the application counts
 * separately.
 */
fun Application.configureRateLimiting(
    limits: RateLimits = RateLimits(),
) {
    install(RateLimit) {
        global {
            rateLimiter(limit = limits.perAddress, refillPeriod = 1.minutes)
            requestKey { call -> call.clientAddress() }
        }
        register(AUTHENTICATION_RATE_LIMIT) {
            rateLimiter(limit = limits.authenticationPerAddress, refillPeriod = 1.minutes)
            requestKey { call -> call.clientAddress() }
        }
        register(USER_RATE_LIMIT) {
            rateLimiter(limit = limits.perUser, refillPeriod = 1.minutes)
            requestKey { call -> call.authenticatedUserIdOrNull()?.value ?: call.clientAddress() }
        }
    }
}

/**
 * Railway forwards every request, so the connection itself always comes from
 * its proxy. The proxy reports the client in X-Real-IP.
 */
private fun ApplicationCall.clientAddress(): String =
    request.headers["X-Real-IP"] ?: request.origin.remoteHost
