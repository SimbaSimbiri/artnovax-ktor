package com.simbiri.presentation.routes.path

import io.ktor.resources.Resource

/**
 * Public authentication endpoints.
 */
@Resource("/auth")
class AuthenticationRoutesPath {

    /**
     * Creates a new regular user account and password credential.
     */
    @Resource("register")
    data class Register(
        val parent: AuthenticationRoutesPath = AuthenticationRoutesPath(),
    )

    /**
     * Authenticates a user and issues a short-lived access token.
     */
    @Resource("login")
    data class Login(
        val parent: AuthenticationRoutesPath = AuthenticationRoutesPath(),
    )

    /**
     * Emails a code for setting a new password.
     */
    @Resource("password-reset")
    data class PasswordReset(
        val parent: AuthenticationRoutesPath = AuthenticationRoutesPath(),
    ) {
        @Resource("confirm")
        data class Confirm(
            val parent: PasswordReset = PasswordReset(),
        )
    }

    /**
     * Rotates an opaque refresh token.
     */
    @Resource("refresh")
    data class Refresh(
        val parent: AuthenticationRoutesPath = AuthenticationRoutesPath(),
    )

    /**
     * Ends one renewable client login session.
     */
    @Resource("logout")
    data class Logout(
        val parent: AuthenticationRoutesPath =
            AuthenticationRoutesPath(),
    )
}
