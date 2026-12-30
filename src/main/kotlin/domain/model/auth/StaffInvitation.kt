package com.simbiri.domain.model.auth

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.user.UserType
import java.util.UUID

/**
 * Allows whoever reads [emailAddress] to register with [type].
 */
data class StaffInvitation(
    val id: UUID,
    val emailAddress: String,
    val type: UserType,
    val createdAt: Timestamp,
    val expiresAt: Timestamp,
) {
    init {
        require(type != UserType.REGULAR) { "Regular users need no invitation." }
    }
}

/**
 * An invitation whose code was right. The hash makes sure that registering
 * uses up exactly this code.
 */
class AcceptedInvitation(
    val emailAddress: String,
    val type: UserType,
    val codeHash: String,
)
