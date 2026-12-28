package com.simbiri.application.preferences

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentDecision
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

class GetConsentsUseCase(
    private val preferencesRepository: UserPreferencesRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<Map<ConsentType, ConsentDecision>, DataError> =
        preferencesRepository.getConsents(userId)
}

class DecideConsentUseCase(
    private val preferencesRepository: UserPreferencesRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
        type: ConsentType,
        isGranted: Boolean,
    ): ResultType<ConsentDecision, DataError> {
        val decision = ConsentDecision(type, isGranted, decidedAt = clock.instant())

        return when (val result = preferencesRepository.recordConsent(userId, decision)) {
            is ResultType.Success -> ResultType.Success(decision)
            is ResultType.Failure -> result
        }
    }
}

class GetAvoidedContentUseCase(
    private val preferencesRepository: UserPreferencesRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<Set<TherapyContraindication>, DataError> =
        preferencesRepository.getAvoidedContent(userId)
}

class UpdateAvoidedContentUseCase(
    private val preferencesRepository: UserPreferencesRepository,
) {

    suspend operator fun invoke(
        userId: UserId,
        avoided: Set<TherapyContraindication>,
    ): ResultType<Set<TherapyContraindication>, DataError> =
        when (val result = preferencesRepository.replaceAvoidedContent(userId, avoided)) {
            is ResultType.Success -> ResultType.Success(avoided)
            is ResultType.Failure -> result
        }
}
