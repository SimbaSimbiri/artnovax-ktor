package com.simbiri.presentation.routes

import com.simbiri.application.auth.RequestPasswordResetUseCase
import com.simbiri.application.auth.ResetPasswordUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.routes.dto.auth.PasswordResetConfirmationDto
import com.simbiri.presentation.routes.dto.auth.PasswordResetRequestDto
import com.simbiri.presentation.routes.path.AuthenticationRoutesPath
import com.simbiri.presentation.utils.launchInBackground
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

fun Route.passwordResetRoutes(
    requestPasswordResetUseCase: RequestPasswordResetUseCase,
    resetPasswordUseCase: ResetPasswordUseCase,
) {

    // POST /auth/password-reset
    post<AuthenticationRoutesPath.PasswordReset> {
        val emailAddress = call.receive<PasswordResetRequestDto>().emailAddress

        // Runs after the response, whose timing would otherwise reveal
        // whether the account exists.
        launchInBackground("Password reset request") { requestPasswordResetUseCase(emailAddress) }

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
