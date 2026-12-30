package com.simbiri.presentation.routes

import com.simbiri.application.user.AssignUserTypeUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.domain.util.onFailure
import com.simbiri.domain.util.onSuccess
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.user.UserTypeAssignmentDto
import com.simbiri.presentation.routes.path.ManagedUserRoutesPath
import com.simbiri.presentation.utils.parseUserIdOrFailure
import com.simbiri.presentation.utils.parseUserTypeOrFailure
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.put
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

/**
 * User administration. Must be mounted inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.managedUserRoutes(
    assignUserTypeUseCase: AssignUserTypeUseCase,
) {

    // PUT /management/users/{userId}/type
    put<ManagedUserRoutesPath.Type> { path ->
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@put

        val userId = when (val parsed = parseUserIdOrFailure("assignUserType", path.userId)) {
            is ResultType.Success -> parsed.data
            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@put
            }
        }

        val type = when (val parsed = parseUserTypeOrFailure(call.receive<UserTypeAssignmentDto>().userType)) {
            is ResultType.Success -> parsed.data
            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@put
            }
        }

        assignUserTypeUseCase(actorId, userId, type)
            .onSuccess { call.respond(HttpStatusCode.NoContent) }
            .onFailure { error -> respondWithDataError(error) }
    }
}
