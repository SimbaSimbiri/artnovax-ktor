package com.simbiri.application.community.context

import com.simbiri.domain.model.common.CommunityId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.user.User
import com.simbiri.domain.repository.CommunityRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Resolves the persisted state required to authorize community changes.
 *
 * Authorization itself belongs to CommunityAccessPolicy.
 */
class CommunityContextLoader(
    private val userRepository: UserRepository,
    private val communityRepository: CommunityRepository,
) {

    suspend fun loadActor(
        actorId: UserId,
    ): ResultType<User, DataError> = userRepository.getUserById(actorId)

    suspend fun load(
        actorId: UserId,
        communityId: CommunityId,
    ): ResultType<CommunityContext, DataError> {
        val actor = when (val result = loadActor(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val community = when (val result = communityRepository.getCommunityById(communityId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val actorRole = when (val result = communityRepository.getMember(communityId, actorId)) {
            is ResultType.Success -> result.data.commParticipantRole
            is ResultType.Failure -> if (result.error == DataError.NotFound) null else return result
        }

        return ResultType.Success(
            CommunityContext(
                actor = actor,
                community = community,
                actorRole = actorRole,
            )
        )
    }
}
