package com.jvmd.binance_indicator.orderbook

class OrderBook {
    private val bids = Bids()
    private val asks = Asks()
    private var lastUpdateId = 0L
    private var ready = false
    private var synced = false

    val bestBid: Double? get() = bids.bestPrice

    fun reset() {
        ready = false
        synced = false
        bids.clear()
        asks.clear()
    }

    fun applySnapshot(snapshot: DepthSnapshot) {
        reset()
        bids.applySnapshot(snapshot.bids, snapshot.limit)
        asks.applySnapshot(snapshot.asks, snapshot.limit)
        lastUpdateId = snapshot.lastUpdateId
        ready = true
    }

    fun applyDiff(diff: DepthDiff): DiffResult {
        if (!ready || diff.lastUpdateId <= lastUpdateId) return DiffResult.IGNORED
        if (!continues(diff)) return DiffResult.GAP
        bids.update(diff.bids)
        asks.update(diff.asks)
        lastUpdateId = diff.lastUpdateId
        synced = true
        return DiffResult.APPLIED
    }

    fun pressure(tick: Double): Pressure? {
        if (!ready) return null
        val buy = bids.totalOfBestRows(tick, ROWS)
        val sell = asks.totalOfBestRows(tick, ROWS)
        if (buy.rows == 0 || sell.rows == 0) return null
        return Pressure(
            buyPercent = buy.value / (buy.value + sell.value) * 100,
            partial = !buy.complete || !sell.complete,
        )
    }

    private fun continues(diff: DepthDiff): Boolean {
        val previous = diff.previousUpdateId
        return if (synced && previous != null) previous == lastUpdateId
        else diff.firstUpdateId <= lastUpdateId + 1
    }

    private companion object {
        const val ROWS = 20
    }
}
