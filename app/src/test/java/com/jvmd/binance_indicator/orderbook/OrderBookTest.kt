package com.jvmd.binance_indicator.orderbook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderBookTest {
    private fun book(bids: List<Level>, asks: List<Level>) =
        OrderBook().apply { applySnapshot(DepthSnapshot(10, bids, asks)) }

    private fun rows(level: (Int) -> Level) = List(20, level)

    @Test
    fun onlyTop20RowsCount() {
        val book = book(
            List(30) { Level(100.0 - it, if (it < 20) 1 / (100.0 - it) else 1e6) },
            List(30) { Level(101.0 + it, if (it < 20) 3 / (101.0 + it) else 1e6) },
        )
        val pressure = book.pressure(1.0)!!
        assertEquals(25.0, pressure.buyPercent, 1e-9)
        assertEquals(75.0, pressure.sellPercent, 1e-9)
        assertFalse(pressure.partial)
    }

    @Test
    fun groupingFloorsBidsAndCeilsAsks() {
        val book = book(
            (rows { Level(99.9 - it, 1.0) } + rows { Level(99.1 - it, 1.0) }) + Level(50.0, 1e9),
            (rows { Level(100.1 + it, 1.0) } + rows { Level(100.9 + it, 1.0) }) + Level(500.0, 1e9),
        )
        val pressure = book.pressure(1.0)!!
        assertFalse(pressure.partial)
        assertTrue(pressure.buyPercent in 40.0..50.0)
    }

    @Test
    fun floatDivisionKeepsExactTicksApart() {
        val book = book(rows { Level(46741.64 - it * 0.01, 1.0) }, rows { Level(46741.65 + it * 0.01, 1.0) })
        assertFalse(book.pressure(0.01)!!.partial)
        assertTrue(book.pressure(100.0)!!.partial)
    }

    @Test
    fun staleDiffIsIgnored() {
        val book = smallBook()
        assertEquals(DiffResult.IGNORED, book.applyDiff(diff(1, 10, Level(1.0, 0.0))))
        assertEquals(1.0, book.bestBid!!, 0.0)
    }

    @Test
    fun overlappingDiffIsApplied() {
        val book = smallBook()
        assertEquals(DiffResult.APPLIED, book.applyDiff(diff(9, 12, Level(1.5, 1.0))))
        assertEquals(1.5, book.bestBid!!, 0.0)
    }

    @Test
    fun missedDiffIsReportedAsGap() {
        assertEquals(DiffResult.GAP, smallBook().applyDiff(diff(12, 15)))
    }

    private fun smallBook() = book(listOf(Level(1.0, 1.0)), listOf(Level(2.0, 1.0)))

    private fun diff(firstId: Long, lastId: Long, vararg bids: Level) =
        DepthDiff(firstId, lastId, bids.toList(), emptyList())
}
