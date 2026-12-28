package com.simbiri.presentation.routes

import com.simbiri.data.database.utils.seedSocialPlatforms
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.Before
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Covers Substack and website links from request to response. Requires Docker.
 */
class SocialLinksIntegrationTest : ApiPostgresTest() {

    @Before
    fun seedPlatforms() {
        transaction(database) { seedSocialPlatforms() }
    }

    @Test
    fun `signed-in users see links only while the user shows them`() = api {
        val psychologist = insertUser(UserType.PSYCHOLOGIST)
        val viewer = insertUser()
        val path = "/users/$psychologist"

        expect(HttpStatusCode.OK, HttpMethod.Put, "/me", psychologist, profile("[$SUBSTACK,$WEBSITE]"))
        assertEquals(PROFILE_LINKS, links(get(path, viewer)))
        assertEquals(emptySet(), links(get(path, actor = null)))
        assertFalse("substack" in get("/users", actor = null))

        expect(HttpStatusCode.OK, HttpMethod.Put, "/me", psychologist, profile("[$SUBSTACK,$WEBSITE]", show = false))
        assertEquals(emptySet(), links(get(path, viewer)))
        assertEquals(PROFILE_LINKS, links(get("/me", psychologist)))

        // Omitting the setting keeps it.
        expect(HttpStatusCode.OK, HttpMethod.Put, "/me", psychologist, profile("[$SUBSTACK,$WEBSITE]"))
        assertEquals(emptySet(), links(get(path, viewer)))
    }

    @Test
    fun `invalid links are rejected`() = api {
        val psychologist = insertUser(UserType.PSYCHOLOGIST)

        expect(HttpStatusCode.BadRequest, HttpMethod.Put, "/me", psychologist, profile("[$UNSAFE_WEBSITE]"))
        expect(
            HttpStatusCode.BadRequest, HttpMethod.Post, "/communities", psychologist,
            community(""","socialLinks":[$UNSAFE_WEBSITE]"""),
        )
    }

    @Test
    fun `community owners decide whether signed-in users see links`() = api {
        val owner = insertUser()
        val viewer = insertUser()
        val admin = insertUser(UserType.ADMIN_EXEC)

        expect(
            HttpStatusCode.Created, HttpMethod.Post, "/communities", owner,
            community(""","socialLinks":[$WEBSITE]"""),
        )
        val path = "/communities/" + Json.parseToJsonElement(get("/communities", actor = null))
            .jsonArray.single().jsonObject.getValue("id").jsonPrimitive.content
        assertEquals(COMMUNITY_LINKS, links(get(path, viewer)))
        assertEquals(emptySet(), links(get(path, actor = null)))
        assertFalse("janedoe" in get("/communities", actor = null))

        expect(HttpStatusCode.OK, HttpMethod.Put, path, owner, community(""","showSocialLinks":false"""))
        assertEquals(emptySet(), links(get(path, viewer)))
        assertEquals(COMMUNITY_LINKS, links(get(path, owner)))

        // An administrator's edit neither removes nor reveals hidden links.
        expect(HttpStatusCode.OK, HttpMethod.Put, path, admin, community(""","approved":true"""))
        assertEquals(emptySet(), links(get(path, viewer)))
        assertEquals(COMMUNITY_LINKS, links(get(path, owner)))
    }

    @Test
    fun `public pages reject invalid tokens so clients know to refresh`() = api {
        listOf("/users", "/communities").forEach { path ->
            val response = client.get(path) { bearerAuth("not-a-valid-token") }

            assertEquals(HttpStatusCode.Unauthorized, response.status, path)
        }
    }

    private suspend fun ApplicationTestBuilder.get(path: String, actor: UUID?): String =
        expect(HttpStatusCode.OK, HttpMethod.Get, path, actor)

    private fun links(body: String): Set<String> =
        Json.parseToJsonElement(body).jsonObject.getValue("socialLinks").jsonArray
            .map { it.jsonObject.getValue("completeUrl").jsonPrimitive.content }
            .toSet()

    private fun profile(socialLinks: String, show: Boolean? = null): String =
        """{"firstName":"Jane","lastName":"Doe","birthDate":"1990-01-01","isPrivate":false,""" +
                """"socialLinks":$socialLinks,"showSocialLinks":$show}"""

    private fun community(extraFields: String): String =
        """{"name":"Art","description":"Art group","tagline":"Art","joinPermission":0$extraFields}"""

    private companion object {
        val PROFILE_LINKS = setOf("https://art-research.substack.com", "https://janedoe.com/research")
        val COMMUNITY_LINKS = setOf("https://janedoe.com/research")
        const val SUBSTACK = """{"platformId":6,"username":"art-research"}"""
        const val WEBSITE = """{"platformId":7,"username":"https://janedoe.com/research"}"""
        const val UNSAFE_WEBSITE = """{"platformId":7,"username":"javascript:alert(1)"}"""
    }
}
