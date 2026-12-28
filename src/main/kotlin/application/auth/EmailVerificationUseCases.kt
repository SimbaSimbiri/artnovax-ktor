package com.simbiri.application.auth

import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.email.EmailSender
import com.simbiri.domain.model.auth.EmailCodePurpose
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

/**
 * Emails a code that proves the user can read the address they registered.
 */
class SendEmailVerificationUseCase(
    private val userRepository: UserRepository,
    private val emailCodes: EmailCodes,
    private val emailSender: EmailSender,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<Unit, DataError> {
        val user = when (val result = userRepository.getUserById(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        if (user.isEmailVerified) {
            return ResultType.Failure(DataError.Conflict("This email address is already verified."))
        }

        val code = when (val result = emailCodes.issue(EmailCodePurpose.EMAIL_VERIFICATION, userId)) {
            is ResultType.Success -> result.data ?: return ResultType.Failure(
                DataError.Conflict("Codes were requested too often. Use the last one, or try again later.")
            )

            is ResultType.Failure -> return result
        }

        return emailSender.send(
            EmailMessage(
                to = user.emailAddress,
                subject = "Confirm your email for ArtNovaX",
                text = """
                    Welcome to ArtNovaX! Your confirmation code is:

                    $code

                    Enter it in the app within ${EmailCodes.LIFETIME.toMinutes()} minutes. You can request a new one there.

                    If you did not create an ArtNovaX account, you can ignore this email.
                """.trimIndent(),
            )
        )
    }
}

class ConfirmEmailVerificationUseCase(
    private val userRepository: UserRepository,
    private val emailCodes: EmailCodes,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
        code: String,
    ): ResultType<Unit, DataError> {
        val matched = when (val result = emailCodes.check(EmailCodePurpose.EMAIL_VERIFICATION, userId, code)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        return when (val result = emailCodes.consume(matched)) {
            is ResultType.Success -> userRepository.markEmailVerified(userId, clock.instant())
            is ResultType.Failure -> result
        }
    }
}
