package com.astrag.mobile.web.presentation.login

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.auth.AuthUser
import com.astrag.mobile.web.presentation.auth.rememberGoogleAuthClient

private val roleOptions = listOf(
    "worker" to "İşçi",
    "foreman" to "Formen",
    "engineer" to "Mühendis",
    "hr" to "İK",
    "manager" to "Yönetici"
)

private fun wageForRole(role: String): Double = when (role) {
    "manager" -> 3000.0
    "engineer" -> 2500.0
    "foreman" -> 2000.0
    "hr" -> 1800.0
    else -> 1200.0
}

@Composable
fun LoginScreen(
    registeredUsers: List<User>,
    onRegister: (User) -> Unit,
    onLoginSuccess: (User) -> Unit
) {
    var isRegisterMode by remember { mutableStateOf(false) }
    // Google ile giriş yapıldı ama kayıt bulunamadıysa, kayıt formunu bu bilgilerle önden doldur.
    var prefillEmail by remember { mutableStateOf("") }
    var prefillFirstName by remember { mutableStateOf("") }
    var prefillLastName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(32.dp))
        Text(
            text = "AstraG Şirketi",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Text(
            text = if (isRegisterMode) "Kayıt Ol" else "Mobil Yönetim Paneli",
            fontSize = 16.sp,
            color = Color.Gray,
            modifier = Modifier.padding(top = 4.dp, bottom = 32.dp)
        )

        if (isRegisterMode) {
            RegisterForm(
                initialEmail = prefillEmail,
                initialFirstName = prefillFirstName,
                initialLastName = prefillLastName,
                onRegister = onRegister,
                onBackToLogin = { isRegisterMode = false }
            )
        } else {
            LoginForm(
                registeredUsers = registeredUsers,
                onLoginSuccess = onLoginSuccess,
                onGoToRegister = {
                    prefillEmail = ""; prefillFirstName = ""; prefillLastName = ""
                    isRegisterMode = true
                },
                onNeedRegister = { email, firstName, lastName ->
                    prefillEmail = email
                    prefillFirstName = firstName
                    prefillLastName = lastName
                    isRegisterMode = true
                }
            )
        }
    }
}

@Composable
private fun LoginForm(
    registeredUsers: List<User>,
    onLoginSuccess: (User) -> Unit,
    onGoToRegister: () -> Unit,
    onNeedRegister: (email: String, firstName: String, lastName: String) -> Unit
) {
    var inputEmail by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    // Google ile giriş: başarıda kayıtlılarla eşle; yoksa kayıt formuna yönlendir.
    val googleAuth = rememberGoogleAuthClient { authUser, error ->
        when {
            error != null -> errorMessage = error
            authUser != null -> {
                val match = registeredUsers.firstOrNull {
                    it.email.equals(authUser.email, ignoreCase = true)
                }
                if (match != null) {
                    onLoginSuccess(match)
                } else {
                    val parts = authUser.displayName.trim().split(" ")
                    val firstName = parts.firstOrNull() ?: ""
                    val lastName = if (parts.size > 1) parts.drop(1).joinToString(" ") else ""
                    onNeedRegister(authUser.email, firstName, lastName)
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Birincil giriş yöntemi: Google
        Button(
            onClick = { errorMessage = ""; googleAuth.signIn() },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1F1F1F))
        ) {
            Text("G", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color(0xFF4285F4))
            Spacer(modifier = Modifier.width(10.dp))
            Text("Google ile Giriş Yap", fontWeight = FontWeight.Bold)
        }

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Start).padding(top = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Text(
            text = "veya gmail ile giriş",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 12.dp)
        )

        OutlinedTextField(
            value = inputEmail,
            onValueChange = { inputEmail = it; errorMessage = "" },
            label = { Text("Gmail Adresiniz") },
            placeholder = { Text("adiniz@gmail.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            isError = errorMessage.isNotEmpty()
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                val email = inputEmail.trim()
                when {
                    !email.endsWith("@gmail.com") ->
                        errorMessage = "Sadece @gmail.com uzantılı hesaplar giriş yapabilir."
                    else -> {
                        val match = registeredUsers.firstOrNull { it.email.equals(email, ignoreCase = true) }
                        if (match != null) onLoginSuccess(match)
                        else errorMessage = "Bu gmail ile kayıt bulunamadı. Önce kayıt olun."
                    }
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Giriş Yap")
        }

        TextButton(onClick = onGoToRegister, modifier = Modifier.padding(top = 4.dp)) {
            Text("Hesabın yok mu? Kayıt Ol")
        }

        // --- Geliştirme sırasında hızlı test girişi (rol seçerek) ---
        Spacer(modifier = Modifier.height(16.dp))
        HorizontalDivider(color = Color(0xFF333333))
        Text(
            text = "Test için rol seçerek giriş:",
            fontSize = 12.sp,
            color = Color.LightGray,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        roleOptions.forEach { (roleKey, roleLabel) ->
            Button(
                onClick = {
                    onLoginSuccess(
                        User(
                            username = roleKey,
                            email = "$roleKey@gmail.com",
                            name = roleLabel,
                            role = roleKey,
                            hireDate = "",
                            dailyWage = wageForRole(roleKey)
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF37474F))
            ) {
                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Test: $roleLabel")
            }
        }
    }
}

@Composable
private fun RegisterForm(
    initialEmail: String = "",
    initialFirstName: String = "",
    initialLastName: String = "",
    onRegister: (User) -> Unit,
    onBackToLogin: () -> Unit
) {
    var firstName by remember { mutableStateOf(initialFirstName) }
    var lastName by remember { mutableStateOf(initialLastName) }
    var email by remember { mutableStateOf(initialEmail) }
    var phone by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf("worker") }
    var errorMessage by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = firstName, onValueChange = { firstName = it; errorMessage = "" },
            label = { Text("İsim") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = lastName, onValueChange = { lastName = it; errorMessage = "" },
            label = { Text("Soyisim") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = email, onValueChange = { email = it; errorMessage = "" },
            label = { Text("Gmail Adresi") }, placeholder = { Text("adiniz@gmail.com") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = phone, onValueChange = { phone = it; errorMessage = "" },
            label = { Text("Telefon Numarası") }, placeholder = { Text("05xx xxx xx xx") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(12.dp))
        Text("Rol", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            roleOptions.chunked(2).forEach { rowRoles ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    rowRoles.forEach { (roleKey, roleLabel) ->
                        val isSel = roleKey == selectedRole
                        Button(
                            onClick = { selectedRole = roleKey },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) MaterialTheme.colorScheme.primary else Color(0xFF37474F)
                            )
                        ) {
                            Text(roleLabel, fontSize = 13.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                    if (rowRoles.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val mail = email.trim()
                when {
                    firstName.isBlank() || lastName.isBlank() -> errorMessage = "İsim ve soyisim zorunludur."
                    !mail.endsWith("@gmail.com") -> errorMessage = "Geçerli bir @gmail.com adresi girin."
                    phone.isBlank() -> errorMessage = "Telefon numarası zorunludur."
                    else -> onRegister(
                        User(
                            username = mail.substringBefore("@"),
                            email = mail,
                            name = "${firstName.trim()} ${lastName.trim()}",
                            role = selectedRole,
                            phone = phone.trim(),
                            hireDate = "",
                            dailyWage = wageForRole(selectedRole)
                        )
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text("Kayıt Ol ve Giriş Yap")
        }
        TextButton(onClick = onBackToLogin, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text("Zaten hesabın var mı? Giriş Yap")
        }
    }
}
