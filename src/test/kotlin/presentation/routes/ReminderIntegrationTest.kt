package com.simbiri.presentation.routes

import com.simbiri.support.database.ApiPostgresTest
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Requires Docker.
 */
class ReminderIntegrationTest : ApiPostgresTest() {

    @Test
    fun `settings are saved, replaced, exported, and private`() = api {
        val user = insertUser()
        val initial = json(expect(HttpStatusCode.OK, HttpMethod.Get, REMINDERS, user))
        assertEquals("false", initial.settings("reminderEnabled"))
        assertEquals(JsonNull, initial.getValue("nextReminderAt"))

        val saved = json(expect(HttpStatusCode.OK, HttpMethod.Put, REMINDERS, user, body(time = "19:30")))
        assertEquals("19:30", saved.settings("reminderTime"))
        assertEquals("Africa/Nairobi", saved.settings("timeZone"))
        val next = Instant.parse(saved.getValue("nextReminderAt").jsonPrimitive.content)
        assertTrue(next > Instant.now())
        assertEquals(LocalTime.of(19, 30), next.atZone(ZoneId.of("Africa/Nairobi")).toLocalTime())

        expect(HttpStatusCode.OK, HttpMethod.Put, REMINDERS, user, body(time = "08:15"))
        assertEquals("08:15", json(expect(HttpStatusCode.OK, HttpMethod.Get, REMINDERS, user)).settings("reminderTime"))

        val export = json(expect(HttpStatusCode.OK, HttpMethod.Get, "/me/export", user))
        assertEquals("08:15", export.getValue("reminderSettings").jsonObject.getValue("reminderTime").jsonPrimitive.content)
        assertEquals("false", json(expect(HttpStatusCode.OK, HttpMethod.Get, REMINDERS, insertUser())).settings("reminderEnabled"))
    }

    @Test
    fun `invalid settings are rejected`() = api {
        val user = insertUser()

        listOf(
            body(time = "23:00"),
            body(time = "7pm"),
            body(time = "25:00"),
            body(timeZone = "Nowhere"),
            body(frequency = "HOURLY"),
            "{}",
        ).forEach { body -> expect(HttpStatusCode.BadRequest, HttpMethod.Put, REMINDERS, user, body) }

        assertEquals("false", json(expect(HttpStatusCode.OK, HttpMethod.Get, REMINDERS, user)).settings("reminderEnabled"))
    }

    private fun body(
        time: String = "19:00",
        timeZone: String = "Africa/Nairobi",
        frequency: String = "DAILY",
    ) = """{"reminderEnabled":true,"frequency":"$frequency","reminderTime":"$time","quietFrom":"22:00",""" +
            """"quietUntil":"07:00","nudgeEnabled":true,"timeZone":"$timeZone"}"""

    private fun json(body: String): JsonObject = Json.parseToJsonElement(body).jsonObject

    private fun JsonObject.settings(key: String): String =
        getValue("settings").jsonObject.getValue(key).jsonPrimitive.content

    private companion object {
        const val REMINDERS = "/me/reminders"
    }
}
