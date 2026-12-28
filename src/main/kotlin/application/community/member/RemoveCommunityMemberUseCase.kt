package com.simbiri.application.community.member

import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.community.CommunityAccessPolicy
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

class RemoveCommunityMemberUseCase(
    private val communityRepository: CommunityRepository,
    private val contextLoader: CommunityContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        communityId: CommunityId,
        userId: UserId,
    ): ResultType<Unit, DataError> {
        val context = when (val result = contextLoader.load(actorId, communityId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val target = when (val result = communityRepository.getMember(communityId, userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        CommunityAccessPolicy.validateCanRemoveMember(
            actor = context.actor,
            community = context.community,
            actorRole = context.actorRole,
            targetUserId = userId,
            targetRole = target.commParticipantRole,
        )?.let { error ->
            return ResultType.Failure(error)
        }

        return communityRepository.removeMember(
            communityId = communityId,
            userId = userId,
        )
    }
}
