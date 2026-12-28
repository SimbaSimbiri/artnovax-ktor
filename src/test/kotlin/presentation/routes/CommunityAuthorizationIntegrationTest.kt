package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.community.CommunityMemberTable
import com.simbiri.data.database.entity.community.CommunityTable
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.Before
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Exercises community authorization over HTTP with real PostgreSQL
 * repositories. Requires Docker for Testcontainers.
 */
class CommunityAuthorizationIntegrationTest : ApiPostgresTest() {

    private lateinit var owner: UUID
    private lateinit var member: UUID
    private lateinit var outsider: UUID
    private lateinit var admin: UUID

    @Before
    fun insertUsers() {
        owner = insertUser()
        member = insertUser()
        outsider = insertUser()
        admin = insertUser(UserType.ADMIN_EXEC)
    }

    @Test
    fun `creator becomes owner and cannot approve the community`() = api {
        expect(HttpStatusCode.Created, HttpMethod.Post, "/communities", owner, body(approved = true))

        assertEquals(owner, community()[CommunityTable.ownerId])
        assertEquals(false, community()[CommunityTable.approved])
        assertEquals(mapOf(owner to "OWNER"), roles())
    }

    @Test
    fun `creating for someone else is limited to administrators`() = api {
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, "/communities", outsider, body(ownerId = owner))
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, "/communities/bulk", outsider, "[${body(ownerId = owner)}]")
        expect(HttpStatusCode.Created, HttpMethod.Post, "/communities/bulk", admin, "[${body(ownerId = owner)}]")

        assertEquals(owner, community()[CommunityTable.ownerId])
    }

    @Test
    fun `creating and joining need a verified email`() = api {
        val unverified = insertUser(isEmailVerified = false)
        val open = createCommunity()

        listOf(
            Triple(HttpMethod.Post, "/communities", body()),
            Triple(HttpMethod.Post, "/communities/bulk", "[${body()}]"),
            Triple(HttpMethod.Post, "$open/join-requests", null),
            Triple(HttpMethod.Post, "$open/members", """{"userId":"$unverified","commParticipantRole":"MEMBER"}"""),
        ).forEach { (method, path, json) ->
            assertTrue("EMAIL_NOT_VERIFIED" in expect(HttpStatusCode.Forbidden, method, path, unverified, json), path)
        }

        expect(HttpStatusCode.OK, HttpMethod.Get, open, unverified)
        expect(HttpStatusCode.OK, HttpMethod.Get, "/me/recommendations", unverified)
        expect(HttpStatusCode.OK, HttpMethod.Get, "/me/journey", unverified)
    }

    @Test
    fun `outsiders can read but not change a community`() = api {
        val path = createCommunity()

        expect(HttpStatusCode.OK, HttpMethod.Get, path, actor = null)
        expect(HttpStatusCode.OK, HttpMethod.Get, "/communities", actor = null)
        expect(HttpStatusCode.OK, HttpMethod.Get, "$path/members", actor = null)

        expect(HttpStatusCode.Forbidden, HttpMethod.Put, path, outsider, body(ownerId = outsider))
        expect(HttpStatusCode.Forbidden, HttpMethod.Delete, path, outsider)
        expect(HttpStatusCode.Forbidden, HttpMethod.Delete, "$path/members/$owner", outsider)

        assertEquals(owner, community()[CommunityTable.ownerId])
    }

    @Test
    fun `only administrators change approval and owner updates preserve it`() = api {
        val path = createCommunity()

        expect(HttpStatusCode.OK, HttpMethod.Put, path, owner, body(approved = true))
        assertEquals(false, community()[CommunityTable.approved])

        expect(HttpStatusCode.OK, HttpMethod.Put, path, admin, body(approved = true))
        assertEquals(true, community()[CommunityTable.approved])
        assertEquals(owner, community()[CommunityTable.ownerId])

        expect(HttpStatusCode.OK, HttpMethod.Put, path, owner, body(name = "Renamed", approved = false))
        assertEquals("Renamed", community()[CommunityTable.name])
        assertEquals(true, community()[CommunityTable.approved])
    }

    @Test
    fun `transferring ownership also transfers control`() = api {
        val path = createCommunity()

        expect(HttpStatusCode.OK, HttpMethod.Put, path, owner, body(ownerId = member))
        assertEquals(mapOf(owner to "MEMBER", member to "OWNER"), roles())

        expect(HttpStatusCode.Forbidden, HttpMethod.Delete, path, owner)
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, path, member)
    }

    @Test
    fun `membership changes follow community roles`() = api {
        val path = createCommunity()
        val members = "$path/members"

        // An open community accepts self-joining, but only as an ordinary member.
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, members, member, member(member, "MODERATOR"))
        expect(HttpStatusCode.Created, HttpMethod.Post, members, member, member(member, "MEMBER"))
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, "$members/bulk", member, "[${member(outsider, "MEMBER")}]")

        // Members cannot promote themselves; owners can promote them.
        val promotion = """{"commParticipantRole":"MODERATOR"}"""
        expect(HttpStatusCode.Forbidden, HttpMethod.Put, "$members/$member", member, promotion)
        expect(HttpStatusCode.OK, HttpMethod.Put, "$members/$member", owner, promotion)

        // Moderators manage ordinary members but not the owner.
        expect(HttpStatusCode.Created, HttpMethod.Post, "$members/bulk", member, "[${member(outsider, "MEMBER")}]")
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, "$members/$outsider", member)
        expect(HttpStatusCode.Forbidden, HttpMethod.Delete, "$members/$owner", member)

        // Anyone may leave, except the recorded owner.
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, "$members/$member", member)
        expect(HttpStatusCode.Conflict, HttpMethod.Delete, "$members/$owner", owner)

        assertEquals(mapOf(owner to "OWNER"), roles())
    }

    @Test
    fun `approval community rejects self joining`() = api {
        val path = createCommunity(joinPermission = 1)

        expect(HttpStatusCode.Forbidden, HttpMethod.Post, "$path/members", member, member(member, "MEMBER"))
        expect(HttpStatusCode.Created, HttpMethod.Post, "$path/members", owner, member(member, "MEMBER"))
    }

    @Test
    fun `join requests are approved by owners and moderators`() = api {
        val path = createCommunity(joinPermission = 1)
        val requests = "$path/join-requests"

        expect(HttpStatusCode.Unauthorized, HttpMethod.Post, requests, actor = null)
        expect(HttpStatusCode.Created, HttpMethod.Post, requests, member)
        expect(HttpStatusCode.Conflict, HttpMethod.Post, requests, member)
        expect(HttpStatusCode.Conflict, HttpMethod.Post, requests, owner)

        // Applicants can neither see the queue nor approve themselves.
        expect(HttpStatusCode.Forbidden, HttpMethod.Get, requests, member)
        expect(HttpStatusCode.Forbidden, HttpMethod.Post, "$requests/$member/approve", member)
        assertTrue("$member" in expect(HttpStatusCode.OK, HttpMethod.Get, requests, owner))

        expect(HttpStatusCode.NoContent, HttpMethod.Post, "$requests/$member/approve", owner)
        expect(HttpStatusCode.NotFound, HttpMethod.Post, "$requests/$member/approve", owner)
        assertEquals(mapOf(owner to "OWNER", member to "MEMBER"), roles())
        assertEquals(2, community()[CommunityTable.memberCount])

        expect(HttpStatusCode.OK, HttpMethod.Put, "$path/members/$member", owner, """{"commParticipantRole":"MODERATOR"}""")
        expect(HttpStatusCode.Created, HttpMethod.Post, requests, outsider)
        expect(HttpStatusCode.NoContent, HttpMethod.Post, "$requests/$outsider/approve", member)
    }

    @Test
    fun `join requests can be rejected withdrawn or settled by adding the member`() = api {
        val path = createCommunity(joinPermission = 1)
        val requests = "$path/join-requests"

        expect(HttpStatusCode.Created, HttpMethod.Post, requests, member)
        expect(HttpStatusCode.Forbidden, HttpMethod.Delete, "$requests/$member", outsider)
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, "$requests/$member", member)

        expect(HttpStatusCode.Created, HttpMethod.Post, requests, member)
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, "$requests/$member", owner)
        assertEquals(mapOf(owner to "OWNER"), roles())

        expect(HttpStatusCode.Created, HttpMethod.Post, requests, member)
        expect(HttpStatusCode.Created, HttpMethod.Post, "$path/members", owner, member(member, "MEMBER"))
        assertFalse("$member" in expect(HttpStatusCode.OK, HttpMethod.Get, requests, owner))

        expect(HttpStatusCode.Created, HttpMethod.Post, requests, outsider)
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, path, owner)
    }

    @Test
    fun `open communities do not accept join requests`() = api {
        val path = createCommunity()

        expect(HttpStatusCode.Conflict, HttpMethod.Post, "$path/join-requests", member)
    }

    private suspend fun ApplicationTestBuilder.createCommunity(
        joinPermission: Int = 0,
    ): String {
        expect(HttpStatusCode.Created, HttpMethod.Post, "/communities", owner, body(joinPermission = joinPermission))
        return "/communities/${community()[CommunityTable.id].value}"
    }

    private fun body(
        name: String = "Quiet Sketchers",
        ownerId: UUID? = null,
        approved: Boolean? = null,
        joinPermission: Int = 0,
    ): String = listOfNotNull(
        """"name":"$name"""",
        """"description":"A calm drawing group."""",
        """"tagline":"Draw slowly"""",
        """"joinPermission":$joinPermission""",
        ownerId?.let { """"ownerId":"$it"""" },
        approved?.let { """"approved":$it""" },
    ).joinToString(prefix = "{", postfix = "}")

    private fun member(
        userId: UUID,
        role: String,
    ): String = """{"userId":"$userId","commParticipantRole":"$role"}"""

    private fun community(): ResultRow = transaction(database) {
        CommunityTable.selectAll().single()
    }

    private fun roles(): Map<UUID, String> = transaction(database) {
        CommunityMemberTable.selectAll().associate { row ->
            row[CommunityMemberTable.userId] to row[CommunityMemberTable.commParticipantRole]
        }
    }
}
