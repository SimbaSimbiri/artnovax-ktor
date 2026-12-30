package com.simbiri.data.repository

import com.simbiri.data.database.entity.auth.StaffInvitationTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.auth.AcceptedInvitation
import com.simbiri.domain.model.auth.StaffInvitation
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.user.UserType
import com.simbiri.domain.repository.StaffInvitationRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.SqlExpressionBuilder.greater
import org.jetbrains.exposed.sql.SqlExpressionBuilder.less
import org.jetbrains.exposed.sql.SqlExpressionBuilder.lessEq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.util.UUID

class StaffInvitationRepoImpl(
    private val db: Database,
) : StaffInvitationRepository {

    override suspend fun getAll(
        now: Timestamp,
    ): ResultType<List<StaffInvitation>, DataError> = query("getStaffInvitations") {
        StaffInvitationTable.deleteWhere { expiresAt lessEq now }

        ResultType.Success(
            StaffInvitationTable.selectAll()
                .orderBy(StaffInvitationTable.createdAt to SortOrder.DESC)
                .map { row ->
                    StaffInvitation(
                        id = row[StaffInvitationTable.id],
                        emailAddress = row[StaffInvitationTable.emailAddress],
                        type = UserType.fromCode(row[StaffInvitationTable.userType]),
                        createdAt = row[StaffInvitationTable.createdAt],
                        expiresAt = row[StaffInvitationTable.expiresAt],
                    )
                }
        )
    }

    override suspend fun save(
        invitation: StaffInvitation,
        codeHash: String,
    ): ResultType<Unit, DataError> = query("saveStaffInvitation") {
        StaffInvitationTable.deleteWhere { emailAddress eq invitation.emailAddress }
        StaffInvitationTable.insert { row ->
            row[id] = invitation.id
            row[emailAddress] = invitation.emailAddress
            row[userType] = invitation.type.code
            row[StaffInvitationTable.codeHash] = codeHash
            row[attempts] = 0
            row[createdAt] = invitation.createdAt
            row[expiresAt] = invitation.expiresAt
        }
        ResultType.Success(Unit)
    }

    override suspend fun startAttempt(
        emailAddress: String,
        now: Timestamp,
    ): ResultType<AcceptedInvitation?, DataError> = query("startStaffInvitationAttempt") {
        val isCounted = StaffInvitationTable.update({
            (StaffInvitationTable.emailAddress eq emailAddress) and
                    (StaffInvitationTable.expiresAt greater now) and
                    (StaffInvitationTable.attempts less MAX_ATTEMPTS)
        }) { row ->
            row.update(attempts) { attempts + 1 }
        } == 1

        ResultType.Success(
            if (!isCounted) null else StaffInvitationTable.selectAll()
                .where { StaffInvitationTable.emailAddress eq emailAddress }
                .single()
                .let { row ->
                    AcceptedInvitation(
                        emailAddress = emailAddress,
                        type = UserType.fromCode(row[StaffInvitationTable.userType]),
                        codeHash = row[StaffInvitationTable.codeHash],
                    )
                }
        )
    }

    override suspend fun delete(
        id: UUID,
    ): ResultType<Unit, DataError> = query("deleteStaffInvitation") {
        if (StaffInvitationTable.deleteWhere { StaffInvitationTable.id eq id } == 1) {
            ResultType.Success(Unit)
        } else {
            ResultType.Failure(DataError.NotFound)
        }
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

    private companion object {
        /** More than for other codes, because right codes count as well. */
        const val MAX_ATTEMPTS = 10
    }
}
