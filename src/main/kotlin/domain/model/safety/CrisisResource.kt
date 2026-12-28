package com.simbiri.domain.model.safety

import com.simbiri.domain.model.common.Timestamp
import com.simbiri.domain.model.common.WebAddress
import java.time.Duration
import java.util.Locale
import java.util.UUID

/**
 * A service that helps people in crisis.
 */
data class CrisisResource(
    val id: UUID,

    /** An ISO country code such as KE, or null for services everywhere. */
    val countryCode: String?,
    val name: String,
    val description: String,
    val phone: String?,
    val textNumber: String?,
    val website: String?,

    /** Such as "24 hours, every day". */
    val availability: String,

    /** Lower values are shown first. */
    val sortOrder: Int,

    /** When a qualified person last confirmed that the details are right. */
    val verifiedAt: Timestamp,
) {
    fun needsReview(
        now: Timestamp,
    ): Boolean = verifiedAt < now - REVIEW_INTERVAL

    /**
     * Returns what is wrong, or null. Mistakes here can keep someone from
     * getting help.
     */
    fun problem(): String? = when {
        countryCode != null && !isCountryCode(countryCode) ->
            "countryCode must be an ISO code such as KE, or null."

        name.length !in 2..150 -> "name must have 2 to 150 characters."
        description.length !in 1..500 -> "description must have 1 to 500 characters."
        availability.length !in 1..100 -> "availability must have 1 to 100 characters."
        phone == null && textNumber == null && website == null ->
            "Give at least one of phone, textNumber, or website."

        listOfNotNull(phone, textNumber).any { !PHONE.matches(it) || it.none(Char::isDigit) } ->
            "Phone numbers may contain only digits, spaces, and + * # - ( )."

        website != null && !WebAddress.isPublic(website) ->
            "website must be a complete http or https address."

        else -> null
    }

    companion object {
        private val REVIEW_INTERVAL: Duration = Duration.ofDays(180)
        private val PHONE = Regex("[0-9 +*#()-]{2,30}")
        private val COUNTRY_CODES = Locale.getISOCountries().toSet()

        fun isCountryCode(
            value: String,
        ): Boolean = value in COUNTRY_CODES
    }
}
