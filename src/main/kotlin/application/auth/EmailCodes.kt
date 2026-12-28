package com.simbiri.application.auth

import com.simbiri.domain.model.auth.EmailCodePurpose
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.EmailCodeRepository
import com.simbiri.domain.security.PasswordHasher
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration

/**
 * Issues and checks the single-use codes sent by email. Only their hashes
 * are stored.
 */
class EmailCodes(
    private val repository: EmailCodeRepository,
    private val passwordHasher: PasswordHasher,
    private val clock: Clock,
) {
    private val random = SecureRandom()

    /**
     * Returns a new code, or null when the user requested codes too often.
     */
    suspend fun issue(
        purpose: EmailCodePurpose,
        userId: UserId,
    ): ResultType<String?, DataError> {
        val code = random.nextInt(CODE_BOUND).toString().padStart(CODE_LENGTH, '0')
        val now = clock.instant()
        val saved = repository.saveCode(
            purpose = purpose,
            userId = userId,
            codeHash = passwordHasher.hash(code.toCharArray()),
            requestedAt = now,
            expiresAt = now + LIFETIME,
        )

        return when (saved) {
            is ResultType.Success -> ResultType.Success(code.takeIf { saved.data })
            is ResultType.Failure -> saved
        }
    }

    /**
     * Returns the matched code for consume, or a ValidationError.
     */
    suspend fun check(
        purpose: EmailCodePurpose,
        userId: UserId,
        code: String,
    ): ResultType<MatchedCode, DataError> {
        val codeHash = when (val result = repository.startAttempt(purpose, userId, clock.instant())) {
            is ResultType.Success -> result.data ?: return INVALID_CODE
            is ResultType.Failure -> return result
        }

        return if (passwordHasher.verify(code.trim().toCharArray(), codeHash)) {
            ResultType.Success(MatchedCode(purpose, userId, codeHash))
        } else {
            INVALID_CODE
        }
    }

    /**
     * Uses up the code. Of several simultaneous uses, only one succeeds.
     */
    suspend fun consume(
        code: MatchedCode,
    ): ResultType<Unit, DataError> =
        when (val result = repository.consumeCode(code.purpose, code.userId, code.hash, clock.instant())) {
            is ResultType.Success -> if (result.data) ResultType.Success(Unit) else INVALID_CODE
            is ResultType.Failure -> result
        }

    class MatchedCode internal constructor(
        internal val purpose: EmailCodePurpose,
        internal val userId: UserId,
        internal val hash: String,
    )

    companion object {
        private const val CODE_LENGTH = 8
        private const val CODE_BOUND = 100_000_000
        val LIFETIME: Duration = Duration.ofMinutes(15)

        val INVALID_CODE = ResultType.Failure(
            DataError.ValidationError("The code is wrong or has expired. Request a new one if needed.")
        )
    }
}
