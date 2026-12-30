package com.simbiri.presentation.routes

import com.simbiri.data.database.entity.auth.EmailVerificationCodeTable
import com.simbiri.data.database.entity.auth.PasswordResetCodeTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.domain.email.EmailMessage
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Requires Docker.
 */
class EmailVerificationIntegrationTest : ApiPostgresTest() {

    @Test
    fun `registration sends a code that confirms the address`() = api {
        val user = register()
        val message = nextEmail()
        assertEquals(EMAIL, message.to)
        assertEquals("false", verified(user))

        confirm(HttpStatusCode.BadRequest, user, "not the code")
        assertEquals("false", verified(user))
        confirm(HttpStatusCode.NoContent, user, codeIn(message))
        assertEquals("true", verified(user))

        expect(HttpStatusCode.Conflict, HttpMethod.Post, VERIFICATION, user)
        confirm(HttpStatusCode.BadRequest, user, codeIn(message))
        assertNull(sentEmails.tryReceive().getOrNull())
    }

    @Test
    fun `failed registrations send nothing`() = api {
        register()
        nextEmail()

        expect(HttpStatusCode.Conflict, HttpMethod.Post, "/auth/register", null, registration())
        expect(HttpStatusCode.BadRequest, HttpMethod.Post, "/auth/register", null, registration(password = "short"))

        assertNull(sentEmails.tryReceive().getOrNull())
    }

    @Test
    fun `a new code can be requested after a minute and replaces the old one`() = api {
        val user = register()
        val first = codeIn(nextEmail())
        expect(HttpStatusCode.Conflict, HttpMethod.Post, VERIFICATION, user)

        transaction(database) {
            EmailVerificationCodeTable.update { row -> row[requestedAt] = Instant.now() - Duration.ofMinutes(2) }
        }
        expect(HttpStatusCode.Accepted, HttpMethod.Post, VERIFICATION, user)
        val second = codeIn(nextEmail())

        if (first != second) confirm(HttpStatusCode.BadRequest, user, first)
        confirm(HttpStatusCode.NoContent, user, second)
    }

    @Test
    fun `codes only work for their purpose and their user`() = api {
        val user = register()
        val verificationCode = codeIn(nextEmail())
        expect(HttpStatusCode.Accepted, HttpMethod.Post, "/auth/password-reset", null, """{"emailAddress":"$EMAIL"}""")
        val resetCode = codeIn(nextEmail())

        if (verificationCode != resetCode) {
            confirm(HttpStatusCode.BadRequest, user, resetCode)
            expect(
                HttpStatusCode.BadRequest, HttpMethod.Post, "/auth/password-reset/confirm", null,
                """{"emailAddress":"$EMAIL","code":"$verificationCode","newPassword":"$PASSWORD"}""",
            )
        }
        confirm(HttpStatusCode.BadRequest, insertUser(), verificationCode)
        confirm(HttpStatusCode.NoContent, user, verificationCode)
    }

    @Test
    fun `only people aged 18 to 30 can register, but profiles stay editable`() = api {
        listOf(17L, 31L).forEach { age ->
            expect(HttpStatusCode.BadRequest, HttpMethod.Post, "/auth/register", null, registration(age = age))
        }
        val user = register()
        expect(
            HttpStatusCode.OK, HttpMethod.Put, "/me", user,
            """{"firstName":"New","lastName":"Name","birthDate":"1990-01-01"}""",
        )
    }

    @Test
    fun `profile edits keep the verification and deletion removes codes`() = api {
        val user = register()
        confirm(HttpStatusCode.NoContent, user, codeIn(nextEmail()))
        val verifiedAt = verifiedAt(user)

        expect(
            HttpStatusCode.OK, HttpMethod.Put, "/me", user,
            """{"firstName":"New","lastName":"Name","birthDate":"1990-01-01"}""",
        )
        assertEquals(assertNotNull(verifiedAt), verifiedAt(user))

        expect(HttpStatusCode.Accepted, HttpMethod.Post, "/auth/password-reset", null, """{"emailAddress":"$EMAIL"}""")
        nextEmail()
        expect(HttpStatusCode.NoContent, HttpMethod.Post, "/me/deletion", user, """{"currentPassword":"$PASSWORD"}""")
        transaction(database) {
            assertEquals(0, EmailVerificationCodeTable.selectAll().count())
            assertEquals(0, PasswordResetCodeTable.selectAll().count())
        }
    }

    private suspend fun ApplicationTestBuilder.register(): UUID {
        val body = expect(HttpStatusCode.Created, HttpMethod.Post, "/auth/register", null, registration())

        return UUID.fromString(Json.parseToJsonElement(body).jsonObject.getValue("userId").jsonPrimitive.content)
    }

    private fun registration(password: String = PASSWORD, age: Long = 25) =
        """{"accountName":"new_person","emailAddress":"$EMAIL","password":"$password",""" +
                """"firstName":"New","lastName":"Person","birthDate":"${LocalDate.now().minusYears(age)}"}"""

    private suspend fun ApplicationTestBuilder.confirm(status: HttpStatusCode, user: UUID, code: String) {
        expect(status, HttpMethod.Post, "$VERIFICATION/confirm", user, """{"code":"$code"}""")
    }

    private suspend fun ApplicationTestBuilder.verified(user: UUID): String =
        Json.parseToJsonElement(expect(HttpStatusCode.OK, HttpMethod.Get, "/me", user))
            .jsonObject.getValue("emailVerified").jsonPrimitive.content

    private fun verifiedAt(user: UUID): Instant? = transaction(database) {
        UserTable.selectAll().where { UserTable.id eq user }.single()[UserTable.emailVerifiedAt]
    }

    private suspend fun nextEmail(): EmailMessage = withTimeout(10_000) { sentEmails.receive() }

    private fun codeIn(message: EmailMessage): String =
        assertNotNull(Regex("\\b\\d{8}\\b").find(message.text)).value

    private companion object {
        const val EMAIL = "new.person@example.com"
        const val PASSWORD = "a long enough password"
        const val VERIFICATION = "/me/email-verification"
    }
}
