package com.jarvis.app.backend.system

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.jarvis.app.R
import com.jarvis.app.backend.brain.Store
import com.jarvis.app.backend.data.ReminderItem
import com.jarvis.app.frontend.screens.MainActivity
import com.jarvis.app.frontend.screens.ReminderOverlayActivity

/**
 * Fires a reminder without deleting it first. The reminder remains available
 * until the user taps Done or Dismiss, and Snooze moves its alarm forward.
 */
class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DONE = "com.jarvis.app.REMINDER_DONE"
        const val ACTION_SNOOZE = "com.jarvis.app.REMINDER_SNOOZE"
        const val ACTION_DISMISS = "com.jarvis.app.REMINDER_DISMISS"
        private const val CHANNEL_ID = "jarvis_reminders"
        private const val NOTIFICATION_BASE = 5000
        private const val SNOOZE_MINUTES = 10L

        fun complete(context: Context, id: Int) {
            if (id < 0) return
            val ctx = context.applicationContext
            runCatching { Store(ctx).removeReminder(id) }
            cancelNotification(ctx, id)
        }

        fun snooze(context: Context, id: Int, text: String) {
            if (id < 0) return
            val ctx = context.applicationContext
            val at = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L
            runCatching {
                val store = Store(ctx)
                val current = store.loadReminders().filterNot { it.id == id }.toMutableList()
                current.add(ReminderItem(id, at, text.ifBlank { "Reminder!" }))
                store.saveReminders(current)
                armReminderAlarm(ctx, id, at, text)
            }
            cancelNotification(ctx, id)
        }

        private fun cancelNotification(context: Context, id: Int) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.cancel(NOTIFICATION_BASE + id) }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("rid", -1)
        val text = intent.getStringExtra("text").orEmpty().ifBlank { "Reminder!" }
        when (intent.action) {
            ACTION_DONE, ACTION_DISMISS -> complete(context, id)
            ACTION_SNOOZE -> snooze(context, id, text)
            else -> fireReminder(context, id, text)
        }
    }

    private fun fireReminder(context: Context, id: Int, text: String) {
        val ctx = context.applicationContext
        val openIntent = Intent(ctx, ReminderOverlayActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(ReminderOverlayActivity.EXTRA_REMINDER_ID, id)
            .putExtra(ReminderOverlayActivity.EXTRA_REMINDER_TEXT, text)
        val fullScreen = PendingIntent.getActivity(
            ctx,
            6000 + id,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val contentIntent = PendingIntent.getActivity(
            ctx,
            7000 + id,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val done = actionIntent(ctx, ACTION_DONE, id, text, 8000 + id)
        val snooze = actionIntent(ctx, ACTION_SNOOZE, id, text, 9000 + id)
        val dismiss = actionIntent(ctx, ACTION_DISMISS, id, text, 10000 + id)

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            runCatching {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Jarvis reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Scheduled Jarvis reminders"
                        lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    }
                )
            }
        }
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_jarvis)
            .setContentTitle("J.A.R.V.I.S. reminder")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setFullScreenIntent(fullScreen, true)
            .addAction(R.drawable.ic_stat_jarvis, "Done", done)
            .addAction(R.drawable.ic_stat_jarvis, "Snooze 10m", snooze)
            .addAction(R.drawable.ic_stat_jarvis, "Dismiss", dismiss)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIFICATION_BASE + id, notif) }

        // Try the direct screen card as well. The notification remains the
        // fallback on Android/OEM builds that block background activity starts.
        runCatching { ctx.startActivity(openIntent) }
    }

    private fun actionIntent(
        context: Context,
        action: String,
        id: Int,
        text: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction(action)
            .putExtra("rid", id)
            .putExtra("text", text)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

/** Shared alarm arming: the VM schedules, BootReceiver re-arms after reboot. */
fun armReminderAlarm(ctx: Context, id: Int, at: Long, text: String) {
    val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val pi = PendingIntent.getBroadcast(
        ctx,
        id,
        Intent(ctx, ReminderReceiver::class.java).putExtra("rid", id).putExtra("text", text),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    } else {
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}
