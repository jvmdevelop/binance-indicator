package com.jvmd.binance_indicator

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import java.math.BigDecimal
import java.util.Locale
import kotlin.math.roundToInt

class PressureService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var feed: BinanceFeed? = null

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        NotificationManagerCompat.from(this).createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(getString(R.string.channel)).build()
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ServiceCompat.startForeground(
            this, ID, build(emptyList()), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        )
        val settings = Settings(this)
        val pairs = runCatching { TickContent.parse(settings.tickContent) }.getOrNull()
        if (pairs == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        feed?.stop()
        val power = getSystemService(PowerManager::class.java)
        val current = BinanceFeed(pairs, settings.apiKey)
        feed = current
        running = true
        current.start(shouldPublish = { power.isInteractive }) { state ->
            // через главный поток: после остановки уведомление не должно появиться снова
            main.post { if (feed === current) notify(build(state)) }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        feed?.stop()
        feed = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun notify(n: Notification) {
        try {
            NotificationManagerCompat.from(this).notify(ID, n)
        } catch (_: SecurityException) {
            // разрешение на уведомления отозвали
        }
    }

    private fun build(state: List<PairState>): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PressureService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE
        )
        val single = state.singleOrNull()
        val title = single?.let(::header) ?: getString(R.string.app_name)
        val short = when {
            state.isEmpty() -> "подключение…"
            single != null -> single.status ?: compact(single)
            else -> state.joinTo(SpannableStringBuilder(), " | ") { p ->
                "${p.symbol} " + (p.ticks.firstNotNullOfOrNull { it.pressure }?.let { "${it.buyPercent.roundToInt()}%" } ?: "—")
            }
        }
        val big = SpannableStringBuilder()
        if (single != null) {
            if (single.status != null) big.append(single.status)
            else single.ticks.forEachIndexed { i, t ->
                if (i > 0) big.append('\n')
                big.append(line(t))
            }
        } else if (state.isEmpty()) {
            big.append(short)
        } else {
            state.forEachIndexed { i, p ->
                if (i > 0) big.append('\n')
                big.append(header(p), StyleSpan(Typeface.BOLD), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                big.append('\n').append(p.status ?: compact(p))
            }
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(short)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setContentIntent(open)
            .addAction(0, getString(R.string.stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun header(p: PairState) =
        p.symbol + (p.price?.let { "  " + BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() } ?: "")

    /** «100  ██████████  B 62.33%  S 37.67%» */
    private fun line(t: TickState): CharSequence {
        val sb = SpannableStringBuilder("${t.tick}  ")
        val p = t.pressure ?: return sb.append("—")
        val green = (p.buyPercent / 100 * BAR).roundToInt()
        // разные символы: новые версии Android убирают цвет текста в уведомлениях
        sb.colored("█".repeat(green), BUY).colored("░".repeat(BAR - green), SELL)
        sb.colored("  %sB %.2f%%".format(Locale.US, if (p.partial) "≈" else "", p.buyPercent), BUY)
        return sb.colored("  S %.2f%%".format(Locale.US, 100 - p.buyPercent), SELL)
    }

    /** Доля покупателей по шагам: «0.01: 52%  ·  0.1: 48%» */
    private fun compact(p: PairState): CharSequence {
        val sb = SpannableStringBuilder()
        p.ticks.forEachIndexed { i, t ->
            if (i > 0) sb.append(" · ")
            sb.append(t.tick).append(": ")
            val v = t.pressure
            if (v == null) sb.append("—")
            else sb.colored((if (v.partial) "≈" else "") + "${v.buyPercent.roundToInt()}%", if (v.buyPercent >= 50) BUY else SELL)
        }
        return sb
    }

    private fun SpannableStringBuilder.colored(text: String, color: Int): SpannableStringBuilder =
        append(text, ForegroundColorSpan(color), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)

    companion object {
        const val ACTION_STOP = "stop"
        private const val CHANNEL = "pressure"
        private const val ID = 1
        private const val BAR = 10
        private val BUY = Color.rgb(0x0E, 0xCB, 0x81)
        private val SELL = Color.rgb(0xF6, 0x46, 0x5D)

        var running = false
            private set
    }
}
