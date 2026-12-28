package com.simbiri.presentation.routes.path

import io.ktor.resources.Resource

@Resource("/me/email-verification")
class EmailVerificationRoutesPath {

    @Resource("confirm")
    data class Confirm(
        val parent: EmailVerificationRoutesPath = EmailVerificationRoutesPath(),
    )
}
