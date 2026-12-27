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
    var accountStatus by remember { mutableStateOf(UserPrefs.getStats(context).status) }
    var strikes by remember { mutableStateOf(UserPrefs.getStats(context).strikes) }
    var showAdminPanel by remember { mutableStateOf(false) }

    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0) }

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

    LaunchedEffect(isLoggedIn, allPermsGranted, accountStatus) {
        if (isLoggedIn && allPermsGranted && accountStatus != "BANNED") {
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
                        LinearProgressIndicator(progress = { downloadProgress / 100f }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Downloading... $downloadProgress%", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(enabled = !isDownloading, onClick = {
                    isDownloading = true
                    scope.launch {
                        val ok = AutoUpdater.downloadAndInstall(context, updateInfo!!.apkUrl) { downloadProgress = it }
                        isDownloading = false
                        if (!ok) Toast.makeText(context, "Download failed. Please try again.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text(if (isDownloading) "Downloading..." else "Update Now") }
            },
            dismissButton = {
                if (!isDownloading) TextButton(onClick = { updateInfo = null }) { Text("Later") }
            }
        )
    }

    when {
        !isLoggedIn -> AuthScreen(onSuccess = {
            isLoggedIn = true
            allPermsGranted = PermissionChecker.checkAll(context).allGranted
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
