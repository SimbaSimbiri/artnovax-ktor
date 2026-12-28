package com.simbiri.presentation.utils

import io.ktor.server.application.log
import io.ktor.server.routing.Route
import io.ktor.server.routing.application
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Runs work without delaying the response. Failures are only logged.
 */
fun Route.launchInBackground(
    name: String,
    work: suspend () -> Unit,
) {
    application.launch {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            application.log.error("$name failed unexpectedly.", e)
        }
    }
}
