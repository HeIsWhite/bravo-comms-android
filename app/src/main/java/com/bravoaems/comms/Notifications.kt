package com.bravoaems.comms

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Notification channels: ringing calls, the ongoing-call bubble, and app alerts (tasks, airtime, messages). */
object Notifications {
    const val CALL_ID = 4001; const val ONGOING_ID = 4002
    private const val CH_CALLS = "calls"; private const val CH_ALERTS = "alerts"; private const val CH_ANN = "announce"
    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_CALLS, ctx.getString(R.string.ch_calls), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_ALERTS, ctx.getString(R.string.ch_alerts), NotificationManager.IMPORTANCE_DEFAULT))
        // announcements: loud — alarm sound, long vibration, shows on the lock screen
        nm.createNotificationChannel(NotificationChannel(CH_ANN, "Announcements (loud)", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true); vibrationPattern = longArrayOf(0, 800, 200, 800, 200, 800, 200, 800); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
    }
    private fun pi(ctx: Context, code: Int, i: Intent) = PendingIntent.getActivity(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun incomingCall(ctx: Context, number: String) {
        channels(ctx)
        val open = Intent(ctx, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val c = ContactBook.lookup(ctx, number)
        val title = c?.optString("n")?.takeIf { it.isNotEmpty() } ?: "Incoming call"
        val text = if (c != null) listOf(number, ContactBook.place(c), ContactBook.person(c)).filter { it.isNotEmpty() }.joinToString(" · ") else "$number · not on your list"
        val n = NotificationCompat.Builder(ctx, CH_CALLS).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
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
    private fun open(ctx: Context, link: String) = Intent(ctx, MainActivity::class.java).putExtra("route", link).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    /** Team announcement: rings like an alarm on every phone in the group, even on silent-for-notifications. */
    fun announce(ctx: Context, title: String, body: String, link: String) {
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ANN).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body)).setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(longArrayOf(0, 800, 200, 800, 200, 800)).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pi(ctx, link.hashCode() + 7, open(ctx, link))).build()
        n.flags = n.flags or Notification.FLAG_INSISTENT          // keeps sounding until the person opens or swipes it
        try { NotificationManagerCompat.from(ctx).notify((System.currentTimeMillis() % 100000).toInt(), n) } catch (_: SecurityException) {}
    }
    /** In-app voice/video call ringing from a teammate */
    fun urgent(ctx: Context, title: String, body: String, link: String) {
        channels(ctx)
        val n = NotificationCompat.Builder(ctx, CH_CALLS).setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_CALL).setAutoCancel(true).setTimeoutAfter(45_000)
            .setFullScreenIntent(pi(ctx, 9, open(ctx, link)), true).setContentIntent(pi(ctx, 9, open(ctx, link))).build()
        try { NotificationManagerCompat.from(ctx).notify(4003, n) } catch (_: SecurityException) {}
    }
}
