package com.jvmd.binance_indicator.orderbook

class OrderBook(private val volume: Volume) {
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
        bids.update(snapshot.bids)
        asks.update(snapshot.asks)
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
        return if (isCrossed()) DiffResult.GAP else DiffResult.APPLIED
    }

    fun pressure(tick: Double): Pressure? {
        if (!ready) return null
        val buy = bids.totalOfBestRows(tick, ROWS, volume)
        val sell = asks.totalOfBestRows(tick, ROWS, volume)
        if (buy.rows == 0 || sell.rows == 0) return null
        return Pressure(
            buyPercent = buy.volume / (buy.volume + sell.volume) * 100,
            partial = buy.rows < ROWS || sell.rows < ROWS,
        )
    }

    private fun continues(diff: DepthDiff): Boolean {
        val previous = diff.previousUpdateId
        return if (synced && previous != null) previous == lastUpdateId
        else diff.firstUpdateId <= lastUpdateId + 1
    }

    private fun isCrossed(): Boolean {
        val bid = bids.bestPrice ?: return false
        val ask = asks.bestPrice ?: return false
        return bid >= ask
    }

    private companion object {
        const val ROWS = 20
    }
}
