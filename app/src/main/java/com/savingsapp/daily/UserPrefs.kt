package com.savingsapp.daily

import android.content.Context

data class UserProfile(
    val name: String,
    val phone: String,
    val email: String,
    val currency: String,
    val dailyTarget: Double,
    val bankName: String,
    val bankLast4: String
)

object UserPrefs {
    private const val PREF_NAME = "daily_savings_prefs"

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

    fun logout(context: Context) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }
}
