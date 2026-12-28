package com.simbiri.presentation.routes

import com.simbiri.application.auth.ConfirmEmailVerificationUseCase
import com.simbiri.application.auth.SendEmailVerificationUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.auth.EmailVerificationDto
import com.simbiri.presentation.routes.path.EmailVerificationRoutesPath
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

/**
 * Must be mounted inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.emailVerificationRoutes(
    sendEmailVerificationUseCase: SendEmailVerificationUseCase,
    confirmEmailVerificationUseCase: ConfirmEmailVerificationUseCase,
) {

    // POST /me/email-verification
    post<EmailVerificationRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post

        when (val result = sendEmailVerificationUseCase(userId)) {
            is ResultType.Success -> call.respond(HttpStatusCode.Accepted)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // POST /me/email-verification/confirm
    post<EmailVerificationRoutesPath.Confirm> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val code = call.receive<EmailVerificationDto>().code

        when (val result = confirmEmailVerificationUseCase(userId, code)) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }
}
