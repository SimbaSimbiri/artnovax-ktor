package com.simbiri.application.therapy.asset

import com.simbiri.application.therapy.context.TherapyContentContextLoader
import com.simbiri.domain.model.common.TherapyAssetId
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.policy.therapy.TherapyContentAccessPolicy
import com.simbiri.domain.policy.therapy.TherapyContentLifecyclePolicy
import com.simbiri.domain.repository.TherapyAssetRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Takes a file out of a draft.
 */
class RemoveTherapyAssetUseCase(
    private val contextLoader: TherapyContentContextLoader,
    private val therapyAssetRepository: TherapyAssetRepository,
    private val unusedMediaCleaner: UnusedMediaCleaner,
) {

    suspend operator fun invoke(
        actorId: UserId,
        therapySessionId: TherapySessionId,
        therapyAssetId: TherapyAssetId,
    ): ResultType<Unit, DataError> {
        val context = when (val result = contextLoader.load(actorId, therapySessionId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        TherapyContentAccessPolicy.validateCanManageDraft(
            actor = context.actor,
            session = context.session,
            operation = "remove therapy asset",
        )?.let { error -> return ResultType.Failure(error) }

        TherapyContentLifecyclePolicy.validateContentMutationAllowed(context.session)?.let { error ->
            return ResultType.Failure(error)
        }

        return when (val removed = therapyAssetRepository.removeAsset(therapySessionId, therapyAssetId)) {
            is ResultType.Success -> {
                unusedMediaCleaner.clean(listOf(removed.data))
                ResultType.Success(Unit)
            }

            is ResultType.Failure -> removed
        }
    }
}
