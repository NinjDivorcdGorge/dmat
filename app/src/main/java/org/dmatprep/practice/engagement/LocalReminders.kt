package org.dmatprep.practice.engagement

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.dmatprep.practice.MainActivity
import org.dmatprep.practice.PrepApplication
import org.dmatprep.practice.R
import org.dmatprep.practice.data.Settings
import org.dmatprep.practice.data.Snapshot
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

class LocalReminders : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as PrepApplication
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.settings.read()
                if (!settings.onboarded) return@launch
                val snapshot = app.progress.snapshot()
                StudyWidget.publish(app, snapshot)
                if (settings.reminder != null) {
                    when (intent.action) {
                        DAILY -> if (!snapshot.practicedToday)
                            notify(app, 1, "Daily practice", "Continue your dMAT lesson.")
                        RISK -> if (snapshot.streak > 0 && !snapshot.practicedToday)
                            notify(app, 2, "Streak at risk", "Practice today to keep your ${snapshot.streak}-day streak.")
                        WEEKLY -> notify(app, 3, "Weekly summary",
                            "${snapshot.weekCorrect} solved · ${snapshot.weekAnswers} answered · ${snapshot.streak}-day streak")
                    }
                }
                schedule(app, settings)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val DAILY = "org.dmatprep.DAILY"
        private const val RISK = "org.dmatprep.RISK"
        private const val WEEKLY = "org.dmatprep.WEEKLY"
        private const val MIDNIGHT = "org.dmatprep.MIDNIGHT"
        private const val CHANNEL = "practice"

        fun schedule(context: Context, settings: Settings) {
            val manager = context.getSystemService(AlarmManager::class.java)
            val now = ZonedDateTime.now()
            val zone = now.zone
            fun next(time: LocalTime): ZonedDateTime = now.toLocalDate().atTime(time).atZone(zone).let {
                if (it.isAfter(now)) it else now.toLocalDate().plusDays(1).atTime(time).atZone(zone)
            }
            fun alarm(action: String, time: ZonedDateTime?, wake: Boolean = true) {
                val pending = PendingIntent.getBroadcast(context, 0, Intent(context, LocalReminders::class.java).setAction(action),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                if (time == null) manager.cancel(pending)
                else manager.setAndAllowWhileIdle(if (wake) AlarmManager.RTC_WAKEUP else AlarmManager.RTC,
                    time.toInstant().toEpochMilli(), pending)
            }
            val weekly = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
                .atTime(18, 0).atZone(zone).let { if (it.isAfter(now)) it else it.plusWeeks(1) }
            alarm(DAILY, settings.reminder?.let(::next))
            alarm(RISK, settings.reminder?.let { next(LocalTime.of(21, 0)) })
            alarm(WEEKLY, settings.reminder?.let { weekly })
            alarm(MIDNIGHT, now.toLocalDate().plusDays(1).atStartOfDay(zone), wake = false)
        }

        private fun notify(context: Context, id: Int, title: String, body: String) {
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Practice reminders", NotificationManager.IMPORTANCE_DEFAULT))
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.notification_icon).setContentTitle(title).setContentText(body)
                .setContentIntent(openApp(context)).setAutoCancel(true).build()
            manager.notify(id, notification)
        }
    }
}

internal fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
)
