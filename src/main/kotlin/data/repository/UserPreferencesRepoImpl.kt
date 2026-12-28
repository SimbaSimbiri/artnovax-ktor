package com.simbiri.data.repository

import com.simbiri.data.database.entity.analytics.AnalyticsIdentityTable
import com.simbiri.data.database.entity.preferences.ReminderSettingsTable
import com.simbiri.data.database.entity.preferences.UserAvoidedContentTable
import com.simbiri.data.database.entity.preferences.UserConsentTable
import com.simbiri.data.database.entity.progress.EmotionReadingTable
import com.simbiri.data.database.entity.progress.TherapySessionRunTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentDecision
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.model.preferences.ReminderFrequency
import com.simbiri.domain.model.preferences.ReminderSettings
import com.simbiri.domain.model.progress.EmotionSource
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inList
import org.jetbrains.exposed.sql.SqlExpressionBuilder.inSubQuery
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.batchInsert
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

class UserPreferencesRepoImpl(
    private val db: Database,
) : UserPreferencesRepository {

    override suspend fun getConsents(
        userId: UserId,
    ): ResultType<Map<ConsentType, ConsentDecision>, DataError> = query("getConsents", userId) {
        // Later decisions replace earlier ones, leaving the latest.
        loadConsentHistory(userId).associateBy { decision -> decision.type }
    }

    override suspend fun getConsentHistory(
        userId: UserId,
    ): ResultType<List<ConsentDecision>, DataError> = query("getConsentHistory", userId) {
        loadConsentHistory(userId)
    }

    override suspend fun recordConsent(
        userId: UserId,
        decision: ConsentDecision,
    ): ResultType<Unit, DataError> = query("recordConsent", userId) {
        UserConsentTable.insert { row ->
            row[UserConsentTable.userId] = userId.value
            row[consentType] = decision.type.name
            row[isGranted] = decision.isGranted
            row[decidedAt] = decision.decidedAt
        }

        if (!decision.isGranted) {
            deleteDataCollectedWith(decision.type, userId)
        }
    }

    override suspend fun getReminderSettings(
        userId: UserId,
    ): ResultType<ReminderSettings?, DataError> = query("getReminderSettings", userId) {
        ReminderSettingsTable.selectAll()
            .where { ReminderSettingsTable.userId eq userId.value }
            .singleOrNull()
            ?.let { row ->
                ReminderSettings(
                    isReminderEnabled = row[ReminderSettingsTable.isReminderEnabled],
                    frequency = ReminderFrequency.valueOf(row[ReminderSettingsTable.frequency]),
                    weeklyDay = DayOfWeek.valueOf(row[ReminderSettingsTable.weeklyDay]),
                    reminderTime = row[ReminderSettingsTable.reminderTime],
                    quietFrom = row[ReminderSettingsTable.quietFrom],
                    quietUntil = row[ReminderSettingsTable.quietUntil],
                    isNudgeEnabled = row[ReminderSettingsTable.isNudgeEnabled],
                    timeZone = ZoneId.of(row[ReminderSettingsTable.timeZone]),
                )
            }
    }

    override suspend fun saveReminderSettings(
        userId: UserId,
        settings: ReminderSettings,
    ): ResultType<Unit, DataError> = query("saveReminderSettings", userId) {
        ReminderSettingsTable.upsert { row ->
            row[ReminderSettingsTable.userId] = userId.value
            row[isReminderEnabled] = settings.isReminderEnabled
            row[frequency] = settings.frequency.name
            row[weeklyDay] = settings.weeklyDay.name
            row[reminderTime] = settings.reminderTime
            row[quietFrom] = settings.quietFrom
            row[quietUntil] = settings.quietUntil
            row[isNudgeEnabled] = settings.isNudgeEnabled
            row[timeZone] = settings.timeZone.id
            row[updatedAt] = Instant.now()
        }
        Unit
    }

    override suspend fun getAvoidedContent(
        userId: UserId,
    ): ResultType<Set<TherapyContraindication>, DataError> = query("getAvoidedContent", userId) {
        UserAvoidedContentTable.selectAll()
            .where { UserAvoidedContentTable.userId eq userId.value }
            .map { row -> TherapyContraindication.valueOf(row[UserAvoidedContentTable.contraindication]) }
            .toSet()
    }

    override suspend fun replaceAvoidedContent(
        userId: UserId,
        avoided: Set<TherapyContraindication>,
    ): ResultType<Unit, DataError> = query("replaceAvoidedContent", userId) {
        UserAvoidedContentTable.deleteWhere { UserAvoidedContentTable.userId eq userId.value }
        UserAvoidedContentTable.batchInsert(avoided) { contraindication ->
            this[UserAvoidedContentTable.userId] = userId.value
            this[UserAvoidedContentTable.contraindication] = contraindication.name
        }
        Unit
    }

    private fun loadConsentHistory(
        userId: UserId,
    ): List<ConsentDecision> =
        UserConsentTable.selectAll()
            .where { UserConsentTable.userId eq userId.value }
            .orderBy(UserConsentTable.id)
            .map { row ->
                ConsentDecision(
                    type = ConsentType.valueOf(row[UserConsentTable.consentType]),
                    isGranted = row[UserConsentTable.isGranted],
                    decidedAt = row[UserConsentTable.decidedAt],
                )
            }

    private fun deleteDataCollectedWith(
        type: ConsentType,
        userId: UserId,
    ) {
        when (type) {
            // Deletes the events as well.
            ConsentType.ANALYTICS ->
                AnalyticsIdentityTable.deleteWhere { AnalyticsIdentityTable.userId eq userId.value }

            ConsentType.CAMERA_EMOTION_SENSING, ConsentType.MICROPHONE_EMOTION_SENSING -> {
                val sources = EmotionSource.entries.filter { it.requiredConsent == type }.map { it.name }
                val runs = TherapySessionRunTable.select(TherapySessionRunTable.id)
                    .where { TherapySessionRunTable.userId eq userId.value }

                EmotionReadingTable.deleteWhere {
                    (emotionSource inList sources) and (runId inSubQuery runs)
                }
            }

            // These only decide how existing data may be used.
            ConsentType.PERSONALIZATION, ConsentType.MODEL_TRAINING -> Unit
        }
    }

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
}
