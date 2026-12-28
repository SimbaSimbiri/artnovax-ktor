package com.simbiri.domain.model.social

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SocialLinkFactoryTest {

    @Test
    fun `usernames are appended to the platform address`() {
        assertEquals("https://x.com/artnovax", url(SocialPlatformRegistry.X, "artnovax"))
    }

    @Test
    fun `substack names become subdomains`() {
        assertEquals("https://art-therapy.substack.com", url(SocialPlatformRegistry.SUBSTACK, " Art-Therapy "))

        listOf("", "-art", "art-", "art.evil.com/", "art therapy", "https://art.substack.com", "a".repeat(64))
            .forEach { assertNull(url(SocialPlatformRegistry.SUBSTACK, it), it) }
    }

    @Test
    fun `websites keep their complete address`() {
        listOf(
            "https://janedoe.com",
            "http://www.janedoe.co.uk/Research/papers?id=2#Top",
            "HTTPS://Jane-Doe.org:8443/",
        ).forEach { assertEquals(it, url(SocialPlatformRegistry.WEBSITE, it)) }
    }

    @Test
    fun `unsafe or incomplete websites are rejected`() {
        listOf(
            "",
            "janedoe.com",
            "javascript:alert(1)",
            "data:text/html,hello",
            "ftp://janedoe.com",
            "https://",
            "https://localhost/",
            "http://192.168.0.1/",
            "http://[::1]/",
            "https://known-site.com@other-site.com",
            "https://jane doe.com",
            "https://janedoe.com/" + "a".repeat(250),
        ).forEach { assertNull(url(SocialPlatformRegistry.WEBSITE, it), it) }
    }

    @Test
    fun `unknown platforms are rejected`() {
        assertNull(SocialLinkFactory.createOrNull(platformId = 99, username = "artnovax"))
    }

    private fun url(platform: SocialPlatform, username: String): String? =
        SocialLinkFactory.createOrNull(platform.id, username)?.completeUrl
}
