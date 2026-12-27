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
    val id: String,
    val name: String,
    val phone: String,
    val email: String,
    val currency: String,
    val dailyTarget: Double,
    val bankName: String,
    val bankLast4: String,
    val totalSaved: Double,
    val currentStreak: Int,
    val todaySaved: Boolean,
    val penaltyAmount: Double,
    val strikes: Int,
    val status: String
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
        val reg = db.collection("users").addSnapshotListener { snapshot, _ ->
            loading = false
            if (snapshot != null) {
                users = snapshot.documents.map { doc ->
                    AdminUserRow(
                        id = doc.id,
                        name = doc.getString("name") ?: "Unknown",
                        phone = doc.getString("phone") ?: doc.id,
                        email = doc.getString("email") ?: "",
                        currency = doc.getString("currency") ?: "INR",
                        dailyTarget = doc.getDouble("dailyTarget") ?: 20.0,
                        bankName = doc.getString("bankName") ?: "",
                        bankLast4 = doc.getString("bankLast4") ?: "",
                        totalSaved = doc.getDouble("totalSaved") ?: 0.0,
                        currentStreak = (doc.getLong("currentStreak") ?: 0L).toInt(),
                        todaySaved = doc.getBoolean("todaySaved") ?: false,
                        penaltyAmount = doc.getDouble("penaltyAmount") ?: 0.0,
                        strikes = (doc.getLong("strikes") ?: 0L).toInt(),
                        status = doc.getString("status") ?: "ACTIVE"
                    )
                }.sortedByDescending { it.totalSaved }
            }
        }
        onDispose { reg.remove() }
    }

    val filteredUsers = users.filter { u ->
        val matchesQuery = searchQuery.isBlank() ||
            u.name.contains(searchQuery, ignoreCase = true) ||
            u.phone.contains(searchQuery, ignoreCase = true) ||
            u.email.contains(searchQuery, ignoreCase = true)
        val matchesFilter = when (selectedFilter) {
            "Saved Today" -> u.todaySaved && u.status != "BANNED"
            "Pending" -> !u.todaySaved && u.status != "BANNED"
            "Banned" -> u.status == "BANNED"
            else -> true
        }
        matchesQuery && matchesFilter
    }

    val savedTodayCount = users.count { it.todaySaved && it.status != "BANNED" }
    val bannedCount = users.count { it.status == "BANNED" }
    val totalsByCurrency = users.groupBy { it.currency }
        .map { (cur, list) -> "$cur ${list.sumOf { it.totalSaved }.toInt()}" }
        .joinToString("  •  ")
        .ifEmpty { "0" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Admin Command Center", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                Text("Live Community Savings Monitor", fontSize = 12.sp, color = EmeraldPrimary)
            }
            OutlinedButton(
                onClick = onBack,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text("Close", fontSize = 13.sp)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = EmeraldDark)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("TOTAL COMMUNITY SAVINGS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF4C430))
                Spacer(modifier = Modifier.height(4.dp))
                Text(totalsByCurrency, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Users: ${users.size}", fontSize = 12.sp, color = Color(0xFFA7F3D0))
                    Text("Saved Today: $savedTodayCount", fontSize = 12.sp, color = Color(0xFFA7F3D0))
                    Text("Banned: $bannedCount", fontSize = 12.sp, color = Color(0xFFFFCDD2))
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Bulk Motivation Email Button
        Button(
            onClick = {
                val allEmails = users.filter { it.status != "BANNED" && it.email.contains("@") }
                    .map { it.email }.distinct().toTypedArray()
                if (allEmails.isEmpty()) {
                    Toast.makeText(context, "No active user emails found.", Toast.LENGTH_SHORT).show()
                } else {
                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                        data = Uri.parse("mailto:")
                        putExtra(Intent.EXTRA_BCC, allEmails)
                        putExtra(Intent.EXTRA_SUBJECT, "Keep Your Daily Savings Streak Alive!")
                        putExtra(Intent.EXTRA_TEXT, "Hello Savers!\n\nSmall daily deposits build massive wealth over 365 days. Make sure you complete today's deposit and protect your streak!\n\n- Daily Savings Community")
                    }
                    try { context.startActivity(intent) } catch (_: Exception) {
                        Toast.makeText(context, "No email app found.", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(42.dp) }
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { showSimDialog = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).height(38.dp)) { Text("Test Bank SMS", fontSize = 12.sp) }
            OutlinedButton(onClick = { NagScheduler.showNagNotification(context); Toast.makeText(context, "Nag alert sent!", Toast.LENGTH_SHORT).show() }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).height(38.dp)) { Text("Test Nag Alert", fontSize = 12.sp) }
        }
        if (showSimDialog) {
            AlertDialog(
                onDismissRequest = { showSimDialog = false; simResult = "" },
                title = { Text("Simulate Bank Notification", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        OutlinedTextField(value = sampleSms, onValueChange = { sampleSms = it }, label = { Text("Paste any Bank SMS") }, modifier = Modifier.fillMaxWidth())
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
        if (false) { Button(onClick = {})
        ) {
            Text("Bulk Motivation Email", fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Search Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search name, phone, or email...", fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Filter Chips
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf("All", "Saved Today", "Pending", "Banned")) { f ->
                FilterChip(
                    selected = selectedFilter == f,
                    onClick = { selectedFilter = f },
                    label = { Text(f, fontSize = 12.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = EmeraldPrimary)
            }
        } else if (filteredUsers.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No users match this filter.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                items(filteredUsers, key = { it.id }) { u ->
                    AdminUserCard(
                        user = u,
                        onWhatsApp = {
                            val msg = if (u.todaySaved) {
                                "Hi ${u.name}! Amazing discipline! You've saved ${u.currency} ${u.totalSaved.toInt()} so far with a ${u.currentStreak}-day streak. Keep going strong!"
                            } else {
                                "Hi ${u.name}! Quick reminder to deposit your ${u.currency} ${(u.dailyTarget + u.penaltyAmount).toInt()} today and protect your ${u.currentStreak}-day savings streak. You've got this!"
                            }
                            val url = "https://wa.me/${u.phone}?text=${Uri.encode(msg)}"
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Unable to open WhatsApp.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onEmail = {
                            val subject = "Daily Savings Motivation - Keep Going, ${u.name}!"
                            val body = "Hi ${u.name},\n\nYou have saved ${u.currency} ${u.totalSaved.toInt()} so far (Streak: ${u.currentStreak} days). Stay consistent and build your 365-day wealth!\n\n- Daily Savings Team"
                            val intent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:${u.email}")
                                putExtra(Intent.EXTRA_SUBJECT, subject)
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            try { context.startActivity(intent) } catch (_: Exception) {
                                Toast.makeText(context, "No email app found.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onToggleBan = {
                            val newStatus = if (u.status == "BANNED") "ACTIVE" else "BANNED"
                            val updates = if (newStatus == "ACTIVE") {
                                mapOf("status" to "ACTIVE", "strikes" to 0)
                            } else {
                                mapOf("status" to "BANNED")
                            }
                            db.collection("users").document(u.id).update(updates)
                                .addOnSuccessListener {
                                    Toast.makeText(context, "${u.name} is now $newStatus", Toast.LENGTH_SHORT).show()
                                }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminUserCard(
    user: AdminUserRow,
    onWhatsApp: () -> Unit,
    onEmail: () -> Unit,
    onToggleBan: () -> Unit
) {
    val isBanned = user.status == "BANNED"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isBanned) Color(0xFFFFEBEE) else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(user.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = EmeraldDark)
                    Text("+${user.phone}  •  ${user.email}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = if (isBanned) "BANNED" else if (user.todaySaved) "✓ SAVED" else "PENDING",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isBanned) Color(0xFFB71C1C) else if (user.todaySaved) EmeraldPrimary else Color(0xFFD84315)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Saved: ${user.currency} ${user.totalSaved.toInt()}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldPrimary)
                Text("Streak: ${user.currentStreak}d", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Strikes: ${user.strikes}/3", fontSize = 13.sp, color = if (user.strikes > 0) Color(0xFFB71C1C) else EmeraldDark)
            }

            Text(
                text = "Target: ${user.currency} ${user.dailyTarget.toInt()}/day  •  ${user.bankName} (•••• ${user.bankLast4})",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onWhatsApp,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) { Text("WhatsApp", fontSize = 12.sp) }

                OutlinedButton(
                    onClick = onEmail,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f).height(36.dp)
                ) { Text("Email", fontSize = 12.sp) }

                OutlinedButton(
                    onClick = onToggleBan,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isBanned) EmeraldPrimary else Color(0xFFB71C1C)
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.weight(0.9f).height(36.dp)
                ) { Text(if (isBanned) "Unban" else "Ban", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
