package com.simbiri.domain.model.preferences

import com.simbiri.domain.model.common.Timestamp
import java.time.Duration

/**
 * Optional uses of personal data. None is allowed until the user grants it.
 */
enum class ConsentType {
    /** Using practice history and moods to choose recommendations. */
    PERSONALIZATION,

    /** Estimating emotions on the device from the camera. */
    CAMERA_EMOTION_SENSING,

    /** Estimating emotions on the device from the microphone. */
    MICROPHONE_EMOTION_SENSING,

    /** Collecting usage events to improve the app. */
    ANALYTICS,

    /** Training recommendation models on the user's progress. */
    MODEL_TRAINING,
}

data class ConsentDecision(
    val type: ConsentType,
    val isGranted: Boolean,
    val decidedAt: Timestamp,
) {
    /**
     * When the app may ask again after a refusal. The user can still change
     * the setting at any time.
     */
    val mayAskAgainAt: Timestamp?
        get() = if (isGranted) null else decidedAt + ASK_AGAIN_AFTER

    private companion object {
        val ASK_AGAIN_AFTER: Duration = Duration.ofDays(30)
    }
}
