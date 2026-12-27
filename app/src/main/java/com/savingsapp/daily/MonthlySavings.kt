package com.savingsapp.daily

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

data class MonthlyState(
    val enabled: Boolean,
    val monthlyTarget: Double,
    val salaryDay: Int,
    val totalMonthlySaved: Double,
    val completedMonths: Set<String> // format: "2026-01"
)

object MonthlyPrefs {
    private const val PREF = "daily_savings_monthly_prefs"

    fun currentYear(): Int = Calendar.getInstance().get(Calendar.YEAR)
    fun currentMonthIndex(): Int = Calendar.getInstance().get(Calendar.MONTH) // 0..11
    fun monthKey(year: Int, monthIndex: Int): String = String.format(Locale.US, "%04d-%02d", year, monthIndex + 1)

    fun load(context: Context): MonthlyState {
        val p = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        return MonthlyState(
            enabled = p.getBoolean("m_enabled", false),
            monthlyTarget = p.getFloat("m_target", 2000f).toDouble(),
            salaryDay = p.getInt("m_salary_day", 5),
            totalMonthlySaved = p.getFloat("m_total_saved", 0f).toDouble(),
            completedMonths = p.getStringSet("m_completed_months", emptySet()) ?: emptySet()
        )
    }

    fun saveConfig(context: Context, target: Double, salaryDay: Int) {
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putBoolean("m_enabled", true)
            .putFloat("m_target", target.toFloat())
            .putInt("m_salary_day", salaryDay)
            .apply()
    }

    fun markCurrentMonthPaid(context: Context, userPhone: String): MonthlyState {
        val state = load(context)
        val key = monthKey(currentYear(), currentMonthIndex())
        if (key in state.completedMonths) return state

        val updatedMonths = state.completedMonths.toMutableSet().apply { add(key) }
        val newTotal = state.totalMonthlySaved + state.monthlyTarget

        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putStringSet("m_completed_months", updatedMonths)
            .putFloat("m_total_saved", newTotal.toFloat())
            .apply()

        if (userPhone.isNotEmpty()) {
            FirebaseFirestore.getInstance().collection("users").document(userPhone)
                .update(
                    mapOf(
                        "monthlyTarget" to state.monthlyTarget,
                        "monthlySavedTotal" to newTotal,
                        "monthlyCompletedCount" to updatedMonths.size
                    )
                )
        }
        return load(context)
    }
}

private fun fmtNum(amount: Double): String =
    NumberFormat.getIntegerInstance(Locale("en", "IN")).format(amount.toInt())

@Composable
fun MonthlySavingsSection(user: UserProfile, dailyTotalSaved: Double) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(MonthlyPrefs.load(context)) }
    var showSetupDialog by remember { mutableStateOf(false) }
    var targetInput by remember { mutableStateOf(state.monthlyTarget.toInt().toString()) }
    var salaryDayInput by remember { mutableStateOf(state.salaryDay.toString()) }

    val year = remember { MonthlyPrefs.currentYear() }
    val curMonthIdx = remember { MonthlyPrefs.currentMonthIndex() }
    val curKey = remember { MonthlyPrefs.monthKey(year, curMonthIdx) }
    val isThisMonthDone = curKey in state.completedMonths
    val monthNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    if (showSetupDialog) {
        AlertDialog(
            onDismissRequest = { showSetupDialog = false },
            title = { Text("Configure Monthly Plan", fontWeight = FontWeight.Bold, color = EmeraldDark) },
            text = {
                Column {
                    Text("Set a fixed monthly savings goal alongside your daily habit.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = targetInput,
                        onValueChange = { if (it.length <= 7) targetInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Monthly Target (${user.currency})") },
                        placeholder = { Text("e.g. 2000, 5000") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = salaryDayInput,
                        onValueChange = { if (it.length <= 2) salaryDayInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Preferred Deposit Day (1 - 28)") },
                        placeholder = { Text("e.g. 5") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = targetInput.toDoubleOrNull() ?: 0.0
                    val day = (salaryDayInput.toIntOrNull() ?: 5).coerceIn(1, 28)
                    if (amt < 100.0) {
                        Toast.makeText(context, "Minimum monthly target is ${user.currency} 100.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    MonthlyPrefs.saveConfig(context, amt, day)
                    state = MonthlyPrefs.load(context)
                    if (user.phone.isNotEmpty()) {
                        FirebaseFirestore.getInstance().collection("users").document(user.phone)
                            .update(mapOf("monthlyTarget" to amt, "monthlySalaryDay" to day))
                    }
                    showSetupDialog = false
                    Toast.makeText(context, "Monthly plan saved!", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showSetupDialog = false }) { Text("Cancel") } }
        )
    }

    if (!state.enabled) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Column(modifier = Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Start Monthly Savings", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Lock away a fixed lump sum every month on payday and track all 12 months of $year.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { showSetupDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text("Set Up Monthly Goal", fontWeight = FontWeight.SemiBold) }
            }
        }
        return
    }

    // Monthly Hero Card
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    if (isThisMonthDone) listOf(Color(0xFF0B6E4F), Color(0xFF064E3B))
                    else listOf(Color(0xFF063829), Color(0xFF0A5C43))
                )
            )
            .padding(22.dp)
    ) {
        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = if (isThisMonthDone) Color(0xFF34D399).copy(alpha = 0.25f) else Color(0xFFF4C430).copy(alpha = 0.22f)) {
                    Text(
                        text = if (isThisMonthDone) "✓ ${monthNames[curMonthIdx].uppercase()} SAVED" else "${monthNames[curMonthIdx].uppercase()} TARGET",
                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                        color = if (isThisMonthDone) Color(0xFFA7F3D0) else Color(0xFFF4C430),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Text("Due: Day ${state.salaryDay}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFA7F3D0))
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("${user.currency} ${fmtNum(state.monthlyTarget)}", fontSize = 38.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Spacer(modifier = Modifier.height(4.dp))
            if (isThisMonthDone) {
                Text("Awesome! Your ${monthNames[curMonthIdx]} deposit is locked in.", fontSize = 12.sp, color = Color(0xFFA7F3D0))
            } else {
                Text("Deposit your monthly target and confirm below.", fontSize = 12.sp, color = Color(0xFFD1FAE5))
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        state = MonthlyPrefs.markCurrentMonthPaid(context, user.phone)
                        Toast.makeText(context, "${monthNames[curMonthIdx]} savings recorded!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF4C430), contentColor = EmeraldDark),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) { Text("Mark ${monthNames[curMonthIdx]} as Saved", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // Combined Total Wealth Card (Daily + Monthly)
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Total Combined Wealth", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(4.dp))
                Text("${user.currency} ${fmtNum(dailyTotalSaved + state.totalMonthlySaved)}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = EmeraldPrimary)
                Text("Daily + Monthly savings", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = {
                targetInput = state.monthlyTarget.toInt().toString()
                salaryDayInput = state.salaryDay.toString()
                showSetupDialog = true
            }) { Text("Edit Plan", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary) }
        }
    }

    Spacer(modifier = Modifier.height(14.dp))

    // 12-Month Visual Grid
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        Column(modifier = Modifier.padding(18.dp)) {
            val doneThisYear = (0..11).count { MonthlyPrefs.monthKey(year, it) in state.completedMonths }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("$year Monthly Tracker", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                Text("$doneThisYear / 12 Months", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = EmeraldPrimary)
            }
            Spacer(modifier = Modifier.height(12.dp))
            for (row in 0..2) {
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0..3) {
                        val idx = row * 4 + col
                        val key = MonthlyPrefs.monthKey(year, idx)
                        val done = key in state.completedMonths
                        val isCurrent = idx == curMonthIdx
                        Surface(
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = when {
                                done -> EmeraldPrimary
                                isCurrent -> Color(0xFFFFF3CD)
                                else -> MintContainer.copy(alpha = 0.45f)
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (done) "${monthNames[idx]} ✓" else monthNames[idx],
                                    fontSize = 12.sp,
                                    fontWeight = if (done || isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (done) Color.White else EmeraldDark
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Yearly Monthly-Plan Goal: ${user.currency} ${fmtNum(state.monthlyTarget * 12)}",
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
