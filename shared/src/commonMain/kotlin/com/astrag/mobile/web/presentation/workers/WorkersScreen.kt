package com.astrag.mobile.web.presentation.workers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.model.Task
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Workspace
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.dashboard.components.formatTimestamp
import com.astrag.mobile.web.presentation.navigation.Localization

/** Bu kişiye ait, henüz tamamlanmamış aktif görevler (tekli veya çoklu atama, eski/yeni alan uyumlu). */
private fun activeTasksOf(tasks: List<Task>, email: String): List<Task> = tasks.filter { t ->
    t.status != "completed" &&
        (t.assignees.any { it.isActive && it.email.equals(email, ignoreCase = true) } ||
            (t.assignees.none { it.isActive } && t.assigneeEmail.equals(email, ignoreCase = true)))
}

private fun rank(role: String): Int = when (role) {
    "boss" -> 6; "manager" -> 5; "hr" -> 4; "engineer" -> 3; "foreman" -> 2; "worker" -> 1; else -> 0
}

private fun roleColor(role: String): Color = when (role) {
    "boss" -> Color(0xFFD81B60)
    "manager" -> Color(0xFFAB47BC)
    "engineer" -> Color(0xFF1E88E5)
    "hr" -> Color(0xFFBA68C8)
    "foreman" -> Color(0xFF26A69A)
    "worker" -> Color(0xFFFFA726)
    else -> Color(0xFF90A4AE)
}

/**
 * Çalışanlar sekmesi. Görünürlük:
 *  - Yönetici / İK / Mühendis: kendine KAYITLI TÜM şantiyelerdeki, kendinden DÜŞÜK rütbeli çalışanlar.
 *  - Formen: yalnız KENDİ (aktif) şantiyesindeki düşük rütbeliler.
 *  - İşçi: bu sekmeyi görmez (menüde yok).
 */
@Composable
fun WorkersScreen(
    user: User,
    allUsers: List<User>,
    workspaces: List<Workspace>,
    tasks: List<Task> = emptyList(),
    lang: String,
    onRemoveUserFromAllWorkspaces: (User, String) -> Unit
) {
    var query by remember { mutableStateOf("") }

    // Kapsam: Müdür/Yönetici/İK → TÜM şantiyeler; Formen → kendi (aktif) şantiyesi;
    // Mühendis → kayıtlı şantiyeleri.
    val scopeWsIds = remember(user, workspaces) {
        when (user.role) {
            "boss", "manager", "hr" -> workspaces.map { it.id }
            "engineer", "foreman" -> listOfNotNull(user.workspaceId.ifBlank { null })
            else -> user.approvedWorkspaceIds.split(",").filter { it.isNotBlank() }
        }
    }
    val viewerRank = rank(user.role)
    val isManagerOrHr = user.role == "boss" || user.role == "manager" || user.role == "hr"

    // Rütbe kategorileri (sekmeler) — yalnız KENDİNDEN DÜŞÜK rütbeler görünür (Fiş Kategorileme
    // tarzında: her zaman tam sekme şeridi, seçili olmayan da kendi rengiyle görünür).
    val roleTabs = remember(user.role) {
        listOf("manager", "hr", "engineer", "foreman", "worker").filter { rank(it) < viewerRank }
    }
    var selectedRoleTab by remember { mutableStateOf("") }
    val activeRoleTab = if (selectedRoleTab in roleTabs) selectedRoleTab else (roleTabs.firstOrNull() ?: "")

    val visible = remember(allUsers, scopeWsIds, viewerRank, user.email, query, isManagerOrHr, activeRoleTab) {
        allUsers.filter { p ->
            val belowMe = p.role == activeRoleTab
            val shares = isManagerOrHr || p.workspaceIds.split(",").any { it.isNotBlank() && scopeWsIds.contains(it) }
            val notMe = !p.email.equals(user.email, ignoreCase = true)
            val matches = query.isBlank() ||
                "${p.name} ${p.surname}".contains(query, ignoreCase = true) ||
                p.email.contains(query, ignoreCase = true) ||
                p.shortId.contains(query, ignoreCase = true)
            belowMe && shares && notMe && matches
        }.sortedBy { it.name }
    }

    // Şantiye ID → ad (kart altında hangi şantiyede olduğunu göstermek için)
    val wsName = remember(workspaces) { workspaces.associate { it.id to it.name } }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = Localization.t("Çalışanlar", lang),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(Localization.t("İsim veya ID ara…", lang)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp)
        )
        Spacer(Modifier.height(12.dp))

        // Rütbe sekmeleri — Fiş Kategorileme ile aynı görünüm: eşit genişlikli, renkli, dolgulu kutular.
        if (roleTabs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                roleTabs.forEach { roleId ->
                    val isSelected = activeRoleTab == roleId
                    val tabColor = roleColor(roleId)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                color = if (isSelected) tabColor.copy(alpha = 0.22f) else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .border(
                                width = if (isSelected) 1.dp else 0.dp,
                                color = if (isSelected) tabColor else Color.Transparent,
                                shape = RoundedCornerShape(6.dp)
                            )
                            .clickable { selectedRoleTab = roleId }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = roleDisplayName(roleId, lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            color = tabColor
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (visible.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = Localization.t("Görüntülenecek çalışan yok.", lang),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visible, key = { it.email }) { p ->
                    val sharedWsIds = if (isManagerOrHr) {
                        p.workspaceIds.split(",").filter { it.isNotBlank() }
                    } else {
                        p.workspaceIds.split(",").filter { scopeWsIds.contains(it) }
                    }
                    // Her şantiyeye o kişinin gerçekten KATILDIĞI an (workspaceJoinedAt) — ör.
                    // "A Şantiyesi: 12.08.2026 12:00". Damga yoksa (eski kayıt) yalnız ad gösterilir.
                    val sharedWsInfo = sharedWsIds.mapNotNull { wsId -> wsName[wsId]?.let { it to p.workspaceJoinedAt[wsId] } }
                    var showDeleteConfirm by remember { mutableStateOf(false) }
                    var deleteReason by remember { mutableStateOf("") }
                    val canDelete = rank(p.role) < viewerRank
                    val activeTasks = remember(tasks, p.email) { activeTasksOf(tasks, p.email) }

                    if (showDeleteConfirm) {
                        AlertDialog(
                            onDismissRequest = { showDeleteConfirm = false; deleteReason = "" },
                            title = { Text(Localization.t("Kullanıcıyı Sil", lang), fontWeight = FontWeight.Bold) },
                            text = {
                                Column {
                                    Text(
                                        "${p.name} ${p.surname} ${Localization.t("adlı kullanıcının kaydı TÜM ŞANTİYELERDEN ve sistemden tamamen silinecek. Bu işlem geri alınamaz. Emin misiniz?", lang)}"
                                    )
                                    if (activeTasks.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "⚠️ ${p.name} ${Localization.t("üzerinde", lang)} ${activeTasks.size} ${Localization.t("aktif görev var — silinince bu görevlerle bağlantısı kesilecek ve görevler atanmamış duruma düşecek.", lang)}",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    OutlinedTextField(
                                        value = deleteReason,
                                        onValueChange = { deleteReason = it },
                                        label = { Text(Localization.t("Silinme Nedeni (opsiyonel)", lang)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        minLines = 2
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                    onClick = {
                                        showDeleteConfirm = false
                                        onRemoveUserFromAllWorkspaces(p, deleteReason.trim())
                                        deleteReason = ""
                                    }
                                ) {
                                    Text(Localization.t("Sil", lang))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDeleteConfirm = false; deleteReason = "" }) {
                                    Text(Localization.t("İptal", lang))
                                }
                            }
                        )
                    }

                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar
                            val initials = (p.name.firstOrNull()?.toString() ?: "") + (p.surname.firstOrNull()?.toString() ?: "")
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(roleColor(p.role).copy(alpha = 0.15f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(initials.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = roleColor(p.role))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${p.name} ${p.surname}".trim(),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(p.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (p.phone.isNotBlank()) {
                                    Text(p.phone, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (p.createdAt.isNotBlank()) {
                                    Text(
                                        text = "${Localization.t("İlk Kayıt", lang)}: ${p.createdAt}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                                sharedWsInfo.forEach { (wsLabel, joinedAtMillis) ->
                                    Text(
                                        text = if (joinedAtMillis != null && joinedAtMillis > 0L)
                                            "$wsLabel: ${formatTimestamp(joinedAtMillis)}"
                                        else
                                            wsLabel,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            // Rütbe rozeti
                            Box(
                                modifier = Modifier
                                    .background(roleColor(p.role).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = roleDisplayName(p.role, lang),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = roleColor(p.role)
                                )
                            }
                            // Sil: yalnız kendinden düşük rütbeliyi TÜM şantiyelerden + sistemden silebilir.
                            if (canDelete) {
                                IconButton(onClick = { showDeleteConfirm = true }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Sil",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
