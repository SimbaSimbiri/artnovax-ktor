package com.simbiri.data.repository

import com.simbiri.data.database.entity.auth.EmailCodeTable
import com.simbiri.data.database.entity.auth.EmailVerificationCodeTable
import com.simbiri.data.database.entity.auth.PasswordResetCodeTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.auth.EmailCodePurpose
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.EmailCodeRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.time.Duration

class EmailCodeRepoImpl(
    private val db: Database,
) : EmailCodeRepository {

    override suspend fun saveCode(
        purpose: EmailCodePurpose,
        userId: UserId,
        codeHash: String,
        requestedAt: Timestamp,
        expiresAt: Timestamp,
    ): ResultType<Boolean, DataError> = query("saveEmailCode", userId) {
        val codes = tableFor(purpose)

        val stored = codes.lock(userId)

        if (stored == null) {
            codes.insert { row ->
                row[codes.userId] = userId.value
                row[codes.codeHash] = codeHash
                row[codes.expiresAt] = expiresAt
                row[codes.failedAttempts] = 0
                row[codes.requestedAt] = requestedAt
                row[codes.windowStartedAt] = requestedAt
                row[codes.requestsInWindow] = 1
            }
            return@query true
        }

        val isNewWindow = stored[codes.windowStartedAt] <= requestedAt - REQUEST_WINDOW
        val requests = if (isNewWindow) 0 else stored[codes.requestsInWindow]
        val isTooSoon = stored[codes.requestedAt] > requestedAt - MIN_REQUEST_INTERVAL

        if (isTooSoon || requests >= MAX_REQUESTS_PER_WINDOW) {
            return@query false
        }

        codes.update({ codes.userId eq userId.value }) { row ->
            row[codes.codeHash] = codeHash
            row[codes.expiresAt] = expiresAt
            row[codes.failedAttempts] = 0
            row[codes.requestedAt] = requestedAt
            if (isNewWindow) row[codes.windowStartedAt] = requestedAt
            row[codes.requestsInWindow] = requests + 1
        }
        true
    }

    override suspend fun startAttempt(
        purpose: EmailCodePurpose,
        userId: UserId,
        attemptedAt: Timestamp,
    ): ResultType<String?, DataError> = query("startEmailCodeAttempt", userId) {
        val codes = tableFor(purpose)

        val stored = codes.lock(userId)?.takeIf { row ->
            row[codes.expiresAt] > attemptedAt &&
                    row[codes.failedAttempts] < MAX_ATTEMPTS
        } ?: return@query null

        codes.update({ codes.userId eq userId.value }) { row ->
            row[codes.failedAttempts] = stored[codes.failedAttempts] + 1
        }
        stored[codes.codeHash]
    }

    /**
     * Expires the code instead of deleting the row, which still counts the
     * emails sent recently.
     */
    override suspend fun consumeCode(
        purpose: EmailCodePurpose,
        userId: UserId,
        codeHash: String,
        usedAt: Timestamp,
    ): ResultType<Boolean, DataError> = query("consumeEmailCode", userId) {
        val codes = tableFor(purpose)

        codes.update({
            (codes.userId eq userId.value) and
                    (codes.codeHash eq codeHash) and
                    (codes.expiresAt greater usedAt)
        }) { row ->
            row[codes.expiresAt] = usedAt
        } == 1
    }

    private fun tableFor(
        purpose: EmailCodePurpose,
    ): EmailCodeTable = when (purpose) {
        EmailCodePurpose.PASSWORD_RESET -> PasswordResetCodeTable
        EmailCodePurpose.EMAIL_VERIFICATION -> EmailVerificationCodeTable
    }

    private fun EmailCodeTable.lock(
        userId: UserId,
    ): ResultRow? = selectAll()
        .where { this@lock.userId eq userId.value }
        .forUpdate()
        .singleOrNull()

    private suspend fun <T> query(
        operation: String,
        userId: UserId,
        block: () -> T,
    ): ResultType<T, DataError> =
        try {
            ResultType.Success(db.dbQuery { block() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultType.Failure(databaseError(operation, e, details = "userId=${userId.value}"))
        }

    private companion object {
        const val MAX_ATTEMPTS = 5
        const val MAX_REQUESTS_PER_WINDOW = 5
        val REQUEST_WINDOW: Duration = Duration.ofHours(1)
        val MIN_REQUEST_INTERVAL: Duration = Duration.ofMinutes(1)
    }
}
