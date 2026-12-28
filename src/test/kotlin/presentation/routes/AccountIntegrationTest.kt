package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.community.CommunityTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.repository.AccessTokenSessionRepoImpl
import com.simbiri.data.repository.AuthenticationCredentialRepoImpl
import com.simbiri.data.repository.TherapyContentRepoImpl
import com.simbiri.data.security.Argon2PasswordHasher
import com.simbiri.domain.model.auth.AuthenticationCredential
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapySession
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.simbiri.support.database.ApiPostgresTest
import com.simbiri.support.routing.accessTokenFor
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

/**
 * Exercises account export and deletion over HTTP with PostgreSQL. Requires
 * Docker.
 */
class AccountIntegrationTest : ApiPostgresTest() {

    @Test
    fun `an ordinary account is removed completely`() = api {
        val user = insertUserWithPassword()
        val owner = insertUser()
        val community = createCommunity(owner, "Shared")
        join(community, user)
        val pending = createCommunity(owner, "Approval only", joinPermission = 1)
        expect(HttpStatusCode.Created, HttpMethod.Post, "/communities/$pending/join-requests", user)
        addPrivateData(user)
        assertEquals(2, memberCount(community))

        expect(HttpStatusCode.NoContent, HttpMethod.Post, DELETION, user, PASSWORD_BODY)

        assertEquals(emptyMap(), rowsReferring(user))
        assertEquals(1, memberCount(community))
        val session = AccessTokenSessionRepoImpl(database).isCurrent(UserId(user), sessionVersion = 1)
        assertEquals(false, session.orFail())
        expect(HttpStatusCode.NotFound, HttpMethod.Get, "/me", user)
    }

    @Test
    fun `the password must be confirmed`() = api {
        val user = insertUserWithPassword()

        listOf("wrong password", "").forEach { password ->
            expect(HttpStatusCode.Forbidden, HttpMethod.Post, DELETION, user, """{"currentPassword":"$password"}""")
        }
        expect(HttpStatusCode.BadRequest, HttpMethod.Post, DELETION, user, "{}")

        expect(HttpStatusCode.OK, HttpMethod.Get, "/me", user)
    }

    @Test
    fun `communities with other members must be handed over first`() = api {
        val user = insertUserWithPassword()
        val member = insertUser()
        val shared = createCommunity(user, "Shared")
        join(shared, member)
        val own = createCommunity(user, "Only me")

        val plan = json(expect(HttpStatusCode.OK, HttpMethod.Get, DELETION, user))
        assertEquals("false", plan.text("canDelete"))
        assertEquals(listOf("Shared"), plan.names("blockingCommunities"))
        assertEquals(listOf("Only me"), plan.names("deletedCommunities"))
        assertContains(expect(HttpStatusCode.Conflict, HttpMethod.Post, DELETION, user, PASSWORD_BODY), "Shared")
        expect(HttpStatusCode.OK, HttpMethod.Get, "/communities/$own", user)

        expect(HttpStatusCode.OK, HttpMethod.Put, "/communities/$shared", user, community("Shared", owner = member))
        expect(HttpStatusCode.NoContent, HttpMethod.Post, DELETION, user, PASSWORD_BODY)

        expect(HttpStatusCode.OK, HttpMethod.Get, "/communities/$shared", member)
        expect(HttpStatusCode.NotFound, HttpMethod.Get, "/communities/$own", member)
        assertEquals(emptyMap(), rowsReferring(user))
    }

    @Test
    fun `authors leave their content but no personal details`() = api {
        val author = insertUserWithPassword(UserType.PSYCHOLOGIST)
        addPrivateData(author)
        createContent(author)
        assertEquals("1", json(expect(HttpStatusCode.OK, HttpMethod.Get, DELETION, author)).text("authoredContentKept"))

        expect(HttpStatusCode.NoContent, HttpMethod.Post, DELETION, author, PASSWORD_BODY)

        assertEquals(mapOf("therapy_sessions" to 1L, "users" to 1L), rowsReferring(author))
        val row = transaction(database) { UserTable.selectAll().where { UserTable.id eq author }.single() }
        assertEquals("deleted-$author", row[UserTable.accountName])
        assertEquals("deleted-$author@deleted.invalid", row[UserTable.emailAddress])
        assertEquals("Deleted User", "${row[UserTable.firstName]} ${row[UserTable.lastName]}")
        assertEquals(LocalDate.EPOCH, row[UserTable.birthDate])
        assertEquals(UserType.REGULAR.code, row[UserTable.userType])
        assertFalse(row[UserTable.isActive])
        expect(HttpStatusCode.NotFound, HttpMethod.Get, "/users/$author", actor = null)
    }

    @Test
    fun `the export contains everything about the user and no secrets`() = api {
        val user = insertUserWithPassword(UserType.PSYCHOLOGIST)
        addPrivateData(user)
        createContent(user)
        createCommunity(user, "Mine")
        createCommunity(insertUser(), "Someone else's")

        val response = client.get("/me/export") { bearerAuth(accessTokenFor(user)) }
        assertEquals("no-store", response.headers[HttpHeaders.CacheControl])
        assertContains(response.headers[HttpHeaders.ContentDisposition].orEmpty(), "artnovax-data.json")

        val body = expect(HttpStatusCode.OK, HttpMethod.Get, "/me/export", user)
        val export = json(body)
        assertEquals("$user@example.com", export.getValue("profile").jsonObject.text("emailAddress"))
        assertEquals(listOf("true", "false"), export.list("consentHistory").map { it.text("granted") })
        assertEquals("LOUD_AUDIO", export.getValue("avoidedContent").jsonArray.single().jsonPrimitive.content)
        assertEquals(listOf("Mine" to "OWNER"), export.list("communities").map { it.text("communityName") to it.text("role") })
        assertEquals("2", export.list("wellbeingChecks").single().text("total"))
        assertEquals("Grounding", export.list("authoredTherapyContent").single().text("title"))
        assertEquals(0, export.list("therapyRuns").size)
        listOf("password", "argon2", "token").forEach { secret ->
            assertFalse(body.contains(secret, ignoreCase = true), secret)
        }
    }

    /**
     * When this fails, a new table stores data about users. Add it to
     * AccountRepoImpl.deleteAccount and ExportAccountUseCase, then here.
     */
    @Test
    fun `every table that refers to users is covered by deletion and export`() {
        assertEquals(
            setOf(
                "analytics_identities", "authentication_credentials", "communities", "community_join_requests", "community_members", "content_reports",
                "email_verification_codes", "password_reset_codes", "refresh_sessions", "reminder_settings", "social_links", "therapy_session_runs", "therapy_sessions",
                "user_avoided_content", "user_consents", "wellbeing_checks",
            ),
            userReferences().map { (table, _) -> table }.toSet(),
        )
    }

    private suspend fun ApplicationTestBuilder.addPrivateData(user: UUID) {
        listOf(true, false).forEach { granted ->
            expect(HttpStatusCode.OK, HttpMethod.Put, "/me/consents/ANALYTICS", user, """{"granted":$granted}""")
        }
        expect(HttpStatusCode.OK, HttpMethod.Put, "/me/content-preferences", user, """{"avoid":["LOUD_AUDIO"]}""")
        expect(
            HttpStatusCode.OK, HttpMethod.Put, "/me/wellbeing-checks/${UUID.randomUUID()}", user,
            """{"littleInterest":1,"feelingDown":1,"takenAt":"${Instant.now()}"}""",
        )
    }

    private suspend fun ApplicationTestBuilder.createCommunity(
        owner: UUID,
        name: String,
        joinPermission: Int = 0,
    ): UUID {
        expect(HttpStatusCode.Created, HttpMethod.Post, "/communities", owner, community(name, joinPermission))

        return transaction(database) {
            CommunityTable.selectAll().where { CommunityTable.name eq name }.single()[CommunityTable.id].value
        }
    }

    private suspend fun ApplicationTestBuilder.join(community: UUID, user: UUID) {
        expect(
            HttpStatusCode.Created, HttpMethod.Post, "/communities/$community/members", user,
            """{"userId":"$user","commParticipantRole":"MEMBER"}""",
        )
    }

    private fun community(name: String, joinPermission: Int = 0, owner: UUID? = null): String {
        val ownerId = owner?.let { "\"$it\"" }

        return """{"name":"$name","description":"Art","tagline":"Art","joinPermission":$joinPermission,"ownerId":$ownerId}"""
    }

    private fun memberCount(community: UUID): Int = transaction(database) {
        CommunityTable.selectAll().where { CommunityTable.id eq community }.single()[CommunityTable.memberCount]
    }

    private fun insertUserWithPassword(type: UserType = UserType.REGULAR): UUID {
        val user = insertUser(type)

        runBlocking {
            val hasher = Argon2PasswordHasher()
            AuthenticationCredentialRepoImpl(database, Clock.systemUTC()).createCredential(
                AuthenticationCredential(
                    userId = UserId(user),
                    passwordHash = hasher.hash(PASSWORD.toCharArray()),
                    passwordAlgorithm = hasher.algorithm,
                    passwordUpdatedAt = Instant.now(),
                )
            ).orFail()
        }

        return user
    }

    private fun createContent(author: UUID) = runBlocking {
        TherapyContentRepoImpl(database).createDraft(
            TherapySession(
                authorId = UserId(author),
                title = "Grounding",
                description = "A guided exercise.",
                intensity = TherapyIntensity.GENTLE,
                locale = "en-KE",
            )
        ).orFail()
    }

    /** Counts remaining rows about the user in every table, omitting zeros. */
    private fun rowsReferring(user: UUID): Map<String, Long> =
        (userReferences() + ("users" to "id")).associate { (table, column) ->
            table to query("SELECT COUNT(*) FROM $table WHERE $column = '$user'") { it.getLong(1) }.single()
        }.filterValues { it > 0 }

    private fun userReferences(): List<Pair<String, String>> = query(
        """
        SELECT c.conrelid::regclass::text, a.attname
        FROM pg_constraint c
        JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = c.conkey[1]
        WHERE c.contype = 'f' AND c.confrelid = 'users'::regclass
        """.trimIndent()
    ) { it.getString(1) to it.getString(2) }

    private fun <T> query(sql: String, read: (java.sql.ResultSet) -> T): List<T> = transaction(database) {
        TransactionManager.current().exec(sql) { rows ->
            buildList { while (rows.next()) add(read(rows)) }
        }.orEmpty()
    }

    private fun json(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    private fun JsonObject.text(key: String): String? = getValue(key).jsonPrimitive.contentOrNull

    private fun JsonObject.list(key: String): List<JsonObject> = getValue(key).jsonArray.map { it.jsonObject }

    private fun JsonObject.names(key: String): List<String?> = list(key).map { it.text("name") }

    private fun <T> ResultType<T, DataError>.orFail(): T = assertIs<ResultType.Success<T>>(this).data

    private companion object {
        const val DELETION = "/me/deletion"
        const val PASSWORD = "correct horse battery staple"
        const val PASSWORD_BODY = """{"currentPassword":"$PASSWORD"}"""
    }
}
