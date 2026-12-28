package com.simbiri.data.email

import com.simbiri.domain.email.EmailMessage
import com.simbiri.domain.email.EmailSender
import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID

data class ResendSettings(
    val apiKey: String,

    /** A sender at a domain verified in Resend, such as ArtNovaX <no-reply@example.com>. */
    val from: String,
    val baseUrl: String = "https://api.resend.com",
) {
    override fun toString(): String = "ResendSettings(from=$from)"

    companion object {
        const val API_KEY_ENV = "RESEND_API_KEY"
        const val FROM_ENV = "EMAIL_FROM"

        /** Returns null unless both variables are set. */
        fun fromEnvironment(
            environment: Map<String, String> = System.getenv(),
        ): ResendSettings? {
            val apiKey = environment[API_KEY_ENV]?.trim().orEmpty()
            val from = environment[FROM_ENV]?.trim().orEmpty()

            return if (apiKey.isEmpty() || from.isEmpty()) null else ResendSettings(apiKey, from)
        }
    }
}

/**
 * Sends email through Resend.
 */
class ResendEmailSender(
    private val settings: ResendSettings,
    private val retryDelayMillis: Long = 1_000,
) : EmailSender {
    private val client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build()

    override suspend fun send(
        message: EmailMessage,
    ): ResultType<Unit, DataError> {
        // Lets Resend recognize a retry of an email it already accepted.
        val idempotencyKey = UUID.randomUUID().toString()
        var problem = "not attempted"

        repeat(MAX_ATTEMPTS) { attempt ->
            if (attempt > 0) delay(retryDelayMillis * attempt)

            try {
                val response = client
                    .sendAsync(request(message, idempotencyKey), HttpResponse.BodyHandlers.ofString())
                    .await()

                when (val status = response.statusCode()) {
                    in 200..299 -> return ResultType.Success(Unit)
                    429, in 500..599 -> problem = "status $status"
                    else -> return failure("status $status: ${response.body().take(MAX_LOGGED_BODY)}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                problem = e::class.simpleName ?: "IOException"
            }
        }

        return failure("$problem after $MAX_ATTEMPTS attempts")
    }

    private fun request(
        message: EmailMessage,
        idempotencyKey: String,
    ): HttpRequest {
        val body = buildJsonObject {
            put("from", settings.from)
            putJsonArray("to") { add(message.to) }
            put("subject", message.subject)
            put("text", message.text)
        }

        return HttpRequest.newBuilder(URI("${settings.baseUrl}/emails"))
            .timeout(TIMEOUT)
            .header("Authorization", "Bearer ${settings.apiKey}")
            .header("Content-Type", "application/json")
            .header("User-Agent", "artnovax-backend/1.0")
            .header("Idempotency-Key", idempotencyKey)
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
            .build()
    }

    private fun failure(
        problem: String,
    ) = ResultType.Failure(DataError.UnknownError("Resend did not accept the email: $problem"))

    private companion object {
        const val MAX_ATTEMPTS = 3
        const val MAX_LOGGED_BODY = 300
        val TIMEOUT: Duration = Duration.ofSeconds(10)
    }
}

/**
 * Used while email is not configured, so that everything else still works.
 */
object UnconfiguredEmailSender : EmailSender {
    override suspend fun send(
        message: EmailMessage,
    ) = ResultType.Failure(
        DataError.UnknownError(
            "Email is not configured. Set ${ResendSettings.API_KEY_ENV} and ${ResendSettings.FROM_ENV}."
        )
    )
}
