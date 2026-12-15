package com.jvmd.binance_indicator.feed

import com.jvmd.binance_indicator.orderbook.Pressure
import com.jvmd.binance_indicator.settings.Market

class TickState(val tick: String, val pressure: Pressure?)

class PairState(
    val symbol: String,
    val market: Market,
    val price: Double?,
    val ticks: List<TickState>,
    val status: FeedStatus,
)
