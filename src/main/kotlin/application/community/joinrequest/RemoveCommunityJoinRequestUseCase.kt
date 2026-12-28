package com.simbiri.application.community.joinrequest

import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.community.CommunityAccessPolicy
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Withdraws the actor's own request, or rejects another user's request.
 */
class RemoveCommunityJoinRequestUseCase(
    private val communityRepository: CommunityRepository,
    private val contextLoader: CommunityContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<Unit, DataError> {
        if (actorId != userId) {
            val context = when (val result = contextLoader.load(actorId, communityId)) {
                is ResultType.Success -> result.data
                is ResultType.Failure -> return result
            }

            CommunityAccessPolicy.validateCanReviewJoinRequests(
                actor = context.actor,
                community = context.community,
                actorRole = context.actorRole,
            )?.let { error ->
                return ResultType.Failure(error)
            }
        }

        return communityRepository.deleteJoinRequest(communityId, userId)
    }
}
