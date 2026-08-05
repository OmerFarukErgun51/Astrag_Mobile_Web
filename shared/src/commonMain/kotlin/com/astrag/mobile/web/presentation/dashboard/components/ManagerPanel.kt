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
import com.astrag.mobile.web.presentation.navigation.Localization

@Composable
fun ManagerPanel(lang: String) {
    Column {
        Text(
            text = Localization.t("Yönetici Özet Raporu", lang),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Card(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(Localization.t("Aktif Çalışan Personel: 5 Kişi", lang), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(Localization.t("Onay Bekleyen Gider Fişi: 3 Fiş", lang), fontSize = 14.sp, color = Color(0xFFFFA726))
            }
        }

        // Yöneticinin de artık kendi not alabileceği premium takvim
        AttendanceCalendar(lang = lang)
    }
}