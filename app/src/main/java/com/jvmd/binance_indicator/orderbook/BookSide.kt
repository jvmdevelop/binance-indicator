package com.jvmd.binance_indicator.orderbook

import java.util.TreeMap
import kotlin.math.ceil
import kotlin.math.floor

class RowsTotal(val value: Double, val rows: Int, val complete: Boolean)

sealed class BookSide(private val bestFirst: Comparator<Double>) {
    private val quantityByPrice = TreeMap<Double, Double>(bestFirst)
    private var knownUntil: Double? = null

    val bestPrice: Double? get() = quantityByPrice.firstEntry()?.key

    fun clear() {
        quantityByPrice.clear()
        knownUntil = null
    }

    fun applySnapshot(levels: List<Level>, limit: Int) {
        clear()
        update(levels)
        if (levels.size >= limit) knownUntil = quantityByPrice.lastEntry()?.key
    }

    fun update(levels: List<Level>) {
        for (level in levels) {
            if (level.quantity == 0.0) quantityByPrice.remove(level.price)
            else quantityByPrice[level.price] = level.quantity
        }
    }

    fun totalOfBestRows(tick: Double, maxRows: Int): RowsTotal {
        val limit = knownUntil
        var total = 0.0
        var rows = 0
        var currentRow = Double.NaN
        for ((price, quantity) in quantityByPrice) {
            val row = rowOf(price / tick)
            if (row != currentRow) {
                if (rows == maxRows) return RowsTotal(total, rows, complete = true)
                currentRow = row
                rows++
            }
            if (limit != null && bestFirst.compare(price, limit) > 0) {
                return RowsTotal(total, rows, complete = false)
            }
            total += price * quantity
        }
        return RowsTotal(total, rows, complete = rows == maxRows && limit == null)
    }

    protected abstract fun rowOf(priceInTicks: Double): Double

    protected companion object {
        const val DIVISION_ERROR = 1e-6
    }
}

class Bids : BookSide(reverseOrder()) {
    override fun rowOf(priceInTicks: Double) = floor(priceInTicks + DIVISION_ERROR)
}

class Asks : BookSide(naturalOrder()) {
    override fun rowOf(priceInTicks: Double) = ceil(priceInTicks - DIVISION_ERROR)
}
