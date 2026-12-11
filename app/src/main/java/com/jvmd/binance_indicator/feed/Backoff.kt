package com.jvmd.binance_indicator.feed

class Backoff {
    private var attempt = 0

    fun nextDelayMs(): Long {
        val delay = (BASE_MS shl attempt).coerceAtMost(MAX_MS)
        attempt = (attempt + 1).coerceAtMost(MAX_ATTEMPT)
        return delay
    }

    fun reset() {
        attempt = 0
    }

    private companion object {
        const val BASE_MS = 1_000L
        const val MAX_MS = 30_000L
        const val MAX_ATTEMPT = 5
    }
}
