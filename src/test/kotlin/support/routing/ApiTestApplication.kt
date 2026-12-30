package com.simbiri.support.routing

import com.simbiri.di.applicationModule
import com.simbiri.domain.repository.AccessTokenSessionCommandRepository
import com.simbiri.domain.repository.AccessTokenSessionRepository
import com.simbiri.domain.health.DatabaseHealth
import com.simbiri.domain.email.EmailSender
import com.simbiri.domain.repository.AccountRepository
import com.simbiri.domain.repository.AnalyticsRepository
import com.simbiri.domain.repository.ContentReportRepository
import com.simbiri.domain.repository.CrisisResourceRepository
import com.simbiri.domain.repository.EmotionReadingRepository
import com.simbiri.domain.repository.EmailCodeRepository
import com.simbiri.domain.repository.StaffInvitationRepository
import com.simbiri.domain.repository.AuthenticationCredentialMutationRepository
import com.simbiri.domain.repository.AuthenticationCredentialRepository
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.repository.RefreshSessionCleanupRepository
import com.simbiri.domain.repository.RefreshSessionRepository
import com.simbiri.domain.repository.TherapyAssetRepository
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.repository.UserRegistrationRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.security.AccessTokenIssuer
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.security.RefreshTokenIssuer
import com.simbiri.domain.storage.TherapyAssetObjectStorage
import com.simbiri.domain.storage.TherapyAssetUploadGateway
import com.simbiri.presentation.auth.JwtSettings
import com.simbiri.presentation.config.configureAuthentication
import com.simbiri.presentation.config.RateLimits
import com.simbiri.presentation.config.configureRateLimiting
import com.simbiri.presentation.config.configureRouting
import com.simbiri.presentation.config.configureSerialization
import com.simbiri.presentation.config.configureStatusPages
import com.simbiri.presentation.config.configureValidation
import com.simbiri.support.auth.TestJwtTokenFactory
import io.ktor.server.application.Application
import io.ktor.server.application.install
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import java.lang.reflect.Proxy
import java.util.UUID

/**
 * Starts the production routing, validation, and authentication setup.
 *
 * Infrastructure is replaced by stubs that fail when called; tests supply
 * the implementations they need through [overrides].
 */
fun Application.configureApiForTest(
    overrides: Module,
    rateLimits: RateLimits = RateLimits(),
) {
    install(Koin) {
        modules(applicationModule, stubInfrastructureModule, overrides)
    }
    configureSerialization()
    configureAuthentication(
        settings = API_TEST_JWT_SETTINGS,
        validateAccessTokenSession = { _, _ -> true },
    )
    configureRateLimiting(rateLimits)
    configureRouting()
    configureValidation()
    configureStatusPages()
}

fun accessTokenFor(
    userId: UUID,
): String = TestJwtTokenFactory.createAccessToken(
    settings = API_TEST_JWT_SETTINGS,
    subject = userId.toString(),
)

private val stubInfrastructureModule = module {
    single { unusedStub<UserRepository>() }
    single { unusedStub<CommunityRepository>() }
    single { unusedStub<AccountRepository>() }
    single { unusedStub<EmailCodeRepository>() }
    single { unusedStub<StaffInvitationRepository>() }
    single { unusedStub<EmailSender>() }
    single { unusedStub<AnalyticsRepository>() }
    single { unusedStub<CrisisResourceRepository>() }
    single { unusedStub<ContentReportRepository>() }
    single { unusedStub<EmotionReadingRepository>() }
    single { unusedStub<DatabaseHealth>() }
    single { unusedStub<UserRegistrationRepository>() }
    single { unusedStub<AuthenticationCredentialRepository>() }
    single { unusedStub<AuthenticationCredentialMutationRepository>() }
    single { unusedStub<AccessTokenSessionRepository>() }
    single { unusedStub<AccessTokenSessionCommandRepository>() }
    single { unusedStub<RefreshSessionRepository>() }
    single { unusedStub<RefreshSessionCleanupRepository>() }
    single { unusedStub<TherapyContentRepository>() }
    single { unusedStub<TherapyAssetRepository>() }
    single { unusedStub<TherapyProgressRepository>() }
    single { unusedStub<UserPreferencesRepository>() }
    single { unusedStub<TherapyAssetObjectStorage>() }
    single { unusedStub<TherapyAssetUploadGateway>() }
    single { unusedStub<PasswordHasher>() }
    single { unusedStub<AccessTokenIssuer>() }
    single { unusedStub<RefreshTokenIssuer>() }
}

private inline fun <reified T : Any> unusedStub(): T =
    Proxy.newProxyInstance(
        T::class.java.classLoader,
        arrayOf(T::class.java),
    ) { _, method, _ ->
        error("${T::class.simpleName}.${method.name} was not expected in this test.")
    } as T

private val API_TEST_JWT_SETTINGS = JwtSettings(
    secret = "artnovax-test-secret-with-more-than-thirty-two-bytes",
    issuer = "artnovax-test-api",
    audience = "artnovax-test-client",
    realm = "ArtNovaX Test",
)
