package com.jvmd.binance_indicator.orderbook

data class Pressure(val buyPercent: Double, val partial: Boolean) {
    val sellPercent: Double get() = 100 - buyPercent
}
