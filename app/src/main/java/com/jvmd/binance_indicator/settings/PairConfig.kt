package com.jvmd.binance_indicator.settings

data class PairConfig(val symbol: String, val ticks: List<String>, val market: Market = Market.SPOT)
