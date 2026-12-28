package com.simbiri.application.community

import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.community.CommunityAccessPolicy
import com.simbiri.domain.policy.community.CommunityPolicy
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Creates a community owned by the actor unless an administrator names
 * another owner. Only administrators may create approved communities.
 */
class CreateCommunityUseCase(
    private val communityRepository: CommunityRepository,
    private val contextLoader: CommunityContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        request: CommunityWriteRequest,
    ): ResultType<Unit, DataError> {
        val actor = when (val result = contextLoader.loadActor(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val community = request.toCommunity(
            id = null,
            ownerId = request.ownerId ?: actorId,
            approved = actor.canManageAnyCommunity && request.approved == true,
        )

        CommunityAccessPolicy.validateCanCreate(actor, community.ownerId)?.let { error ->
            return ResultType.Failure(error)
        }

        CommunityPolicy.validateForUpsert(community)?.let { error ->
            return ResultType.Failure(error)
        }

        return communityRepository.createCommunity(community)
    }
}
