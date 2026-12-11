package com.jvmd.binance_indicator.feed

import com.jvmd.binance_indicator.orderbook.DepthDiff
import com.jvmd.binance_indicator.orderbook.DepthSnapshot
import java.io.Closeable

interface MarketData : Closeable {
    fun loadSnapshot(symbol: String): SnapshotResult

    fun openStream(symbols: Collection<String>, listener: StreamListener): Closeable
}

interface StreamListener {
    fun onOpened()

    fun onDiff(symbol: String, diff: DepthDiff)

    fun onLost()
}

sealed interface SnapshotResult {
    class Loaded(val snapshot: DepthSnapshot) : SnapshotResult
    class Failed(val status: FeedStatus, val retryAfterMs: Long = 0) : SnapshotResult
    data object UnknownPair : SnapshotResult
}
