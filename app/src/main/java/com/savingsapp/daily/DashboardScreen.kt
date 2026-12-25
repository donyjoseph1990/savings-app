package com.savingsapp.daily

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(onLogout: () -> Unit, onCheckUpdate: () -> Unit) {
    val context = LocalContext.current
    val user = remember { UserPrefs.getUser(context) }
    var stats by remember { mutableStateOf(UserPrefs.getStats(context)) }
    var introPhase by remember { mutableStateOf(true) }

    // Welcome Logo Animation -> smoothly moves up to Dashboard header
    LaunchedEffect(Unit) {
        delay(1600)
        introPhase = false
    }

    // Live UI refresh whenever BankNotificationListener detects a transaction
    DisposableEffect(Unit) {
        val prefs = context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            stats = UserPrefs.getStats(context)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val topSpacer by animateDpAsState(
        targetValue = if (introPhase) 210.dp else 10.dp,
        animationSpec = tween(750, easing = FastOutSlowInEasing),
        label = "topSpacer"
    )
    val logoSize by animateDpAsState(
        targetValue = if (introPhase) 96.dp else 52.dp,
        animationSpec = tween(750, easing = FastOutSlowInEasing),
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

        // Animated Logo & Welcome Header
        if (introPhase) {
            AnimatedVaultLogo(size = logoSize)
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Welcome, ${user.name}!",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = EmeraldDark
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Building wealth, one day at a time",
                fontSize = 14.sp,
                color = EmeraldPrimary
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVaultLogo(size = logoSize)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Welcome, ${user.name}",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark
                    )
                    Text(
                        text = "● Bank Monitor Active",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = EmeraldPrimary
                    )
                }
            }
        }

        // Dashboard Content fades & slides in smoothly after welcome animation
        AnimatedVisibility(
            visible = !introPhase,
            enter = fadeIn(tween(600)) + slideInVertically(tween(600)) { it / 4 }
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(18.dp))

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
                        Text(
                            text = "${user.currency} ${todayRequired.toInt()}",
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        if (stats.penaltyAmount > 0) {
                            Text(
                                text = "Includes ${user.currency} ${stats.penaltyAmount.toInt()} withdrawal penalty",
                                fontSize = 12.sp,
                                color = Color(0xFFFFCDD2)
                            )
                        } else {
                            Text(
                                text = "Saved today: ${user.currency} ${stats.todaySavedAmount.toInt()} / ${todayRequired.toInt()}",
                                fontSize = 13.sp,
                                color = Color(0xFFA7F3D0)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Total Saved & Streak Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Total Saved", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${user.currency} ${stats.totalSaved.toInt()}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldDark
                            )
                        }
                    }
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Current Streak", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${stats.currentStreak} Days",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = EmeraldPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // 365-Day Progress Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("365-Day Goal", fontWeight = FontWeight.SemiBold, color = EmeraldDark)
                            Text("${user.currency} ${yearlyGoal.toInt()}", fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { yearlyProgress },
                            modifier = Modifier.fillMaxWidth().height(8.dp),
                            color = EmeraldPrimary,
                            trackColor = MintContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${(yearlyProgress * 100).toInt()}% completed • Strikes: ${stats.strikes}/3",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bank Monitor Live Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MintContainer.copy(alpha = 0.55f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Monitored Account", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("${user.bankName} (•••• ${user.bankLast4})", fontWeight = FontWeight.Bold, color = EmeraldDark)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stats.lastEventText,
                            fontSize = 12.sp,
                            color = EmeraldDark
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onCheckUpdate,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) { Text("Check Updates", fontSize = 13.sp) }

                    OutlinedButton(
                        onClick = onLogout,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) { Text("Sign Out", fontSize = 13.sp) }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
