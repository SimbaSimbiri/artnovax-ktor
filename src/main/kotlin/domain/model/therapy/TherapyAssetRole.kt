package com.simbiri.domain.model.therapy

/**
 * Describes how an asset is used within a session or module.
 */
enum class TherapyAssetRole {
    SESSION_COVER,
    PRIMARY_MEDIA,

    /** Lines on the page that the user paints in. */
    OUTLINE,
    BACKGROUND_AUDIO,
    BACKGROUND_VIDEO,
    BACKGROUND_IMAGE,
    CAPTION,
    TRANSCRIPT,
}