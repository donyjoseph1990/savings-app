package com.savingsapp.daily

import android.app.DatePickerDialog
import android.content.Context
import android.content.SharedPreferences
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private fun daysUntilStartDate(dateKey: String): Int {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val targetDate = sdf.parse(dateKey) ?: return 0
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetCal = Calendar.getInstance().apply {
            time = targetDate
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMs = targetCal.timeInMillis - todayCal.timeInMillis
        if (diffMs <= 0L) 0 else ((diffMs + 43_200_000L) / 86_400_000L).toInt()
    } catch (_: Exception) {
        0
    }
}

@Composable
fun StartDateDashboardCard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var startDateKey by remember { mutableStateOf(StartDatePrefs.getStartDate(context)) }
    var todayKey by remember { mutableStateOf(UserPrefs.todayKey()) }
    var showChangeDialog by remember { mutableStateOf(false) }
    var selectedDate by remember { mutableStateOf("") }

    DisposableEffect(lifecycleOwner) {
        val prefs = context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE)
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == "start_date") {
                startDateKey = StartDatePrefs.getStartDate(context)
                todayKey = UserPrefs.todayKey()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(prefListener)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                startDateKey = StartDatePrefs.getStartDate(context)
                todayKey = UserPrefs.todayKey()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val currentKey = startDateKey ?: return
    val hasStarted = todayKey >= currentKey
    val daysLeft = remember(currentKey, todayKey) { daysUntilStartDate(currentKey) }
    val displayText = remember(currentKey) { StartDatePrefs.formatDisplay(currentKey) }

    if (showChangeDialog && !hasStarted) {
        val tomorrowKey = remember(todayKey) { StartDatePrefs.offsetDateKey(1) }
        val nextFirstKey = remember(todayKey) { StartDatePrefs.nextMonthFirstKey() }
        val isCustom = selectedDate != nextFirstKey && selectedDate != tomorrowKey && selectedDate != todayKey

        fun openCustomPicker() {
            val cal = Calendar.getInstance()
            val parts = selectedDate.split("-")
            if (parts.size == 3) {
                val y = parts[0].toIntOrNull()
                val m = parts[1].toIntOrNull()
                val d = parts[2].toIntOrNull()
                if (y != null && m != null && d != null) {
                    cal.set(y, m - 1, d)
                }
            }
            val picker = DatePickerDialog(
                context,
                { _, year, month, dayOfMonth ->
                    selectedDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            )
            val minCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            picker.datePicker.minDate = minCal.timeInMillis
            picker.show()
        }

        AlertDialog(
            onDismissRequest = { showChangeDialog = false },
            title = {
                Text("Change Start Date", fontWeight = FontWeight.Bold, color = EmeraldDark)
            },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = "You can update your start date before it begins. Reminders stay paused until 9:00 AM on your chosen date.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    ChangeDateOptionRow(
                        title = "Start on ${StartDatePrefs.formatDisplay(nextFirstKey)}",
                        subtitle = "1st of next month",
                        selected = selectedDate == nextFirstKey,
                        onClick = { selectedDate = nextFirstKey }
                    )
                    if (tomorrowKey != nextFirstKey) {
                        ChangeDateOptionRow(
                            title = "Start Tomorrow",
                            subtitle = StartDatePrefs.formatDisplay(tomorrowKey),
                            selected = selectedDate == tomorrowKey,
                            onClick = { selectedDate = tomorrowKey }
                        )
                    }
                    ChangeDateOptionRow(
                        title = "Start Today",
                        subtitle = StartDatePrefs.formatDisplay(todayKey),
                        selected = selectedDate == todayKey,
                        onClick = { selectedDate = todayKey }
                    )
                    ChangeDateOptionRow(
                        title = if (isCustom) "Custom: ${StartDatePrefs.formatDisplay(selectedDate)}" else "Pick Another Date",
                        subtitle = "Tap to open calendar",
                        selected = isCustom,
                        onClick = { openCustomPicker() }
                    )

                    if (selectedDate == todayKey) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFF3CD)
                        ) {
                            Text(
                                text = "Starting today locks this date immediately and reminders begin in 30 min.",
                                fontSize = 11.sp,
                                color = Color(0xFF7A5200),
                                lineHeight = 15.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedDate.isNotBlank() && selectedDate != currentKey,
                    onClick = {
                        val liveToday = UserPrefs.todayKey()
                        if (liveToday >= currentKey) {
                            todayKey = liveToday
                            showChangeDialog = false
                            Toast.makeText(
                                context,
                                "Your start date has already begun and cannot be changed.",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        StartDatePrefs.saveStartDate(context, selectedDate)
                        startDateKey = selectedDate
                        todayKey = liveToday

                        val phone = UserPrefs.getUser(context).phone
                        if (phone.isNotEmpty()) {
                            FirebaseFirestore.getInstance()
                                .collection("users")
                                .document(phone)
                                .set(mapOf("startDate" to selectedDate), SetOptions.merge())
                        }

                        NagScheduler.scheduleNext(context)
                        showChangeDialog = false
                        val msg = if (selectedDate == liveToday) {
                            "Savings started today! Reminders begin in 30 min."
                        } else {
                            "Updated! Reminders start on ${StartDatePrefs.formatDisplay(selectedDate)} at 9 AM."
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                ) {
                    Text("Save Date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (!hasStarted) {
        val countdownLabel = when (daysLeft) {
            1 -> "Starts tomorrow at 9:00 AM"
            else -> "Starts in $daysLeft days (9:00 AM)"
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            shape = RoundedCornerShape(18.dp),
            color = MintContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Starts on $displayText",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = EmeraldDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$countdownLabel • Reminders paused",
                        fontSize = 11.sp,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        selectedDate = currentKey
                        showChangeDialog = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Change", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = EmeraldPrimary)
                }
            }
        }
    } else {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Start Date",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Started on $displayText",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = EmeraldDark
                )
            }
        }
    }
}

@Composable
private fun ChangeDateOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) EmeraldPrimary else Color(0xFFD5E3DC)
        ),
        color = if (selected) MintContainer.copy(alpha = 0.75f) else MaterialTheme.colorScheme.surface
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
                Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
