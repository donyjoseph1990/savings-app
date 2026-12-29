package com.savingsapp.daily

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

object NagScheduler {
    private const val CHANNEL_NAG = "daily_savings_nag_channel"
    private const val CHANNEL_ALERTS = "daily_savings_alerts_channel"
    private const val NAG_NOTIF_ID = 1001
    private const val EVENT_NOTIF_ID = 1002
    private const val ALARM_REQ_CODE = 2001
    private const val NAG_INTERVAL_MS = 30 * 60 * 1000L // Every 30 minutes

    fun createChannels(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val nagChannel = NotificationChannel(
            CHANNEL_NAG,
            "Daily Savings Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Persistent reminders until your daily savings target is deposited."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Deposit & Withdrawal Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Instant confirmation for deposits and withdrawal warnings."
            enableVibration(true)
        }
        nm.createNotificationChannel(nagChannel)
        nm.createNotificationChannel(alertChannel)
    }

    fun scheduleNext(context: Context, delayMs: Long = NAG_INTERVAL_MS) {
        if (!UserPrefs.isLoggedIn(context)) return
        val stats = UserPrefs.getStats(context)
        if (stats.status == "BANNED" || !StartDatePrefs.isSelected(context)) {
            cancelNagging(context)
            return
        }

        val startDate = StartDatePrefs.getStartDate(context)
        val triggerAt = when {
            startDate != null && !StartDatePrefs.hasStarted(context) -> {
                dismissVisibleNotification(context)
                StartDatePrefs.startMorning9AmMillis(startDate)
            }
            stats.isTodayCompleted -> nextMorning9AmMillis()
            else -> System.currentTimeMillis() + delayMs
        }

        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, NagAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    private fun dismissVisibleNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NAG_NOTIF_ID)
    }

    fun cancelNagging(context: Context) {
        dismissVisibleNotification(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, NagAlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            ALARM_REQ_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun showNagNotification(context: Context) {
        if (!UserPrefs.isLoggedIn(context)) return
        val user = UserPrefs.getUser(context)
        val stats = UserPrefs.getStats(context)

        if (!StartDatePrefs.isSelected(context) || stats.isTodayCompleted || stats.status == "BANNED") {
            cancelNagging(context)
            return
        }
        if (!StartDatePrefs.hasStarted(context)) {
            dismissVisibleNotification(context)
            scheduleNext(context)
            return
        }

        createChannels(context)
        val required = user.dailyTarget + stats.penaltyAmount
        val remaining = (required - stats.todaySavedAmount).coerceAtLeast(0.0)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = if (stats.penaltyAmount > 0) {
            "Deposit ${user.currency} ${remaining.toInt()} to ${user.bankName} (•••• ${user.bankLast4}) now! Includes withdrawal penalty. Reminders stop only after deposit."
        } else {
            "Deposit ${user.currency} ${remaining.toInt()} to ${user.bankName} (•••• ${user.bankLast4}) to protect your ${stats.currentStreak}-day streak. Reminders won't stop until saved!"
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_NAG)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Daily Savings Pending: ${user.currency} ${remaining.toInt()}")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try { nm.notify(NAG_NOTIF_ID, notif) } catch (_: SecurityException) {}
    }

    fun showEventAlert(context: Context, title: String, message: String, isWarning: Boolean) {
        createChannels(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context, 1, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(if (isWarning) android.R.drawable.ic_dialog_alert else android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try { nm.notify(EVENT_NOTIF_ID, notif) } catch (_: SecurityException) {}
    }

    private fun nextMorning9AmMillis(): Long {
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
