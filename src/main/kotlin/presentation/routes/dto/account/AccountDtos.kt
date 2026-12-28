package com.simbiri.presentation.routes.dto.account

import com.simbiri.application.account.AccountExport
import com.simbiri.domain.model.account.AccountDeletionPlan
import com.simbiri.domain.model.account.OwnedCommunity
import com.simbiri.domain.model.community.CommunityParticipantRole
import com.simbiri.domain.model.preferences.ConsentType
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.presentation.routes.dto.analytics.AnalyticsEventDto
import com.simbiri.presentation.routes.dto.analytics.toDto
import com.simbiri.presentation.routes.dto.preferences.ReminderSettingsDto
import com.simbiri.presentation.routes.dto.preferences.toDto
import com.simbiri.presentation.routes.dto.progress.ExportedEmotionReadingDto
import com.simbiri.presentation.routes.dto.progress.TherapyRunResponseDto
import com.simbiri.presentation.routes.dto.progress.toExportDto
import com.simbiri.presentation.routes.dto.progress.WellbeingCheckResponseDto
import com.simbiri.presentation.routes.dto.progress.toResponseDto
import com.simbiri.presentation.routes.dto.safety.ContentReportDto
import com.simbiri.presentation.routes.dto.safety.toDto
import com.simbiri.presentation.routes.dto.therapy.management.ManagedTherapySessionResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.toManagedResponseDto
import com.simbiri.presentation.routes.dto.user.current.CurrentUserResponseDto
import com.simbiri.presentation.routes.dto.user.current.toCurrentUserResponseDto
import kotlinx.serialization.Serializable

@Serializable
data class DeleteAccountRequestDto(
    val currentPassword: String,
)

@Serializable
data class AccountDeletionPlanDto(
    val canDelete: Boolean,

    /** Must be transferred or deleted first. */
    val blockingCommunities: List<OwnedCommunityDto>,

    /** Deleted together with the account. */
    val deletedCommunities: List<OwnedCommunityDto>,

    /** Therapy content that stays, without the author's details. */
    val authoredContentKept: Int,
)

@Serializable
data class OwnedCommunityDto(
    val id: String,
    val name: String,
    val otherMemberCount: Int,
)

@Serializable
data class AccountExportDto(
    val exportedAt: String,
    val profile: CurrentUserResponseDto,
    val consentHistory: List<ConsentRecordDto>,
    val avoidedContent: Set<TherapyContraindication>,
    val reminderSettings: ReminderSettingsDto?,
    val communities: List<CommunityInvolvementDto>,
    val therapyRuns: List<TherapyRunResponseDto>,
    val wellbeingChecks: List<WellbeingCheckResponseDto>,
    val emotionReadings: List<ExportedEmotionReadingDto>,
    val analyticsEvents: List<AnalyticsEventDto>,
    val contentReports: List<ContentReportDto>,
    val authoredTherapyContent: List<ManagedTherapySessionResponseDto>,
)

@Serializable
data class ConsentRecordDto(
    val type: ConsentType,
    val granted: Boolean,
    val decidedAt: String,
)

@Serializable
data class CommunityInvolvementDto(
    val communityId: String,
    val communityName: String,

    /** Null for a pending request to join. */
    val role: CommunityParticipantRole?,
    val since: String,
)

fun AccountDeletionPlan.toResponseDto() = AccountDeletionPlanDto(
    canDelete = canDelete,
    blockingCommunities = blockingCommunities.map { it.toDto() },
    deletedCommunities = deletedCommunities.map { it.toDto() },
    authoredContentKept = authoredContentCount,
)

private fun OwnedCommunity.toDto() = OwnedCommunityDto(id.value.toString(), name, otherMemberCount)

fun AccountExport.toResponseDto() = AccountExportDto(
    exportedAt = exportedAt.toString(),
    profile = user.toCurrentUserResponseDto(),
    consentHistory = consentHistory.map { ConsentRecordDto(it.type, it.isGranted, it.decidedAt.toString()) },
    avoidedContent = avoidedContent,
    reminderSettings = reminderSettings?.toDto(),
    communities = communities.map {
        CommunityInvolvementDto(it.communityId.value.toString(), it.communityName, it.role, it.since.toString())
    },
    therapyRuns = therapyRuns.map { it.toResponseDto() },
    wellbeingChecks = wellbeingChecks.map { it.toResponseDto() },
    emotionReadings = emotionReadings.map { it.toExportDto() },
    analyticsEvents = analyticsEvents.map { it.toDto() },
    contentReports = contentReports.map { it.toDto() },
    authoredTherapyContent = authoredContent.map { it.toManagedResponseDto() },
)
