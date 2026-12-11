package com.jvmd.binance_indicator.feed

import com.jvmd.binance_indicator.orderbook.DepthDiff
import com.jvmd.binance_indicator.orderbook.DepthSnapshot
import com.jvmd.binance_indicator.orderbook.Level
import com.jvmd.binance_indicator.settings.PairConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.Closeable
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class OrderBookFeedTest {
    private val market = FakeMarketData()
    private val states = LinkedBlockingQueue<PairState>()
    private val feed = OrderBookFeed(listOf(PairConfig("BTCUSDT", listOf("1"))), market)

    @After
    fun tearDown() = feed.stop()

    @Test
    fun snapshotMakesPairLive() {
        start(loaded(10))
        assertNotNull(awaitStatus(FeedStatus.Live).ticks.single().pressure)
    }

    @Test
    fun gapTriggersResync() {
        start(loaded(10), loaded(20, bestBid = 1.5))
        awaitStatus(FeedStatus.Live)
        market.listener.onDiff("BTCUSDT", DepthDiff(15, 16, emptyList(), emptyList()))
        await { it.price == 1.5 }
        assertEquals(2, market.snapshotCalls)
    }

    @Test
    fun lostConnectionIsReopened() {
        start(loaded(10), loaded(20, bestBid = 1.5))
        awaitStatus(FeedStatus.Live)
        market.listener.onLost()
        await { it.price == 1.5 }
        assertEquals(2, market.streamCalls)
    }

    @Test
    fun failedSnapshotIsRetried() {
        start(SnapshotResult.Failed(FeedStatus.RateLimited, retryAfterMs = 1_500), loaded(10))
        awaitStatus(FeedStatus.RateLimited)
        awaitStatus(FeedStatus.Live)
    }

    @Test
    fun unknownPairIsReported() {
        start(SnapshotResult.UnknownPair)
        awaitStatus(FeedStatus.UnknownPair)
    }

    private fun start(vararg snapshots: SnapshotResult) {
        market.snapshots.addAll(snapshots)
        feed.start(shouldPublish = { true }) { states.add(it.single()) }
    }

    private fun loaded(updateId: Long, bestBid: Double = 1.0) =
        SnapshotResult.Loaded(DepthSnapshot(updateId, listOf(Level(bestBid, 1.0)), listOf(Level(2.0, 1.0))))

    private fun awaitStatus(status: FeedStatus) = await { it.status == status }

    private fun await(expected: (PairState) -> Boolean): PairState {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            states.poll(1, TimeUnit.SECONDS)?.takeIf(expected)?.let { return it }
        }
        throw AssertionError("Expected state was not published")
    }

    private class FakeMarketData : MarketData {
        val snapshots = LinkedBlockingQueue<SnapshotResult>()
        @Volatile lateinit var listener: StreamListener
        @Volatile var snapshotCalls = 0
        @Volatile var streamCalls = 0

        override fun loadSnapshot(symbol: String): SnapshotResult {
            snapshotCalls++
            return snapshots.take()
        }

        override fun openStream(symbols: Collection<String>, listener: StreamListener): Closeable {
            streamCalls++
            this.listener = listener
            listener.onOpened()
            return Closeable {}
        }

        override fun close() = Unit
    }
}
