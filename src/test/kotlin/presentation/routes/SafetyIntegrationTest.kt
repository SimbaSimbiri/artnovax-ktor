package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.safety.ContentReportTable
import com.simbiri.data.database.entity.safety.CrisisResourceTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.junit.Before
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Exercises crisis resources and content reports over HTTP with PostgreSQL.
 * Requires Docker. All contact details are made up.
 */
class SafetyIntegrationTest : ApiPostgresTest() {
    private lateinit var user: UUID
    private lateinit var admin: UUID
    private lateinit var author: UUID

    @Before
    fun insertUsers() {
        user = insertUser()
        admin = insertUser(UserType.ADMIN_EXEC)
        author = insertUser(UserType.PSYCHOLOGIST)
    }

    @Test
    fun `anyone finds local contacts before those available everywhere`() = api {
        assertEquals(emptyList(), names("$CONTACTS?country=KE"))
        create(contact("Everywhere", country = null))
        create(contact("Kenya second", sortOrder = 2))
        create(contact("Kenya first", sortOrder = 1))
        create(contact("Uganda", country = "ug"))

        assertEquals(listOf("Kenya first", "Kenya second", "Everywhere"), names("$CONTACTS?country=ke"))
        assertEquals(listOf("Everywhere"), names(CONTACTS))
        assertEquals(listOf("Everywhere"), names("$CONTACTS?country=TZ"))
        expect(HttpStatusCode.BadRequest, HttpMethod.Get, "$CONTACTS?country=ZZ", actor = null)
    }

    @Test
    fun `only qualified staff maintain contacts`() = api {
        val id = create(contact("Helpline"))

        listOf(UserType.REGULAR, UserType.POST_MODERATOR, UserType.EVENTS_MODERATOR).map(::insertUser).forEach { person ->
            expect(HttpStatusCode.Forbidden, HttpMethod.Get, MANAGED_CONTACTS, person)
            expect(HttpStatusCode.Forbidden, HttpMethod.Post, MANAGED_CONTACTS, person, contact("Fake"))
            expect(HttpStatusCode.Forbidden, HttpMethod.Put, "$MANAGED_CONTACTS/$id", person, contact("Fake"))
            expect(HttpStatusCode.Forbidden, HttpMethod.Delete, "$MANAGED_CONTACTS/$id", person)
        }

        expect(HttpStatusCode.OK, HttpMethod.Put, "$MANAGED_CONTACTS/$id", author, contact("Renamed"))
        assertEquals(listOf("Renamed"), names("$CONTACTS?country=KE"))
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, "$MANAGED_CONTACTS/$id", author)
        expect(HttpStatusCode.NotFound, HttpMethod.Delete, "$MANAGED_CONTACTS/$id", author)
        expect(HttpStatusCode.NotFound, HttpMethod.Put, "$MANAGED_CONTACTS/$id", author, contact("Renamed"))
    }

    @Test
    fun `contacts need checking again after half a year`() = api {
        val id = create(contact("Helpline"))
        assertEquals("false", managedContact().text("needsReview"))

        transaction(database) {
            CrisisResourceTable.update { row -> row[verifiedAt] = Instant.now() - Duration.ofDays(181) }
        }
        assertEquals("true", managedContact().text("needsReview"))

        expect(HttpStatusCode.OK, HttpMethod.Put, "$MANAGED_CONTACTS/$id", author, contact("Helpline"))
        assertEquals("false", managedContact().text("needsReview"))
    }

    @Test
    fun `contacts must be usable`() = api {
        listOf(
            contact("No way to reach", phone = null),
            contact("Bad number", phone = "call us"),
            contact("No digits", phone = "+-+"),
            contact("Bad country", country = "Kenya"),
            contact(""),
            contact("Bad site", phone = null, website = "javascript:alert(1)"),
        ).forEach { body -> expect(HttpStatusCode.BadRequest, HttpMethod.Post, MANAGED_CONTACTS, author, body) }

        create(contact("Website only", phone = null, website = "https://help.example.org/chat"))
    }

    @Test
    fun `reports reach reviewers without naming the reporter`() = api {
        val session = insertSession(author)
        val created = json(report(HttpStatusCode.Created, session, "UPSETTING", " It brought back memories. "))
        assertEquals("true", created.text("supportSuggested"))
        report(HttpStatusCode.Conflict, session, "OTHER")

        val body = expect(HttpStatusCode.OK, HttpMethod.Get, REPORTS, admin)
        val listed = Json.parseToJsonElement(body).jsonArray.single().jsonObject
        assertEquals("It brought back memories.", listed.text("details"))
        assertEquals("Grounding", listed.text("sessionTitle"))
        assertFalse(user.toString() in body)

        val path = "$REPORTS/${created.text("id")}"
        expect(HttpStatusCode.Forbidden, HttpMethod.Put, path, author, """{"status":"DISMISSED"}""")
        expect(HttpStatusCode.BadRequest, HttpMethod.Put, path, admin, """{"status":"OPEN"}""")
        expect(HttpStatusCode.NoContent, HttpMethod.Put, path, admin, """{"status":"RESOLVED"}""")
        expect(HttpStatusCode.Conflict, HttpMethod.Put, path, admin, """{"status":"DISMISSED"}""")
        expect(HttpStatusCode.NotFound, HttpMethod.Put, "$REPORTS/${UUID.randomUUID()}", admin, """{"status":"RESOLVED"}""")
        assertEquals(0, reports(admin).size)
        assertEquals(1, reports(admin, "?status=RESOLVED").size)

        // A new problem can be reported once the first is closed.
        val second = json(report(HttpStatusCode.Created, session, "INACCURATE"))
        assertEquals("false", second.text("supportSuggested"))
    }

    @Test
    fun `authors see only reports about their own content`() = api {
        report(HttpStatusCode.Created, insertSession(author), "INACCURATE")
        val otherAuthor = insertUser(UserType.PSYCHOLOGIST)
        report(HttpStatusCode.Created, insertSession(otherAuthor), "OTHER")

        assertEquals(listOf("INACCURATE"), reports(author).map { it.text("reason") })
        assertEquals(2, reports(admin).size)
        assertEquals(1, reports(admin, "?limit=1&offset=1").size)
        expect(HttpStatusCode.Forbidden, HttpMethod.Get, REPORTS, user)
    }

    @Test
    fun `only content users can have seen is reportable`() = api {
        report(HttpStatusCode.NotFound, insertSession(author, status = "DRAFT"), "OTHER")
        report(HttpStatusCode.NotFound, UUID.randomUUID(), "OTHER")
        report(HttpStatusCode.Created, insertSession(author, status = "ARCHIVED"), "OTHER")
        report(HttpStatusCode.BadRequest, insertSession(author), "OTHER", "x".repeat(1_001))
        report(HttpStatusCode.BadRequest, insertSession(author), "BORING")
    }

    @Test
    fun `a double tap creates one report`() = api {
        val session = insertSession(author)

        coroutineScope {
            List(4) {
                async {
                    runCatching { report(HttpStatusCode.Created, session, "OTHER") }.isSuccess
                }
            }.awaitAll()
        }.let { results -> assertEquals(1, results.count { it }) }
    }

    @Test
    fun `reports are exported and removed with the reporter`() = api {
        report(HttpStatusCode.Created, insertSession(author), "TECHNICAL_PROBLEM")

        val export = json(expect(HttpStatusCode.OK, HttpMethod.Get, "/me/export", user))
        assertEquals("TECHNICAL_PROBLEM", export.getValue("contentReports").jsonArray.single().jsonObject.text("reason"))

        transaction(database) {
            UserTable.deleteWhere { UserTable.id eq user }
            assertEquals(0, ContentReportTable.selectAll().count())
        }
    }

    private suspend fun ApplicationTestBuilder.create(body: String): String =
        json(expect(HttpStatusCode.Created, HttpMethod.Post, MANAGED_CONTACTS, author, body)).text("id")!!

    private suspend fun ApplicationTestBuilder.names(path: String): List<String?> =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, path, actor = null))
            .jsonArray.map { it.jsonObject.text("name") }

    private suspend fun ApplicationTestBuilder.managedContact(): JsonObject =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, MANAGED_CONTACTS, admin))
            .jsonArray.single().jsonObject

    private suspend fun ApplicationTestBuilder.report(
        status: HttpStatusCode,
        session: UUID,
        reason: String,
        details: String? = null,
    ): String {
        val detailsJson = details?.let { "\"$it\"" }

        return expect(
            status, HttpMethod.Post, "/therapy-sessions/$session/reports", user,
            """{"reason":"$reason","details":$detailsJson}""",
        )
    }

    private suspend fun ApplicationTestBuilder.reports(actor: UUID, query: String = ""): List<JsonObject> =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, "$REPORTS$query", actor))
            .jsonArray.map { it.jsonObject }

    private fun contact(
        name: String,
        country: String? = "KE",
        phone: String? = "+000 (0) 000-000",
        website: String? = null,
        sortOrder: Int = 0,
    ): String {
        fun text(value: String?) = value?.let { "\"$it\"" }

        return """{"countryCode":${text(country)},"name":"$name","description":"Made up for tests.",""" +
                """"phone":${text(phone)},"website":${text(website)},"availability":"Always","sortOrder":$sortOrder}"""
    }

    private fun insertSession(owner: UUID, status: String = "PUBLISHED"): UUID = transaction(database) {
        val session = UUID.randomUUID()
        val now = Instant.now()
        TherapySessionTable.insert { row ->
            row[id] = session
            row[seriesId] = UUID.randomUUID()
            row[authorId] = owner
            row[title] = "Grounding"
            row[description] = "A guided exercise."
            row[TherapySessionTable.status] = status
            row[version] = 1
            row[therapeuticPriority] = "MENTAL_HEALTH"
            row[intensity] = "GENTLE"
            row[locale] = "en-KE"
            row[createdAt] = now
            row[updatedAt] = now
        }
        session
    }

    private fun json(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    private fun JsonObject.text(key: String): String? = getValue(key).jsonPrimitive.contentOrNull

    private companion object {
        const val CONTACTS = "/crisis-resources"
        const val MANAGED_CONTACTS = "/management/crisis-resources"
        const val REPORTS = "/management/content-reports"
    }
}
