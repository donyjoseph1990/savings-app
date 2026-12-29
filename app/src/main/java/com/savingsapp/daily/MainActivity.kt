package com.savingsapp.daily

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NagScheduler.createChannels(this)
        setContent {
            DailySavingsTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    AppRoot()
                }
            }
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoggedIn by remember { mutableStateOf(UserPrefs.isLoggedIn(context)) }
    var allPermsGranted by remember { mutableStateOf(PermissionChecker.checkAll(context).allGranted) }
    var startDateSelected by remember { mutableStateOf(StartDatePrefs.isSelected(context)) }
    var accountStatus by remember { mutableStateOf(UserPrefs.getStats(context).status) }
    var strikes by remember { mutableStateOf(UserPrefs.getStats(context).strikes) }
    var showAdminPanel by remember { mutableStateOf(false) }

    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf(UpdateState()) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) { updateInfo = AutoUpdater.checkForUpdate() }

    // Real-time Firestore listener: syncs Ban status + restores cloud stats on reinstall/new device
    DisposableEffect(isLoggedIn) {
        val phone = if (isLoggedIn) UserPrefs.getUser(context).phone else ""
        val reg = if (phone.isNotEmpty()) {
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(phone)
                .addSnapshotListener { snap, _ ->
                    if (snap != null && snap.exists()) {
                        val remoteStatus = snap.getString("status") ?: "ACTIVE"
                        val remoteStrikes = (snap.getLong("strikes") ?: 0L).toInt()
                        val remoteTotal = snap.getDouble("totalSaved") ?: 0.0
                        val remoteStreak = (snap.getLong("currentStreak") ?: 0L).toInt()
                        val remotePenalty = snap.getDouble("penaltyAmount") ?: 0.0
                        val remoteTodaySaved = snap.getBoolean("todaySaved") ?: false

                        accountStatus = remoteStatus
                        strikes = remoteStrikes

                        val local = UserPrefs.getStats(context)
                        val restoredTotal = maxOf(local.totalSaved, remoteTotal)
                        val restoredStreak = maxOf(local.currentStreak, remoteStreak)
                        val restoredTodayDone = local.isTodayCompleted || remoteTodaySaved

                        if (local.status != remoteStatus || local.strikes != remoteStrikes ||
                            restoredTotal != local.totalSaved || restoredStreak != local.currentStreak ||
                            remotePenalty != local.penaltyAmount
                        ) {
                            UserPrefs.saveStats(
                                context,
                                local.copy(
                                    totalSaved = restoredTotal,
                                    currentStreak = restoredStreak,
                                    isTodayCompleted = restoredTodayDone,
                                    penaltyAmount = remotePenalty,
                                    strikes = remoteStrikes,
                                    status = remoteStatus
                                ),
                                markTodayDate = restoredTodayDone
                            )
                        }
                        if (remoteStatus == "BANNED") {
                            NagScheduler.cancelNagging(context)
                        }
                    }
                }
        } else null
        onDispose { reg?.remove() }
    }

    LaunchedEffect(isLoggedIn, allPermsGranted, startDateSelected, accountStatus) {
        if (isLoggedIn if (isLoggedIn && allPermsGranted && accountStatus != "BANNED")if (isLoggedIn && allPermsGranted && accountStatus != "BANNED") allPermsGranted if (isLoggedIn && allPermsGranted && accountStatus != "BANNED")if (isLoggedIn && allPermsGranted && accountStatus != "BANNED") startDateSelected if (isLoggedIn && allPermsGranted && accountStatus != "BANNED")if (isLoggedIn && allPermsGranted && accountStatus != "BANNED") accountStatus != "BANNED") {
            NagScheduler.scheduleNext(context)
        }
    }

    if (updateInfo != null) {
        AlertDialog(
            onDismissRequest = { if (!isDownloading) updateInfo = null },
            title = { Text("New Update Available (${updateInfo!!.versionName})") },
            text = {
                Column {
                    Text("Update now to get the latest improvements and features.")
                    if (isDownloading) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { updateState.progress / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(updateState.statusText, fontSize = 12.sp)
                    }
                    if (updateError != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(updateError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDownloading,
                    onClick = {
                        updateError = null
                        isDownloading = true
                        updateState = UpdateState(0, "Starting download...")
                        downloadJob = scope.launch {
                            val err = AutoUpdater.downloadAndInstallWithState(context, updateInfo!!.apkUrl) {
                                updateState = it
                            }
                            isDownloading = false
                            if (err != null) updateError = err
                        }
                    }
                ) {
                    Text(if (isDownloading) "Downloading..." else "Update Now")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        AutoUpdater.openInBrowser(context, updateInfo!!.apkUrl)
                    }) {
                        Text("Browser")
                    }
                    TextButton(onClick = {
                        if (isDownloading) {
                            downloadJob?.cancel()
                            AutoUpdater.cancelActive(context)
                            isDownloading = false
                            updateError = "Cancelled. Retry or tap Browser."
                        } else {
                            updateInfo = null
                        }
                    }) {
                        Text(if (isDownloading) "Cancel" else "Later")
                    }
                }
            }
        )
    }

    when {
        !isLoggedIn -> AuthScreen(onSuccess = {
            isLoggedIn = true
            allPermsGranted = PermissionChecker.checkAll(context).allGranted
            startDateSelected = StartDatePrefs.isSelected(context)
            accountStatus = UserPrefs.getStats(context).status
        })
        showAdminPanel -> AdminScreen(onBack = { showAdminPanel = false })
        accountStatus == "BANNED" -> BannedScreen(
            userName = UserPrefs.getUser(context).name,
            strikes = strikes,
            onSignOut = {
                NagScheduler.cancelNagging(context)
                UserPrefs.logout(context)
                isLoggedIn = false
            }
        )
        !allPermsGranted -> PermissionsScreen(onAllGranted = { allPermsGranted = true })
        !startDateSelected -> StartDateScreen(onDateSelected = { startDateSelected = true })
        else -> DashboardScreen(
            onLogout = {
                NagScheduler.cancelNagging(context)
                UserPrefs.logout(context)
                isLoggedIn = false
            },
            onCheckUpdate = {
                scope.launch {
                    val info = AutoUpdater.checkForUpdate()
                    if (info != null) updateInfo = info
                    else Toast.makeText(context, "You are on the latest version (v${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenAdmin = { showAdminPanel = true }
        )
    }
}
