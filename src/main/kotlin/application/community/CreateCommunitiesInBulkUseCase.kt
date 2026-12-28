package com.simbiri.application.community

import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.community.CommunityAccessPolicy
import com.simbiri.domain.policy.community.CommunityPolicy
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Applies the same ownership and approval rules as CreateCommunityUseCase
 * to every item, and creates either all of them or none.
 */
class CreateCommunitiesInBulkUseCase(
    private val communityRepository: CommunityRepository,
    private val contextLoader: CommunityContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        requests: List<CommunityWriteRequest>,
    ): ResultType<Unit, DataError> {
        if (requests.isEmpty()) {
            return ResultType.Success(Unit)
        }

        val actor = when (val result = contextLoader.loadActor(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val communities = requests.map { request ->
            request.toCommunity(
                id = null,
                ownerId = request.ownerId ?: actorId,
                approved = actor.canManageAnyCommunity && request.approved == true,
            )
        }

        communities.forEachIndexed { index, community ->
            CommunityAccessPolicy.validateCanCreate(actor, community.ownerId)?.let { error ->
                return ResultType.Failure(
                    DataError.Forbidden(
                        message = "Bulk community creation failed at index=$index. ${error.message}"
                    )
                )
            }

            CommunityPolicy.validateForUpsert(community)?.let { error ->
                return ResultType.Failure(
                    DataError.ValidationError(
                        message = "Bulk community creation failed at index=$index. " +
                                "community.name=${community.name}. Nested error: ${error.message}"
                    )
                )
            }
        }

        return communityRepository.createCommunities(communities)
    }
}
