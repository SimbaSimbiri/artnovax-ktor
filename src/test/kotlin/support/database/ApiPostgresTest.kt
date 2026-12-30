package com.simbiri.support.database

import com.simbiri.data.database.DatabaseMigrator
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.repository.AccountRepoImpl
import com.simbiri.data.repository.AnalyticsRepoImpl
import com.simbiri.data.repository.ContentReportRepoImpl
import com.simbiri.data.repository.CrisisResourceRepoImpl
import com.simbiri.data.repository.EmotionReadingRepoImpl
import com.simbiri.data.repository.AuthenticationCredentialRepoImpl
import com.simbiri.data.repository.CommunityRepoImpl
import com.simbiri.data.repository.TherapyAssetRepoImpl
import com.simbiri.data.repository.TherapyContentRepoImpl
import com.simbiri.data.repository.TherapyProgressRepoImpl
import com.simbiri.data.repository.UserPreferencesRepoImpl
import com.simbiri.data.repository.UserRegistrationRepoImpl
import com.simbiri.data.repository.UserRepoImpl
import com.simbiri.domain.model.user.UserType
import com.simbiri.data.security.Argon2PasswordHasher
import com.simbiri.domain.repository.AccountRepository
import com.simbiri.domain.repository.AnalyticsRepository
import com.simbiri.domain.repository.ContentReportRepository
import com.simbiri.domain.repository.CrisisResourceRepository
import com.simbiri.domain.repository.EmotionReadingRepository
import com.simbiri.domain.repository.AuthenticationCredentialMutationRepository
import com.simbiri.domain.repository.AuthenticationCredentialRepository
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.data.repository.EmailCodeRepoImpl
import com.simbiri.data.repository.StaffInvitationRepoImpl
import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.email.EmailSender
import com.simbiri.domain.repository.EmailCodeRepository
import com.simbiri.domain.repository.StaffInvitationRepository
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.channels.Channel
import com.simbiri.domain.repository.TherapyAssetRepository
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.repository.UserRegistrationRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.support.routing.accessTokenFor
import com.simbiri.support.routing.configureApiForTest
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.Before
import org.koin.dsl.module
import org.postgresql.ds.PGSimpleDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlin.test.assertEquals

/**
 * Base for tests that call the API over HTTP with real repositories on a
 * PostgreSQL database built by the production migrations. Requires Docker.
 */
abstract class ApiPostgresTest {

    protected val sentEmails = Channel<EmailMessage>(Channel.UNLIMITED)
    protected val emailSender = EmailSender { message ->
        sentEmails.send(message)
        ResultType.Success(Unit)
    }

    @Before
    fun clearDatabase() {
        transaction(database) {
            exec("TRUNCATE users, communities, therapy_sessions, crisis_resources, staff_invitations CASCADE")
        }
    }

    protected fun api(
        test: suspend ApplicationTestBuilder.() -> Unit,
    ) = testApplication {
        application {
            configureApiForTest(
                module {
                    single<UserRepository> { UserRepoImpl(database) }
                    single<CommunityRepository> { CommunityRepoImpl(database) }
                    single<AccountRepository> { AccountRepoImpl(database, clock = get()) }
                    single { AuthenticationCredentialRepoImpl(database, clock = get()) }
                    single<AuthenticationCredentialRepository> { get<AuthenticationCredentialRepoImpl>() }
                    single<AuthenticationCredentialMutationRepository> { get<AuthenticationCredentialRepoImpl>() }
                    single<PasswordHasher> { Argon2PasswordHasher() }
                    single<UserRegistrationRepository> { UserRegistrationRepoImpl(database, clock = get()) }
                    single<EmailCodeRepository> { EmailCodeRepoImpl(database) }
                    single<StaffInvitationRepository> { StaffInvitationRepoImpl(database) }
                    single<EmailSender> { emailSender }
                    single<AnalyticsRepository> { AnalyticsRepoImpl(database) }
                    single<CrisisResourceRepository> { CrisisResourceRepoImpl(database) }
                    single<ContentReportRepository> { ContentReportRepoImpl(database) }
                    single<EmotionReadingRepository> { EmotionReadingRepoImpl(database) }
                    single<TherapyContentRepository> { TherapyContentRepoImpl(database) }
                    single<TherapyAssetRepository> { TherapyAssetRepoImpl(database) }
                    single<TherapyProgressRepository> { TherapyProgressRepoImpl(database, clock = get()) }
                    single<UserPreferencesRepository> { UserPreferencesRepoImpl(database) }
                }
            )
        }
        test()
    }

    /**
     * Sends a request, asserts its status, and returns the response body.
     */
    protected suspend fun ApplicationTestBuilder.expect(
        status: HttpStatusCode,
        httpMethod: HttpMethod,
        path: String,
        actor: UUID?,
        json: String? = null,
    ): String {
        val response = client.request(path) {
            method = httpMethod
            actor?.let { bearerAuth(accessTokenFor(it)) }
            json?.let {
                contentType(ContentType.Application.Json)
                setBody(it)
            }
        }
        val body = response.bodyAsText()

        assertEquals(status, response.status, "$httpMethod $path: $body")

        return body
    }

    protected fun insertUser(
        type: UserType = UserType.REGULAR,
        isEmailVerified: Boolean = true,
    ): UUID {
        val id = UUID.randomUUID()

        transaction(database) {
            UserTable.insert { row ->
                row[UserTable.id] = id
                row[accountName] = "user-$id"
                row[emailAddress] = "$id@example.com"
                row[firstName] = "Test"
                row[lastName] = "User"
                row[birthDate] = LocalDate.parse("1990-01-01")
                row[userType] = type.code
                row[createdAt] = Instant.parse("2026-08-06T19:30:00Z")
                row[updatedAt] = Instant.parse("2026-08-06T19:30:00Z")
                row[emailVerifiedAt] = Instant.parse("2026-08-06T19:35:00Z").takeIf { isEmailVerified }
            }
        }

        return id
    }

    companion object {

        /**
         * Shared by all test classes, because starting PostgreSQL takes far
         * longer than clearing it. Testcontainers removes it when the tests
         * end.
         */
        @JvmStatic
        protected val database: Database by lazy {
            val postgres = PostgreSQLContainer("postgres:16-alpine").apply { start() }
            val dataSource = PGSimpleDataSource().apply {
                setURL(postgres.jdbcUrl)
                user = postgres.username
                password = postgres.password
            }

            DatabaseMigrator.migrate(dataSource)
            Database.connect(dataSource)
        }
    }
}
