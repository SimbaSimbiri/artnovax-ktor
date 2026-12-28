package com.simbiri.presentation.routes

import com.simbiri.presentation.docs.API_ENDPOINTS
import com.simbiri.presentation.docs.openApiDocument
import io.ktor.http.ContentType
import io.ktor.server.plugins.swagger.swaggerUI
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/**
 * GET /docs shows the API in the browser, where endpoints can be tried.
 * GET /openapi.json is the same description for code generators.
 */
fun Route.documentationRoutes() {
    val document = openApiDocument(API_ENDPOINTS).toString()

    get("/openapi.json") {
        call.respondText(document, ContentType.Application.Json)
    }

    swaggerUI(path = "docs", apiUrl = "openapi.json", api = document)
}
