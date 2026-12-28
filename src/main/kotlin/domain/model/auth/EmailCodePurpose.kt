package com.simbiri.domain.model.auth

/**
 * What an emailed code allows. A code for one purpose never works for
 * another.
 */
enum class EmailCodePurpose {
    PASSWORD_RESET,
    EMAIL_VERIFICATION,
}
