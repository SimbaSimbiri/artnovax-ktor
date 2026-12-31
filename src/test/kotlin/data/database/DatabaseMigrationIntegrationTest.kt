package com.simbiri.data.database

import com.simbiri.data.database.entity.auth.AuthenticationCredentialTable
import com.simbiri.data.database.entity.auth.EmailVerificationCodeTable
import com.simbiri.data.database.entity.auth.PasswordResetCodeTable
import com.simbiri.data.database.entity.auth.RefreshSessionTable
import com.simbiri.data.database.entity.auth.StaffInvitationTable
import com.simbiri.data.database.entity.community.CommunityJoinRequestTable
import com.simbiri.data.database.entity.community.CommunityMemberTable
import com.simbiri.data.database.entity.community.CommunitySocialLinkTable
import com.simbiri.data.database.entity.community.CommunityTable
import com.simbiri.data.database.entity.preferences.ReminderSettingsTable
import com.simbiri.data.database.entity.preferences.UserAvoidedContentTable
import com.simbiri.data.database.entity.preferences.UserConsentTable
import com.simbiri.data.database.entity.analytics.AnalyticsEventTable
import com.simbiri.data.database.entity.analytics.AnalyticsIdentityTable
import com.simbiri.data.database.entity.progress.EmotionReadingTable
import com.simbiri.data.database.entity.progress.TherapyModuleProgressTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.entity.progress.WellbeingCheckTable
import com.simbiri.data.database.entity.safety.ContentReportTable
import com.simbiri.data.database.entity.safety.CrisisResourceTable
import com.simbiri.data.database.entity.social.SocialLinkTable
import com.simbiri.data.database.entity.social.SocialPlatformTable
import com.simbiri.data.database.entity.therapy.TherapyAssetTable
import com.simbiri.data.database.entity.therapy.TherapyModuleTable
import com.simbiri.data.database.entity.therapy.TherapySessionContraindicationTable
import com.simbiri.data.database.entity.therapy.TherapySessionCultureTagTable
import com.simbiri.data.database.entity.therapy.TherapySessionGoalTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.database.utils.seedSocialPlatforms
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.After
import org.junit.Before
import org.postgresql.ds.PGSimpleDataSource
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals

class DatabaseMigrationIntegrationTest {
    private val postgres = PostgreSQLContainer("postgres:16-alpine")

    @Before
    fun start() = postgres.start()

    @After
    fun stop() = postgres.stop()

    /**
     * When this fails, a table changed without a matching migration.
     */
    @Test
    fun `migrations create the schema the code expects`() {
        DatabaseMigrator.migrate(dataSource())
        DatabaseMigrator.migrate(dataSource())

        assertSchemaMatchesCode()
    }

    @Test
    fun `databases created before migrations are upgraded and keep their data`() {
        val platformCount = transaction(Database.connect(dataSource())) {
            SchemaUtils.create(*tablesBeforeMigrations)
            // The table objects describe today's schema; undo later migrations.
            exec("ALTER TABLE users DROP COLUMN show_social_links")
            exec("ALTER TABLE users DROP COLUMN email_verified_at")
            exec("ALTER TABLE communities DROP COLUMN show_social_links")
            exec("ALTER TABLE therapy_modules DROP COLUMN video_url")
            exec("ALTER TABLE therapy_modules DROP COLUMN breathing_guide")
            seedSocialPlatforms()
            SocialPlatformTable.selectAll().count()
        }

        DatabaseMigrator.migrate(dataSource())

        assertSchemaMatchesCode()
        transaction(Database.connect(dataSource())) {
            assertEquals(platformCount, SocialPlatformTable.selectAll().count())
        }
    }

    private fun assertSchemaMatchesCode() {
        val missingStatements = transaction(Database.connect(dataSource())) {
            SchemaUtils.statementsRequiredToActualizeScheme(
                *tablesBeforeMigrations,
                CommunityJoinRequestTable,
                TherapySessionRunTable,
                TherapyModuleProgressTable,
                WellbeingCheckTable,
                UserConsentTable,
                UserAvoidedContentTable,
                PasswordResetCodeTable,
                EmailVerificationCodeTable,
                AnalyticsIdentityTable,
                AnalyticsEventTable,
                EmotionReadingTable,
                ReminderSettingsTable,
                CrisisResourceTable,
                ContentReportTable,
                StaffInvitationTable,
                withLogs = false,
            )
        }

        assertEquals(emptyList(), missingStatements)
    }

    private fun dataSource() = PGSimpleDataSource().apply {
        setURL(postgres.jdbcUrl)
        user = postgres.username
        password = postgres.password
    }

    private val tablesBeforeMigrations = arrayOf(
        UserTable,
        AuthenticationCredentialTable,
        RefreshSessionTable,
        SocialPlatformTable,
        SocialLinkTable,
        CommunityTable,
        CommunityMemberTable,
        CommunitySocialLinkTable,
        TherapySessionTable,
        TherapyModuleTable,
        TherapyAssetTable,
        TherapySessionGoalTable,
        TherapySessionContraindicationTable,
        TherapySessionCultureTagTable,
    )
}
