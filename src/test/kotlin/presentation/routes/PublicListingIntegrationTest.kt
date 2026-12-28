package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Covers what list endpoints return to callers. Requires Docker.
 */
class PublicListingIntegrationTest : ApiPostgresTest() {

    @Test
    fun `lists without results are empty rather than missing`() = api {
        val author = insertUser(UserType.PSYCHOLOGIST)

        listOf(
            "/users" to null,
            "/users?userType=${UserType.PSYCHOLOGIST.code}" to null,
            "/communities" to null,
            "/therapy-sessions" to null,
            "/management/therapy-sessions" to author,
        ).forEach { (path, actor) ->
            val body = expect(HttpStatusCode.OK, HttpMethod.Get, path, actor)

            assertEquals(0, Json.parseToJsonElement(body).jsonArray.size, path)
        }
    }

    @Test
    fun `only psychologists and moderators are publicly identifiable`() = api {
        val users = UserType.entries.associateWith { type -> insertUser(type) }
        val visibleTypes = setOf(
            UserType.PSYCHOLOGIST,
            UserType.POST_MODERATOR,
            UserType.EVENTS_MODERATOR,
        )
        transaction(database) {
            UserTable.update { row -> row[isPrivate] = false }
        }

        val listed = list("/users").associate { it.text("id") to it.text("userType") }
        assertEquals<Map<String?, String?>>(
            users.entries.associate { (type, id) ->
                id.toString() to type.name.takeIf { type in visibleTypes }
            },
            listed,
        )

        users.forEach { (type, id) ->
            val path = "/users?userType=${type.code}"
            if (type in visibleTypes) {
                assertEquals(listOf(id.toString()), list(path).map { it.text("id") })
            } else {
                expect(HttpStatusCode.BadRequest, HttpMethod.Get, path, actor = null)
            }
        }
    }

    @Test
    fun `community members reveal only publicly identifiable types`() = api {
        val admin = insertUser(UserType.ADMIN_EXEC)
        val psychologist = insertUser(UserType.PSYCHOLOGIST)
        expect(
            HttpStatusCode.Created, HttpMethod.Post, "/communities", admin,
            """{"name":"Art","description":"Art group","tagline":"Art","joinPermission":0}""",
        )
        val members = "/communities/${list("/communities").single().text("id")}/members"
        expect(
            HttpStatusCode.Created, HttpMethod.Post, members, admin,
            """{"userId":"$psychologist","commParticipantRole":"MEMBER"}""",
        )

        assertEquals<Map<String?, String?>>(
            mapOf(
                admin.toString() to null,
                psychologist.toString() to UserType.PSYCHOLOGIST.code.toString(),
            ),
            list(members).associate { it.text("userId") to it.text("userTypeAtJoin") },
        )
    }

    private suspend fun ApplicationTestBuilder.list(path: String): List<JsonObject> =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, path, actor = null))
            .jsonArray.map { it.jsonObject }

    private fun JsonObject.text(key: String): String? =
        getValue(key).jsonPrimitive.contentOrNull
}
