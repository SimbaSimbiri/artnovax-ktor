package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.auth.StaffInvitationTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.model.user.UserType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Requires Docker.
 */
class StaffInvitationIntegrationTest : ApiPostgresTest() {

    @Test
    fun `an invited psychologist over 30 registers with the role and a confirmed address`() = api {
        val admin = insertUser(UserType.ADMIN_EXEC)
        val code = invite(admin)

        register(HttpStatusCode.Created, code, age = 55, email = "New.Person@example.org")

        transaction(database) {
            val user = UserTable.selectAll().where { UserTable.accountName eq "new_person" }.single()
            assertEquals(UserType.PSYCHOLOGIST.code, user[UserTable.userType])
            assertNotNull(user[UserTable.emailVerifiedAt])
            assertEquals(0, StaffInvitationTable.selectAll().count())
        }
        // No second code, because the first one confirmed the address.
        assertNull(sentEmails.tryReceive().getOrNull())
        register(HttpStatusCode.BadRequest, code, name = "second", email = "other@example.org")
    }

    @Test
    fun `staff also need to be 18 and a mistake does not use up the code`() = api {
        val code = invite(insertUser(UserType.DEV))

        register(HttpStatusCode.BadRequest, code, age = 17)
        register(HttpStatusCode.BadRequest, code, password = "short")
        register(HttpStatusCode.Created, code)
    }

    @Test
    fun `codes only work for their address and guesses are limited`() = api {
        val code = invite(insertUser(UserType.ADMIN_EXEC))
        val wrong = if (code == "00000000") "00000001" else "00000000"

        register(HttpStatusCode.BadRequest, code, email = "other@example.org")
        repeat(10) { register(HttpStatusCode.BadRequest, wrong) }
        register(HttpStatusCode.BadRequest, code)
        assertEquals(1, transaction(database) { UserTable.selectAll().count() })
    }

    @Test
    fun `expired, replaced and withdrawn codes do not work`() = api {
        val admin = insertUser(UserType.ADMIN_EXEC)
        val first = invite(admin)
        val second = invite(admin)
        if (first != second) register(HttpStatusCode.BadRequest, first)

        val listed = invitations(admin).single().jsonObject
        assertEquals("PSYCHOLOGIST", listed.getValue("userType").jsonPrimitive.content)
        val path = "$INVITATIONS/${listed.getValue("id").jsonPrimitive.content}"
        expect(HttpStatusCode.NoContent, HttpMethod.Delete, path, admin)
        expect(HttpStatusCode.NotFound, HttpMethod.Delete, path, admin)
        register(HttpStatusCode.BadRequest, second)

        val third = invite(admin)
        transaction(database) { StaffInvitationTable.update { row -> row[expiresAt] = Instant.now().minusSeconds(1) } }
        register(HttpStatusCode.BadRequest, third)
        assertEquals(0, invitations(admin).size)
        assertEquals(0, transaction(database) { StaffInvitationTable.selectAll().count() })
    }

    @Test
    fun `only administrators invite, and only new staff`() = api {
        listOf(UserType.REGULAR, UserType.PSYCHOLOGIST, UserType.POST_MODERATOR).forEach { type ->
            val user = insertUser(type)
            expect(HttpStatusCode.Forbidden, HttpMethod.Post, INVITATIONS, user, invitation())
            expect(HttpStatusCode.Forbidden, HttpMethod.Get, INVITATIONS, user)
            expect(HttpStatusCode.Forbidden, HttpMethod.Delete, "$INVITATIONS/${UUID.randomUUID()}", user)
        }
        expect(HttpStatusCode.Unauthorized, HttpMethod.Post, INVITATIONS, null, invitation())

        val admin = insertUser(UserType.ADMIN_EXEC)
        expect(HttpStatusCode.BadRequest, HttpMethod.Post, INVITATIONS, admin, invitation(type = 0))
        expect(HttpStatusCode.BadRequest, HttpMethod.Post, INVITATIONS, admin, invitation(type = 9))
        expect(HttpStatusCode.BadRequest, HttpMethod.Post, INVITATIONS, admin, invitation(email = "nobody"))
        expect(HttpStatusCode.Conflict, HttpMethod.Post, INVITATIONS, admin, invitation(email = "$admin@EXAMPLE.com"))
        assertNull(sentEmails.tryReceive().getOrNull())
    }

    @Test
    fun `regular users cannot give themselves a role`() = api {
        register(HttpStatusCode.BadRequest, code = "12345678")
        register(HttpStatusCode.Created, code = null, age = 25)

        transaction(database) {
            assertEquals(UserType.REGULAR.code, UserTable.selectAll().single()[UserTable.userType])
            assertNull(UserTable.selectAll().single()[UserTable.emailVerifiedAt])
        }
    }

    private suspend fun ApplicationTestBuilder.invite(admin: UUID): String {
        expect(HttpStatusCode.Created, HttpMethod.Post, INVITATIONS, admin, invitation())
        val message = assertNotNull(sentEmails.tryReceive().getOrNull())
        assertEquals(EMAIL, message.to)
        assertContains(message.text, "a psychologist")

        val code = assertNotNull(Regex("(?m)^\\d{8}$").find(message.text)).value
        val stored = transaction(database) { StaffInvitationTable.selectAll().single()[StaffInvitationTable.codeHash] }
        assertNotEquals(code, stored)
        return code
    }

    private suspend fun ApplicationTestBuilder.invitations(admin: UUID) =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, INVITATIONS, admin)).jsonArray

    private fun invitation(email: String = " New.Person@Example.org ", type: Int = UserType.PSYCHOLOGIST.code) =
        """{"emailAddress":"$email","userType":$type}"""

    private suspend fun ApplicationTestBuilder.register(
        status: HttpStatusCode,
        code: String?,
        name: String = "new_person",
        email: String = EMAIL,
        age: Long = 45,
        password: String = "a long enough password",
    ) {
        val invitation = code?.let { ""","invitationCode":"$it"""" }.orEmpty()

        expect(
            status, HttpMethod.Post, "/auth/register", null,
            """{"accountName":"$name","emailAddress":"$email","password":"$password","firstName":"New",""" +
                    """"lastName":"Person","birthDate":"${LocalDate.now().minusYears(age)}"$invitation}""",
        )
    }

    private companion object {
        const val INVITATIONS = "/management/invitations"
        const val EMAIL = "new.person@example.org"
    }
}
