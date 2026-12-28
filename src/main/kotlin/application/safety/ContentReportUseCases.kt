package com.simbiri.application.safety

import com.simbiri.domain.model.common.Page
import com.simbiri.domain.model.common.TherapySessionId
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.safety.ContentReport
import com.simbiri.domain.model.safety.ContentReportReason
import com.simbiri.domain.model.safety.ContentReportRecord
import com.simbiri.domain.model.safety.ContentReportStatus
import com.simbiri.domain.model.therapy.TherapyContentStatus
import com.simbiri.domain.repository.ContentReportRepository
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock
import java.util.UUID

class ReportContentUseCase(
    private val contentRepository: TherapyContentRepository,
    private val contentReportRepository: ContentReportRepository,
    private val clock: Clock,
) {

    /**
     * Archived content can still be reported, because users may have it on
     * their devices.
     */
    suspend operator fun invoke(
        reporterId: UserId,
        therapySessionId: TherapySessionId,
        reason: ContentReportReason,
        details: String?,
    ): ResultType<ContentReport, DataError> {
        val trimmedDetails = details?.trim()?.takeIf { it.isNotEmpty() }
        if ((trimmedDetails?.length ?: 0) > MAX_DETAILS_LENGTH) {
            return ResultType.Failure(
                DataError.ValidationError("details cannot exceed $MAX_DETAILS_LENGTH characters.")
            )
        }

        val session = when (val result = contentRepository.getTherapySessionById(therapySessionId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }
        if (session.status != TherapyContentStatus.PUBLISHED && session.status != TherapyContentStatus.ARCHIVED) {
            return ResultType.Failure(DataError.NotFound)
        }

        val report = ContentReport(
            id = UUID.randomUUID(),
            reporterId = reporterId,
            therapySessionId = therapySessionId,
            reason = reason,
            details = trimmedDetails,
            status = ContentReportStatus.OPEN,
            createdAt = clock.instant(),
            closedAt = null,
        )

        return when (val result = contentReportRepository.create(report)) {
            is ResultType.Success -> ResultType.Success(report)
            is ResultType.Failure -> result
        }
    }

    private companion object {
        const val MAX_DETAILS_LENGTH = 1_000
    }
}

/**
 * Reviewers see every report and authors those about their own content.
 */
class GetContentReportsUseCase(
    private val userRepository: UserRepository,
    private val contentReportRepository: ContentReportRepository,
) {

    suspend operator fun invoke(
        actorId: UserId,
        status: ContentReportStatus,
        page: Page,
    ): ResultType<List<ContentReportRecord>, DataError> {
        val actor = when (val result = userRepository.getUserById(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        return when {
            actor.isActive && actor.canReviewTherapyContent ->
                contentReportRepository.getReports(status, authorId = null, page = page)

            actor.isActive && actor.canAuthorTherapyContent ->
                contentReportRepository.getReports(status, authorId = actorId, page = page)

            else -> ResultType.Failure(
                DataError.Forbidden("Only therapy authors and administrators may see reports.")
            )
        }
    }
}

/**
 * Only reviewers close reports, so authors cannot dismiss complaints about
 * their own content.
 */
class CloseContentReportUseCase(
    private val userRepository: UserRepository,
    private val contentReportRepository: ContentReportRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        actorId: UserId,
        reportId: UUID,
        status: ContentReportStatus,
    ): ResultType<Unit, DataError> {
        val actor = when (val result = userRepository.getUserById(actorId)) {
            is ResultType.Success -> result.data
            is ResultType.Failure -> return result
        }

        return when {
            !actor.isActive || !actor.canReviewTherapyContent ->
                ResultType.Failure(DataError.Forbidden("Only administrators may close reports."))

            status == ContentReportStatus.OPEN ->
                ResultType.Failure(DataError.ValidationError("status must be RESOLVED or DISMISSED."))

            else -> contentReportRepository.close(reportId, status, clock.instant())
        }
    }
}
