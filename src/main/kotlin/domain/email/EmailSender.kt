package com.simbiri.domain.email

import com.simbiri.domain.util.DataError
import com.simbiri.domain.util.ResultType

data class EmailMessage(
    val to: String,
    val subject: String,
    val text: String,
) {
    /** Keeps addresses and codes out of logs. */
    override fun toString(): String = "EmailMessage(subject=$subject)"
}

fun interface EmailSender {
    suspend fun send(
        message: EmailMessage,
    ): ResultType<Unit, DataError>
}
