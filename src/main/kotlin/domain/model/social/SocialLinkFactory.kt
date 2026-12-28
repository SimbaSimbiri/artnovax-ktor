package com.simbiri.domain.model.social

import com.simbiri.domain.model.common.WebAddress

/**
 * Builds links from what users enter for a platform.
 *
 * Most platforms append a username to a fixed address. Substack uses the
 * username as a subdomain, and WEBSITE takes the complete address instead of
 * a username.
 */
object SocialLinkFactory {

    private val SUBSTACK_NAME = Regex("[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?")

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
                    .takeIf { WebAddress.isPublic(address) }
            }

            else -> SocialLink(platform, username, "${platform.baseUrl}$username")
        }
    }
}
