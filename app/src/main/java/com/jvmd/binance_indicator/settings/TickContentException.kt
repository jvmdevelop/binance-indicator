package com.jvmd.binance_indicator.settings

sealed class TickContentException : IllegalArgumentException() {
    class UnknownToken(val token: String) : TickContentException()
    class NoPair(val line: String) : TickContentException()
    class NoTicks(val line: String) : TickContentException()
    class NonPositiveTick : TickContentException()
    class Empty : TickContentException()
}
