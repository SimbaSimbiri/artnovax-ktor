package com.simbiri.presentation.routes.dto.user

import kotlinx.serialization.Serializable

/**
 * userType is a UserType code, as used by the other user endpoints.
 */
@Serializable
data class UserTypeAssignmentDto(
    val userType: Int,
)
