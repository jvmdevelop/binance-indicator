package com.jvmd.binance_indicator.feed

import com.jvmd.binance_indicator.orderbook.DepthDiff
import com.jvmd.binance_indicator.orderbook.DepthSnapshot
import com.jvmd.binance_indicator.orderbook.DiffResult
import com.jvmd.binance_indicator.orderbook.OrderBook
import com.jvmd.binance_indicator.orderbook.Volume
import com.jvmd.binance_indicator.settings.Market
import com.jvmd.binance_indicator.settings.PairConfig

class TrackedPair(private val config: PairConfig) {
    private val book = OrderBook(
        when (config.market) {
            Market.SPOT -> Volume.QUOTE
            Market.FUTURES -> Volume.BASE
        },
    )
    private val backoff = Backoff()
    private var status: FeedStatus = FeedStatus.Connecting

    val symbol: String get() = config.symbol
    val isUnknown: Boolean get() = status == FeedStatus.UnknownPair

    fun onConnected() = backoff.reset()

    fun onDisconnected() {
        if (!isUnknown) invalidateBook(FeedStatus.Reconnecting)
    }

    fun applyDiff(diff: DepthDiff): DiffResult {
        val result = book.applyDiff(diff)
        if (result == DiffResult.GAP) invalidateBook(FeedStatus.Resyncing)
        return result
    }

    fun applySnapshot(snapshot: DepthSnapshot) {
        book.applySnapshot(snapshot)
        status = FeedStatus.Live
        backoff.reset()
    }

    fun markUnknown() {
        status = FeedStatus.UnknownPair
    }

    fun onSnapshotFailed(failure: SnapshotResult.Failed): Long {
        status = failure.status
        return maxOf(backoff.nextDelayMs(), failure.retryAfterMs)
    }

    fun state() = PairState(
        symbol = symbol,
        market = config.market,
        price = book.bestBid,
        ticks = config.ticks.map { TickState(it, book.pressure(it.toDouble())) },
        status = status,
    )

    private fun invalidateBook(reason: FeedStatus) {
        book.reset()
        status = reason
    }
}
