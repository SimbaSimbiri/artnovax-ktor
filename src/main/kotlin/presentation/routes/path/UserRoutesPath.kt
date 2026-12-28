package com.simbiri.presentation.routes.path

import com.simbiri.domain.model.common.Page
import io.ktor.resources.*

@Resource("/users")
class UserRoutesPath(
    val userType: String? = null,
    val limit: Int = Page.DEFAULT_LIMIT,
    val offset: Long = 0,
) {

    @Resource("{userId}")
    data class ById(
        val parent: UserRoutesPath = UserRoutesPath(),
        val userId: String
    )

    @Resource("bulk")
    data class Bulk(
        val parent: UserRoutesPath = UserRoutesPath(),
    )
}
