package com.simbiri.di

import com.simbiri.application.auth.AuthenticateUserUseCase
import com.simbiri.application.auth.ChangeCurrentUserPasswordUseCase
import com.simbiri.application.auth.CleanupRefreshSessionsUseCase
import com.simbiri.application.auth.LogoutAllDevicesUseCase
import com.simbiri.application.auth.LogoutCurrentDeviceUseCase
import com.simbiri.application.auth.ProvisionAuthenticationCredentialUseCase
import com.simbiri.application.auth.RefreshAccessTokenUseCase
import com.simbiri.application.auth.CheckStaffInvitationUseCase
import com.simbiri.application.auth.ManageStaffInvitationsUseCase
import com.simbiri.application.auth.RegisterUserUseCase
import com.simbiri.application.auth.ValidateAccessTokenSessionUseCase
import com.simbiri.application.account.*
import com.simbiri.application.analytics.*
import com.simbiri.application.auth.CurrentPasswordVerifier
import com.simbiri.application.auth.ConfirmEmailVerificationUseCase
import com.simbiri.application.auth.EmailCodes
import com.simbiri.application.auth.RequestPasswordResetUseCase
import com.simbiri.application.auth.SendEmailVerificationUseCase
import com.simbiri.application.auth.ResetPasswordUseCase
import com.simbiri.application.community.*
import com.simbiri.application.preferences.*
import com.simbiri.application.safety.*
import com.simbiri.application.progress.*
import com.simbiri.application.recommendation.GetRecommendationsUseCase
import com.simbiri.domain.recommendation.RuleBasedSessionRecommender
import com.simbiri.domain.recommendation.SessionRecommender
import com.simbiri.application.community.context.CommunityContextLoader
import com.simbiri.application.community.joinrequest.*
import com.simbiri.application.community.member.*
import com.simbiri.application.therapy.context.TherapyContentContextLoader
import com.simbiri.application.therapy.session.CreateNextTherapyVersionUseCase
import com.simbiri.application.user.AssignUserTypeUseCase
import com.simbiri.application.therapy.lifecycle.ArchiveTherapyContentUseCase
import com.simbiri.application.therapy.lifecycle.PublishTherapyContentUseCase
import com.simbiri.application.therapy.lifecycle.ReturnTherapyContentToDraftUseCase
import com.simbiri.application.therapy.lifecycle.SubmitTherapyContentForReviewUseCase
import com.simbiri.application.therapy.module.AddTherapyModuleUseCase
import com.simbiri.application.therapy.module.RemoveTherapyModuleUseCase
import com.simbiri.application.therapy.module.ReorderTherapyModulesUseCase
import com.simbiri.application.therapy.module.UpdateTherapyModuleUseCase
import com.simbiri.application.therapy.query.*
import com.simbiri.application.therapy.session.CreateTherapyDraftUseCase
import com.simbiri.application.therapy.session.DeleteTherapyDraftUseCase
import com.simbiri.application.therapy.session.UpdateTherapyDraftUseCase
import com.simbiri.application.user.*
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import java.time.Clock
import com.simbiri.application.therapy.asset.RemoveTherapyAssetUseCase
import com.simbiri.application.therapy.asset.RequestTherapyAssetUploadUseCase
import com.simbiri.application.therapy.asset.UnusedMediaCleaner
import com.simbiri.application.therapy.asset.TherapyAssetStorageKeyFactory
import com.simbiri.application.therapy.asset.ConfirmTherapyAssetUploadUseCase
import com.simbiri.application.therapy.asset.GetManagedTherapyAssetDownloadUseCase
import com.simbiri.application.therapy.asset.GetPublishedTherapyAssetDownloadUseCase


/**
 * Provides application-layer dependencies.
 *
 * Repository and database definitions remain in dataModule.
 */
val applicationModule = module {

    /*
     * One application clock keeps date-dependent behavior consistent
     * and allows deterministic replacement in tests.
     */
    single<Clock> {
        Clock.systemUTC()
    }

    // Authentication credential operations
    singleOf(::ValidateAccessTokenSessionUseCase)
    singleOf(::ProvisionAuthenticationCredentialUseCase)
    singleOf(::AuthenticateUserUseCase)
    singleOf(::RegisterUserUseCase)
    singleOf(::CheckStaffInvitationUseCase)
    singleOf(::ManageStaffInvitationsUseCase)
    singleOf(::ChangeCurrentUserPasswordUseCase)
    singleOf(::LogoutAllDevicesUseCase)
    singleOf(::LogoutCurrentDeviceUseCase)
    singleOf(::RefreshAccessTokenUseCase)
    singleOf(::CleanupRefreshSessionsUseCase )
    // User use cases
    singleOf(::CreateUserUseCase)
    singleOf(::CreateUsersInBulkUseCase)
    singleOf(::GetUserByIdUseCase)
    singleOf(::GetUsersUseCase)
    singleOf(::UpdateUserUseCase)
    singleOf(::DeleteUserUseCase)
    singleOf(::AssignUserTypeUseCase)
    // Public and authenticated profile ops
    singleOf(::GetPublicUsersUseCase)
    singleOf(::GetPublicUserByIdUseCase)
    singleOf(::GetCurrentUserUseCase)
    singleOf(::UpdateCurrentUserProfileUseCase)

    // Community application support
    singleOf(::CommunityContextLoader)

    // Community use cases
    singleOf(::CreateCommunityUseCase)
    singleOf(::CreateCommunitiesInBulkUseCase)
    singleOf(::GetCommunityByIdUseCase)
    singleOf(::GetCommunitiesUseCase)
    singleOf(::UpdateCommunityUseCase)
    singleOf(::DeleteCommunityUseCase)

    // Community join-request use cases
    singleOf(::RequestToJoinCommunityUseCase)
    singleOf(::GetCommunityJoinRequestsUseCase)
    singleOf(::ApproveCommunityJoinRequestUseCase)
    singleOf(::RemoveCommunityJoinRequestUseCase)

    // Community membership use cases
    singleOf(::AddCommunityMemberUseCase)
    singleOf(::AddCommunityMembersInBulkUseCase)
    singleOf(::GetCommunityMembersUseCase)
    singleOf(::UpdateCommunityMemberRoleUseCase)
    singleOf(::RemoveCommunityMemberUseCase)

    // Therapy-content application support
    singleOf(::TherapyContentContextLoader)

    // Therapy draft operations
    singleOf(::CreateTherapyDraftUseCase)
    singleOf(::UpdateTherapyDraftUseCase)
    singleOf(::DeleteTherapyDraftUseCase)
    singleOf(::CreateNextTherapyVersionUseCase)

    // Therapy module operations
    singleOf(::AddTherapyModuleUseCase)
    singleOf(::UpdateTherapyModuleUseCase)
    singleOf(::ReorderTherapyModulesUseCase)
    singleOf(::RemoveTherapyModuleUseCase)

    // Therapy lifecycle operations
    singleOf(::SubmitTherapyContentForReviewUseCase)
    singleOf(::ReturnTherapyContentToDraftUseCase)
    singleOf(::PublishTherapyContentUseCase)
    singleOf(::ArchiveTherapyContentUseCase)

    // Therapy-content queries
    singleOf(::GetPublishedTherapySessionsUseCase)
    singleOf(::GetPublishedTherapySessionByIdUseCase)
    singleOf(::GetManagedTherapySessionsUseCase)
    singleOf(::GetManagedTherapySessionByIdUseCase)
    singleOf(::GetLatestManagedTherapySessionVersionUseCase)

    // Therapy progress
    singleOf(::SyncTherapyRunUseCase)
    singleOf(::GetTherapyRunsUseCase)
    singleOf(::GetTherapyRunUseCase)
    singleOf(::DeleteTherapyRunUseCase)
    singleOf(::GetJourneySummaryUseCase)
    singleOf(::RecordWellbeingCheckUseCase)
    singleOf(::GetWellbeingChecksUseCase)

    // Account export and deletion
    singleOf(::CurrentPasswordVerifier)
    singleOf(::EmailCodes)
    singleOf(::SendEmailVerificationUseCase)
    singleOf(::ConfirmEmailVerificationUseCase)
    singleOf(::RequestPasswordResetUseCase)
    singleOf(::ResetPasswordUseCase)
    singleOf(::ExportAccountUseCase)
    singleOf(::GetAccountDeletionPlanUseCase)
    singleOf(::DeleteAccountUseCase)

    // Consents and content preferences
    singleOf(::GetConsentsUseCase)
    singleOf(::DecideConsentUseCase)
    singleOf(::GetAvoidedContentUseCase)
    singleOf(::UpdateAvoidedContentUseCase)
    singleOf(::GetReminderScheduleUseCase)
    singleOf(::UpdateReminderSettingsUseCase)

    // Consent-based analytics and emotion readings
    singleOf(::ConsentGuard)
    singleOf(::RecordAnalyticsEventsUseCase)
    singleOf(::GetAnalyticsSummaryUseCase)
    singleOf(::RecordEmotionReadingsUseCase)
    singleOf(::GetEmotionReadingsUseCase)
    singleOf(::DeleteOldAnalyticsUseCase)

    // Safety
    singleOf(::GetCrisisResourcesUseCase)
    singleOf(::ManageCrisisResourcesUseCase)
    singleOf(::ReportContentUseCase)
    singleOf(::GetContentReportsUseCase)
    singleOf(::CloseContentReportUseCase)

    // Recommendations
    single<SessionRecommender> { RuleBasedSessionRecommender() }
    singleOf(::GetRecommendationsUseCase)

    // s3 asset uploads
    // Therapy asset workflows
    single { TherapyAssetStorageKeyFactory() }
    singleOf(::RequestTherapyAssetUploadUseCase)
    singleOf(::ConfirmTherapyAssetUploadUseCase)
    singleOf(::RemoveTherapyAssetUseCase)
    singleOf(::UnusedMediaCleaner)
    singleOf(::GetPublishedTherapyAssetDownloadUseCase)
    singleOf(::GetManagedTherapyAssetDownloadUseCase)
}
