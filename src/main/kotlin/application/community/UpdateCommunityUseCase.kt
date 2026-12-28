package com.simbiri.application.community

import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.community.CommunityAccessPolicy
import com.simbiri.domain.policy.community.CommunityPolicy
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Updates community settings, optionally transferring ownership.
 *
 * Approval is preserved unless an administrator changes it, so owners can
 * safely send back the representation they previously read.
 */
class UpdateCommunityUseCase(
    private val communityRepository: CommunityRepository,
    private val contextLoader: CommunityContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        communityId: CommunityId,
        request: CommunityWriteRequest,
    ): ResultType<Unit, DataError> {
        val context = when (val result = contextLoader.load(actorId, communityId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        CommunityAccessPolicy.validateCanManage(context.actor, context.community)?.let { error ->
            return ResultType.Failure(error)
        }

        val requestedApproval = request.approved.takeIf { context.actor.canManageAnyCommunity }

        val community = request.toCommunity(
            id = communityId,
            ownerId = request.ownerId ?: context.community.ownerId,
            approved = requestedApproval ?: context.community.approved,
            socialLinks = request.socialLinks ?: context.community.socialLinks,
            showSocialLinks = request.showSocialLinks ?: context.community.showSocialLinks,
        )

        CommunityPolicy.validateForUpsert(community)?.let { error ->
            return ResultType.Failure(error)
        }

        return communityRepository.updateCommunity(community)
    }
}
