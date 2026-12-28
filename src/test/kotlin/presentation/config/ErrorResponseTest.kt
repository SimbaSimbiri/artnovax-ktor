package com.simbiri.presentation.config

import com.simbiri.domain.util.DataError
import com.simbiri.presentation.routes.dto.user.UserTypeAssignmentDto
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.request.receive
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ErrorResponseTest {

    @Test
    fun `server failures hide their cause`() = testApplication {
        configureErrorRoutes()

        listOf("/database", "/unknown", "/exception").forEach { path ->
            val response = client.get(path)
            val body = response.bodyAsText()

            assertEquals(HttpStatusCode.InternalServerError, response.status, path)
            assertFalse(SECRET in body, "$path: $body")
            assertTrue("errorId" in body, "$path: $body")
        }
    }

    @Test
    fun `client errors stay client errors`() = testApplication {
        configureErrorRoutes()

        val validation = client.get("/validation")
        assertEquals(HttpStatusCode.BadRequest, validation.status)
        assertTrue("name is required" in validation.bodyAsText())

        val malformed = client.post("/body") {
            contentType(ContentType.Application.Json)
            setBody("{not json")
        }
        assertEquals(HttpStatusCode.BadRequest, malformed.status)

        val wrongType = client.post("/body") {
            contentType(ContentType.Text.Plain)
            setBody("hello")
        }
        assertEquals(HttpStatusCode.UnsupportedMediaType, wrongType.status)
    }

    private fun ApplicationTestBuilder.configureErrorRoutes() = application {
        configureSerialization()
        configureStatusPages()
        routing {
            get("/database") { respondWithDataError(DataError.DatabaseError("loadUser", SECRET)) }
            get("/unknown") { respondWithDataError(DataError.UnknownError(SECRET)) }
            get("/exception") { error(SECRET) }
            get("/validation") { respondWithDataError(DataError.ValidationError("name is required")) }
            post("/body") { call.receive<UserTypeAssignmentDto>() }
        }
    }

    private companion object {
        const val SECRET = "relation users at db.internal:5432"
    }
}
