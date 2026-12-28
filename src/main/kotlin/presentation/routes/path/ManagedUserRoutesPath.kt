package com.simbiri.presentation.routes.path

import io.ktor.resources.Resource

/**
 * User administration.
 */
@Resource("/management/users")
class ManagedUserRoutesPath {

    @Resource("{userId}/type")
    data class Type(
        val userId: String,
        val parent: ManagedUserRoutesPath = ManagedUserRoutesPath(),
    )
}
