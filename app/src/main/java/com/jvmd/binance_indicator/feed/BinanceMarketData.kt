package com.jvmd.binance_indicator.feed

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.io.Closeable
import java.util.concurrent.TimeUnit

class BinanceMarketData(private val apiKey: String) : MarketData {
    private val client = OkHttpClient.Builder()
        .pingInterval(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    override fun loadSnapshot(symbol: String): SnapshotResult = try {
        client.newCall(snapshotRequest(symbol)).execute().use(::snapshotResult)
    } catch (_: Exception) {
        SnapshotResult.Failed(FeedStatus.Offline)
    }

    override fun openStream(symbols: Collection<String>, listener: StreamListener): Closeable {
        val streams = symbols.joinToString("/") { "${it.lowercase()}@depth" }
        val request = Request.Builder().url("$STREAM_URL/stream?streams=$streams").build()
        val socket = client.newWebSocket(request, SocketListener(listener))
        return Closeable { socket.cancel() }
    }

    override fun close() {
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }

    private fun snapshotRequest(symbol: String): Request {
        val builder = Request.Builder().url("$REST_URL/api/v3/depth?symbol=$symbol&limit=$SNAPSHOT_LIMIT")
        if (apiKey.isNotEmpty()) builder.header("X-MBX-APIKEY", apiKey)
        return builder.build()
    }

    private fun snapshotResult(response: Response): SnapshotResult {
        val body = response.body.string()
        return when {
            response.isSuccessful -> SnapshotResult.Loaded(BinanceJson.parseSnapshot(body))
            response.code == 400 && UNKNOWN_SYMBOL_ERROR in body -> SnapshotResult.UnknownPair
            else -> SnapshotResult.Failed(errorStatus(response.code), retryAfterMs(response))
        }
    }

    private fun errorStatus(httpCode: Int): FeedStatus = when (httpCode) {
        401, 403 -> FeedStatus.Rejected(httpCode)
        418, 429 -> FeedStatus.RateLimited
        451 -> FeedStatus.RegionBlocked
        else -> FeedStatus.ServerError(httpCode)
    }

    private fun retryAfterMs(response: Response): Long {
        val seconds = response.header("Retry-After")?.toLongOrNull() ?: 0
        return TimeUnit.SECONDS.toMillis(seconds)
    }

    private class SocketListener(private val listener: StreamListener) : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) = listener.onOpened()

        override fun onMessage(webSocket: WebSocket, text: String) {
            runCatching { BinanceJson.parseDiff(text) }
                .onSuccess { listener.onDiff(it.symbol, it.diff) }
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(NORMAL_CLOSURE, null)
            listener.onLost()
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = listener.onLost()
    }

    private companion object {
        const val REST_URL = "https://api.binance.com"
        const val STREAM_URL = "wss://stream.binance.com:9443"
        const val UNKNOWN_SYMBOL_ERROR = "-1121"
        const val SNAPSHOT_LIMIT = 5000
        const val NORMAL_CLOSURE = 1000
        const val TIMEOUT_SECONDS = 20L
    }
}
