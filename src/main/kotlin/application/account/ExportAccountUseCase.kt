package com.simbiri.application.account

import com.simbiri.domain.model.account.CommunityInvolvement
import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ConsentDecision
import com.simbiri.domain.model.preferences.ReminderSettings
import com.simbiri.domain.model.analytics.AnalyticsEvent
import com.simbiri.domain.model.progress.EmotionReading
import com.simbiri.domain.model.progress.WellbeingCheck
import com.simbiri.domain.model.safety.ContentReportRecord
import com.simbiri.domain.model.therapy.TherapyContraindication
import com.simbiri.domain.model.therapy.TherapyRunRecord
import com.simbiri.domain.model.therapy.TherapySession
import com.simbiri.domain.model.user.User
import com.simbiri.domain.repository.AccountRepository
import com.simbiri.domain.repository.AnalyticsRepository
import com.simbiri.domain.repository.ContentReportRepository
import com.simbiri.domain.repository.EmotionReadingRepository
import com.simbiri.domain.repository.TherapyContentRepository
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.repository.UserRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

data class AccountExport(
    val exportedAt: Timestamp,
    val user: User,
    val consentHistory: List<ConsentDecision>,
    val avoidedContent: Set<TherapyContraindication>,
    val reminderSettings: ReminderSettings?,
    val communities: List<CommunityInvolvement>,
    val therapyRuns: List<TherapyRunRecord>,
    val wellbeingChecks: List<WellbeingCheck>,
    val emotionReadings: List<EmotionReading>,
    val analyticsEvents: List<AnalyticsEvent>,
    val contentReports: List<ContentReportRecord>,
    val authoredContent: List<TherapySession>,
)

/**
 * Collects everything stored about the user, except passwords, reset codes,
 * and login tokens, which are secrets rather than information about them.
 *
 * Extend this and AccountRepository.deleteAccount whenever a feature starts
 * storing new personal data.
 */
class ExportAccountUseCase(
    private val userRepository: UserRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val accountRepository: AccountRepository,
    private val progressRepository: TherapyProgressRepository,
    private val contentRepository: TherapyContentRepository,
    private val emotionReadingRepository: EmotionReadingRepository,
    private val analyticsRepository: AnalyticsRepository,
    private val contentReportRepository: ContentReportRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<AccountExport, DataError> =
        try {
            ResultType.Success(
                AccountExport(
                    exportedAt = clock.instant(),
                    user = userRepository.getUserById(userId).orAbort(),
                    consentHistory = preferencesRepository.getConsentHistory(userId).orAbort(),
                    avoidedContent = preferencesRepository.getAvoidedContent(userId).orAbort(),
                    reminderSettings = preferencesRepository.getReminderSettings(userId).orAbort(),
                    communities = accountRepository.getCommunityInvolvement(userId).orAbort(),
                    therapyRuns = progressRepository
                        .getRuns(userId, startedBefore = null, limit = Int.MAX_VALUE).orAbort(),
                    wellbeingChecks = progressRepository
                        .getWellbeingChecks(userId, limit = Int.MAX_VALUE).orAbort(),
                    emotionReadings = emotionReadingRepository.getReadings(userId).orAbort(),
                    analyticsEvents = analyticsRepository.getEvents(userId).orAbort(),
                    contentReports = contentReportRepository.getReportsBy(userId).orAbort(),
                    authoredContent = contentRepository.getTherapySessions(authorId = userId).orAbort(),
                )
            )
        } catch (e: Aborted) {
            ResultType.Failure(e.error)
        }

    private class Aborted(
        val error: DataError,
    ) : Exception()

    private fun <T> ResultType<T, DataError>.orAbort(): T = when (this) {
        is ResultType.Success -> data
        is ResultType.Failure -> throw Aborted(error)
    }
}
