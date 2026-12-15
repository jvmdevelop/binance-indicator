package com.jvmd.binance_indicator

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.jvmd.binance_indicator.feed.BinanceMarketData
import com.jvmd.binance_indicator.feed.OrderBookFeed
import com.jvmd.binance_indicator.feed.PairState
import com.jvmd.binance_indicator.settings.Market
import com.jvmd.binance_indicator.notification.PressureNotification
import com.jvmd.binance_indicator.settings.PairConfig
import com.jvmd.binance_indicator.settings.Settings
import com.jvmd.binance_indicator.settings.TickContent
import com.jvmd.binance_indicator.settings.TickContentException

class PressureService : Service() {
    private val mainThread = Handler(Looper.getMainLooper())
    private val notification by lazy { PressureNotification(this) }
    private val settings by lazy { Settings(this) }
    private var feeds: List<OrderBookFeed> = emptyList()

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notification.createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) return stopNow()
        enterForeground()
        val pairs = configuredPairs() ?: return stopNow()
        restartFeed(pairs)
        running = true
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        stopFeeds()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun stopNow(): Int {
        stopSelf()
        return START_NOT_STICKY
    }

    private fun enterForeground() = ServiceCompat.startForeground(
        this,
        PressureNotification.ID,
        notification.build(emptyList()),
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
    )

    private fun configuredPairs(): List<PairConfig>? = try {
        TickContent.parse(settings.tickContent)
    } catch (_: TickContentException) {
        null
    }

    private fun restartFeed(pairs: List<PairConfig>) {
        stopFeeds()
        val power = getSystemService(PowerManager::class.java)
        val byMarket = pairs.groupBy(PairConfig::market).mapValues { (market, marketPairs) ->
            OrderBookFeed(marketPairs, BinanceMarketData(settings.apiKey, market))
        }
        val started = byMarket.values.toList()
        feeds = started
        val latest = mutableMapOf<Market, List<PairState>>()
        for ((market, feed) in byMarket) {
            feed.start(shouldPublish = { power.isInteractive }) { state ->
                mainThread.post {
                    if (feeds !== started) return@post
                    latest[market] = state
                    notification.show(Market.entries.flatMap { latest[it].orEmpty() })
                }
            }
        }
    }

    private fun stopFeeds() {
        feeds.forEach(OrderBookFeed::stop)
        feeds = emptyList()
    }

    companion object {
        private const val ACTION_STOP = "stop"

        var running = false
            private set

        fun start(context: Context) = ContextCompat.startForegroundService(context, intent(context))

        fun stop(context: Context) {
            context.stopService(intent(context))
        }

        fun stopIntent(context: Context): Intent = intent(context).setAction(ACTION_STOP)

        private fun intent(context: Context) = Intent(context, PressureService::class.java)
    }
}
