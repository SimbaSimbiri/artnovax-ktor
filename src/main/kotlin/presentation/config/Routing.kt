package com.simbiri.presentation.config

import com.simbiri.application.account.*
import com.simbiri.application.analytics.*
import com.simbiri.domain.health.DatabaseHealth
import io.ktor.server.plugins.ratelimit.rateLimit
import com.simbiri.application.community.joinrequest.*
import com.simbiri.application.preferences.*
import com.simbiri.application.safety.*
import java.time.Clock
import com.simbiri.application.progress.*
import com.simbiri.application.recommendation.GetRecommendationsUseCase
import com.simbiri.application.therapy.session.CreateNextTherapyVersionUseCase
import com.simbiri.application.user.AssignUserTypeUseCase
import com.simbiri.application.auth.AuthenticateUserUseCase
import com.simbiri.application.auth.ConfirmEmailVerificationUseCase
import com.simbiri.application.auth.RequestPasswordResetUseCase
import com.simbiri.application.auth.SendEmailVerificationUseCase
import com.simbiri.application.auth.ResetPasswordUseCase
import com.simbiri.application.auth.ChangeCurrentUserPasswordUseCase
import com.simbiri.application.auth.LogoutAllDevicesUseCase
import com.simbiri.application.auth.LogoutCurrentDeviceUseCase
import com.simbiri.application.auth.RefreshAccessTokenUseCase
import com.simbiri.application.auth.ManageStaffInvitationsUseCase
import com.simbiri.application.auth.RegisterUserUseCase
import com.simbiri.application.community.*
import com.simbiri.application.community.member.*
import com.simbiri.application.therapy.module.AddTherapyModuleUseCase
import com.simbiri.application.therapy.module.RemoveTherapyModuleUseCase
import com.simbiri.application.therapy.module.ReorderTherapyModulesUseCase
import com.simbiri.application.therapy.module.UpdateTherapyModuleUseCase
import com.simbiri.application.therapy.query.*
import com.simbiri.application.user.*
import com.simbiri.presentation.routes.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.resources.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject
import kotlin.getValue
import com.simbiri.application.therapy.session.CreateTherapyDraftUseCase
import com.simbiri.application.therapy.session.DeleteTherapyDraftUseCase
import com.simbiri.application.therapy.session.UpdateTherapyDraftUseCase
import com.simbiri.application.therapy.lifecycle.ArchiveTherapyContentUseCase
import com.simbiri.application.therapy.lifecycle.PublishTherapyContentUseCase
import com.simbiri.application.therapy.lifecycle.ReturnTherapyContentToDraftUseCase
import com.simbiri.application.therapy.lifecycle.SubmitTherapyContentForReviewUseCase
import com.simbiri.application.therapy.asset.RemoveTherapyAssetUseCase
import com.simbiri.application.therapy.asset.RequestTherapyAssetUploadUseCase
import com.simbiri.application.therapy.asset.ConfirmTherapyAssetUploadUseCase
import com.simbiri.application.therapy.asset.GetManagedTherapyAssetDownloadUseCase
import com.simbiri.application.therapy.asset.GetPublishedTherapyAssetDownloadUseCase


fun Application.configureRouting() {
    install(Resources)

    // Public user-profile ops
    val getPublicUserByIdUseCase: GetPublicUserByIdUseCase by inject()
    val getPublicUsersUseCase: GetPublicUsersUseCase by inject()

    // Authenticated current-user profile
    val getCurrentUserUseCase: GetCurrentUserUseCase by inject()
    val updateCurrentUserProfileUseCase: UpdateCurrentUserProfileUseCase by inject()

    // Password authentication
    val authenticateUserUseCase: AuthenticateUserUseCase by inject()
    val registerUserUseCase: RegisterUserUseCase by inject()
    val changeCurrentUserPasswordUseCase: ChangeCurrentUserPasswordUseCase by inject()
    val logoutAllDevicesUseCase: LogoutAllDevicesUseCase by inject()
    val logoutCurrentDeviceUseCase: LogoutCurrentDeviceUseCase by inject()
    val refreshAccessTokenUseCase: RefreshAccessTokenUseCase by inject()

    // Community use cases
    val createCommunityUseCase: CreateCommunityUseCase by inject()
    val createCommunitiesInBulkUseCase: CreateCommunitiesInBulkUseCase by inject()
    val getCommunityByIdUseCase: GetCommunityByIdUseCase by inject()
    val getCommunitiesUseCase: GetCommunitiesUseCase by inject()
    val updateCommunityUseCase: UpdateCommunityUseCase by inject()
    val deleteCommunityUseCase: DeleteCommunityUseCase by inject()

    // Community membership use cases
    val addCommunityMemberUseCase: AddCommunityMemberUseCase by inject()
    val addCommunityMembersInBulkUseCase: AddCommunityMembersInBulkUseCase by inject()
    val getCommunityMembersUseCase: GetCommunityMembersUseCase by inject()
    val updateCommunityMemberRoleUseCase: UpdateCommunityMemberRoleUseCase by inject()
    val removeCommunityMemberUseCase: RemoveCommunityMemberUseCase by inject()

    // Community join-request use cases
    val requestToJoinCommunityUseCase: RequestToJoinCommunityUseCase by inject()
    val getCommunityJoinRequestsUseCase: GetCommunityJoinRequestsUseCase by inject()
    val approveCommunityJoinRequestUseCase: ApproveCommunityJoinRequestUseCase by inject()
    val removeCommunityJoinRequestUseCase: RemoveCommunityJoinRequestUseCase by inject()

    val databaseHealth: DatabaseHealth by inject()

    // Password reset and email verification
    val sendEmailVerificationUseCase: SendEmailVerificationUseCase by inject()
    val confirmEmailVerificationUseCase: ConfirmEmailVerificationUseCase by inject()
    val requestPasswordResetUseCase: RequestPasswordResetUseCase by inject()
    val resetPasswordUseCase: ResetPasswordUseCase by inject()

    // Therapy progress
    val syncTherapyRunUseCase: SyncTherapyRunUseCase by inject()
    val getTherapyRunsUseCase: GetTherapyRunsUseCase by inject()
    val getTherapyRunUseCase: GetTherapyRunUseCase by inject()
    val deleteTherapyRunUseCase: DeleteTherapyRunUseCase by inject()
    val getJourneySummaryUseCase: GetJourneySummaryUseCase by inject()
    val recordWellbeingCheckUseCase: RecordWellbeingCheckUseCase by inject()
    val getWellbeingChecksUseCase: GetWellbeingChecksUseCase by inject()

    // Account export and deletion
    val exportAccountUseCase: ExportAccountUseCase by inject()
    val getAccountDeletionPlanUseCase: GetAccountDeletionPlanUseCase by inject()
    val deleteAccountUseCase: DeleteAccountUseCase by inject()

    // Consent-based analytics and emotion readings
    val recordAnalyticsEventsUseCase: RecordAnalyticsEventsUseCase by inject()
    val getAnalyticsSummaryUseCase: GetAnalyticsSummaryUseCase by inject()
    val recordEmotionReadingsUseCase: RecordEmotionReadingsUseCase by inject()
    val getEmotionReadingsUseCase: GetEmotionReadingsUseCase by inject()

    // Safety
    val clock: Clock by inject()
    val getCrisisResourcesUseCase: GetCrisisResourcesUseCase by inject()
    val manageCrisisResourcesUseCase: ManageCrisisResourcesUseCase by inject()
    val reportContentUseCase: ReportContentUseCase by inject()
    val getContentReportsUseCase: GetContentReportsUseCase by inject()
    val closeContentReportUseCase: CloseContentReportUseCase by inject()

    // Preferences and recommendations
    val getReminderScheduleUseCase: GetReminderScheduleUseCase by inject()
    val updateReminderSettingsUseCase: UpdateReminderSettingsUseCase by inject()
    val getConsentsUseCase: GetConsentsUseCase by inject()
    val decideConsentUseCase: DecideConsentUseCase by inject()
    val getAvoidedContentUseCase: GetAvoidedContentUseCase by inject()
    val updateAvoidedContentUseCase: UpdateAvoidedContentUseCase by inject()
    val getRecommendationsUseCase: GetRecommendationsUseCase by inject()

    // User administration
    val assignUserTypeUseCase: AssignUserTypeUseCase by inject()
    val manageStaffInvitationsUseCase: ManageStaffInvitationsUseCase by inject()

    // Public therapy-content query use cases
    val getPublishedTherapySessionsUseCase: GetPublishedTherapySessionsUseCase by inject()
    val getPublishedTherapySessionByIdUseCase: GetPublishedTherapySessionByIdUseCase by inject()
    // Managed therapy-content query use cases
    val getManagedTherapySessionsUseCase: GetManagedTherapySessionsUseCase by inject()
    val getManagedTherapySessionByIdUseCase: GetManagedTherapySessionByIdUseCase by inject()
    val getLatestManagedTherapySessionVersionUseCase: GetLatestManagedTherapySessionVersionUseCase by inject()
    // Managed therapy-content draft mutations
    val createTherapyDraftUseCase: CreateTherapyDraftUseCase by inject()
    val updateTherapyDraftUseCase: UpdateTherapyDraftUseCase by inject()
    val deleteTherapyDraftUseCase: DeleteTherapyDraftUseCase by inject()
    val createNextTherapyVersionUseCase: CreateNextTherapyVersionUseCase by inject()
    // Managed therapy-module mutations
    val addTherapyModuleUseCase: AddTherapyModuleUseCase by inject()
    val updateTherapyModuleUseCase: UpdateTherapyModuleUseCase by inject()
    val reorderTherapyModulesUseCase: ReorderTherapyModulesUseCase by inject()
    val removeTherapyModuleUseCase: RemoveTherapyModuleUseCase by inject()
    // Managed therapy-content lifecycle mutations
    val submitTherapyContentForReviewUseCase: SubmitTherapyContentForReviewUseCase by inject()
    val returnTherapyContentToDraftUseCase: ReturnTherapyContentToDraftUseCase by inject()
    val publishTherapyContentUseCase: PublishTherapyContentUseCase by inject()
    val archiveTherapyContentUseCase: ArchiveTherapyContentUseCase by inject()
    // Managed therapy-asset uploads
    val requestTherapyAssetUploadUseCase: RequestTherapyAssetUploadUseCase by inject()
    // Therapy asset workflows
    val confirmTherapyAssetUploadUseCase: ConfirmTherapyAssetUploadUseCase by inject()
    val getPublishedTherapyAssetDownloadUseCase: GetPublishedTherapyAssetDownloadUseCase by inject()
    val removeTherapyAssetUseCase: RemoveTherapyAssetUseCase by inject()
    val getManagedTherapyAssetDownloadUseCase: GetManagedTherapyAssetDownloadUseCase by inject()


    routing {
        root()
        healthRoutes(databaseHealth = databaseHealth)
        documentationRoutes()
        crisisResourceRoutes(getCrisisResourcesUseCase = getCrisisResourcesUseCase)

        rateLimit(AUTHENTICATION_RATE_LIMIT) {
            authenticationRoutes(authenticateUserUseCase = authenticateUserUseCase)
            refreshAuthenticationRoutes (refreshAccessTokenUseCase = refreshAccessTokenUseCase)
            logoutAuthenticationRoutes(logoutCurrentDeviceUseCase =logoutCurrentDeviceUseCase,)
            registrationRoutes(
                registerUserUseCase = registerUserUseCase,
                sendEmailVerificationUseCase = sendEmailVerificationUseCase,
            )
            passwordResetRoutes(
                requestPasswordResetUseCase = requestPasswordResetUseCase,
                resetPasswordUseCase = resetPasswordUseCase,
            )
        }

        // Signed-in viewers may see more, such as social links
        authenticate(JWT_AUTH_PROVIDER, optional = true) {
            userRoutes(
                getPublicUserByIdUseCase = getPublicUserByIdUseCase,
                getPublicUsersUseCase = getPublicUsersUseCase,
            )

            communityRoutes(
                getCommunityByIdUseCase = getCommunityByIdUseCase,
                getCommunitiesUseCase = getCommunitiesUseCase,
            )
        }

        communityMemberRoutes(
            getCommunityMembersUseCase = getCommunityMembersUseCase,
        )

        publishedTherapyRoutes(
            getPublishedTherapySessionsUseCase = getPublishedTherapySessionsUseCase,
            getPublishedTherapySessionByIdUseCase = getPublishedTherapySessionByIdUseCase,
        )

        publishedTherapyAssetRoutes(
            getPublishedTherapyAssetDownloadUseCase = getPublishedTherapyAssetDownloadUseCase,
        )

        authenticate(JWT_AUTH_PROVIDER) {
            rateLimit(USER_RATE_LIMIT) {
                currentUserRoutes(
                    getCurrentUserUseCase = getCurrentUserUseCase,
                    updateCurrentUserProfileUseCase = updateCurrentUserProfileUseCase
                )

                currentUserPasswordRoutes(
                    changeCurrentUserPasswordUseCase = changeCurrentUserPasswordUseCase,
                )

                currentUserSessionRoutes(
                    logoutAllDevicesUseCase = logoutAllDevicesUseCase,
                )

                communityMutationRoutes(
                    createCommunityUseCase = createCommunityUseCase,
                    createCommunitiesInBulkUseCase = createCommunitiesInBulkUseCase,
                    updateCommunityUseCase = updateCommunityUseCase,
                    deleteCommunityUseCase = deleteCommunityUseCase,
                )
                communityMemberMutationRoutes(
                    addCommunityMemberUseCase = addCommunityMemberUseCase,
                    addCommunityMembersInBulkUseCase = addCommunityMembersInBulkUseCase,
                    updateCommunityMemberRoleUseCase = updateCommunityMemberRoleUseCase,
                    removeCommunityMemberUseCase = removeCommunityMemberUseCase,
                )

                communityJoinRequestRoutes(
                    requestToJoinCommunityUseCase = requestToJoinCommunityUseCase,
                    getCommunityJoinRequestsUseCase = getCommunityJoinRequestsUseCase,
                    approveCommunityJoinRequestUseCase = approveCommunityJoinRequestUseCase,
                    removeCommunityJoinRequestUseCase = removeCommunityJoinRequestUseCase,
                )

                therapyProgressRoutes(
                    syncTherapyRunUseCase = syncTherapyRunUseCase,
                    getTherapyRunsUseCase = getTherapyRunsUseCase,
                    getTherapyRunUseCase = getTherapyRunUseCase,
                    deleteTherapyRunUseCase = deleteTherapyRunUseCase,
                    getJourneySummaryUseCase = getJourneySummaryUseCase,
                    recordWellbeingCheckUseCase = recordWellbeingCheckUseCase,
                    getWellbeingChecksUseCase = getWellbeingChecksUseCase,
                )

                emailVerificationRoutes(
                    sendEmailVerificationUseCase = sendEmailVerificationUseCase,
                    confirmEmailVerificationUseCase = confirmEmailVerificationUseCase,
                )

                analyticsRoutes(
                    recordAnalyticsEventsUseCase = recordAnalyticsEventsUseCase,
                    getAnalyticsSummaryUseCase = getAnalyticsSummaryUseCase,
                    recordEmotionReadingsUseCase = recordEmotionReadingsUseCase,
                    getEmotionReadingsUseCase = getEmotionReadingsUseCase,
                )

                safetyRoutes(
                    manageCrisisResourcesUseCase = manageCrisisResourcesUseCase,
                    reportContentUseCase = reportContentUseCase,
                    getContentReportsUseCase = getContentReportsUseCase,
                    closeContentReportUseCase = closeContentReportUseCase,
                    clock = clock,
                )

                accountRoutes(
                    exportAccountUseCase = exportAccountUseCase,
                    getAccountDeletionPlanUseCase = getAccountDeletionPlanUseCase,
                    deleteAccountUseCase = deleteAccountUseCase,
                )

                userPreferencesRoutes(
                    getConsentsUseCase = getConsentsUseCase,
                    decideConsentUseCase = decideConsentUseCase,
                    getAvoidedContentUseCase = getAvoidedContentUseCase,
                    updateAvoidedContentUseCase = updateAvoidedContentUseCase,
                    getReminderScheduleUseCase = getReminderScheduleUseCase,
                    updateReminderSettingsUseCase = updateReminderSettingsUseCase,
                )

                recommendationRoutes(
                    getRecommendationsUseCase = getRecommendationsUseCase,
                )

                managedUserRoutes(
                    assignUserTypeUseCase = assignUserTypeUseCase,
                )

                staffInvitationRoutes(
                    manageStaffInvitationsUseCase = manageStaffInvitationsUseCase,
                )

                managedTherapyRoutes(
                    getManagedTherapySessionsUseCase = getManagedTherapySessionsUseCase,
                    getManagedTherapySessionByIdUseCase = getManagedTherapySessionByIdUseCase,
                    getLatestManagedTherapySessionVersionUseCase = getLatestManagedTherapySessionVersionUseCase,
                )
                managedTherapyMutationRoutes(
                    createTherapyDraftUseCase = createTherapyDraftUseCase,
                    updateTherapyDraftUseCase = updateTherapyDraftUseCase,
                    deleteTherapyDraftUseCase = deleteTherapyDraftUseCase,
                    createNextTherapyVersionUseCase = createNextTherapyVersionUseCase,
                )
                managedTherapyModuleRoutes(
                    addTherapyModuleUseCase = addTherapyModuleUseCase,
                    updateTherapyModuleUseCase = updateTherapyModuleUseCase,
                    reorderTherapyModulesUseCase = reorderTherapyModulesUseCase,
                    removeTherapyModuleUseCase = removeTherapyModuleUseCase,
                )
                managedTherapyLifecycleRoutes(
                    submitTherapyContentForReviewUseCase = submitTherapyContentForReviewUseCase,
                    returnTherapyContentToDraftUseCase = returnTherapyContentToDraftUseCase,
                    publishTherapyContentUseCase = publishTherapyContentUseCase,
                    archiveTherapyContentUseCase = archiveTherapyContentUseCase,
                )
                managedTherapyAssetUploadRoutes(
                    requestTherapyAssetUploadUseCase = requestTherapyAssetUploadUseCase,
                    confirmTherapyAssetUploadUseCase = confirmTherapyAssetUploadUseCase,
                )
                managedTherapyAssetRoutes(
                    getManagedTherapyAssetDownloadUseCase = getManagedTherapyAssetDownloadUseCase,
                    removeTherapyAssetUseCase = removeTherapyAssetUseCase,
                )
            }
        }
    }
}
