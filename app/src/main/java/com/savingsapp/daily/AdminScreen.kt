package com.savingsapp.daily

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore

data class AdminUserRow(
    val id: String, val name: String, val phone: String, val email: String,
    val currency: String, val dailyTarget: Double, val bankName: String, val bankLast4: String,
    val totalSaved: Double, val currentStreak: Int, val todaySaved: Boolean,
    val penaltyAmount: Double, val strikes: Int, val status: String
)

@Composable
fun AdminScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }
    var users by remember { mutableStateOf<List<AdminUserRow>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var showSimDialog by remember { mutableStateOf(false) }
    var sampleSms by remember { mutableStateOf("Your Axis Bank A/c XX4375 credited with INR 150.00 via UPI. Avl Bal INR 5420.00") }
    var simResult by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val reg = db.collection("users").addSnapshotListener { snap, _ ->
            loading = false
            if (snap != null) {
                users = snap.documents.map { d ->
                    AdminUserRow(
                        d.id, d.getString("name") ?: "Unknown", d.getString("phone") ?: d.id,
                        d.getString("email") ?: "", d.getString("currency") ?: "INR",
                        d.getDouble("dailyTarget") ?: 20.0, d.getString("bankName") ?: "",
                        d.getString("bankLast4") ?: "", d.getDouble("totalSaved") ?: 0.0,
                        (d.getLong("currentStreak") ?: 0L).toInt(), d.getBoolean("todaySaved") ?: false,
                        d.getDouble("penaltyAmount") ?: 0.0, (d.getLong("strikes") ?: 0L).toInt(),
                        d.getString("status") ?: "ACTIVE"
                    )
                }.sortedByDescending { it.totalSaved }
            }
        }
        onDispose { reg.remove() }
    }

    if (showSimDialog) {
        AlertDialog(
            onDismissRequest = { showSimDialog = false; simResult = "" },
            title = { Text("Simulate Bank SMS", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(value = sampleSms, onValueChange = { sampleSms = it }, label = { Text("Paste Bank SMS") }, modifier = Modifier.fillMaxWidth())
                    if (simResult.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(simResult, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
                    }
                }
            },
            confirmButton = { Button(onClick = { simResult = BankNotificationListener.parseAndApply(context, sampleSms, isTest = true) }) { Text("Run Parser") } },
            dismissButton = { TextButton(onClick = { showSimDialog = false; simResult = "" }) { Text("Close") } }
        )
    }

    val filtered = users.filter { u ->
        val q = searchQuery.isBlank() || u.name.contains(searchQuery, true) || u.phone.contains(searchQuery, true) || u.email.contains(searchQuery, true)
        val f = when (selectedFilter) {
            "Saved Today" -> u.todaySaved && u.status != "BANNED"
            "Pending" -> !u.todaySaved && u.status != "BANNED"
            "Banned" -> u.status == "BANNED"
            else -> true
        }
        q && f
    }
    val savedCount = users.count { it.todaySaved && it.status != "BANNED" }
    val bannedCount = users.count { it.status == "BANNED" }
    val totals = users.groupBy { it.currency }.map { (c, l) -> "$c ${l.sumOf { it.totalSaved }.toInt()}" }.joinToString(" • ").ifEmpty { "0" }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Admin Command Center", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                Text("Live Community Monitor", fontSize = 12.sp, color = EmeraldPrimary)
            }
            OutlinedButton(onClick = onBack, shape = RoundedCornerShape(10.dp)) { Text("Close", fontSize = 12.sp) }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = EmeraldDark)) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("TOTAL COMMUNITY SAVINGS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF4C430))
                Text(totals, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Spacer(modifier = Modifier.height(6.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Users: ${users.size}", fontSize = 12.sp, color = Color(0xFFA7F3D0))
                    Text("Saved Today: $savedCount", fontSize = 12.sp, color = Color(0xFFA7F3D0))
                    Text("Banned: $bannedCount", fontSize = 12.sp, color = Color(0xFFFFCDD2))
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = {
                    val emails = users.filter { it.status != "BANNED" && it.email.contains("@") }.map { it.email }.distinct().toTypedArray()
                    if (emails.isEmpty()) Toast.makeText(context, "No active emails.", Toast.LENGTH_SHORT).show()
                    else {
                        val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
                            putExtra(Intent.EXTRA_BCC, emails)
                            putExtra(Intent.EXTRA_SUBJECT, "Keep Your Daily Savings Streak Alive!")
                            putExtra(Intent.EXTRA_TEXT, "Small daily deposits build massive wealth. Complete today's deposit and protect your streak!")
                        }
                        try { context.startActivity(i) } catch (_: Exception) {}
                    }
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(6.dp),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text("Bulk Email", fontSize = 11.sp) }
            OutlinedButton(onClick = { showSimDialog = true }, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(6.dp), modifier = Modifier.weight(1f).height(38.dp)) { Text("Test SMS", fontSize = 11.sp) }
            OutlinedButton(
                onClick = {
                    val me = UserPrefs.getUser(context).phone
                    val clean = SavingsStats(0.0, 0.0, false, 0, 0.0, 0, "ACTIVE", "Ready for your first deposit")
                    UserPrefs.saveStats(context, clean)
                    if (me.isNotEmpty()) {
                        db.collection("users").document(me).update(
                            mapOf(
                                "totalSaved" to 0.0, "currentStreak" to 0, "todaySaved" to false,
                                "penaltyAmount" to 0.0, "strikes" to 0, "status" to "ACTIVE",
                                "lastEventText" to "Ready for your first deposit"
                            )
                        )
                    }
                    Toast.makeText(context, "Stats and penalty reset to 0!", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(4.dp),
                modifier = Modifier.weight(1f).height(38.dp)
            ) { Text("Reset Me", fontSize = 11.sp) }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, placeholder = { Text("Search name, phone, email...", fontSize = 13.sp) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("All", "Saved Today", "Pending", "Banned")) { f ->
                FilterChip(selected = selectedFilter == f, onClick = { selectedFilter = f }, label = { Text(f, fontSize = 12.sp) })
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = EmeraldPrimary) }
        } else if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No users found.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                items(filtered, key = { it.id }) { u ->
                    AdminUserCard(
                        user = u,
                        onWhatsApp = {
                            val msg = "Hi ${u.name}! Total saved: ${u.currency} ${u.totalSaved.toInt()} (${u.currentStreak}-day streak). Keep going strong!"
                            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${u.phone}?text=${Uri.encode(msg)}"))) } catch (_: Exception) {}
                        },
                        onEmail = {
                            val i = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${u.email}")).apply {
                                putExtra(Intent.EXTRA_SUBJECT, "Daily Savings Motivation - ${u.name}")
                                putExtra(Intent.EXTRA_TEXT, "Hi ${u.name},\n\nYou've saved ${u.currency} ${u.totalSaved.toInt()} (${u.currentStreak}-day streak). Keep it up!")
                            }
                            try { context.startActivity(i) } catch (_: Exception) {}
                        },
                        onToggleBan = {
                            val next = if (u.status == "BANNED") "ACTIVE" else "BANNED"
                            val map = if (next == "ACTIVE") mapOf("status" to "ACTIVE", "strikes" to 0) else mapOf("status" to "BANNED")
                            db.collection("users").document(u.id).update(map).addOnSuccessListener {
                                Toast.makeText(context, "${u.name}: $next", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminUserCard(user: AdminUserRow, onWhatsApp: () -> Unit, onEmail: () -> Unit, onToggleBan: () -> Unit) {
    val banned = user.status == "BANNED"
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = if (banned) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(user.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = EmeraldDark)
                    Text("+${user.phone} • ${user.email}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = if (banned) "BANNED" else if (user.todaySaved) "✓ SAVED" else "PENDING",
                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    color = if (banned) Color(0xFFB71C1C) else if (user.todaySaved) EmeraldPrimary else Color(0xFFD84315)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Saved: ${user.currency} ${user.totalSaved.toInt()}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldPrimary)
                Text("Streak: ${user.currentStreak}d", fontSize = 12.sp)
                Text("Strikes: ${user.strikes}/3", fontSize = 12.sp, color = if (user.strikes > 0) Color(0xFFB71C1C) else EmeraldDark)
            }
            Text("Target: ${user.currency} ${user.dailyTarget.toInt()}/day • ${user.bankName} (•••• ${user.bankLast4})", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onWhatsApp, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(4.dp), modifier = Modifier.weight(1f).height(34.dp)) { Text("WhatsApp", fontSize = 11.sp) }
                OutlinedButton(onClick = onEmail, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(4.dp), modifier = Modifier.weight(1f).height(34.dp)) { Text("Email", fontSize = 11.sp) }
                OutlinedButton(onClick = onToggleBan, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = if (banned) EmeraldPrimary else Color(0xFFB71C1C)), contentPadding = PaddingValues(4.dp), modifier = Modifier.weight(0.9f).height(34.dp)) { Text(if (banned) "Unban" else "Ban", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
