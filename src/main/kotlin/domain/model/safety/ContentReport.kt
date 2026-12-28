package com.simbiri.domain.model.safety

import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import java.util.UUID

enum class ContentReportReason {
    UPSETTING,
    INACCURATE,
    CULTURALLY_INSENSITIVE,
    TECHNICAL_PROBLEM,
    OTHER,
}

enum class ContentReportStatus {
    OPEN,

    /** The content was corrected or removed. */
    RESOLVED,

    /** No change was needed. */
    DISMISSED,
}

data class ContentReport(
    val id: UUID,

    /** Needed for the reporter's own data rights. Never shown to staff. */
    val reporterId: UserId,
    val therapySessionId: TherapySessionId,
    val reason: ContentReportReason,
    val details: String?,
    val status: ContentReportStatus,
    val createdAt: Timestamp,
    val closedAt: Timestamp?,
) {
    /** Whether the app should offer the reporter crisis resources. */
    val isSupportSuggested: Boolean
        get() = reason == ContentReportReason.UPSETTING
}

data class ContentReportRecord(
    val report: ContentReport,
    val sessionTitle: String,
)
