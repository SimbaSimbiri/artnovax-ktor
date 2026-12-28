package com.simbiri.presentation.routes

import com.simbiri.application.community.CommunityWriteRequest
import com.simbiri.application.community.CreateCommunitiesInBulkUseCase
import com.simbiri.application.community.CreateCommunityUseCase
import com.simbiri.application.community.DeleteCommunityUseCase
import com.simbiri.application.community.GetCommunitiesUseCase
import com.simbiri.application.community.GetCommunityByIdUseCase
import com.simbiri.application.community.UpdateCommunityUseCase
import com.simbiri.domain.model.common.Page
import com.simbiri.domain.util.ResultType
import com.simbiri.domain.util.onFailure
import com.simbiri.domain.util.onSuccess
import com.simbiri.presentation.auth.authenticatedUserIdOrNull
import com.simbiri.presentation.auth.authenticatedUserIdOrRespondUnauthorized
import com.simbiri.presentation.routes.dto.community.CommunityUpsertDto
import com.simbiri.presentation.routes.dto.community.toCommResponseDto
import com.simbiri.presentation.routes.path.CommunityRoutesPath
import com.simbiri.presentation.utils.parseCommunityIdOrFailure
import com.simbiri.presentation.utils.parseOptionalCommunityOwnerIdOrFailure
import com.simbiri.presentation.utils.respondWithDataError
import com.simbiri.presentation.utils.toWriteRequestOrFailure
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.receive
import io.ktor.server.resources.delete
import io.ktor.server.resources.get
import io.ktor.server.resources.post
import io.ktor.server.resources.put
import io.ktor.server.response.respond
import io.ktor.server.routing.Route

/**
 * Public community reads. Mounted with optional authentication, because
 * signed-in viewers may also see social links.
 */
fun Route.communityRoutes(
    getCommunityByIdUseCase: GetCommunityByIdUseCase,
    getCommunitiesUseCase: GetCommunitiesUseCase,
) {

    // GET /communities?approved={value}&ownerId={uuid}
    get<CommunityRoutesPath> { path ->
        val ownerId = when (
            val parsed = parseOptionalCommunityOwnerIdOrFailure(
                operation = "getCommunities",
                rawOwnerId = path.ownerId,
            )
        ) {
            is ResultType.Success ->
                parsed.data

            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@get
            }
        }

        val page = when (val parsed = Page.ofOrFailure(path.limit, path.offset)) {
            is ResultType.Success -> parsed.data
            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@get
            }
        }

        getCommunitiesUseCase(
            approved = path.approved,
            ownerId = ownerId,
            page = page,
        )
            .onSuccess { communities ->
                call.respond(
                    status = HttpStatusCode.OK,
                    message = communities.toCommResponseDto(
                        viewerId = call.authenticatedUserIdOrNull(),
                    ),
                )
            }
            .onFailure { error ->
                respondWithDataError(error)
            }
    }

    // GET /communities/{communityId}
    get<CommunityRoutesPath.ById> { path ->
        val communityId = when (
            val parsed = parseCommunityIdOrFailure(
                operation = "getCommunityById",
                rawCommunityId = path.communityId,
            )
        ) {
            is ResultType.Success ->
                parsed.data

            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@get
            }
        }

        getCommunityByIdUseCase(communityId)
            .onSuccess { community ->
                call.respond(
                    status = HttpStatusCode.OK,
                    message = community.toCommResponseDto(
                        viewerId = call.authenticatedUserIdOrNull(),
                    ),
                )
            }
            .onFailure { error ->
                respondWithDataError(error)
            }
    }
}

/**
 * Community changes. Must be mounted inside authenticate(JWT_AUTH_PROVIDER).
 */
fun Route.communityMutationRoutes(
    createCommunityUseCase: CreateCommunityUseCase,
    createCommunitiesInBulkUseCase: CreateCommunitiesInBulkUseCase,
    updateCommunityUseCase: UpdateCommunityUseCase,
    deleteCommunityUseCase: DeleteCommunityUseCase,
) {

    // POST /communities
    post<CommunityRoutesPath> {
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@post

        val dto = call.receive<CommunityUpsertDto>()

        val request = when (
            val parsed = dto.toWriteRequestOrFailure(
                operation = "createCommunity",
            )
        ) {
            is ResultType.Success ->
                parsed.data

            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@post
            }
        }

        createCommunityUseCase(
            actorId = actorId,
            request = request,
        )
            .onSuccess {
                call.respond(
                    status = HttpStatusCode.Created,
                    message = "Community '${request.name}' " +
                            "created successfully.",
                )
            }
            .onFailure { error ->
                respondWithDataError(error)
            }
    }

    // POST /communities/bulk
    post<CommunityRoutesPath.Bulk> {
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@post

        val requestDtos =
            call.receive<List<CommunityUpsertDto>>()

        val requests =
            mutableListOf<CommunityWriteRequest>()

        requestDtos.forEachIndexed { index, dto ->
            when (
                val parsed = dto.toWriteRequestOrFailure(
                    operation = "createCommunities.communities[$index]",
                )
            ) {
                is ResultType.Success ->
                    requests += parsed.data

                is ResultType.Failure -> {
                    respondWithDataError(parsed.error)
                    return@post
                }
            }
        }

        createCommunitiesInBulkUseCase(
            actorId = actorId,
            requests = requests,
        )
            .onSuccess {
                call.respond(
                    status = HttpStatusCode.Created,
                    message = "${requests.size} communities " +
                            "created successfully.",
                )
            }
            .onFailure { error ->
                respondWithDataError(error)
            }
    }

    // PUT /communities/{communityId}
    put<CommunityRoutesPath.ById> { path ->
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@put

        val communityId = when (
            val parsed = parseCommunityIdOrFailure(
                operation = "updateCommunity",
                rawCommunityId = path.communityId,
            )
        ) {
            is ResultType.Success ->
                parsed.data

            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@put
            }
        }

        val dto = call.receive<CommunityUpsertDto>()

        val request = when (
            val parsed = dto.toWriteRequestOrFailure(
                operation = "updateCommunity",
            )
        ) {
            is ResultType.Success ->
                parsed.data

            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@put
            }
        }

        updateCommunityUseCase(
            actorId = actorId,
            communityId = communityId,
            request = request,
        )
            .onSuccess {
                call.respond(
                    status = HttpStatusCode.OK,
                    message = "Community '${request.name}' " +
                            "updated successfully.",
                )
            }
            .onFailure { error ->
                respondWithDataError(error)
            }
    }

    // DELETE /communities/{communityId}
    delete<CommunityRoutesPath.ById> { path ->
        val actorId = authenticatedUserIdOrRespondUnauthorized() ?: return@delete

        val communityId = when (
            val parsed = parseCommunityIdOrFailure(
                operation = "deleteCommunityById",
                rawCommunityId = path.communityId,
            )
        ) {
            is ResultType.Success ->
                parsed.data

            is ResultType.Failure -> {
                respondWithDataError(parsed.error)
                return@delete
            }
        }

        deleteCommunityUseCase(
            actorId = actorId,
            communityId = communityId,
        )
            .onSuccess {
                call.respond(
                    HttpStatusCode.NoContent,
                )
            }
            .onFailure { error ->
                respondWithDataError(error)
            }
    }
}