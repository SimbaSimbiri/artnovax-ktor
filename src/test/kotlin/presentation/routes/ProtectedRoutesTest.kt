package com.simbiri.presentation.routes

import com.simbiri.support.routing.accessTokenFor
import com.simbiri.support.routing.configureApiForTest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpMethod.Companion.Delete
import io.ktor.http.HttpMethod.Companion.Get
import io.ktor.http.HttpMethod.Companion.Post
import io.ktor.http.HttpMethod.Companion.Put
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.koin.dsl.module
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * Checks where the production routing mounts each protected endpoint.
 *
 * Repositories are stubs that fail when called, so rejected requests also
 * prove that anonymous callers never reach persistence.
 */
class ProtectedRoutesTest {
    private val id = UUID.randomUUID()

    private val protectedEndpoints: List<Pair<HttpMethod, String>> = listOf(
        Get to "/me",
        Put to "/me",
        Put to "/me/password",
        Delete to "/me/sessions",

        Get to "/me/therapy-runs",
        Get to "/me/therapy-runs/$id",
        Put to "/me/therapy-runs/$id",
        Delete to "/me/therapy-runs/$id",
        Get to "/me/therapy-runs/$id/emotions",
        Post to "/me/therapy-runs/$id/emotions",
        Post to "/me/analytics-events",
        Get to "/management/analytics",
        Post to "/therapy-sessions/$id/reports",
        Get to "/management/content-reports",
        Put to "/management/content-reports/$id",
        Get to "/management/crisis-resources",
        Post to "/management/crisis-resources",
        Put to "/management/crisis-resources/$id",
        Delete to "/management/crisis-resources/$id",
        Get to "/me/journey",
        Get to "/me/wellbeing-checks",
        Put to "/me/wellbeing-checks/$id",
        Post to "/me/email-verification",
        Post to "/me/email-verification/confirm",
        Get to "/me/export",
        Get to "/me/deletion",
        Post to "/me/deletion",
        Get to "/me/consents",
        Put to "/me/consents/PERSONALIZATION",
        Get to "/me/content-preferences",
        Put to "/me/content-preferences",
        Get to "/me/reminders",
        Put to "/me/reminders",
        Get to "/me/recommendations",

        Put to "/management/users/$id/type",

        Post to "/communities",
        Post to "/communities/bulk",
        Put to "/communities/$id",
        Delete to "/communities/$id",
        Post to "/communities/$id/members",
        Post to "/communities/$id/members/bulk",
        Put to "/communities/$id/members/$id",
        Delete to "/communities/$id/members/$id",
        Get to "/communities/$id/join-requests",
        Post to "/communities/$id/join-requests",
        Post to "/communities/$id/join-requests/$id/approve",
        Delete to "/communities/$id/join-requests/$id",
    ) + listOf(
        Get to "",
        Post to "",
        Get to "/$id",
        Put to "/$id",
        Delete to "/$id",
        Get to "/series/$id/latest",
        Post to "/$id/versions",
        Post to "/$id/modules",
        Put to "/$id/modules/reorder",
        Put to "/$id/modules/$id",
        Delete to "/$id/modules/$id",
        Post to "/$id/lifecycle/submit-for-review",
        Post to "/$id/lifecycle/return-to-draft",
        Post to "/$id/lifecycle/publish",
        Post to "/$id/lifecycle/archive",
        Post to "/$id/asset-uploads",
        Post to "/$id/asset-uploads/confirm",
        Get to "/$id/assets/$id/download",
    ).map { (method, path) -> method to "/management/therapy-sessions$path" }

    @Test
    fun `protected endpoints reject anonymous requests`() = testApplication {
        application { configureApiForTest(module { }) }

        protectedEndpoints.forEach { (method, path) ->
            assertEquals(HttpStatusCode.Unauthorized, send(method, path, token = null), "$method $path")
        }
    }

    @Test
    fun `protected endpoints accept valid access tokens`() = testApplication {
        application { configureApiForTest(module { }) }
        val token = accessTokenFor(id)

        protectedEndpoints.forEach { (method, path) ->
            val status = send(method, path, token)

            assertNotEquals(HttpStatusCode.Unauthorized, status, "$method $path")
            assertNotEquals(HttpStatusCode.NotFound, status, "$method $path")
            assertNotEquals(HttpStatusCode.MethodNotAllowed, status, "$method $path")
        }
    }

    private suspend fun ApplicationTestBuilder.send(
        httpMethod: HttpMethod,
        path: String,
        token: String?,
    ): HttpStatusCode = client.request(path) {
        method = httpMethod
        token?.let { bearerAuth(it) }
        contentType(ContentType.Application.Json)
        setBody("{}")
    }.status
}
