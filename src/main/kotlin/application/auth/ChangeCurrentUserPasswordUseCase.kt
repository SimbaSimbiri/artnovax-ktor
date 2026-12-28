package com.simbiri.application.auth

import com.simbiri.domain.model.auth.PasswordChangeError
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.auth.PasswordPolicy
import com.simbiri.domain.repository.AuthenticationCredentialMutationRepository
import com.simbiri.domain.repository.AuthenticationCredentialRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock
import java.time.Instant

/**
 * Changes the password belonging to an authenticated active user.
 *
 * The existing password must be verified before the credential is replaced.
 * The caller owns both supplied arrays and must clear them after invocation.
 */
class ChangeCurrentUserPasswordUseCase(
    userRepository: UserRepository,
    credentialRepository: AuthenticationCredentialRepository,
    private val credentialMutationRepository: AuthenticationCredentialMutationRepository,
    private val passwordHasher: PasswordHasher,
    private val clock: Clock,
) {
    private val passwordVerifier = CurrentPasswordVerifier(
        userRepository = userRepository,
        credentialRepository = credentialRepository,
        credentialMutationRepository = credentialMutationRepository,
        passwordHasher = passwordHasher,
        clock = clock,
    )

    suspend operator fun invoke(
        authenticatedUserId: UserId,
        currentPassword: CharArray,
        newPassword: CharArray,
    ): ResultType<Unit, PasswordChangeError> {
        if (currentPassword.isEmpty()) {
            return failure(
                PasswordChangeError.InvalidCurrentPassword
            )
        }

        PasswordPolicy.validateForCredentialCreation(
            newPassword
        )?.let { error ->
            return failure(
                PasswordChangeError.ValidationFailure(error)
            )
        }

        val credential = when (val result = passwordVerifier.verify(authenticatedUserId, currentPassword)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val changedAt = Instant.now(clock)
        val currentPasswordCopy = currentPassword.copyOf()
        val newPasswordCopy = newPassword.copyOf()

        try {
            /*
             * The current password has already been verified, so direct
             * comparison safely prevents replacing it with the same value.
             */
            if (currentPasswordCopy.contentEquals(
                    newPasswordCopy
                )
            ) {
                return failure(
                    PasswordChangeError.NewPasswordMatchesCurrent
                )
            }

            val newPasswordHash = passwordHasher.hash(
                newPasswordCopy
            )

            return when (val updateResult = credentialMutationRepository.replacePasswordAndIncrementSessionVersion(
                    userId = authenticatedUserId,
                    expectedPasswordHash = credential.passwordHash,
                    expectedSessionVersion = credential.sessionVersion,
                    passwordHash = newPasswordHash,
                    passwordAlgorithm = passwordHasher.algorithm,
                    passwordUpdatedAt = changedAt,
                )) {
                is ResultType.Success -> ResultType.Success(Unit)

                is ResultType.Failure -> dataFailure(
                    updateResult.error
                )
            }
        } catch (_: Exception) {
            return dataFailure(
                DataError.UnknownError(
                    cause = "Password-change cryptographic operation failed."
                )
            )
        } finally {
            currentPasswordCopy.fill('\u0000')
            newPasswordCopy.fill('\u0000')
        }
    }

    private fun failure(
        error: PasswordChangeError,
    ): ResultType<Unit, PasswordChangeError> = ResultType.Failure(error)

    private fun dataFailure(
        error: DataError,
    ): ResultType<Unit, PasswordChangeError> = failure(
        PasswordChangeError.DataFailure(error)
    )
}
