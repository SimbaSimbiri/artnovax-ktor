package com.simbiri.domain.policy.user

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.user.User
import com.simbiri.domain.util.DataError

/**
 * Pure authorization rules for administering other users.
 */
object UserAccessPolicy {

    /**
     * Administrators may assign any type to anyone but themselves, so the
     * last administrator can never remove their own access by mistake.
     */
    fun validateCanAssignType(
        actor: User,
        targetUserId: UserId,
    ): DataError.Forbidden? = when {
        actor.id == null || !actor.isActive || !actor.canAssignUserTypes ->
            DataError.Forbidden("User authorization failed. Only administrators may assign user types.")

        actor.id == targetUserId ->
            DataError.Forbidden("User authorization failed. Administrators cannot change their own user type.")

        else -> null
    }
}
