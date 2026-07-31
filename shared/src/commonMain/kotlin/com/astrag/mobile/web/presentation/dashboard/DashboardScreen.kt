package com.astrag.mobile.web.presentation.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.astrag.mobile.web.presentation.navigation.Localization
import com.astrag.mobile.web.presentation.dashboard.components.ManagerPanel
import com.astrag.mobile.web.presentation.dashboard.components.WorkerPanel
import com.astrag.mobile.web.presentation.dashboard.components.ForemanPanel
import com.astrag.mobile.web.presentation.dashboard.components.EngineerPanel

@Composable
fun DashboardScreen(user: User, lang: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        // 1. Karşılama Kartı (Premium Koyu Kart + İnce Çerçeve + Turuncu Vurgu)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "${Localization.t("Merhaba", lang)}, ${user.name}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "${Localization.t("Giriş Yetkisi", lang)}: ${user.role.uppercase()}",
                    fontSize = 12.sp,
                    color = Color(0xFFFFA726), // Premium Turuncu Vurgu
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // 2. Hava Durumu Widget'ı (Koyu Kart + İnce Çerçeve + Sadeleştirilmiş Bilgi)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF262626)),
            border = BorderStroke(1.dp, Color(0xFF333333))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Şık turuncu ikon kutusu
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0xFFFFA726).copy(alpha = 0.1f), RoundedCornerShape(8.dp))
                        .border(1.dp, Color(0xFFFFA726).copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Hava Durumu",
                        modifier = Modifier.size(20.dp),
                        tint = Color(0xFFFFA726)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = Localization.t("İstanbul Şantiye Bölgesi", lang),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 15.sp
                    )
                    Text(
                        text = Localization.t("26°C - Güneşli", lang),
                        fontSize = 13.sp,
                        color = Color.LightGray
                    )
                }
            }
        }

        // 3. Modüler Rol Yönlendirmesi
        when (user.role) {
            "manager" -> ManagerPanel(lang = lang)
            "foreman" -> ForemanPanel(user = user, lang = lang)
            "engineer" -> EngineerPanel(user = user, lang = lang)
            else -> WorkerPanel(user = user, lang = lang)
        }
    }
}