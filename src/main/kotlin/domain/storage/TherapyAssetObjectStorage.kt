package com.simbiri.domain.storage

import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Instant

interface TherapyAssetObjectStorage {

    /**
     * Reads the whole file to calculate its SHA-256, because not every
     * service checks files itself. The hash is null when the file does not
     * have the [expectedBytes], and is then not read.
     */
    suspend fun inspectObject(
        storageKey: String,
        expectedBytes: Long,
    ): ResultType<TherapyStoredObject, DataError>

    suspend fun createDownloadGrant(
        storageKey: String,
    ): ResultType<TherapyAssetDownloadGrant, DataError>

    suspend fun deleteObject(
        storageKey: String,
    ): ResultType<Unit, DataError>
}

data class TherapyStoredObject(
    val storageKey: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val sha256: String?,
)

data class TherapyAssetDownloadGrant(
    val downloadUrl: String,
    val expiresAt: Instant,
)
