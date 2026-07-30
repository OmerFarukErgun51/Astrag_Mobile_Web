package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.presentation.dashboard.components.ManagerPanel
import com.astrag.mobile.web.presentation.dashboard.components.WorkerPanel
import com.astrag.mobile.web.presentation.dashboard.components.ForemanPanel
import com.astrag.mobile.web.presentation.dashboard.components.EngineerPanel

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

@Composable
fun DashboardScreen(user: User) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // 1. Karşılama Kartı
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Merhaba, ${user.name}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Giriş Yetkisi: ${user.role.uppercase()}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 2. Hava Durumu Widget'ı
        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E88E5))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.Info,
                    contentDescription = "Hava Durumu",
                    modifier = Modifier.size(36.dp),
                    tint = Color.White
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = "İstanbul Şantiye Bölgesi",
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "26°C - Güneşli (İSG Durumu: ÇALIŞMAYA UYGUN)",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }

        // 3. Modüler Rol Yönlendirmesi
        when (user.role) {
            "manager" -> ManagerPanel()
            "foreman" -> ForemanPanel(user)
            "engineer" -> EngineerPanel(user)
            else -> WorkerPanel(user) // İşçi veya diğer varsayılan roller için
        }
    }
}