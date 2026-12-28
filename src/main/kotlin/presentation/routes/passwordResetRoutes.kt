package com.simbiri.presentation.routes

import com.simbiri.application.auth.RequestPasswordResetUseCase
import com.simbiri.application.auth.ResetPasswordUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.routes.dto.auth.PasswordResetConfirmationDto
import com.simbiri.presentation.routes.dto.auth.PasswordResetRequestDto
import com.simbiri.presentation.routes.path.AuthenticationRoutesPath
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("PasswordResetRoutes")

fun Route.passwordResetRoutes(
    requestPasswordResetUseCase: RequestPasswordResetUseCase,
    resetPasswordUseCase: ResetPasswordUseCase,
) {

    // POST /auth/password-reset
    post<AuthenticationRoutesPath.PasswordReset> {
        val emailAddress = call.receive<PasswordResetRequestDto>().emailAddress

        // Runs after the response, whose timing would otherwise reveal
        // whether the account exists.
        application.launch {
            try {
                requestPasswordResetUseCase(emailAddress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Password reset request failed unexpectedly.", e)
            }
        }

        call.respond(HttpStatusCode.Accepted)
    }

    // POST /auth/password-reset/confirm
    post<AuthenticationRoutesPath.PasswordReset.Confirm> {
        val request = call.receive<PasswordResetConfirmationDto>()
        val newPassword = request.newPassword.toCharArray()

        try {
            when (val result = resetPasswordUseCase(request.emailAddress, request.code, newPassword)) {
                is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
                is ResultType.Failure -> respondWithDataError(result.error)
            }
        } finally {
            newPassword.fill('\u0000')
        }
    }
}
