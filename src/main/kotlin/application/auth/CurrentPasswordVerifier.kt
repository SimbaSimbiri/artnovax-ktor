package com.simbiri.application.auth

import com.simbiri.domain.model.auth.AuthenticationAttemptMutationResult
import com.simbiri.domain.model.auth.AuthenticationCredential
import com.simbiri.domain.model.auth.PasswordChangeError
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.AuthenticationCredentialMutationRepository
import com.simbiri.domain.repository.AuthenticationCredentialRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

/**
 * Confirms the password of a signed-in user before a sensitive change.
 *
 * Failed attempts count towards the same temporary lock as failed logins.
 * The caller owns the supplied array and must clear it.
 */
class CurrentPasswordVerifier(
    private val userRepository: UserRepository,
    private val credentialRepository: AuthenticationCredentialRepository,
    private val credentialMutationRepository: AuthenticationCredentialMutationRepository,
    private val passwordHasher: PasswordHasher,
    private val clock: Clock,
) {

    /**
     * Returns the credential the password was verified against.
     */
    suspend fun verify(
        userId: UserId,
        currentPassword: CharArray,
    ): ResultType<AuthenticationCredential, PasswordChangeError> {
        if (currentPassword.isEmpty()) {
            return ResultType.Failure(PasswordChangeError.InvalidCurrentPassword)
        }

        val user = when (val result = userRepository.getUserById(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return dataFailure(result.error)
        }

        if (!user.isActive) {
            return dataFailure(
                DataError.Forbidden("Password confirmation failed. The authenticated account is inactive.")
            )
        }

        val credential = when (val result = credentialRepository.getCredentialByUserId(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return dataFailure(result.error)
        }

        if (credential.passwordAlgorithm != passwordHasher.algorithm) {
            return dataFailure(
                DataError.UnknownError("Credential uses an unsupported password-hash algorithm.")
            )
        }

        val attemptedAt = clock.instant()

        if (credential.isLockedAt(attemptedAt)) {
            return ResultType.Failure(PasswordChangeError.TemporarilyLocked)
        }

        val workingPassword = currentPassword.copyOf()
        val matches = try {
            passwordHasher.verify(password = workingPassword, encodedHash = credential.passwordHash)
        } catch (_: Exception) {
            return dataFailure(DataError.UnknownError("Password verification failed unexpectedly."))
        } finally {
            workingPassword.fill('\u0000')
        }

        if (matches) {
            return ResultType.Success(credential)
        }

        val attempt = credentialMutationRepository.recordFailedLoginAttempt(
            userId = userId,
            expectedPasswordHash = credential.passwordHash,
            expectedSessionVersion = credential.sessionVersion,
            attemptedAt = attemptedAt,
        )

        return when (attempt) {
            is ResultType.Failure -> dataFailure(attempt.error)
            is ResultType.Success -> ResultType.Failure(
                if (attempt.data == AuthenticationAttemptMutationResult.TemporarilyLocked) {
                    PasswordChangeError.TemporarilyLocked
                } else {
                    PasswordChangeError.InvalidCurrentPassword
                }
            )
        }
    }

    private fun dataFailure(
        error: DataError,
    ) = ResultType.Failure(PasswordChangeError.DataFailure(error))
}
