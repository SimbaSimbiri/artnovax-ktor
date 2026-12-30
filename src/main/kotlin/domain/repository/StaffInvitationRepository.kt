package com.simbiri.domain.repository

import com.simbiri.domain.model.auth.AcceptedInvitation
import com.simbiri.domain.model.auth.StaffInvitation
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.util.UUID

/**
 * Email addresses must be normalized. UserRegistrationRepository uses up an
 * invitation, together with creating the account.
 */
interface StaffInvitationRepository {

    /**
     * Invitations that still work, newest first. Expired ones are deleted.
     */
    suspend fun getAll(
        now: Timestamp,
    ): ResultType<List<StaffInvitation>, DataError>

    /**
     * Stores an invitation in place of any earlier one for the address.
     */
    suspend fun save(
        invitation: StaffInvitation,
        codeHash: String,
    ): ResultType<Unit, DataError>

    /**
     * Counts an attempt and returns what to check the code against, or null
     * without a usable invitation. Counting first means that parallel
     * guesses cannot exceed the limit.
     */
    suspend fun startAttempt(
        emailAddress: String,
        now: Timestamp,
    ): ResultType<AcceptedInvitation?, DataError>

    suspend fun delete(
        id: UUID,
    ): ResultType<Unit, DataError>
}
