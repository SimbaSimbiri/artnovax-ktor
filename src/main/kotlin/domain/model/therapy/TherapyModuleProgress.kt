package com.simbiri.domain.model.therapy

import com.simbiri.domain.model.common.TherapyModuleId
import com.simbiri.domain.model.common.Timestamp

/**
 * How far a user got in one module of a run.
 *
 * clientUpdatedAt is when it changed on the device. It decides which of two
 * conflicting versions is newer.
 */
data class TherapyModuleProgress(
    val therapyModuleId: TherapyModuleId,
    val status: TherapyModuleProgressStatus,
    val activeSeconds: Int,
    val clientUpdatedAt: Timestamp,
)

enum class TherapyModuleProgressStatus {
    STARTED,
    COMPLETED,
    SKIPPED,
}
