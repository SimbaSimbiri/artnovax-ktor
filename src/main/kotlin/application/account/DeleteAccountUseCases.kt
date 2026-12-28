package com.simbiri.application.account

import com.simbiri.application.auth.CurrentPasswordVerifier
import com.simbiri.domain.model.account.AccountDeletionPlan
import com.simbiri.domain.model.auth.PasswordChangeError
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.AccountRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Lets the client explain the consequences before the user confirms.
 */
class GetAccountDeletionPlanUseCase(
    private val accountRepository: AccountRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<AccountDeletionPlan, DataError> = accountRepository.getDeletionPlan(userId)
}

/**
 * Deletes the user's own account after confirming their password, so that an
 * unlocked phone or stolen token is not enough.
 */
class DeleteAccountUseCase(
    private val passwordVerifier: CurrentPasswordVerifier,
    private val accountRepository: AccountRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
        currentPassword: CharArray,
    ): ResultType<Unit, PasswordChangeError> {
        when (val result = passwordVerifier.verify(userId, currentPassword)) {
            is ResultType.Success -> Unit
            is ResultType.Failure -> return result
        }

        return when (val result = accountRepository.deleteAccount(userId)) {
            is ResultType.Success -> result
            is ResultType.Failure -> ResultType.Failure(PasswordChangeError.DataFailure(result.error))
        }
    }
}
