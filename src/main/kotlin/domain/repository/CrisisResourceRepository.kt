package com.simbiri.domain.repository

import com.simbiri.domain.model.safety.CrisisResource
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.util.UUID

interface CrisisResourceRepository {

    /**
     * Returns all resources in the order they should be shown.
     */
    suspend fun getAll(): ResultType<List<CrisisResource>, DataError>

    suspend fun create(
        resource: CrisisResource,
    ): ResultType<Unit, DataError>

    suspend fun update(
        resource: CrisisResource,
    ): ResultType<Unit, DataError>

    suspend fun delete(
        id: UUID,
    ): ResultType<Unit, DataError>
}
