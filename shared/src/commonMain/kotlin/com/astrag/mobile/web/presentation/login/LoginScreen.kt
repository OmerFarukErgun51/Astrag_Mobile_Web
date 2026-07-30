package com.astrag.mobile.web.presentation.login

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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

@Composable
fun LoginScreen(onLoginSuccess: (User) -> Unit) {
    var inputEmail by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // AstraG Şirket Başlığı
        Text(
            text = "AstraG Şirketi",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Mobil Yönetim Paneli",
            fontSize = 16.sp,
            color = Color.Gray,
            modifier = Modifier.padding(top = 4.dp, bottom = 48.dp)
        )

        // Gmail Girdi Alanı
        OutlinedTextField(
            value = inputEmail,
            onValueChange = {
                inputEmail = it
                errorMessage = ""
            },
            label = { Text("Gmail Adresiniz") },
            placeholder = { Text("adiniz@gmail.com") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            isError = errorMessage.isNotEmpty()
        )

        if (errorMessage.isNotEmpty()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.Start)
                    .padding(top = 4.dp, bottom = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Test için bir rol seçip giriş yapın:",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.LightGray,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // 5 Farklı Rol İçin Google Giriş Simülasyonu Listesi
        val roles = listOf(
            // Rol Anahtarı, Ekranda Görünecek İsim, Örnek Gmail, Örnek Yevmiye
            Triple("worker", "İşçi (Veli Demir)", 1200.0),
            Triple("hr", "İK Sorumlusu (Ayşe Yılmaz)", 1800.0),
            Triple("foreman", "Formen (Mehmet Kaya)", 2000.0),
            Triple("engineer", "Mühendis (Can Öz)", 2500.0),
            Triple("manager", "Yönetici (Ahmet Şahin)", 3000.0)
        )

        roles.forEach { (roleKey, roleLabel, wage) ->
            Button(
                onClick = {
                    val defaultEmail = "${roleKey}@gmail.com"
                    val emailToUse = if (inputEmail.isEmpty()) defaultEmail else inputEmail

                    // Gmail Olmayan Girişleri Engelleme Güvenlik Kuralı
                    if (!emailToUse.endsWith("@gmail.com")) {
                        errorMessage = "Hata: Sadece @gmail.com uzantılı hesaplar kayıt olabilir!"
                    } else {
                        // Başarılı Girişte User nesnesi oluşturuluyor (Zorunlu alanlar dolduruluyor)
                        onLoginSuccess(
                            User(
                                username = emailToUse.substringBefore("@"),
                                email = emailToUse,
                                name = roleLabel.substringAfter("(").substringBefore(")"),
                                role = roleKey,
                                hireDate = "2025-06-01", // Veritabanından çekilecek örnek dinamik tarih
                                dailyWage = wage // Role göre yevmiye ücreti
                            )
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    Icons.Default.Person,
                    contentDescription = "Google Icon",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Google ile Giriş: $roleLabel")
            }
        }
    }
}