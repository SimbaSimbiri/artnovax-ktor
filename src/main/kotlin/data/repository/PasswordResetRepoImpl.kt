package com.simbiri.data.repository

import com.simbiri.data.database.entity.auth.PasswordResetCodeTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.repository.PasswordResetRepository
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

class PasswordResetRepoImpl(
    private val db: Database,
) : PasswordResetRepository {

    override suspend fun saveCode(
        userId: UserId,
        codeHash: String,
        requestedAt: Timestamp,
        expiresAt: Timestamp,
    ): ResultType<Boolean, DataError> = query("savePasswordResetCode", userId) {
        val stored = lock(userId)

        if (stored == null) {
            PasswordResetCodeTable.insert { row ->
                row[PasswordResetCodeTable.userId] = userId.value
                row[PasswordResetCodeTable.codeHash] = codeHash
                row[PasswordResetCodeTable.expiresAt] = expiresAt
                row[failedAttempts] = 0
                row[PasswordResetCodeTable.requestedAt] = requestedAt
                row[windowStartedAt] = requestedAt
                row[requestsInWindow] = 1
            }
            return@query true
        }

        val isNewWindow = stored[PasswordResetCodeTable.windowStartedAt] <= requestedAt - REQUEST_WINDOW
        val requests = if (isNewWindow) 0 else stored[PasswordResetCodeTable.requestsInWindow]
        val isTooSoon = stored[PasswordResetCodeTable.requestedAt] > requestedAt - MIN_REQUEST_INTERVAL

        if (isTooSoon || requests >= MAX_REQUESTS_PER_WINDOW) {
            return@query false
        }

        PasswordResetCodeTable.update({ PasswordResetCodeTable.userId eq userId.value }) { row ->
            row[PasswordResetCodeTable.codeHash] = codeHash
            row[PasswordResetCodeTable.expiresAt] = expiresAt
            row[failedAttempts] = 0
            row[PasswordResetCodeTable.requestedAt] = requestedAt
            if (isNewWindow) row[windowStartedAt] = requestedAt
            row[requestsInWindow] = requests + 1
        }
        true
    }

    override suspend fun startAttempt(
        userId: UserId,
        attemptedAt: Timestamp,
    ): ResultType<String?, DataError> = query("startPasswordResetAttempt", userId) {
        val stored = lock(userId)?.takeIf { row ->
            row[PasswordResetCodeTable.expiresAt] > attemptedAt &&
                    row[PasswordResetCodeTable.failedAttempts] < MAX_ATTEMPTS
        } ?: return@query null

        PasswordResetCodeTable.update({ PasswordResetCodeTable.userId eq userId.value }) { row ->
            row[failedAttempts] = stored[failedAttempts] + 1
        }
        stored[PasswordResetCodeTable.codeHash]
    }

    /**
     * Expires the code instead of deleting the row, which still counts the
     * emails sent recently.
     */
    override suspend fun consumeCode(
        userId: UserId,
        codeHash: String,
        usedAt: Timestamp,
    ): ResultType<Boolean, DataError> = query("consumePasswordResetCode", userId) {
        PasswordResetCodeTable.update({
            (PasswordResetCodeTable.userId eq userId.value) and
                    (PasswordResetCodeTable.codeHash eq codeHash) and
                    (PasswordResetCodeTable.expiresAt greater usedAt)
        }) { row ->
            row[expiresAt] = usedAt
        } == 1
    }

    private fun lock(
        userId: UserId,
    ): ResultRow? = PasswordResetCodeTable.selectAll()
        .where { PasswordResetCodeTable.userId eq userId.value }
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
