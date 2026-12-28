package com.simbiri.presentation.config

import com.simbiri.presentation.routes.HEALTH_PATH
import io.ktor.server.application.*
import io.ktor.server.request.path
import io.ktor.server.plugins.calllogging.*
import org.slf4j.event.Level


fun Application.configureLogging() {
    install(CallLogging){
        level = Level.INFO
        // Hosting platforms poll this, which would drown out other requests.
        filter { call -> call.request.path() != HEALTH_PATH }
    }
}
