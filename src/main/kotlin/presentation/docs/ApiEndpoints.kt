package com.simbiri.presentation.docs

import com.simbiri.presentation.routes.HealthResponseDto
import com.simbiri.presentation.routes.dto.account.AccountDeletionPlanDto
import com.simbiri.presentation.routes.dto.account.AccountExportDto
import com.simbiri.presentation.routes.dto.account.DeleteAccountRequestDto
import com.simbiri.presentation.routes.dto.auth.AuthenticatedSessionResponseDto
import com.simbiri.presentation.routes.dto.auth.ChangePasswordRequestDto
import com.simbiri.presentation.routes.dto.auth.EmailVerificationDto
import com.simbiri.presentation.routes.dto.analytics.AnalyticsEventsDto
import com.simbiri.presentation.routes.dto.analytics.AnalyticsSummaryDto
import com.simbiri.presentation.routes.dto.auth.LoginRequestDto
import com.simbiri.presentation.routes.dto.progress.EmotionReadingDto
import com.simbiri.presentation.routes.dto.progress.EmotionReadingsDto
import com.simbiri.presentation.routes.dto.auth.PasswordResetConfirmationDto
import com.simbiri.presentation.routes.dto.auth.PasswordResetRequestDto
import com.simbiri.presentation.routes.dto.auth.RefreshTokenRequestDto
import com.simbiri.presentation.routes.dto.auth.RegisterUserRequestDto
import com.simbiri.presentation.routes.dto.auth.RegisterUserResponseDto
import com.simbiri.presentation.routes.dto.auth.StaffInvitationDto
import com.simbiri.presentation.routes.dto.auth.StaffInvitationRequestDto
import com.simbiri.presentation.routes.dto.community.CommunityJoinRequestResponseDto
import com.simbiri.presentation.routes.dto.community.CommunityMemberResponseDto
import com.simbiri.presentation.routes.dto.community.CommunityMemberRoleUpdateDto
import com.simbiri.presentation.routes.dto.community.CommunityMemberUpsertDto
import com.simbiri.presentation.routes.dto.community.CommunityResponseDto
import com.simbiri.presentation.routes.dto.community.CommunityUpsertDto
import com.simbiri.presentation.routes.dto.preferences.ConsentDecisionDto
import com.simbiri.presentation.routes.dto.preferences.ConsentResponseDto
import com.simbiri.presentation.routes.dto.preferences.ContentPreferencesDto
import com.simbiri.presentation.routes.dto.preferences.ReminderScheduleDto
import com.simbiri.presentation.routes.dto.preferences.ReminderSettingsDto
import com.simbiri.presentation.routes.dto.progress.JourneyResponseDto
import com.simbiri.presentation.routes.dto.progress.TherapyRunResponseDto
import com.simbiri.presentation.routes.dto.progress.TherapyRunSyncDto
import com.simbiri.presentation.routes.dto.progress.WellbeingCheckDto
import com.simbiri.presentation.routes.dto.progress.WellbeingCheckResponseDto
import com.simbiri.presentation.routes.dto.recommendation.RecommendationsResponseDto
import com.simbiri.presentation.routes.dto.therapy.TherapyAssetDownloadGrantResponseDto
import com.simbiri.presentation.routes.dto.safety.ContentReportCreatedDto
import com.simbiri.presentation.routes.dto.safety.ContentReportDecisionDto
import com.simbiri.presentation.routes.dto.safety.ContentReportDto
import com.simbiri.presentation.routes.dto.safety.ContentReportRequestDto
import com.simbiri.presentation.routes.dto.safety.CrisisResourceDto
import com.simbiri.presentation.routes.dto.safety.CrisisResourceUpsertDto
import com.simbiri.presentation.routes.dto.safety.ManagedCrisisResourceDto
import com.simbiri.presentation.routes.dto.therapy.management.ConfirmTherapyAssetUploadRequestDto
import com.simbiri.presentation.routes.dto.therapy.management.ConfirmedTherapyAssetResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.CreateTherapyModuleRequestDto
import com.simbiri.presentation.routes.dto.therapy.management.CreatedTherapyDraftResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.CreatedTherapyModuleResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.ManagedTherapySessionResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.ManagedTherapySessionSummaryResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.ReorderTherapyModulesRequestDto
import com.simbiri.presentation.routes.dto.therapy.management.TherapyAssetUploadGrantResponseDto
import com.simbiri.presentation.routes.dto.therapy.management.TherapyAssetUploadRequestDto
import com.simbiri.presentation.routes.dto.therapy.management.TherapyDraftMetadataRequestDto
import com.simbiri.presentation.routes.dto.therapy.management.UpdateTherapyModuleRequestDto
import com.simbiri.presentation.routes.dto.therapy.published.PublishedTherapySessionResponseDto
import com.simbiri.presentation.routes.dto.therapy.published.PublishedTherapySessionSummaryResponseDto
import com.simbiri.presentation.routes.dto.user.UserTypeAssignmentDto
import com.simbiri.presentation.routes.dto.user.current.CurrentUserResponseDto
import com.simbiri.presentation.routes.dto.user.current.CurrentUserUpdateRequestDto
import com.simbiri.presentation.routes.dto.user.publicly.PublicUserProfileResponseDto
import io.ktor.http.HttpMethod.Companion.Delete
import io.ktor.http.HttpMethod.Companion.Get
import io.ktor.http.HttpMethod.Companion.Post
import io.ktor.http.HttpMethod.Companion.Put
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.serializer

/**
 * Every endpoint of the API. ApiDocumentationTest fails when this differs
 * from the mounted routes.
 */
val API_ENDPOINTS: List<Endpoint> = listOf(
    // Service
    Endpoint(
        "Service", Get, "/",
        "Welcome message",
        access = Access.PUBLIC,
    ),
    Endpoint(
        "Service", Get, "/health",
        "Whether the service and its database work; 503 if not",
        access = Access.PUBLIC,
        response = describe<HealthResponseDto>(),
    ),

    // Authentication
    Endpoint(
        "Authentication", Post, "/auth/register",
        "Create an account for someone aged 18 to 30, or for invited staff",
        access = Access.PUBLIC,
        request = describe<RegisterUserRequestDto>(),
        success = HttpStatusCode.Created,
        response = describe<RegisterUserResponseDto>(),
    ),
    Endpoint(
        "Authentication", Post, "/auth/login",
        "Sign in and receive tokens",
        access = Access.PUBLIC,
        request = describe<LoginRequestDto>(),
        response = describe<AuthenticatedSessionResponseDto>(),
    ),
    Endpoint(
        "Authentication", Post, "/auth/refresh",
        "Exchange a refresh token for new tokens",
        access = Access.PUBLIC,
        request = describe<RefreshTokenRequestDto>(),
        response = describe<AuthenticatedSessionResponseDto>(),
    ),
    Endpoint(
        "Authentication", Post, "/auth/logout",
        "Sign out this device",
        access = Access.PUBLIC,
        request = describe<RefreshTokenRequestDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Authentication", Post, "/auth/password-reset",
        "Email me a code for setting a new password; the answer is the same for unknown addresses",
        access = Access.PUBLIC,
        request = describe<PasswordResetRequestDto>(),
        success = HttpStatusCode.Accepted,
    ),
    Endpoint(
        "Authentication", Post, "/auth/password-reset/confirm",
        "Set a new password with the emailed code and sign out everywhere",
        access = Access.PUBLIC,
        request = describe<PasswordResetConfirmationDto>(),
        success = HttpStatusCode.NoContent,
    ),

    // My account
    Endpoint(
        "My account", Get, "/me",
        "My profile",
        response = describe<CurrentUserResponseDto>(),
    ),
    Endpoint(
        "My account", Put, "/me",
        "Replace my profile, including all social links",
        request = describe<CurrentUserUpdateRequestDto>(),
        response = describe<CurrentUserResponseDto>(),
    ),
    Endpoint(
        "My account", Put, "/me/password",
        "Change my password and sign out everywhere",
        request = describe<ChangePasswordRequestDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "My account", Post, "/me/email-verification",
        "Email me a code to confirm my address; one is also sent at registration",
        success = HttpStatusCode.Accepted,
    ),
    Endpoint(
        "My account", Post, "/me/email-verification/confirm",
        "Confirm my address with the emailed code",
        request = describe<EmailVerificationDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "My account", Delete, "/me/sessions",
        "Sign out all my devices",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "My account", Get, "/me/export",
        "Download everything stored about me",
        response = describe<AccountExportDto>(),
    ),
    Endpoint(
        "My account", Get, "/me/deletion",
        "What deleting my account would do",
        response = describe<AccountDeletionPlanDto>(),
    ),
    Endpoint(
        "My account", Post, "/me/deletion",
        "Permanently delete my account",
        request = describe<DeleteAccountRequestDto>(),
        success = HttpStatusCode.NoContent,
    ),

    // My preferences
    Endpoint(
        "My preferences", Get, "/me/consents",
        "All consents and my decisions",
        response = describe<List<ConsentResponseDto>>(),
    ),
    Endpoint(
        "My preferences", Put, "/me/consents/{type}",
        "Grant or refuse a consent: PERSONALIZATION, CAMERA_EMOTION_SENSING, MICROPHONE_EMOTION_SENSING, ANALYTICS, or MODEL_TRAINING",
        request = describe<ConsentDecisionDto>(),
        response = describe<ConsentResponseDto>(),
    ),
    Endpoint(
        "My preferences", Get, "/me/content-preferences",
        "Content I want to avoid",
        response = describe<ContentPreferencesDto>(),
    ),
    Endpoint(
        "My preferences", Put, "/me/content-preferences",
        "Replace the content I want to avoid",
        request = describe<ContentPreferencesDto>(),
        response = describe<ContentPreferencesDto>(),
    ),
    Endpoint(
        "My preferences", Get, "/me/reminders",
        "My reminder settings and when to show the next notifications",
        response = describe<ReminderScheduleDto>(),
    ),
    Endpoint(
        "My preferences", Put, "/me/reminders",
        "Replace my reminder settings",
        request = describe<ReminderSettingsDto>(),
        response = describe<ReminderScheduleDto>(),
    ),

    // My progress
    Endpoint(
        "My progress", Get, "/me/therapy-runs",
        "My therapy history, newest first",
        query = listOf(
            QueryParameter("limit", "Items per page, 1 to 100. Default 20.", "integer"),
            QueryParameter("startedBefore", "Only runs before this time, for the next page."),
        ),
        response = describe<List<TherapyRunResponseDto>>(),
    ),
    Endpoint(
        "My progress", Get, "/me/therapy-runs/{runId}",
        "One of my runs",
        response = describe<TherapyRunResponseDto>(),
    ),
    Endpoint(
        "My progress", Put, "/me/therapy-runs/{runId}",
        "Start, update, or finish a run; the client creates runId as a UUID",
        request = describe<TherapyRunSyncDto>(),
        response = describe<TherapyRunResponseDto>(),
    ),
    Endpoint(
        "My progress", Delete, "/me/therapy-runs/{runId}",
        "Delete one of my runs",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "My progress", Get, "/me/therapy-runs/{runId}/emotions",
        "Emotion results of one of my runs",
        response = describe<List<EmotionReadingDto>>(),
    ),
    Endpoint(
        "My progress", Post, "/me/therapy-runs/{runId}/emotions",
        "Add emotion results from the device, up to 60 per run; needs camera or microphone consent",
        request = describe<EmotionReadingsDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "My progress", Get, "/me/journey",
        "My streaks, totals, and mood trend",
        query = listOf(
            QueryParameter("timeZone", "Such as Africa/Nairobi. Default UTC."),
        ),
        response = describe<JourneyResponseDto>(),
    ),
    Endpoint(
        "My progress", Get, "/me/wellbeing-checks",
        "My latest PHQ-2 checks",
        response = describe<List<WellbeingCheckResponseDto>>(),
    ),
    Endpoint(
        "My progress", Put, "/me/wellbeing-checks/{checkId}",
        "Record a PHQ-2 check; the client creates checkId as a UUID",
        request = describe<WellbeingCheckDto>(),
        response = describe<WellbeingCheckResponseDto>(),
    ),
    Endpoint(
        "My progress", Get, "/me/recommendations",
        "Sessions recommended for me, with reasons",
        query = listOf(
            QueryParameter("limit", "1 to 50. Default 10.", "integer"),
            QueryParameter("mood", "My mood right now, 1 to 5.", "integer"),
            QueryParameter("timeZone", "Such as Africa/Nairobi. Default UTC."),
            QueryParameter("locale", "A language tag, such as en-KE."),
        ),
        response = describe<RecommendationsResponseDto>(),
    ),

    // Analytics
    Endpoint(
        "Analytics", Post, "/me/analytics-events",
        "Send usage events, up to 100 at a time; needs analytics consent",
        request = describe<AnalyticsEventsDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Analytics", Get, "/management/analytics",
        "Usage totals across all users (administrators, developers)",
        query = listOf(QueryParameter("days", "How many past days to include, 1 to 365. Default 30.", "integer")),
        response = describe<AnalyticsSummaryDto>(),
    ),

    // Users
    Endpoint(
        "Users", Get, "/users",
        "Public profiles",
        access = Access.OPTIONAL,
        query = PAGING + listOf(
            QueryParameter("userType", "1 post moderator, 2 events moderator, or 3 psychologist.", "integer"),
        ),
        response = describe<List<PublicUserProfileResponseDto>>(),
    ),
    Endpoint(
        "Users", Get, "/users/{userId}",
        "One public profile",
        access = Access.OPTIONAL,
        response = describe<PublicUserProfileResponseDto>(),
    ),
    Endpoint(
        "Users", Put, "/management/users/{userId}/type",
        "Change a user's type (administrators): 0 regular, 1 post moderator, 2 events moderator, 3 psychologist, 4 administrator, 5 developer",
        request = describe<UserTypeAssignmentDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Users", Get, "/management/invitations",
        "Staff invitations that still work (administrators)",
        response = describe<List<StaffInvitationDto>>(),
    ),
    Endpoint(
        "Users", Post, "/management/invitations",
        "Email a code for registering as staff (administrators), with the same type codes from 1 to 5",
        request = describe<StaffInvitationRequestDto>(),
        success = HttpStatusCode.Created,
        response = describe<StaffInvitationDto>(),
    ),
    Endpoint(
        "Users", Delete, "/management/invitations/{invitationId}",
        "Withdraw a staff invitation",
        success = HttpStatusCode.NoContent,
    ),

    // Communities
    Endpoint(
        "Communities", Get, "/communities",
        "Communities",
        access = Access.OPTIONAL,
        query = PAGING + listOf(
            QueryParameter("approved", "true or false.", "boolean"),
            QueryParameter("ownerId", "Only communities of this user."),
        ),
        response = describe<List<CommunityResponseDto>>(),
    ),
    Endpoint(
        "Communities", Get, "/communities/{communityId}",
        "One community",
        access = Access.OPTIONAL,
        response = describe<CommunityResponseDto>(),
    ),
    Endpoint(
        "Communities", Post, "/communities",
        "Create a community (needs a confirmed email); joinPermission is 0 for open or 1 for approval",
        request = describe<CommunityUpsertDto>(),
        success = HttpStatusCode.Created,
    ),
    Endpoint(
        "Communities", Post, "/communities/bulk",
        "Create several communities",
        request = describe<List<CommunityUpsertDto>>(),
        success = HttpStatusCode.Created,
    ),
    Endpoint(
        "Communities", Put, "/communities/{communityId}",
        "Update a community or transfer it with ownerId",
        request = describe<CommunityUpsertDto>(),
    ),
    Endpoint(
        "Communities", Delete, "/communities/{communityId}",
        "Delete a community",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Communities", Get, "/communities/{communityId}/members",
        "Members",
        access = Access.PUBLIC,
        query = PAGING,
        response = describe<List<CommunityMemberResponseDto>>(),
    ),
    Endpoint(
        "Communities", Post, "/communities/{communityId}/members",
        "Join an open community (needs a confirmed email), or add someone",
        request = describe<CommunityMemberUpsertDto>(),
        success = HttpStatusCode.Created,
    ),
    Endpoint(
        "Communities", Post, "/communities/{communityId}/members/bulk",
        "Add several members",
        request = describe<List<CommunityMemberUpsertDto>>(),
        success = HttpStatusCode.Created,
    ),
    Endpoint(
        "Communities", Put, "/communities/{communityId}/members/{userId}",
        "Change a member's role: MEMBER or MODERATOR",
        request = describe<CommunityMemberRoleUpdateDto>(),
    ),
    Endpoint(
        "Communities", Delete, "/communities/{communityId}/members/{userId}",
        "Leave, or remove a member",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Communities", Get, "/communities/{communityId}/join-requests",
        "Pending requests to join",
        response = describe<List<CommunityJoinRequestResponseDto>>(),
    ),
    Endpoint(
        "Communities", Post, "/communities/{communityId}/join-requests",
        "Ask to join (needs a confirmed email)",
        success = HttpStatusCode.Created,
    ),
    Endpoint(
        "Communities", Post, "/communities/{communityId}/join-requests/{userId}/approve",
        "Approve a request",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Communities", Delete, "/communities/{communityId}/join-requests/{userId}",
        "Reject or withdraw a request",
        success = HttpStatusCode.NoContent,
    ),

    // Therapy sessions
    Endpoint(
        "Therapy sessions", Get, "/therapy-sessions",
        "Published sessions",
        access = Access.PUBLIC,
        query = PAGING + listOf(
            QueryParameter("goal", "A therapy goal, such as GROUNDING."),
            QueryParameter("intensity", "GENTLE, MODERATE, or INTENSE."),
            QueryParameter("locale", "A language tag, such as en-KE."),
        ),
        response = describe<List<PublishedTherapySessionSummaryResponseDto>>(),
    ),
    Endpoint(
        "Therapy sessions", Get, "/therapy-sessions/{therapySessionId}",
        "One published session with its modules",
        access = Access.PUBLIC,
        response = describe<PublishedTherapySessionResponseDto>(),
    ),
    Endpoint(
        "Therapy sessions", Get, "/therapy-sessions/{therapySessionId}/assets/{therapyAssetId}/download",
        "A temporary download link for a file",
        access = Access.PUBLIC,
        response = describe<TherapyAssetDownloadGrantResponseDto>(),
    ),

    // Safety
    Endpoint(
        "Safety", Get, "/crisis-resources",
        "Contacts for people in crisis, for one country and then everywhere",
        access = Access.PUBLIC,
        query = listOf(QueryParameter("country", "An ISO country code, such as KE.")),
        response = describe<List<CrisisResourceDto>>(),
    ),
    Endpoint(
        "Safety", Post, "/therapy-sessions/{therapySessionId}/reports",
        "Report a problem with a session; staff never see who sent it",
        request = describe<ContentReportRequestDto>(),
        success = HttpStatusCode.Created,
        response = describe<ContentReportCreatedDto>(),
    ),
    Endpoint(
        "Safety", Get, "/management/content-reports",
        "Reports about my content, or all of them for administrators and developers",
        query = PAGING + listOf(QueryParameter("status", "OPEN, RESOLVED, or DISMISSED. Default OPEN.")),
        response = describe<List<ContentReportDto>>(),
    ),
    Endpoint(
        "Safety", Put, "/management/content-reports/{reportId}",
        "Close a report (administrators, developers)",
        request = describe<ContentReportDecisionDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Safety", Get, "/management/crisis-resources",
        "All crisis contacts and whether they need checking (psychologists, administrators, developers)",
        response = describe<List<ManagedCrisisResourceDto>>(),
    ),
    Endpoint(
        "Safety", Post, "/management/crisis-resources",
        "Add a crisis contact whose details you have checked",
        request = describe<CrisisResourceUpsertDto>(),
        success = HttpStatusCode.Created,
        response = describe<ManagedCrisisResourceDto>(),
    ),
    Endpoint(
        "Safety", Put, "/management/crisis-resources/{resourceId}",
        "Update a crisis contact, or confirm that it is still right",
        request = describe<CrisisResourceUpsertDto>(),
        response = describe<ManagedCrisisResourceDto>(),
    ),
    Endpoint(
        "Safety", Delete, "/management/crisis-resources/{resourceId}",
        "Remove a crisis contact",
        success = HttpStatusCode.NoContent,
    ),

    // Therapy management
    Endpoint(
        "Therapy management", Get, "/management/therapy-sessions",
        "Sessions I can manage",
        query = PAGING + listOf(
            QueryParameter("status", "DRAFT, IN_REVIEW, PUBLISHED, or ARCHIVED."),
            QueryParameter("authorId", "Only sessions of this author."),
            QueryParameter("goal", "A therapy goal, such as GROUNDING."),
            QueryParameter("intensity", "GENTLE, MODERATE, or INTENSE."),
            QueryParameter("locale", "A language tag, such as en-KE."),
        ),
        response = describe<List<ManagedTherapySessionSummaryResponseDto>>(),
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions",
        "Create a draft (psychologists, administrators, developers)",
        request = describe<TherapyDraftMetadataRequestDto>(),
        success = HttpStatusCode.Created,
        response = describe<CreatedTherapyDraftResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Get, "/management/therapy-sessions/{therapySessionId}",
        "One session in any status",
        response = describe<ManagedTherapySessionResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Put, "/management/therapy-sessions/{therapySessionId}",
        "Update a draft",
        request = describe<TherapyDraftMetadataRequestDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Delete, "/management/therapy-sessions/{therapySessionId}",
        "Delete a draft",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Get, "/management/therapy-sessions/series/{seriesId}/latest",
        "The latest version in a series",
        response = describe<ManagedTherapySessionResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/versions",
        "Start a new version of published or archived content",
        success = HttpStatusCode.Created,
        response = describe<CreatedTherapyDraftResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/modules",
        "Add a module; publishing needs 3 to 7",
        request = describe<CreateTherapyModuleRequestDto>(),
        success = HttpStatusCode.Created,
        response = describe<CreatedTherapyModuleResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Put, "/management/therapy-sessions/{therapySessionId}/modules/reorder",
        "Reorder all modules",
        request = describe<ReorderTherapyModulesRequestDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Put, "/management/therapy-sessions/{therapySessionId}/modules/{therapyModuleId}",
        "Update a module",
        request = describe<UpdateTherapyModuleRequestDto>(),
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Delete, "/management/therapy-sessions/{therapySessionId}/modules/{therapyModuleId}",
        "Remove a module",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/lifecycle/submit-for-review",
        "Submit a draft for review",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/lifecycle/return-to-draft",
        "Return it to its author (administrators, developers)",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/lifecycle/publish",
        "Publish reviewed content (administrators, developers)",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/lifecycle/archive",
        "Archive published content (administrators, developers)",
        success = HttpStatusCode.NoContent,
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/asset-uploads",
        "Get a temporary upload link for a file",
        request = describe<TherapyAssetUploadRequestDto>(),
        success = HttpStatusCode.Created,
        response = describe<TherapyAssetUploadGrantResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Post, "/management/therapy-sessions/{therapySessionId}/asset-uploads/confirm",
        "Attach an uploaded file",
        request = describe<ConfirmTherapyAssetUploadRequestDto>(),
        response = describe<ConfirmedTherapyAssetResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Get, "/management/therapy-sessions/{therapySessionId}/assets/{therapyAssetId}/download",
        "A temporary download link for a file",
        response = describe<TherapyAssetDownloadGrantResponseDto>(),
    ),
    Endpoint(
        "Therapy management", Delete, "/management/therapy-sessions/{therapySessionId}/assets/{therapyAssetId}",
        "Remove a file from a draft",
        success = HttpStatusCode.NoContent,
    ),
)

private inline fun <reified T> describe(): SerialDescriptor = serializer<T>().descriptor
