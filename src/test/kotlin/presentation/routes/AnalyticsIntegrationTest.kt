package com.simbiri.presentation.routes

import com.simbiri.application.analytics.DeleteOldAnalyticsUseCase
import com.simbiri.data.database.entity.analytics.AnalyticsEventTable
import com.simbiri.data.database.entity.analytics.AnalyticsIdentityTable
import com.simbiri.data.database.entity.progress.EmotionReadingTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.repository.AnalyticsRepoImpl
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.Before
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Exercises consent-based data over HTTP with PostgreSQL. Requires Docker.
 */
class AnalyticsIntegrationTest : ApiPostgresTest() {
    private val now: Instant = Instant.now().truncatedTo(ChronoUnit.MILLIS)
    private val session = UUID.randomUUID()

    private lateinit var user: UUID

    @Before
    fun insertUserUnderTest() {
        user = insertUser()
    }

    @Test
    fun `events need consent and are stored without the user`() = api {
        val body = events(started())
        assertContains(expect(HttpStatusCode.Forbidden, HttpMethod.Post, EVENTS, user, body), "CONSENT_REQUIRED")
        assertEquals(0, count(AnalyticsEventTable))

        consent(user, "ANALYTICS")
        repeat(2) { expect(HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, user, body) }

        assertEquals(1, count(AnalyticsEventTable))
        transaction(database) {
            val event = AnalyticsEventTable.selectAll().single()
            assertEquals(false, event.fieldIndex.keys.any { column -> event[column] == user })
        }
    }

    @Test
    fun `withdrawing analytics consent deletes only that user's events`() = api {
        val other = insertUser()
        listOf(user, other).forEach { person ->
            consent(person, "ANALYTICS")
            expect(HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, person, events(started()))
        }

        consent(user, "ANALYTICS", granted = false)

        assertEquals(1, count(AnalyticsEventTable))
        assertEquals(1, count(AnalyticsIdentityTable))
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, EVENTS, user, events(started()))
    }

    @Test
    fun `simultaneous first batches share one identity`() = api {
        consent(user, "ANALYTICS")

        coroutineScope {
            List(4) { async { expect(HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, user, events(started())) } }
                .awaitAll()
        }

        assertEquals(1, count(AnalyticsIdentityTable))
        assertEquals(4, count(AnalyticsEventTable))
    }

    @Test
    fun `events must have the fields of their type`() = api {
        consent(user, "ANALYTICS")

        listOf(
            events(),
            events(*Array(101) { started() }),
            events(event("SESSION_INTERRUPTED")),
            events(event("SESSION_STARTED", """"interruptionReason":"AUDIO"""")),
            events(event("SESSION_ENDED")),
            events(event("RECOMMENDATION_SHOWN")),
            events(event("RECOMMENDATION_SHOWN", """"recommenderVersion":"rules-1","position":-1""")),
            events(event("RECOMMENDATION_OPENED", """"recommenderVersion":"${"x".repeat(33)}"""")),
            events(event("MOOD_BEFORE")),
            events(event("SESSION_STARTED", at = now.plusSeconds(3_600))),
        ).forEach { body -> expect(HttpStatusCode.BadRequest, HttpMethod.Post, EVENTS, user, body) }

        assertEquals(0, count(AnalyticsEventTable))
    }

    @Test
    fun `administrators see totals only`() = api {
        val admin = insertUser(UserType.ADMIN_EXEC)
        val other = insertUser()
        val shown = """"recommenderVersion":"rules-1","position":0"""
        listOf(user, other).forEach { consent(it, "ANALYTICS") }
        expect(
            HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, user,
            events(
                started(), event("SESSION_ENDED", """"completed":true"""),
                event("SESSION_INTERRUPTED", """"interruptionReason":"APP_SWITCH""""),
                event("RECOMMENDATION_SHOWN", shown), event("RECOMMENDATION_SHOWN", shown),
                event("RECOMMENDATION_OPENED", shown),
                event("SESSION_STARTED", at = now - Duration.ofDays(40)),
            ),
        )
        expect(
            HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, other,
            events(started(), event("SESSION_ENDED", """"completed":false""")),
        )

        val summary = json(expect(HttpStatusCode.OK, HttpMethod.Get, SUMMARY, admin))
        assertEquals("2", summary.text("users"))
        assertEquals("2", summary.text("sessionsStarted"))
        assertEquals("1", summary.text("sessionsCompleted"))
        assertEquals("1", summary.getValue("interruptions").jsonObject.text("APP_SWITCH"))
        assertEquals("0.5", summary.getValue("recommenders").jsonArray.single().jsonObject.text("openRate"))
        val longer = json(expect(HttpStatusCode.OK, HttpMethod.Get, "$SUMMARY?days=60", admin))
        assertEquals("3", longer.text("sessionsStarted"))

        expect(HttpStatusCode.BadRequest, HttpMethod.Get, "$SUMMARY?days=0", admin)
        UserType.entries.filterNot { it.canViewAnalytics }.forEach { type ->
            expect(HttpStatusCode.Forbidden, HttpMethod.Get, SUMMARY, insertUser(type))
        }
    }

    @Test
    fun `events expire after thirteen months`() = api {
        consent(user, "ANALYTICS")
        expect(
            HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, user,
            events(
                event("SESSION_STARTED", at = now - Duration.ofDays(400)),
                event("SESSION_STARTED", at = now - Duration.ofDays(390)),
            ),
        )

        val deleted = DeleteOldAnalyticsUseCase(AnalyticsRepoImpl(database), Clock.systemUTC())().orFail()

        assertEquals(1, deleted)
        assertEquals(1, count(AnalyticsEventTable))
    }

    @Test
    fun `emotion readings need consent for their source`() = api {
        val path = emotions(insertRun(user))
        assertContains(
            expect(HttpStatusCode.Forbidden, HttpMethod.Post, path, user, readings(reading())), "CONSENT_REQUIRED",
        )

        consent(user, "CAMERA_EMOTION_SENSING")
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, path, user, readings(reading(), reading("MICROPHONE")))
        assertEquals(0, count(EmotionReadingTable))

        val body = readings(reading())
        repeat(2) { expect(HttpStatusCode.NoContent, HttpMethod.Post, path, user, body) }
        val stored = Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, path, user))
            .jsonArray.single().jsonObject
        assertEquals("-0.5", stored.text("valence"))
        assertEquals("BEFORE", stored.text("phase"))
    }

    @Test
    fun `withdrawing camera consent keeps microphone readings`() = api {
        val path = emotions(insertRun(user))
        consent(user, "CAMERA_EMOTION_SENSING")
        consent(user, "MICROPHONE_EMOTION_SENSING")
        expect(HttpStatusCode.NoContent, HttpMethod.Post, path, user, readings(reading(), reading("MICROPHONE")))

        consent(user, "CAMERA_EMOTION_SENSING", granted = false)

        val left = transaction(database) { EmotionReadingTable.selectAll().map { it[EmotionReadingTable.emotionSource] } }
        assertEquals(listOf("MICROPHONE"), left)
    }

    @Test
    fun `emotion readings are private, limited, and valid`() = api {
        val path = emotions(insertRun(user))
        val other = insertUser(UserType.ADMIN_EXEC)
        listOf(user, other).forEach { consent(it, "CAMERA_EMOTION_SENSING") }

        expect(HttpStatusCode.NotFound, HttpMethod.Post, path, other, readings(reading()))
        expect(HttpStatusCode.NoContent, HttpMethod.Post, path, user, readings(*Array(59) { reading() }))
        assertEquals("[]", expect(HttpStatusCode.OK, HttpMethod.Get, path, other).trim())
        expect(HttpStatusCode.Conflict, HttpMethod.Post, path, user, readings(reading(), reading()))

        listOf(
            readings(),
            readings(reading(values = """"valence":1.1,"arousal":0,"confidence":0.5""")),
            readings(reading(values = """"valence":0,"arousal":-2,"confidence":0.5""")),
            readings(reading(values = """"valence":0,"arousal":0,"confidence":1.5""")),
        ).forEach { body -> expect(HttpStatusCode.BadRequest, HttpMethod.Post, path, user, body) }
        assertEquals(59, count(EmotionReadingTable))
    }

    @Test
    fun `collected data is exported and removed with the account`() = api {
        consent(user, "ANALYTICS")
        consent(user, "CAMERA_EMOTION_SENSING")
        expect(HttpStatusCode.NoContent, HttpMethod.Post, EVENTS, user, events(started()))
        expect(HttpStatusCode.NoContent, HttpMethod.Post, emotions(insertRun(user)), user, readings(reading()))

        val export = json(expect(HttpStatusCode.OK, HttpMethod.Get, "/me/export", user))
        assertEquals(1, export.getValue("analyticsEvents").jsonArray.size)
        assertEquals(1, export.getValue("emotionReadings").jsonArray.size)

        transaction(database) { UserTable.deleteWhere { UserTable.id eq user } }
        listOf(AnalyticsEventTable, AnalyticsIdentityTable, EmotionReadingTable).forEach { assertEquals(0, count(it)) }
    }

    private suspend fun ApplicationTestBuilder.consent(person: UUID, type: String, granted: Boolean = true) {
        expect(HttpStatusCode.OK, HttpMethod.Put, "/me/consents/$type", person, """{"granted":$granted}""")
    }

    private fun started() = event("SESSION_STARTED")

    private fun event(type: String, extra: String? = null, at: Instant = now): String =
        """{"id":"${UUID.randomUUID()}","type":"$type","occurredAt":"$at","therapySessionId":"$session"""" +
                (extra?.let { ",$it" } ?: "") + "}"

    private fun events(vararg events: String) = """{"events":[${events.joinToString()}]}"""

    private fun reading(
        source: String = "CAMERA",
        values: String = """"valence":-0.5,"arousal":0.25,"confidence":0.9""",
    ) = """{"id":"${UUID.randomUUID()}","source":"$source","phase":"BEFORE",$values,"capturedAt":"$now"}"""

    private fun readings(vararg readings: String) = """{"readings":[${readings.joinToString()}]}"""

    private fun emotions(run: UUID) = "/me/therapy-runs/$run/emotions"

    private fun insertRun(owner: UUID, author: UUID = insertUser(UserType.PSYCHOLOGIST)): UUID = transaction(database) {
        val content = UUID.randomUUID()
        TherapySessionTable.insert { row ->
            row[id] = content
            row[seriesId] = UUID.randomUUID()
            row[authorId] = author
            row[title] = "Grounding"
            row[description] = "A guided exercise."
            row[status] = "PUBLISHED"
            row[version] = 1
            row[therapeuticPriority] = "MENTAL_HEALTH"
            row[intensity] = "GENTLE"
            row[locale] = "en-KE"
            row[createdAt] = now
            row[updatedAt] = now
            row[publishedAt] = now
        }
        val run = UUID.randomUUID()
        TherapySessionRunTable.insert { row ->
            row[id] = run
            row[userId] = owner
            row[therapySessionId] = content
            row[status] = "IN_PROGRESS"
            row[startedAt] = now
            row[startUtcOffsetMinutes] = 180
            row[activeSeconds] = 0
            row[clientUpdatedAt] = now
            row[createdAt] = now
            row[updatedAt] = now
        }
        run
    }

    private fun count(table: Table): Long = transaction(database) { table.selectAll().count() }

    private fun json(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    private fun <D> ResultType<D, DataError>.orFail(): D = assertIs<ResultType.Success<D>>(this).data

    private companion object {
        const val EVENTS = "/me/analytics-events"
        const val SUMMARY = "/management/analytics"
    }
}
