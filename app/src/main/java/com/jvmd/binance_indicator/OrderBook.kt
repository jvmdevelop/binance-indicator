package com.jvmd.binance_indicator

import java.util.TreeMap
import kotlin.math.ceil
import kotlin.math.floor

/** [partial]: строк меньше 20 хотя бы с одной стороны (сайт Binance в этом случае полоску не показывает). */
data class Pressure(val buyPercent: Double, val partial: Boolean)

class Level(val price: Double, val quantity: Double)

/** Локальная копия стакана: снапшот + диффы. Не потокобезопасен. */
class OrderBook {
    private val bids = TreeMap<Double, Double>(reverseOrder())
    private val asks = TreeMap<Double, Double>()
    private var lastUpdateId = 0L

    var ready = false
        private set

    val bestBid: Double? get() = bids.firstEntry()?.key

    fun reset() {
        ready = false
        bids.clear()
        asks.clear()
    }

    fun snapshot(updateId: Long, newBids: List<Level>, newAsks: List<Level>) {
        reset()
        bids.put(newBids)
        asks.put(newAsks)
        lastUpdateId = updateId
        ready = true
    }

    /** @return false, если пропущены события и нужен новый снапшот. */
    fun diff(firstId: Long, lastId: Long, newBids: List<Level>, newAsks: List<Level>): Boolean {
        if (!ready || lastId <= lastUpdateId) return true
        if (firstId > lastUpdateId + 1) return false
        bids.put(newBids)
        asks.put(newAsks)
        lastUpdateId = lastId
        return true
    }

    /**
     * Формула веб-клиента Binance: цены группируются по шагу (bid вниз, ask вверх), берутся 20 первых
     * непустых строк с каждой стороны, суммируется price * quantity, B% = bids / (bids + asks).
     */
    fun pressure(tick: Double): Pressure? {
        if (!ready) return null
        val (bidTotal, bidRows) = top(bids) { floor(it / tick + EPS) }
        val (askTotal, askRows) = top(asks) { ceil(it / tick - EPS) }
        if (bidRows == 0 || askRows == 0) return null
        return Pressure(bidTotal / (bidTotal + askTotal) * 100, bidRows < ROWS || askRows < ROWS)
    }

    private inline fun top(side: TreeMap<Double, Double>, bucket: (Double) -> Double): Pair<Double, Int> {
        var total = 0.0
        var rows = 0
        var current = Double.NaN
        for ((price, quantity) in side) {
            val b = bucket(price)
            if (b != current) {
                if (rows == ROWS) break
                current = b
                rows++
            }
            total += price * quantity
        }
        return total to rows
    }

    private fun TreeMap<Double, Double>.put(levels: List<Level>) {
        for (l in levels) if (l.quantity == 0.0) remove(l.price) else put(l.price, l.quantity)
    }

    private companion object {
        const val ROWS = 20
        const val EPS = 1e-6 // погрешность деления: 46741.64 / 0.01 = 4674163.9999…
    }
}
