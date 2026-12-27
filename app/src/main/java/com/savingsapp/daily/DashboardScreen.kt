package com.savingsapp.daily

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import kotlinx.coroutines.delay
import java.util.Calendar

private const val ADMIN_SECRET_PIN = "2026"

private val DAILY_QUOTES = listOf(
    "Do not save what is left after spending; spend what is left after saving.",
    "Small daily deposits create unstoppable yearly wealth.",
    "Discipline today is financial freedom tomorrow.",
    "Every single deposit is a promise kept to your future self.",
    "Consistency beats intensity. Never break the chain.",
    "Your future self will thank you for the discipline you show today.",
    "A big fortune is simply small savings protected every day.",
    "Protect your savings as fiercely as you earn them.",
    "365 small steps will take you further than you ever imagined.",
    "Wealth is built quietly, one disciplined day at a time."
)

@Composable
fun DashboardScreen(
    onLogout: () -> Unit,
    onCheckUpdate: () -> Unit,
    onOpenAdmin: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val user = remember { UserPrefs.getUser(context) }
    var stats by remember { mutableStateOf(UserPrefs.getStats(context)) }
    var introPhase by remember { mutableStateOf(true) }
    var permsHealthy by remember { mutableStateOf(PermissionChecker.checkAll(context).notifListener) }

    var secretTapCount by remember { mutableStateOf(0) }
    var lastTapTime by remember { mutableStateOf(0L) }
    var showPinDialog by remember { mutableStateOf(false) }
    var adminPinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    val dayOfYear = remember { Calendar.getInstance().get(Calendar.DAY_OF_YEAR) }
    val todayQuote = DAILY_QUOTES[dayOfYear % DAILY_QUOTES.size]

    LaunchedEffect(Unit) {
        delay(1500)
        introPhase = false
    }

    DisposableEffect(lifecycleOwner) {
        val prefs = context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            stats = UserPrefs.getStats(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permsHealthy = PermissionChecker.checkAll(context).notifListener
                stats = UserPrefs.getStats(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = {
                showPinDialog = false
                adminPinInput = ""
                pinError = false
            },
            title = { Text("Admin Access", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = adminPinInput,
                        onValueChange = {
                            if (it.length <= 6) {
                                adminPinInput = it.filter { c -> c.isDigit() }
                                pinError = false
                            }
                        },
                        label = { Text("Enter Secret PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Incorrect PIN.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (adminPinInput == ADMIN_SECRET_PIN) {
                        showPinDialog = false
                        adminPinInput = ""
                        onOpenAdmin()
                    } else {
                        pinError = true
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPinDialog = false
                    adminPinInput = ""
                    pinError = false
                }) { Text("Cancel") }
            }
        )
    }

    val topSpacer by animateDpAsState(
        targetValue = if (introPhase) 210.dp else 10.dp,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "topSpacer"
    )
    val logoSize by animateDpAsState(
        targetValue = if (introPhase) 96.dp else 52.dp,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "logoSize"
    )

    val todayRequired = user.dailyTarget + stats.penaltyAmount
    val yearlyGoal = user.dailyTarget * 365.0
    val yearlyProgress = (stats.totalSaved / yearlyGoal).coerceIn(0.0, 1.0).toFloat()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(topSpacer))

        if (introPhase) {
            AnimatedVaultLogo(size = logoSize)
            Spacer(modifier = Modifier.height(14.dp))
            Text("Welcome, ${user.name}!", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Building wealth, one day at a time", fontSize = 14.sp, color = EmeraldPrimary)
        } else {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AnimatedVaultLogo(size = logoSize)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Welcome, ${user.name}", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                    Text(
                        text = if (stats.isTodayCompleted) "● Reminders Silenced for Today" else "● Nagging Engine Active (Every 30m)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (stats.isTodayCompleted) EmeraldPrimary else Color(0xFFD84315)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val now = System.currentTimeMillis()
                            if (now - lastTapTime > 2500L) secretTapCount = 1 else secretTapCount++
                            lastTapTime = now
                            if (secretTapCount >= 5) {
                                secretTapCount = 0
                                showPinDialog = true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text("✦", fontSize = 18.sp, color = EmeraldPrimary.copy(alpha = 0.35f))
                }
            }
        }

        AnimatedVisibility(
            visible = !introPhase,
            enter = fadeIn(tween(550)) + slideInVertically(tween(550)) { it / 4 }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(16.dp))

                // Warning banner if OS revoked Notification Access
                if (!permsHealthy) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFEBEE))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bank Monitor Paused", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFB71C1C))
                                Text("Re-enable Notification Access so your deposits are detected automatically.", fontSize = 11.sp, color = Color(0xFF7F0000))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("Fix", fontSize = 12.sp) }
                        }
                    }
                }

                // Today's Target Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (stats.isTodayCompleted) EmeraldPrimary else EmeraldDark
                    )
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = if (stats.isTodayCompleted) "TODAY'S TARGET SAVED ✓" else "TODAY'S DEPOSIT PENDING",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFF4C430)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("${user.currency} ${todayRequired.toInt()}", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        if (stats.penaltyAmount > 0) {
                            Text("Includes ${user.currency} ${stats.penaltyAmount.toInt()} withdrawal penalty", fontSize = 12.sp, color = Color(0xFFFFCDD2))
                        } else {
                            Text("Saved today: ${user.currency} ${stats.todaySavedAmount.toInt()} / ${todayRequired.toInt()}", fontSize = 13.sp, color = Color(0xFFA7F3D0))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Stats Row
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Total Saved", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("${user.currency} ${stats.totalSaved.toInt()}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                        }
                    }
                    Card(modifier = Modifier.weight(1f), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Current Streak", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("${stats.currentStreak} Days", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 365-Day Progress Card
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("365-Day Goal", fontWeight = FontWeight.SemiBold, color = EmeraldDark)
                            Text("${user.currency} ${yearlyGoal.toInt()}", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(progress = { yearlyProgress }, modifier = Modifier.fillMaxWidth().height(8.dp), color = EmeraldPrimary, trackColor = MintContainer)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("${(yearlyProgress * 100).toInt()}% completed • Strikes: ${stats.strikes}/3", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Monitored Account Card
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MintContainer.copy(alpha = 0.55f))) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Monitored Account", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${user.bankName} (•••• ${user.bankLast4})", fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(stats.lastEventText, fontSize = 12.sp, color = EmeraldDark)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Daily Motivational Quote Card
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("DAILY DISCIPLINE", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = GoldAccent)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("\"$todayQuote\"", fontSize = 13.sp, fontStyle = FontStyle.Italic, color = EmeraldDark, lineHeight = 18.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onCheckUpdate, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(46.dp)) { Text("Check Updates", fontSize = 13.sp) }
                    OutlinedButton(onClick = onLogout, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f).height(46.dp)) { Text("Sign Out", fontSize = 13.sp) }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Daily Savings v${BuildConfig.VERSION_NAME}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
