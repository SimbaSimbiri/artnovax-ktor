package com.simbiri.presentation.routes.dto.progress

import com.simbiri.domain.model.common.EmotionReadingId
import com.simbiri.domain.model.common.TherapySessionRunId
import com.simbiri.domain.model.progress.EmotionPhase
import com.simbiri.domain.model.progress.EmotionReading
import com.simbiri.domain.model.progress.EmotionSource
import com.simbiri.presentation.routes.dto.parsing
import com.simbiri.presentation.routes.dto.time
import com.simbiri.presentation.routes.dto.uuid
import kotlinx.serialization.Serializable

@Serializable
data class EmotionReadingsDto(
    val readings: List<EmotionReadingDto>,
)

/**
 * A result of the model on the device. id is a UUID created by the client.
 */
@Serializable
data class EmotionReadingDto(
    val id: String,
    val source: EmotionSource,
    val phase: EmotionPhase,

    /** From -1 (unpleasant) to 1 (pleasant). */
    val valence: Double,

    /** From -1 (calm) to 1 (activated). */
    val arousal: Double,

    /** From 0 to 1. */
    val confidence: Double,
    val capturedAt: String,
)

@Serializable
data class ExportedEmotionReadingDto(
    val runId: String,
    val reading: EmotionReadingDto,
)

fun EmotionReadingsDto.toReadingsOrFailure(
    runId: TherapySessionRunId,
) = parsing {
    readings.mapIndexed { index, reading ->
        EmotionReading(
            id = EmotionReadingId(uuid("readings[$index].id", reading.id)),
            runId = runId,
            source = reading.source,
            phase = reading.phase,
            valence = reading.valence,
            arousal = reading.arousal,
            confidence = reading.confidence,
            capturedAt = time("readings[$index].capturedAt", reading.capturedAt).toInstant(),
        )
    }
}

fun EmotionReading.toDto() = EmotionReadingDto(
    id = id.value.toString(),
    source = source,
    phase = phase,
    valence = valence,
    arousal = arousal,
    confidence = confidence,
    capturedAt = capturedAt.toString(),
)

fun EmotionReading.toExportDto() = ExportedEmotionReadingDto(runId.value.toString(), toDto())
