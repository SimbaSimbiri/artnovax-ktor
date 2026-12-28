package com.simbiri.data.repository

import com.simbiri.data.database.entity.safety.ContentReportTable
import com.simbiri.data.database.entity.therapy.TherapySessionTable
import com.simbiri.data.database.entity.user.UserTable
import com.simbiri.data.database.utils.dbQuery
import com.simbiri.data.repository.util.databaseError
import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.safety.ContentReport
import com.simbiri.domain.model.safety.ContentReportReason
import com.simbiri.domain.model.safety.ContentReportRecord
import com.simbiri.domain.model.safety.ContentReportStatus
import com.simbiri.domain.repository.ContentReportRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.Op
import org.jetbrains.exposed.sql.Query
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.andWhere
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import java.util.UUID

class ContentReportRepoImpl(
    private val db: Database,
) : ContentReportRepository {

    override suspend fun create(
        report: ContentReport,
    ): ResultType<Unit, DataError> = query("createContentReport") {
        // Locked so that a double tap cannot create two reports.
        UserTable.selectAll().where { UserTable.id eq report.reporterId.value }.forUpdate().singleOrNull()
            ?: return@query ResultType.Failure(DataError.NotFound)

        val isDuplicate = !ContentReportTable.selectAll()
            .where {
                (ContentReportTable.reporterId eq report.reporterId.value) and
                        (ContentReportTable.therapySessionId eq report.therapySessionId.value) and
                        (ContentReportTable.status eq ContentReportStatus.OPEN.name)
            }
            .empty()
        if (isDuplicate) {
            return@query ResultType.Failure(
                DataError.DuplicateResource("You already reported this session. We are looking into it.")
            )
        }

        ContentReportTable.insert { row ->
            row[id] = report.id
            row[reporterId] = report.reporterId.value
            row[therapySessionId] = report.therapySessionId.value
            row[reason] = report.reason.name
            row[details] = report.details
            row[status] = report.status.name
            row[createdAt] = report.createdAt
            row[closedAt] = report.closedAt
        }
        ResultType.Success(Unit)
    }

    override suspend fun getReports(
        status: ContentReportStatus,
        authorId: UserId?,
        page: Page,
    ): ResultType<List<ContentReportRecord>, DataError> = query("getContentReports") {
        val reports = select { ContentReportTable.status eq status.name }
        authorId?.let { author -> reports.andWhere { TherapySessionTable.authorId eq author.value } }

        ResultType.Success(reports.limit(page.limit, page.offset).map { it.toRecord() })
    }

    override suspend fun getReportsBy(
        reporterId: UserId,
    ): ResultType<List<ContentReportRecord>, DataError> = query("getOwnContentReports") {
        ResultType.Success(
            select { ContentReportTable.reporterId eq reporterId.value }.map { it.toRecord() }
        )
    }

    override suspend fun close(
        id: UUID,
        status: ContentReportStatus,
        closedAt: Timestamp,
    ): ResultType<Unit, DataError> = query("closeContentReport") {
        val updated = ContentReportTable.update({
            (ContentReportTable.id eq id) and (ContentReportTable.status eq ContentReportStatus.OPEN.name)
        }) { row ->
            row[ContentReportTable.status] = status.name
            row[ContentReportTable.closedAt] = closedAt
        }

        when {
            updated == 1 -> ResultType.Success(Unit)
            ContentReportTable.selectAll().where { ContentReportTable.id eq id }.empty() ->
                ResultType.Failure(DataError.NotFound)

            else -> ResultType.Failure(DataError.Conflict("This report was already closed."))
        }
    }

    private fun select(
        condition: SqlExpressionBuilder.() -> Op<Boolean>,
    ): Query = (ContentReportTable innerJoin TherapySessionTable).selectAll()
        .where(condition)
        .orderBy(ContentReportTable.createdAt to SortOrder.ASC, ContentReportTable.id to SortOrder.ASC)

    private fun ResultRow.toRecord() = ContentReportRecord(
        report = ContentReport(
            id = this[ContentReportTable.id],
            reporterId = UserId(this[ContentReportTable.reporterId]),
            therapySessionId = TherapySessionId(this[ContentReportTable.therapySessionId]),
            reason = ContentReportReason.valueOf(this[ContentReportTable.reason]),
            details = this[ContentReportTable.details],
            status = ContentReportStatus.valueOf(this[ContentReportTable.status]),
            createdAt = this[ContentReportTable.createdAt],
            closedAt = this[ContentReportTable.closedAt],
        ),
        sessionTitle = this[TherapySessionTable.title],
    )

    private suspend fun <T> query(
        operation: String,
        block: () -> ResultType<T, DataError>,
    ): ResultType<T, DataError> =
        try {
            db.dbQuery { block() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ResultType.Failure(databaseError(operation, e))
        }
}
