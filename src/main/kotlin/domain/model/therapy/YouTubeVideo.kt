package com.simbiri.domain.model.therapy

import java.net.URI
import java.net.URISyntaxException

/**
 * Only YouTube is accepted, because apps play these videos in its own player
 * and must not open just any website.
 */
object YouTubeVideo {

    private val ID = Regex("[A-Za-z0-9_-]{11}")
    private val HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "www.youtube-nocookie.com")
    private val PATHS = listOf("/embed/", "/shorts/", "/live/")

    /**
     * Reads the usual kinds of links and returns one form for all of them, or
     * null when the address does not lead to a video.
     */
    fun normalizeOrNull(
        address: String,
    ): String? {
        val uri = try {
            URI(address.trim())
        } catch (_: URISyntaxException) {
            return null
        }
        if (uri.scheme?.lowercase() != "https" || uri.rawUserInfo != null) return null

        val path = uri.path.orEmpty()
        val id = when (uri.host?.lowercase()) {
            "youtu.be" -> path.removePrefix("/")
            in HOSTS -> if (path == "/watch") {
                uri.rawQuery.orEmpty().split("&").firstOrNull { it.startsWith("v=") }?.removePrefix("v=")
            } else {
                PATHS.firstOrNull { path.startsWith(it) }?.let { path.removePrefix(it) }
            }
            else -> null
        }
        return id?.takeIf(ID::matches)?.let { "https://www.youtube.com/watch?v=$it" }
    }
}
