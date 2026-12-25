package com.savingsapp.daily

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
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
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) { updateInfo = AutoUpdater.checkForUpdate() }

    if (updateInfo != null) {
        AlertDialog(
            onDismissRequest = { if (!isDownloading) updateInfo = null },
            title = { Text("Puthiya Update Ready! (${updateInfo!!.versionName})") },
            text = {
                Column {
                    Text("Puthiya features kittan app ippol update cheyyuka.")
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
                        if (!ok) Toast.makeText(context, "Download failed.", Toast.LENGTH_SHORT).show()
                    }
                }) { Text(if (isDownloading) "Downloading..." else "Update Now") }
            },
            dismissButton = {
                if (!isDownloading) TextButton(onClick = { updateInfo = null }) { Text("Later") }
            }
        )
    }

    if (!isLoggedIn) {
        AuthScreen(onSuccess = { isLoggedIn = true })
    } else {
        Phase2HomeScreen(
            onLogout = { UserPrefs.logout(context); isLoggedIn = false },
            onCheckUpdate = {
                scope.launch {
                    val info = AutoUpdater.checkForUpdate()
                    if (info != null) updateInfo = info
                    else Toast.makeText(context, "Already latest version (v${BuildConfig.VERSION_NAME})", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
fun Phase2HomeScreen(onLogout: () -> Unit, onCheckUpdate: () -> Unit) {
    val context = LocalContext.current
    val user = remember { UserPrefs.getUser(context) }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Welcome, ${user.name}!", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(16.dp))
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Daily Target: ${user.currency} ${user.dailyTarget}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Bank: ${user.bankName} (•••• ${user.bankLast4})")
                Text("WhatsApp: ${user.phone}")
                Text("Email: ${user.email}")
                Spacer(modifier = Modifier.height(8.dp))
                Text("App Version: v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onCheckUpdate, modifier = Modifier.fillMaxWidth()) { Text("Check for Updates") }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth()) { Text("Logout") }
    }
}
