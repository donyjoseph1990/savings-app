package com.savingsapp.daily

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.firebase.firestore.FirebaseFirestore

class BankNotificationListener : NotificationListenerService() {

    private val creditWords = listOf("credited", "deposited", "received", "added to", "cr.", " cr ")
    private val debitWords = listOf("debited", "withdrawn", "spent", "paid", "sent ", "dr.", " dr ", "purchase")
    private val ignoreBankWords = setOf("bank", "india", "of", "the", "other", "indian", "small", "finance", "state")

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == applicationContext.packageName) return
        if (!UserPrefs.isLoggedIn(applicationContext)) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val text = bigText ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val fullMessage = "$title $text".trim()
        if (fullMessage.length < 10) return

        val lower = fullMessage.lowercase()
        val user = UserPrefs.getUser(applicationContext)

        val hasLast4 = user.bankLast4.length == 4 && lower.contains(user.bankLast4)
        val bankTokens = user.bankName.lowercase()
            .replace("(", " ").replace(")", " ")
            .split(" ")
            .filter { it.length >= 3 && it !in ignoreBankWords }
        val hasBankMatch = bankTokens.any { lower.contains(it) }

        if (!hasLast4 && !hasBankMatch) return

        val isCredit = creditWords.any { lower.contains(it) }
        val isDebit = debitWords.any { lower.contains(it) }
        if (!isCredit && !isDebit) return

        val amount = extractAmount(lower) ?: return
        if (amount <= 0.0) return

        if (UserPrefs.isDuplicateNotification(applicationContext, fullMessage.hashCode())) return

        processTransaction(user, amount, isCredit && !isDebit)
    }

    private fun extractAmount(text: String): Double? {
        val pattern1 = Regex("""(?:rs\.?|inr|₹|sar|aed|usd|qar|kwd|omr|bhd|gbp|eur|\$|£|€)\s*([0-9,]+(?:\.[0-9]{1,2})?)""")
        val pattern2 = Regex("""([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:rs\.?|inr|₹|sar|aed|usd|qar|kwd|omr|bhd|gbp|eur)""")
        val match = pattern1.find(text) ?: pattern2.find(text) ?: return null
        return match.groupValues[1].replace(",", "").toDoubleOrNull()
    }

    private fun processTransaction(user: UserProfile, amount: Double, isCredit: Boolean) {
        val current = UserPrefs.getStats(applicationContext)
        if (current.status == "BANNED") return

        val requiredToday = user.dailyTarget + current.penaltyAmount

        val updated = if (isCredit) {
            val newTodayAmt = current.todaySavedAmount + amount
            val newTotal = current.totalSaved + amount
            val hitGoalNow = !current.isTodayCompleted && newTodayAmt >= requiredToday
            val newStreak = if (hitGoalNow) current.currentStreak + 1 else current.currentStreak
            val newPenalty = if (hitGoalNow) 0.0 else current.penaltyAmount
            val completed = current.isTodayCompleted || hitGoalNow

            if (completed) {
                NagScheduler.cancelNagging(applicationContext)
                NagScheduler.scheduleNext(applicationContext)
                NagScheduler.showEventAlert(
                    applicationContext,
                    "Today's Target Saved!",
                    "Awesome! ${user.currency} ${formatAmt(amount)} detected. Your streak is now $newStreak days. Reminders silenced until tomorrow.",
                    isWarning = false
                )
            }

            current.copy(
                totalSaved = newTotal,
                todaySavedAmount = newTodayAmt,
                isTodayCompleted = completed,
                currentStreak = newStreak,
                penaltyAmount = newPenalty,
                lastEventText = "Deposit detected: +${user.currency} ${formatAmt(amount)}"
            )
        } else {
            val newPenalty = current.penaltyAmount + amount
            val newStrikes = current.strikes + 1
            val newStatus = if (newStrikes >= 3) "BANNED" else current.status

            if (newStatus == "BANNED") {
                NagScheduler.cancelNagging(applicationContext)
                NagScheduler.showEventAlert(
                    applicationContext,
                    "Account Suspended (3/3 Strikes)",
                    "Repeated withdrawals detected. Your account has been banned from the savings community.",
                    isWarning = true
                )
            } else {
                NagScheduler.showEventAlert(
                    applicationContext,
                    "Withdrawal Warning! (Strike $newStrikes/3)",
                    "You withdrew ${user.currency} ${formatAmt(amount)}. It has been added to your required savings target. 3 strikes will ban your account.",
                    isWarning = true
                )
                NagScheduler.scheduleNext(applicationContext)
            }

            current.copy(
                penaltyAmount = newPenalty,
                strikes = newStrikes,
                status = newStatus,
                lastEventText = "Withdrawal alert: -${user.currency} ${formatAmt(amount)} (Added to penalty)"
            )
        }

        UserPrefs.saveStats(applicationContext, updated, markTodayDate = isCredit)

        if (user.phone.isNotEmpty()) {
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(user.phone)
                .update(
                    mapOf(
                        "totalSaved" to updated.totalSaved,
                        "currentStreak" to updated.currentStreak,
                        "todaySaved" to updated.isTodayCompleted,
                        "penaltyAmount" to updated.penaltyAmount,
                        "strikes" to updated.strikes,
                        "status" to updated.status,
                        "lastEventText" to updated.lastEventText,
                        "lastUpdatedAt" to System.currentTimeMillis()
                    )
                )
        }
    }

    private fun formatAmt(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format("%.2f", value)
}
