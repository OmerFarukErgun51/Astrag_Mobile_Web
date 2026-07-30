package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User

@Composable
fun EngineerPanel(user: User) {
    Column {
        // İşe Giriş ve İzin Durumu
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2E2E2E))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Giriş Tarihi", fontSize = 12.sp, color = Color.Gray)
                    Text(user.hireDate, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Card(
                modifier = Modifier.weight(1f),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF2E2E2E))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Kalan Yıllık İzin", fontSize = 12.sp, color = Color.Gray)
                    Text("${user.remainingLeaveDays} Gün", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }

        // Mühendis Teknik Proje Takip Alanı
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF2E2E2E))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Mühendis Proje Takip Raporu", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Şantiye Beton İlerlemesi: %68", fontSize = 13.sp, color = Color.LightGray)
                Text("İnceleme Bekleyen Hakediş: 2 Adet", fontSize = 13.sp, color = Color.Yellow)
            }
        }

        // Çalışma Takvimi Bileşeni
        AttendanceCalendar()

        Spacer(modifier = Modifier.height(12.dp))

        // Mühendis Kendi Hak Edişi
        val dummyWorkedDays = 15
        val calculatedSalary = dummyWorkedDays * user.dailyWage

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E3A1E))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Ödenmemiş Hak Ediş (Maaş)", fontSize = 14.sp, color = Color.LightGray)
                Text(
                    text = "${calculatedSalary} TL",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF4CAF50),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                Text(text = "Detay: $dummyWorkedDays Gün x ${user.dailyWage} TL Yevmiye", fontSize = 12.sp, color = Color.Gray)
            }
        }
    }
}