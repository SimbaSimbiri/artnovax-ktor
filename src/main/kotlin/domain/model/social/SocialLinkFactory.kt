package com.simbiri.domain.model.social

import java.net.URI
import java.net.URISyntaxException

/**
 * Builds links from what users enter for a platform.
 *
 * Most platforms append a username to a fixed address. Substack uses the
 * username as a subdomain, and WEBSITE takes the complete address instead of
 * a username.
 */
object SocialLinkFactory {

    private const val MAX_WEBSITE_LENGTH = 255

    private val SUBSTACK_NAME = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")
    private val PUBLIC_HOST = Regex("([a-z0-9-]{1,63}\\.)+[a-z][a-z0-9-]{0,61}[a-z0-9]")

    /**
     * Returns null when the platform is unknown or the value is not valid
     * for it.
     */
    fun createOrNull(
        platformId: Int,
        username: String,
    ): SocialLink? {
        val platform = SocialPlatformRegistry.byId[platformId] ?: return null

        return when (platform) {
            SocialPlatformRegistry.SUBSTACK -> {
                val name = username.trim().lowercase()

                SocialLink(platform, name, "https://$name.substack.com")
                    .takeIf { SUBSTACK_NAME.matches(name) }
            }

            SocialPlatformRegistry.WEBSITE -> {
                val address = username.trim()

                SocialLink(platform, address, address)
                    .takeIf { isPublicWebAddress(address) }
            }

            else -> SocialLink(platform, username, "${platform.baseUrl}$username")
        }
    }

    /**
     * Other users open these links, so only ordinary web addresses are
     * accepted. Embedded credentials are rejected because they can disguise
     * the real destination, as in https://known-site.com@other-site.com.
     */
    private fun isPublicWebAddress(
        address: String,
    ): Boolean {
        if (address.length > MAX_WEBSITE_LENGTH) {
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
