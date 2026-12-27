package com.savingsapp.daily

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UserProfile(
    val name: String,
    val phone: String,
    val email: String,
    val currency: String,
    val dailyTarget: Double,
    val bankName: String,
    val bankLast4: String
)

data class SavingsStats(
    val totalSaved: Double,
    val todaySavedAmount: Double,
    val isTodayCompleted: Boolean,
    val currentStreak: Int,
    val penaltyAmount: Double,
    val strikes: Int,
    val status: String,
    val lastEventText: String
)

object UserPrefs {
    const val PREF_NAME = "daily_savings_prefs"
    private const val THIRTY_DAYS_MS = 30L * 24 * 60 * 60 * 1000L

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun saveUser(context: Context, user: UserProfile) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("logged_in", true)
            .putString("name", user.name)
            .putString("phone", user.phone)
            .putString("email", user.email)
            .putString("currency", user.currency)
            .putFloat("daily_target", user.dailyTarget.toFloat())
            .putString("bank_name", user.bankName)
            .putString("bank_last4", user.bankLast4)
            .apply()
    }

    fun updateBankAccount(context: Context, bankName: String, bankLast4: String) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString("bank_name", bankName)
            .putString("bank_last4", bankLast4)
            .apply()
    }

    fun updateDailyTarget(context: Context, newTarget: Double, isDowngrade: Boolean) {
        val edit = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putFloat("daily_target", newTarget.toFloat())
        if (isDowngrade) {
            edit.putLong("last_downgrade_time", System.currentTimeMillis())
        }
        edit.apply()
    }

    fun daysUntilDowngradeAllowed(context: Context): Int {
        val last = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getLong("last_downgrade_time", 0L)
        if (last == 0L) return 0
        val elapsed = System.currentTimeMillis() - last
        if (elapsed >= THIRTY_DAYS_MS) return 0
        val remainingMs = THIRTY_DAYS_MS - elapsed
        return ((remainingMs + 86_399_999L) / 86_400_000L).toInt()
    }

    fun isLoggedIn(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean("logged_in", false)

    fun getUser(context: Context): UserProfile {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return UserProfile(
            name = p.getString("name", "") ?: "",
            phone = p.getString("phone", "") ?: "",
            email = p.getString("email", "") ?: "",
            currency = p.getString("currency", "INR") ?: "INR",
            dailyTarget = p.getFloat("daily_target", 20f).toDouble(),
            bankName = p.getString("bank_name", "") ?: "",
            bankLast4 = p.getString("bank_last4", "") ?: ""
        )
    }

    fun getStats(context: Context): SavingsStats {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val today = todayKey()
        val lastDate = p.getString("last_saved_date", "") ?: ""
        val todayAmt = if (lastDate == today) p.getFloat("today_saved_amount", 0f).toDouble() else 0.0
        val completedDate = p.getString("completed_date", "") ?: ""
        return SavingsStats(
            totalSaved = p.getFloat("total_saved", 0f).toDouble(),
            todaySavedAmount = todayAmt,
            isTodayCompleted = (completedDate == today),
            currentStreak = p.getInt("current_streak", 0),
            penaltyAmount = p.getFloat("penalty_amount", 0f).toDouble(),
            strikes = p.getInt("strikes", 0),
            status = p.getString("status", "ACTIVE") ?: "ACTIVE",
            lastEventText = p.getString("last_event_text", "Waiting for first bank deposit...") ?: ""
        )
    }

    fun saveStats(context: Context, stats: SavingsStats, markTodayDate: Boolean = false) {
        val edit = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putFloat("total_saved", stats.totalSaved.toFloat())
            .putFloat("today_saved_amount", stats.todaySavedAmount.toFloat())
            .putInt("current_streak", stats.currentStreak)
            .putFloat("penalty_amount", stats.penaltyAmount.toFloat())
            .putInt("strikes", stats.strikes)
            .putString("status", stats.status)
            .putString("last_event_text", stats.lastEventText)
        if (markTodayDate) edit.putString("last_saved_date", todayKey())
        if (stats.isTodayCompleted) edit.putString("completed_date", todayKey())
        edit.apply()
    }

    fun isDuplicateNotification(context: Context, hash: Int): Boolean {
        val p = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val lastHash = p.getInt("last_notif_hash", 0)
        val lastTime = p.getLong("last_notif_time", 0L)
        val now = System.currentTimeMillis()
        if (hash == lastHash && (now - lastTime) < 15000L) return true
        p.edit().putInt("last_notif_hash", hash).putLong("last_notif_time", now).apply()
        return false
    }

    fun logout(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
