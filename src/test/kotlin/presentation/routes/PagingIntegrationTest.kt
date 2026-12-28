package com.simbiri.presentation.routes

import com.simbiri.data.database.DatabaseHealthCheck
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Requires Docker.
 */
class PagingIntegrationTest : ApiPostgresTest() {

    @Test
    fun `users are paged without gaps for private profiles`() = api {
        val visible = List(5) { insertUser() }
        transaction(database) { UserTable.update { row -> row[isPrivate] = false } }
        repeat(3) { insertUser() }

        val pages = listOf(0, 2, 4, 6).map { offset -> ids("/users?limit=2&offset=$offset") }

        assertEquals(listOf(2, 2, 1, 0), pages.map { it.size })
        assertEquals(visible.map { "$it" }.toSet(), pages.flatten().toSet())
    }

    @Test
    fun `communities and members are paged`() = api {
        val owner = insertUser()
        repeat(3) { index ->
            expect(
                HttpStatusCode.Created, HttpMethod.Post, "/communities", owner,
                """{"name":"Group $index","description":"Art","tagline":"Art","joinPermission":0}""",
            )
        }
        val communities = ids("/communities")
        assertEquals(3, communities.size)
        assertEquals(communities, ids("/communities?limit=2") + ids("/communities?limit=2&offset=2"))
        assertEquals(communities.drop(1), ids("/communities?ownerId=$owner&offset=1"))

        val path = "/communities/${communities.first()}/members"
        val members = List(2) { insertUser() }.onEach { user ->
            expect(HttpStatusCode.Created, HttpMethod.Post, path, user, """{"userId":"$user","commParticipantRole":"MEMBER"}""")
        }
        assertEquals((listOf(owner) + members).map { "$it" }, ids("$path?limit=2", "userId") + ids("$path?limit=2&offset=2", "userId"))
    }

    @Test
    fun `invalid pages are rejected everywhere`() = api {
        val author = insertUser(UserType.PSYCHOLOGIST)

        listOf(
            "/users", "/communities", "/communities/${UUID.randomUUID()}/members",
            "/therapy-sessions", "/management/therapy-sessions",
        ).forEach { path ->
            listOf("limit=0", "limit=101", "offset=-1", "limit=many").forEach { query ->
                expect(HttpStatusCode.BadRequest, HttpMethod.Get, "$path?$query", author)
            }
        }
    }

    @Test
    fun `database health check runs a real query`() {
        assertTrue(runBlocking { DatabaseHealthCheck(database).isReachable() })
    }

    private suspend fun ApplicationTestBuilder.ids(path: String, key: String = "id"): List<String> =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, path, actor = null))
            .jsonArray.map { it.jsonObject.getValue(key).jsonPrimitive.content }
}
