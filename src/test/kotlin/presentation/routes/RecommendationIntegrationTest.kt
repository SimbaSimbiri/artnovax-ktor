package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.preferences.UserAvoidedContentTable
import com.simbiri.data.database.entity.preferences.UserConsentTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.repository.TherapyContentRepoImpl
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.model.therapy.TherapyContraindication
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
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/**
 * Exercises consents, content preferences, and recommendations over HTTP
 * with PostgreSQL. Requires Docker.
 */
class RecommendationIntegrationTest : ApiPostgresTest() {
    private lateinit var user: UUID
    private lateinit var author: UUID

    @Before
    fun insertUsers() {
        user = insertUser()
        author = insertUser(UserType.PSYCHOLOGIST)
    }

    @Test
    fun `nothing is consented to until the user decides`() = api {
        val initial = consents()
        assertEquals(5, initial.size)
        assertEquals(setOf<String?>("false"), initial.values.map { it.text("granted") }.toSet())
        assertEquals(setOf<String?>(null), initial.values.map { it.text("decidedAt") }.toSet())

        decide("CAMERA_EMOTION_SENSING", granted = false)
        val declined = consents().getValue("CAMERA_EMOTION_SENSING")
        assertEquals(
            Duration.ofDays(30),
            Duration.between(
                Instant.parse(declined.text("decidedAt")), Instant.parse(declined.text("mayAskAgainAt")),
            ),
        )

        decide("CAMERA_EMOTION_SENSING", granted = true)
        val granted = consents().getValue("CAMERA_EMOTION_SENSING")
        assertEquals("true", granted.text("granted"))
        assertEquals(null, granted.text("mayAskAgainAt"))
        assertEquals("false", consents().getValue("ANALYTICS").text("granted"))

        // Both decisions stay on record.
        assertEquals(2, transaction(database) { UserConsentTable.selectAll().count() })
        expect(HttpStatusCode.BadRequest, HttpMethod.Put, "/me/consents/EVERYTHING", user, """{"granted":true}""")
        expect(HttpStatusCode.BadRequest, HttpMethod.Put, "/me/consents/ANALYTICS", user, "{}")
    }

    @Test
    fun `history is only used while personalization is granted`() = api {
        val grounding = publish("grounding", TherapyGoal.GROUNDING, publishedDaysAgo = 9)
        publish("processing", TherapyGoal.EMOTIONAL_PROCESSING, publishedDaysAgo = 1)
        repeat(3) { complete(grounding, moodBefore = 2, moodAfter = 5) }

        val generic = recommend()
        assertEquals("false", generic.text("personalized"))
        assertEquals(listOf("processing", "grounding"), generic.titles())

        decide("PERSONALIZATION", granted = true)
        val personal = recommend()
        assertEquals("true", personal.text("personalized"))
        assertEquals(listOf("grounding", "processing"), personal.titles())
        assertEquals("GOAL_HELPED_BEFORE", personal.reasonsOf("grounding").first())

        decide("PERSONALIZATION", granted = false)
        assertEquals(generic, recommend())
    }

    @Test
    fun `feelings count only with consent and while they are recent`() = api {
        val focus = publish("focus", TherapyGoal.FOCUS, publishedDaysAgo = 1)
        publish("relaxation", TherapyGoal.RELAXATION, publishedDaysAgo = 9)
        publish("demanding", TherapyGoal.RELAXATION, contraindication = TherapyContraindication.HIGH_EMOTIONAL_INTENSITY)
        val feelings = ""","feelingsAfter":["STRESSED"],"tensionAfter":5"""
        complete(focus, moodBefore = 3, moodAfter = 2, start = Instant.now().minus(Duration.ofHours(1)), extra = feelings)
        assertEquals(3, recommend().titles().size)

        decide("PERSONALIZATION", granted = true)
        val personal = recommend()
        // The low mood also keeps demanding sessions away.
        assertEquals(listOf("relaxation", "focus"), personal.titles())
        assertEquals(listOf("GENTLE_FOR_NOW", "FITS_FEELINGS"), personal.reasonsOf("relaxation"))
    }

    @Test
    fun `safety applies without consent`() = api {
        publish("gentle", TherapyGoal.GROUNDING, publishedDaysAgo = 5)
        publish("intense", TherapyGoal.GROUNDING, intensity = TherapyIntensity.INTENSE)
        publish("loud", TherapyGoal.GROUNDING, contraindication = TherapyContraindication.LOUD_AUDIO)
        assertEquals(3, recommend().titles().size)
        assertEquals(setOf("gentle", "loud"), recommend("mood=1").titles().toSet())

        expect(HttpStatusCode.OK, HttpMethod.Put, PREFERENCES, user, """{"avoid":["LOUD_AUDIO"]}""")
        assertEquals(setOf("gentle", "intense"), recommend().titles().toSet())

        check(takenAt = Instant.now())
        val supported = recommend()
        assertEquals("true", supported.text("supportSuggested"))
        assertEquals(listOf("gentle"), supported.titles())
        assertEquals("GENTLE_FOR_NOW", supported.reasonsOf("gentle").first())
    }

    @Test
    fun `old wellbeing checks no longer limit content`() = api {
        publish("intense", TherapyGoal.GROUNDING, intensity = TherapyIntensity.INTENSE)
        check(takenAt = Instant.now().minus(Duration.ofDays(15)))

        assertEquals("false", recommend().text("supportSuggested"))
        assertEquals(listOf("intense"), recommend().titles())
    }

    @Test
    fun `only published content in a suitable language is recommended`() = api {
        assertEquals(emptyList(), recommend().titles())
        publish("english", TherapyGoal.GROUNDING, publishedDaysAgo = 1)
        publish("swahili", TherapyGoal.GROUNDING, locale = "sw-KE", publishedDaysAgo = 2)
        createDraft("draft", TherapyGoal.GROUNDING)

        assertEquals(listOf("english", "swahili"), recommend().titles())
        assertEquals(listOf("swahili"), recommend("locale=sw").titles())
        assertEquals(listOf("english", "swahili"), recommend("locale=fr-FR").titles())
        assertEquals(listOf("english"), recommend("limit=1").titles())
    }

    @Test
    fun `invalid requests are rejected`() = api {
        listOf("limit=0", "limit=51", "limit=many", "mood=0", "mood=6", "timeZone=Nowhere").forEach { query ->
            expect(HttpStatusCode.BadRequest, HttpMethod.Get, "$RECOMMENDATIONS?$query", user)
        }
        expect(HttpStatusCode.BadRequest, HttpMethod.Put, PREFERENCES, user, """{"avoid":["SPIDERS"]}""")
    }

    @Test
    fun `preferences are replaced and removed with the user`() = api {
        expect(HttpStatusCode.OK, HttpMethod.Put, PREFERENCES, user, """{"avoid":["LOUD_AUDIO","OTHER"]}""")
        expect(HttpStatusCode.OK, HttpMethod.Put, PREFERENCES, user, """{"avoid":["FLASHING_VISUALS"]}""")
        assertEquals(
            listOf("FLASHING_VISUALS"),
            json(expect(HttpStatusCode.OK, HttpMethod.Get, PREFERENCES, user))
                .getValue("avoid").jsonArray.map { it.jsonPrimitive.content },
        )
        decide("ANALYTICS", granted = true)

        transaction(database) {
            UserTable.deleteWhere { UserTable.id eq user }
            assertEquals(0, UserAvoidedContentTable.selectAll().count())
            assertEquals(0, UserConsentTable.selectAll().count())
        }
    }

    private suspend fun ApplicationTestBuilder.consents(): Map<String?, JsonObject> =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, "/me/consents", user))
            .jsonArray.map { it.jsonObject }.associateBy { it.text("type") }

    private suspend fun ApplicationTestBuilder.decide(type: String, granted: Boolean) {
        expect(HttpStatusCode.OK, HttpMethod.Put, "/me/consents/$type", user, """{"granted":$granted}""")
    }

    // The real clock is used, so tests rely on goals no time of day favors.
    private suspend fun ApplicationTestBuilder.recommend(query: String = ""): JsonObject =
        json(expect(HttpStatusCode.OK, HttpMethod.Get, "$RECOMMENDATIONS?$query", user))

    private suspend fun ApplicationTestBuilder.check(takenAt: Instant) {
        expect(
            HttpStatusCode.OK, HttpMethod.Put, "/me/wellbeing-checks/${UUID.randomUUID()}", user,
            """{"littleInterest":2,"feelingDown":2,"takenAt":"$takenAt"}""",
        )
    }

    private suspend fun ApplicationTestBuilder.complete(
        session: TherapySession,
        moodBefore: Int,
        moodAfter: Int,
        start: Instant = Instant.now().minus(Duration.ofDays(5)),
        extra: String = "",
    ) {
        val modules = session.modules.joinToString { module ->
            """{"therapyModuleId":"${module.id!!.value}","status":"COMPLETED","activeSeconds":60,"updatedAt":"$start"}"""
        }
        expect(
            HttpStatusCode.OK, HttpMethod.Put, "/me/therapy-runs/${UUID.randomUUID()}", user,
            """{"therapySessionId":"${session.id!!.value}","status":"COMPLETED","startedAt":"$start",""" +
                    """"endedAt":"${start.plusSeconds(600)}","updatedAt":"$start","moodBefore":$moodBefore,""" +
                    """"moodAfter":$moodAfter$extra,"modules":[$modules]}""",
        )
    }

    private fun publish(
        title: String,
        goal: TherapyGoal,
        intensity: TherapyIntensity = TherapyIntensity.GENTLE,
        contraindication: TherapyContraindication? = null,
        locale: String = "en-KE",
        publishedDaysAgo: Long = 3,
    ): TherapySession {
        val session = createDraft(title, goal, intensity, contraindication, locale)

        transaction(database) {
            TherapySessionTable.update({ TherapySessionTable.id eq session.id!!.value }) { row ->
                row[status] = TherapyContentStatus.PUBLISHED.name
                row[publishedAt] = Instant.now().minus(Duration.ofDays(publishedDaysAgo))
            }
        }

        return session
    }

    private fun createDraft(
        title: String,
        goal: TherapyGoal,
        intensity: TherapyIntensity = TherapyIntensity.GENTLE,
        contraindication: TherapyContraindication? = null,
        locale: String = "en-KE",
    ): TherapySession = runBlocking {
        val content = TherapyContentRepoImpl(database)
        val id: TherapySessionId = content.createDraft(
            TherapySession(
                authorId = UserId(author),
                title = title,
                description = "A guided exercise.",
                intensity = intensity,
                locale = locale,
                goalTags = setOf(goal),
                contraindications = setOfNotNull(contraindication),
                modules = List(3) { index ->
                    TherapyModule(
                        orderIndex = index,
                        title = "Step ${index + 1}",
                        goal = "Support focused attention.",
                        instructions = "Draw one slow line for each breath.",
                        whyThisHelps = "Slow movement can support grounding.",
                        modality = TherapyModality.DRAWING,
                        estimatedDurationSeconds = 180,
                    )
                },
            )
        ).orFail()

        content.getTherapySessionById(id).orFail()
    }

    private fun JsonObject.titles(): List<String> = getValue("recommendations").jsonArray.map {
        it.jsonObject.getValue("session").jsonObject.getValue("title").jsonPrimitive.content
    }

    private fun JsonObject.reasonsOf(title: String): List<String> =
        assertNotNull(
            getValue("recommendations").jsonArray.map { it.jsonObject }.find {
                it.getValue("session").jsonObject.text("title") == title
            }
        ).getValue("reasons").jsonArray.map { it.jsonObject.getValue("code").jsonPrimitive.content }

    private fun json(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    private fun JsonObject.text(key: String): String? = getValue(key).jsonPrimitive.contentOrNull

    private fun <T> ResultType<T, DataError>.orFail(): T = assertIs<ResultType.Success<T>>(this).data

    private companion object {
        const val RECOMMENDATIONS = "/me/recommendations"
        const val PREFERENCES = "/me/content-preferences"
    }
}
