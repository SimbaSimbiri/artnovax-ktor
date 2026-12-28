package com.simbiri.presentation.routes.path

import io.ktor.resources.Resource

/**
 * The authenticated user's own therapy runs.
 */
@Resource("/me/therapy-runs")
data class TherapyRunsRoutesPath(
    val limit: Int = 20,
    val startedBefore: String? = null,
) {

    @Resource("{runId}")
    data class ById(
        val runId: String,
        val parent: TherapyRunsRoutesPath = TherapyRunsRoutesPath(),
    )

    @Resource("{runId}/emotions")
    data class Emotions(
        val runId: String,
        val parent: TherapyRunsRoutesPath = TherapyRunsRoutesPath(),
    )
}

@Resource("/me/journey")
data class JourneyRoutesPath(
    val timeZone: String = "UTC",
)

@Resource("/me/wellbeing-checks")
class WellbeingChecksRoutesPath {

    @Resource("{checkId}")
    data class ById(
        val checkId: String,
        val parent: WellbeingChecksRoutesPath = WellbeingChecksRoutesPath(),
    )
}
