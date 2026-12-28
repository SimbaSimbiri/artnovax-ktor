package com.simbiri.presentation.routes.path

import io.ktor.resources.Resource

@Resource("/me/analytics-events")
class AnalyticsEventsRoutesPath

@Resource("/management/analytics")
data class AnalyticsSummaryRoutesPath(
    val days: Int = 30,
)
