package com.simbiri.domain.repository

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

interface PasswordResetRepository {

    /**
     * Stores a new code in place of any earlier one. Returns false, and
     * changes nothing, when the user requested codes too often.
     */
    suspend fun saveCode(
        userId: UserId,
        codeHash: String,
        requestedAt: Timestamp,
        expiresAt: Timestamp,
    ): ResultType<Boolean, DataError>

    /**
     * Counts an attempt and returns the hash to check it against, or null
     * without a usable code. Counting first means that parallel guesses
     * cannot exceed the limit.
     */
    suspend fun startAttempt(
        userId: UserId,
        attemptedAt: Timestamp,
    ): ResultType<String?, DataError>

    /**
     * Uses up the code. Returns false when it was already used or replaced.
     */
    suspend fun consumeCode(
        userId: UserId,
        codeHash: String,
        usedAt: Timestamp,
    ): ResultType<Boolean, DataError>
}
