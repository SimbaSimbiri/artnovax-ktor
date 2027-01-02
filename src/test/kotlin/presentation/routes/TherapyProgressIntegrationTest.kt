package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.progress.TherapyModuleProgressTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.entity.progress.WellbeingCheckTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.repository.TherapyContentRepoImpl
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapyModality
import com.simbiri.domain.model.therapy.TherapyModule
import com.simbiri.domain.model.therapy.TherapySession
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
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.junit.Before
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Exercises therapy progress over HTTP with PostgreSQL. Requires Docker.
 */
class TherapyProgressIntegrationTest : ApiPostgresTest() {
    private val start: Instant = Instant.now().truncatedTo(ChronoUnit.MILLIS).minusSeconds(3_600)
    private val runId = UUID.randomUUID()
    private val path = "/me/therapy-runs/$runId"

    private lateinit var user: UUID
    private lateinit var session: UUID
    private lateinit var modules: List<UUID>

    @Before
    fun publishSession() {
        user = insertUser()
        val content = TherapyContentRepoImpl(database)

        runBlocking {
            val id = content.createDraft(draft(insertUser(UserType.PSYCHOLOGIST))).orFail()
            session = id.value
            modules = content.getTherapySessionById(TherapySessionId(session)).orFail()
                .modules.map { it.id!!.value }
        }
        setStatus(TherapyContentStatus.PUBLISHED)
    }

    @Test
    fun `a run is started, finished, and summarized`() = api {
        val started = put(run(modules = listOf(module(0, "STARTED", 20)), extra = """"moodBefore":2"""))
        assertEquals("IN_PROGRESS", started.text("status"))
        assertEquals("Grounding Through Color", started.text("sessionTitle"))

        val finished = put(
            run(
                status = "COMPLETED",
                updatedAfter = 600,
                modules = listOf(module(0, "COMPLETED", 60, 60), module(1, "COMPLETED", 90, 200), module(2, "SKIPPED", 0, 300)),
                extra = """"moodBefore":2,"moodAfter":4,"rating":5,"reflectionNote":" Calmer. """",
            )
        )
        assertEquals("150", finished.text("activeSeconds"))
        assertEquals("Calmer.", finished.text("reflectionNote"))

        assertEquals(finished, get(path).jsonObject)
        assertEquals(listOf(finished), get("/me/therapy-runs").jsonArray.map { it.jsonObject })

        val journey = get("/me/journey?timeZone=Africa/Nairobi").jsonObject
        assertEquals("1", journey.text("completedRuns"))
        assertEquals("150", journey.text("totalActiveSeconds"))
        assertEquals("1", journey.text("currentStreakDays"))
        assertEquals("2.0", journey.text("averageMoodChange"))
    }

    @Test
    fun `feelings and tension are kept, and unknown words do no harm`() = api {
        val saved = put(
            run(
                extra = """"moodBefore":2,"feelingsBefore":["STRESSED","A_NEW_WORD","TIRED"],"tensionBefore":5,""" +
                        """"feelingsAfter":["CALM"],"tensionAfter":2""",
            )
        )
        assertEquals(listOf("STRESSED", "TIRED"), saved.getValue("feelingsBefore").jsonArray.map { it.jsonPrimitive.content })
        assertEquals(listOf("CALM"), saved.getValue("feelingsAfter").jsonArray.map { it.jsonPrimitive.content })
        assertEquals("5", saved.text("tensionBefore"))
        assertEquals(saved, get(path).jsonObject)

        listOf(""""tensionAfter":6""", """"feelingsBefore":["SAD","TIRED","ANGRY","NUMB"]""").forEach { extra ->
            expect(HttpStatusCode.BadRequest, HttpMethod.Put, path, user, run(updatedAfter = 5, extra = extra))
        }
    }

    @Test
    fun `the newest change wins for each module regardless of arrival order`() = api {
        put(run(updatedAfter = 100, modules = listOf(module(0, "COMPLETED", 60, 100)), extra = """"moodBefore":4"""))
        val merged = put(
            run(
                updatedAfter = 50,
                modules = listOf(module(0, "STARTED", 10, 50), module(1, "STARTED", 5, 90)),
                extra = """"moodBefore":1""",
            )
        )

        assertEquals("4", merged.text("moodBefore"))
        assertEquals(
            mapOf(modules[0].toString() to "COMPLETED", modules[1].toString() to "STARTED"),
            merged.getValue("modules").jsonArray
                .associate { it.jsonObject.text("therapyModuleId")!! to it.jsonObject.text("status")!! },
        )
    }

    @Test
    fun `simultaneous syncs keep every module`() = api {
        coroutineScope {
            modules.indices.map { index ->
                async { put(run(modules = listOf(module(index, "STARTED", 10)))) }
            }.awaitAll()
        }

        assertEquals(3, get(path).jsonObject.getValue("modules").jsonArray.size)
    }

    @Test
    fun `invalid runs are rejected`() = api {
        val done = modules.indices.map { module(it, "COMPLETED", 60) }

        listOf(
            run(status = "COMPLETED", modules = done.take(2)),
            run(modules = listOf(module(0, "SKIPPED", 0))),
            run(modules = listOf(module(0, "STARTED", 1), module(0, "STARTED", 2))),
            run(modules = listOf(module(0, "STARTED", -1))),
            run(modules = listOf(module(0, "STARTED", 1).replace(modules[0].toString(), UUID.randomUUID().toString()))),
            run(updatedAfter = 86_400),
            run(extra = """"moodBefore":6"""),
            run(extra = """"rating":0"""),
            run(status = "UNKNOWN"),
            run().replace("$start", "yesterday"),
            "{}",
        ).forEach { body -> expect(HttpStatusCode.BadRequest, HttpMethod.Put, path, user, body) }
        expect(HttpStatusCode.BadRequest, HttpMethod.Get, "/me/therapy-runs?limit=101", user)
        expect(HttpStatusCode.BadRequest, HttpMethod.Get, "/me/journey?timeZone=Nowhere", user)

        assertEquals(0, get("/me/therapy-runs").jsonArray.size)
    }

    @Test
    fun `completed runs cannot be reopened`() = api {
        put(run(status = "COMPLETED", modules = modules.indices.map { module(it, "COMPLETED", 60) }))

        expect(HttpStatusCode.Conflict, HttpMethod.Put, path, user, run(updatedAfter = 900))
        assertEquals("COMPLETED", get(path).jsonObject.text("status"))
    }

    @Test
    fun `runs need content that is or was published`() = api {
        setStatus(TherapyContentStatus.DRAFT)
        expect(HttpStatusCode.NotFound, HttpMethod.Put, path, user, run())

        setStatus(TherapyContentStatus.ARCHIVED)
        put(run())
    }

    @Test
    fun `progress is private even from administrators`() = api {
        put(run(modules = listOf(module(0, "STARTED", 10))))

        listOf(insertUser(), insertUser(UserType.ADMIN_EXEC)).forEach { other ->
            expect(HttpStatusCode.NotFound, HttpMethod.Get, path, other)
            expect(HttpStatusCode.NotFound, HttpMethod.Put, path, other, run(updatedAfter = 900))
            expect(HttpStatusCode.NotFound, HttpMethod.Delete, path, other)
            assertEquals("[]", expect(HttpStatusCode.OK, HttpMethod.Get, "/me/therapy-runs", other).trim())
        }

        expect(HttpStatusCode.NoContent, HttpMethod.Delete, path, user)
        expect(HttpStatusCode.NotFound, HttpMethod.Get, path, user)
    }

    @Test
    fun `history is paged from newest to oldest`() = api {
        val ids = List(3) { UUID.randomUUID() }
        ids.forEachIndexed { index, id ->
            val earlier = start.minusSeconds(index * 60L)
            expect(
                HttpStatusCode.OK, HttpMethod.Put, "/me/therapy-runs/$id", user,
                run().replace("$start", "$earlier"),
            )
        }

        val first = get("/me/therapy-runs?limit=2").jsonArray.map { it.jsonObject }
        assertEquals(ids.take(2).map { "$it" }, first.map { it.text("id") })
        val next = get("/me/therapy-runs?limit=2&startedBefore=${first.last().text("startedAt")}").jsonArray
        assertEquals(listOf("${ids[2]}"), next.map { it.jsonObject.text("id") })
    }

    @Test
    fun `wellbeing checks suggest support from a total of three`() = api {
        assertEquals("false", check(UUID.randomUUID(), 1, 1).text("supportSuggested"))
        val id = UUID.randomUUID()
        assertEquals("true", check(id, 1, 2).text("supportSuggested"))

        // Sending it again changes nothing.
        assertEquals("3", check(id, 0, 0).text("total"))
        assertEquals(2, get("/me/wellbeing-checks").jsonArray.size)

        expect(HttpStatusCode.BadRequest, HttpMethod.Put, "/me/wellbeing-checks/$id", user, checkBody(4, 0))
        expect(HttpStatusCode.NotFound, HttpMethod.Put, "/me/wellbeing-checks/$id", insertUser(), checkBody(0, 0))
    }

    @Test
    fun `deleting a user removes their progress`() = api {
        put(run(modules = listOf(module(0, "STARTED", 10))))
        check(UUID.randomUUID(), 1, 1)

        transaction(database) {
            UserTable.deleteWhere { UserTable.id eq user }

            listOf(TherapySessionRunTable, TherapyModuleProgressTable, WellbeingCheckTable).forEach { table ->
                assertEquals(0, table.selectAll().count(), table.tableName)
            }
        }
    }

    private suspend fun ApplicationTestBuilder.put(body: String): JsonObject =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Put, path, user, body)).jsonObject

    private suspend fun ApplicationTestBuilder.get(path: String) =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, path, user))

    private suspend fun ApplicationTestBuilder.check(id: UUID, interest: Int, down: Int): JsonObject =
        Json.parseToJsonElement(
            expect(HttpStatusCode.OK, HttpMethod.Put, "/me/wellbeing-checks/$id", user, checkBody(interest, down))
        ).jsonObject

    private fun checkBody(interest: Int, down: Int) =
        """{"littleInterest":$interest,"feelingDown":$down,"takenAt":"$start"}"""

    private fun run(
        status: String = "IN_PROGRESS",
        updatedAfter: Long = 0,
        modules: List<String> = emptyList(),
        extra: String? = null,
    ): String {
        val endedAt = if (status == "IN_PROGRESS") "null" else "\"${start.plusSeconds(600)}\""

        return """{"therapySessionId":"$session","status":"$status","startedAt":"$start","endedAt":$endedAt,""" +
                """"updatedAt":"${start.plusSeconds(updatedAfter)}","modules":[${modules.joinToString()}]""" +
                (extra?.let { ",$it" } ?: "") + "}"
    }

    private fun module(index: Int, status: String, activeSeconds: Int, updatedAfter: Long = 0) =
        """{"therapyModuleId":"${modules[index]}","status":"$status","activeSeconds":$activeSeconds,""" +
                """"updatedAt":"${start.plusSeconds(updatedAfter)}"}"""

    private fun JsonObject.text(key: String): String? = getValue(key).jsonPrimitive.contentOrNull

    private fun setStatus(status: TherapyContentStatus) {
        transaction(database) {
            TherapySessionTable.update({ TherapySessionTable.id eq session }) { row ->
                row[TherapySessionTable.status] = status.name
            }
        }
    }

    private fun draft(author: UUID) = TherapySession(
        authorId = UserId(author),
        title = "Grounding Through Color",
        description = "A guided breathing and drawing exercise.",
        intensity = TherapyIntensity.GENTLE,
        locale = "en-KE",
        goalTags = setOf(TherapyGoal.GROUNDING),
        modules = List(3) { index ->
            TherapyModule(
                orderIndex = index,
                title = "Step ${index + 1}",
                goal = "Support focused attention.",
                instructions = "Draw one slow line for each breath.",
                whyThisHelps = "Slow movement can support grounding.",
                modality = TherapyModality.DRAWING,
                estimatedDurationSeconds = 180,
                isSkippable = index == 2,
            )
        },
    )

    private fun <T> ResultType<T, DataError>.orFail(): T = assertIs<ResultType.Success<T>>(this).data
}
