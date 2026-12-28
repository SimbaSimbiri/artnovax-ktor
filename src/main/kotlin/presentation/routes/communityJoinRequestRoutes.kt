package com.simbiri.presentation.routes

import com.simbiri.application.community.joinrequest.ApproveCommunityJoinRequestUseCase
import com.simbiri.application.community.joinrequest.GetCommunityJoinRequestsUseCase
import com.simbiri.application.community.joinrequest.RemoveCommunityJoinRequestUseCase
import com.simbiri.application.community.joinrequest.RequestToJoinCommunityUseCase
import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.simbiri.domain.util.onFailure
import com.simbiri.domain.util.onSuccess
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.community.toResponseDto
import com.simbiri.presentation.routes.path.CommunityRoutesPath
import com.simbiri.presentation.utils.parseCommunityIdOrFailure
import com.simbiri.presentation.utils.parseUserIdOrFailure
import com.simbiri.presentation.utils.respondWithDataError
import io.ktor.http.HttpStatusCode
import io.ktor.server.resources.delete
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext

/**
 * Requests to join APPROVAL communities. Must be mounted inside
 * authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.communityJoinRequestRoutes(
    requestToJoinCommunityUseCase: RequestToJoinCommunityUseCase,
    getCommunityJoinRequestsUseCase: GetCommunityJoinRequestsUseCase,
    approveCommunityJoinRequestUseCase: ApproveCommunityJoinRequestUseCase,
    removeCommunityJoinRequestUseCase: RemoveCommunityJoinRequestUseCase,
) {

    // POST /communities/{communityId}/join-requests
    post<CommunityRoutesPath.JoinRequests> { path ->
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@post
        val communityId = communityIdOrRespond(path.communityId) ?: return@post

        requestToJoinCommunityUseCase(actorId, communityId)
            .onSuccess { call.respond(HttpStatusCode.Created) }
            .onFailure { error -> respondWithDataError(error) }
    }

    // GET /communities/{communityId}/join-requests
    get<CommunityRoutesPath.JoinRequests> { path ->
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@get
        val communityId = communityIdOrRespond(path.communityId) ?: return@get

        getCommunityJoinRequestsUseCase(actorId, communityId)
            .onSuccess { requests -> call.respond(HttpStatusCode.OK, requests.map { it.toResponseDto() }) }
            .onFailure { error -> respondWithDataError(error) }
    }

    // POST /communities/{communityId}/join-requests/{userId}/approve
    post<CommunityRoutesPath.JoinRequests.ByUser.Approve> { path ->
        handleRequestOf(path.parent, approveCommunityJoinRequestUseCase::invoke)
    }

    // DELETE /communities/{communityId}/join-requests/{userId}
    delete<CommunityRoutesPath.JoinRequests.ByUser> { path ->
        handleRequestOf(path, removeCommunityJoinRequestUseCase::invoke)
    }
}

private suspend fun RoutingContext.handleRequestOf(
    path: CommunityRoutesPath.JoinRequests.ByUser,
    action: suspend (actorId: UserId, communityId: CommunityId, userId: UserId) -> ResultType<Unit, DataError>,
) {
    val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return
    val communityId = communityIdOrRespond(path.parent.communityId) ?: return

    val userId = when (val parsed = parseUserIdOrFailure("communityJoinRequest", path.userId)) {
        is ResultType.Success -> parsed.data
        is ResultType.Failure -> {
            respondWithDataError(parsed.error)
            return
        }
    }

    action(actorId, communityId, userId)
        .onSuccess { call.respond(HttpStatusCode.NoContent) }
        .onFailure { error -> respondWithDataError(error) }
}

private suspend fun RoutingContext.communityIdOrRespond(
    rawCommunityId: String,
): CommunityId? =
    when (val parsed = parseCommunityIdOrFailure("communityJoinRequest", rawCommunityId)) {
        is ResultType.Success -> parsed.data
        is ResultType.Failure -> {
            respondWithDataError(parsed.error)
            null
        }
    }
