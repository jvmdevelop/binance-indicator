package com.jvmd.binance_indicator.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.jvmd.binance_indicator.MainActivity
import com.jvmd.binance_indicator.PressureService
import com.jvmd.binance_indicator.R
import com.jvmd.binance_indicator.feed.PairState

class PressureNotification(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)
    private val formatter = PressureFormatter(context)

    fun createChannel() = manager.createNotificationChannel(
        NotificationChannelCompat.Builder(CHANNEL, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(R.string.channel))
            .build()
    )

    fun show(pairs: List<PairState>) {
        try {
            manager.notify(ID, build(pairs))
        } catch (_: SecurityException) {
            return
        }
    }

    fun build(pairs: List<PairState>): Notification =
        NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(formatter.title(pairs))
            .setContentText(formatter.summary(pairs))
            .setStyle(NotificationCompat.BigTextStyle().bigText(formatter.details(pairs)))
            .setContentIntent(openAppIntent())
            .addAction(0, context.getString(R.string.stop), stopIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun openAppIntent() = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )

    private fun stopIntent() = PendingIntent.getService(
        context, 1, PressureService.stopIntent(context), PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val ID = 1
        private const val CHANNEL = "pressure"
    }
}
