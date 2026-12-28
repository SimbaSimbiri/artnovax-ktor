package com.simbiri.presentation.config

import com.simbiri.application.analytics.DeleteOldAnalyticsUseCase
import com.simbiri.domain.util.ResultType
import io.ktor.server.application.Application
import io.ktor.server.application.log
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.ktor.ext.inject
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/**
 * Deletes expired analytics events shortly after startup and then daily.
 */
fun Application.configureAnalyticsRetention() {
    val deleteOldAnalyticsUseCase: DeleteOldAnalyticsUseCase by inject()

    launch(CoroutineName("analytics-retention")) {
        delay(1.minutes)

        while (true) {
            when (val result = deleteOldAnalyticsUseCase()) {
                is ResultType.Success -> log.info("Analytics retention deleted ${result.data} events.")
                is ResultType.Failure -> log.error("Analytics retention failed. ${result.error}")
            }
            delay(1.days)
        }
    }
}
