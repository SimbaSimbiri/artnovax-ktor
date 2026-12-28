package com.simbiri.application.user

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.policy.user.UserAccessPolicy
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import org.slf4j.LoggerFactory

/**
 * Changes what a user may do. Permissions are read from persistence on every
 * request, so the change applies to tokens that were already issued.
 */
class AssignUserTypeUseCase(
    private val userRepository: UserRepository,
) {

    suspend operator fun invoke(
        actorId: UserId,
        targetUserId: UserId,
        type: UserType,
    ): ResultType<Unit, DataError> {
        val actor = when (val result = userRepository.getUserById(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        UserAccessPolicy.validateCanAssignType(actor, targetUserId)?.let { error ->
            return ResultType.Failure(error)
        }

        val result = userRepository.updateUserType(targetUserId, type)

        if (result is ResultType.Success) {
            logger.info("User type assigned. actorId={}, userId={}, type={}", actorId.value, targetUserId.value, type)
        }

        return result
    }

    private companion object {
        val logger = LoggerFactory.getLogger(AssignUserTypeUseCase::class.java)
    }
}
