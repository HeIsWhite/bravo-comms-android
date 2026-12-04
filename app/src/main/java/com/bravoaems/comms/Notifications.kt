package com.bravoaems.comms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Notification channels: ringing calls, the ongoing-call bubble, and app alerts (tasks, airtime, messages). */
object Notifications {
    const val CALL_ID = 4001; const val ONGOING_ID = 4002
    private const val CH_CALLS = "calls"; private const val CH_ALERTS = "alerts"
    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_CALLS, ctx.getString(R.string.ch_calls), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_ALERTS, ctx.getString(R.string.ch_alerts), NotificationManager.IMPORTANCE_DEFAULT))
    }
    private fun pi(ctx: Context, code: Int, i: Intent) = PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun incomingCall(ctx: Context, number: String) {
        channels(ctx)
        val open = Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val n = NotificationCompat.Builder(ctx, CH_CALLS).setSmallIcon(R.drawable.ic_stat).setContentTitle("Incoming call").setContentText(number)
            .setCategory(NotificationCompat.CATEGORY_CALL).setPriority(NotificationCompat.PRIORITY_MAX).setOngoing(true)
            .setFullScreenIntent(pi(ctx, 1, open), true).setContentIntent(pi(ctx, 1, open))
            .addAction(0, "Decline", pi(ctx, 2, Intent(open).putExtra("action", "decline")))
            .addAction(0, "Answer", pi(ctx, 3, Intent(open).putExtra("action", "answer"))).build()
        try { NotificationManagerCompat.from(ctx).notify(CALL_ID, n) } catch (_: SecurityException) { ctx.startActivity(open) }
    }
    fun cancelCall(ctx: Context) { NotificationManagerCompat.from(ctx).cancel(CALL_ID) }
    fun ongoing(ctx: Context, number: String): Notification {
        channels(ctx)
        return NotificationCompat.Builder(ctx, CH_CALLS).setSmallIcon(R.drawable.ic_stat).setContentTitle("BRAVO COMMS · on call").setContentText(number)
            .setOngoing(true).setCategory(NotificationCompat.CATEGORY_CALL).setContentIntent(pi(ctx, 5, Intent(ctx, CallActivity::class.java))).build()
    }
    fun alert(ctx: Context, title: String, body: String, link: String) {
        channels(ctx)
        val open = Intent(ctx, MainActivity::class.java).putExtra("route", link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val n = NotificationCompat.Builder(ctx, CH_ALERTS).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(pi(ctx, link.hashCode(), open)).build()
        try { NotificationManagerCompat.from(ctx).notify((System.currentTimeMillis() % 100000).toInt(), n) } catch (_: SecurityException) {}
    }
}
