package com.simbiri.presentation.config

import com.simbiri.domain.health.DatabaseHealth
import com.simbiri.support.routing.accessTokenFor
import com.simbiri.support.routing.configureApiForTest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.koin.dsl.module
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

class RateLimitingTest {

    @Test
    fun `login attempts are limited per address`() = limited(RateLimits(authenticationPerAddress = 2)) {
        repeat(2) { assertNotEquals(HttpStatusCode.TooManyRequests, login("1.1.1.1").status) }

        val rejected = login("1.1.1.1")
        assertEquals(HttpStatusCode.TooManyRequests, rejected.status)
        assertNotNull(rejected.headers[HttpHeaders.RetryAfter])
        assertContains(rejected.bodyAsText(), "TOO_MANY_REQUESTS")

        assertNotEquals(HttpStatusCode.TooManyRequests, login("2.2.2.2").status)
        assertEquals(HttpStatusCode.OK, client.get("/") { header("X-Real-IP", "1.1.1.1") }.status)
    }

    @Test
    fun `signed-in users are limited separately at the same address`() = limited(RateLimits(perUser = 2)) {
        val first = accessTokenFor(UUID.randomUUID())
        val second = accessTokenFor(UUID.randomUUID())

        repeat(2) { assertNotEquals(HttpStatusCode.TooManyRequests, consents(first)) }
        assertEquals(HttpStatusCode.TooManyRequests, consents(first))
        assertNotEquals(HttpStatusCode.TooManyRequests, consents(second))
    }

    @Test
    fun `every address has an overall limit`() = limited(RateLimits(perAddress = 1)) {
        assertEquals(HttpStatusCode.OK, client.get("/").status)
        assertEquals(HttpStatusCode.TooManyRequests, client.get("/").status)
    }

    @Test
    fun `health reports whether the database is reachable`() {
        listOf(true to HttpStatusCode.OK, false to HttpStatusCode.ServiceUnavailable).forEach { (reachable, status) ->
            testApplication {
                application { configureApiForTest(module { single { DatabaseHealth { reachable } } }) }

                assertEquals(status, client.get("/health").status)
            }
        }
    }

    private suspend fun ApplicationTestBuilder.login(address: String): HttpResponse = client.post("/auth/login") {
        header("X-Real-IP", address)
        contentType(ContentType.Application.Json)
        setBody("{}")
    }

    private suspend fun ApplicationTestBuilder.consents(token: String): HttpStatusCode =
        client.get("/me/consents") { bearerAuth(token) }.status

    private fun limited(
        limits: RateLimits,
        test: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application { configureApiForTest(module { }, limits) }
        test()
    }
}
