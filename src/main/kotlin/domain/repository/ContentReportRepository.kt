package com.simbiri.domain.repository

import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.safety.ContentReport
import com.simbiri.domain.model.safety.ContentReportRecord
import com.simbiri.domain.model.safety.ContentReportStatus
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.util.UUID

interface ContentReportRepository {

    /**
     * Returns DuplicateResource when the reporter already has an open report
     * about the session.
     */
    suspend fun create(
        report: ContentReport,
    ): ResultType<Unit, DataError>

    /**
     * Returns reports with the status, oldest first, for all content or only
     * for that of one author.
     */
    suspend fun getReports(
        status: ContentReportStatus,
        authorId: UserId?,
        page: Page,
    ): ResultType<List<ContentReportRecord>, DataError>

    suspend fun getReportsBy(
        reporterId: UserId,
    ): ResultType<List<ContentReportRecord>, DataError>

    /**
     * Returns Conflict when the report was already closed.
     */
    suspend fun close(
        id: UUID,
        status: ContentReportStatus,
        closedAt: Timestamp,
    ): ResultType<Unit, DataError>
}
