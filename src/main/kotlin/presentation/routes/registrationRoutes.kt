package com.simbiri.presentation.routes

import com.simbiri.application.auth.RegisterUserUseCase
import com.simbiri.application.auth.SendEmailVerificationUseCase
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.user.User
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.routes.dto.auth.RegisterUserRequestDto
import com.simbiri.presentation.routes.dto.auth.RegisterUserResponseDto
import com.simbiri.presentation.routes.dto.auth.toRegistrationUser
import com.simbiri.presentation.routes.path.AuthenticationRoutesPath
import com.simbiri.presentation.utils.launchInBackground
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.server.application.log
import io.ktor.server.routing.application
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.post
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

internal typealias RegisterUserHandler = suspend (
    user: User,
    password: CharArray,
    invitationCode: String?,
) -> ResultType<UserId, DataError>

/**
 * Public registration route backed by the production use case.
 */
fun Route.registrationRoutes(
    registerUserUseCase: RegisterUserUseCase,
    sendEmailVerificationUseCase: SendEmailVerificationUseCase,
) {
    registrationRoutes(
        registerUser = { user, password, invitationCode -> registerUserUseCase(user, password, invitationCode) },
        onRegistered = { userId ->
            // The user can request another code if this one does not arrive.
            launchInBackground("Verification email") {
                val result = sendEmailVerificationUseCase(userId)

                if (result is ResultType.Failure) {
                    application.log.error(
                        "Verification email was not sent. userId=${userId.value}, ${result.error}"
                    )
                }
            }
        },
    )
}

/**
 * Creates a user and password credential atomically. Only users without an
 * invitation still have to confirm their email address.
 */
internal fun Route.registrationRoutes(
    registerUser: RegisterUserHandler,
    onRegistered: (UserId) -> Unit = {},
) {

    // POST /auth/register
    post<AuthenticationRoutesPath.Register> {
        call.response.header(
            name = HttpHeaders.CacheControl,
            value = "no-store",
        )

        call.response.header(
            name = HttpHeaders.Pragma,
            value = "no-cache",
        )

        val request = call.receive<RegisterUserRequestDto>()

        val user = request.toRegistrationUser()
        val workingPassword = request.password.toCharArray()

        try {
            when (val result = registerUser(
                user,
                workingPassword,
                request.invitationCode,
            )) {
                is ResultType.Success -> {
                    if (request.invitationCode == null) onRegistered(result.data)

                    call.respond(
                        status = HttpStatusCode.Created,

                        message = RegisterUserResponseDto(
                            userId = result.data.value.toString()
                        ),
                    )
                }

                is ResultType.Failure -> {
                    respondWithDataError(
                        result.error
                    )
                }
            }
        } finally {
            workingPassword.fill('\u0000')
        }
    }
}
