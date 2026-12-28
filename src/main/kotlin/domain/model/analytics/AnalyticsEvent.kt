package com.simbiri.domain.model.analytics

import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.Timestamp
import java.util.UUID

enum class AnalyticsEventType {
    SESSION_STARTED,
    SESSION_ENDED,
    SESSION_INTERRUPTED,
    RECOMMENDATION_SHOWN,
    RECOMMENDATION_OPENED,
}

enum class InterruptionReason {
    NOTIFICATION,
    APP_SWITCH,
    AUDIO,
    SPLIT_SCREEN,
    OTHER,
}

/**
 * Something that happened in the app. Moods, notes, and other health
 * information do not belong here.
 */
data class AnalyticsEvent(
    val id: UUID,
    val type: AnalyticsEventType,
    val occurredAt: Timestamp,
    val therapySessionId: TherapySessionId,

    /** Only for SESSION_INTERRUPTED. */
    val interruptionReason: InterruptionReason? = null,

    /** Only for SESSION_ENDED. */
    val isCompleted: Boolean? = null,

    /** Only for recommendation events, to compare recommenders. */
    val recommenderVersion: String? = null,
    val listPosition: Int? = null,
)

/**
 * Totals across all users who agreed to analytics.
 */
data class AnalyticsSummary(
    val users: Int,
    val sessionsStarted: Long,
    val sessionsCompleted: Long,
    val interruptions: Map<InterruptionReason, Long>,
    val recommenders: List<RecommenderUsage>,
)

data class RecommenderUsage(
    val version: String,
    val shown: Long,
    val opened: Long,
) {
    /** Null until something was shown. */
    val openRate: Double?
        get() = if (shown == 0L) null else opened.toDouble() / shown
}
