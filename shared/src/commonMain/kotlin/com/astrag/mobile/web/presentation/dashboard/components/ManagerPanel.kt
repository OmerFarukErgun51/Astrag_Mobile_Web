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

import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect

import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Receipt
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.model.TaskCategory
import com.astrag.mobile.web.data.rememberTasksRepository

@Composable
fun ManagerPanel(
    lang: String,
    viewerRole: String = "manager",
    registeredUsers: List<User> = emptyList(),
    receipts: List<Receipt> = emptyList(),
    tasks: List<Task> = emptyList(),
    currentUser: User? = null,
    allWorkspaces: List<Workspace> = emptyList(),
    onLogActivity: (String, String, String) -> Unit = { _, _, _ -> }
) {
    // Aktif (onaylı) personel sayısı — yalnız bakan kişinin RÜTBESİNE göre görebildiği roller.
    fun countOf(role: String) = registeredUsers.count { it.workspaceStatus == "approved" && it.role == role }
    // Onay bekleyen = ÖDENMEMİŞ fiş sayısı (seçili ayın yüklü fişlerinden).
    val pendingReceiptsCount = receipts.count { !it.paid }
    val receiptsLabel = Localization.t("Onay Bekleyen Gider Fişi", lang)
    val receiptsUnit = Localization.t("Fiş", lang)

    // Görülebilen rol kategorileri (kendinden DÜŞÜK rütbe): Mühendis · İK · Formen · İşçi sırası.
    val allCells = listOf(
        Triple("engineer", Localization.t("Mühendis", lang), Color(0xFF1E88E5)),
        Triple("hr", Localization.t("İK", lang), Color(0xFFBA68C8)),
        Triple("foreman", Localization.t("Formen", lang), Color(0xFF26A69A)),
        Triple("worker", Localization.t("İşçi", lang), Color(0xFFFFA726))
    )
    val cells = allCells.filter { panelRoleRank(it.first) < panelRoleRank(viewerRole) }

    Column {
        Text(
            text = Localization.t("Yönetim Paneli", lang),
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
                // Rol bazlı sayılar — küçük başlık altında sayı, hepsi tek satırda (rütbeye göre süzülü).
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    cells.forEach { (role, label, color) ->
                        RoleCountCell(label, countOf(role), color, Modifier.weight(1f))
                    }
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

        // İK'nın görev/proje ile işi yok — bu bölüm yalnız yönetici/mühendise gösterilir.
        if (currentUser != null && viewerRole != "hr") {
            val workspaceId = currentUser.workspaceId ?: ""
            val activeWs = allWorkspaces.firstOrNull { it.id == workspaceId }
            val workspaceName = activeWs?.name ?: workspaceId

            val repo = rememberTasksRepository()

            var observedCategories by remember { mutableStateOf<List<TaskCategory>>(emptyList()) }
            DisposableEffect(workspaceId) {
                val dispose = repo.observeCategories(workspaceId) { cats -> observedCategories = cats }
                onDispose { dispose() }
            }

            ProjectTaskStatsCard(lang = lang, workspaceId = workspaceId, tasks = tasks)

            ProjectTaskBoard(
                lang = lang,
                categories = observedCategories,
                tasks = tasks,
                currentUser = currentUser,
                repo = repo,
                workspaceId = workspaceId,
                workspaceName = workspaceName,
                canAssign = viewerRole == "manager" || viewerRole == "engineer",
                workspaceUsers = registeredUsers,
                onLogActivity = onLogActivity
            )
        }

        // Yöneticinin de artık kendi not alabileceği premium takvim
        AttendanceCalendar(lang = lang)
    }
}

private fun panelRoleRank(role: String): Int = when (role) {
    "boss" -> 6
    "manager" -> 5
    "hr" -> 4
    "engineer" -> 3
    "foreman" -> 2
    "worker" -> 1
    else -> 0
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