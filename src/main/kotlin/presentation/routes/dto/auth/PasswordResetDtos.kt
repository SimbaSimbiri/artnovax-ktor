package com.simbiri.presentation.routes.dto.auth

import kotlinx.serialization.Serializable

@Serializable
data class PasswordResetRequestDto(
    val emailAddress: String,
)

@Serializable
data class PasswordResetConfirmationDto(
    val emailAddress: String,
    val code: String,
    val newPassword: String,
)
