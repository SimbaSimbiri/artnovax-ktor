package com.simbiri.application.therapy.asset

import com.simbiri.domain.model.therapy.TherapyAsset
import com.simbiri.domain.model.therapy.TherapySession
import com.simbiri.domain.repository.TherapyAssetRepository
import com.simbiri.domain.storage.TherapyAssetObjectStorage
import com.simbiri.domain.util.ResultType
import org.slf4j.LoggerFactory

/**
 * Deletes files that no therapy content uses anymore. Versions of a session
 * share their files, so removing content is not enough to know that.
 *
 * A file that cannot be deleted only wastes space. So problems are logged and
 * never undo what the user did.
 */
class UnusedMediaCleaner(
    private val therapyAssetRepository: TherapyAssetRepository,
    private val objectStorage: TherapyAssetObjectStorage,
) {
    private val log = LoggerFactory.getLogger(UnusedMediaCleaner::class.java)

    suspend fun clean(
        storageKeys: Collection<String>,
    ) {
        if (storageKeys.isEmpty()) return
        val unused = when (val result = therapyAssetRepository.findUnusedStorageKeys(storageKeys.toSet())) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return log.warn("Unused media was not looked for. {}", result.error)
        }

        unused.forEach { key ->
            val deletion = objectStorage.deleteObject(key)
            if (deletion is ResultType.Failure) log.warn("Unused media was not deleted. key={}, {}", key, deletion.error)
        }
    }
}

/** All files of a session and its modules. */
internal val TherapySession.storageKeys: List<String>
    get() = (listOfNotNull(coverAsset) + modules.flatMap { it.assets }).map(TherapyAsset::storageKey)
