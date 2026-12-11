package com.jvmd.binance_indicator.feed

import com.jvmd.binance_indicator.orderbook.DepthDiff
import com.jvmd.binance_indicator.orderbook.DiffResult
import com.jvmd.binance_indicator.settings.PairConfig
import java.io.Closeable
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class OrderBookFeed(configs: List<PairConfig>, private val market: MarketData) {
    private val pairs = configs.associate { it.symbol to TrackedPair(it) }
    private val worker = ScheduledThreadPoolExecutor(1, ThreadPoolExecutor.DiscardPolicy())
    private val backoff = Backoff()
    private var session: Session? = null
    @Volatile private var stream: Closeable? = null

    fun start(shouldPublish: () -> Boolean, publish: (List<PairState>) -> Unit) {
        post { connect() }
        worker.scheduleWithFixedDelay(
            { if (shouldPublish()) publish(pairs.values.map { it.state() }) },
            0,
            PUBLISH_PERIOD_MS,
            TimeUnit.MILLISECONDS,
        )
    }

    fun stop() {
        worker.shutdownNow()
        stream?.close()
        market.close()
    }

    private fun post(delayMs: Long = 0, task: () -> Unit) {
        worker.schedule(task, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun connect() {
        val newSession = Session()
        session = newSession
        stream = market.openStream(pairs.keys, newSession)
        if (worker.isShutdown) stream?.close()
    }

    private fun reconnect() {
        session = null
        pairs.values.forEach { it.onDisconnected() }
        post(backoff.nextDelayMs()) { connect() }
    }

    private inner class Session : StreamListener {
        override fun onOpened() = postIfCurrent {
            backoff.reset()
            for (pair in pairs.values) {
                pair.onConnected()
                scheduleSnapshot(pair)
            }
        }

        override fun onDiff(symbol: String, diff: DepthDiff) = postIfCurrent {
            val pair = pairs[symbol]
            if (pair?.applyDiff(diff) == DiffResult.GAP) scheduleSnapshot(pair, RESYNC_DELAY_MS)
        }

        override fun onLost() = postIfCurrent { reconnect() }

        private fun scheduleSnapshot(pair: TrackedPair, delayMs: Long = 0) =
            postIfCurrent(delayMs) { if (!pair.isUnknown) loadSnapshot(pair) }

        private fun loadSnapshot(pair: TrackedPair) {
            when (val result = market.loadSnapshot(pair.symbol)) {
                is SnapshotResult.Loaded -> pair.applySnapshot(result.snapshot)
                is SnapshotResult.Failed -> scheduleSnapshot(pair, pair.onSnapshotFailed(result))
                SnapshotResult.UnknownPair -> pair.markUnknown()
            }
        }

        private fun postIfCurrent(delayMs: Long = 0, task: () -> Unit) =
            post(delayMs) { if (session === this) task() }
    }

    private companion object {
        const val PUBLISH_PERIOD_MS = 1_000L
        const val RESYNC_DELAY_MS = 1_000L
    }
}
