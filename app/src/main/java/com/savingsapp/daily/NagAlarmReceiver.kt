package com.savingsapp.daily

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NagAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (!UserPrefs.isLoggedIn(context)) return
        val stats = UserPrefs.getStats(context)
        if (stats.status == "BANNED") {
            NagScheduler.cancelNagging(context)
            return
        }
        if (!stats.isTodayCompleted) {
            NagScheduler.showNagNotification(context)
        } else {
            NagScheduler.cancelNagging(context)
        }
        NagScheduler.scheduleNext(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED && UserPrefs.isLoggedIn(context)) {
            NagScheduler.scheduleNext(context, delayMs = 60_000L)
        }
    }
}
