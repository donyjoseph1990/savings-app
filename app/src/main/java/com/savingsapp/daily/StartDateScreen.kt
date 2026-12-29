package com.savingsapp.daily

import android.app.DatePickerDialog
import android.content.Context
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object StartDatePrefs {
    private const val KEY_START_DATE = "start_date"

    fun getStartDate(context: Context): String? {
        val raw = context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_START_DATE, null)
        return raw?.takeIf { it.isNotBlank() }
    }

    fun isSelected(context: Context): Boolean = getStartDate(context) != null

    fun saveStartDate(context: Context, dateKey: String) {
        context.getSharedPreferences(UserPrefs.PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_START_DATE, dateKey)
            .apply()
    }

    fun hasStarted(context: Context): Boolean {
        val start = getStartDate(context) ?: return false
        return UserPrefs.todayKey() >= start
    }

    fun startMorning9AmMillis(dateKey: String): Long {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = try { sdf.parse(dateKey) } catch (_: Exception) { null }
            ?: return System.currentTimeMillis() + 30 * 60 * 1000L
        val cal = Calendar.getInstance().apply {
            time = parsed
            set(Calendar.HOUR_OF_DAY, 9)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return if (cal.timeInMillis <= System.currentTimeMillis()) {
            System.currentTimeMillis() + 30 * 60 * 1000L
        } else {
            cal.timeInMillis
        }
    }

    fun formatDisplay(dateKey: String): String {
        return try {
            val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val outFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
            val date = inFmt.parse(dateKey) ?: return dateKey
            outFmt.format(date)
        } catch (_: Exception) {
            dateKey
        }
    }

    fun displayDate(context: Context): String {
        val raw = getStartDate(context) ?: return "Not selected"
        return formatDisplay(raw)
    }

    fun offsetDateKey(days: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, days) }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun nextMonthFirstKey(): String {
        val cal = Calendar.getInstance().apply {
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
}

@Composable
fun StartDateScreen(onDateSelected: () -> Unit) {
    val context = LocalContext.current
    val todayKey = remember { UserPrefs.todayKey() }
    val tomorrowKey = remember { StartDatePrefs.offsetDateKey(1) }
    val nextFirstKey = remember { StartDatePrefs.nextMonthFirstKey() }

    var selectedDate by remember { mutableStateOf(nextFirstKey) }
    var isSaving by remember { mutableStateOf(false) }

    // Cancel any existing nagging immediately while user chooses a start date
    LaunchedEffect(Unit) {
        NagScheduler.cancelNagging(context)
        val phone = UserPrefs.getUser(context).phone
        if (phone.isNotEmpty()) {
            FirebaseFirestore.getInstance()
                .collection("users")
                .document(phone)
                .get()
                .addOnSuccessListener { snap ->
                    val remoteDate = snap.getString("startDate")
                    if (!isSaving && !StartDatePrefs.isSelected(context) && !remoteDate.isNullOrBlank()) {
                        StartDatePrefs.saveStartDate(context, remoteDate)
                        NagScheduler.scheduleNext(context)
                        onDateSelected()
                    }
                }
        }
    }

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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))
        AnimatedVaultLogo(size = 72.dp)
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Choose Your Start Date",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = EmeraldDark,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "You will receive ZERO reminders, warnings, or penalties until your selected date begins at 9:00 AM.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )
        Spacer(modifier = Modifier.height(22.dp))

        StartDateOptionCard(
            title = "Start on ${StartDatePrefs.formatDisplay(nextFirstKey)}",
            subtitle = "Fresh start on the 1st of next month",
            selected = selectedDate == nextFirstKey,
            onClick = { selectedDate = nextFirstKey }
        )
        StartDateOptionCard(
            title = "Start Tomorrow",
            subtitle = StartDatePrefs.formatDisplay(tomorrowKey),
            selected = selectedDate == tomorrowKey,
            onClick = { selectedDate = tomorrowKey }
        )
        StartDateOptionCard(
            title = "Start Today",
            subtitle = "${StartDatePrefs.formatDisplay(todayKey)} (reminders begin in 30 min)",
            selected = selectedDate == todayKey,
            onClick = { selectedDate = todayKey }
        )

        val isCustom = selectedDate != nextFirstKey && selectedDate != tomorrowKey && selectedDate != todayKey
        StartDateOptionCard(
            title = if (isCustom) "Custom: ${StartDatePrefs.formatDisplay(selectedDate)}" else "Pick Another Date",
            subtitle = "Tap to open calendar",
            selected = isCustom,
            onClick = { openCustomPicker() }
        )

        Spacer(modifier = Modifier.height(14.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = MintContainer.copy(alpha = 0.65f)
        ) {
            Text(
                text = if (selectedDate == todayKey) {
                    "Selected: Today. Savings tracking starts immediately."
                } else {
                    "Selected: ${StartDatePrefs.formatDisplay(selectedDate)}. The app will stay completely quiet until 9:00 AM on that day."
                },
                fontSize = 12.sp,
                color = EmeraldDark,
                fontWeight = FontWeight.Medium,
                lineHeight = 17.sp,
                modifier = Modifier.padding(14.dp)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Button(
            enabled = !isSaving,
            onClick = {
                isSaving = true
                StartDatePrefs.saveStartDate(context, selectedDate)
                val phone = UserPrefs.getUser(context).phone
                if (phone.isNotEmpty()) {
                    FirebaseFirestore.getInstance()
                        .collection("users")
                        .document(phone)
                        .set(mapOf("startDate" to selectedDate), SetOptions.merge())
                }
                NagScheduler.scheduleNext(context)
                val msg = if (selectedDate == todayKey) {
                    "Savings started today!"
                } else {
                    "Set! Reminders start on ${StartDatePrefs.formatDisplay(selectedDate)} at 9 AM."
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                onDateSelected()
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Text(
                text = "Confirm Start Date",
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun StartDateOptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) EmeraldPrimary else Color(0xFFD5E3DC)
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MintContainer.copy(alpha = 0.75f) else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = EmeraldDark)
                Spacer(modifier = Modifier.height(2.dp))
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RadioButton(selected = selected, onClick = onClick)
        }
    }
}
