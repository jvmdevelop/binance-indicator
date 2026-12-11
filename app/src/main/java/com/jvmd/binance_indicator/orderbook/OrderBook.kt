package com.jvmd.binance_indicator.orderbook

class OrderBook {
    private val bids = Bids()
    private val asks = Asks()
    private var lastUpdateId = 0L
    private var ready = false

    val bestBid: Double? get() = bids.bestPrice

    fun reset() {
        ready = false
        bids.clear()
        asks.clear()
    }

    fun applySnapshot(snapshot: DepthSnapshot) {
        reset()
        update(snapshot.bids, snapshot.asks, snapshot.lastUpdateId)
        ready = true
    }

    fun applyDiff(diff: DepthDiff): DiffResult {
        if (!ready || diff.lastUpdateId <= lastUpdateId) return DiffResult.IGNORED
        if (diff.firstUpdateId > lastUpdateId + 1) return DiffResult.GAP
        update(diff.bids, diff.asks, diff.lastUpdateId)
        return DiffResult.APPLIED
    }

    fun pressure(tick: Double): Pressure? {
        if (!ready) return null
        val buy = bids.totalOfBestRows(tick, ROWS)
        val sell = asks.totalOfBestRows(tick, ROWS)
        if (buy.rows == 0 || sell.rows == 0) return null
        return Pressure(
            buyPercent = buy.value / (buy.value + sell.value) * 100,
            partial = buy.rows < ROWS || sell.rows < ROWS,
        )
    }

    private fun update(newBids: List<Level>, newAsks: List<Level>, updateId: Long) {
        bids.update(newBids)
        asks.update(newAsks)
        lastUpdateId = updateId
    }

    private companion object {
        const val ROWS = 20
    }
}
