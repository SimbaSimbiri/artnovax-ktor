package com.simbiri.presentation.routes.path

import com.simbiri.domain.model.preferences.ConsentType
import io.ktor.resources.Resource

@Resource("/me/consents")
class ConsentsRoutesPath {

    @Resource("{type}")
    data class ByType(
        val type: ConsentType,
        val parent: ConsentsRoutesPath = ConsentsRoutesPath(),
    )
}

@Resource("/me/content-preferences")
class ContentPreferencesRoutesPath

@Resource("/me/reminders")
class RemindersRoutesPath

@Resource("/me/recommendations")
data class RecommendationsRoutesPath(
    val limit: Int = 10,
    val mood: Int? = null,
    val timeZone: String = "UTC",
    val locale: String? = null,
)
