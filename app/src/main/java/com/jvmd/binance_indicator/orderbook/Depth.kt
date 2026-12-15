package com.jvmd.binance_indicator.orderbook

class DepthSnapshot(
    val lastUpdateId: Long,
    val bids: List<Level>,
    val asks: List<Level>,
)

class DepthDiff(
    val firstUpdateId: Long,
    val lastUpdateId: Long,
    val bids: List<Level>,
    val asks: List<Level>,
    val previousUpdateId: Long? = null,
)
