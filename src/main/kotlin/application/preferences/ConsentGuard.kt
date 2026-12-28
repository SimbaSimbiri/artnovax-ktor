package com.simbiri.application.preferences

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Refuses data the user has not agreed to share, even if a client sends it.
 */
class ConsentGuard(
    private val preferencesRepository: UserPreferencesRepository,
) {

    /**
     * Returns null when every given type is currently granted.
     */
    suspend fun check(
        userId: UserId,
        types: Set<ConsentType>,
    ): DataError? {
        val consents = when (val result = preferencesRepository.getConsents(userId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result.error
        }
        val missing = types.filter { consents[it]?.isGranted != true }

        return if (missing.isEmpty()) {
            null
        } else {
            DataError.Forbidden(
                message = "The user has not agreed to ${missing.joinToString()}. Delete this data on the device.",
                code = "CONSENT_REQUIRED",
            )
        }
    }
}
