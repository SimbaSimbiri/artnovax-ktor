package com.simbiri

import com.simbiri.presentation.config.configureAnalyticsRetention
import com.simbiri.presentation.config.configureAuthentication
import com.simbiri.presentation.config.configureKoin
import com.simbiri.presentation.config.configureLogging
import com.simbiri.presentation.config.configureRateLimiting
import com.simbiri.presentation.config.configureRefreshSessionCleanup
import com.simbiri.presentation.config.configureRouting
import com.simbiri.presentation.config.configureSerialization
import com.simbiri.presentation.config.configureStatusPages
import com.simbiri.presentation.config.configureValidation
import io.ktor.server.application.*

fun main(args: Array<String>) {
    io.ktor.server.netty.EngineMain.main(args)
}

fun Application.module() {
    configureKoin()
    configureLogging()
    configureRefreshSessionCleanup()
    configureAnalyticsRetention()
    configureSerialization()
    configureAuthentication()
    configureRateLimiting()
    configureRouting()
    configureValidation()
    configureStatusPages()
}
