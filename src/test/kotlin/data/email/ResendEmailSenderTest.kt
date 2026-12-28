package com.simbiri.data.email

import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ResendEmailSenderTest {
    private class Received(val headers: Map<String, String?>, val body: String)

    private val received = CopyOnWriteArrayList<Received>()
    private val statuses = ArrayDeque<Int>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/emails") { exchange ->
            val headers = listOf("Authorization", "User-Agent", "Idempotency-Key")
                .associateWith { exchange.requestHeaders.getFirst(it) }
            received += Received(headers, exchange.requestBody.readBytes().decodeToString())
            exchange.sendResponseHeaders(statuses.removeFirst(), -1)
            exchange.close()
        }
        start()
    }
    private val sender = ResendEmailSender(
        ResendSettings("test-key", "App <no-reply@example.com>", "http://127.0.0.1:${server.address.port}"),
        retryDelayMillis = 1,
    )
    private val message = EmailMessage("person@example.com", "Subject", "Line one\n\"two\"")

    @After
    fun stop() = server.stop(0)

    @Test
    fun `sends the message with the required headers`() {
        statuses += 200

        assertIs<ResultType.Success<Unit>>(send())

        val request = received.single()
        assertEquals("Bearer test-key", request.headers["Authorization"])
        assertNotNull(request.headers["User-Agent"])
        val body = Json.parseToJsonElement(request.body).jsonObject
        assertEquals("App <no-reply@example.com>", body.getValue("from").jsonPrimitive.content)
        assertEquals("person@example.com", body.getValue("to").jsonArray.single().jsonPrimitive.content)
        assertEquals("Line one\n\"two\"", body.getValue("text").jsonPrimitive.content)
    }

    @Test
    fun `temporary failures are retried as the same email`() {
        statuses += listOf(429, 503, 200)

        assertIs<ResultType.Success<Unit>>(send())

        assertEquals(3, received.size)
        assertEquals(1, received.map { it.headers["Idempotency-Key"] }.toSet().size)
    }

    @Test
    fun `permanent failures are not retried`() {
        statuses += 403

        assertIs<ResultType.Failure<DataError>>(send())
        assertEquals(1, received.size)
    }

    @Test
    fun `gives up after three attempts`() {
        statuses += listOf(500, 500, 500)

        assertIs<ResultType.Failure<DataError>>(send())
        assertEquals(3, received.size)
    }

    @Test
    fun `settings need both values and hide the key`() {
        assertNull(ResendSettings.fromEnvironment(mapOf("RESEND_API_KEY" to "key")))
        assertNull(ResendSettings.fromEnvironment(mapOf("EMAIL_FROM" to "a@example.com")))

        val settings = assertNotNull(
            ResendSettings.fromEnvironment(mapOf("RESEND_API_KEY" to " secret ", "EMAIL_FROM" to "a@example.com"))
        )
        assertEquals("secret", settings.apiKey)
        assertFalse("secret" in settings.toString())
        assertFalse("person@example.com" in message.toString())
    }

    private fun send() = runBlocking { sender.send(message) }
}
