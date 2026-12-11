package com.jvmd.binance_indicator

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class TickState(val tick: String, val pressure: Pressure?)

/** [status] не null, если данных нет: причина для показа пользователю. */
class PairState(val symbol: String, val price: Double?, val ticks: List<TickState>, val status: String?)

/**
 * Держит стаканы по WebSocket. Всё состояние живёт в одном потоке [worker]: пока он ждёт снапшот,
 * диффы копятся в его очереди и применяются после, как требует протокол Binance.
 */
class BinanceFeed(private val pairs: List<PairConfig>, private val apiKey: String) {
    private class Entry(val config: PairConfig) {
        val book = OrderBook()
        var status: String? = "подключение…"
        var invalid = false
        var retries = 0
    }

    private val entries = pairs.associate { it.symbol to Entry(it) }
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS) // обнаруживает мёртвое соединение
        .callTimeout(20, TimeUnit.SECONDS)
        .build()

    @Volatile private var stopped = false
    @Volatile private var socket: WebSocket? = null
    private var generation = 0
    private var reconnects = 0

    fun start(shouldPublish: () -> Boolean, publish: (List<PairState>) -> Unit) {
        run { connect() }
        worker.scheduleWithFixedDelay({ if (!stopped && shouldPublish()) publish(state()) }, 0, 1, TimeUnit.SECONDS)
    }

    fun stop() {
        stopped = true
        socket?.cancel()
        client.dispatcher.cancelAll()
        worker.shutdownNow()
        client.connectionPool.evictAll()
        client.dispatcher.executorService.shutdown()
    }

    private fun run(delayMs: Long = 0, block: () -> Unit) {
        if (stopped) return
        try {
            worker.schedule({ if (!stopped) block() }, delayMs, TimeUnit.MILLISECONDS)
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // stop() успел между проверкой и постановкой в очередь
        }
    }

    private fun state() = entries.values.map { e ->
        PairState(
            e.config.symbol,
            e.book.bestBid,
            e.config.ticks.map { TickState(it, e.book.pressure(it.toDouble())) },
            e.status,
        )
    }

    private fun connect() {
        val gen = ++generation
        val streams = pairs.joinToString("/") { "${it.symbol.lowercase()}@depth" }
        val request = Request.Builder().url("$WS/stream?streams=$streams").build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) = run {
                if (gen == generation) {
                    reconnects = 0
                    entries.values.forEach { e -> e.retries = 0; run { loadSnapshot(e, gen) } }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val data = runCatching { JSONObject(text).getJSONObject("data") }.getOrNull() ?: return
                run { if (gen == generation) applyDiff(data, gen) }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                lost()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost()

            private fun lost() = run { if (gen == generation) reconnect() }
        })
        if (stopped) socket?.cancel()
    }

    private fun reconnect() {
        generation++
        for (e in entries.values) if (!e.invalid) {
            e.book.reset()
            e.status = "нет связи, переподключение…"
        }
        run(backoff(reconnects++)) { connect() }
    }

    private fun applyDiff(data: JSONObject, gen: Int) {
        val e = entries[data.optString("s")] ?: return
        if (!e.book.diff(data.getLong("U"), data.getLong("u"), levels(data.getJSONArray("b")), levels(data.getJSONArray("a")))) {
            e.book.reset()
            e.status = "обновление стакана…"
            run(1000) { loadSnapshot(e, gen) }
        }
    }

    private fun loadSnapshot(e: Entry, gen: Int) {
        if (gen != generation || e.invalid) return
        val builder = Request.Builder().url("$REST/api/v3/depth?symbol=${e.config.symbol}&limit=5000")
        if (apiKey.isNotEmpty()) builder.header("X-MBX-APIKEY", apiKey)
        var delay = backoff(e.retries)
        try {
            client.newCall(builder.build()).execute().use { r ->
                val body = r.body.string()
                when {
                    r.isSuccessful -> {
                        val json = JSONObject(body)
                        e.book.snapshot(json.getLong("lastUpdateId"), levels(json.getJSONArray("bids")), levels(json.getJSONArray("asks")))
                        e.status = null
                        e.retries = 0
                        return
                    }
                    r.code == 400 && body.contains("-1121") -> {
                        e.invalid = true
                        e.status = "нет такой пары на Binance Spot"
                        return
                    }
                    else -> {
                        e.status = when (r.code) {
                            401, 403 -> "Binance отклонил запрос (${r.code}), проверьте API Key"
                            418, 429 -> "лимит запросов Binance, ждём"
                            451 -> "Binance недоступен в вашем регионе"
                            else -> "ошибка Binance ${r.code}"
                        }
                        r.header("Retry-After")?.toLongOrNull()?.let { delay = maxOf(delay, it * 1000) }
                    }
                }
            }
        } catch (_: Exception) { // сеть, битый ответ или прерывание при stop()
            e.status = "нет связи с Binance"
        }
        e.retries++
        run(delay) { loadSnapshot(e, gen) }
    }

    private fun backoff(attempt: Int) = minOf(1000L shl attempt.coerceAtMost(5), 30_000L)

    private fun levels(a: JSONArray) = List(a.length()) { i ->
        val l = a.getJSONArray(i)
        Level(l.getString(0).toDouble(), l.getString(1).toDouble())
    }

    private companion object {
        const val REST = "https://api.binance.com"
        const val WS = "wss://stream.binance.com:9443"
    }
}
