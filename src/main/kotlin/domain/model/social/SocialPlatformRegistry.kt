package com.simbiri.domain.model.social

object SocialPlatformRegistry {
    val INSTAGRAM = SocialPlatform(
        id = 1,
        name = "instagram",
        baseUrl = "https://instagram.com/"
    )

    val LINKEDIN = SocialPlatform(
        id = 2,
        name = "linkedin",
        baseUrl = "https://www.linkedin.com/in/"
    )

    val FACEBOOK = SocialPlatform(
        id = 3,
        name = "facebook",
        baseUrl = "https://www.facebook.com/"
    )

    val TIKTOK = SocialPlatform(
        id = 4,
        name = "tiktok",
        baseUrl = "https://www.tiktok.com/@"
    )

    val X = SocialPlatform(
        id = 5,
        name = "x",
        baseUrl = "https://x.com/"
    )

    val SUBSTACK = SocialPlatform(
        id = 6,
        name = "substack",
        baseUrl = "https://substack.com/"
    )

    /**
     * A personal website. Links hold the complete address, so there is no
     * base URL.
     */
    val WEBSITE = SocialPlatform(
        id = 7,
        name = "website",
        baseUrl = ""
    )

    val byId: Map<Int, SocialPlatform> = listOf(
        INSTAGRAM,
        LINKEDIN,
        FACEBOOK,
        TIKTOK,
        X,
        SUBSTACK,
        WEBSITE,
    ).associateBy { it.id }
}
