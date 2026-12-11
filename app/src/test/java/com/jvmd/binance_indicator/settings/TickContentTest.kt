package com.jvmd.binance_indicator.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TickContentTest {
    @Test
    fun parsesPairsAndTicks() {
        assertEquals(
            listOf(PairConfig("BTCUSDT", listOf("0.01", "100")), PairConfig("1000SATSUSDT", listOf("1"))),
            TickContent.parse("btc/usdt: 0.01, 100\n\n1000SATSUSDT 1"),
        )
    }

    @Test
    fun mergesRepeatedPairs() {
        assertEquals(
            listOf(PairConfig("BTCUSDT", listOf("1", "10", "5")), PairConfig("ETHUSDT", listOf("1", "10"))),
            TickContent.parse("BTCUSDT ETHUSDT 1 10\nBTCUSDT 10 5"),
        )
    }

    @Test
    fun rejectsInvalidInput() {
        for (text in listOf("", "0.01 1", "BTCUSDT", "BTCUSDT 0,01", "BTCUSDT -1"))
            assertThrows(text, TickContentException::class.java) { TickContent.parse(text) }
    }
}
