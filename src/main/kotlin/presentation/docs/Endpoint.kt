package com.simbiri.presentation.docs

import com.simbiri.domain.model.common.Page
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

enum class Access {
    PUBLIC,

    /** Signing in is optional but may reveal more. */
    OPTIONAL,
    SIGNED_IN,
}

data class QueryParameter(
    val name: String,
    val description: String,
    val type: String = "string",
)

data class Endpoint(
    val tag: String,
    val method: HttpMethod,
    val path: String,
    val summary: String,
    val access: Access = Access.SIGNED_IN,
    val query: List<QueryParameter> = emptyList(),
    val request: SerialDescriptor? = null,
    val success: HttpStatusCode = HttpStatusCode.OK,

    /** Null for an empty body or plain text. */
    val response: SerialDescriptor? = null,
)

val PAGING = listOf(
    QueryParameter("limit", "Items per page, 1 to ${Page.MAX_LIMIT}. Default ${Page.DEFAULT_LIMIT}.", "integer"),
    QueryParameter("offset", "Items to skip. Default 0.", "integer"),
)

private const val SECURITY_SCHEME = "accessToken"
private val PATH_PARAMETER = Regex("\\{(\\w+)}")

/**
 * Builds the OpenAPI 3.0 description of the endpoints.
 */
fun openApiDocument(
    endpoints: List<Endpoint>,
): JsonObject {
    val schemas = JsonSchemas()
    val paths = JsonObject(
        endpoints.groupBy { it.path }.mapValues { (_, operations) ->
            JsonObject(operations.associate { it.method.value.lowercase() to operation(it, schemas) })
        }
    )

    return buildJsonObject {
        put("openapi", "3.0.3")
        putJsonObject("info") {
            put("title", "ArtNovaX API")
            put("version", "1.0")
            put(
                "description",
                "To try protected endpoints, call POST /auth/login, copy accessToken from the response, " +
                        "choose Authorize, and paste it. Errors have the fields error or code, and message. " +
                        "Too many requests return 429 with a Retry-After header.",
            )
        }
        putJsonArray("servers") { addJsonObject { put("url", "/") } }
        put("paths", paths)
        putJsonObject("components") {
            put("schemas", schemas.components())
            putJsonObject("securitySchemes") {
                putJsonObject(SECURITY_SCHEME) {
                    put("type", "http")
                    put("scheme", "bearer")
                }
            }
        }
    }
}

private fun operation(
    endpoint: Endpoint,
    schemas: JsonSchemas,
): JsonObject = buildJsonObject {
    putJsonArray("tags") { add(endpoint.tag) }
    put("summary", endpoint.summary)

    putJsonArray("parameters") {
        PATH_PARAMETER.findAll(endpoint.path).forEach { match ->
            addJsonObject { parameter(match.groupValues[1], location = "path", required = true, type = "string") }
        }
        endpoint.query.forEach { query ->
            addJsonObject {
                parameter(query.name, location = "query", required = false, type = query.type)
                put("description", query.description)
            }
        }
    }

    endpoint.request?.let { request ->
        putJsonObject("requestBody") {
            put("required", true)
            jsonContent(schemas.schemaOf(request))
        }
    }

    putJsonObject("responses") {
        putJsonObject(endpoint.success.value.toString()) {
            put("description", endpoint.success.description)
            endpoint.response?.let { jsonContent(schemas.schemaOf(it)) }
        }
    }

    security(endpoint.access)?.let { put("security", it) }
}

private fun security(
    access: Access,
): JsonArray? = when (access) {
    Access.PUBLIC -> null
    Access.OPTIONAL -> buildJsonArray {
        addJsonObject { }
        addJsonObject { putJsonArray(SECURITY_SCHEME) { } }
    }

    Access.SIGNED_IN -> buildJsonArray { addJsonObject { putJsonArray(SECURITY_SCHEME) { } } }
}

private fun JsonObjectBuilder.parameter(
    name: String,
    location: String,
    required: Boolean,
    type: String,
) {
    put("name", name)
    put("in", location)
    put("required", required)
    putJsonObject("schema") { put("type", type) }
}

private fun JsonObjectBuilder.jsonContent(
    schema: JsonObject,
) {
    putJsonObject("content") {
        putJsonObject("application/json") { put("schema", schema) }
    }
}
