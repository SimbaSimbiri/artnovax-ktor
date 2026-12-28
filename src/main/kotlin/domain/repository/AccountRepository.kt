package com.simbiri.domain.repository

import com.simbiri.domain.model.account.AccountDeletionPlan
import com.simbiri.domain.model.account.CommunityInvolvement
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Operations that span everything stored about one user.
 */
interface AccountRepository {

    suspend fun getDeletionPlan(
        userId: UserId,
    ): ResultType<AccountDeletionPlan, DataError>

    /**
     * Permanently removes all personal data in one transaction.
     *
     * The user row is removed too, unless therapy content refers to it. In
     * that case only an inactive row without personal details remains.
     * Returns Conflict while the plan has blocking communities.
     */
    suspend fun deleteAccount(
        userId: UserId,
    ): ResultType<Unit, DataError>

    suspend fun getCommunityInvolvement(
        userId: UserId,
    ): ResultType<List<CommunityInvolvement>, DataError>
}
