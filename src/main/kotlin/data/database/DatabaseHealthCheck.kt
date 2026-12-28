package com.simbiri.data.database

import com.simbiri.data.database.utils.dbQuery
import com.simbiri.domain.health.DatabaseHealth
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.transactions.TransactionManager
import org.slf4j.LoggerFactory

class DatabaseHealthCheck(
    private val db: Database,
) : DatabaseHealth {
    private val log = LoggerFactory.getLogger(DatabaseHealthCheck::class.java)

    override suspend fun isReachable(): Boolean =
        try {
            db.dbQuery { TransactionManager.current().exec("SELECT 1") }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.error("Database health check failed.", e)
            false
        }
}
