package com.simbiri.domain.health

fun interface DatabaseHealth {
    suspend fun isReachable(): Boolean
}
