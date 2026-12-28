package com.simbiri.data.database

import org.flywaydb.core.Flyway
import javax.sql.DataSource

/**
 * Applies the SQL files in resources/db/migration that have not run yet.
 *
 * Databases created before migrations existed have tables but no history.
 * They are registered at version 0, so every migration also runs there. V1
 * therefore only creates what is missing.
 */
object DatabaseMigrator {

    fun migrate(
        dataSource: DataSource,
    ) {
        Flyway.configure()
            .dataSource(dataSource)
            .locations("classpath:db/migration")
            .baselineOnMigrate(true)
            .baselineVersion("0")
            .load()
            .migrate()
    }
}
