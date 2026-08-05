package com.astrag.mobile.web.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.presentation.navigation.Localization

import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Receipt

@Composable
fun ManagerPanel(
    lang: String,
    registeredUsers: List<User> = emptyList(),
    receipts: List<Receipt> = emptyList()
) {
    // Aktif (onaylı) personel sayıları rol bazında — yönetici hariç.
    fun countOf(role: String) = registeredUsers.count { it.workspaceStatus == "approved" && it.role == role }
    val engineerCount = countOf("engineer")
    val hrCount = countOf("hr")
    val foremanCount = countOf("foreman")
    val workerCount = countOf("worker")
    val pendingReceiptsCount = receipts.size
    val receiptsLabel = Localization.t("Onay Bekleyen Gider Fişi", lang)
    val receiptsUnit = Localization.t("Fiş", lang)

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
                Text(
                    text = Localization.t("Aktif Çalışan Personel", lang),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                // Rol bazlı sayılar — küçük başlık altında sayı, hepsi tek satırda.
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RoleCountCell(Localization.t("Mühendis", lang), engineerCount, Color(0xFF1E88E5), Modifier.weight(1f))
                    RoleCountCell(Localization.t("İK", lang), hrCount, Color(0xFFBA68C8), Modifier.weight(1f))
                    RoleCountCell(Localization.t("Formen", lang), foremanCount, Color(0xFF26A69A), Modifier.weight(1f))
                    RoleCountCell(Localization.t("İşçi", lang), workerCount, Color(0xFFFFA726), Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "$receiptsLabel: $pendingReceiptsCount $receiptsUnit",
                    fontSize = 13.sp,
                    color = Color(0xFFFFA726)
                )
            }
        }

        // Yöneticinin de artık kendi not alabileceği premium takvim
        AttendanceCalendar(lang = lang)
    }
}

/** Rol sayısı hücresi: üstte küçük rol başlığı, altında büyük sayı (renkli). */
@Composable
private fun RoleCountCell(label: String, count: Int, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(accent.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "$count",
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = accent
        )
    }
}