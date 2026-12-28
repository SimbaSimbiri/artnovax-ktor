package com.simbiri.domain.repository

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentDecision
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.model.preferences.ReminderSettings
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

interface UserPreferencesRepository {

    /**
     * Returns the latest decision for each type the user has decided on.
     */
    suspend fun getConsents(
        userId: UserId,
    ): ResultType<Map<ConsentType, ConsentDecision>, DataError>

    /**
     * Returns every decision, oldest first.
     */
    suspend fun getConsentHistory(
        userId: UserId,
    ): ResultType<List<ConsentDecision>, DataError>

    /**
     * Adds a decision without removing earlier ones.
     *
     * A refusal also deletes the data that was collected with that consent,
     * in the same transaction.
     */
    suspend fun recordConsent(
        userId: UserId,
        decision: ConsentDecision,
    ): ResultType<Unit, DataError>

    /**
     * Returns null until the user saved settings.
     */
    suspend fun getReminderSettings(
        userId: UserId,
    ): ResultType<ReminderSettings?, DataError>

    suspend fun saveReminderSettings(
        userId: UserId,
        settings: ReminderSettings,
    ): ResultType<Unit, DataError>

    suspend fun getAvoidedContent(
        userId: UserId,
    ): ResultType<Set<TherapyContraindication>, DataError>

    suspend fun replaceAvoidedContent(
        userId: UserId,
        avoided: Set<TherapyContraindication>,
    ): ResultType<Unit, DataError>
}
