package com.simbiri.presentation.routes

import com.simbiri.application.auth.ManageStaffInvitationsUseCase
import com.simbiri.domain.util.ResultType
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.auth.StaffInvitationRequestDto
import com.simbiri.presentation.routes.dto.auth.toDto
import com.simbiri.presentation.routes.dto.parsing
import com.simbiri.presentation.routes.dto.uuid
import com.simbiri.presentation.routes.path.StaffInvitationsRoutesPath
import com.simbiri.presentation.utils.parseUserTypeOrFailure
import com.simbiri.presentation.utils.respondPrivately
import com.simbiri.presentation.utils.respondWithDataError
import com.simbiri.presentation.utils.then
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.delete
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

/**
 * Must be mounted inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.staffInvitationRoutes(
    manageStaffInvitationsUseCase: ManageStaffInvitationsUseCase,
) {

    // GET /management/invitations
    get<StaffInvitationsRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@get

        respondPrivately(manageStaffInvitationsUseCase.getAll(userId)) { invitations -> invitations.map { it.toDto() } }
    }

    // POST /management/invitations
    post<StaffInvitationsRoutesPath> {
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val request = call.receive<StaffInvitationRequestDto>()
        val result = parseUserTypeOrFailure(request.userType)
            .then { type -> manageStaffInvitationsUseCase.invite(userId, request.emailAddress, type) }

        when (result) {
            is ResultType.Success -> call.respond(HttpStatusCode.Created, result.data.toDto())
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }

    // DELETE /management/invitations/{invitationId}
    delete<StaffInvitationsRoutesPath.ById> { path ->
        val userId = authenticatedUserIdOrRespondUnauthorized() ?: return@delete
        val result = parsing { uuid("invitationId", path.invitationId) }
            .then { id -> manageStaffInvitationsUseCase.withdraw(userId, id) }

        when (result) {
            is ResultType.Success -> call.respond(HttpStatusCode.NoContent)
            is ResultType.Failure -> respondWithDataError(result.error)
        }
    }
}
