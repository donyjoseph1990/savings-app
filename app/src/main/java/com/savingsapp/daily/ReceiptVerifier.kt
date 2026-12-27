package com.savingsapp.daily

import android.content.Context
import android.net.Uri
import com.google.firebase.firestore.FirebaseFirestore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

object ReceiptVerifier {
    private val successWords = listOf(
        "paid", "completed", "successful", "success", "credited",
        "transferred", "sent", "received", "utr", "upi", "ref", "transaction"
    )
    private val noteKeywords = listOf(
        "daily savings", "daily saving", "to daily savings", "savings", "saving"
    )

    fun verifyAndApply(
        context: Context,
        imageUri: Uri,
        onResult: (Boolean, String) -> Unit
    ) {
        try {
            val image = InputImage.fromFilePath(context, imageUri)
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val rawText = visionText.text.trim()
                    if (rawText.length < 15) {
                        onResult(false, "Could not read receipt text clearly. Please upload a clearer screenshot.")
                        return@addOnSuccessListener
                    }

                    val lower = rawText.lowercase()
                    val user = UserPrefs.getUser(context)
                    val stats = UserPrefs.getStats(context)

                    if (stats.status == "BANNED") {
                        onResult(false, "Account is suspended.")
                        return@addOnSuccessListener
                    }
                    if (stats.isTodayCompleted) {
                        onResult(false, "Today's savings target is already completed!")
                        return@addOnSuccessListener
                    }

                    // Prevent reusing the exact same screenshot
                    val prefs = context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE)
                    val receiptHash = rawText.replace(Regex("\\s+"), "").hashCode().toString()
                    val usedHashes = prefs.getStringSet("used_receipt_hashes", emptySet()) ?: emptySet()
                    if (receiptHash in usedHashes) {
                        onResult(false, "This receipt has already been used.")
                        return@addOnSuccessListener
                    }

                    // 1. Check payment success indicator
                    val hasSuccess = successWords.any { lower.contains(it) }
                    if (!hasSuccess) {
                        onResult(false, "No valid payment confirmation found in screenshot.")
                        return@addOnSuccessListener
                    }

                    // 2. Check last 4 digits OR savings keyword in payment note
                    val hasLast4 = user.bankLast4.length == 4 && lower.contains(user.bankLast4)
                    val hasNoteKeyword = noteKeywords.any { lower.contains(it) }
                    if (!hasLast4 && !hasNoteKeyword) {
                        onResult(
                            false,
                            "Receipt must show your account ending ${user.bankLast4} OR a note like 'Daily Savings' / 'Savings'."
                        )
                        return@addOnSuccessListener
                    }

                    // 3. Check committed target amount (or remaining amount)
                    val required = (user.dailyTarget + (if (stats.totalSaved > 0) stats.penaltyAmount else 0.0)).toInt()
                    val targetInt = user.dailyTarget.toInt()
                    val amountMatches = containsAmount(lower, required) || containsAmount(lower, targetInt)
                    if (!amountMatches) {
                        onResult(false, "Committed amount (${user.currency} $required) not found on receipt.")
                        return@addOnSuccessListener
                    }

                    // All conditions met! Apply credit without storing the image
                    val updatedHashes = usedHashes.toMutableSet().apply { add(receiptHash) }
                    prefs.edit().putStringSet("used_receipt_hashes", updatedHashes).apply()

                    val creditAmt = required.toDouble()
                    val newTotal = stats.totalSaved + creditAmt
                    val newStreak = stats.currentStreak + 1
                    val updated = stats.copy(
                        totalSaved = newTotal,
                        todaySavedAmount = stats.todaySavedAmount + creditAmt,
                        isTodayCompleted = true,
                        currentStreak = newStreak,
                        penaltyAmount = 0.0,
                        lastEventText = "Verified via receipt: +${user.currency} $required"
                    )

                    UserPrefs.saveStats(context, updated, markTodayDate = true)
                    NagScheduler.cancelNagging(context)
                    NagScheduler.scheduleNext(context)

                    if (user.phone.isNotEmpty()) {
                        FirebaseFirestore.getInstance()
                            .collection("users")
                            .document(user.phone)
                            .update(
                                mapOf(
                                    "totalSaved" to updated.totalSaved,
                                    "currentStreak" to updated.currentStreak,
                                    "todaySaved" to true,
                                    "penaltyAmount" to 0.0,
                                    "lastEventText" to updated.lastEventText,
                                    "lastUpdatedAt" to System.currentTimeMillis()
                                )
                            )
                    }

                    onResult(true, "Verified! ${user.currency} $required added to today's savings.")
                }
                .addOnFailureListener {
                    onResult(false, "Unable to scan image. Please try another screenshot.")
                }
        } catch (e: Exception) {
            onResult(false, "Failed to open image: ${e.message}")
        }
    }

    private fun containsAmount(text: String, amount: Int): Boolean {
        val regex = Regex("""(?<!\d)$amount(?:\.00)?(?!\d)""")
        return regex.containsMatchIn(text)
    }
}
