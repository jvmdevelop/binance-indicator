package com.jvmd.binance_indicator

import org.junit.Assert.*
import org.junit.Test

class PressureTest {
    private fun book(bids: List<Level>, asks: List<Level>) = OrderBook().apply { snapshot(10, bids, asks) }

    @Test fun onlyTop20RowsCount() {
        val b = book(
            (0 until 30).map { Level(100.0 - it, if (it < 20) 1 / (100.0 - it) else 1e6) },
            (0 until 30).map { Level(101.0 + it, if (it < 20) 3 / (101.0 + it) else 1e6) },
        )
        val p = b.pressure(1.0)!!
        assertEquals(25.0, p.buyPercent, 1e-9) // 20 / (20 + 60)
        assertFalse(p.partial)
    }

    @Test fun groupingFloorsBidsAndCeilsAsks() {
        // bid 99.9 и 99.1 -> строка 99; ask 100.1 и 100.9 -> строка 101; итого по одной строке
        val b = book(
            (0 until 20).flatMap { listOf(Level(99.9 - it, 1.0), Level(99.1 - it, 1.0)) } + Level(50.0, 1e9),
            (0 until 20).flatMap { listOf(Level(100.1 + it, 1.0), Level(100.9 + it, 1.0)) } + Level(500.0, 1e9),
        )
        val p = b.pressure(1.0)!!
        assertFalse(p.partial)
        assertTrue(p.buyPercent in 40.0..50.0) // дальние 1e9 не попали в 20 строк
    }

    @Test fun floatDivisionKeepsExactTicksApart() {
        val b = book((0 until 20).map { Level(46741.64 - it * 0.01, 1.0) }, (0 until 20).map { Level(46741.65 + it * 0.01, 1.0) })
        assertFalse(b.pressure(0.01)!!.partial)
        assertTrue(b.pressure(100.0)!!.partial)
    }

    @Test fun diffProtocol() {
        val b = book(listOf(Level(1.0, 1.0)), listOf(Level(2.0, 1.0)))
        assertTrue(b.diff(1, 10, listOf(Level(1.0, 0.0)), emptyList())) // старое игнорируется
        assertEquals(1.0, b.bestBid!!, 0.0)
        assertTrue(b.diff(9, 12, listOf(Level(1.5, 1.0)), emptyList()))
        assertEquals(1.5, b.bestBid!!, 0.0)
        assertFalse(b.diff(14, 15, emptyList(), emptyList())) // пропуск
    }

    @Test fun parsing() {
        assertEquals(
            listOf(PairConfig("BTCUSDT", listOf("0.01", "100")), PairConfig("1000SATSUSDT", listOf("1"))),
            TickContent.parse("btc/usdt: 0.01, 100\n\n1000SATSUSDT 1"),
        )
        for (bad in listOf("", "0.01 1", "BTCUSDT", "BTCUSDT 0,01", "BTCUSDT -1"))
            assertThrows(bad, IllegalArgumentException::class.java) { TickContent.parse(bad) }
    }
}
