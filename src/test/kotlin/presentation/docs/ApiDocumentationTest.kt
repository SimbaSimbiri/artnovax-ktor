package com.simbiri.presentation.docs

import com.simbiri.support.routing.configureApiForTest
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.plugin
import io.ktor.server.auth.AuthenticationRouteSelector
import io.ktor.server.routing.HttpMethodRouteSelector
import io.ktor.server.routing.PathSegmentConstantRouteSelector
import io.ktor.server.routing.PathSegmentParameterRouteSelector
import io.ktor.server.routing.RoutingNode
import io.ktor.server.routing.RoutingRoot
import io.ktor.server.routing.getAllRoutes
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class ApiDocumentationTest {

    /**
     * When this fails, update API_ENDPOINTS to match the routes.
     */
    @Test
    fun `documentation covers every endpoint and its access`() = testApplication {
        lateinit var app: Application
        application {
            configureApiForTest(module { })
            app = this
        }
        startApplication()

        val mounted = app.plugin(RoutingRoot).getAllRoutes()
            .mapNotNull { route -> (route as RoutingNode).describe() }
            .filterNot { (endpoint, _) -> endpoint.substringAfter(' ').let { it == "/openapi.json" || it.startsWith("/docs") } }
            .toMap()
        val documented = API_ENDPOINTS.associate {
            "${it.method.value} ${it.path}" to (it.access != Access.PUBLIC)
        }

        assertEquals(API_ENDPOINTS.size, documented.size, "An endpoint is listed twice.")
        assertEquals(mounted.toSortedMap(), documented.toSortedMap())
    }

    @Test
    fun `description is served and its references resolve`() = testApplication {
        application { configureApiForTest(module { }) }

        val body = client.get("/openapi.json").bodyAsText()
        val schemas = Json.parseToJsonElement(body).jsonObject
            .getValue("components").jsonObject.getValue("schemas").jsonObject
        val references = Regex("#/components/schemas/(\\w+)").findAll(body).map { it.groupValues[1] }.toSet()
        assertEquals(references, schemas.keys)

        val registration = schemas.getValue("RegisterUserRequestDto").jsonObject
        assertEquals(
            setOf("accountName", "emailAddress", "password", "firstName", "lastName", "birthDate"),
            registration.getValue("required").jsonArray.map { it.jsonPrimitive.content }.toSet(),
        )
    }

    @Test
    fun `browser page is served`() = testApplication {
        application { configureApiForTest(module { }) }

        val page = client.get("/docs")

        assertEquals(HttpStatusCode.OK, page.status)
        assertContains(page.bodyAsText(), "openapi.json")
        assertEquals(HttpStatusCode.OK, client.get("/docs/openapi.json").status)
    }

    private fun RoutingNode.describe(): Pair<String, Boolean>? {
        val selectors = generateSequence(this) { it.parent }.map { it.selector }.toList().reversed()
        val method = selectors.filterIsInstance<HttpMethodRouteSelector>().singleOrNull()?.method ?: return null
        val path = selectors.mapNotNull { selector ->
            when (selector) {
                is PathSegmentConstantRouteSelector -> selector.value
                is PathSegmentParameterRouteSelector -> "{${selector.name}}"
                else -> null
            }
        }.filter { it.isNotEmpty() }.joinToString("/", prefix = "/")

        return "${method.value} $path" to selectors.any { it is AuthenticationRouteSelector }
    }
}
