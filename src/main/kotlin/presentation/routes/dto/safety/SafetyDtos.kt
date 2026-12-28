package com.simbiri.presentation.routes.dto.safety

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.safety.ContentReport
import com.simbiri.domain.model.safety.ContentReportReason
import com.simbiri.domain.model.safety.ContentReportRecord
import com.simbiri.domain.model.safety.ContentReportStatus
import com.simbiri.domain.model.safety.CrisisResource
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class CrisisResourceDto(
    val name: String,
    val description: String,
    val phone: String?,
    val textNumber: String?,
    val website: String?,
    val availability: String,
)

@Serializable
data class CrisisResourceUpsertDto(
    /** An ISO code such as KE. Omit for services available everywhere. */
    val countryCode: String? = null,
    val name: String,
    val description: String,
    val phone: String? = null,
    val textNumber: String? = null,
    val website: String? = null,

    /** Such as "24 hours, every day". */
    val availability: String,

    /** Lower values are shown first. */
    val sortOrder: Int = 0,
)

@Serializable
data class ManagedCrisisResourceDto(
    val id: String,
    val countryCode: String?,
    val name: String,
    val description: String,
    val phone: String?,
    val textNumber: String?,
    val website: String?,
    val availability: String,
    val sortOrder: Int,
    val verifiedAt: String,

    /** True when the details were not confirmed for 180 days. */
    val needsReview: Boolean,
)

@Serializable
data class ContentReportRequestDto(
    val reason: ContentReportReason,
    val details: String? = null,
)

@Serializable
data class ContentReportCreatedDto(
    val id: String,

    /** Show crisis resources when true. */
    val supportSuggested: Boolean,
)

/** Leaves out who sent the report. */
@Serializable
data class ContentReportDto(
    val id: String,
    val therapySessionId: String,
    val sessionTitle: String,
    val reason: ContentReportReason,
    val details: String?,
    val status: ContentReportStatus,
    val createdAt: String,
    val closedAt: String?,
)

@Serializable
data class ContentReportDecisionDto(
    /** RESOLVED when the content was changed, otherwise DISMISSED. */
    val status: ContentReportStatus,
)

fun CrisisResource.toDto() = CrisisResourceDto(name, description, phone, textNumber, website, availability)

fun CrisisResource.toManagedDto(
    now: Timestamp,
) = ManagedCrisisResourceDto(
    id = id.toString(),
    countryCode = countryCode,
    name = name,
    description = description,
    phone = phone,
    textNumber = textNumber,
    website = website,
    availability = availability,
    sortOrder = sortOrder,
    verifiedAt = verifiedAt.toString(),
    needsReview = needsReview(now),
)

fun CrisisResourceUpsertDto.toCrisisResource(
    id: UUID,
    verifiedAt: Timestamp,
) = CrisisResource(
    id = id,
    countryCode = countryCode.orNullIfBlank()?.uppercase(),
    name = name.trim(),
    description = description.trim(),
    phone = phone.orNullIfBlank(),
    textNumber = textNumber.orNullIfBlank(),
    website = website.orNullIfBlank(),
    availability = availability.trim(),
    sortOrder = sortOrder,
    verifiedAt = verifiedAt,
)

fun ContentReport.toCreatedDto() = ContentReportCreatedDto(id.toString(), isSupportSuggested)

fun ContentReportRecord.toDto() = ContentReportDto(
    id = report.id.toString(),
    therapySessionId = report.therapySessionId.value.toString(),
    sessionTitle = sessionTitle,
    reason = report.reason,
    details = report.details,
    status = report.status,
    createdAt = report.createdAt.toString(),
    closedAt = report.closedAt?.toString(),
)

private fun String?.orNullIfBlank(): String? = this?.trim()?.takeIf { it.isNotEmpty() }
