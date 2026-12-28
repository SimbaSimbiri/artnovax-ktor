package com.simbiri.application.therapy.session

import com.simbiri.application.therapy.context.TherapyContentContextLoader
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.therapy.TherapyAsset
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.policy.therapy.TherapyContentAccessPolicy
import com.simbiri.domain.policy.therapy.TherapyContentLifecyclePolicy
import com.simbiri.domain.policy.therapy.TherapyContentPolicy
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

/**
 * Copies the latest published or archived version into an editable draft.
 *
 * The original stays available until the new version is published. Both
 * versions reference the same stored files; TherapyAssetRepository keeps a
 * replaced file for as long as any version still uses it.
 */
class CreateNextTherapyVersionUseCase(
    private val therapyContentRepository: TherapyContentRepository,
    private val contextLoader: TherapyContentContextLoader,
) {

    suspend operator fun invoke(
        actorId: UserId,
        therapySessionId: TherapySessionId,
    ): ResultType<CreatedTherapyVersion, DataError> {
        val context = when (val result = contextLoader.load(actorId, therapySessionId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }
        val source = context.session

        TherapyContentAccessPolicy.validateCanManageDraft(
            actor = context.actor,
            session = source,
            operation = "create a new therapy content version",
        )?.let { error ->
            return ResultType.Failure(error)
        }

        TherapyContentLifecyclePolicy.validateNewVersionAllowed(source)?.let { error ->
            return ResultType.Failure(error)
        }

        val draft = source.copy(
            id = null,
            status = TherapyContentStatus.DRAFT,
            version = source.version + 1,
            coverAsset = source.coverAsset?.asUnpersisted(),
            modules = source.modules.map { module ->
                module.copy(
                    id = null,
                    assets = module.assets.map { asset -> asset.asUnpersisted() },
                    createdAt = null,
                    updatedAt = null,
                )
            },
            createdAt = null,
            updatedAt = null,
            publishedAt = null,
            archivedAt = null,
        )

        TherapyContentPolicy.validateDraft(draft)?.let { error ->
            return ResultType.Failure(error)
        }

        // The repository rejects versions that are not based on the latest one.
        return when (val result = therapyContentRepository.createDraft(draft)) {
            is ResultType.Success -> ResultType.Success(CreatedTherapyVersion(result.data, draft.version))
            is ResultType.Failure -> result
        }
    }

    private fun TherapyAsset.asUnpersisted(): TherapyAsset =
        copy(id = null, createdAt = null, updatedAt = null)
}

data class CreatedTherapyVersion(
    val therapySessionId: TherapySessionId,
    val version: Int,
)
