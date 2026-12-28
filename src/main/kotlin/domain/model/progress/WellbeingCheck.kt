package com.simbiri.domain.model.progress

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.common.WellbeingCheckId

/**
 * Answers to the PHQ-2 screening questions, each from 0 (not at all) to
 * 3 (nearly every day).
 *
 * PHQ-2 covers the last two weeks, so it is recorded on its own rather than
 * before and after a session. It is a screening aid, not a diagnosis.
 */
data class WellbeingCheck(
    val id: WellbeingCheckId,
    val userId: UserId,
    val littleInterest: Int,
    val feelingDown: Int,
    val takenAt: Timestamp,
) {
    val total: Int
        get() = littleInterest + feelingDown

    /**
     * Whether the client should offer crisis resources and gentler sessions.
     */
    val isSupportSuggested: Boolean
        get() = total >= SUPPORT_THRESHOLD

    private companion object {
        const val SUPPORT_THRESHOLD = 3
    }
}
