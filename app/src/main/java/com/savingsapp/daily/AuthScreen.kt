package com.savingsapp.daily

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore

data class CountryOption(val flag: String, val name: String, val code: String, val digits: Int)
data class BankOption(val name: String, val ifscPrefix: String)

private val COUNTRIES = listOf(
    CountryOption("🇮🇳", "India", "+91", 10),
    CountryOption("🇸🇦", "Saudi Arabia", "+966", 9),
    CountryOption("🇦🇪", "UAE", "+971", 9),
    CountryOption("🇶🇦", "Qatar", "+974", 8),
    CountryOption("🇰🇼", "Kuwait", "+965", 8),
    CountryOption("🇴🇲", "Oman", "+968", 8),
    CountryOption("🇧🇭", "Bahrain", "+973", 8),
    CountryOption("🇺🇸", "USA", "+1", 10),
    CountryOption("🇬🇧", "UK", "+44", 10)
)

private val CURRENCIES = listOf("INR", "SAR", "AED", "QAR", "KWD", "OMR", "BHD", "USD", "GBP", "EUR")

private val INDIAN_BANKS = listOf(
    BankOption("State Bank of India (SBI)", "SBIN"),
    BankOption("HDFC Bank", "HDFC"),
    BankOption("Federal Bank", "FDRL"),
    BankOption("ICICI Bank", "ICIC"),
    BankOption("Axis Bank", "UTIB"),
    BankOption("Canara Bank", "CNRB"),
    BankOption("South Indian Bank", "SIBL"),
    BankOption("Kerala Gramin Bank", "KLGB"),
    BankOption("Bank of Baroda", "BARB"),
    BankOption("Kotak Mahindra Bank", "KKBK"),
    BankOption("Union Bank of India", "UBIN"),
    BankOption("Punjab National Bank (PNB)", "PUNB"),
    BankOption("IDFC First Bank", "IDFB"),
    BankOption("IndusInd Bank", "INDB"),
    BankOption("Indian Bank", "IDIB"),
    BankOption("CSB Bank", "CSBK"),
    BankOption("ESAF Small Finance Bank", "ESMF"),
    BankOption("Other Indian Bank", "")
)

private val GULF_BANKS = listOf(
    "Al Rajhi Bank", "Saudi National Bank (SNB)", "Riyad Bank",
    "Alinma Bank", "SAB (Saudi Awwal Bank)", "STC Bank",
    "Emirates NBD", "ADCB", "FAB", "Dubai Islamic Bank", "Other Bank"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(onSuccess: () -> Unit) {
    val context = LocalContext.current
    val db = remember { FirebaseFirestore.getInstance() }

    var isReturningUser by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var selectedCountry by remember { mutableStateOf(COUNTRIES[0]) }
    var countryMenuOpen by remember { mutableStateOf(false) }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var pinVisible by remember { mutableStateOf(false) }

    var currency by remember { mutableStateOf("INR") }
    var dailyTarget by remember { mutableStateOf("20") }
    var amountMenuOpen by remember { mutableStateOf(false) }

    var selectedIndianBank by remember { mutableStateOf(INDIAN_BANKS[0]) }
    var bankMenuOpen by remember { mutableStateOf(false) }
    var customBankName by remember { mutableStateOf("") }
    var ifscCode by remember { mutableStateOf("") }
    var bankLast4 by remember { mutableStateOf("") }

    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val isIndianFlow = currency == "INR" && selectedCountry.code == "+91"
    val presetAmounts = if (currency == "INR") listOf(20, 30, 50, 80, 100, 150) else listOf(5, 10, 20, 50, 100)

    LaunchedEffect(currency) {
        if (dailyTarget.toIntOrNull() !in presetAmounts) {
            dailyTarget = presetAmounts.first().toString()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))
        AnimatedVaultLogo(size = 72.dp)
        Spacer(modifier = Modifier.height(10.dp))
        Text("Daily Savings", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = EmeraldDark)
        Text(
            text = if (isReturningUser) "Welcome back! Sign in to continue" else "Start Your 365-Day Savings Discipline",
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(20.dp))

        if (!isReturningUser) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Full Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Country Code + Mobile Number
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            ExposedDropdownMenuBox(
                expanded = countryMenuOpen,
                onExpandedChange = { countryMenuOpen = !countryMenuOpen },
                modifier = Modifier.width(126.dp)
            ) {
                OutlinedTextField(
                    value = "${selectedCountry.flag} ${selectedCountry.code}",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Code") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = countryMenuOpen) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.menuAnchor()
                )
                ExposedDropdownMenu(
                    expanded = countryMenuOpen,
                    onDismissRequest = { countryMenuOpen = false }
                ) {
                    COUNTRIES.forEach { c ->
                        DropdownMenuItem(
                            text = { Text("${c.flag} ${c.name} (${c.code})") },
                            onClick = {
                                selectedCountry = c
                                countryMenuOpen = false
                            }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = phone,
                onValueChange = { if (it.length <= 12) phone = it.filter { c -> c.isDigit() } },
                label = { Text("Mobile Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = "Enter the mobile number registered with your bank account.",
            fontSize = 11.sp,
            color = EmeraldPrimary,
            modifier = Modifier.align(Alignment.Start).padding(top = 4.dp, start = 4.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (!isReturningUser) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email Address") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // 4-Digit PIN with Show/Hide Toggle
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 4) pin = it.filter { c -> c.isDigit() } },
            label = { Text("4-Digit PIN") },
            visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            trailingIcon = {
                TextButton(onClick = { pinVisible = !pinVisible }) {
                    Text(if (pinVisible) "HIDE" else "SHOW", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        if (!isReturningUser) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Select Your Currency",
                fontWeight = FontWeight.SemiBold,
                color = EmeraldDark,
                modifier = Modifier.align(Alignment.Start)
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Horizontal Scrollable Currencies without cut-off
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 12.dp)
            ) {
                items(CURRENCIES) { cur ->
                    FilterChip(
                        selected = currency == cur,
                        onClick = { currency = cur },
                        label = { Text(cur, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Preset Daily Savings Target Dropdown with 365-day Projection
            val yearlyTotal = (dailyTarget.toIntOrNull() ?: 20) * 365
            ExposedDropdownMenuBox(
                expanded = amountMenuOpen,
                onExpandedChange = { amountMenuOpen = !amountMenuOpen },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = "$currency $dailyTarget / day  →  $currency $yearlyTotal / year",
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Daily Savings Target ($currency)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = amountMenuOpen) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.menuAnchor().fillMaxWidth()
                )
                ExposedDropdownMenu(
                    expanded = amountMenuOpen,
                    onDismissRequest = { amountMenuOpen = false }
                ) {
                    presetAmounts.forEach { amt ->
                        val yr = amt * 365
                        DropdownMenuItem(
                            text = { Text("$currency $amt / day   ($currency $yr in 1 year)", fontWeight = FontWeight.Medium) },
                            onClick = {
                                dailyTarget = amt.toString()
                                amountMenuOpen = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Bank Selection Dropdown
            if (isIndianFlow) {
                ExposedDropdownMenuBox(
                    expanded = bankMenuOpen,
                    onExpandedChange = { bankMenuOpen = !bankMenuOpen },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedIndianBank.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select Indian Savings Bank") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenuOpen) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = bankMenuOpen,
                        onDismissRequest = { bankMenuOpen = false }
                    ) {
                        INDIAN_BANKS.forEach { bank ->
                            DropdownMenuItem(
                                text = { Text(bank.name) },
                                onClick = {
                                    selectedIndianBank = bank
                                    bankMenuOpen = false
                                }
                            )
                        }
                    }
                }

                if (selectedIndianBank.ifscPrefix.isEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = customBankName,
                        onValueChange = { customBankName = it },
                        label = { Text("Enter Indian Bank Name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = ifscCode,
                    onValueChange = { if (it.length <= 11) ifscCode = it.uppercase().filter { c -> c.isLetterOrDigit() } },
                    label = { Text("Bank IFSC Code (e.g. ${selectedIndianBank.ifscPrefix.ifEmpty { "SBIN" }}0001234)") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                ExposedDropdownMenuBox(
                    expanded = bankMenuOpen,
                    onExpandedChange = { bankMenuOpen = !bankMenuOpen },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = customBankName.ifEmpty { GULF_BANKS[0] },
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Select Savings Bank") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bankMenuOpen) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = bankMenuOpen,
                        onDismissRequest = { bankMenuOpen = false }
                    ) {
                        GULF_BANKS.forEach { bName ->
                            DropdownMenuItem(
                                text = { Text(bName) },
                                onClick = {
                                    customBankName = bName
                                    bankMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = bankLast4,
                onValueChange = { if (it.length <= 4) bankLast4 = it.filter { c -> c.isDigit() } },
                label = { Text("Account Last 4 Digits Only") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MintContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Your money stays 100% safe in your own bank account—we never ask for passwords or full account numbers. Small daily discipline builds massive wealth.",
                    fontSize = 12.sp,
                    color = EmeraldDark,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        if (errorMsg != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }

        Spacer(modifier = Modifier.height(20.dp))
        Button(
            enabled = !loading,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            onClick = {
                errorMsg = null
                val cleanLocal = phone.filter { it.isDigit() }
                val fullPhone = selectedCountry.code.filter { it.isDigit() } + cleanLocal

                if (cleanLocal.length < selectedCountry.digits) {
                    errorMsg = "Please enter a valid ${selectedCountry.digits}-digit mobile number for ${selectedCountry.name}."
                    return@Button
                }
                if (pin.length != 4) {
                    errorMsg = "Please enter a 4-digit PIN."
                    return@Button
                }

                loading = true
                if (isReturningUser) {
                    db.collection("users").document(fullPhone).get()
                        .addOnSuccessListener { doc ->
                            loading = false
                            when {
                                !doc.exists() -> errorMsg = "Account not found. Please register as a new user."
                                doc.getString("pin") != pin -> errorMsg = "Incorrect PIN. Please try again."
                                doc.getString("status") == "BANNED" -> errorMsg = "This account has been suspended due to withdrawal rule violations."
                                else -> {
                                    UserPrefs.saveUser(context, UserProfile(
                                        name = doc.getString("name") ?: "",
                                        phone = fullPhone,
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
                    val finalBankName = if (isIndianFlow) {
                        if (selectedIndianBank.ifscPrefix.isEmpty()) customBankName.trim() else selectedIndianBank.name
                    } else {
                        customBankName.ifEmpty { GULF_BANKS[0] }
                    }

                    if (name.isBlank() || !email.contains("@") || finalBankName.isBlank() || bankLast4.length != 4 || targetVal <= 0) {
                        loading = false
                        errorMsg = "Please fill in all fields accurately."
                        return@Button
                    }

                    // Strict Indian Bank IFSC Validation when Currency = INR & Country = +91
                    if (isIndianFlow) {
                        val ifscRegex = Regex("^[A-Z]{4}0[A-Z0-9]{6}$")
                        if (!ifscRegex.matches(ifscCode)) {
                            loading = false
                            errorMsg = "Invalid Indian IFSC code. Must be 11 characters (e.g. SBIN0001234)."
                            return@Button
                        }
                        if (selectedIndianBank.ifscPrefix.isNotEmpty() && !ifscCode.startsWith(selectedIndianBank.ifscPrefix)) {
                            loading = false
                            errorMsg = "IFSC code must start with '${selectedIndianBank.ifscPrefix}' for ${selectedIndianBank.name}."
                            return@Button
                        }
                    }

                    val userMap = hashMapOf(
                        "name" to name.trim(),
                        "phone" to fullPhone,
                        "countryCode" to selectedCountry.code,
                        "email" to email.trim(),
                        "pin" to pin,
                        "currency" to currency,
                        "dailyTarget" to targetVal,
                        "bankName" to finalBankName,
                        "ifscCode" to ifscCode,
                        "bankLast4" to bankLast4,
                        "totalSaved" to 0.0,
                        "currentStreak" to 0,
                        "todaySaved" to false,
                        "penaltyAmount" to 0.0,
                        "strikes" to 0,
                        "status" to "ACTIVE",
                        "createdAt" to System.currentTimeMillis()
                    )
                    db.collection("users").document(fullPhone).set(userMap)
                        .addOnSuccessListener {
                            loading = false
                            UserPrefs.saveUser(context, UserProfile(name.trim(), fullPhone, email.trim(), currency, targetVal, finalBankName, bankLast4))
                            onSuccess()
                        }
                        .addOnFailureListener { loading = false; errorMsg = "Registration failed: ${it.message}" }
                }
            }
        ) {
            if (loading) CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            else Text(if (isReturningUser) "Sign In" else "Start Savings Journey", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(10.dp))
        TextButton(onClick = { isReturningUser = !isReturningUser; errorMsg = null }) {
            Text(if (isReturningUser) "New here? Create an account" else "Already registered? Sign in")
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}
