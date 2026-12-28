package com.simbiri.presentation.routes

import com.simbiri.application.auth.EmailCodes
import com.simbiri.application.auth.RequestPasswordResetUseCase
import com.simbiri.data.database.entity.auth.PasswordResetCodeTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.repository.AuthenticationCredentialRepoImpl
import com.simbiri.data.repository.EmailCodeRepoImpl
import com.simbiri.data.repository.UserRepoImpl
import com.simbiri.data.security.Argon2PasswordHasher
import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.model.auth.AuthenticationCredential
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.jetbrains.exposed.sql.update
import org.junit.Before
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Requires Docker.
 */
class PasswordResetIntegrationTest : ApiPostgresTest() {
    private val hasher = Argon2PasswordHasher()
    private val credentials by lazy { AuthenticationCredentialRepoImpl(database, Clock.systemUTC()) }

    private lateinit var user: UUID
    private val email get() = "$user@example.com"

    @Before
    fun insertAccount() {
        user = insertUser(isEmailVerified = false)
        runBlocking {
            credentials.createCredential(
                AuthenticationCredential(
                    userId = UserId(user),
                    passwordHash = hasher.hash(OLD_PASSWORD.toCharArray()),
                    passwordAlgorithm = hasher.algorithm,
                    passwordUpdatedAt = Instant.now(),
                )
            ).orFail()
        }
    }

    @Test
    fun `an emailed code sets a new password once`() = api {
        expect(HttpStatusCode.Accepted, HttpMethod.Post, REQUEST, null, """{"emailAddress":" ${email.uppercase()} "}""")
        val message = nextEmail()
        assertEquals(email, message.to)
        val code = codeIn(message)
        assertFalse(code in message.subject)

        confirm(HttpStatusCode.NoContent, code)

        assertTrue(passwordIs(NEW_PASSWORD))
        assertEquals(2, credential().sessionVersion)
        assertContains(expect(HttpStatusCode.OK, HttpMethod.Get, "/me", user), "\"emailVerified\": true")
        assertContains(nextEmail().subject, "changed")
        confirm(HttpStatusCode.BadRequest, code, "another long password")
        assertTrue(passwordIs(NEW_PASSWORD))
    }

    @Test
    fun `a reset ends a temporary lock`() = api {
        repeat(20) {
            val current = credential()
            credentials.recordFailedLoginAttempt(UserId(user), current.passwordHash, current.sessionVersion, Instant.now())
        }
        assertNotNull(credential().lockedUntil)

        confirm(HttpStatusCode.NoContent, requestCode())

        assertNull(credential().lockedUntil)
    }

    @Test
    fun `guessing stops after five attempts even in parallel`() = api {
        val code = requestCode()
        val wrong = if (code == "00000000") "11111111" else "00000000"

        kotlinx.coroutines.coroutineScope {
            List(8) { async { confirm(HttpStatusCode.BadRequest, wrong) } }.awaitAll()
        }

        assertEquals(5, storedAttempts())
        confirm(HttpStatusCode.BadRequest, code)
        assertTrue(passwordIs(OLD_PASSWORD))
    }

    @Test
    fun `weak passwords do not use up attempts`() = api {
        val code = requestCode()

        confirm(HttpStatusCode.BadRequest, code, "short")

        assertEquals(0, storedAttempts())
        confirm(HttpStatusCode.NoContent, code)
    }

    @Test
    fun `expired and replaced codes are refused`() = api {
        val first = requestCode()
        changeStored { row -> row[requestedAt] = Instant.now() - Duration.ofMinutes(2) }
        val second = requestCode()
        if (first != second) confirm(HttpStatusCode.BadRequest, first)

        changeStored { row -> row[expiresAt] = Instant.now() - Duration.ofSeconds(1) }
        confirm(HttpStatusCode.BadRequest, second)
        assertTrue(passwordIs(OLD_PASSWORD))
    }

    @Test
    fun `emails per account are limited`() = api {
        val request = requestUseCase()
        request(email)
        request(email)
        assertEquals(1, emailCount())

        repeat(6) {
            changeStored { row -> row[requestedAt] = Instant.now() - Duration.ofMinutes(2) }
            request(email)
        }
        assertEquals(4, emailCount())

        changeStored { row -> row[windowStartedAt] = Instant.now() - Duration.ofHours(2) }
        changeStored { row -> row[requestedAt] = Instant.now() - Duration.ofHours(2) }
        request(email)
        assertEquals(1, emailCount())
    }

    @Test
    fun `accounts are not revealed`() = api {
        val withoutPassword = insertUser()
        val inactive = user
        transaction(database) {
            UserTable.update({ UserTable.id eq inactive }) { row -> row[isActive] = false }
        }

        listOf("nobody@example.com", "", "not an email", "$withoutPassword@example.com", email).forEach { address ->
            expect(HttpStatusCode.Accepted, HttpMethod.Post, REQUEST, null, """{"emailAddress":"$address"}""")
            requestUseCase()(address)
        }
        assertEquals(0, emailCount())

        val answers = listOf("nobody@example.com", email).map { address ->
            expect(HttpStatusCode.BadRequest, HttpMethod.Post, CONFIRM, null, body(address, "12345678", NEW_PASSWORD))
        }
        assertEquals(1, answers.toSet().size)
    }

    private fun requestUseCase() = RequestPasswordResetUseCase(
        UserRepoImpl(database), credentials,
        EmailCodes(EmailCodeRepoImpl(database), hasher, Clock.systemUTC()),
        emailSender,
    )

    private suspend fun ApplicationTestBuilder.requestCode(): String {
        expect(HttpStatusCode.Accepted, HttpMethod.Post, REQUEST, null, """{"emailAddress":"$email"}""")
        return codeIn(nextEmail())
    }

    private suspend fun ApplicationTestBuilder.confirm(
        status: HttpStatusCode,
        code: String,
        password: String = NEW_PASSWORD,
    ) {
        expect(status, HttpMethod.Post, CONFIRM, null, body(email, code, password))
    }

    private fun body(address: String, code: String, password: String) =
        """{"emailAddress":"$address","code":"$code","newPassword":"$password"}"""

    private suspend fun nextEmail(): EmailMessage = withTimeout(10_000) { sentEmails.receive() }

    private fun emailCount(): Int = generateSequence { sentEmails.tryReceive().getOrNull() }.count()

    private fun codeIn(message: EmailMessage): String =
        assertNotNull(Regex("\\b\\d{8}\\b").find(message.text)).value

    private suspend fun credential(): AuthenticationCredential = credentials.getCredentialByUserId(UserId(user)).orFail()

    private suspend fun passwordIs(password: String): Boolean =
        hasher.verify(password.toCharArray(), credential().passwordHash)

    private fun storedAttempts(): Int = transaction(database) {
        PasswordResetCodeTable.selectAll().single()[PasswordResetCodeTable.failedAttempts]
    }

    private fun changeStored(change: PasswordResetCodeTable.(org.jetbrains.exposed.sql.statements.UpdateStatement) -> Unit) {
        transaction(database) {
            PasswordResetCodeTable.update({ PasswordResetCodeTable.userId eq user }) { row -> change(row) }
        }
    }

    private fun <T> ResultType<T, DataError>.orFail(): T = assertIs<ResultType.Success<T>>(this).data

    private companion object {
        const val REQUEST = "/auth/password-reset"
        const val CONFIRM = "/auth/password-reset/confirm"
        const val OLD_PASSWORD = "the original password"
        const val NEW_PASSWORD = "a brand new password"
    }
}
