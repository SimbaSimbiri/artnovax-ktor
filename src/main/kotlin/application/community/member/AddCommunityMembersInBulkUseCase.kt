package com.simbiri.application.community.member

import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.community.CommunityMemberAssignment
import com.simbiri.domain.policy.community.CommunityAccessPolicy
import com.simbiri.domain.policy.community.CommunityMembershipPolicy
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

class AddCommunityMembersInBulkUseCase(
    private val communityRepository: CommunityRepository,
    private val contextLoader: CommunityContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        communityId: CommunityId,
        assignments: List<CommunityMemberAssignment>,
    ): ResultType<Unit, DataError> {
        if (assignments.isEmpty()) {
            return ResultType.Success(Unit)
        }

        val context = when (val result = contextLoader.load(actorId, communityId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        assignments.forEach { assignment ->
            CommunityAccessPolicy.validateCanAddMember(
                actor = context.actor,
                community = context.community,
                actorRole = context.actorRole,
                assignment = assignment,
            )?.let { error ->
                return ResultType.Failure(error)
            }
        }

        CommunityMembershipPolicy.validateBulkAssignments(assignments)?.let { error ->
            return ResultType.Failure(error)
        }

        return communityRepository.addMembers(
            communityId = communityId,
            assignments = assignments,
        )
    }
}
