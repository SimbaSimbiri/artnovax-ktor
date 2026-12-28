package com.simbiri.domain.model.common

import java.net.URI
import java.net.URISyntaxException

object WebAddress {

    private const val MAX_LENGTH = 255
    private val PUBLIC_HOST = Regex("([a-z0-9-]{1,63}\\.)+[a-z][a-z0-9-]{0,61}[a-z0-9]")

    /**
     * People open these links, so only ordinary web addresses are accepted.
     * Embedded credentials are rejected because they can disguise the real
     * destination, as in https://known-site.com@other-site.com.
     */
    fun isPublic(
        address: String,
    ): Boolean {
        if (address.length > MAX_LENGTH) {
            return false
        }

        val uri = try {
            URI(address)
        } catch (_: URISyntaxException) {
            return false
        }

        return uri.scheme?.lowercase() in setOf("http", "https") &&
                uri.rawUserInfo == null &&
                uri.host?.lowercase()?.let(PUBLIC_HOST::matches) == true
    }
}
