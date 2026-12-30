package com.simbiri.presentation.routes.dto.auth

import com.simbiri.domain.model.auth.StaffInvitation
import kotlinx.serialization.Serializable

/**
 * userType is a UserType code, as when changing the type of a user.
 */
@Serializable
data class StaffInvitationRequestDto(
    val emailAddress: String,
    val userType: Int,
)

@Serializable
data class StaffInvitationDto(
    val id: String,
    val emailAddress: String,
    val userType: String,
    val createdAt: String,
    val expiresAt: String,
)

fun StaffInvitation.toDto() = StaffInvitationDto(
    id = id.toString(),
    emailAddress = emailAddress,
    userType = type.name,
    createdAt = createdAt.toString(),
    expiresAt = expiresAt.toString(),
)
