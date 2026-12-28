package com.simbiri.presentation.routes

import com.simbiri.application.preferences.DecideConsentUseCase
import com.simbiri.application.preferences.GetAvoidedContentUseCase
import com.simbiri.application.preferences.GetConsentsUseCase
import com.simbiri.application.preferences.GetReminderScheduleUseCase
import com.simbiri.application.preferences.UpdateAvoidedContentUseCase
import com.simbiri.application.preferences.UpdateReminderSettingsUseCase
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.preferences.ConsentDecisionDto
import com.simbiri.presentation.routes.dto.preferences.ContentPreferencesDto
import com.simbiri.presentation.routes.dto.preferences.ReminderSettingsDto
import com.simbiri.presentation.routes.dto.preferences.toSettingsOrFailure
import com.simbiri.presentation.routes.dto.preferences.toResponseDto
import com.simbiri.presentation.routes.dto.preferences.toResponseDtos
import com.simbiri.presentation.routes.path.ConsentsRoutesPath
import com.simbiri.presentation.routes.path.ContentPreferencesRoutesPath
import com.simbiri.presentation.routes.path.RemindersRoutesPath
import com.simbiri.presentation.utils.respondPrivately
import com.simbiri.presentation.utils.then
import io.ktor.server.request.receive
import io.ktor.server.resources.get
import io.ktor.server.resources.put
import io.ktor.server.routing.Route

/**
 * Privacy and safety choices of the authenticated user. Must be mounted
 * inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.userPreferencesRoutes(
    getConsentsUseCase: GetConsentsUseCase,
    decideConsentUseCase: DecideConsentUseCase,
    getAvoidedContentUseCase: GetAvoidedContentUseCase,
    updateAvoidedContentUseCase: UpdateAvoidedContentUseCase,
    getReminderScheduleUseCase: GetReminderScheduleUseCase,
    updateReminderSettingsUseCase: UpdateReminderSettingsUseCase,
) {

    // GET /me/reminders
    get<RemindersRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(getReminderScheduleUseCase(userId)) { it.toResponseDto() }
    }

    // PUT /me/reminders
    put<RemindersRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val settings = call.receive<ReminderSettingsDto>().toSettingsOrFailure()

        respondPrivately(settings.then { updateReminderSettingsUseCase(userId, it) }) { it.toResponseDto() }
    }

    // GET /me/consents
    get<ConsentsRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(getConsentsUseCase(userId)) { it.toResponseDtos() }
    }

    // PUT /me/consents/{type}
    put<ConsentsRoutesPath.ByType> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val isGranted = call.receive<ConsentDecisionDto>().granted

        respondPrivately(decideConsentUseCase(userId, path.type, isGranted)) { it.toResponseDto() }
    }

    // GET /me/content-preferences
    get<ContentPreferencesRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(getAvoidedContentUseCase(userId)) { ContentPreferencesDto(avoid = it) }
    }

    // PUT /me/content-preferences
    put<ContentPreferencesRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@put
        val avoided = call.receive<ContentPreferencesDto>().avoid

        respondPrivately(updateAvoidedContentUseCase(userId, avoided)) { ContentPreferencesDto(avoid = it) }
    }
}
