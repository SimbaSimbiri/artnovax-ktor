package com.simbiri.presentation.routes

import com.simbiri.data.repository.TherapyAssetRepoImpl
import com.simbiri.data.repository.TherapyContentRepoImpl
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.BreathingGuide
import com.simbiri.domain.model.therapy.BreathingShape
import com.simbiri.domain.model.therapy.TherapyAsset
import com.simbiri.domain.model.therapy.TherapyAssetRole
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.model.therapy.TherapyGoal
import com.simbiri.domain.model.therapy.TherapyIntensity
import com.simbiri.domain.model.therapy.TherapyMediaType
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class TherapyVersioningIntegrationTest : ApiPostgresTest() {
    private val contentRepository by lazy { TherapyContentRepoImpl(database) }
    private val assetRepository by lazy { TherapyAssetRepoImpl(database) }

    @Test
    fun `published content is revised through a new version`() = api {
        val author = insertUser(UserType.PSYCHOLOGIST)
        val otherAuthor = insertUser(UserType.PSYCHOLOGIST)
        val publisher = insertUser(UserType.ADMIN_EXEC)
        val first = createDraft(author)

        expect(HttpStatusCode.Conflict, HttpMethod.Post, versions(first), author)
        publish(first, author, publisher)

        expect(HttpStatusCode.Forbidden, HttpMethod.Post, versions(first), otherAuthor)
        val second = createdId(expect(HttpStatusCode.Created, HttpMethod.Post, versions(first), author))
        expect(HttpStatusCode.Conflict, HttpMethod.Post, versions(first), author)

        val original = load(first)
        val draft = load(second)
        assertEquals(2, draft.version)
        assertEquals(original.seriesId, draft.seriesId)
        assertEquals(TherapyContentStatus.DRAFT, draft.status)
        assertEquals(original.modules.map { it.title }, draft.modules.map { it.title })
        assertNotEquals(original.modules.first().id, draft.modules.first().id)
        assertEquals(COVER_KEY, draft.coverAsset?.storageKey)
        assertEquals(listOf(VIDEO, null, null), draft.modules.map { it.videoUrl })
        assertEquals(listOf(null, BREATHING, null), draft.modules.map { it.breathing })

        // The original remains available until its replacement is published.
        expect(HttpStatusCode.OK, HttpMethod.Get, "/therapy-sessions/${first.value}", actor = null)
        publish(second, author, publisher)
        expect(HttpStatusCode.NotFound, HttpMethod.Get, "/therapy-sessions/${first.value}", actor = null)
        val shown = expect(HttpStatusCode.OK, HttpMethod.Get, "/therapy-sessions/${second.value}", actor = null)
        assertContains(shown, VIDEO)
        assertContains(Regex("\\s").replace(shown, ""), "\"shape\":\"SQUARE\",\"inhaleSeconds\":4")
        assertEquals(TherapyContentStatus.ARCHIVED, load(first).status)
    }

    @Test
    fun `the breathing guide of a step is changed, and holding needs a warning`() = api {
        val author = insertUser(UserType.PSYCHOLOGIST)
        val session = createDraft(author, cautions = emptySet())
        val submit = "/management/therapy-sessions/${session.value}/lifecycle/submit-for-review"
        val step = load(session).modules[1]
        val path = "/management/therapy-sessions/${session.value}/modules/${step.id?.value}"
        fun body(hold: Int) = """{"title":"Breathe","goal":"Slow down.","instructions":"Follow the flower.",
            "whyThisHelps":"It can calm the body.","modality":"BREATHING","estimatedDurationSeconds":60,
            "breathing":{"shape":"FLOWER","inhaleSeconds":4,"holdSeconds":$hold,"exhaleSeconds":8}}"""

        assertContains(expect(HttpStatusCode.BadRequest, HttpMethod.Post, submit, author), "BREATH_HOLDING")
        expect(HttpStatusCode.BadRequest, HttpMethod.Put, path, author, body(hold = 30))
        expect(HttpStatusCode.NoContent, HttpMethod.Put, path, author, body(hold = 0))
        assertEquals(BreathingGuide(BreathingShape.FLOWER, 4, 0, 8, 0), load(session).modules[1].breathing)
        expect(HttpStatusCode.NoContent, HttpMethod.Post, submit, author)
    }

    @Test
    fun `replacing a shared file keeps it for the other version`() = api {
        val author = insertUser(UserType.PSYCHOLOGIST)
        val first = createDraft(author)
        publish(first, author, insertUser(UserType.ADMIN_EXEC))
        val second = createdId(expect(HttpStatusCode.Created, HttpMethod.Post, versions(first), author))

        assertEquals(emptySet(), replaceCover(second, "second-cover"))
        assertEquals(setOf("second-cover"), replaceCover(second, "third-cover"))
        assertEquals(COVER_KEY, load(first).coverAsset?.storageKey)
    }

    private suspend fun replaceCover(
        sessionId: TherapySessionId,
        storageKey: String,
    ): Set<String> = assetRepository
        .replaceAsset(sessionId, therapyModuleId = null, asset = cover(storageKey))
        .orFail()
        .replacedStorageKeys

    private suspend fun ApplicationTestBuilder.publish(
        sessionId: TherapySessionId,
        author: UUID,
        publisher: UUID,
    ) {
        val lifecycle = "/management/therapy-sessions/${sessionId.value}/lifecycle"
        expect(HttpStatusCode.NoContent, HttpMethod.Post, "$lifecycle/submit-for-review", author)
        expect(HttpStatusCode.NoContent, HttpMethod.Post, "$lifecycle/publish", publisher)
    }

    private suspend fun createDraft(
        author: UUID,
        cautions: Set<TherapyContraindication> = setOf(TherapyContraindication.BREATH_HOLDING),
    ): TherapySessionId = contentRepository.createDraft(
        TherapySession(
            authorId = UserId(author),
            title = "Grounding Through Color",
            description = "A guided breathing and drawing exercise.",
            intensity = TherapyIntensity.GENTLE,
            locale = "en-KE",
            goalTags = setOf(TherapyGoal.GROUNDING),
            contraindications = cautions,
            coverAsset = cover(COVER_KEY),
            modules = List(3) { index ->
                TherapyModule(
                    orderIndex = index,
                    title = "Step ${index + 1}",
                    goal = "Support focused attention.",
                    instructions = "Draw one slow line for each breath.",
                    whyThisHelps = "Slow movement can support grounding.",
                    modality = if (index == 1) TherapyModality.BREATHING else TherapyModality.DRAWING,
                    estimatedDurationSeconds = 180,
                    videoUrl = VIDEO.takeIf { index == 0 },
                    breathing = BREATHING.takeIf { index == 1 },
                )
            },
        )
    ).orFail()

    private suspend fun load(
        sessionId: TherapySessionId,
    ): TherapySession = contentRepository.getTherapySessionById(sessionId).orFail()

    private fun cover(
        storageKey: String,
    ) = TherapyAsset(
        role = TherapyAssetRole.SESSION_COVER,
        mediaType = TherapyMediaType.IMAGE,
        storageKey = storageKey,
        mimeType = "image/png",
        sizeBytes = 1_024,
        sha256 = "a".repeat(64),
        altText = "Blue brush strokes.",
    )

    private fun versions(
        sessionId: TherapySessionId,
    ) = "/management/therapy-sessions/${sessionId.value}/versions"

    private fun createdId(
        body: String,
    ) = TherapySessionId(
        UUID.fromString(Json.parseToJsonElement(body).jsonObject.getValue("therapySessionId").jsonPrimitive.content)
    )

    private fun <T> ResultType<T, DataError>.orFail(): T = assertIs<ResultType.Success<T>>(this).data

    private companion object {
        val BREATHING = BreathingGuide(BreathingShape.SQUARE, 4, 4, 4, 4)
        const val COVER_KEY = "first-cover"
        const val VIDEO = "https://www.youtube.com/watch?v=pY0Ldqwmz_Q"
    }
}
