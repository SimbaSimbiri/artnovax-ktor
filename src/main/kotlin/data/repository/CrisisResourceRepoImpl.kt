package com.simbiri.data.repository

import com.simbiri.data.database.entity.safety.CrisisResourceTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.safety.CrisisResource
import com.simbiri.domain.repository.CrisisResourceRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.statements.UpdateBuilder
import org.jetbrains.exposed.sql.update
import java.util.UUID

class CrisisResourceRepoImpl(
    private val db: Database,
) : CrisisResourceRepository {

    override suspend fun getAll(): ResultType<List<CrisisResource>, DataError> = query("getCrisisResources") {
        ResultType.Success(
            CrisisResourceTable.selectAll()
                .orderBy(CrisisResourceTable.sortOrder to SortOrder.ASC, CrisisResourceTable.name to SortOrder.ASC)
                .map { row ->
                    CrisisResource(
                        id = row[CrisisResourceTable.id],
                        countryCode = row[CrisisResourceTable.countryCode],
                        name = row[CrisisResourceTable.name],
                        description = row[CrisisResourceTable.description],
                        phone = row[CrisisResourceTable.phone],
                        textNumber = row[CrisisResourceTable.textNumber],
                        website = row[CrisisResourceTable.website],
                        availability = row[CrisisResourceTable.availability],
                        sortOrder = row[CrisisResourceTable.sortOrder],
                        verifiedAt = row[CrisisResourceTable.verifiedAt],
                    )
                }
        )
    }

    override suspend fun create(
        resource: CrisisResource,
    ): ResultType<Unit, DataError> = query("createCrisisResource") {
        CrisisResourceTable.insert { row ->
            row[id] = resource.id
            row.setValues(resource)
        }
        ResultType.Success(Unit)
    }

    override suspend fun update(
        resource: CrisisResource,
    ): ResultType<Unit, DataError> = query("updateCrisisResource") {
        foundIf(
            CrisisResourceTable.update({ CrisisResourceTable.id eq resource.id }) { row -> row.setValues(resource) } == 1
        )
    }

    override suspend fun delete(
        id: UUID,
    ): ResultType<Unit, DataError> = query("deleteCrisisResource") {
        foundIf(CrisisResourceTable.deleteWhere { CrisisResourceTable.id eq id } == 1)
    }

    private fun foundIf(
        isFound: Boolean,
    ): ResultType<Unit, DataError> =
        if (isFound) ResultType.Success(Unit) else ResultType.Failure(DataError.NotFound)

    private fun UpdateBuilder<*>.setValues(
        resource: CrisisResource,
    ) {
        this[CrisisResourceTable.countryCode] = resource.countryCode
        this[CrisisResourceTable.name] = resource.name
        this[CrisisResourceTable.description] = resource.description
        this[CrisisResourceTable.phone] = resource.phone
        this[CrisisResourceTable.textNumber] = resource.textNumber
        this[CrisisResourceTable.website] = resource.website
        this[CrisisResourceTable.availability] = resource.availability
        this[CrisisResourceTable.sortOrder] = resource.sortOrder
        this[CrisisResourceTable.verifiedAt] = resource.verifiedAt
    }

    private suspend fun <T> query(
        operation: String,
        block: () -> ResultType<T, DataError>,
    ): ResultType<T, DataError> =
        try {
            db.dbQuery { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultType.Failure(databaseError(operation, e))
        }
}
