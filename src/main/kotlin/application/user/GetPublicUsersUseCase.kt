package com.simbiri.application.user

import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.user.User
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.policy.user.UserProfileVisibilityPolicy
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Retrieves users that may be shown through the public profile catalogue.
 */
class GetPublicUsersUseCase(
    private val userRepository: UserRepository,
) {

    suspend operator fun invoke(
        userType: UserType?,
        page: Page,
    ): ResultType<List<User>, DataError> = when (val result = userRepository.getUsers(
        userType = userType,
        onlyPublic = true,
        page = page,
    )) {
        is ResultType.Success -> ResultType.Success(
            result.data.filter(
                UserProfileVisibilityPolicy::isPubliclyVisible
            )
        )

        is ResultType.Failure -> result
    }
}
