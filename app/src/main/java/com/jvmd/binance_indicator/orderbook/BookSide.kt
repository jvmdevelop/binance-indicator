package com.jvmd.binance_indicator.orderbook

import java.util.TreeMap
import kotlin.math.ceil
import kotlin.math.floor

class RowsTotal(val volume: Double, val rows: Int)

sealed class BookSide(bestFirst: Comparator<Double>) {
    private val quantityByPrice = TreeMap<Double, Double>(bestFirst)

    val bestPrice: Double? get() = quantityByPrice.firstEntry()?.key

    fun clear() = quantityByPrice.clear()

    fun update(levels: List<Level>) {
        for (level in levels) {
            if (level.quantity == 0.0) quantityByPrice.remove(level.price)
            else quantityByPrice[level.price] = level.quantity
        }
    }

    fun totalOfBestRows(tick: Double, maxRows: Int, volume: Volume): RowsTotal {
        var total = 0.0
        var rows = 0
        var currentRow = Double.NaN
        for ((price, quantity) in quantityByPrice) {
            val row = rowOf(price / tick)
            if (row != currentRow) {
                if (rows == maxRows) break
                currentRow = row
                rows++
            }
            total += volume.of(price, quantity)
        }
        return RowsTotal(total, rows)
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
