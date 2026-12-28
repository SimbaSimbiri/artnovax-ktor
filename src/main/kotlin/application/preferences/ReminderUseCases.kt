package com.simbiri.application.preferences

import com.simbiri.domain.model.common.UserId
import com.simbiri.domain.model.preferences.ReminderSchedule
import com.simbiri.domain.model.preferences.ReminderSettings
import com.simbiri.domain.repository.TherapyProgressRepository
import com.simbiri.domain.repository.UserPreferencesRepository
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import java.time.Clock

/**
 * Tells devices when to notify the user. They should ask again after each
 * therapy run and after each change of the settings.
 */
class GetReminderScheduleUseCase(
    private val preferencesRepository: UserPreferencesRepository,
    private val progressRepository: TherapyProgressRepository,
    private val clock: Clock,
) {

    suspend operator fun invoke(
        userId: UserId,
    ): ResultType<ReminderSchedule, DataError> {
        val settings = when (val result = preferencesRepository.getReminderSettings(userId)) {
            is ResultType.Success -> result.data ?: ReminderSettings.DEFAULT
            is ResultType.Failure -> return result
        }
        val lastPracticedAt = when (val result = progressRepository.getRuns(userId, startedBefore = null, limit = 1)) {
            is ResultType.Success -> result.data.firstOrNull()?.run?.startedAt
            is ResultType.Failure -> return result
        }
        val now = clock.instant()

        return ResultType.Success(
            ReminderSchedule(
                settings = settings,
                nextReminderAt = settings.nextReminder(now, lastPracticedAt),
                nextNudgeAt = settings.nextNudge(now, lastPracticedAt),
            )
        )
    }
}

class UpdateReminderSettingsUseCase(
    private val preferencesRepository: UserPreferencesRepository,
    private val getReminderSchedule: GetReminderScheduleUseCase,
) {

    suspend operator fun invoke(
        userId: UserId,
        settings: ReminderSettings,
    ): ResultType<ReminderSchedule, DataError> {
        if (settings.isReminderInQuietHours) {
            return ResultType.Failure(
                DataError.ValidationError("reminderTime cannot be within the quiet hours.")
            )
        }

        return when (val result = preferencesRepository.saveReminderSettings(userId, settings)) {
            is ResultType.Success -> getReminderSchedule(userId)
            is ResultType.Failure -> result
        }
    }
}
