package com.astrag.mobile.web.presentation.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrag.mobile.web.domain.ALL_ROLES
import com.astrag.mobile.web.domain.canRevokeAdminOf
import com.astrag.mobile.web.domain.canGiveAdminTo
import com.astrag.mobile.web.domain.model.AdminAuditEntry
import com.astrag.mobile.web.domain.model.User
import com.astrag.mobile.web.domain.model.Announcement
import com.astrag.mobile.web.domain.roleDisplayName
import com.astrag.mobile.web.presentation.components.AppCard
import com.astrag.mobile.web.presentation.navigation.Localization

private fun roleColor(role: String): Color = when (role) {
    "boss" -> Color(0xFFD81B60)
    "manager" -> Color(0xFFAB47BC)
    "hr" -> Color(0xFF00897B)
    "engineer" -> Color(0xFF1E88E5)
    "foreman" -> Color(0xFFFB8C00)
    "worker" -> Color(0xFF43A047)
    else -> Color(0xFF9E9E9E)
}

private fun fullName(u: User): String = "${u.name} ${u.surname}".trim().ifBlank { u.email }

@Composable
fun AdminScreen(
    currentUserEmail: String,
    users: List<User>,
    auditLog: List<AdminAuditEntry>,
    lang: String,
    errorMessage: String?,
    onDismissError: () -> Unit,
    onUpdateUserRole: (String, String) -> Unit,
    onSetAdminStatus: (String, Boolean) -> Unit,
    isMaintenanceActive: Boolean = false,
    maintenanceMessage: String = "",
    onSetMaintenanceMode: (Boolean, String) -> Unit = { _, _ -> },
    primaryAdminEmail: String = "omer.f.ergun51@gmail.com",
    onSendAnnouncement: (String, String) -> Unit = { _, _ -> }
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedUser by remember { mutableStateOf<User?>(null) }

    val filtered = remember(users, searchQuery) {
        if (searchQuery.isBlank()) users
        else users.filter {
            fullName(it).contains(searchQuery, ignoreCase = true) ||
                it.email.contains(searchQuery, ignoreCase = true) ||
                it.shortId.contains(searchQuery, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            text = Localization.t("Admin Paneli", lang),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        val isPrimaryAdmin = currentUserEmail.equals(primaryAdminEmail, ignoreCase = true)
        if (isPrimaryAdmin) {
            var tempMsg by remember(maintenanceMessage) { mutableStateOf(maintenanceMessage) }
            AppCard(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                accentColor = if (isMaintenanceActive) Color(0xFFD32F2F) else Color(0xFF43A047)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = Localization.t("Sistem Bakım Modu", lang),
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = if (isMaintenanceActive) Color(0xFFD32F2F) else Color(0xFF43A047)
                            )
                            Text(
                                text = if (isMaintenanceActive)
                                    Localization.t("Sistem şu an bakımdadır. Yalnızca siz erişebilirsiniz.", lang)
                                else
                                    Localization.t("Sistem normal çalışıyor.", lang),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isMaintenanceActive,
                            onCheckedChange = { active ->
                                onSetMaintenanceMode(active, tempMsg)
                            }
                        )
                    }
                    if (isMaintenanceActive) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = tempMsg,
                            onValueChange = { tempMsg = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(Localization.t("Bakım mesajı / tahmini süre girin", lang)) },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                            trailingIcon = {
                                if (tempMsg != maintenanceMessage) {
                                    IconButton(onClick = { onSetMaintenanceMode(true, tempMsg) }) {
                                        Icon(Icons.Default.Check, contentDescription = Localization.t("Güncelle", lang))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        // Global Duyuru Gönderme Kartı
        var announcementTitle by remember { mutableStateOf("") }
        var announcementBody by remember { mutableStateOf("") }
        AppCard(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            accentColor = Color(0xFF1E88E5)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    text = Localization.t("Global Sistem Duyurusu Gönder", lang),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Color(0xFF1E88E5)
                )
                Text(
                    text = Localization.t("Tüm kullanıcılara anlık mavi zarf bildirimi olarak gönderilir.", lang),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = announcementTitle,
                    onValueChange = { announcementTitle = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(Localization.t("Duyuru Başlığı", lang)) },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp)
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = announcementBody,
                    onValueChange = { announcementBody = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(Localization.t("Duyuru içeriği...", lang)) },
                    maxLines = 3,
                    shape = RoundedCornerShape(8.dp)
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (announcementTitle.isNotBlank() && announcementBody.isNotBlank()) {
                            onSendAnnouncement(announcementTitle, announcementBody)
                            announcementTitle = ""
                            announcementBody = ""
                        }
                    },
                    modifier = Modifier.align(Alignment.End),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1E88E5),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(8.dp),
                    enabled = announcementTitle.isNotBlank() && announcementBody.isNotBlank()
                ) {
                    Text(Localization.t("Duyuruyu Yayınla", lang), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        if (errorMessage != null) {
            AppCard(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).clickable { onDismissError() },
                accentColor = Color(0xFFD32F2F)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(errorMessage, fontSize = 12.sp, color = Color(0xFFD32F2F), modifier = Modifier.weight(1f))
                    Icon(Icons.Default.Close, contentDescription = Localization.t("Kapat", lang), tint = Color(0xFFD32F2F))
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(Localization.t("Ad, e-posta veya kısa ID ile ara", lang)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.email }) { u ->
                AppCard(modifier = Modifier.fillMaxWidth().clickable { selectedUser = u }) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(fullName(u), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(u.email, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (u.isAdmin) {
                            Box(
                                modifier = Modifier
                                    .background(Color(0xFFFFC107).copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("ADMIN", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF57F17))
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Box(
                            modifier = Modifier
                                .background(roleColor(u.role).copy(alpha = 0.12f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                roleDisplayName(u.role, lang),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = roleColor(u.role)
                            )
                        }
                    }
                }
            }
        }

        if (auditLog.isNotEmpty()) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            Text(
                Localization.t("Son İşlemler", lang),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            LazyColumn(modifier = Modifier.heightIn(max = 180.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(auditLog, key = { it.id }) { entry ->
                    val label = when (entry.action) {
                        "role_change" -> "${entry.adminEmail} → ${entry.targetEmail}: ${roleDisplayName(entry.oldValue, lang)} → ${roleDisplayName(entry.newValue, lang)}"
                        "admin_grant" -> "${entry.adminEmail} → ${entry.targetEmail}: ${Localization.t("admin verildi", lang)}"
                        "admin_revoke" -> "${entry.adminEmail} → ${entry.targetEmail}: ${Localization.t("admin alındı", lang)}"
                        else -> "${entry.adminEmail} → ${entry.targetEmail}: ${entry.action}"
                    }
                    Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    val target = selectedUser?.let { sel -> users.find { it.email == sel.email } ?: sel }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text(fullName(target)) },
            text = {
                Column {
                    Text(Localization.t("Rol", lang), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    ALL_ROLES.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { roleKey ->
                                val isSel = roleKey == target.role
                                val isRoleDisabled = target.isAdmin && !canGiveAdminTo(roleKey)
                                Button(
                                    onClick = { onUpdateUserRole(target.email, roleKey) },
                                    enabled = !isRoleDisabled,
                                    modifier = Modifier.weight(1f),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isSel) roleColor(roleKey) else MaterialTheme.colorScheme.surfaceVariant,
                                        contentColor = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                    )
                                ) { Text(roleDisplayName(roleKey, lang), fontSize = 12.sp) }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(Localization.t("Admin Yetkisi", lang), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Switch(
                            checked = target.isAdmin,
                            enabled = canRevokeAdminOf(currentUserEmail, target.email, primaryAdminEmail) && canGiveAdminTo(target.role),
                            onCheckedChange = { onSetAdminStatus(target.email, it) }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedUser = null }) { Text(Localization.t("Kapat", lang)) }
            }
        )
    }
}
