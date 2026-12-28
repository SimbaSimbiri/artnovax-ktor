package com.simbiri.domain.model.progress

import com.simbiri.domain.model.common.EmotionReadingId
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.preferences.ConsentType

/**
 * An emotion estimated by a model on the user's device.
 *
 * Only these results are ever sent, never images or sound.
 */
data class EmotionReading(
    val id: EmotionReadingId,
    val runId: TherapySessionRunId,
    val source: EmotionSource,
    val phase: EmotionPhase,

    /** From -1 (unpleasant) to 1 (pleasant). */
    val valence: Double,

    /** From -1 (calm) to 1 (activated). */
    val arousal: Double,

    /** How certain the model was, from 0 to 1. */
    val confidence: Double,
    val capturedAt: Timestamp,
)

enum class EmotionSource(
    val requiredConsent: ConsentType,
) {
    CAMERA(ConsentType.CAMERA_EMOTION_SENSING),
    MICROPHONE(ConsentType.MICROPHONE_EMOTION_SENSING),
}

enum class EmotionPhase {
    BEFORE,
    DURING,
    AFTER,
}
