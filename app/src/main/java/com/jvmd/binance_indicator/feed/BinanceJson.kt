package com.jvmd.binance_indicator.feed

import com.jvmd.binance_indicator.orderbook.DepthDiff
import com.jvmd.binance_indicator.orderbook.DepthSnapshot
import com.jvmd.binance_indicator.orderbook.Level
import org.json.JSONArray
import org.json.JSONObject

class SymbolDiff(val symbol: String, val diff: DepthDiff)

object BinanceJson {
    fun parseSnapshot(text: String, limit: Int): DepthSnapshot {
        val json = JSONObject(text)
        return DepthSnapshot(
            lastUpdateId = json.getLong("lastUpdateId"),
            bids = levels(json.getJSONArray("bids")),
            asks = levels(json.getJSONArray("asks")),
            limit = limit,
        )
    }

    fun parseDiff(text: String): SymbolDiff {
        val data = JSONObject(text).getJSONObject("data")
        return SymbolDiff(
            symbol = data.getString("s"),
            diff = DepthDiff(
                firstUpdateId = data.getLong("U"),
                lastUpdateId = data.getLong("u"),
                bids = levels(data.getJSONArray("b")),
                asks = levels(data.getJSONArray("a")),
                previousUpdateId = if (data.has("pu")) data.getLong("pu") else null,
            ),
        )
    }

    private fun levels(array: JSONArray) = List(array.length()) { index ->
        val level = array.getJSONArray(index)
        Level(price = level.getString(0).toDouble(), quantity = level.getString(1).toDouble())
    }
}
