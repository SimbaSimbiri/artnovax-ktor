package com.simbiri.application.auth

import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.email.EmailSender
import com.simbiri.domain.model.auth.AcceptedInvitation
import com.simbiri.domain.model.auth.StaffInvitation
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.policy.user.EmailAddressNormalizer
import com.simbiri.domain.policy.user.UserPolicy
import com.simbiri.domain.repository.StaffInvitationRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import org.slf4j.LoggerFactory
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.util.UUID

/**
 * Lets administrators invite staff, who could otherwise only register as
 * regular users.
 */
class ManageStaffInvitationsUseCase(
    private val userRepository: UserRepository,
    private val invitationRepository: StaffInvitationRepository,
    private val passwordHasher: PasswordHasher,
    private val emailSender: EmailSender,
    private val clock: Clock,
) {
    private val random = SecureRandom()
    private val log = LoggerFactory.getLogger(ManageStaffInvitationsUseCase::class.java)

    suspend fun getAll(
        actorId: UserId,
    ): ResultType<List<StaffInvitation>, DataError> =
        authorized(actorId) { invitationRepository.getAll(clock.instant()) }

    /**
     * Emails a code. Inviting someone again replaces the earlier code.
     */
    suspend fun invite(
        actorId: UserId,
        emailAddress: String,
        type: UserType,
    ): ResultType<StaffInvitation, DataError> = authorized(actorId) {
        val normalized = EmailAddressNormalizer.normalize(emailAddress)

        problemWith(normalized, type)?.let { return@authorized ResultType.Failure(it) }

        val now = clock.instant()
        val invitation = StaffInvitation(
            id = UUID.randomUUID(),
            emailAddress = normalized,
            type = type,
            createdAt = now,
            expiresAt = now + LIFETIME,
        )
        val code = random.nextInt(CODE_BOUND).toString().padStart(CODE_LENGTH, '0')

        val saved = invitationRepository.save(invitation, passwordHasher.hash(code.toCharArray()))
        if (saved is ResultType.Failure) return@authorized saved

        when (val sent = emailSender.send(invitationEmail(invitation, code))) {
            is ResultType.Success -> {
                log.info("Staff invited. actorId={}, invitationId={}, type={}", actorId.value, invitation.id, type)
                ResultType.Success(invitation)
            }

            is ResultType.Failure -> {
                // Nobody knows its code.
                invitationRepository.delete(invitation.id)
                sent
            }
        }
    }

    suspend fun withdraw(
        actorId: UserId,
        id: UUID,
    ): ResultType<Unit, DataError> = authorized(actorId) {
        invitationRepository.delete(id).also { result ->
            if (result is ResultType.Success) {
                log.info("Staff invitation withdrawn. actorId={}, invitationId={}", actorId.value, id)
            }
        }
    }

    private suspend fun problemWith(
        emailAddress: String,
        type: UserType,
    ): DataError? {
        if (type == UserType.REGULAR) {
            return DataError.ValidationError("Regular users register without an invitation.")
        }
        if (!UserPolicy.isEmailAddress(emailAddress)) {
            return DataError.ValidationError("Email address has an invalid format.")
        }

        return when (val existing = userRepository.getUserByEmailAddress(emailAddress)) {
            is ResultType.Success -> DataError.Conflict("An account already uses this email address. Change its type instead.")
            is ResultType.Failure -> existing.error.takeUnless { it is DataError.NotFound }
        }
    }

    private suspend fun <T> authorized(
        actorId: UserId,
        action: suspend () -> ResultType<T, DataError>,
    ): ResultType<T, DataError> =
        when (val result = userRepository.getUserById(actorId)) {
            is ResultType.Success -> if (result.data.isActive && result.data.canAssignUserTypes) {
                action()
            } else {
                ResultType.Failure(DataError.Forbidden("Only administrators may invite staff."))
            }

            is ResultType.Failure -> result
        }

    private fun invitationEmail(
        invitation: StaffInvitation,
        code: String,
    ) = EmailMessage(
        to = invitation.emailAddress,
        subject = "You are invited to the ArtNovaX team",
        text = """
            You are invited to join ArtNovaX as ${invitation.type.title()}. Your invitation code is:

            $code

            1. Open the ArtNovaX app and choose Create account.
            2. Choose I have an invitation code, and enter the code.
            3. Use this email address for your account.

            The code works once, within ${LIFETIME.toDays()} days. Please do not share it.

            If you did not expect this, you can ignore this email.
        """.trimIndent(),
    )

    private fun UserType.title(): String = when (this) {
        UserType.REGULAR -> error("Regular users need no invitation.")
        UserType.POST_MODERATOR -> "a post moderator"
        UserType.EVENTS_MODERATOR -> "an events moderator"
        UserType.PSYCHOLOGIST -> "a psychologist"
        UserType.ADMIN_EXEC -> "an administrator"
        UserType.DEV -> "a developer"
    }

    private companion object {
        const val CODE_LENGTH = 8
        const val CODE_BOUND = 100_000_000
        val LIFETIME: Duration = Duration.ofDays(7)
    }
}

/**
 * Checks an invitation code without using it up, so that mistakes elsewhere
 * in the registration can still be corrected.
 */
class CheckStaffInvitationUseCase(
    private val invitationRepository: StaffInvitationRepository,
    private val passwordHasher: PasswordHasher,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        emailAddress: String,
        code: String,
    ): ResultType<AcceptedInvitation, DataError> {
        val normalized = EmailAddressNormalizer.normalize(emailAddress)
        val invitation = when (val result = invitationRepository.startAttempt(normalized, clock.instant())) {
            is ResultType.Success -> result.data ?: return ResultType.Failure(INVALID_INVITATION)
            is ResultType.Failure -> return result
        }

        return if (passwordHasher.verify(code.trim().toCharArray(), invitation.codeHash)) {
            ResultType.Success(invitation)
        } else {
            ResultType.Failure(INVALID_INVITATION)
        }
    }

    private companion object {
        val INVALID_INVITATION = DataError.ValidationError(
            "The invitation code is wrong, has expired, or belongs to another email address."
        )
    }
}
