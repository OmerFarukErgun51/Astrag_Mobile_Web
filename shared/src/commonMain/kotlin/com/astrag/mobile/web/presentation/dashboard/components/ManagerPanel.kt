package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.dashboard.components.AttendanceCalendar

@Composable
fun ManagerPanel() {
    Column {
        Text(
            text = "Yönetici Özet Raporu",
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = Color.LightGray,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Aktif Çalışan Personel: 5 Kişi", fontSize = 14.sp, color = Color.White)
                Text("Onay Bekleyen Gider Fişi: 3 Fiş", fontSize = 14.sp, color = Color(0xFFFFA726))
            }
        }

        // Yöneticinin de artık kendi not alabileceği premium takvim
        AttendanceCalendar()
    }
}