package com.savingsapp.daily

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.firebase.firestore.FirebaseFirestore

class BankNotificationListener : NotificationListenerService() {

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

        parseAndApply(applicationContext, fullMessage, isTest = false)
    }

    companion object {
        private val ignorePromoWords = listOf(
            "otp", "one time password", "verification code", "do not share",
            "pre-approved", "loan offer", "credit card offer", "apply now", "emi due", "statement is ready"
        )
        private val creditWords = listOf(
            "credited", "deposited", "received", "added to", "credit:", "cr.", " cr ",
            "transfer in", "inward", "money received", "paid you"
        )
        private val debitWords = listOf(
            "debited", "withdrawn", "spent", "paid to", "sent to", "dr.", " dr ",
            "pos purchase", "purchase of", "atm withdrawal", "transfer out", "deducted"
        )
        private val ignoreBankWords = setOf(
            "bank", "india", "of", "the", "other", "indian", "small", "finance", "state", "limited", "ltd"
        )

        fun parseAndApply(context: Context, fullMessage: String, isTest: Boolean): String {
            if (!isTest && (!StartDatePrefs.isSelected(context) || !StartDatePrefs.hasStarted(context))) {
                return "Ignored: Waiting for start date (${StartDatePrefs.displayDate(context)})."
            }
            val lower = fullMessage.lowercase()
            if (ignorePromoWords.any { lower.contains(it) }) return "Ignored: OTP or promotional message."

            val user = UserPrefs.getUser(context)
            val hasLast4 = user.bankLast4.length == 4 && lower.contains(user.bankLast4)
            val bankTokens = user.bankName.lowercase()
                .replace("(", " ").replace(")", " ")
                .split(" ")
                .filter { it.length >= 3 && it !in ignoreBankWords }
            val hasBankMatch = bankTokens.any { lower.contains(it) }

            if (!hasLast4) {
                return "Ignored: Does not match ${user.bankName} or ••••${user.bankLast4}."
            }

            val cleanedForAmount = lower
                .substringBefore("avl bal").substringBefore("avail bal")
                .substringBefore("available bal").substringBefore("avbl bal")
                .substringBefore("bal:").substringBefore("balance:")

            val creditIdx = creditWords.mapNotNull { w -> lower.indexOf(w).takeIf { it >= 0 } }.minOrNull()
            val debitIdx = debitWords.mapNotNull { w -> lower.indexOf(w).takeIf { it >= 0 } }.minOrNull()
            if (creditIdx == null && debitIdx == null) return "Ignored: No credit/debit keyword found."

            val isCredit = when {
                creditIdx != null && debitIdx == null -> true
                creditIdx == null && debitIdx != null -> false
                else -> creditIdx!! < debitIdx!!
            }

            val amount = extractAmount(cleanedForAmount) ?: extractAmount(lower)
                ?: return "Ignored: Could not extract valid amount."
            if (amount <= 0.0) return "Ignored: Amount is zero."

            if (!isTest && UserPrefs.isDuplicateNotification(context, fullMessage.hashCode())) {
                return "Ignored: Duplicate notification."
            }

            return processTransaction(context, user, amount, isCredit)
        }

        private fun extractAmount(text: String): Double? {
            val p1 = Regex("""(?:rs\.?|inr|₹|sar|aed|usd|qar|kwd|omr|bhd|gbp|eur|\$|£|€)\s*([0-9,]+(?:\.[0-9]{1,2})?)""")
            val p2 = Regex("""([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:rs\.?|inr|₹|sar|aed|usd|qar|kwd|omr|bhd|gbp|eur)""")
            val match = p1.find(text) ?: p2.find(text) ?: return null
            return match.groupValues[1].replace(",", "").toDoubleOrNull()
        }

        private fun processTransaction(context: Context, user: UserProfile, amount: Double, isCredit: Boolean): String {
            val current = UserPrefs.getStats(context)
            if (current.status == "BANNED") return "Ignored: Account is banned."

            // FIX: Never penalize a debit before the user has started saving (totalSaved <= 0)
            if (!isCredit && current.totalSaved <= 0.0) {
                return "Ignored debit: Savings not started yet (Total Saved is 0)."
            }

            val requiredToday = user.dailyTarget + current.penaltyAmount

            val updated = if (isCredit) {
                val newTodayAmt = current.todaySavedAmount + amount
                val newTotal = current.totalSaved + amount
                val hitGoalNow = !current.isTodayCompleted && newTodayAmt >= requiredToday
                val newStreak = if (hitGoalNow) current.currentStreak + 1 else current.currentStreak
                val newPenalty = if (hitGoalNow) 0.0 else current.penaltyAmount
                val completed = current.isTodayCompleted || hitGoalNow

                if (completed) {
                    NagScheduler.cancelNagging(context)
                    NagScheduler.scheduleNext(context)
                    NagScheduler.showEventAlert(
                        context,
                        "Today's Target Saved!",
                        "Awesome! ${user.currency} ${formatAmt(amount)} detected. Your streak is now $newStreak days.",
                        isWarning = false
                    )
                }

                current.copy(
                    totalSaved = newTotal,
                    todaySavedAmount = newTodayAmt,
                    isTodayCompleted = completed,
                    currentStreak = newStreak,
                    penaltyAmount = newPenalty,
                    lastEventText = "Deposit confirmed: +${user.currency} ${formatAmt(amount)}"
                )
            } else {
                // Cap withdrawal penalty to at most the user's saved balance
                val effectiveWithdrawal = amount.coerceAtMost(current.totalSaved)
                val newPenalty = current.penaltyAmount + effectiveWithdrawal
                val newStrikes = current.strikes + 1
                val newStatus = if (newStrikes >= 3) "BANNED" else current.status

                if (newStatus == "BANNED") {
                    NagScheduler.cancelNagging(context)
                    NagScheduler.showEventAlert(
                        context,
                        "Account Suspended (3/3 Strikes)",
                        "Repeated withdrawals detected. Your account has been suspended.",
                        isWarning = true
                    )
                } else {
                    NagScheduler.showEventAlert(
                        context,
                        "Withdrawal Warning (Strike $newStrikes/3)",
                        "Withdrawal of ${user.currency} ${formatAmt(effectiveWithdrawal)} added to your next target.",
                        isWarning = true
                    )
                    NagScheduler.scheduleNext(context)
                }

                current.copy(
                    penaltyAmount = newPenalty,
                    strikes = newStrikes,
                    status = newStatus,
                    lastEventText = "Withdrawal detected: -${user.currency} ${formatAmt(effectiveWithdrawal)}"
                )
            }

            UserPrefs.saveStats(context, updated, markTodayDate = isCredit)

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
            return if (isCredit) "Matched CREDIT: +${user.currency} ${formatAmt(amount)}"
            else "Matched DEBIT: -${user.currency} ${formatAmt(amount)}"
        }

        private fun formatAmt(value: Double): String =
            if (value % 1.0 == 0.0) value.toInt().toString() else String.format("%.2f", value)
    }
}
