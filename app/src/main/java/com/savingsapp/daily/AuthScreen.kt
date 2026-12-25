package com.savingsapp.daily

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun AuthScreen(onSuccess: () -> Unit) {
    val context = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }

    var isReturningUser by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var currency by remember { mutableStateOf("INR") }
    var dailyTarget by remember { mutableStateOf("20") }
    var bankName by remember { mutableStateOf("") }
    var bankLast4 by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val currencies = listOf("INR", "SAR", "AED", "USD")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text("Daily Savings", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            text = if (isReturningUser) "Welcome Back! Login Cheyyuka" else "365-Day Savings Challenge Thudangam",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))

        if (!isReturningUser) {
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("WhatsApp / Mobile Number (e.g. 919876543210)") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (!isReturningUser) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email ID") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 4) pin = it.filter { c -> c.isDigit() } },
            label = { Text("4-Digit PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (!isReturningUser) {
            Spacer(modifier = Modifier.height(16.dp))
            Text("Currency Select Cheyyuka", fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Start))
            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.forEach { cur ->
                    if (currency == cur) {
                        Button(onClick = { currency = cur }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text(cur, fontSize = 13.sp) }
                    } else {
                        OutlinedButton(onClick = { currency = cur }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text(cur, fontSize = 13.sp) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = dailyTarget,
                onValueChange = { dailyTarget = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Daily Savings Target ($currency)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = bankName,
                onValueChange = { bankName = it },
                label = { Text("Savings Bank Name (e.g. SBI, HDFC, Federal)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = bankLast4,
                onValueChange = { if (it.length <= 4) bankLast4 = it.filter { c -> c.isDigit() } },
                label = { Text("Account Last 4 Digits Only") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Note: Full account number or password orikkalum chodikkilla. Paisa ningalude swantham account-il thanne safe aayirikkum.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (errorMsg != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(20.dp))
        Button(
            enabled = !loading,
            modifier = Modifier.fillMaxWidth().height(50.dp),
            onClick = {
                errorMsg = null
                val cleanPhone = phone.filter { it.isDigit() }
                if (cleanPhone.length < 8 || pin.length != 4) {
                    errorMsg = "Valid Mobile Number-um 4-digit PIN-um kodukkuka."
                    return@Button
                }
                loading = true
                if (isReturningUser) {
                    db.collection("users").document(cleanPhone).get()
                        .addOnSuccessListener { doc ->
                            loading = false
                            when {
                                !doc.exists() -> errorMsg = "Account kandilla. Puthiya user aayi register cheyyuka."
                                doc.getString("pin") != pin -> errorMsg = "PIN thettaanu."
                                doc.getString("status") == "BANNED" -> errorMsg = "Ee account ban cheythittundu."
                                else -> {
                                    UserPrefs.saveUser(context, UserProfile(
                                        name = doc.getString("name") ?: "",
                                        phone = cleanPhone,
                                        email = doc.getString("email") ?: "",
                                        currency = doc.getString("currency") ?: "INR",
                                        dailyTarget = doc.getDouble("dailyTarget") ?: 20.0,
                                        bankName = doc.getString("bankName") ?: "",
                                        bankLast4 = doc.getString("bankLast4") ?: ""
                                    ))
                                    onSuccess()
                                }
                            }
                        }
                        .addOnFailureListener { loading = false; errorMsg = "Network error: ${it.message}" }
                } else {
                    val targetVal = dailyTarget.toDoubleOrNull() ?: 0.0
                    if (name.isBlank() || email.isBlank() || bankName.isBlank() || bankLast4.length != 4 || targetVal <= 0) {
                        loading = false
                        errorMsg = "Ella details-um krithyamayi fill cheyyuka."
                        return@Button
                    }
                    val userMap = hashMapOf(
                        "name" to name.trim(), "phone" to cleanPhone, "email" to email.trim(),
                        "pin" to pin, "currency" to currency, "dailyTarget" to targetVal,
                        "bankName" to bankName.trim(), "bankLast4" to bankLast4,
                        "totalSaved" to 0.0, "currentStreak" to 0, "todaySaved" to false,
                        "penaltyAmount" to 0.0, "strikes" to 0, "status" to "ACTIVE",
                        "createdAt" to System.currentTimeMillis()
                    )
                    db.collection("users").document(cleanPhone).set(userMap)
                        .addOnSuccessListener {
                            loading = false
                            UserPrefs.saveUser(context, UserProfile(name.trim(), cleanPhone, email.trim(), currency, targetVal, bankName.trim(), bankLast4))
                            onSuccess()
                        }
                        .addOnFailureListener { loading = false; errorMsg = "Save failed: ${it.message}" }
                }
            }
        ) {
            if (loading) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text(if (isReturningUser) "Login" else "Start Savings Journey")
        }

        Spacer(modifier = Modifier.height(12.dp))
        TextButton(onClick = { isReturningUser = !isReturningUser; errorMsg = null }) {
            Text(if (isReturningUser) "New user? Register cheyyuka" else "Already registered? Login cheyyuka")
        }
    }
}
