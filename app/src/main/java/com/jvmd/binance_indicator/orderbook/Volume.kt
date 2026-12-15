package com.jvmd.binance_indicator.orderbook

enum class Volume {
    BASE {
        override fun of(price: Double, quantity: Double) = quantity
    },
    QUOTE {
        override fun of(price: Double, quantity: Double) = price * quantity
    };

    abstract fun of(price: Double, quantity: Double): Double
}
