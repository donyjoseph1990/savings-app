package com.savingsapp.daily

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

private val ADMIN_SECRET_PIN get() = BuildConfig.ADMIN_PIN

private val DAILY_QUOTES = listOf(
    "Do not save what is left after spending; spend what is left after saving.",
    "Small daily deposits create unstoppable yearly wealth.",
    "Discipline today is financial freedom tomorrow.",
    "Every single deposit is a promise kept to your future self.",
    "Consistency beats intensity. Never break the chain.",
    "Your future self will thank you for the discipline you show today.",
    "A big fortune is simply small savings protected every day.",
    "365 small steps will take you further than you ever imagined."
)

private fun formatMoney(amount: Double): String =
    NumberFormat.getIntegerInstance(Locale("en", "IN")).format(amount.toInt())

private fun formatName(raw: String): String =
    raw.trim().split(" ").filter { it.isNotBlank() }
        .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

private fun greetingByTime(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "Good Morning"
    in 12..16 -> "Good Afternoon"
    in 17..20 -> "Good Evening"
    else -> "Welcome Back"
}

@Composable
fun DashboardScreen(
    onLogout: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var user by remember { mutableStateOf(UserPrefs.getUser(context)) }
    val displayName = remember(user.name) { formatName(user.name) }
    var stats by remember { mutableStateOf(UserPrefs.getStats(context)) }
    var introPhase by remember { mutableStateOf(true) }
    var permsHealthy by remember { mutableStateOf(PermissionChecker.checkAll(context).notifListener) }
    var activeTab by remember { mutableStateOf("DAILY") }

    var secretTapCount by remember { mutableStateOf(0) }
    var lastTapTime by remember { mutableStateOf(0L) }
    var showPinDialog by remember { mutableStateOf(false) }
    var adminPinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    var showPlanDialog by remember { mutableStateOf(false) }
    var selectedNewAmount by remember { mutableStateOf(user.dailyTarget.toInt()) }
    var customPlanInput by remember { mutableStateOf("") }

    var showBankDialog by remember { mutableStateOf(false) }
    var newBankName by remember { mutableStateOf(user.bankName) }
    var newBankLast4 by remember { mutableStateOf(user.bankLast4) }

    var verifyingReceipt by remember { mutableStateOf(false) }
    val receiptPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            verifyingReceipt = true
            ReceiptVerifier.verifyAndApply(context, uri) { success, msg ->
                verifyingReceipt = false
                if (success) stats = UserPrefs.getStats(context)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val dayOfYear = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR) }
    val todayQuote = DAILY_QUOTES[dayOfYear % DAILY_QUOTES.size]
    val presetAmounts = if (user.currency == "INR") listOf(20, 30, 50, 80, 100, 150) else listOf(5, 10, 20, 50, 100)

    LaunchedEffect(Unit) { delay(1450); introPhase = false }

    DisposableEffect(lifecycleOwner) {
        val prefs = context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            stats = UserPrefs.getStats(context); user = UserPrefs.getUser(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permsHealthy = PermissionChecker.checkAll(context).notifListener
                stats = UserPrefs.getStats(context); user = UserPrefs.getUser(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener); lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showBankDialog) {
        AlertDialog(
            onDismissRequest = { showBankDialog = false },
            title = { Text("Change Bank Account", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = {
                Column {
                    Text("Update the savings account you want this app to track.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(value = newBankName, onValueChange = { newBankName = it }, label = { Text("Bank Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(value = newBankLast4, onValueChange = { if (it.length <= 4) newBankLast4 = it.filter { c -> c.isDigit() } }, label = { Text("Account Last 4 Digits") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(enabled = newBankName.isNotBlank() && newBankLast4.length == 4, onClick = {
                    UserPrefs.updateBankAccount(context, newBankName.trim(), newBankLast4)
                    user = UserPrefs.getUser(context)
                    if (user.phone.isNotEmpty()) FirebaseFirestore.getInstance().collection("users").document(user.phone).update(mapOf("bankName" to newBankName.trim(), "bankLast4" to newBankLast4))
                    showBankDialog = false
                    Toast.makeText(context, "Bank account updated to •••• $newBankLast4", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showBankDialog = false }) { Text("Cancel") } }
        )
    }

    if (showPlanDialog) {
        val currentAmt = user.dailyTarget.toInt()
        val cooldownDays = UserPrefs.daysUntilDowngradeAllowed(context)
        val usingCustom = customPlanInput.isNotEmpty()
        val customVal = customPlanInput.toIntOrNull()
        val customTooLow = usingCustom && (customVal == null || customVal < 100)
        val effectiveAmount = if (usingCustom) (customVal ?: 0) else selectedNewAmount
        val isDowngrade = effectiveAmount < currentAmt
        val downgradeBlocked = isDowngrade && cooldownDays > 0
        val canSave = !customTooLow && effectiveAmount > 0 && effectiveAmount != currentAmt && !downgradeBlocked

        AlertDialog(
            onDismissRequest = { showPlanDialog = false; customPlanInput = "" },
            title = { Text("Change Daily Plan", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text("Upgrade anytime. Downgrade is allowed once every 30 days to protect your discipline.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 16.sp)
                    Spacer(modifier = Modifier.height(10.dp))
                    presetAmounts.forEach { amt ->
                        val selected = !usingCustom && selectedNewAmount == amt
                        val locked = amt < currentAmt && cooldownDays > 0
                        Surface(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = !locked) {
                                customPlanInput = ""; selectedNewAmount = amt
                            },
                            color = when { selected -> EmeraldPrimary; locked -> Color(0xFFEEEEEE); else -> MintContainer.copy(alpha = 0.55f) }
                        ) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("${user.currency} $amt / day", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = if (selected) Color.White else if (locked) Color.Gray else EmeraldDark)
                                    Text("${user.currency} ${formatMoney(amt * 365.0)} / year", fontSize = 11.sp, color = if (selected) Color(0xFFA7F3D0) else Color.Gray)
                                }
                                Text(
                                    text = when { amt == currentAmt -> "Current"; amt > currentAmt -> "Upgrade"; locked -> "Locked (${cooldownDays}d)"; else -> "Downgrade" },
                                    fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                                    color = if (selected) Color(0xFFF4C430) else if (locked) Color.Gray else EmeraldPrimary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MintContainer)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Or Enter Custom Daily Amount", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = customPlanInput, onValueChange = { if (it.length <= 6) customPlanInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Custom Amount (${user.currency}, min 100)") }, placeholder = { Text("e.g. 125, 200, 500") },
                        isError = customTooLow || (usingCustom && downgradeBlocked), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                    )
                    if (customTooLow) {
                        Text("Minimum custom amount is 100. Starting with at least 100/day truly helps your wealth grow meaningfully!", fontSize = 11.sp, color = MaterialTheme.colorScheme.error, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
                    } else if (usingCustom && downgradeBlocked) {
                        Text("Downgrade is locked for $cooldownDays more days. Choose ${user.currency} $currentAmt or higher.", fontSize = 11.sp, color = MaterialTheme.colorScheme.error, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
                    } else if (usingCustom && customVal != null && customVal >= 100) {
                        Text("365-Day Goal: ${user.currency} ${formatMoney(customVal * 365.0)} / year", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            },
            confirmButton = {
                Button(enabled = canSave, onClick = {
                    UserPrefs.updateDailyTarget(context, effectiveAmount.toDouble(), isDowngrade)
                    user = UserPrefs.getUser(context)
                    if (user.phone.isNotEmpty()) {
                        val map = mutableMapOf<String, Any>("dailyTarget" to effectiveAmount.toDouble())
                        if (isDowngrade) map["lastDowngradeAt"] = System.currentTimeMillis()
                        FirebaseFirestore.getInstance().collection("users").document(user.phone).update(map)
                    }
                    showPlanDialog = false; customPlanInput = ""
                    Toast.makeText(context, "Daily plan updated to ${user.currency} $effectiveAmount!", Toast.LENGTH_SHORT).show()
                }) { Text("Save Plan") }
            },
            dismissButton = { TextButton(onClick = { showPlanDialog = false; customPlanInput = "" }) { Text("Cancel") } }
        )
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false; adminPinInput = ""; pinError = false },
            title = { Text("Admin Access", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = adminPinInput, onValueChange = { if (it.length <= 6) { adminPinInput = it.filter { c -> c.isDigit() }; pinError = false } },
                        label = { Text("Enter Secret PIN") }, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError) { Spacer(modifier = Modifier.height(6.dp)); Text("Incorrect PIN.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = { Button(onClick = { if (ADMIN_SECRET_PIN.isNotEmpty() && adminPinInput == ADMIN_SECRET_PIN) { showPinDialog = false; adminPinInput = ""; onOpenAdmin() } else pinError = true }) { Text("Unlock") } },
            dismissButton = { TextButton(onClick = { showPinDialog = false; adminPinInput = ""; pinError = false }) { Text("Cancel") } }
        )
    }
    val topSpacer by animateDpAsState(if (introPhase) 200.dp else 6.dp, tween(700, easing = FastOutSlowInEasing), label = "top")
    val logoSize by animateDpAsState(if (introPhase) 104.dp else 50.dp, tween(700, easing = FastOutSlowInEasing), label = "logo")

    val activePenalty = if (stats.totalSaved > 0) stats.penaltyAmount else 0.0
    val todayRequired = user.dailyTarget + activePenalty
    val yearlyGoal = user.dailyTarget * 365.0
    val remainingGoal = (yearlyGoal - stats.totalSaved).coerceAtLeast(0.0)
    val daysPaid = if (user.dailyTarget > 0) (stats.totalSaved / user.dailyTarget).toInt().coerceIn(0, 365) else 0
    val daysLeft = (365 - daysPaid).coerceAtLeast(0)
    val rawProgress = if (yearlyGoal > 0) (stats.totalSaved / yearlyGoal).coerceIn(0.0, 1.0).toFloat() else 0f

    val animTotalSaved by animateIntAsState(stats.totalSaved.toInt(), tween(900, easing = FastOutSlowInEasing), label = "saved")
    val animProgress by animateFloatAsState(rawProgress, tween(900, easing = FastOutSlowInEasing), label = "prog")

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(topSpacer))

        if (introPhase) {
            AnimatedVaultLogo(size = logoSize)
            Spacer(modifier = Modifier.height(16.dp))
            Text(greetingByTime(), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = EmeraldPrimary)
            Spacer(modifier = Modifier.height(4.dp))
            Text(displayName, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldDark)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Building wealth, one disciplined day at a time", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedVaultLogo(size = logoSize)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(greetingByTime(), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = EmeraldPrimary)
                        Text(displayName, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldDark)
                    }
                    Box(
                        modifier = Modifier.size(36.dp).clip(CircleShape).background(MintContainer.copy(alpha = 0.6f))
                            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                val now = System.currentTimeMillis()
                                if (now - lastTapTime > 2500L) secretTapCount = 1 else secretTapCount++
                                lastTapTime = now
                                if (secretTapCount >= 5) { secretTapCount = 0; showPinDialog = true }
                            },
                        contentAlignment = Alignment.Center
                    ) { Text("✦", fontSize = 16.sp, color = EmeraldPrimary.copy(alpha = 0.55f)) }
                }
            }
        }

        AnimatedVisibility(visible = !introPhase, enter = fadeIn(tween(550)) + slideInVertically(tween(550)) { it / 5 }) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(12.dp))

                // Sleek Pill Switcher: Daily | Monthly
                Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(50), color = MintContainer.copy(alpha = 0.65f)) {
                    Row(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                        listOf("DAILY" to "Daily Savings", "MONTHLY" to "Monthly Savings").forEach { (key, label) ->
                            val selected = activeTab == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) EmeraldPrimary else Color.Transparent)
                                    .clickable { activeTab = key }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else EmeraldDark
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (activeTab == "MONTHLY") {
                    MonthlySavingsSection(user = user, dailyTotalSaved = stats.totalSaved)
                } else {
                    StartDateDashboardCard()

                    if (!permsHealthy) {
                        Surface(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), shape = RoundedCornerShape(18.dp), color = Color(0xFFFFEBEE)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Auto-Sync Paused", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFB71C1C))
                                    Text("Re-enable Notification Access to auto-detect deposits.", fontSize = 11.sp, color = Color(0xFF7F0000))
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("Fix", fontSize = 12.sp) }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(
                            Brush.linearGradient(if (stats.isTodayCompleted) listOf(Color(0xFF0B6E4F), Color(0xFF064E3B)) else listOf(Color(0xFF063829), Color(0xFF0A5C43)))
                        ).padding(22.dp)
                    ) {
                        Column {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Surface(shape = RoundedCornerShape(50), color = if (stats.isTodayCompleted) Color(0xFF34D399).copy(alpha = 0.25f) else Color(0xFFF4C430).copy(alpha = 0.22f)) {
                                    Text(if (stats.isTodayCompleted) "✓ SAVED TODAY" else "TODAY'S TARGET", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (stats.isTodayCompleted) Color(0xFFA7F3D0) else Color(0xFFF4C430), modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                                Text("Plan: ${user.currency} ${formatMoney(user.dailyTarget)}/day", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFA7F3D0))
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("${user.currency} ${formatMoney(todayRequired)}", fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                            Spacer(modifier = Modifier.height(4.dp))
                            if (activePenalty > 0) {
                                Text("Includes ${user.currency} ${formatMoney(activePenalty)} withdrawal recovery", fontSize = 12.sp, color = Color(0xFFFFCDD2))
                            } else if (stats.isTodayCompleted) {
                                Text("Great job! Today's deposit is locked into your savings.", fontSize = 12.sp, color = Color(0xFFA7F3D0))
                            } else {
                                Text("Bank SMS missed? Upload your payment screenshot to verify instantly.", fontSize = 12.sp, color = Color(0xFFD1FAE5))
                                Spacer(modifier = Modifier.height(12.dp))
                                Button(
                                    enabled = !verifyingReceipt,
                                    onClick = { receiptPicker.launch("image/*") },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF4C430), contentColor = EmeraldDark),
                                    shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) { Text(if (verifyingReceipt) "Verifying Receipt..." else "Verify Payment Screenshot", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Total Saved", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("${user.currency} ${formatMoney(animTotalSaved.toDouble())}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                                Text("Growing every day", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Surface(modifier = Modifier.weight(1f), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Active Streak", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text("${stats.currentStreak} Days", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldDark)
                                Text("Strikes: ${stats.strikes}/3", fontSize = 11.sp, color = if (stats.strikes > 0) Color(0xFFB71C1C) else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("365-Day Wealth Goal", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                                    Text("${user.currency} ${formatMoney(user.dailyTarget)} daily plan", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TextButton(onClick = { selectedNewAmount = user.dailyTarget.toInt(); customPlanInput = ""; showPlanDialog = true }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                                    Text("Change Plan", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(progress = { animProgress }, modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)), color = EmeraldPrimary, trackColor = MintContainer)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${(animProgress * 100).toInt()}% Achieved", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                                Text("${user.currency} ${formatMoney(yearlyGoal)} Goal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldDark)
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = MintContainer)
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column { Text("Days Completed", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("$daysPaid days", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = EmeraldDark) }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Days Left", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("$daysLeft days", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = EmeraldDark) }
                                Column(horizontalAlignment = Alignment.End) { Text("Remaining Goal", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant); Text("${user.currency} ${formatMoney(remainingGoal)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary) }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MintContainer.copy(alpha = 0.55f)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("DAILY DISCIPLINE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("\"$todayQuote\"", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = EmeraldDark, lineHeight = 19.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🔒 Linked Account (•••• ${user.bankLast4})", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = EmeraldDark)
                                Text(if (permsHealthy) "${user.bankName} • Auto-Sync Active" else "Auto-Sync Paused", fontSize = 11.sp, color = if (permsHealthy) EmeraldPrimary else Color(0xFFB71C1C))
                            }
                            TextButton(onClick = { newBankName = user.bankName; newBankLast4 = user.bankLast4; showBankDialog = true }) {
                                Text("Change", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onCheckUpdate, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(46.dp)) { Text("Check Updates", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                    OutlinedButton(onClick = onLogout, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(46.dp)) { Text("Sign Out", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Daily Savings v${BuildConfig.VERSION_NAME}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
