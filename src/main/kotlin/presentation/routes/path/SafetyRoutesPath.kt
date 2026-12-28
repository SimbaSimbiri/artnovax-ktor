package com.simbiri.presentation.routes.path

import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.safety.ContentReportStatus
import io.ktor.resources.Resource

@Resource("/crisis-resources")
data class CrisisResourcesRoutesPath(
    val country: String? = null,
)

@Resource("/management/crisis-resources")
class ManagedCrisisResourcesRoutesPath {

    @Resource("{resourceId}")
    data class ById(
        val resourceId: String,
        val parent: ManagedCrisisResourcesRoutesPath = ManagedCrisisResourcesRoutesPath(),
    )
}

@Resource("/therapy-sessions/{therapySessionId}/reports")
data class ContentReportsRoutesPath(
    val therapySessionId: String,
)

@Resource("/management/content-reports")
data class ManagedContentReportsRoutesPath(
    val status: ContentReportStatus = ContentReportStatus.OPEN,
    val limit: Int = Page.DEFAULT_LIMIT,
    val offset: Long = 0,
) {

    @Resource("{reportId}")
    data class ById(
        val reportId: String,
        val parent: ManagedContentReportsRoutesPath = ManagedContentReportsRoutesPath(),
    )
}
