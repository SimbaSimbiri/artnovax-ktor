package com.simbiri.presentation.routes.dto.analytics

import com.simbiri.domain.model.analytics.AnalyticsEvent
import com.simbiri.domain.model.analytics.AnalyticsEventType
import com.simbiri.domain.model.analytics.AnalyticsSummary
import com.simbiri.domain.model.analytics.InterruptionReason
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.presentation.routes.dto.parsing
import com.simbiri.presentation.routes.dto.time
import com.simbiri.presentation.routes.dto.uuid
import kotlinx.serialization.Serializable

@Serializable
data class AnalyticsEventsDto(
    val events: List<AnalyticsEventDto>,
)

/**
 * id is a UUID created by the client, so that a batch can be sent again
 * safely.
 */
@Serializable
data class AnalyticsEventDto(
    val id: String,
    val type: AnalyticsEventType,
    val occurredAt: String,
    val therapySessionId: String,

    /** Required for SESSION_INTERRUPTED. */
    val interruptionReason: InterruptionReason? = null,

    /** Required for SESSION_ENDED. */
    val completed: Boolean? = null,

    /** Required for recommendation events. */
    val recommenderVersion: String? = null,
    val position: Int? = null,
)

@Serializable
data class AnalyticsSummaryDto(
    val days: Int,
    val users: Int,
    val sessionsStarted: Long,
    val sessionsCompleted: Long,
    val interruptions: Map<String, Long>,
    val recommenders: List<RecommenderUsageDto>,
)

@Serializable
data class RecommenderUsageDto(
    val version: String,
    val shown: Long,
    val opened: Long,
    val openRate: Double?,
)

fun AnalyticsEventsDto.toEventsOrFailure() = parsing {
    events.mapIndexed { index, event ->
        AnalyticsEvent(
            id = uuid("events[$index].id", event.id),
            type = event.type,
            occurredAt = time("events[$index].occurredAt", event.occurredAt).toInstant(),
            therapySessionId = TherapySessionId(uuid("events[$index].therapySessionId", event.therapySessionId)),
            interruptionReason = event.interruptionReason,
            isCompleted = event.completed,
            recommenderVersion = event.recommenderVersion?.trim(),
            listPosition = event.position,
        )
    }
}

fun AnalyticsEvent.toDto() = AnalyticsEventDto(
    id = id.toString(),
    type = type,
    occurredAt = occurredAt.toString(),
    therapySessionId = therapySessionId.value.toString(),
    interruptionReason = interruptionReason,
    completed = isCompleted,
    recommenderVersion = recommenderVersion,
    position = listPosition,
)

fun AnalyticsSummary.toDto(
    days: Int,
) = AnalyticsSummaryDto(
    days = days,
    users = users,
    sessionsStarted = sessionsStarted,
    sessionsCompleted = sessionsCompleted,
    interruptions = interruptions.mapKeys { (reason, _) -> reason.name },
    recommenders = recommenders.map { RecommenderUsageDto(it.version, it.shown, it.opened, it.openRate) },
)
