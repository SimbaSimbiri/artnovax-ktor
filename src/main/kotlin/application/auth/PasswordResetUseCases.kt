package com.simbiri.application.auth

import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.email.EmailSender
import com.simbiri.domain.model.auth.EmailCodePurpose
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.auth.PasswordPolicy
import com.simbiri.domain.repository.AuthenticationCredentialMutationRepository
import com.simbiri.domain.repository.AuthenticationCredentialRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import org.slf4j.LoggerFactory
import java.time.Clock

/**
 * Emails a single-use code to the owner of an account.
 *
 * There is no result, because callers must not learn whether an account
 * exists. Failures are only logged.
 */
class RequestPasswordResetUseCase(
    private val userRepository: UserRepository,
    private val credentialRepository: AuthenticationCredentialRepository,
    private val emailCodes: EmailCodes,
    private val emailSender: EmailSender,
) {
    private val log = LoggerFactory.getLogger(RequestPasswordResetUseCase::class.java)

    suspend operator fun invoke(
        emailAddress: String,
    ) {
        val user = when (val result = userRepository.getUserByEmailAddress(emailAddress)) {
            is ResultType.Success -> result.data.takeIf { it.isActive }
            is ResultType.Failure -> {
                if (result.error is DataError.DatabaseError) log.error("Password reset failed. ${result.error}")
                null
            }
        }
        val userId = user?.id ?: return

        if (credentialRepository.getCredentialByUserId(userId) is ResultType.Failure) {
            return
        }

        when (val issued = emailCodes.issue(EmailCodePurpose.PASSWORD_RESET, userId)) {
            is ResultType.Failure -> log.error("Password reset failed. ${issued.error}")
            is ResultType.Success -> when (val code = issued.data) {
                null -> log.info("Password reset ignored because of too many requests. userId=${userId.value}")
                else -> send(userId, codeEmail(user.emailAddress, code))
            }
        }
    }

    private suspend fun send(
        userId: UserId,
        message: EmailMessage,
    ) {
        val result = emailSender.send(message)

        if (result is ResultType.Failure) {
            log.error("Password reset email was not sent. userId=${userId.value}, ${result.error}")
        }
    }

    private fun codeEmail(
        to: String,
        code: String,
    ) = EmailMessage(
        to = to,
        subject = "Reset your ArtNovaX password",
        text = """
            Your ArtNovaX password reset code is:

            $code

            Enter it in the app within ${EmailCodes.LIFETIME.toMinutes()} minutes. It works once.

            If you did not ask for this, you can ignore this email. Your password has not changed.
            Never share this code. ArtNovaX will not ask you for it.
        """.trimIndent(),
    )
}

/**
 * Sets a new password with an emailed code and signs out every device. Using
 * the code also proves that the user can read the address.
 */
class ResetPasswordUseCase(
    private val userRepository: UserRepository,
    private val credentialRepository: AuthenticationCredentialRepository,
    private val credentialMutationRepository: AuthenticationCredentialMutationRepository,
    private val emailCodes: EmailCodes,
    private val passwordHasher: PasswordHasher,
    private val emailSender: EmailSender,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(ResetPasswordUseCase::class.java)

    /**
     * The caller owns newPassword and must clear it.
     */
    suspend operator fun invoke(
        emailAddress: String,
        code: String,
        newPassword: CharArray,
    ): ResultType<Unit, DataError> {
        // Checked first so that a weak password does not use up an attempt.
        PasswordPolicy.validateForCredentialCreation(newPassword)?.let { error ->
            return ResultType.Failure(error)
        }

        val user = when (val result = userRepository.getUserByEmailAddress(emailAddress)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result.withoutRevealingAccount()
        }
        val userId = user.id?.takeIf { user.isActive } ?: return EmailCodes.INVALID_CODE
        val now = clock.instant()

        val matched = when (val result = emailCodes.check(EmailCodePurpose.PASSWORD_RESET, userId, code)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        val credential = when (val result = credentialRepository.getCredentialByUserId(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result.withoutRevealingAccount()
        }
        val newPasswordHash = passwordHasher.hash(newPassword)

        when (val result = emailCodes.consume(matched)) {
            is ResultType.Success -> Unit
            is ResultType.Failure -> return result
        }

        val replaced = credentialMutationRepository.replacePasswordAndIncrementSessionVersion(
            userId = userId,
            expectedPasswordHash = credential.passwordHash,
            expectedSessionVersion = credential.sessionVersion,
            passwordHash = newPasswordHash,
            passwordAlgorithm = passwordHasher.algorithm,
            passwordUpdatedAt = now,
        )
        if (replaced is ResultType.Failure) {
            return replaced
        }

        val verified = userRepository.markEmailVerified(userId, now)
        if (verified is ResultType.Failure) {
            log.error("Email was not marked as verified. ${verified.error}")
        }

        val notice = emailSender.send(changedEmail(user.emailAddress))
        if (notice is ResultType.Failure) {
            log.error("Password change notice was not sent. userId=${userId.value}, ${notice.error}")
        }

        return ResultType.Success(Unit)
    }

    private fun ResultType.Failure<DataError>.withoutRevealingAccount(): ResultType.Failure<DataError> =
        if (error is DataError.DatabaseError) this else EmailCodes.INVALID_CODE

    private fun changedEmail(
        to: String,
    ) = EmailMessage(
        to = to,
        subject = "Your ArtNovaX password was changed",
        text = """
            Your ArtNovaX password was just changed and all devices were signed out.

            If this was not you, reset your password again now and make sure nobody else can read your email.
        """.trimIndent(),
    )
}
