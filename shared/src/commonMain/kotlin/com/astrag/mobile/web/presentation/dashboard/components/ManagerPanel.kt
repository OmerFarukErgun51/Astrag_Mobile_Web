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
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.model.Employee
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
    personnel: List<Employee> = emptyList(),
    personnelLoaded: Boolean = false,
    personnelError: String? = null,
    onLogActivity: (String, String, String) -> Unit = { _, _, _ -> }
) {
    // Onay bekleyen = ÖDENMEMİŞ fiş sayısı (seçili ayın yüklü fişlerinden).
    val pendingReceiptsCount = receipts.count { !it.paid }

    Column {
        Text(
            text = Localization.t("Yönetim Paneli", lang),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        currentUser?.let { WorkforceSummaryCard(it, allWorkspaces, registeredUsers, personnel, personnelLoaded, personnelError, lang, pendingReceiptsCount) }

        // İK'nın görev/proje ile işi yok — bu bölüm yalnız yönetici/mühendise gösterilir.
        if (currentUser != null && viewerRole != "hr") {
            val workspaceId = currentUser.workspaceId ?: ""
            val activeWs = allWorkspaces.firstOrNull { it.id == workspaceId }
            val workspaceName = activeWs?.name ?: workspaceId

            val repo = rememberTasksRepository()

            ProjectTaskStatsCard(lang = lang, workspaceId = workspaceId, tasks = tasks)

            ProjectTaskBoard(
                lang = lang,
                tasks = tasks,
                currentUser = currentUser,
                repo = repo,
                workspaceId = workspaceId,
                workspaceName = workspaceName,
                canAssign = viewerRole == "manager" || viewerRole == "engineer",
                workspaceUsers = registeredUsers.filter { workspaceId in it.approvedWorkspaceIds.split(',') },
                onLogActivity = onLogActivity
            )
        }

        // Yöneticinin de artık kendi not alabileceği premium takvim
        AttendanceCalendar(lang = lang, email = currentUser?.email ?: "")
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
